package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.BriefingStrings
import com.cedrickgd.morgenbriefing.i18n.ListenStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingStringsTest {

    /** Every fixed text (`val`) of [BriefingStrings], per language. */
    private val fixed: Map<AppLanguage, Map<String, String>> = AppLanguage.entries.associateWith { lang ->
        val strings = BriefingStrings.of(lang)
        BriefingStrings::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == String::class.java && it.name.startsWith("get") }
            .associate { it.name to it.invoke(strings) as String }
    }

    /** The fixed texts plus what the functions build, per language. */
    private fun all(lang: AppLanguage): List<String> {
        val s = BriefingStrings.of(lang)
        return fixed.getValue(lang).values + listOf(
            s.position(3, 8), s.storyOf(3, 8), s.weatherTitle("Leipzig"),
            s.opening("X", 1, "Y"), s.opening("X", 5, "Y"), s.now("Leipzig", "9°"),
            s.window(null, false, 10, 18), s.window(null, true, 10, 18), s.window("Leipzig", false, 0, 12), s.window("Leipzig", true, 1, 13),
            s.degrees(-3), s.degrees(0), s.degrees(1), s.degrees(21), s.metres("400"), s.kilometres("1,5"),
            s.clock(7, 18), s.clock(19, 0), s.hours(15).orEmpty(),
        ).filter { it.isNotEmpty() }
    }

    @Test
    fun `every text exists in every language`() {
        val german = fixed.getValue(AppLanguage.DE)
        assertEquals(12, german.size)
        // The product's word for it and the units' own spelling aside, every language has its own text.
        val shared = setOf("getStatusBriefing", "getName")
        fixed.forEach { (lang, texts) ->
            assertEquals("$lang lacks a text", german.keys, texts.keys)
            texts.forEach { (name, text) ->
                assertTrue("$name in $lang is blank", text.isNotBlank())
                assertEquals("$name in $lang has stray spaces", text.trim(), text)
                if (lang != AppLanguage.DE && name !in shared) assertNotEquals("$name in $lang copies German", german[name], text)
            }
        }
    }

    @Test
    fun `no dash stands in for a comma or a colon`() {
        AppLanguage.entries.forEach { lang ->
            all(lang).forEach { text -> assertFalse("$lang: $text", '—' in text || '–' in text) }
        }
    }

    @Test
    fun `French says tu, never vous`() {
        val formal = Regex("""\b(vous|votre|vos)\b""", RegexOption.IGNORE_CASE)
        all(AppLanguage.FR).forEach { assertFalse("formal French: $it", formal.containsMatchIn(it)) }
        assertEquals("Ton briefing du lundi 3 mars.", BriefingStrings.of(AppLanguage.FR).opening("lundi", 3, "mars"))
    }

    @Test
    fun `the button says what a tap does`() {
        assertEquals(listOf("Briefing anhören", "Briefing pausieren", "Briefing fortsetzen"), BriefingStrings.of(AppLanguage.DE).run { listOf(play, pause, resume) })
        assertEquals(listOf("Play briefing", "Pause briefing", "Resume briefing"), BriefingStrings.of(AppLanguage.EN).run { listOf(play, pause, resume) })
        // Sentence case, a full stop after a sentence, none after a label.
        AppLanguage.entries.forEach { lang ->
            val s = BriefingStrings.of(lang)
            listOf(s.stillLoading, s.nothingToPlay).forEach { assertTrue("$lang: $it", it.endsWith(".") && it.length < 70) }
            listOf(s.play, s.pause, s.resume, s.previous, s.next).forEach { assertFalse("$lang: $it", it.endsWith(".")) }
        }
    }

    @Test
    fun `the player says which story it is at`() {
        assertEquals("3 VON 8", BriefingStrings.of(AppLanguage.DE).position(3, 8))
        assertEquals("3 OF 8", BriefingStrings.of(AppLanguage.EN).position(3, 8))
        assertEquals("3 SUR 8", BriefingStrings.of(AppLanguage.FR).position(3, 8))
        assertEquals("3 DE 8", BriefingStrings.of(AppLanguage.ES).position(3, 8))
        assertEquals("3 DI 8", BriefingStrings.of(AppLanguage.IT).position(3, 8))
        assertEquals("Meldung 3 von 8", BriefingStrings.of(AppLanguage.DE).storyOf(3, 8))
        assertEquals("Story 3 of 8", BriefingStrings.of(AppLanguage.EN).storyOf(3, 8))
    }

    @Test
    fun `the status line fits a narrow player too`() {
        val listen = ListenStrings.of(AppLanguage.DE)
        val strings = BriefingStrings.of(AppLanguage.DE)
        val third = BriefingPosition(index = 3, size = 9, intro = true)
        val reading = ListenState(speaking = true, briefing = third)
        assertEquals(listOf("BRIEFING · 3 VON 8", "3 VON 8"), briefingStatusLines(reading, third, listen, strings))
        assertEquals(listOf("PAUSIERT · 3 VON 8", "3 VON 8"), briefingStatusLines(reading.copy(speaking = false, paused = true), third, listen, strings))
        assertEquals("STIMME WIRD VORBEREITET · 3 VON 8", briefingStatusLines(reading.copy(preparing = true), third, listen, strings).first())
        // The opening and the weather are no story: no count.
        val weather = BriefingPosition(index = 0, size = 9, intro = true)
        assertEquals(listOf("BRIEFING"), briefingStatusLines(reading.copy(briefing = weather), weather, listen, strings))
    }

    @Test
    fun `a story of the briefing is not an article being read`() {
        val article = ListenState(speaking = true, articleKey = "a")
        assertTrue(article.isReading("a"))
        assertFalse(article.isReading("b"))
        // The briefing passes story "a": its own "Zuhören" must start the article, not pause the briefing.
        val passing = article.copy(briefing = BriefingPosition(index = 0, size = 3, intro = false))
        assertFalse(passing.isReading("a"))
        assertTrue(passing.active)
        assertTrue(passing.showsMiniPlayer())
    }
}
