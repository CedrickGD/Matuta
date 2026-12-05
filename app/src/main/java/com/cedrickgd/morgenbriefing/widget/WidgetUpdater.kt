package com.cedrickgd.morgenbriefing.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.compose.ui.graphics.toArgb
import com.cedrickgd.morgenbriefing.MorgenbriefingApp
import com.cedrickgd.morgenbriefing.container
import com.cedrickgd.morgenbriefing.data.BERLIN
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.ArticleStatus
import com.cedrickgd.morgenbriefing.ui.theme.resolveColorScheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

/**
 * Keeps the home-screen widgets in step with the app: reads what the app holds (the weather
 * snapshot, the feed's stories, the settings; nothing is fetched), builds the content and hands
 * the launcher its views. Called by the provider, by [WidgetWorker] and, while the app runs, by
 * [observe] whenever the weather, the stories or a setting changed.
 */
internal object WidgetUpdater {
    private const val TAG = "WidgetUpdater"

    /** A refresh changes several things in a row (weather, topic by topic, verdicts): one update after they settled. */
    private const val SETTLE_MS = 1_500L

    private val lock = Mutex()

    /** What the widgets show since the last update of this process; guarded by [lock]. */
    private var shown: Shown? = null

    private data class Shown(val content: WidgetContent, val look: WidgetLook, val fontScale: Float)

    /** The ids of the widgets on the home screen; empty when there is none. */
    fun widgetIds(context: Context): IntArray =
        try {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, BriefingWidget::class.java))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Widget service unavailable", e)
            IntArray(0)
        }

    /**
     * Updates every widget. Without [force] nothing is sent when the content is what the widgets
     * already show. Never throws: a widget that cannot be updated keeps what it shows.
     */
    suspend fun update(context: Context, force: Boolean = true) {
        val app = context.applicationContext
        try {
            lock.withLock {
                val ids = widgetIds(app)
                if (ids.isEmpty()) return
                val (content, look) = withContext(Dispatchers.Default) { read(app) }
                val next = Shown(content, look, app.resources.configuration.fontScale)
                if (!force && next == shown) return
                val manager = AppWidgetManager.getInstance(app)
                for (id in ids) manager.updateAppWidget(id, WidgetViews.build(app, content, look, manager.getAppWidgetOptions(id)))
                shown = next
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Widget update failed", e)
        }
    }

    /**
     * While the app's process lives: an update after every change of what the widget shows.
     * Changes that come in a row are taken together, but the update is never put off longer than
     * [SETTLE_MS]: the prefetcher reports a verdict every few hundred milliseconds for minutes
     * after a refresh, and waiting for a quiet moment would hold back the new stories that long.
     */
    fun observe(app: MorgenbriefingApp) {
        val container = app.container
        app.appScope.launch {
            merge(
                container.weather.latest.map { },
                container.news.state.map { it.topics }.distinctUntilChanged().map { },
                container.settings.settings.distinctUntilChanged().map { },
                container.history.state.map { },
                container.prefetcher.status.map { },
            ).conflate().collect {
                delay(SETTLE_MS)
                update(app, force = false)
            }
        }
    }

    private suspend fun read(context: Context): Pair<WidgetContent, WidgetLook> {
        val container = context.container
        val settings = container.settings.current()
        container.news.warm()
        container.history.warm()
        // A fresh process has not restored the kept verdicts yet: ask the store itself then.
        val status = { id: String ->
            container.prefetcher.statusOf(id).takeIf { it != ArticleStatus.UNKNOWN }
                ?: container.verdicts.verdictOf(id)
                ?: ArticleStatus.UNKNOWN
        }
        val content = WidgetContents.build(
            weather = container.weather.cached(),
            news = container.news.state.value.topics,
            settings = settings,
            history = container.history.state.value,
            status = status,
            now = ZonedDateTime.now(BERLIN),
        )
        return content to look(context, settings)
    }

    private fun look(context: Context, settings: AppSettings): WidgetLook = WidgetLook(
        accentLight = resolveColorScheme(context, settings.accent, dark = false).primary.toArgb(),
        accentDark = resolveColorScheme(context, settings.accent, dark = true).primary.toArgb(),
    )
}
