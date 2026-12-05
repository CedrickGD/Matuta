package com.cedrickgd.morgenbriefing.widget

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cedrickgd.morgenbriefing.AppContainer
import com.cedrickgd.morgenbriefing.container
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.PrefetchMode
import com.cedrickgd.morgenbriefing.data.model.Topics
import com.cedrickgd.morgenbriefing.notify.headlineCandidates
import com.cedrickgd.morgenbriefing.notify.verifyHeadlineCandidates
import com.cedrickgd.morgenbriefing.util.isOlderThan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * What the widget's background refresh may do, decided apart from the worker so it can be
 * tested. Pure.
 */
internal object WidgetRefresh {
    /** Weather and stories loaded within this time are not loaded again. */
    val FRESH_FOR: Duration = Duration.ofHours(1)

    /** Topics refreshed: the widget's three stories and two to spare, as the morning headlines have it. */
    const val TOPICS = WidgetContents.STORIES + 2

    /**
     * Nothing is loaded before the app was set up (the widget then asks to open the app once),
     * and nothing without a network.
     */
    fun loads(settings: AppSettings, online: Boolean): Boolean = settings.onboardingDone && online

    /**
     * "Nur vollständige Artikel" needs the article pages themselves. In the background they are
     * loaded only where "Artikel vorladen" allows loading ahead: never when it is off, on Wi-Fi
     * only by default. Without it the widget keeps to the stories verified before.
     */
    fun verifies(settings: AppSettings, unmetered: Boolean): Boolean = settings.readableOnly && when (settings.prefetch) {
        PrefetchMode.OFF -> false
        PrefetchMode.WIFI_ONLY -> unmetered
        PrefetchMode.ALWAYS -> true
    }
}

/**
 * Keeps the widget current while the app is closed: every two hours, when the phone is awake
 * anyway and its battery is not low, it loads the weather and the first topics again (what the
 * app itself loads, [WidgetRefresh]) and draws the widget anew. It also runs without a network,
 * so that old weather is marked as old and a warning that ended disappears. No alarm, no
 * permission, and nothing at all while no widget is on the home screen.
 */
class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (WidgetUpdater.widgetIds(context).isEmpty()) return Result.success()
        try {
            refresh(context.container)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Background refresh failed, the widget shows what is cached", e)
        }
        WidgetUpdater.update(context)
        return Result.success()
    }

    private suspend fun refresh(container: AppContainer) {
        val settings = container.settings.current()
        if (!WidgetRefresh.loads(settings, container.network.isOnline())) return
        val now = Instant.now()
        val weather = container.weather.cached()
        if (weather == null || isOlderThan(weather.fetchedAt, now, WidgetRefresh.FRESH_FOR)) {
            container.weather.load(settings).onFailure { Log.i(TAG, "Weather not refreshed: ${it.javaClass.simpleName}") }
        }
        container.news.warm()
        val stale = Topics.visible(settings)
            .take(WidgetRefresh.TOPICS)
            .map { it.id }
            .filter { container.news.isStale(it, WidgetRefresh.FRESH_FOR, settings) }
        if (stale.isNotEmpty()) container.news.refresh(stale, settings)
        if (WidgetRefresh.verifies(settings, container.network.isUnmetered())) {
            val candidates = headlineCandidates(container.news.state.value.topics, settings, WidgetContents.STORIES)
            withTimeoutOrNull(VERIFY_BUDGET_MS) {
                verifyHeadlineCandidates(candidates) { item -> container.prefetcher.verify(item, settings.edition.language) }
            }
        }
    }

    companion object {
        private const val TAG = "WidgetWorker"
        const val UNIQUE_NAME = "widget-refresh"
        private const val INTERVAL_HOURS = 2L
        private const val VERIFY_BUDGET_MS = 20_000L

        /** Unique periodic work "widget-refresh" (KEEP: an existing schedule stays untouched). */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WidgetWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(Constraints(requiresBatteryNotLow = true))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}
