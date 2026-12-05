package com.cedrickgd.morgenbriefing.domain

import com.cedrickgd.morgenbriefing.data.model.OfficialAlert
import com.cedrickgd.morgenbriefing.data.model.OfficialAlerts
import com.cedrickgd.morgenbriefing.i18n.AlertStrings
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.FormatStrings
import com.cedrickgd.morgenbriefing.util.isOlderThan
import com.cedrickgd.morgenbriefing.util.parseInstantOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * What "Heute" shows of the DWD's warnings ([OfficialAlerts]): which ones still stand, in which
 * order, and their words in the interface language. The DWD writes German and English only, so
 * every other language reads the English text. Pure.
 */
object OfficialWarnings {
    /**
     * An answer older than this is not shown any more: without a fresh one (no network since last
     * night) nobody knows whether the DWD has lifted or raised a warning in the meantime.
     */
    val SHOWN_FOR: Duration = Duration.ofHours(12)

    /**
     * The warnings to show at [now]: those that have not ended, the strongest first, among equals
     * the one that starts first. Empty outside Germany, without an answer and for a stale one.
     */
    fun active(alerts: OfficialAlerts?, now: Instant): List<OfficialAlert> {
        if (alerts == null || !alerts.covered || isOlderThan(alerts.fetchedAt, now, SHOWN_FOR)) return emptyList()
        return alerts.alerts
            .filter { alert -> parseInstantOrNull(alert.expires)?.isAfter(now) ?: true }
            .sortedWith(
                compareByDescending<OfficialAlert> { it.severity }
                    .thenBy { parseInstantOrNull(it.onset) ?: Instant.MIN }
                    .thenBy { it.id },
            )
    }

    /** "Frost", "Icy surfaces": the event as a title. Falls back to the headline, then to the other language. */
    fun event(alert: OfficialAlert, lang: AppLanguage): String {
        val german = germanEvent(alert.eventDe).ifEmpty { alert.headlineDe.trim() }
        val english = alert.eventEn.trim().replaceFirstChar { it.titlecase(Locale.ENGLISH) }.ifEmpty { alert.headlineEn.trim() }
        return if (lang == AppLanguage.DE) german.ifEmpty { english } else english.ifEmpty { german }
    }

    /** What is expected, in the DWD's own words. */
    fun description(alert: OfficialAlert, lang: AppLanguage): String =
        pick(alert.descriptionDe, alert.descriptionEn, lang)

    /** What to do; empty when the DWD gives no advice for this warning. */
    fun instruction(alert: OfficialAlert, lang: AppLanguage): String =
        pick(alert.instructionDe, alert.instructionEn, lang)

    /**
     * "bis 10:00 Uhr", "ab 16:00 Uhr · bis morgen 10:00 Uhr", "bis auf Weiteres". The start is
     * named only while it lies ahead of [now]; a day is named only when it is not today.
     */
    fun validity(alert: OfficialAlert, now: ZonedDateTime, lang: AppLanguage): String {
        val strings = AlertStrings.of(lang)
        val from = parseInstantOrNull(alert.onset)?.takeIf { it.isAfter(now.toInstant()) }
        val until = parseInstantOrNull(alert.expires)
        val end = if (until == null) {
            strings.untilFurtherNotice
        } else {
            strings.until(dayWord(until, now, lang), clock(until, now))
        }
        return if (from == null) end else strings.span(strings.from(dayWord(from, now, lang), clock(from, now)), end)
    }

    /** "07:42" in the time zone of [now]. */
    fun clock(at: Instant, now: ZonedDateTime): String {
        val local = at.atZone(now.zone)
        return String.format(Locale.ROOT, "%02d:%02d", local.hour, local.minute)
    }

    /** Null today, "morgen" tomorrow, "Sa" on any other day, in the time zone of [now]. */
    internal fun dayWord(at: Instant, now: ZonedDateTime, lang: AppLanguage): String? {
        val day = at.atZone(now.zone).toLocalDate()
        val format = FormatStrings.of(lang)
        return when (ChronoUnit.DAYS.between(now.toLocalDate(), day)) {
            0L -> null
            1L -> format.tomorrow
            else -> format.weekdaysShort[day.dayOfWeek.value - 1]
        }
    }

    /**
     * The DWD shouts its events ("SCHWERES GEWITTER mit ORKANBÖEN, HEFTIGEM STARKREGEN und
     * HAGEL"). As a title that reads "Schweres Gewitter mit Orkanböen, heftigem Starkregen und
     * Hagel": shouted words become capitalised nouns, the DWD's handful of adjectives go lower
     * case after the first word, short codes ("UV") and words already in lower case stay.
     */
    internal fun germanEvent(raw: String): String {
        var first = true
        return WORD.replace(raw.trim()) { match ->
            val word = match.value
            val lead = first
            first = false
            when {
                word.length <= 2 || word != word.uppercase(GERMAN) -> word
                !lead && isAdjective(word) -> word.lowercase(GERMAN)
                else -> word.substring(0, 1) + word.substring(1).lowercase(GERMAN)
            }
        }
    }

    private fun isAdjective(word: String): Boolean =
        ADJECTIVE_STEMS.any { stem -> word.startsWith(stem) && word.substring(stem.length) in ADJECTIVE_ENDINGS }

    private fun pick(german: String, english: String, lang: AppLanguage): String {
        val text = if (lang == AppLanguage.DE) german.ifBlank { english } else english.ifBlank { german }
        return text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    }

    private val GERMAN: Locale = Locale.GERMAN
    private val WORD = Regex("""\p{L}+""")

    /** The adjectives the DWD's event names are built with, as stems. */
    private val ADJECTIVE_STEMS = listOf(
        "STARK", "SCHWER", "HEFTIG", "LEICHT", "EXTREM", "ERGIEBIG", "ORKANARTIG", "MARKANT", "STRENG", "GERING", "VERBREITET", "HOH",
    )
    private val ADJECTIVE_ENDINGS = setOf("", "E", "EM", "EN", "ER", "ES")
}
