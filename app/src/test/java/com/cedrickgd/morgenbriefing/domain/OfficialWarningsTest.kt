package com.cedrickgd.morgenbriefing.domain

import com.cedrickgd.morgenbriefing.data.BERLIN
import com.cedrickgd.morgenbriefing.data.model.AlertSeverity
import com.cedrickgd.morgenbriefing.data.model.OfficialAlert
import com.cedrickgd.morgenbriefing.data.model.OfficialAlerts
import com.cedrickgd.morgenbriefing.i18n.AlertStrings
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class OfficialWarningsTest {
    /** Saturday, 5 December 2026, 14:30 in Berlin. */
    private val now = ZonedDateTime.of(2026, 12, 5, 14, 30, 0, 0, BERLIN)
    private val fetched = "2026-12-05T14:20:00+01:00"

    private fun alert(
        id: String,
        severity: AlertSeverity = AlertSeverity.MINOR,
        onset: String? = "2026-12-05T10:00:00+01:00",
        expires: String? = "2026-12-06T10:00:00+01:00",
        eventDe: String = "FROST",
        eventEn: String = "frost",
    ) = OfficialAlert(id = id, severity = severity, onset = onset, expires = expires, eventDe = eventDe, eventEn = eventEn)

    private fun active(vararg alerts: OfficialAlert, fetchedAt: String = fetched, covered: Boolean = true) =
        OfficialWarnings.active(OfficialAlerts(fetchedAt, covered, alerts.toList()), now.toInstant()).map { it.id }

    @Test
    fun `a warning that has ended is gone, one that ends later or never stays`() {
        val ended = alert("ended", expires = "2026-12-05T14:00:00+01:00")
        val endsNow = alert("ends-now", expires = "2026-12-05T14:30:00+01:00")
        val standing = alert("standing", expires = "2026-12-05T14:31:00+01:00")
        val open = alert("open", expires = null)
        val unreadable = alert("unreadable", expires = "soon")

        assertEquals(listOf("open", "standing", "unreadable"), active(ended, endsNow, standing, open, unreadable).sorted())
    }

    @Test
    fun `an end given in another offset is compared as the same moment`() {
        // 13:20 UTC is 14:20 in Berlin: over. 13:40 UTC is 14:40: still standing.
        assertEquals(listOf("b"), active(alert("a", expires = "2026-12-05T13:20:00+00:00"), alert("b", expires = "2026-12-05T13:40:00+00:00")))
    }

    @Test
    fun `the strongest warning comes first, among equals the one that starts first`() {
        val frost = alert("frost", AlertSeverity.MINOR, onset = "2026-12-05T08:00:00+01:00")
        val storm = alert("storm", AlertSeverity.SEVERE, onset = "2026-12-05T20:00:00+01:00")
        val ice = alert("ice", AlertSeverity.MINOR, onset = "2026-12-05T06:00:00+01:00")
        val extreme = alert("extreme", AlertSeverity.EXTREME, onset = "2026-12-06T02:00:00+01:00")
        val gusts = alert("gusts", AlertSeverity.MODERATE, onset = null)

        assertEquals(listOf("extreme", "storm", "gusts", "ice", "frost"), active(frost, storm, ice, extreme, gusts))
    }

    @Test
    fun `the levels count from one to four in the DWD's order`() {
        assertEquals(listOf(1, 2, 3, 4), AlertSeverity.entries.map { it.level })
        assertEquals(
            listOf(AlertSeverity.MINOR, AlertSeverity.MODERATE, AlertSeverity.SEVERE, AlertSeverity.EXTREME),
            AlertSeverity.entries.sorted(),
        )
    }

    @Test
    fun `nothing is shown outside Germany, without an answer or for a stale one`() {
        assertTrue(OfficialWarnings.active(null, now.toInstant()).isEmpty())
        assertTrue(active(alert("a"), covered = false).isEmpty())
        // Asked 13 hours ago and never since: nobody knows whether it still stands.
        assertTrue(active(alert("a", expires = null), fetchedAt = "2026-12-05T01:29:00+01:00").isEmpty())
        assertEquals(listOf("a"), active(alert("a", expires = null), fetchedAt = "2026-12-05T02:31:00+01:00"))
        assertTrue(active(alert("a"), fetchedAt = "").isEmpty())
    }

    @Test
    fun `the DWD's shouted events become titles`() {
        assertEquals("Frost", OfficialWarnings.germanEvent("FROST"))
        assertEquals("Glätte", OfficialWarnings.germanEvent("GLÄTTE"))
        assertEquals("Windböen", OfficialWarnings.germanEvent(" WINDBÖEN "))
        assertEquals("Starkes Gewitter", OfficialWarnings.germanEvent("STARKES GEWITTER"))
        assertEquals("Leichter Schneefall", OfficialWarnings.germanEvent("LEICHTER SCHNEEFALL"))
        assertEquals(
            "Schweres Gewitter mit Orkanböen, heftigem Starkregen und Hagel",
            OfficialWarnings.germanEvent("SCHWERES GEWITTER mit ORKANBÖEN, HEFTIGEM STARKREGEN und HAGEL"),
        )
        assertEquals("Extrem ergiebiger Dauerregen", OfficialWarnings.germanEvent("EXTREM ERGIEBIGER DAUERREGEN"))
        // A noun that only begins like an adjective stays a noun; short codes stay as they are.
        assertEquals("Gewitter mit Starkregen", OfficialWarnings.germanEvent("GEWITTER mit STARKREGEN"))
        assertEquals("Hohe UV-Belastung", OfficialWarnings.germanEvent("HOHE UV-BELASTUNG"))
        assertEquals("", OfficialWarnings.germanEvent(""))
    }

    @Test
    fun `German reads the German text, every other language the English one`() {
        val warning = OfficialAlert(
            id = "a", severity = AlertSeverity.MODERATE, eventDe = "STURMBÖEN", eventEn = "gale-force gusts",
            descriptionDe = "Es treten Sturmböen auf.", descriptionEn = "There is a risk of gale-force gusts.",
            instructionDe = "Achte auf herabfallende Äste.\n  \n Halte Abstand von Gerüsten. ", instructionEn = "",
        )

        assertEquals("Sturmböen", OfficialWarnings.event(warning, AppLanguage.DE))
        assertEquals("Es treten Sturmböen auf.", OfficialWarnings.description(warning, AppLanguage.DE))
        assertEquals("Achte auf herabfallende Äste.\nHalte Abstand von Gerüsten.", OfficialWarnings.instruction(warning, AppLanguage.DE))
        for (lang in listOf(AppLanguage.EN, AppLanguage.FR, AppLanguage.ES, AppLanguage.IT)) {
            assertEquals("Gale-force gusts", OfficialWarnings.event(warning, lang))
            assertEquals("There is a risk of gale-force gusts.", OfficialWarnings.description(warning, lang))
            // No English advice: the German one is better than none.
            assertEquals("Achte auf herabfallende Äste.\nHalte Abstand von Gerüsten.", OfficialWarnings.instruction(warning, lang))
        }
    }

    @Test
    fun `a warning without an event name is titled by its headline`() {
        val warning = OfficialAlert(id = "a", severity = AlertSeverity.MINOR, headlineDe = "Amtliche WARNUNG vor NEBEL", headlineEn = "Official WARNING of FOG")

        assertEquals("Amtliche WARNUNG vor NEBEL", OfficialWarnings.event(warning, AppLanguage.DE))
        assertEquals("Official WARNING of FOG", OfficialWarnings.event(warning, AppLanguage.IT))
        assertEquals("", OfficialWarnings.instruction(warning, AppLanguage.DE))
    }

    @Test
    fun `validity names the end, and the start only while it lies ahead`() {
        val running = alert("a", onset = "2026-12-05T10:00:00+01:00", expires = "2026-12-05T18:00:00+01:00")
        val tonight = alert("b", onset = "2026-12-05T18:00:00+01:00", expires = "2026-12-06T10:00:00+01:00")
        val longer = alert("c", onset = "2026-12-06T22:00:00+01:00", expires = "2026-12-08T06:00:00+01:00")
        val open = alert("d", onset = null, expires = null)

        assertEquals("bis 18:00 Uhr", OfficialWarnings.validity(running, now, AppLanguage.DE))
        assertEquals("ab 18:00 Uhr · bis morgen 10:00 Uhr", OfficialWarnings.validity(tonight, now, AppLanguage.DE))
        assertEquals("ab morgen 22:00 Uhr · bis Di 06:00 Uhr", OfficialWarnings.validity(longer, now, AppLanguage.DE))
        assertEquals("bis auf Weiteres", OfficialWarnings.validity(open, now, AppLanguage.DE))

        assertEquals("until 18:00", OfficialWarnings.validity(running, now, AppLanguage.EN))
        assertEquals("from 18:00 · until tomorrow 10:00", OfficialWarnings.validity(tonight, now, AppLanguage.EN))
        assertEquals("dès demain 22:00 · jusqu'à mar. 06:00", OfficialWarnings.validity(longer, now, AppLanguage.FR))
        assertEquals("desde las 18:00 · hasta mañana a las 10:00", OfficialWarnings.validity(tonight, now, AppLanguage.ES))
        assertEquals("dalle 18:00 · fino a domani alle 10:00", OfficialWarnings.validity(tonight, now, AppLanguage.IT))
        assertEquals("fino a nuovo avviso", OfficialWarnings.validity(open, now, AppLanguage.IT))
    }

    @Test
    fun `times are told in Berlin time whatever offset the DWD writes`() {
        // 17:00 UTC is 18:00 in Berlin in winter.
        val frost = alert("a", onset = "2026-12-05T17:00:00+00:00", expires = "2026-12-06T09:00:00+00:00")

        assertEquals("ab 18:00 Uhr · bis morgen 10:00 Uhr", OfficialWarnings.validity(frost, now, AppLanguage.DE))
    }

    @Test
    fun `every language has every label, and none shouts or uses a dash`() {
        for (lang in AppLanguage.entries) {
            val s = AlertStrings.of(lang)
            val texts = listOf(
                s.official, s.level(2, 4), s.from(null, "16:00"), s.from("x", "16:00"), s.until(null, "10:00"), s.until("x", "10:00"),
                s.untilFurtherNotice, s.span("a", "b"), s.whatToDo, s.source, s.asOf("07:42"), s.read, s.close,
            ) + AlertSeverity.entries.map(s::severity) + listOfNotNull(s.languageNote)
            texts.forEach { assertTrue("$lang: \"$it\"", it.isNotBlank() && it == it.trim()) }
            texts.forEach { assertFalse("$lang: \"$it\"", it.contains('\u2014') || it.contains('\u2013')) }
            assertEquals("$lang", AlertSeverity.entries.size, AlertSeverity.entries.map(s::severity).toSet().size)
            assertTrue("$lang", s.level(2, 4).contains("2") && s.level(2, 4).contains("4"))
        }
        // The DWD writes German and English: only the other three explain the English text.
        assertEquals(
            listOf(AppLanguage.FR, AppLanguage.ES, AppLanguage.IT),
            AppLanguage.entries.filter { AlertStrings.of(it).languageNote != null },
        )
    }
}
