package com.cedrickgd.morgenbriefing.notify

import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.data.model.TopicNews
import com.cedrickgd.morgenbriefing.domain.WeatherFixtures
import com.cedrickgd.morgenbriefing.i18n.NotifyStrings
import com.cedrickgd.morgenbriefing.data.model.ArticleStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MorningContentTest {

    private fun news(topic: String, vararg headlines: String) = TopicNews(
        topicId = topic,
        fetchedAt = "2026-10-29T06:00:00+01:00",
        items = headlines.mapIndexed { i, h -> NewsItem("$topic-$i", h, url = "https://x/$topic/$i", source = "S", sourceId = "s", topicId = topic) },
    )

    @Test
    fun `one headline per visible topic in the user's order`() {
        val settings = AppSettings(topicOrder = listOf("sport", "politik", "ki"), hiddenTopics = setOf("politik"))
        val repo = mapOf(
            "ki" to news("ki", "KI eins", "KI zwei"),
            "politik" to news("politik", "Politik eins"),
            "sport" to news("sport", "Sport eins"),
            "welt" to news("welt", "Welt eins"),
        )
        assertEquals(listOf("Sport eins", "KI eins", "Welt eins"), topHeadlines(repo, settings))
        assertEquals(listOf("Sport eins"), topHeadlines(repo, settings, count = 1))
        assertTrue(topHeadlines(emptyMap(), settings).isEmpty())
    }

    @Test
    fun `with nur vollstaendige Artikel only verified headlines go out, the next article stands in`() = runTest {
        val settings = AppSettings(topicOrder = listOf("sport", "politik", "ki"), readableOnly = true)
        val repo = mapOf(
            "ki" to news("ki", "KI eins", "KI zwei", "KI drei", "KI vier"),
            "politik" to news("politik", "Politik eins", "Politik zwei"),
            "sport" to news("sport", "Sport eins"),
            "welt" to news("welt", "Welt eins", "Welt zwei"),
        )
        val candidates = headlineCandidates(repo, settings, count = 3)
        assertEquals("the first count + 2 topics, three articles each", listOf(listOf("sport-0"), listOf("politik-0", "politik-1"), listOf("ki-0", "ki-1", "ki-2"), listOf("welt-0", "welt-1")), candidates.map { list -> list.map { it.id } })

        // sport-0 is a teaser, politik-0 is complete, the KI ones are walled until ki-2.
        val verdicts = mapOf("sport-0" to ArticleStatus.PAYWALL, "politik-0" to ArticleStatus.READABLE, "ki-0" to ArticleStatus.BLOCKED, "ki-1" to ArticleStatus.PAYWALL, "ki-2" to ArticleStatus.READABLE, "welt-0" to ArticleStatus.READABLE)
        val checked = ArrayList<String>()
        verifyHeadlineCandidates(candidates) { item ->
            checked += item.id
            verdicts[item.id] ?: ArticleStatus.FAILED
        }
        assertEquals("a topic stops at its first complete article", setOf("sport-0", "politik-0", "ki-0", "ki-1", "ki-2", "welt-0"), checked.toSet())
        val status = { id: String -> verdicts[id] ?: ArticleStatus.UNKNOWN }
        assertEquals(listOf("Politik eins", "KI drei", "Welt eins"), verifiedHeadlines(candidates, status))
        // Nothing verified (offline, time up): no unverified headline sneaks in.
        assertTrue(verifiedHeadlines(candidates, { ArticleStatus.UNKNOWN }).isEmpty())
    }

    @Test
    fun `a story with a muted word is no morning headline, the topic's next one stands in`() {
        val settings = AppSettings(topicOrder = listOf("sport", "politik", "ki"), mutedWords = listOf("Fußball", "FC"))
        val repo = mapOf(
            "sport" to news("sport", "Fußball: Bayern siegt in Paris", "1. FC Köln holt einen Punkt", "Handball: Kiel verliert"),
            "politik" to news("politik", "Politik eins"),
            "ki" to news("ki", "Frauenfußball im Fernsehen"),
            "welt" to news("welt", "Welt eins"),
        )
        assertEquals(listOf("Handball: Kiel verliert", "Politik eins", "Welt eins"), topHeadlines(repo, settings))
        // "Nur vollständige Artikel": a muted story is not even checked.
        val candidates = headlineCandidates(repo, settings.copy(readableOnly = true), count = 3)
        assertEquals(listOf(listOf("sport-2"), listOf("politik-0"), listOf("welt-0")), candidates.map { list -> list.map { it.id } })
        // The teaser counts as well.
        val teaser = mapOf("sport" to news("sport", "Abend der Rekorde").let { it.copy(items = it.items.map { item -> item.copy(summary = "Der FC gewinnt hoch.") }) })
        assertTrue(topHeadlines(teaser, settings).isEmpty())
    }

    @Test
    fun `notification text carries the headlines and survives without weather`() {
        val text = morningText(null, listOf("Eins", "Zwei", "Drei", "Vier"), AppLanguage.DE)
        assertEquals("Eins", text.text)
        assertTrue(text.bigText.contains("📰 Eins · Zwei · Drei"))
        val none = morningText(null, emptyList(), AppLanguage.DE)
        assertTrue(none.bigText.contains("Die Nachrichten warten in der App."))
    }

    @Test
    fun `the morning notification speaks the interface language`() {
        val en = morningText(WeatherFixtures.foggyAutumn, listOf("Markets rally"), AppLanguage.EN)
        assertEquals("🌫️ 9° in Bad Düben · feels like 8°", en.title)
        assertTrue(en.text, en.text.startsWith("Leipzig 10 am–6 pm: 13→21°, sunny · "))
        assertEquals("📰 Markets rally", en.bigText.lines().last())

        val fr = morningText(null, emptyList(), AppLanguage.FR)
        assertEquals("☀️ Ton briefing du matin", fr.title)
        assertTrue(fr.bigText.contains("📰 Tes infos t'attendent dans l'appli."))

        val es = morningText(WeatherFixtures.summerThunder, emptyList(), AppLanguage.ES)
        assertTrue(es.text, es.text.startsWith("Leipzig 10–18 h: 26→31°, tormentas desde las 16 h · "))

        val it = morningText(WeatherFixtures.foggyAutumn, emptyList(), AppLanguage.IT)
        assertEquals("🌫️ 9° a Bad Düben · percepita 8°", it.title)
    }

    @Test
    fun `notify strings exist in every language`() {
        for (lang in AppLanguage.entries) {
            val s = NotifyStrings.of(lang)
            listOf(s.fallbackTitle, s.fallbackText, s.syncTitle, s.syncText).forEach { assertTrue("$lang", it.isNotBlank()) }
        }
        assertEquals("Briefing wird geladen…", NotifyStrings.of(AppLanguage.DE).syncTitle)
        assertEquals("Loading your briefing…", NotifyStrings.of(AppLanguage.EN).syncTitle)
    }

    // ---- "Briefing anhören": the stories it reads ----

    @Test
    fun `the briefing's first round is the notification's choice, then each topic's next story`() {
        val settings = AppSettings(topicOrder = listOf("sport", "politik", "ki"), hiddenTopics = setOf("politik"))
        val repo = mapOf(
            "ki" to news("ki", "KI eins", "KI zwei", "KI drei"),
            "politik" to news("politik", "Politik eins"),
            "sport" to news("sport", "Sport eins", "Sport zwei"),
            "welt" to news("welt", "Welt eins"),
        )
        val stories = briefingStories(repo, settings).map { it.headline }
        assertEquals("one per topic first, as in the notification", topHeadlines(repo, settings), stories.take(3))
        assertEquals(listOf("Sport eins", "KI eins", "Welt eins", "Sport zwei", "KI zwei", "KI drei"), stories)
        assertEquals(listOf("Sport eins", "KI eins"), briefingStories(repo, settings, count = 2).map { it.headline })
        assertTrue(briefingStories(repo, settings, count = 0).isEmpty())
        assertTrue(briefingStories(emptyMap(), settings).isEmpty())
    }

    @Test
    fun `the briefing reads no story twice and none that is switched off, muted or turned down`() {
        val settings = AppSettings(topicOrder = listOf("sport", "politik", "ki"), mutedWords = listOf("Doping"), disabledFeeds = setOf("off"))
        val shared = NewsItem("same", "In beiden Themen", url = "https://x/same", source = "S", sourceId = "s", topicId = "sport")
        val repo = mapOf(
            "sport" to TopicNews(
                topicId = "sport",
                fetchedAt = "2026-10-29T06:00:00+01:00",
                items = listOf(
                    NewsItem("d", "Doping im Radsport", url = "https://x/d", source = "S", sourceId = "s", topicId = "sport"),
                    NewsItem("o", "Aus abgeschalteter Quelle", url = "https://x/o", source = "Off", sourceId = "off", topicId = "sport"),
                    NewsItem("b", "  ", url = "https://x/b", source = "S", sourceId = "s", topicId = "sport"),
                    shared,
                    NewsItem("s2", "Sport zwei", url = "https://x/s2", source = "S", sourceId = "s", topicId = "sport"),
                ),
            ),
            "politik" to TopicNews(
                topicId = "politik",
                fetchedAt = "2026-10-29T06:00:00+01:00",
                items = listOf(
                    shared.copy(topicId = "politik"),
                    NewsItem("p2", "sport ZWEI", url = "https://y/p2", source = "T", sourceId = "t", topicId = "politik"),
                    NewsItem("p3", "Politik drei", url = "https://x/p3", source = "S", sourceId = "s", topicId = "politik"),
                ),
            ),
        )
        // "same" once (two topics carry it), "Sport zwei" once (two sources print the headline).
        assertEquals(listOf("same", "s2", "p3"), briefingStories(repo, settings).map { it.id })
        // What the caller turns down (hidden, read, not verified) is passed over for the topic's next one.
        assertEquals(listOf("s2", "p3"), briefingStories(repo, settings) { it.id != "same" }.map { it.id })
    }
}
