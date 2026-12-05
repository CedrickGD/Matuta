package com.cedrickgd.morgenbriefing.domain

import com.cedrickgd.morgenbriefing.data.model.WeatherSnapshot
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.BriefingStrings
import com.cedrickgd.morgenbriefing.i18n.FormatStrings
import com.cedrickgd.morgenbriefing.i18n.WeatherStrings
import java.time.LocalDate

/**
 * The weather as the briefing's voice says it. The sentences are the ones the morning
 * notification writes ([WeatherInsights.homeNote], [WeatherInsights.daySummary], the clothing
 * tip), with what only reads well on a screen put into words: "9°" becomes "9 Grad", "-3°"
 * "minus 3 Grad", "50 km/h" "50 Kilometer pro Stunde", "07:18" "7 Uhr 18", a dash between two
 * clauses a comma.
 * Pure, unit-tested in every language.
 */
object SpokenWeather {

    /** "Dein Briefing für Samstag, den 5. Dezember." */
    fun opening(date: LocalDate, lang: AppLanguage): String {
        val format = FormatStrings.of(lang)
        return BriefingStrings.of(lang).opening(
            weekday = format.weekdays[date.dayOfWeek.value - 1],
            day = date.dayOfMonth,
            month = format.months[date.monthValue - 1],
        )
    }

    /**
     * The weather of [s] in spoken sentences: the temperature at home, stepping outside right
     * now, the day's window, and the clothing tip unless [clothingTip] is off (the switch
     * "Anziehen" of the settings, as in the notification).
     */
    fun sentences(s: WeatherSnapshot, lang: AppLanguage, clothingTip: Boolean = true): List<String> {
        val strings = BriefingStrings.of(lang)
        val current = s.home.current
        val now = if (current.temp.isFinite()) {
            val temp = Fmt.temp(current.temp)
            val feels = Fmt.temp(current.feels).takeIf { current.feels.isFinite() && it != temp }
            strings.now(s.home.place.name, temp) + (feels?.let { ", ${WeatherStrings.of(lang).feelsLike(it)}" } ?: "") + "."
        } else {
            null
        }
        val elsewhere = s.day.place.name.takeIf { it != s.home.place.name }
        val window = strings.window(elsewhere, s.day.isTomorrow, s.day.startHour, s.day.endHour)
        return listOfNotNull(
            now,
            WeatherInsights.homeNote(s, lang),
            "$window: ${WeatherInsights.daySummary(s, lang)}",
            if (clothingTip) WeatherInsights.clothing(s, lang).short else null,
        ).map { speakable(it, lang) }.filter { it.isNotEmpty() }
    }

    /** [text] with temperatures, units, ranges and dashes written the way they are said in [lang]. */
    fun speakable(text: String, lang: AppLanguage): String {
        val words = BriefingStrings.of(lang)
        var out = TIME.replace(text) { match -> words.clock(match.groupValues[1].toInt(), match.groupValues[2].toInt()) }
        out = TEMPERATURE.replace(out) { match -> words.degrees(match.groupValues[1].toInt()) }
        // A temperature that is unknown ("–°") is not said at all.
        out = out.replace("–°", "").replace("°", "")
        out = RANGE.replace(out) { match -> "${match.groupValues[1]} ${words.rangeWord} ${match.groupValues[2]}" }
        out = CLAUSE_DASH.replace(out, ", ")
        out = KMH.replace(out) { match -> "${match.groupValues[1]} ${words.kilometresPerHour}" }
        out = PERCENT.replace(out) { match -> "${match.groupValues[1]} ${words.percent}" }
        out = KILOMETRES.replace(out) { match -> words.kilometres(match.groupValues[1]) }
        out = METRES.replace(out) { match -> words.metres(match.groupValues[1]) }
        out = HOUR_SHORT.replace(out) { match -> words.hours(match.groupValues[1].toInt()) ?: match.value }
        return SPACES.replace(out, " ").replace(" ,", ",").trim()
    }

    private val TIME = Regex("""\b(\d{1,2}):(\d{2})\b""")
    private val TEMPERATURE = Regex("""(?<![\d.,])(-?\d+)\s?°""")
    private val RANGE = Regex("""(\d)\s?[–—]\s?(\d)""")
    private val CLAUSE_DASH = Regex("""\s[–—]\s""")
    private val KMH = Regex("""(\d+)\s?km/h""")
    private val PERCENT = Regex("""(\d+)\s?%""")
    private val KILOMETRES = Regex("""(\d+(?:[.,]\d+)?)\s?km\b""")
    private val METRES = Regex("""(\d+(?:[.,]\d+)?)\s?m\b""")
    private val HOUR_SHORT = Regex("""(\d{1,2})\s?h\b""")
    private val SPACES = Regex("""\s+""")
}
