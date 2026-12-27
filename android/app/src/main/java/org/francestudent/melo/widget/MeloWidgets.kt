package org.francestudent.melo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.francestudent.melo.MainActivity
import org.francestudent.melo.R
import org.francestudent.melo.graph
import org.francestudent.melo.model.Track

/**
 * State and drawing of the home-screen widgets ("En lecture" and "Écoutés récemment").
 *
 * The playback service calls [updateNowPlaying] at each change of title or state, and
 * [refreshAll] once a play is added to the history. Everything is stored in the
 * "widget_state" preferences file: no database access is needed to draw the widgets.
 */
object MeloWidgets {
    private const val PREFS = "widget_state"
    private const val KEY_TRACK = "track"
    private const val KEY_RECENTS = "recents"
    private const val RECENTS_TILES = 4

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())

    private class TileIds(val tile: Int, val cover: Int, val title: Int, val artist: Int)

    private val tiles = arrayOf(
        TileIds(R.id.widget_recent_0, R.id.widget_recent_cover_0, R.id.widget_recent_title_0, R.id.widget_recent_artist_0),
        TileIds(R.id.widget_recent_1, R.id.widget_recent_cover_1, R.id.widget_recent_title_1, R.id.widget_recent_artist_1),
        TileIds(R.id.widget_recent_2, R.id.widget_recent_cover_2, R.id.widget_recent_title_2, R.id.widget_recent_artist_2),
        TileIds(R.id.widget_recent_3, R.id.widget_recent_cover_3, R.id.widget_recent_title_3, R.id.widget_recent_artist_3),
    )

    // MARK: - State

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun currentTrack(context: Context): WidgetTrackState? =
        WidgetState.trackFromJson(preferences(context).getString(KEY_TRACK, null))

    fun recents(context: Context): List<WidgetRecent> =
        WidgetState.recentsFromJson(preferences(context).getString(KEY_RECENTS, null))

    /**
     * Saves the track shown by the widget and redraws it. [track] = null shows the empty state.
     * [elapsedMs] and [durationMs] fill the progress bar when known (0 hides it).
     */
    fun updateNowPlaying(
        context: Context,
        track: Track?,
        isPlaying: Boolean,
        elapsedMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        val app = context.applicationContext
        val prefs = preferences(app)
        if (track == null) {
            prefs.edit { remove(KEY_TRACK) }
        } else {
            val duration = when {
                durationMs > 0L -> durationMs
                else -> track.durationSeconds?.times(1000L) ?: 0L
            }
            val state = WidgetTrackState(
                id = track.id,
                title = track.title,
                artist = track.artistName,
                artworkUrl = track.artworkUrl,
                isPlaying = isPlaying,
                elapsedMs = elapsedMs.coerceIn(0L, duration),
                durationMs = duration,
                updatedAt = System.currentTimeMillis(),
            )
            prefs.edit { putString(KEY_TRACK, WidgetState.trackToJson(state)) }
        }
        renderNowPlaying(app)
    }

    /** Reads the history again and redraws both widgets (call after a play is recorded). */
    fun refreshAll(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching { refreshRecents(app) }
            onMain {
                renderRecents(app)
                renderNowPlaying(app)
            }
        }
    }

    /** Blocking read of the history into the preferences (recent tracks, most recent first). */
    suspend fun refreshRecents(context: Context) {
        val history = context.graph.library.allHistory()
        val recents = WidgetState.recentsOf(history.map { it.track })
        preferences(context).edit { putString(KEY_RECENTS, WidgetState.recentsToJson(recents)) }
    }

    // MARK: - Provider entry points

    /** Called by the recents provider: draws the saved list, then reads the history again. */
    fun onRecentsUpdate(
        context: Context,
        manager: AppWidgetManager,
        widgetIds: IntArray,
        onDone: () -> Unit = {},
    ) {
        val app = context.applicationContext
        if (widgetIds.isEmpty()) {
            onDone()
            return
        }
        renderRecents(app, manager, widgetIds)
        scope.launch {
            runCatching { refreshRecents(app) }
            onMain {
                try {
                    renderRecents(app, manager, widgetIds)
                } finally {
                    onDone()
                }
            }
        }
    }

    // MARK: - Drawing

    fun renderNowPlaying(context: Context, manager: AppWidgetManager? = null, widgetIds: IntArray? = null) {
        val app = context.applicationContext
        onMain {
            val am = manager ?: AppWidgetManager.getInstance(app)
            val ids = widgetIds
                ?: am.getAppWidgetIds(ComponentName(app, NowPlayingWidgetProvider::class.java))
            if (ids.isNotEmpty()) renderNowPlayingWidgets(app, am, ids)
        }
    }

    fun renderRecents(context: Context, manager: AppWidgetManager? = null, widgetIds: IntArray? = null) {
        val app = context.applicationContext
        onMain {
            val am = manager ?: AppWidgetManager.getInstance(app)
            val ids = widgetIds
                ?: am.getAppWidgetIds(ComponentName(app, RecentsWidgetProvider::class.java))
            if (ids.isNotEmpty()) renderRecentsWidgets(app, am, ids)
        }
    }

    private fun renderNowPlayingWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val track = currentTrack(context)
        for (widgetId in ids) {
            if (track == null) {
                manager.updateAppWidget(widgetId, emptyViews(context, widgetId))
                continue
            }
            val compact = isCompact(manager, widgetId)
            val layout = if (compact) R.layout.widget_now_playing_compact else R.layout.widget_now_playing
            manager.updateAppWidget(widgetId, trackViews(context, widgetId, track, compact, layout))
            loadTrackCover(context, manager, widgetId, track, layout, if (compact) 48 else 88)
        }
    }

    private fun renderRecentsWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val recents = recents(context).take(RECENTS_TILES)
        for (widgetId in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_recents)
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context, widgetId))
            views.setTextViewText(R.id.widget_recents_header, context.getString(R.string.widget_recents_title))
            if (recents.isEmpty()) {
                views.setViewVisibility(R.id.widget_recents_row, View.GONE)
                views.setViewVisibility(R.id.widget_recents_empty, View.VISIBLE)
                views.setTextViewText(R.id.widget_recents_empty_title, context.getString(R.string.widget_empty_title))
                views.setTextViewText(R.id.widget_recents_empty_subtitle, context.getString(R.string.widget_empty_subtitle))
            } else {
                views.setViewVisibility(R.id.widget_recents_row, View.VISIBLE)
                views.setViewVisibility(R.id.widget_recents_empty, View.GONE)
                for (index in 0 until RECENTS_TILES) {
                    val ids = tiles[index]
                    val recent = recents.getOrNull(index)
                    if (recent == null) {
                        views.setViewVisibility(ids.tile, View.GONE)
                        continue
                    }
                    views.setViewVisibility(ids.tile, View.VISIBLE)
                    views.setTextViewText(ids.title, recent.title)
                    views.setTextViewText(ids.artist, recent.artist)
                    views.setOnClickPendingIntent(ids.tile, playIntent(context, widgetId, index, recent))
                    loadRecentCover(context, manager, widgetId, recent, index)
                }
            }
            manager.updateAppWidget(widgetId, views)
        }
    }

    private fun trackViews(
        context: Context,
        widgetId: Int,
        track: WidgetTrackState,
        compact: Boolean,
        layout: Int,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layout)
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, widgetId))
        views.setTextViewText(R.id.widget_title, track.title)
        views.setTextViewText(R.id.widget_artist, track.artist)
        views.setImageViewResource(
            R.id.widget_toggle,
            if (track.isPlaying) R.drawable.widget_ic_pause_dark else R.drawable.widget_ic_play_dark,
        )
        views.setContentDescription(
            R.id.widget_toggle,
            context.getString(if (track.isPlaying) R.string.widget_action_pause else R.string.widget_action_play),
        )
        views.setOnClickPendingIntent(R.id.widget_toggle, actionIntent(context, widgetId, WidgetIntents.ACTION_TOGGLE, 1))
        views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, widgetId, WidgetIntents.ACTION_NEXT, 2))
        if (!compact) {
            views.setTextViewText(
                R.id.widget_status,
                context.getString(if (track.isPlaying) R.string.widget_status_playing else R.string.widget_status_paused),
            )
            views.setOnClickPendingIntent(R.id.widget_prev, actionIntent(context, widgetId, WidgetIntents.ACTION_PREVIOUS, 3))
            if (track.durationMs > 0L) {
                val progress = ((track.elapsedMs.toDouble() / track.durationMs) * 1000.0).toInt().coerceIn(0, 1000)
                views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
                views.setProgressBar(R.id.widget_progress, 1000, progress, false)
            } else {
                views.setViewVisibility(R.id.widget_progress, View.GONE)
            }
        }
        return views
    }

    private fun emptyViews(context: Context, widgetId: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_empty)
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, widgetId))
        views.setTextViewText(R.id.widget_empty_title, context.getString(R.string.widget_empty_title))
        views.setTextViewText(R.id.widget_empty_subtitle, context.getString(R.string.widget_empty_subtitle))
        return views
    }

    /** Medium layout when the widget is at least about 4x2 cells, compact layout otherwise. */
    private fun isCompact(manager: AppWidgetManager, widgetId: Int): Boolean {
        val options = manager.getAppWidgetOptions(widgetId)
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        if (width <= 0 && height <= 0) return false
        return width < 230 || height < 110
    }

    // MARK: - Covers (loaded after the texts, never on the main thread)

    private fun loadTrackCover(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        track: WidgetTrackState,
        layout: Int,
        sideDp: Int,
    ) {
        val url = track.artworkUrl ?: return
        val side = (sideDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
        scope.launch {
            val bitmap = WidgetCovers.load(context, url, side) ?: return@launch
            onMain {
                if (currentTrack(context)?.id != track.id) return@onMain
                if (!hasWidget(context, manager, NowPlayingWidgetProvider::class.java, widgetId)) return@onMain
                val partial = RemoteViews(context.packageName, layout)
                partial.setImageViewBitmap(R.id.widget_cover, bitmap)
                manager.partiallyUpdateAppWidget(widgetId, partial)
            }
        }
    }

    private fun loadRecentCover(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        recent: WidgetRecent,
        index: Int,
    ) {
        val url = recent.artworkUrl ?: return
        val side = (56 * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
        scope.launch {
            val bitmap = WidgetCovers.load(context, url, side) ?: return@launch
            onMain {
                if (recents(context).getOrNull(index)?.id != recent.id) return@onMain
                if (!hasWidget(context, manager, RecentsWidgetProvider::class.java, widgetId)) return@onMain
                val partial = RemoteViews(context.packageName, R.layout.widget_recents)
                partial.setImageViewBitmap(tiles[index].cover, bitmap)
                manager.partiallyUpdateAppWidget(widgetId, partial)
            }
        }
    }

    private fun hasWidget(context: Context, manager: AppWidgetManager, provider: Class<*>, widgetId: Int): Boolean =
        manager.getAppWidgetIds(ComponentName(context, provider)).contains(widgetId)

    // MARK: - Pending intents

    private fun openApp(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, widgetId * 16, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(context: Context, widgetId: Int, action: String, slot: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, widgetId * 16 + slot, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun playIntent(context: Context, widgetId: Int, slot: Int, recent: WidgetRecent): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java)
            .setAction(WidgetIntents.ACTION_PLAY_TRACK)
            .putExtra(WidgetIntents.EXTRA_TRACK_ID, recent.id)
            .putExtra(WidgetIntents.EXTRA_TITLE, recent.title)
            .putExtra(WidgetIntents.EXTRA_ARTIST, recent.artist)
            .putExtra(WidgetIntents.EXTRA_ARTWORK, recent.artworkUrl)
            .putExtra(WidgetIntents.EXTRA_DURATION, recent.durationSeconds ?: 0)
        return PendingIntent.getBroadcast(
            context, widgetId * 16 + 4 + slot, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }
}
