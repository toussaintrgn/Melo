package org.francestudent.melo.offline

import android.content.Context
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.francestudent.melo.data.Download
import org.francestudent.melo.data.DownloadStatus
import org.francestudent.melo.data.LibraryDao
import org.francestudent.melo.data.StreamUnavailableException
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Tracks of [tracks] that an automatic download should start: downloadable ones with no download
 * row yet. Done, in-progress and failed downloads are left alone (the downloads page retries failures).
 */
internal fun autoDownloadCandidates(tracks: List<Track>, states: Map<String, DownloadStatus>): List<Track> =
    tracks.distinctBy { it.id }.filter { it.isDownloadable && it.id !in states }

/** Requests and removes downloads. WorkManager runs them, even when the app is closed. */
class Downloads(context: Context, private val library: LibraryDao, private val files: OfflineFiles) {
    private val work by lazy { WorkManager.getInstance(context) }
    private val preferences = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    private val root = File(context.applicationContext.noBackupFilesDir, "offline")

    /** Applies to the downloads requested afterwards. */
    var wifiOnly: Boolean
        get() = preferences.getBoolean("wifiOnly", false)
        set(value) = preferences.edit { putBoolean("wifiOnly", value) }

    /**
     * Requests downloads for [tracks]: downloadable ones that are not downloaded yet and not
     * already queued or running. Failed downloads are started again.
     */
    suspend fun request(tracks: List<Track>) {
        val states = library.downloads().first().associate { it.track.id to it.status }
        val missing = tracks.distinctBy { it.id }.filter { track ->
            track.isDownloadable && (states[track.id] == null || states[track.id] == DownloadStatus.Failed)
        }
        if (missing.isEmpty()) return
        val now = System.currentTimeMillis()
        library.saveTracks(missing)
        library.saveDownloads(missing.map { Download(it.id, now) })
        val network = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        for (track in missing) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(DownloadWorker.TRACK_ID to track.id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            work.enqueueUniqueWork(workName(track.id), ExistingWorkPolicy.REPLACE, request)
        }
    }

    suspend fun remove(trackId: String) = removeTracks(listOf(trackId))

    /** Stops the downloads in progress among [trackIds]. Finished and failed ones are kept. */
    suspend fun cancelDownloads(trackIds: Collection<String>) {
        val wanted = trackIds.distinct().toSet()
        if (wanted.isEmpty()) return
        val pending = library.downloads().first()
            .filter { it.status == DownloadStatus.Pending && it.track.id in wanted }
            .map { it.track.id }
        if (pending.isNotEmpty()) removeTracks(pending)
    }

    /** Removes the finished downloads among [trackIds]. */
    suspend fun removeDownloaded(trackIds: Collection<String>) {
        val wanted = trackIds.distinct().toSet()
        if (wanted.isEmpty()) return
        val done = library.downloads().first()
            .filter { it.status == DownloadStatus.Done && it.track.id in wanted }
            .map { it.track.id }
        if (done.isNotEmpty()) removeTracks(done)
    }

    /** Size on disk of each finished download, in bytes. */
    suspend fun sizes(): Map<String, Long> = withContext(Dispatchers.IO) {
        val done = library.downloads().first().filter { it.status == DownloadStatus.Done }
        done.associate { item ->
            val id = item.track.id
            val bytes = if (id.matches(Regex("[A-Za-z0-9_-]+"))) {
                File(root, id).walkTopDown().filter { it.isFile }.sumOf { it.length() }
            } else {
                0L
            }
            id to bytes
        }
    }

    /** Removes several downloads at once: cancels the jobs, forgets the rows and deletes the files. */
    suspend fun removeTracks(trackIds: Collection<String>) {
        val unique = trackIds.distinct()
        if (unique.isEmpty()) return
        for (id in unique) work.cancelUniqueWork(workName(id))
        for (id in unique) library.deleteDownload(id)
        withContext(Dispatchers.IO) { for (id in unique) files.delete(id) }
    }

    /** Every download, whatever its state (in progress, failed or finished). */
    suspend fun allDownloads(): List<String> = library.downloads().first().map { it.track.id }

    /** Removes the downloads of every track of the library. */
    suspend fun removeAll() = removeTracks(allDownloads())

    /** Removes the downloads attached to a playlist. Songs stay in the playlist. */
    suspend fun removePlaylistDownloads(playlistId: Long) {
        val trackIds = library.entries(playlistId).map { it.trackId }.toSet()
        if (trackIds.isEmpty()) return
        removeTracks(allDownloads().filter { it in trackIds })
    }

    /**
     * Downloads the missing tracks of a playlist whose automatic download is on.
     * Returns how many tracks were requested.
     */
    suspend fun syncAutoDownload(playlistId: Long): Int {
        val playlist = library.playlist(playlistId) ?: return 0
        if (!playlist.autoDownload) return 0
        return requestMissingFor(playlistId)
    }

    /** Same for every playlist with automatic download on. Returns how many tracks were requested. */
    suspend fun syncAllAutoDownloads(): Int {
        var total = 0
        for (playlist in library.autoDownloadPlaylists()) total += requestMissingFor(playlist.id)
        return total
    }

    private suspend fun requestMissingFor(playlistId: Long): Int {
        val tracks = library.entries(playlistId).mapNotNull { library.track(it.trackId) }
        if (tracks.isEmpty()) return 0
        val states = library.downloads().first().associate { it.track.id to it.status }
        val missing = autoDownloadCandidates(tracks, states)
        if (missing.isNotEmpty()) request(missing)
        return missing.size
    }

    private fun workName(trackId: String) = "download-$trackId"
}

class DownloadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val trackId = inputData.getString(TRACK_ID) ?: return@withContext Result.failure()
        val library = applicationContext.graph.library
        val files = applicationContext.graph.offlineFiles
        try {
            files.download(trackId) { progress ->
                ensureActive()
                runBlocking { library.updateDownload(trackId, DownloadStatus.Pending, progress) }
            }
            // Removed by the user while it was finishing.
            if (library.updateDownload(trackId, DownloadStatus.Done, 1f) == 0) {
                files.delete(trackId)
            } else {
                saveLyrics(library.track(trackId))
            }
            Result.success()
        } catch (error: IOException) {
            if (error !is StreamUnavailableException && runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                library.updateDownload(trackId, DownloadStatus.Failed, 0f)
                Result.failure()
            }
        }
    }

    /** Optional: the download is complete without them, and opening the lyrics tries again. */
    private suspend fun saveLyrics(track: Track?) {
        try {
            if (track != null) applicationContext.graph.lyrics.load(track)
        } catch (_: IOException) {
        }
    }

    companion object {
        const val TRACK_ID = "trackId"
        private const val MAX_RETRIES = 4
    }
}
