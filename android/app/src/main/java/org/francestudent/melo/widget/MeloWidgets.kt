package org.francestudent.melo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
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
 * State and drawing of the home-screen widgets ("En lecture", "En lecture grand" and
 * "Écoutés récemment").
 *
 * The playback service calls [updateNowPlaying] at each change of title or state and about
 * once a second while playing (only the progress bar is redrawn then), and [refreshAll]
 * once a play is added to the history. Everything is stored in the "widget_state"
 * preferences file: no database access is needed to draw the widgets.
 * The colors follow the theme in use: the widgets listen to the "appearance" preferences
 * and redraw themselves when it changes ([refreshTheme]).
 */
object MeloWidgets {
    private const val PREFS = "widget_state"
    private const val APPEARANCE_PREFS = "appearance"
    private const val KEY_TRACK = "track"
    private const val KEY_RECENTS = "recents"
    private const val RECENTS_TILES = 4
    private const val LARGE_RECENTS = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private var appearanceListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    private class TileIds(val tile: Int, val cover: Int, val title: Int, val artist: Int)
    private class LargeRowIds(val container: Int, val cover: Int, val title: Int, val artist: Int, val play: Int)

    private val tiles = arrayOf(
        TileIds(R.id.widget_recent_0, R.id.widget_recent_cover_0, R.id.widget_recent_title_0, R.id.widget_recent_artist_0),
        TileIds(R.id.widget_recent_1, R.id.widget_recent_cover_1, R.id.widget_recent_title_1, R.id.widget_recent_artist_1),
        TileIds(R.id.widget_recent_2, R.id.widget_recent_cover_2, R.id.widget_recent_title_2, R.id.widget_recent_artist_2),
        TileIds(R.id.widget_recent_3, R.id.widget_recent_cover_3, R.id.widget_recent_title_3, R.id.widget_recent_artist_3),
    )

    private val largeRows = arrayOf(
        LargeRowIds(
            R.id.widget_large_recent_0, R.id.widget_large_recent_cover_0,
            R.id.widget_large_recent_title_0, R.id.widget_large_recent_artist_0, R.id.widget_large_recent_play_0,
        ),
        LargeRowIds(
            R.id.widget_large_recent_1, R.id.widget_large_recent_cover_1,
            R.id.widget_large_recent_title_1, R.id.widget_large_recent_artist_1, R.id.widget_large_recent_play_1,
        ),
        LargeRowIds(
            R.id.widget_large_recent_2, R.id.widget_large_recent_cover_2,
            R.id.widget_large_recent_title_2, R.id.widget_large_recent_artist_2, R.id.widget_large_recent_play_2,
        ),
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
     * When only the position changed (called once a second while playing), only the progress
     * bar is updated, not the whole widget.
     */
    fun updateNowPlaying(
        context: Context,
        track: Track?,
        isPlaying: Boolean,
        elapsedMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        val app = context.applicationContext
        ensureAppearanceListener(app)
        val prefs = preferences(app)
        val previous = currentTrack(app)
        if (track == null) {
            prefs.edit { remove(KEY_TRACK) }
            if (previous != null) renderAllNowPlaying(app)
            return
        }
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
        val sameTrack = previous != null &&
            previous.id == state.id && previous.title == state.title && previous.artist == state.artist &&
            previous.artworkUrl == state.artworkUrl && previous.isPlaying == state.isPlaying &&
            previous.durationMs == state.durationMs
        if (sameTrack && previous != null && kotlin.math.abs(state.elapsedMs - previous.elapsedMs) < 900L) return
        prefs.edit { putString(KEY_TRACK, WidgetState.trackToJson(state)) }
        if (sameTrack) {
            updateProgress(app, state)
        } else {
            renderAllNowPlaying(app)
        }
    }

    /** Reads the history again and redraws all the widgets (call after a play is recorded). */
    fun refreshAll(context: Context) {
        val app = context.applicationContext
        ensureAppearanceListener(app)
        scope.launch {
            runCatching { refreshRecents(app) }
            onMain {
                renderRecentsWidgetsFor(app)
                renderAllNowPlaying(app)
            }
        }
    }

    /** Redraws all the widgets with the theme in use (called when the appearance changes). */
    fun refreshTheme(context: Context) {
        val app = context.applicationContext
        ensureAppearanceListener(app)
        onMain {
            renderRecentsWidgetsFor(app)
            renderAllNowPlaying(app)
        }
    }

    /** Blocking read of the history into the preferences (recent tracks, most recent first). */
    suspend fun refreshRecents(context: Context) {
        val history = context.graph.library.allHistory()
        val recents = WidgetState.recentsOf(history.map { it.track })
        preferences(context).edit { putString(KEY_RECENTS, WidgetState.recentsToJson(recents)) }
    }

    /** Listens to the appearance preferences: any theme, accent or mode change redraws the widgets. */
    @Synchronized
    private fun ensureAppearanceListener(context: Context) {
        if (appearanceListener != null) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(APPEARANCE_PREFS, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key.startsWith("appearance.")) refreshTheme(app)
        }
        appearanceListener = listener
        prefs.registerOnSharedPreferenceChangeListener(listener)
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
        ensureAppearanceListener(app)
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
        ensureAppearanceListener(app)
        onMain {
            val am = manager ?: AppWidgetManager.getInstance(app)
            val ids = widgetIds
                ?: am.getAppWidgetIds(ComponentName(app, NowPlayingWidgetProvider::class.java))
            if (ids.isNotEmpty()) renderNowPlayingWidgets(app, am, ids)
        }
    }

    /** Large "En lecture" widget: controls and the last three tracks. */
    fun renderLarge(context: Context, manager: AppWidgetManager? = null, widgetIds: IntArray? = null) {
        val app = context.applicationContext
        ensureAppearanceListener(app)
        onMain {
            val am = manager ?: AppWidgetManager.getInstance(app)
            val ids = widgetIds
                ?: am.getAppWidgetIds(ComponentName(app, NowPlayingLargeWidgetProvider::class.java))
            if (ids.isNotEmpty()) renderLargeWidgets(app, am, ids)
        }
    }

    fun renderRecents(context: Context, manager: AppWidgetManager? = null, widgetIds: IntArray? = null) {
        val app = context.applicationContext
        ensureAppearanceListener(app)
        onMain {
            val am = manager ?: AppWidgetManager.getInstance(app)
            val ids = widgetIds
                ?: am.getAppWidgetIds(ComponentName(app, RecentsWidgetProvider::class.java))
            if (ids.isNotEmpty()) renderRecentsWidgets(app, am, ids)
        }
    }

    private fun renderAllNowPlaying(context: Context) {
        onMain {
            val am = AppWidgetManager.getInstance(context)
            val mediumIds = am.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java))
            if (mediumIds.isNotEmpty()) renderNowPlayingWidgets(context, am, mediumIds)
            val largeIds = am.getAppWidgetIds(ComponentName(context, NowPlayingLargeWidgetProvider::class.java))
            if (largeIds.isNotEmpty()) renderLargeWidgets(context, am, largeIds)
        }
    }

    private fun renderNowPlayingWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val palette = WidgetTheme.palette(context)
        val track = currentTrack(context)
        for (widgetId in ids) {
            if (track == null) {
                manager.updateAppWidget(widgetId, emptyViews(context, manager, widgetId, palette, 300, 150))
                continue
            }
            val compact = isCompact(manager, widgetId)
            val layout = if (compact) R.layout.widget_now_playing_compact else R.layout.widget_now_playing
            val views = RemoteViews(context.packageName, layout)
            applyPlayer(
                views, context, manager, widgetId, palette, track,
                defaultW = if (compact) 200 else 300,
                defaultH = if (compact) 64 else 150,
                buttonDp = if (compact) 36 else 38,
                compact = compact,
            )
            manager.updateAppWidget(widgetId, views)
            loadTrackCover(
                context, manager, widgetId, track, layout,
                NowPlayingWidgetProvider::class.java, if (compact) 48 else 88,
            )
        }
    }

    private fun renderLargeWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val palette = WidgetTheme.palette(context)
        val track = currentTrack(context)
        val allRecents = recents(context)
        for (widgetId in ids) {
            if (track == null) {
                manager.updateAppWidget(widgetId, emptyViews(context, manager, widgetId, palette, 320, 300))
                continue
            }
            val views = RemoteViews(context.packageName, R.layout.widget_now_playing_large)
            applyPlayer(
                views, context, manager, widgetId, palette, track,
                defaultW = 320, defaultH = 300, buttonDp = 38, compact = false,
            )
            val rows = allRecents.filter { it.id != track.id }.take(LARGE_RECENTS)
            views.setInt(R.id.widget_large_divider, "setBackgroundColor", palette.outline)
            views.setTextViewText(R.id.widget_large_recents_title, context.getString(R.string.widget_recents_title))
            views.setTextColor(R.id.widget_large_recents_title, palette.accent)
            val hasRecents = rows.isNotEmpty()
            views.setViewVisibility(R.id.widget_large_divider, if (hasRecents) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_large_recents_title, if (hasRecents) View.VISIBLE else View.GONE)
            for (index in 0 until LARGE_RECENTS) {
                val row = largeRows[index]
                val recent = rows.getOrNull(index)
                if (recent == null) {
                    views.setViewVisibility(row.container, View.GONE)
                    continue
                }
                views.setViewVisibility(row.container, View.VISIBLE)
                views.setTextViewText(row.title, recent.title)
                views.setTextColor(row.title, palette.text)
                views.setTextViewText(row.artist, recent.artist)
                views.setTextColor(row.artist, palette.secondary)
                views.setInt(row.play, "setColorFilter", palette.accent)
                views.setOnClickPendingIntent(row.container, playIntent(context, widgetId, index, recent))
                loadLargeRecentCover(context, manager, widgetId, recent, index)
            }
            manager.updateAppWidget(widgetId, views)
            loadTrackCover(
                context, manager, widgetId, track, R.layout.widget_now_playing_large,
                NowPlayingLargeWidgetProvider::class.java, 92,
            )
        }
    }

    private fun renderRecentsWidgetsFor(context: Context) {
        val am = AppWidgetManager.getInstance(context)
        val ids = am.getAppWidgetIds(ComponentName(context, RecentsWidgetProvider::class.java))
        if (ids.isNotEmpty()) renderRecentsWidgets(context, am, ids)
    }

    private fun renderRecentsWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val palette = WidgetTheme.palette(context)
        val density = context.resources.displayMetrics.density
        val recents = recents(context).take(RECENTS_TILES)
        for (widgetId in ids) {
            val (width, height) = widgetSizePx(context, manager, widgetId, 300, 140)
            val views = RemoteViews(context.packageName, R.layout.widget_recents)
            views.setImageViewBitmap(R.id.widget_background, WidgetTheme.backgroundBitmap(palette, width, height, density))
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context, widgetId))
            views.setTextViewText(R.id.widget_recents_header, context.getString(R.string.widget_recents_title))
            views.setTextColor(R.id.widget_recents_header, palette.accent)
            if (recents.isEmpty()) {
                views.setViewVisibility(R.id.widget_recents_row, View.GONE)
                views.setViewVisibility(R.id.widget_recents_empty, View.VISIBLE)
                views.setTextViewText(R.id.widget_recents_empty_title, context.getString(R.string.widget_empty_title))
                views.setTextColor(R.id.widget_recents_empty_title, palette.text)
                views.setTextViewText(R.id.widget_recents_empty_subtitle, context.getString(R.string.widget_empty_subtitle))
                views.setTextColor(R.id.widget_recents_empty_subtitle, palette.secondary)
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
                    views.setTextColor(ids.title, palette.text)
                    views.setTextViewText(ids.artist, recent.artist)
                    views.setTextColor(ids.artist, palette.secondary)
                    views.setOnClickPendingIntent(ids.tile, playIntent(context, widgetId, index, recent))
                    loadRecentCover(context, manager, widgetId, recent, index)
                }
            }
            manager.updateAppWidget(widgetId, views)
        }
    }

    /** Shared drawing of the player part (identical view ids in the compact, medium and large layouts). */
    private fun applyPlayer(
        views: RemoteViews,
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        palette: WidgetPalette,
        track: WidgetTrackState,
        defaultW: Int,
        defaultH: Int,
        buttonDp: Int,
        compact: Boolean,
    ) {
        val density = context.resources.displayMetrics.density
        val (width, height) = widgetSizePx(context, manager, widgetId, defaultW, defaultH)
        views.setImageViewBitmap(R.id.widget_background, WidgetTheme.backgroundBitmap(palette, width, height, density))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, widgetId))
        views.setTextViewText(R.id.widget_title, track.title)
        views.setTextColor(R.id.widget_title, palette.text)
        views.setTextViewText(R.id.widget_artist, track.artist)
        views.setTextColor(R.id.widget_artist, palette.secondary)
        views.setImageViewBitmap(
            R.id.widget_toggle_bg,
            WidgetTheme.buttonBitmap(palette, (buttonDp * density).toInt().coerceAtLeast(8), density),
        )
        views.setImageViewResource(
            R.id.widget_toggle_icon,
            if (track.isPlaying) R.drawable.widget_ic_pause_dark else R.drawable.widget_ic_play_dark,
        )
        views.setInt(R.id.widget_toggle_icon, "setColorFilter", palette.onAccent)
        views.setContentDescription(
            R.id.widget_toggle,
            context.getString(if (track.isPlaying) R.string.widget_action_pause else R.string.widget_action_play),
        )
        views.setOnClickPendingIntent(R.id.widget_toggle, actionIntent(context, widgetId, WidgetIntents.ACTION_TOGGLE, 1))
        views.setInt(R.id.widget_next, "setColorFilter", palette.text)
        views.setOnClickPendingIntent(R.id.widget_next, actionIntent(context, widgetId, WidgetIntents.ACTION_NEXT, 2))
        if (!compact) {
            views.setTextViewText(
                R.id.widget_status,
                context.getString(if (track.isPlaying) R.string.widget_status_playing else R.string.widget_status_paused),
            )
            views.setTextColor(R.id.widget_status, palette.accent)
            views.setInt(R.id.widget_prev, "setColorFilter", palette.text)
            views.setOnClickPendingIntent(R.id.widget_prev, actionIntent(context, widgetId, WidgetIntents.ACTION_PREVIOUS, 3))
            if (track.durationMs > 0L) {
                val progress = ((track.elapsedMs.toDouble() / track.durationMs) * 1000.0).toInt().coerceIn(0, 1000)
                views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
                views.setProgressBar(R.id.widget_progress, 1000, progress, false)
            } else {
                views.setViewVisibility(R.id.widget_progress, View.GONE)
            }
            tintProgress(views, palette)
        }
    }

    /** Progress bar colors, when the launcher supports colored tints (Android 12+). */
    private fun tintProgress(views: RemoteViews, palette: WidgetPalette) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                views.setColorInt(R.id.widget_progress, "setProgressTintList", palette.accent, 0)
                views.setColorInt(R.id.widget_progress, "setProgressBackgroundTintList", palette.outline, 0)
            }
        }
    }

    /** Updates only the progress bar, once a second while a track is playing. */
    private fun updateProgress(context: Context, state: WidgetTrackState) {
        val progress = if (state.durationMs > 0L) {
            ((state.elapsedMs.toDouble() / state.durationMs) * 1000.0).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        onMain {
            val manager = AppWidgetManager.getInstance(context)
            val mediumIds = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidgetProvider::class.java))
            for (widgetId in mediumIds) {
                if (isCompact(manager, widgetId)) continue
                val partial = RemoteViews(context.packageName, R.layout.widget_now_playing)
                if (state.durationMs > 0L) {
                    partial.setViewVisibility(R.id.widget_progress, View.VISIBLE)
                    partial.setProgressBar(R.id.widget_progress, 1000, progress, false)
                } else {
                    partial.setViewVisibility(R.id.widget_progress, View.GONE)
                }
                manager.partiallyUpdateAppWidget(widgetId, partial)
            }
            val largeIds = manager.getAppWidgetIds(ComponentName(context, NowPlayingLargeWidgetProvider::class.java))
            for (widgetId in largeIds) {
                val partial = RemoteViews(context.packageName, R.layout.widget_now_playing_large)
                if (state.durationMs > 0L) {
                    partial.setViewVisibility(R.id.widget_progress, View.VISIBLE)
                    partial.setProgressBar(R.id.widget_progress, 1000, progress, false)
                } else {
                    partial.setViewVisibility(R.id.widget_progress, View.GONE)
                }
                manager.partiallyUpdateAppWidget(widgetId, partial)
            }
        }
    }

    private fun emptyViews(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        palette: WidgetPalette,
        defaultW: Int,
        defaultH: Int,
    ): RemoteViews {
        val density = context.resources.displayMetrics.density
        val (width, height) = widgetSizePx(context, manager, widgetId, defaultW, defaultH)
        val views = RemoteViews(context.packageName, R.layout.widget_empty)
        views.setImageViewBitmap(R.id.widget_background, WidgetTheme.backgroundBitmap(palette, width, height, density))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, widgetId))
        views.setInt(R.id.widget_empty_icon, "setColorFilter", palette.accent)
        views.setTextViewText(R.id.widget_empty_title, context.getString(R.string.widget_empty_title))
        views.setTextColor(R.id.widget_empty_title, palette.text)
        views.setTextViewText(R.id.widget_empty_subtitle, context.getString(R.string.widget_empty_subtitle))
        views.setTextColor(R.id.widget_empty_subtitle, palette.secondary)
        return views
    }

    /** Size of the widget in pixels, from its current options (or the given default size in dp). */
    private fun widgetSizePx(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        defaultWidthDp: Int,
        defaultHeightDp: Int,
    ): Pair<Int, Int> {
        val density = context.resources.displayMetrics.density
        val options = manager.getAppWidgetOptions(widgetId)
        val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: defaultWidthDp
        val heightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).takeIf { it > 0 } ?: defaultHeightDp
        val width = (widthDp * density).toInt().coerceIn(1, 2400)
        val height = (heightDp * density).toInt().coerceIn(1, 2400)
        return width to height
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
        provider: Class<*>,
        sideDp: Int,
    ) {
        val url = track.artworkUrl ?: return
        val side = (sideDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
        scope.launch {
            val bitmap = WidgetCovers.load(context, url, side) ?: return@launch
            onMain {
                if (currentTrack(context)?.id != track.id) return@onMain
                if (!hasWidget(context, manager, provider, widgetId)) return@onMain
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

    private fun loadLargeRecentCover(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        recent: WidgetRecent,
        index: Int,
    ) {
        val url = recent.artworkUrl ?: return
        val side = (38 * context.resources.displayMetrics.density).toInt().coerceAtLeast(48)
        scope.launch {
            val bitmap = WidgetCovers.load(context, url, side) ?: return@launch
            onMain {
                val track = currentTrack(context)
                val expected = recents(context).filter { it.id != track?.id }.take(LARGE_RECENTS).getOrNull(index)
                if (expected?.id != recent.id) return@onMain
                if (!hasWidget(context, manager, NowPlayingLargeWidgetProvider::class.java, widgetId)) return@onMain
                val partial = RemoteViews(context.packageName, R.layout.widget_now_playing_large)
                partial.setImageViewBitmap(largeRows[index].cover, bitmap)
                manager.partiallyUpdateAppWidget(widgetId, partial)
            }
        }
    }

    private fun hasWidget(context: Context, manager: AppWidgetManager, provider: Class<*>, widgetId: Int): Boolean =
        manager.getAppWidgetIds(ComponentName(context, provider)).contains(widgetId)

    // MARK: - Pending intents (request codes spaced by 32 per widget: 0 open, 1-3 actions, 8-11 tracks)

    private fun openApp(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, widgetId * 32, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(context: Context, widgetId: Int, action: String, slot: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, widgetId * 32 + slot, intent,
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
            context, widgetId * 32 + 8 + slot, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }
}
