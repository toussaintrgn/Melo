package org.francestudent.melo.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * Large "En lecture" widget: current track, controls and the last three tracks (iOS systemLarge).
 * Its state is written by [MeloWidgets.updateNowPlaying] from the playback service.
 */
class NowPlayingLargeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        MeloWidgets.renderLarge(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        MeloWidgets.renderLarge(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onEnabled(context: Context) {
        MeloWidgets.renderLarge(context)
    }
}
