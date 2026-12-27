package org.francestudent.melo.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/**
 * Widget "Écoutés récemment": four last tracks, each tile plays its track.
 * Reads the history again on each update; [MeloWidgets.refreshAll] refreshes it after a play.
 */
class RecentsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        MeloWidgets.onRecentsUpdate(context, appWidgetManager, appWidgetIds) { pending.finish() }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        MeloWidgets.renderRecents(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onEnabled(context: Context) {
        MeloWidgets.renderRecents(context)
        MeloWidgets.refreshAll(context)
    }
}
