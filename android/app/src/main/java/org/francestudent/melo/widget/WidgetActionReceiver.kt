package org.francestudent.melo.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import org.francestudent.melo.MainActivity
import org.francestudent.melo.playback.PlaybackService

/** Commands sent by the buttons of the widgets. */
object WidgetIntents {
    const val ACTION_TOGGLE = "org.francestudent.melo.widget.ACTION_TOGGLE"
    const val ACTION_NEXT = "org.francestudent.melo.widget.ACTION_NEXT"
    const val ACTION_PREVIOUS = "org.francestudent.melo.widget.ACTION_PREVIOUS"
    const val ACTION_PLAY_TRACK = "org.francestudent.melo.widget.ACTION_PLAY_TRACK"

    const val EXTRA_TRACK_ID = "track_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_ARTIST = "artist"
    const val EXTRA_ARTWORK = "artwork"
    const val EXTRA_DURATION = "duration"
}

/**
 * Runs the command on the playback session, like the intents of the iOS widget (`MeloCommandBridge`).
 * The controller connects to [PlaybackService]; it starts the service when the app is closed.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        val action = intent.action ?: run {
            pending.finish()
            return
        }
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                try {
                    val controller = future.get()
                    try {
                        when (action) {
                            WidgetIntents.ACTION_TOGGLE -> {
                                if (controller.isPlaying) controller.pause() else {
                                    controller.prepare()
                                    controller.play()
                                }
                            }
                            WidgetIntents.ACTION_NEXT -> controller.seekToNextMediaItem()
                            WidgetIntents.ACTION_PREVIOUS -> controller.seekToPreviousMediaItem()
                            WidgetIntents.ACTION_PLAY_TRACK -> {
                                val item = mediaItemFrom(intent)
                                if (item != null) {
                                    controller.setMediaItem(item)
                                    controller.prepare()
                                    controller.play()
                                }
                            }
                        }
                    } finally {
                        controller.release()
                    }
                } catch (_: Exception) {
                    // Session not ready: the widget still opens the app on the main area.
                    if (action == WidgetIntents.ACTION_TOGGLE || action == WidgetIntents.ACTION_PLAY_TRACK) {
                        runCatching {
                            app.startActivity(
                                Intent(app, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                            )
                        }
                    }
                } finally {
                    pending.finish()
                }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    /** Rebuilds the item with the extras read by `TrackMediaItem.toTrack`. The service adds the stream URI. */
    private fun mediaItemFrom(intent: Intent): MediaItem? {
        val id = intent.getStringExtra(WidgetIntents.EXTRA_TRACK_ID)?.takeIf { it.isNotEmpty() } ?: return null
        val title = intent.getStringExtra(WidgetIntents.EXTRA_TITLE).orEmpty()
        val artist = intent.getStringExtra(WidgetIntents.EXTRA_ARTIST).orEmpty()
        val artwork = intent.getStringExtra(WidgetIntents.EXTRA_ARTWORK)?.takeIf { it.isNotBlank() }
        val duration = intent.getIntExtra(WidgetIntents.EXTRA_DURATION, 0)
        val extras = Bundle().apply {
            if (duration > 0) putInt("durationSeconds", duration)
            putString("artistId", null)
            putString("albumId", null)
            putBoolean("isExplicit", false)
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setArtworkUri(artwork?.let(Uri::parse))
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }
}
