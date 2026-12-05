package com.cedrickgd.morgenbriefing

import android.app.Application
import android.content.res.Configuration
import android.os.StrictMode
import android.util.Log
import com.cedrickgd.morgenbriefing.listen.ListenController
import com.cedrickgd.morgenbriefing.listen.RetiredVoices
import com.cedrickgd.morgenbriefing.notify.AlarmScheduler
import com.cedrickgd.morgenbriefing.notify.Notifications
import com.cedrickgd.morgenbriefing.update.UpdateNotifications
import com.cedrickgd.morgenbriefing.update.UpdateServices
import com.cedrickgd.morgenbriefing.update.UpdateWorker
import com.cedrickgd.morgenbriefing.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MorgenbriefingApp : Application() {
    lateinit var container: AppContainer
        private set

    /** In-app updater (release check, download, verification); created on first use. */
    val updates: UpdateServices by lazy { UpdateServices(this, container) }

    /** "Zuhören": text-to-speech for articles; an article listened to counts as read. */
    val listen: ListenController by lazy { ListenController(this, onPlay = { item -> container.history.markRead(item) }) }

    /** Process-wide scope for fire-and-forget work (alarm rescheduling etc.). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        if (BuildConfig.DEBUG) enableStrictMode()
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
        UpdateNotifications.createChannel(this)

        // Keep the morning alarm in sync with the settings (time, on/off).
        appScope.launch {
            container.settings.settings
                .map { Triple(it.notificationsEnabled, it.notifyHour, it.notifyMinute) }
                .distinctUntilChanged()
                .collect { AlarmScheduler.sync(this@MorgenbriefingApp, container.settings.current()) }
        }

        // Fresh search suggestions on every start, and for another edition when it changes.
        appScope.launch {
            container.settings.settings
                .map { it.edition.country to it.edition.language }
                .distinctUntilChanged()
                .collectLatest { (country, language) -> container.trending.load(country, language) }
        }

        // The home-screen widget follows the weather, the stories and the settings while the app runs.
        WidgetUpdater.observe(this)

        scheduleUpdateChecks()
        // Downloaded APKs are useless once their version is installed.
        appScope.launch(Dispatchers.IO) { updates.pruneAfterUpdate() }
        // So are the voices that versions 3.6.0 to 3.6.2 kept on the phone: the folder goes, quietly.
        appScope.launch(Dispatchers.IO) { RetiredVoices.deleteStore(filesDir) }
    }

    /**
     * The phone's font size, language or wallpaper colours changed. The widget still shows the
     * views it was last given, at the old font size and in the old words, so it gets new ones;
     * nothing is sent when nothing the widget shows changed. Android holds this call back while
     * the process is cached: then the widget follows the next time the app runs.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        appScope.launch { WidgetUpdater.update(this@MorgenbriefingApp, force = false) }
    }

    /** Twice-daily background release check ("update-check", kept if already scheduled). */
    private fun scheduleUpdateChecks() {
        try {
            UpdateWorker.schedule(this)
        } catch (e: IllegalStateException) {
            // WorkManager not initialised (should not happen with the default initializer).
            Log.w(TAG, "Could not schedule the update check", e)
        }
    }

    /**
     * Debug builds only: every disk read or write, network call or marked slow call on the main
     * thread is logged (tag `StrictMode`), so main-thread I/O shows up while developing – it is
     * what makes budget phones stutter. Release builds never enable it.
     */
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build(),
        )
    }

    private companion object {
        const val TAG = "MorgenbriefingApp"
    }
}
