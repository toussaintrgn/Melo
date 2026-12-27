package org.francestudent.melo.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.francestudent.melo.MainActivity
import org.francestudent.melo.MeloApplication
import org.francestudent.melo.R
import org.francestudent.melo.model.Track
import java.io.IOException

private const val KEY_INPUT = "input"
private const val KEY_NAME = "name"
private const val KEY_TARGET = "targetId"
private const val PARALLEL_SEARCHES = 4

/** Schedules a playlist import that goes on when the app is closed, with a notification at the end. */
object ImportBackground {
    const val WORK_NAME = "playlist-import"

    /** Replaces any import already running in the background. */
    fun start(context: Context, input: String, name: String? = null, targetId: Long? = null) {
        val data = workDataOf(
            KEY_INPUT to input.trim(),
            KEY_NAME to name,
            KEY_TARGET to (targetId ?: -1L),
        )
        val request = OneTimeWorkRequestBuilder<ImportWorker>()
            .setInputData(data)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

/** Local notification shown once the background import has finished (or failed). */
object ImportNotifications {
    const val CHANNEL_ID = "import"
    private const val NOTIFICATION_ID = 4102

    /** Does nothing when the notification permission was refused on Android 13 and newer. */
    fun show(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.import_channel_name), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission removed between the check and the call.
        }
    }
}

/**
 * Reads the source, matches every track (remembered matches first), then creates the playlist
 * or adds only the missing tracks to the chosen existing one.
 */
class ImportWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val input = inputData.getString(KEY_INPUT) ?: return Result.failure()
        val nameOverride = inputData.getString(KEY_NAME)
        val targetId = inputData.getLong(KEY_TARGET, -1L).takeIf { it > 0 }
        val app = applicationContext as? MeloApplication ?: return Result.failure()
        val graph = app.graph
        val cache = MatchCache.forContext(app)
        val importer = PlaylistImporter(graph.innerTube, cache = cache)
        var displayName: String? = nameOverride

        return try {
            val source = ImportSource.detect(input) ?: return Result.failure()
            val reading = importer.read(source)
            if (displayName.isNullOrBlank()) displayName = reading.name
            val tracks: List<Track> = when (reading) {
                is ImportReading.Playable -> reading.tracks
                is ImportReading.ToMatch -> coroutineScope {
                    val slots = Semaphore(PARALLEL_SEARCHES)
                    reading.tracks.map { wanted -> async { slots.withPermit { importer.match(wanted).track } } }
                        .awaitAll().filterNotNull()
                }
            }
            cache.persist()
            if (tracks.isEmpty()) throw PlaylistNotFoundException()

            val name = displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: app.getString(R.string.imported_playlist)
            val link = input.takeIf { source.isLink }
            val target = targetId?.let { graph.library.playlist(it) }
            val body: String
            if (target != null) {
                val existing = graph.library.entries(target.id).map { it.trackId }.toSet()
                val missing = ImportPlanner.missingTracks(tracks, existing)
                if (missing.isNotEmpty()) graph.library.addToPlaylist(target.id, missing)
                if (link != null) graph.library.setSourceLink(target.id, link)
                graph.downloads.syncAutoDownload(target.id)
                val added = app.getString(R.string.import_background_added, missing.size, target.name)
                body = "$added · ${app.getString(R.string.import_background_done, name, tracks.size, reading.tracksCount)}"
            } else {
                val created = graph.library.createPlaylist(name, tracks, sourceLink = link)
                graph.downloads.syncAutoDownload(created)
                body = app.getString(R.string.import_background_done, name, tracks.size, reading.tracksCount)
            }
            ImportNotifications.show(
                app,
                app.getString(R.string.import_background_done_title),
                body,
            )
            Result.success()
        } catch (_: PlaylistNotFoundException) {
            notifyFailure(app, displayName)
            Result.failure()
        } catch (_: IOException) {
            notifyFailure(app, displayName)
            Result.failure()
        } catch (_: DecodingException) {
            notifyFailure(app, displayName)
            Result.failure()
        }
    }

    private fun notifyFailure(app: MeloApplication, displayName: String?) {
        ImportNotifications.show(
            app,
            app.getString(R.string.import_background_failed_title),
            app.getString(
                R.string.import_background_failed,
                displayName?.trim()?.takeIf { it.isNotEmpty() } ?: app.getString(R.string.imported_playlist),
            ),
        )
    }
}

/** Number of source rows read, for both kinds of reading. */
private val ImportReading.tracksCount: Int
    get() = when (this) {
        is ImportReading.Playable -> tracks.size
        is ImportReading.ToMatch -> tracks.size
    }
