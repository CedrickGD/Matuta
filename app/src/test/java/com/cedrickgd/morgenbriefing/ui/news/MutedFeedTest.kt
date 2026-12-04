package com.cedrickgd.morgenbriefing.ui.news

import com.cedrickgd.morgenbriefing.data.local.HistoryEntry
import com.cedrickgd.morgenbriefing.data.local.ReadHistory
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.NewsAge
import com.cedrickgd.morgenbriefing.data.model.NewsEdition
import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.data.model.SourceStatus
import com.cedrickgd.morgenbriefing.data.model.TopicNews
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** "Stummgeschaltete Wörter" in the feed ([FeedPrefs.muted]); the matching itself: MutedWordsTest. */
class MutedFeedTest {

    private val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 4, 9, 0, 0, 0, ZoneId.of("Europe/Berlin"))

    private fun item(id: String, topic: String, hoursAgo: Long, headline: String, summary: String = "") = NewsItem(
        id = id, headline = headline, summary = summary, url = "https://example.org/$id", source = "S", sourceId = "s", topicId = topic,
        publishedAt = now.minusHours(hoursAgo).toOffsetDateTime().toString(),
    )

    private fun news(topic: String, vararg items: NewsItem) =
        topic to TopicNews(topic, now.toOffsetDateTime().toString(), items.toList(), listOf(SourceStatus("s", "S", ok = true)))

    private fun settings(vararg muted: String) = AppSettings(
        uiLanguage = AppLanguage.DE,
        edition = NewsEdition.GERMANY,
        followed = listOf("politik", "sport"),
        sectionSize = 3,
        newsAge = NewsAge.DAY,
        readableOnly = false,
        mutedWords = muted.toList(),
    )

    private fun prefs(vararg muted: String) = FeedPrefs(settings(*muted))

    private val p1 = item("p1", "politik", 1, "Bundestag beschließt den Haushalt")
    private val p2 = item("p2", "politik", 2, "Kanzler lädt zum Gipfel", summary = "Auch der DFB-Präsident kommt: Es geht um Fußball an Schulen.")
    private val p3 = item("p3", "politik", 3, "Länder streiten über die Schulreform")
    private val s1 = item("s1", "sport", 1, "Frauenfußball: Wolfsburg gewinnt das Topspiel")
    private val s2 = item("s2", "sport", 4, "FUSSBALL-WM: Der Spielplan steht")
    private val s3 = item("s3", "sport", 5, "Handball: Kiel verliert in Flensburg")
    private val repo = mapOf(news("politik", p1, p2, p3), news("sport", s1, s2, s3))

    /** Every story id a list of the feed shows. */
    private fun NewsFeed.everywhere(): Set<String> =
        (sections.flatMap { s -> s.all.map { it.id } + s.top.map { it.id } } + latest.map { it.item.id } + timeline.map { it.item.id } + more.map { it.item.id }).toSet()

    @Test
    fun `a story with a muted word in its headline or teaser is in no list`() {
        val feed = buildNewsFeed(repo, prefs("Fußball"), now)
        assertEquals(setOf("p1", "p3", "s3"), feed.everywhere())
        assertEquals(listOf("p1", "p3"), feed.sections[0].all.map { it.id })
        assertEquals(listOf("s3"), feed.sections[1].top.map { it.id })
        assertEquals(listOf("p1", "p3", "s3"), feed.timeline.map { it.item.id })
    }

    @Test
    fun `nothing is muted without words`() {
        val feed = buildNewsFeed(repo, prefs(), now)
        assertEquals(setOf("p1", "p2", "p3", "s1", "s2", "s3"), feed.everywhere())
        assertEquals(0, feed.sections.sumOf { it.heldBack })
        assertEquals(0, feed.timelineHeldBack)
    }

    @Test
    fun `muted stories still count for paging, so the list loads on`() {
        val feed = buildNewsFeed(repo, prefs("Fußball"), now)
        assertEquals(1, feed.sections[0].heldBack)
        assertEquals(2, feed.sections[1].heldBack)
        assertEquals(3, feed.timelineHeldBack)

        // A topic whose loaded stories are all muted shows nothing, and asks for older ones all the same.
        val all = buildNewsFeed(repo, prefs("Fußball", "Handball"), now)
        val sport = all.sections[1]
        assertTrue(sport.isEmpty)
        assertEquals(3, sport.heldBack)
        assertEquals(
            EndAction.LOAD_MORE,
            endAction(revealed = 0, total = sport.count, canLoadMore = true, loadingMore = false, stalled = false, candidates = sport.candidates + sport.heldBack),
        )
        // Page after page of muted stories ends like any other load that brings nothing to show.
        val barren = BarrenLoads()
        assertTrue(barren.mayLoad("sport", shown = 0, judged = 3))
        assertTrue(barren.mayLoad("sport", shown = 0, judged = 3 + MAX_BARREN_CHECKS - 1))
        assertFalse(barren.mayLoad("sport", shown = 0, judged = 3 + MAX_BARREN_CHECKS))
    }

    @Test
    fun `an unmuted story comes back where it was`() {
        val first = buildFeed(repo, prefs("Fußball"), now)
        assertEquals(listOf("p1", "p3", "s3"), first.feed.timeline.map { it.item.id })
        val back = buildFeed(repo, prefs(), now, order = first.order)
        assertEquals(listOf("p1", "p2", "p3"), back.feed.sections[0].all.map { it.id })
        assertEquals(listOf("p1", "s1", "p2", "p3", "s2", "s3"), back.feed.timeline.map { it.item.id })
    }

    @Test
    fun `the feed is built anew when the list changes, and only then`() {
        assertEquals(prefs("Fußball", "FC"), prefs("Fußball", "FC"))
        // Another spelling of the same words hides the same stories: no rebuild for nothing.
        assertEquals(prefs("Fußball"), FeedPrefs(settings("Fußball").copy(mutedWords = listOf("FUSSBALL"))))
        assertNotEquals(prefs("Fußball"), prefs("Fußball", "FC"))
        assertNotEquals(prefs(), prefs("Fußball"))
    }

    @Test
    fun `muted words and the history's filter work together`() {
        val history = ReadHistory(listOf(HistoryEntry.of(p1).copy(hiddenAt = 1L)))
        val feed = buildNewsFeed(repo, prefs("Fußball"), now, reads = ReadFilter(history.hidden))
        assertEquals(listOf("p3"), feed.sections[0].all.map { it.id })
        assertEquals(2, feed.sections[0].heldBack)
    }
}
