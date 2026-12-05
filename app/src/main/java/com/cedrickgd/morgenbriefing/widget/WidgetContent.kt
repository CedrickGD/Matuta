package com.cedrickgd.morgenbriefing.widget

import com.cedrickgd.morgenbriefing.data.local.ReadHistory
import com.cedrickgd.morgenbriefing.data.model.AlertSeverity
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.ArticleStatus
import com.cedrickgd.morgenbriefing.data.model.TopicNews
import com.cedrickgd.morgenbriefing.data.model.WeatherSnapshot
import com.cedrickgd.morgenbriefing.domain.Condition
import com.cedrickgd.morgenbriefing.domain.Fmt
import com.cedrickgd.morgenbriefing.domain.OfficialWarnings
import com.cedrickgd.morgenbriefing.i18n.AlertStrings
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.FeedStrings
import com.cedrickgd.morgenbriefing.i18n.WidgetStrings
import com.cedrickgd.morgenbriefing.listen.BriefingContent
import com.cedrickgd.morgenbriefing.notify.briefingStories
import com.cedrickgd.morgenbriefing.notify.topStoryFilter
import com.cedrickgd.morgenbriefing.ui.brief.toWeatherUi
import com.cedrickgd.morgenbriefing.ui.components.heroDescription
import com.cedrickgd.morgenbriefing.ui.today.weatherPlaceLine
import com.cedrickgd.morgenbriefing.ui.today.weatherSummaryLine
import com.cedrickgd.morgenbriefing.util.isOlderThan
import java.time.Duration
import java.time.ZonedDateTime

/*
 * What the home-screen widget shows, as plain values in the interface language. Decided here,
 * pure and unit-tested; WidgetViews only lays the values out.
 */

/** The weather at home ("Vor der Tür"), in the words of the collapsed weather card on "Heute". */
internal data class WidgetWeather(
    val condition: Condition,
    val isDay: Boolean,
    /** "9°", "-12°". */
    val temperature: String,
    /** "Berlin · sonnig"; "Berlin · Stand 05:12 Uhr" once the weather is no longer fresh. */
    val place: String,
    /** The card's second line (the day window's range, its rain, the clothing tip); empty once that window has passed. */
    val summary: String,
    /** The whole block in one sentence, for a screen reader. */
    val description: String,
)

/** The strongest standing warning of the Deutscher Wetterdienst, as one line. */
internal data class WidgetWarning(
    /** 1 to 4, the DWD's level: picks the colour of the sign beside the words. */
    val level: Int,
    /** "Frost · Markantes Wetter": the event and the level in words. */
    val text: String,
    val description: String,
)

/** One of the top stories; a tap opens it in the reader. */
internal data class WidgetStory(
    val id: String,
    val topicId: String,
    val headline: String,
    val source: String,
) {
    val description: String get() = listOf(headline, source).filter { it.isNotEmpty() }.joinToString(", ")
}

/** Shown alone before the app has loaded anything. */
internal data class WidgetEmpty(val title: String, val text: String)

internal data class WidgetContent(
    val weather: WidgetWeather?,
    /** Only ever beside [weather]. */
    val warning: WidgetWarning?,
    val stories: List<WidgetStory>,
    /** Stands where the weather would, while there is none to show. */
    val weatherNote: String?,
    /** Stands where the stories would, while there are none to show. */
    val storiesNote: String?,
    /** Set when there is nothing at all; every other field is empty then. */
    val empty: WidgetEmpty?,
)

/** Builds the widget's content from what the app already holds; nothing is fetched. Pure. */
internal object WidgetContents {
    /** The widget's headlines: the first ones "Briefing anhören" would read. */
    const val STORIES = 3

    /** Up to this age the weather reads as the weather of this moment (as the spoken briefing has it). */
    val WEATHER_FRESH_FOR: Duration = BriefingContent.WEATHER_MAX_AGE

    /**
     * Older weather is shown with the time it is from, up to this age; after that it is left out.
     * Twelve hours keep the clock time unambiguous without naming a day.
     */
    val WEATHER_SHOWN_FOR: Duration = Duration.ofHours(12)

    /**
     * @param weather the snapshot "Heute" shows, null when there is none.
     * @param news the topics' stories as the feed holds them.
     * @param history and [status]: the stories are chosen as "Briefing anhören" chooses its own
     *   ([briefingStories] with [topStoryFilter]), so muted words, switched-off sources, hidden
     *   and read stories and "nur vollständige Artikel" all apply.
     */
    fun build(
        weather: WeatherSnapshot?,
        news: Map<String, TopicNews>,
        settings: AppSettings,
        history: ReadHistory,
        status: (String) -> ArticleStatus,
        now: ZonedDateTime,
    ): WidgetContent {
        val lang = settings.language
        val stories = briefingStories(news, settings, STORIES, topStoryFilter(settings, history, status))
            .map { WidgetStory(id = it.id, topicId = it.topicId, headline = it.headline.trim(), source = it.source.trim()) }
        val loadedStories = news.values.any { it.items.isNotEmpty() }
        val strings = WidgetStrings.of(lang)
        if (weather == null && !loadedStories) {
            return WidgetContent(null, null, emptyList(), null, null, WidgetEmpty(strings.emptyTitle, strings.emptyText))
        }
        val shown = weather?.takeIf { !isOlderThan(it.fetchedAt, now.toInstant(), WEATHER_SHOWN_FOR) }
        return WidgetContent(
            weather = shown?.let { weather(it, settings, now, lang) },
            warning = shown?.let { warning(it, settings, now, lang) },
            stories = stories,
            weatherNote = when {
                shown != null -> null
                weather == null -> strings.noWeather
                else -> strings.weatherOutdated
            },
            storiesNote = when {
                stories.isNotEmpty() -> null
                loadedStories -> FeedStrings.of(lang).noArticlesRightNow
                else -> FeedStrings.of(lang).noArticlesYet
            },
            empty = null,
        )
    }

    private fun weather(snapshot: WeatherSnapshot, settings: AppSettings, now: ZonedDateTime, lang: AppLanguage): WidgetWeather {
        val ui = snapshot.toWeatherUi(lang)
        val fresh = !isOlderThan(snapshot.fetchedAt, now.toInstant(), WEATHER_FRESH_FOR)
        val asOf = ui.updatedClock.takeIf { !fresh && it.isNotEmpty() }?.let { AlertStrings.of(lang).asOf(it) }
        val place = if (asOf == null) {
            weatherPlaceLine(ui, lang)
        } else {
            listOf(snapshot.home.place.name.trim(), asOf).filter { it.isNotEmpty() }.joinToString(" · ")
        }
        // The card's line speaks of the snapshot's day window; once that day is over it says nothing about today.
        val windowStands = snapshot.day.date.trim() >= now.toLocalDate().toString()
        val summary = if (windowStands) weatherSummaryLine(ui, settings.weatherCards, lang) else ""
        return WidgetWeather(
            condition = ui.condition,
            isDay = ui.isDay,
            temperature = Fmt.temp(snapshot.home.current.temp),
            place = place,
            summary = summary,
            description = listOfNotNull(heroDescription(snapshot.home, ui.condition, lang), summary.ifEmpty { null }, asOf)
                .joinToString(". "),
        )
    }

    private fun warning(snapshot: WeatherSnapshot, settings: AppSettings, now: ZonedDateTime, lang: AppLanguage): WidgetWarning? {
        if (!settings.officialWarnings) return null
        val alert = OfficialWarnings.active(snapshot.alerts, now.toInstant()).firstOrNull() ?: return null
        val strings = AlertStrings.of(lang)
        val words = listOf(OfficialWarnings.event(alert, lang), strings.severity(alert.severity))
            .filter { it.isNotBlank() }
            .distinct()
        return WidgetWarning(
            level = alert.severity.level,
            text = words.joinToString(" · "),
            description = "${strings.official}, ${strings.level(alert.severity.level, AlertSeverity.entries.size)}: ${words.joinToString(", ")}",
        )
    }
}
