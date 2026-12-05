package com.cedrickgd.morgenbriefing.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.cedrickgd.morgenbriefing.notify.runAsync

/**
 * The home-screen widget: the weather at home and the top three stories, from what the app has
 * already loaded. The system calls in when a widget is placed, resized or the phone restarted;
 * everything else is the app's doing ([WidgetUpdater], [WidgetWorker]). What it shows is decided
 * in [WidgetContents], what fits a size in [WidgetFit], how it looks in [WidgetViews].
 */
class BriefingWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Also after a restart or an app update, should the schedule have been lost.
        schedule(context)
        refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle?) =
        refresh(context)

    override fun onEnabled(context: Context) = schedule(context)

    /** The last widget is gone: nothing is loaded in the background for it any more. */
    override fun onDisabled(context: Context) {
        try {
            WidgetWorker.cancel(context)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Could not cancel the widget refresh", e)
        }
    }

    private fun refresh(context: Context) = runAsync(context, TAG) { WidgetUpdater.update(context) }

    private fun schedule(context: Context) {
        try {
            WidgetWorker.schedule(context)
        } catch (e: IllegalStateException) {
            // WorkManager not initialised (should not happen with the default initializer).
            Log.w(TAG, "Could not schedule the widget refresh", e)
        }
    }

    private companion object {
        const val TAG = "BriefingWidget"
    }
}
