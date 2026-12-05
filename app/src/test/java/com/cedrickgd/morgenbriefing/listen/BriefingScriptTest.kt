package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.data.local.HistoryEntry
import com.cedrickgd.morgenbriefing.data.local.ReadHistory
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.ArticleStatus
import com.cedrickgd.morgenbriefing.data.model.ListenSettings
import com.cedrickgd.morgenbriefing.data.model.NewsEdition
import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.data.model.TopicNews
import com.cedrickgd.morgenbriefing.data.model.WeatherCard
import com.cedrickgd.morgenbriefing.domain.WeatherFixtures
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class BriefingScriptTest {

    private fun item(id: String, headline: String, teaser: String = "Teaser $id.", sourceId: String = "s", topic: String = "ki") =
        NewsItem(id, headline, url = "https://x/$id", source = "S", sourceId = sourceId, topicId = topic, summary = teaser)

    private val intro = BriefingIntro(
        title = "Wetter in Bad Düben",
        edition = NewsEdition.GERMANY,
        opening = "Dein Briefing für Dienstag, den 6. Oktober.",
        weather = listOf("In Bad Düben sind es 9 Grad.", "Heute zwischen 10 und 18 Uhr: Von 13 Grad auf 21 Grad."),
    )

    private val german: (NewsItem) -> NewsEdition = { NewsEdition.GERMANY }

    private fun texts(briefing: Briefing) = briefing.parts.map { it.text }

    // ---- The script: weather and stories in, ordered parts out ----

    @Test
    fun `the opening, the weather, then every story with its headline and its teaser`() {
        val briefing = BriefingScript.build(intro, listOf(item("a", "Erste Meldung"), item("b", "Zweite Meldung")), german)

        assertEquals(
            listOf(
                "Dein Briefing für Dienstag, den 6. Oktober.",
                "In Bad Düben sind es 9 Grad.",
                "Heute zwischen 10 und 18 Uhr: Von 13 Grad auf 21 Grad.",
                "Erste Meldung",
                "Teaser a.",
                "Zweite Meldung",
                "Teaser b.",
            ),
            texts(briefing),
        )
        assertTrue(briefing.intro)
        assertEquals(3, briefing.stops.size)
        assertNull("the first stop is the weather", briefing.stops[0].story)
        assertEquals("Wetter in Bad Düben", briefing.stops[0].title)
        assertEquals(listOf("a", "b"), briefing.stories.map { it.id })
        assertEquals("a story shows its headline", "Erste Meldung", briefing.stops[1].title)
    }

    @Test
    fun `between two stories there is a pause and no word`() {
        val briefing = BriefingScript.build(intro, listOf(item("a", "Erste Meldung"), item("b", "Zweite Meldung")), german)

        // Seven lines for an opening, two weather sentences and two stories: nothing was added.
        assertEquals(7, briefing.parts.size)
        // Each stop ends without a pause of its own; the silence between two stops is the player's.
        briefing.stops.forEach { stop -> assertEquals(0, stop.script.parts.last().pauseAfterMs) }
        assertTrue(BriefingScript.PAUSE_BETWEEN_MS in 500L..1500L)
        // Inside a story: the headline, a breath, the teaser.
        val story = briefing.stops[1].script.parts
        assertEquals(ListenScript.PAUSE_HEADLINE_MS, story[0].pauseAfterMs)
        assertTrue("the opening is followed by a short pause", briefing.stops[0].script.parts[0].pauseAfterMs > 0)
    }

    @Test
    fun `without weather the briefing starts with the stories`() {
        val stories = listOf(item("a", "Erste Meldung"), item("b", "Zweite Meldung"))
        val none = BriefingScript.build(intro = null, stories, german)
        assertFalse(none.intro)
        assertEquals(listOf("Erste Meldung", "Teaser a.", "Zweite Meldung", "Teaser b."), texts(none))
        assertEquals(BriefingPosition(index = 0, size = 2, intro = false), none.position(0))

        // An opening with no weather sentence behind it is not said either.
        val empty = BriefingScript.build(BriefingIntro("Wetter", NewsEdition.GERMANY, "Dein Briefing.", emptyList()), stories, german)
        assertEquals(texts(none), texts(empty))
    }

    @Test
    fun `without stories the briefing reads the weather only`() {
        val briefing = BriefingScript.build(intro, emptyList(), german)
        assertEquals(1, briefing.stops.size)
        assertTrue(briefing.intro)
        assertTrue(briefing.stories.isEmpty())
        assertEquals(3, briefing.parts.size)
        assertEquals(BriefingPosition(index = 0, size = 1, intro = true), briefing.position(0))
    }

    @Test
    fun `with neither weather nor stories there is nothing to read`() {
        assertTrue(BriefingScript.build(null, emptyList(), german).isEmpty)
        assertTrue(Briefing.EMPTY.isEmpty)
        assertFalse(Briefing.EMPTY.intro)
        // Stories without a headline do not count.
        assertTrue(BriefingScript.build(null, listOf(item("a", "   ")), german).isEmpty)
    }

    @Test
    fun `at most eight stories`() {
        val stories = (1..12).map { item("s$it", "Meldung $it") }
        val briefing = BriefingScript.build(intro, stories, german)
        assertEquals(8, BriefingScript.MAX_STORIES)
        assertEquals((1..8).map { "s$it" }, briefing.stories.map { it.id })
        assertEquals(9, briefing.stops.size)
        assertEquals(8, briefing.position(0).stories)
    }

    @Test
    fun `a teaser that only repeats the headline is not read twice`() {
        val same = BriefingScript.build(null, listOf(item("a", "Bahn streicht Züge", teaser = "Bahn streicht Züge.")), german)
        assertEquals(listOf("Bahn streicht Züge"), texts(same))

        val leading = BriefingScript.build(null, listOf(item("a", "Bahn streicht Züge", teaser = "Bahn streicht Züge: Im Norden fallen viele aus.")), german)
        assertEquals(listOf("Bahn streicht Züge", "Im Norden fallen viele aus."), texts(leading))

        val none = BriefingScript.build(null, listOf(item("a", "Bahn streicht Züge", teaser = "")), german)
        assertEquals(listOf("Bahn streicht Züge"), texts(none))

        assertNull(BriefingScript.teaserAfter("Titel", "titel"))
        assertEquals("Mehr dazu.", BriefingScript.teaserAfter("Titel", "Mehr dazu."))
    }

    @Test
    fun `each story is read in its own language, the weather in the app's`() {
        val english = item("e", "Markets rally", sourceId = "gn:ki@US:en")
        val briefing = BriefingScript.build(intro, listOf(item("a", "Erste Meldung"), english), editionOf = { if (it.id == "e") NewsEdition.USA else NewsEdition.GERMANY })
        assertEquals(listOf("de", "de", "en"), briefing.stops.map { it.edition.language })
    }

    @Test
    fun `a story read to its end counts as read, then the next one or the end`() {
        val briefing = BriefingScript.build(intro, listOf(item("a", "Erste Meldung"), item("b", "Zweite Meldung")), german)

        val afterWeather = briefing.after(0)
        assertNull("the weather is no story to mark", afterWeather.read)
        assertEquals(1, afterWeather.next)

        val afterFirst = briefing.after(1)
        assertEquals("a", afterFirst.read?.id)
        assertEquals(2, afterFirst.next)

        val afterLast = briefing.after(2)
        assertEquals("b", afterLast.read?.id)
        assertNull("the briefing ends", afterLast.next)

        val single = BriefingScript.build(null, listOf(item("a", "Einzige Meldung")), german).after(0)
        assertEquals("a", single.read?.id)
        assertNull(single.next)
    }

    // ---- What the phone holds → the briefing ----

    private val morning: ZonedDateTime = ZonedDateTime.parse("2026-10-06T05:40:00+02:00[Europe/Berlin]")

    private fun news(topic: String, vararg items: NewsItem) = topic to TopicNews(topicId = topic, fetchedAt = "2026-10-06T05:30:00+02:00", items = items.toList())

    private val settings = AppSettings(topicOrder = listOf("sport", "politik", "ki"), uiLanguage = AppLanguage.DE, readableOnly = false)

    private val repo = mapOf(
        news("ki", item("k1", "KI eins", topic = "ki"), item("k2", "KI zwei", topic = "ki")),
        news("politik", item("p1", "Politik eins", topic = "politik"), item("p2", "Politik zwei", topic = "politik")),
        news("sport", item("s1", "Sport eins", topic = "sport")),
    )

    private fun build(
        settings: AppSettings = this.settings,
        weather: Boolean = true,
        history: ReadHistory = ReadHistory.EMPTY,
        status: (String) -> ArticleStatus = { ArticleStatus.UNKNOWN },
        now: ZonedDateTime = morning,
        news: Map<String, TopicNews> = repo,
    ) = BriefingContent.build(if (weather) WeatherFixtures.foggyAutumn else null, news, settings, history, status, now)

    @Test
    fun `the weather of the home place, then one story per topic in the user's order, then their next ones`() {
        val briefing = build()
        assertEquals(listOf("s1", "p1", "k1", "p2", "k2"), briefing.stories.map { it.id })
        assertEquals("Wetter in Bad Düben", briefing.stops[0].title)
        val weather = briefing.stops[0].script.parts.map { it.text }
        assertEquals("Dein Briefing für Dienstag, den 6. Oktober.", weather[0])
        assertEquals("In Bad Düben sind es 9 Grad, gefühlt 8 Grad.", weather[1])
        assertEquals("the temperature, stepping outside, the day and what to wear", 5, weather.size)
    }

    @Test
    fun `the clothing tip follows its switch, as in the notification`() {
        val without = build(settings.copy(weatherCards = WeatherCard.ALL - WeatherCard.CLOTHING))
        assertEquals(4, without.stops[0].script.parts.size)
    }

    @Test
    fun `no weather, old weather - the stories alone`() {
        assertFalse(build(weather = false).intro)
        assertEquals(5, build(weather = false).stops.size)
        // Fetched four hours ago: not read out as the weather of this moment.
        val stale = build(now = morning.plusHours(4))
        assertFalse(stale.intro)
        assertEquals("s1", stale.stops[0].story?.id)
        assertTrue(build(now = morning.plusHours(2)).intro)
    }

    @Test
    fun `no stories - the weather alone, and with neither nothing`() {
        val weatherOnly = build(news = emptyMap())
        assertEquals(1, weatherOnly.stops.size)
        assertTrue(weatherOnly.intro)
        assertTrue(build(weather = false, news = emptyMap()).isEmpty)
    }

    @Test
    fun `muted, hidden and read stories are passed over for the topic's next one`() {
        val muted = build(settings.copy(mutedWords = listOf("Sport")))
        assertEquals(listOf("p1", "k1", "p2", "k2"), muted.stories.map { it.id })

        val p1 = repo.getValue("politik").items[0]
        val hidden = build(history = ReadHistory(listOf(HistoryEntry.of(p1).copy(hiddenAt = 1L))))
        assertEquals(listOf("s1", "p2", "k1", "k2"), hidden.stories.map { it.id })

        // A read story stays in unless "Gelesene Artikel ausblenden" is on, as in the feed.
        val read = ReadHistory(listOf(HistoryEntry.of(p1).copy(readAt = 1L)))
        assertEquals(listOf("s1", "p1", "k1", "p2", "k2"), build(history = read).stories.map { it.id })
        assertEquals(listOf("s1", "p2", "k1", "k2"), build(settings.copy(hideRead = true), history = read).stories.map { it.id })
    }

    @Test
    fun `with nur vollstaendige Artikel only stories already verified are read`() {
        val verified = mapOf("p2" to ArticleStatus.READABLE, "k1" to ArticleStatus.READABLE, "s1" to ArticleStatus.PAYWALL)
        val briefing = build(settings.copy(readableOnly = true), status = { verified[it] ?: ArticleStatus.UNKNOWN })
        assertEquals(listOf("p2", "k1"), briefing.stories.map { it.id })
        // Nothing verified yet: the weather alone (the page then says the news are still loading).
        assertTrue(build(settings.copy(readableOnly = true)).stories.isEmpty())
    }

    @Test
    fun `more than eight stories on the phone, eight in the briefing`() {
        val many = mapOf(
            news("ki", *(1..6).map { item("k$it", "KI $it", topic = "ki") }.toTypedArray()),
            news("sport", *(1..6).map { item("s$it", "Sport $it", topic = "sport") }.toTypedArray()),
        )
        val briefing = build(news = many)
        assertEquals(listOf("s1", "k1", "s2", "k2", "s3", "k3", "s4", "k4"), briefing.stories.map { it.id })
    }

    @Test
    fun `the opening and the weather in the app's language, an English story in English`() {
        val mixed = mapOf(news("ki", item("k1", "KI eins", topic = "ki"), item("e1", "Markets rally", sourceId = "gn:ki@US:en", topic = "ki")))
        val english = build(settings.copy(uiLanguage = AppLanguage.EN), news = mixed)
        assertEquals("Weather in Bad Düben", english.stops[0].title)
        assertEquals("Your briefing for Tuesday, October 6.", english.stops[0].script.parts[0].text)
        assertEquals("the app speaks English, the news edition is German", "en", english.stops[0].edition.language)
        assertEquals(listOf("en", "de", "en"), english.stops.map { it.edition.language })

        val germanApp = build(news = mixed)
        assertEquals(listOf("de", "de", "en"), germanApp.stops.map { it.edition.language })
    }

    @Test
    fun `a fixed reading language the app has texts in also words the weather`() {
        val fixed = build(settings.copy(listen = ListenSettings(language = "en")))
        assertEquals("Weather in Bad Düben", fixed.stops[0].title)
        assertEquals("en", fixed.stops[0].edition.language)
        // Dutch voices exist, Dutch texts do not: the weather stays in the app's language.
        val dutch = build(settings.copy(listen = ListenSettings(language = "nl")))
        assertEquals("Wetter in Bad Düben", dutch.stops[0].title)
        assertEquals("de", dutch.stops[0].edition.language)
    }
}
