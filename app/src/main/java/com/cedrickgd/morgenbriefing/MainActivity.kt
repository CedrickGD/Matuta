package com.cedrickgd.morgenbriefing

import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.cedrickgd.morgenbriefing.ui.AppRoot
import com.cedrickgd.morgenbriefing.ui.components.AppLocaleHost
import com.cedrickgd.morgenbriefing.ui.components.withLocale
import com.cedrickgd.morgenbriefing.ui.shell.AppLinks
import com.cedrickgd.morgenbriefing.ui.shell.MainPage
import com.cedrickgd.morgenbriefing.ui.shell.PageRequest
import com.cedrickgd.morgenbriefing.ui.shell.StoryRequest
import java.util.Locale

/**
 * Single activity (launchMode singleTop, notifications add SINGLE_TOP | CLEAR_TOP). A launch
 * intent may carry [AppLinks.EXTRA_OPEN_PAGE] to open a page of the pager:
 *
 * * on a fresh start the pager simply opens on that page ("Heute" without the extra),
 * * while the app is open a notification tap arrives in [onNewIntent]: pushed screens close
 *   and the pager glides to the page ("Heute" — the morning notification — also scrolls back
 *   to the top). An intent without the extra (the launcher icon) changes nothing: the user
 *   comes back to exactly where they were, like from Recents.
 *
 * A headline tapped on the home-screen widget carries [AppLinks.EXTRA_OPEN_STORY] as well: that
 * story opens over whatever is on screen, on a fresh start and while the app is open.
 *
 * Its resources speak the app's interface language ([AppLocaleHost], set by the composition
 * root): Material's built-in texts in dialogs and sheets – which read the activity's resources –
 * follow the chosen language, not the phone's.
 */
class MainActivity : ComponentActivity(), AppLocaleHost {

    /** Latest unhandled request from [onNewIntent]; cleared by the shell once acted on. */
    private var pageRequest by mutableStateOf<PageRequest?>(null)
    private var nextRequestId = 0L

    /** Latest unhandled story to open (the widget); cleared by the shell once acted on. */
    private var storyRequest by mutableStateOf<StoryRequest?>(null)

    /** Set once the settings are loaded; read by the splash screen on the UI thread. */
    @Volatile
    private var contentReady = false

    /** The interface language's locale; null until the composition named it. */
    @Volatile
    private var appLocale: Locale? = null

    /** [appLocale]'s resources for the current configuration, and what they were made for. */
    @Volatile
    private var localized: LocalizedResources? = null

    private class LocalizedResources(val key: Int, val resources: Resources)

    override fun useAppLocale(locale: Locale) {
        if (appLocale == locale) return
        appLocale = locale
        localized = null
    }

    override fun getResources(): Resources {
        val base = super.getResources()
        val locale = appLocale ?: return base
        val configuration = base.configuration
        // The phone already speaks the language: keep its resources (and its region).
        if (configuration.locales[0]?.language == locale.language) return base
        val key = 31 * configuration.hashCode() + locale.hashCode()
        localized?.takeIf { it.key == key }?.let { return it.resources }
        return createConfigurationContext(configuration.withLocale(locale)).resources
            .also { localized = LocalizedResources(key, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Hold the splash until the theme is known (no light/dark flash), but never for long.
        val shownAt = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition {
            !contentReady && SystemClock.uptimeMillis() - shownAt < MAX_SPLASH_MS
        }

        // After a recreation the pager restores its own page; the old intent is history.
        val initialPage = if (savedInstanceState == null) intent.requestedPage() else MainPage.Start
        if (savedInstanceState == null) storyRequest = intent.requestedStory()

        setContent {
            AppRoot(
                initialPage = initialPage,
                pageRequest = pageRequest,
                onPageRequestHandled = { handled -> if (pageRequest == handled) pageRequest = null },
                storyRequest = storyRequest,
                onStoryRequestHandled = { handled -> if (storyRequest == handled) storyRequest = null },
                onReady = { contentReady = true },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A headline of the widget: the story opens over whatever is on screen, no page changes.
        intent.requestedStory()?.let { story ->
            storyRequest = story
            return
        }
        // The launcher icon delivers the same MAIN/LAUNCHER intent as a notification would, but
        // without the extra: only an explicit page request navigates.
        val page = MainPage.requestedBy(intent.openPageLink()) ?: return
        pageRequest = PageRequest(page, id = ++nextRequestId)
    }

    /** The page an intent asks for; "Heute" when it names none (or its extras are unreadable). */
    private fun Intent?.requestedPage(): MainPage = MainPage.fromLink(openPageLink())

    /** [AppLinks.EXTRA_OPEN_PAGE] of this intent; null when missing or unreadable. */
    private fun Intent?.openPageLink(): String? =
        runCatching { this?.getStringExtra(AppLinks.EXTRA_OPEN_PAGE) }.getOrNull()

    /**
     * The story an intent asks for, null when it names none. An intent the system replays from
     * Recents is history: the app opens, the story it once led to does not open again.
     */
    private fun Intent?.requestedStory(): StoryRequest? {
        if (this == null || flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        val itemId = runCatching { getStringExtra(AppLinks.EXTRA_OPEN_STORY) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val topicId = runCatching { getStringExtra(AppLinks.EXTRA_OPEN_STORY_TOPIC) }.getOrNull()
        return StoryRequest(itemId, topicId, id = ++nextRequestId)
    }

    private companion object {
        const val MAX_SPLASH_MS = 1_200L
    }
}
