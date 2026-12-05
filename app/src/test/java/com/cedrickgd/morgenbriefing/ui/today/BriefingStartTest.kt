package com.cedrickgd.morgenbriefing.ui.today

import com.cedrickgd.morgenbriefing.data.model.NewsEdition
import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.listen.Briefing
import com.cedrickgd.morgenbriefing.listen.BriefingIntro
import com.cedrickgd.morgenbriefing.listen.BriefingScript
import com.cedrickgd.morgenbriefing.ui.news.NewsFeed
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BriefingStartTest {

    private val story = NewsItem("a", "Erste Meldung", url = "https://x/a", source = "S", sourceId = "s", topicId = "ki")
    private val intro = BriefingIntro("Wetter in Leipzig", NewsEdition.GERMANY, "Dein Briefing.", listOf("In Leipzig sind es 9 Grad."))

    private fun briefing(weather: Boolean, stories: Boolean): Briefing =
        BriefingScript.build(intro.takeIf { weather }, if (stories) listOf(story) else emptyList(), editionOf = { NewsEdition.GERMANY })

    /** Everything is loaded: nothing more is on its way. */
    private val settled = TodayUiState(
        now = ZonedDateTime.of(2026, 12, 5, 7, 0, 0, 0, ZoneId.of("Europe/Berlin")),
        weatherLoading = false,
        newsWarmed = true,
    )

    @Test
    fun `whatever there is gets read once nothing more is on its way`() {
        assertEquals(BriefingStart.PLAY, briefingStart(briefing(weather = true, stories = true), settled))
        assertEquals("no weather: the stories", BriefingStart.PLAY, briefingStart(briefing(weather = false, stories = true), settled))
        assertEquals("no stories: the weather", BriefingStart.PLAY, briefingStart(briefing(weather = true, stories = false), settled))
    }

    @Test
    fun `with neither weather nor stories the page says so`() {
        assertEquals(BriefingStart.NOTHING, briefingStart(Briefing.EMPTY, settled))
    }

    @Test
    fun `a part that is still loading is waited for, not left out`() {
        val loadingWeather = settled.copy(weatherLoading = true)
        assertEquals(BriefingStart.STILL_LOADING, briefingStart(briefing(weather = false, stories = true), loadingWeather))
        // The weather shown is fresh enough to read while it refreshes.
        assertEquals(BriefingStart.PLAY, briefingStart(briefing(weather = true, stories = true), loadingWeather))

        val loadingNews = settled.copy(loadingTopics = setOf("ki"))
        assertEquals(BriefingStart.STILL_LOADING, briefingStart(briefing(weather = true, stories = false), loadingNews))
        assertEquals(BriefingStart.PLAY, briefingStart(briefing(weather = true, stories = true), loadingNews))

        assertEquals("the cache was not read yet", BriefingStart.STILL_LOADING, briefingStart(Briefing.EMPTY, settled.copy(newsWarmed = false)))
    }

    @Test
    fun `articles still being checked count as on their way, unless the phone is offline`() {
        val checking = settled.copy(feed = NewsFeed(sections = emptyList(), latest = emptyList(), fetchedAt = null, verifying = true, latestWaiting = listOf(story)))
        assertEquals(BriefingStart.STILL_LOADING, briefingStart(briefing(weather = true, stories = false), checking))
        assertEquals(BriefingStart.PLAY, briefingStart(briefing(weather = true, stories = false), checking.copy(verifyOffline = true)))
        assertEquals(BriefingStart.NOTHING, briefingStart(Briefing.EMPTY, checking.copy(verifyOffline = true)))
    }
}
