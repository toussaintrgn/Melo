package org.francestudent.melo.playback

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import org.francestudent.melo.MainActivity
import org.francestudent.melo.R
import org.francestudent.melo.data.PlaylistSummary

/** What a shortcut asks the app to do. Also follows the Siri intents of the iOS app. */
sealed interface ShortcutRequest {
    /** Liked songs, in random order. */
    data object Favorites : ShortcutRequest

    /** A playlist of the library, in its order. */
    data class Playlist(val playlistId: Long) : ShortcutRequest

    /** Radio built from the current or last played track. */
    data object Radio : ShortcutRequest

    /** Library tab, to choose a playlist. */
    data object Library : ShortcutRequest
}

/**
 * App shortcuts (long press on the icon), equivalent of Siri and Shortcuts on iOS:
 * liked songs, a radio, and one dynamic shortcut per playlist.
 */
object AppShortcuts {
    const val ACTION_PLAY_FAVORITES = "org.francestudent.melo.action.PLAY_FAVORITES"
    const val ACTION_PLAY_PLAYLIST = "org.francestudent.melo.action.PLAY_PLAYLIST"
    const val ACTION_OPEN_RADIO = "org.francestudent.melo.action.OPEN_RADIO"
    const val ACTION_OPEN_LIBRARY = "org.francestudent.melo.action.OPEN_LIBRARY"
    const val EXTRA_PLAYLIST_ID = "org.francestudent.melo.extra.PLAYLIST_ID"

    /** Shortcuts declared in res/xml/shortcuts.xml. */
    private const val STATIC_COUNT = 3

    /** At most this many playlists get their own shortcut. */
    private const val MAX_PLAYLISTS = 4

    private const val PLAYLIST_ID_PREFIX = "playlist-"

    /** Reads the shortcut that launched the activity, if any. */
    fun resolve(intent: Intent?): ShortcutRequest? = when (val action = intent?.action) {
        ACTION_PLAY_FAVORITES -> ShortcutRequest.Favorites
        ACTION_PLAY_PLAYLIST -> {
            val id = intent.getLongExtra(EXTRA_PLAYLIST_ID, -1L)
            if (id > 0) ShortcutRequest.Playlist(id) else ShortcutRequest.Library
        }
        ACTION_OPEN_RADIO -> ShortcutRequest.Radio
        ACTION_OPEN_LIBRARY -> ShortcutRequest.Library
        else -> null
    }

    /** Replaces the playlist shortcuts; the first playlists of the library come first. */
    fun update(context: Context, playlists: List<PlaylistSummary>) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        runCatching {
            val room = (manager.maxShortcutCountPerActivity - STATIC_COUNT).coerceAtLeast(0)
            val chosen = playlists.take(minOf(MAX_PLAYLISTS, room))
            val shortcuts = chosen.mapIndexed { index, playlist ->
                ShortcutInfo.Builder(context, PLAYLIST_ID_PREFIX + playlist.id)
                    .setShortLabel(playlist.name.take(25).ifBlank { context.getString(R.string.action_shortcut_playlist_short) })
                    .setLongLabel(playlist.name.take(50).ifBlank { context.getString(R.string.action_shortcut_playlist_long) })
                    .setIcon(Icon.createWithResource(context, R.drawable.ic_playlist))
                    .setIntent(
                        Intent(context, MainActivity::class.java)
                            .setAction(ACTION_PLAY_PLAYLIST)
                            .setData(Uri.parse("melo://playlist/${playlist.id}"))
                            .putExtra(EXTRA_PLAYLIST_ID, playlist.id)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    )
                    .setRank(index)
                    .build()
            }
            manager.setDynamicShortcuts(shortcuts)
        }
    }
}

