package com.cedrickgd.morgenbriefing.widget

import com.cedrickgd.morgenbriefing.data.local.HistoryEntry
import com.cedrickgd.morgenbriefing.data.local.ReadHistory
import com.cedrickgd.morgenbriefing.data.model.AlertSeverity
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.ArticleStatus
import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.data.model.OfficialAlert
import com.cedrickgd.morgenbriefing.data.model.OfficialAlerts
import com.cedrickgd.morgenbriefing.data.model.TopicNews
import com.cedrickgd.morgenbriefing.data.model.WeatherSnapshot
import com.cedrickgd.morgenbriefing.domain.WeatherFixtures
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.FeedStrings
import com.cedrickgd.morgenbriefing.i18n.WidgetStrings
import com.cedrickgd.morgenbriefing.notify.briefingStories
import com.cedrickgd.morgenbriefing.ui.brief.toWeatherUi
import com.cedrickgd.morgenbriefing.ui.today.weatherPlaceLine
import com.cedrickgd.morgenbriefing.ui.today.weatherSummaryLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class WidgetContentTest {

    /** Fetched at 05:30 on 2026-10-06 in Bad Düben, 9 degrees; its day window is that day's. */
    private val weather: WeatherSnapshot = WeatherFixtures.foggyAutumn
    private val morning: ZonedDateTime = ZonedDateTime.parse("2026-10-06T06:10:00+02:00")

    private val settings = AppSettings(
        uiLanguage = AppLanguage.DE,
        topicOrder = listOf("politik", "sport", "ki"),
        readableOnly = false,
    )

    private fun news(topic: String, vararg headlines: String) = TopicNews(
        topicId = topic,
        fetchedAt = "2026-10-06T05:31:00+02:00",
        items = headlines.mapIndexed { i, h -> NewsItem("$topic-$i", h, url = "https://x/$topic/$i", source = "Quelle $topic", sourceId = "s", topicId = topic) },
    )

    private val threeTopics = mapOf(
        "politik" to news("politik", "Politik eins", "Politik zwei"),
        "sport" to news("sport", "Sport eins", "Sport zwei"),
        "ki" to news("ki", "KI eins"),
    )

    private fun build(
        weather: WeatherSnapshot? = this.weather,
        news: Map<String, TopicNews> = threeTopics,
        settings: AppSettings = this.settings,
        history: ReadHistory = ReadHistory.EMPTY,
        status: (String) -> ArticleStatus = { ArticleStatus.UNKNOWN },
        now: ZonedDateTime = morning,
    ) = WidgetContents.build(weather, news, settings, history, status, now)

    @Test
    fun `full data shows the weather as the collapsed card words it and the top three stories`() {
        val content = build()
        val ui = weather.toWeatherUi(AppLanguage.DE)

        val shown = content.weather!!
        assertEquals("9°", shown.temperature)
        assertEquals(weatherPlaceLine(ui, AppLanguage.DE), shown.place)
        assertTrue(shown.place.startsWith("Bad Düben · "))
        assertEquals(weatherSummaryLine(ui, settings.weatherCards, AppLanguage.DE), shown.summary)
        assertTrue(shown.summary.isNotEmpty())
        assertTrue("a screen reader hears the place and the second line", "Bad Düben" in shown.description && shown.summary in shown.description)

        assertEquals("one story per topic in the user's order", listOf("Politik eins", "Sport eins", "KI eins"), content.stories.map { it.headline })
        assertEquals(listOf("politik-0", "sport-0", "ki-0"), content.stories.map { it.id })
        assertEquals(listOf("politik", "sport", "ki"), content.stories.map { it.topicId })
        assertEquals("Quelle politik", content.stories.first().source)
        assertEquals("Politik eins, Quelle politik", content.stories.first().description)
        assertNull(content.weatherNote)
        assertNull(content.storiesNote)
        assertNull(content.warning)
        assertNull(content.empty)
    }

    @Test
    fun `the stories are the first ones the spoken briefing would read`() {
        val status = { id: String -> if (id.endsWith("-0")) ArticleStatus.PAYWALL else ArticleStatus.READABLE }
        val strict = settings.copy(readableOnly = true, mutedWords = listOf("sport zwei"))
        val expected = briefingStories(threeTopics, strict, WidgetContents.STORIES) { status(it.id) == ArticleStatus.READABLE }

        val content = build(settings = strict, status = status)

        assertEquals(expected.map { it.id }, content.stories.map { it.id })
        assertEquals("the newest ones are walled, the muted one is passed over", listOf("politik-1"), content.stories.map { it.id })
    }

    @Test
    fun `without weather a line says so and the stories still show`() {
        val content = build(weather = null)

        assertNull(content.weather)
        assertEquals(WidgetStrings.of(AppLanguage.DE).noWeather, content.weatherNote)
        assertEquals(3, content.stories.size)
        assertNull(content.empty)
    }

    @Test
    fun `fewer than three stories show as many as there are`() {
        val two = build(news = mapOf("sport" to news("sport", "Sport eins", "Sport zwei")))
        assertEquals("one topic gives its next story too", listOf("Sport eins", "Sport zwei"), two.stories.map { it.headline })
        assertNull(two.storiesNote)

        val one = build(news = mapOf("ki" to news("ki", "KI eins")))
        assertEquals(listOf("KI eins"), one.stories.map { it.headline })
        assertNotNull(one.weather)
    }

    @Test
    fun `with weather but no story a line stands in for the stories`() {
        val neverLoaded = build(news = emptyMap())
        assertNotNull(neverLoaded.weather)
        assertTrue(neverLoaded.stories.isEmpty())
        assertEquals(FeedStrings.of(AppLanguage.DE).noArticlesYet, neverLoaded.storiesNote)
        assertNull(neverLoaded.empty)

        // Loaded, but every story is hidden by hand: nothing is missing, there is just none right now.
        val hidden = ReadHistory(threeTopics.values.flatMap { it.items }.map { HistoryEntry.of(it).copy(hiddenAt = 1L) })
        val allHidden = build(history = hidden)
        assertTrue(allHidden.stories.isEmpty())
        assertEquals(FeedStrings.of(AppLanguage.DE).noArticlesRightNow, allHidden.storiesNote)
    }

    @Test
    fun `no data at all is the calm empty state, in every language`() {
        val content = build(weather = null, news = emptyMap())

        assertNull(content.weather)
        assertNull(content.warning)
        assertTrue(content.stories.isEmpty())
        assertNull(content.weatherNote)
        assertNull(content.storiesNote)
        assertEquals(WidgetEmpty(WidgetStrings.of(AppLanguage.DE).emptyTitle, WidgetStrings.of(AppLanguage.DE).emptyText), content.empty)
        assertTrue("it says how to fill the widget", "Matuta" in content.empty!!.text)

        // Topics that were asked for but came back without a story are no data either.
        assertNotNull(build(weather = null, news = mapOf("ki" to news("ki"))).empty)

        val texts = AppLanguage.entries.map { lang ->
            val empty = build(weather = null, news = emptyMap(), settings = settings.copy(uiLanguage = lang)).empty!!
            assertTrue(empty.title.isNotBlank() && "Matuta" in empty.text)
            empty.text
        }
        assertEquals("every language has its own sentence", AppLanguage.entries.size, texts.toSet().size)
    }

    @Test
    fun `muted words, switched-off sources, hidden and read stories are passed over`() {
        val muted = build(settings = settings.copy(mutedWords = listOf("politik eins")))
        assertEquals(listOf("Politik zwei", "Sport eins", "KI eins"), muted.stories.map { it.headline })

        val allMuted = build(settings = settings.copy(mutedWords = listOf("politik", "sport", "ki")))
        assertTrue(allMuted.stories.isEmpty())
        assertNotNull("the stories are there, only none may show", allMuted.storiesNote)

        val p0 = threeTopics.getValue("politik").items.first()
        val hidden = build(history = ReadHistory(listOf(HistoryEntry.of(p0).copy(hiddenAt = 1L))))
        assertEquals(listOf("Politik zwei", "Sport eins", "KI eins"), hidden.stories.map { it.headline })

        val read = ReadHistory(listOf(HistoryEntry.of(p0).copy(readAt = 1L)))
        assertEquals("a read story stays while read ones are not hidden", "Politik eins", build(history = read).stories.first().headline)
        assertEquals("Politik zwei", build(history = read, settings = settings.copy(hideRead = true)).stories.first().headline)
    }

    @Test
    fun `weather that is no longer fresh names its time and loses the condition`() {
        val fourHoursOn = build(now = ZonedDateTime.parse("2026-10-06T09:40:00+02:00")).weather!!
        assertEquals("Bad Düben · Stand 05:30 Uhr", fourHoursOn.place)
        assertEquals("9°", fourHoursOn.temperature)
        assertTrue("the day window is still today's", fourHoursOn.summary.isNotEmpty())
        assertTrue(fourHoursOn.description.endsWith("Stand 05:30 Uhr"))

        val stillFresh = build(now = ZonedDateTime.parse("2026-10-06T08:30:00+02:00")).weather!!
        assertFalse("Stand" in stillFresh.place)
    }

    @Test
    fun `the second weather line goes once its day is over`() {
        val evening = weather.copy(fetchedAt = "2026-10-06T22:00:00+02:00")
        val nextMorning = build(weather = evening, now = ZonedDateTime.parse("2026-10-07T06:00:00+02:00")).weather!!

        assertEquals("Bad Düben · Stand 22:00 Uhr", nextMorning.place)
        assertEquals("yesterday's range says nothing about today", "", nextMorning.summary)
    }

    @Test
    fun `weather older than twelve hours is left out and a line says so`() {
        val content = build(now = ZonedDateTime.parse("2026-10-06T17:31:00+02:00"))

        assertNull(content.weather)
        assertEquals(WidgetStrings.of(AppLanguage.DE).weatherOutdated, content.weatherNote)
        assertEquals("the stories do not depend on it", 3, content.stories.size)
        assertNull(content.empty)

        // Old weather and no story at all: still not the first-start text, the app was used before.
        val nothingCurrent = build(news = emptyMap(), now = ZonedDateTime.parse("2026-10-08T08:00:00+02:00"))
        assertNull(nothingCurrent.empty)
        assertNotNull(nothingCurrent.weatherNote)
        assertNotNull(nothingCurrent.storiesNote)

        val unreadable = build(weather = weather.copy(fetchedAt = "gestern"))
        assertNull("a snapshot without a readable time counts as old", unreadable.weather)
    }

    private fun alert(id: String, severity: AlertSeverity, event: String, expires: String? = "2026-10-06T12:00:00+02:00") =
        OfficialAlert(id = id, severity = severity, expires = expires, eventDe = event.uppercase(), eventEn = event.lowercase())

    private fun warned(vararg alerts: OfficialAlert, fetchedAt: String = "2026-10-06T05:30:00+02:00") =
        weather.copy(alerts = OfficialAlerts(fetchedAt, true, alerts.toList()))

    @Test
    fun `the strongest standing official warning is one line with its level in words`() {
        val content = build(weather = warned(alert("a", AlertSeverity.MINOR, "Nebel"), alert("b", AlertSeverity.MODERATE, "Frost")))

        val warning = content.warning!!
        assertEquals(2, warning.level)
        assertEquals("Frost · Markantes Wetter", warning.text)
        assertEquals("Amtliche Warnung, Stufe 2 von 4: Frost, Markantes Wetter", warning.description)

        val english = build(weather = warned(alert("b", AlertSeverity.MODERATE, "Frost")), settings = settings.copy(uiLanguage = AppLanguage.EN)).warning!!
        assertTrue(english.text.startsWith("Frost · "))
        assertNotEquals(warning.text, english.text)
    }

    @Test
    fun `no warning line without a standing warning`() {
        assertNull("ended", build(weather = warned(alert("a", AlertSeverity.SEVERE, "Sturm", expires = "2026-10-06T06:00:00+02:00"))).warning)
        assertNull("switched off in the settings", build(weather = warned(alert("a", AlertSeverity.SEVERE, "Sturm")), settings = settings.copy(officialWarnings = false)).warning)
        // The weather itself is too old to show: a warning never stands alone.
        val old = build(weather = warned(alert("a", AlertSeverity.SEVERE, "Sturm", expires = null)), now = ZonedDateTime.parse("2026-10-06T18:00:00+02:00"))
        assertNull(old.weather)
        assertNull(old.warning)
    }

    @Test
    fun `the words follow the interface language`() {
        val english = build(settings = settings.copy(uiLanguage = AppLanguage.EN))
        val german = build()

        assertNotEquals(german.weather!!.place, english.weather!!.place)
        assertEquals(weatherPlaceLine(weather.toWeatherUi(AppLanguage.EN), AppLanguage.EN), english.weather!!.place)
        assertEquals(WidgetStrings.of(AppLanguage.FR).noWeather, build(weather = null, settings = settings.copy(uiLanguage = AppLanguage.FR)).weatherNote)
    }
}
