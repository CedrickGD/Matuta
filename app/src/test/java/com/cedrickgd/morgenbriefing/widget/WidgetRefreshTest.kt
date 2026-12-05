package com.cedrickgd.morgenbriefing.widget

import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.PrefetchMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRefreshTest {

    @Test
    fun `nothing is loaded in the background before the app was set up or without a network`() {
        assertFalse(WidgetRefresh.loads(AppSettings(onboardingDone = false), online = true))
        assertFalse(WidgetRefresh.loads(AppSettings(onboardingDone = true), online = false))
        assertTrue(WidgetRefresh.loads(AppSettings(onboardingDone = true), online = true))
    }

    @Test
    fun `article pages are checked only where loading ahead is allowed`() {
        val strict = AppSettings(readableOnly = true)

        assertTrue("the default: on Wi-Fi", WidgetRefresh.verifies(strict, unmetered = true))
        assertFalse("the default: not on mobile data", WidgetRefresh.verifies(strict, unmetered = false))
        assertTrue(WidgetRefresh.verifies(strict.copy(prefetch = PrefetchMode.ALWAYS), unmetered = false))
        assertFalse(WidgetRefresh.verifies(strict.copy(prefetch = PrefetchMode.OFF), unmetered = true))
        assertFalse("every story may show: nothing to check", WidgetRefresh.verifies(strict.copy(readableOnly = false, prefetch = PrefetchMode.ALWAYS), unmetered = true))
    }
}
