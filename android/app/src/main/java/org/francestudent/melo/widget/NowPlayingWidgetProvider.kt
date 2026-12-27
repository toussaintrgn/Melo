package org.francestudent.melo.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * Widget "En lecture": current track, cover, play/pause and next.
 * Its state is written by [MeloWidgets.updateNowPlaying] from the playback service.
 */
class NowPlayingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        MeloWidgets.renderNowPlaying(context, appWidgetManager, appWidgetIds)
    }

    /** Resize between 4x1 (compact) and 4x2 (medium): switch to the matching layout. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        MeloWidgets.renderNowPlaying(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onEnabled(context: Context) {
        MeloWidgets.renderNowPlaying(context)
    }
}
