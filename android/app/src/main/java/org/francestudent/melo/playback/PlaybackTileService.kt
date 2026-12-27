package org.francestudent.melo.playback

import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import org.francestudent.melo.R

/**
 * Quick Settings button (equivalent of the Control Center button on iOS).
 * It connects to [PlaybackService] to read the state and toggles play/pause.
 */
class PlaybackTileService : TileService() {
    private var connection: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var listener: Player.Listener? = null

    /** The user tapped before the controller was ready: play/pause once connected. */
    private var pendingToggle = false

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
        connect()
    }

    override fun onStopListening() {
        disconnect()
        super.onStopListening()
    }

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val current = controller
        if (current != null) {
            toggle(current)
            updateTile()
        } else {
            pendingToggle = true
            connect()
        }
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun connect() {
        if (connection != null) return
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        connection = future
        future.addListener(
            {
                val ready = runCatching { future.get() }.getOrNull()
                if (ready == null) {
                    // The service could not start: keep the tile usable for a next tap.
                    if (connection === future) connection = null
                    pendingToggle = false
                    return@addListener
                }
                // Released while connecting.
                if (connection !== future) {
                    MediaController.releaseFuture(future)
                    return@addListener
                }
                controller = ready
                val changes = object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = updateTile()
                }
                listener = changes
                ready.addListener(changes)
                if (pendingToggle) {
                    pendingToggle = false
                    toggle(ready)
                }
                updateTile()
            },
            ContextCompat.getMainExecutor(this),
        )
    }

    private fun disconnect() {
        pendingToggle = false
        val current = controller
        val changes = listener
        if (current != null && changes != null) current.removeListener(changes)
        listener = null
        controller = null
        connection?.let { MediaController.releaseFuture(it) }
        connection = null
    }

    /** Same rule as the play button of the app: resume, or pause when playing. */
    private fun toggle(c: MediaController) {
        when {
            c.playbackState == Player.STATE_IDLE -> {
                c.prepare()
                c.play()
            }
            c.playbackState == Player.STATE_ENDED -> {
                c.seekToDefaultPosition()
                c.play()
            }
            c.playWhenReady -> c.pause()
            else -> c.play()
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val c = controller
        val playing = c != null && c.playWhenReady &&
            c.playbackState != Player.STATE_IDLE && c.playbackState != Player.STATE_ENDED
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(
            this,
            if (playing) R.drawable.action_tile_pause else R.drawable.action_tile_play,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = getString(R.string.action_tile_label)
            tile.subtitle = c?.mediaMetadata?.title?.toString()?.takeIf { it.isNotEmpty() }
        }
        tile.updateTile()
    }
}
