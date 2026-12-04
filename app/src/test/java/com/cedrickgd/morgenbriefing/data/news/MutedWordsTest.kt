package com.cedrickgd.morgenbriefing.data.news

import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.data.news.MutedWords.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The muted words: which words the list takes, and which stories they hide. */
class MutedWordsTest {

    private fun story(headline: String, summary: String = "", source: String = "S", url: String = "https://example.org/a") =
        NewsItem(id = url, headline = headline, summary = summary, url = url, source = source, sourceId = "s", topicId = "sport")

    private fun muted(vararg words: String) = MutedWords.of(words.toList())

    // The list

    @Test
    fun `a word is stored trimmed, with single spaces`() {
        assertEquals(Entry.Accepted("Fußball"), MutedWords.check("  Fußball \n", emptyList()))
        assertEquals(Entry.Accepted("Heidi Klum"), MutedWords.check(" Heidi \t  Klum ", emptyList()))
        assertEquals(listOf("Tatort", "Heidi Klum"), MutedWords.add(listOf("Tatort"), "  Heidi   Klum"))
    }

    @Test
    fun `a word has 2 to 40 characters`() {
        assertEquals(Entry.TooShort, MutedWords.check("", emptyList()))
        assertEquals(Entry.TooShort, MutedWords.check("   ", emptyList()))
        assertEquals(Entry.TooShort, MutedWords.check("F", emptyList()))
        assertEquals(Entry.Accepted("FC"), MutedWords.check("FC", emptyList()))
        val forty = "a".repeat(MutedWords.MAX_LENGTH)
        assertEquals(Entry.Accepted(forty), MutedWords.check(forty, emptyList()))
        assertEquals(Entry.TooLong, MutedWords.check(forty + "a", emptyList()))
        // The spaces around a word do not count.
        assertEquals(Entry.Accepted(forty), MutedWords.check("  $forty  ", emptyList()))
    }

    @Test
    fun `a word needs two letters or digits`() {
        // Punctuation is no word: these would match every story or none.
        assertEquals(Entry.TooShort, MutedWords.check("!!", emptyList()))
        assertEquals(Entry.TooShort, MutedWords.check("C#", emptyList()))
        assertEquals(Entry.TooShort, MutedWords.check("- -", emptyList()))
        assertEquals(Entry.Accepted("F1"), MutedWords.check("F1", emptyList()))
        assertEquals(Entry.Accepted("24"), MutedWords.check("24", emptyList()))
    }

    @Test
    fun `the list takes 50 words`() {
        val almost = (1 until MutedWords.MAX_WORDS).map { "wort$it" }
        assertEquals(Entry.Accepted("Tatort"), MutedWords.check("Tatort", almost))
        val full = MutedWords.add(almost, "Tatort")
        assertEquals(MutedWords.MAX_WORDS, full.size)
        assertEquals(Entry.ListFull, MutedWords.check("Dschungelcamp", full))
        assertSame("a full list stays as it is", full, MutedWords.add(full, "Dschungelcamp"))
        // What is on the list already is named as that, full or not.
        assertEquals(Entry.Duplicate("Tatort"), MutedWords.check("tatort", full))
    }

    @Test
    fun `the same word in another spelling is not added twice`() {
        val words = listOf("Fußball", "Müller", "Heidi Klum")
        assertEquals(Entry.Duplicate("Fußball"), MutedWords.check("fussball", words))
        assertEquals(Entry.Duplicate("Fußball"), MutedWords.check("FUSSBALL", words))
        assertEquals(Entry.Duplicate("Müller"), MutedWords.check("Muller", words))
        assertEquals(Entry.Duplicate("Heidi Klum"), MutedWords.check("heidi   klum", words))
        assertEquals(Entry.Duplicate("Heidi Klum"), MutedWords.check("Heidi-Klum", words))
        assertSame(words, MutedWords.add(words, "FUSSBALL"))
        // A longer or shorter word is another word.
        assertEquals(Entry.Accepted("Fußballer"), MutedWords.check("Fußballer", words))
        assertEquals(Entry.Accepted("Klum"), MutedWords.check("Klum", words))
    }

    @Test
    fun `a phrase with spaces is one word of the list`() {
        assertEquals(Entry.Accepted("Germany's Next Topmodel"), MutedWords.check("Germany's Next Topmodel", emptyList()))
        assertEquals(listOf("Heidi Klum"), MutedWords.add(emptyList(), "Heidi Klum"))
    }

    @Test
    fun `a word is removed in any spelling`() {
        val words = listOf("Fußball", "Tatort", "Heidi Klum")
        assertEquals(listOf("Tatort", "Heidi Klum"), MutedWords.remove(words, "Fußball"))
        assertEquals(listOf("Fußball", "Tatort"), MutedWords.remove(words, "heidi klum"))
        assertEquals(words, MutedWords.remove(words, "Formel 1"))
    }

    @Test
    fun `a stored list is read as the rules allow it`() {
        val stored = listOf("  Fußball ", "F", "fussball", "", "x".repeat(41), "Heidi   Klum", "!!", "FC")
        assertEquals(listOf("Fußball", "Heidi Klum", "FC"), MutedWords.sanitize(stored))
        assertEquals(MutedWords.MAX_WORDS, MutedWords.sanitize((1..80).map { "wort$it" }).size)
        assertEquals("the first 50 stay", "wort50", MutedWords.sanitize((1..80).map { "wort$it" }).last())
        assertTrue(MutedWords.sanitize(emptyList()).isEmpty())
    }

    // Matching

    @Test
    fun `case does not count`() {
        val muted = muted("Tatort")
        assertTrue(muted.hides(story("TATORT heute aus Münster")))
        assertTrue(muted.hides(story("Der neue tatort im Check")))
        assertTrue(muted("DSCHUNGELCAMP").hides(story("Wer zieht ins Dschungelcamp?")))
    }

    @Test
    fun `eszett is ss`() {
        assertTrue(muted("Fußball").hides(story("Fussball: Die Schweiz gewinnt")))
        assertTrue(muted("Fussball").hides(story("Fußball am Wochenende")))
        assertTrue(muted("FUSSBALL").hides(story("Fußball am Wochenende")))
    }

    @Test
    fun `accents do not count`() {
        assertTrue(muted("Muller").hides(story("Thomas Müller verlängert")))
        assertTrue(muted("Müller").hides(story("Thomas Muller extends his contract")))
        assertTrue(muted("Mbappe").hides(story("Kylian Mbappé trifft doppelt")))
        assertTrue(muted("Señor").hides(story("El senor de los anillos")))
    }

    @Test
    fun `spaces, line breaks and punctuation are one space`() {
        val muted = muted("Heidi   Klum")
        assertTrue(muted.hides(story("Heidi\nKlum moderiert wieder")))
        assertTrue(muted.hides(story("Heidi  Klum: Die neue Staffel")))
        assertTrue(muted.hides(story("„Heidi-Klum“-Show startet")))
        // A soft hyphen inside a word leaves no trace.
        assertTrue(muted("Fußball").hides(story("Fuß­ball am Sonntag")))
    }

    @Test
    fun `a word of four characters or more is found inside longer words`() {
        val muted = muted("Fußball")
        assertTrue(muted.hides(story("Frauenfußball boomt")))
        assertTrue(muted.hides(story("Das Fußballspiel des Jahres")))
        assertTrue(muted.hides(story("Fußball-WM: Der Spielplan")))
        assertTrue(muted.hides(story("Hallenfußballturnier in Kiel")))
        assertFalse(muted.hides(story("Handball: Kiel gewinnt")))
        // Four characters are enough.
        assertTrue(muted("Klum").hides(story("Klums neue Show")))
    }

    @Test
    fun `a word of two or three characters is found only as a whole word`() {
        val fc = muted("FC")
        assertFalse(fc.hides(story("The Effect of rising prices")))
        assertFalse(fc.hides(story("BFC Dynamo steigt auf")))
        assertFalse(fc.hides(story("FCB vor dem Titel")))
        assertTrue(fc.hides(story("1. FC Köln verliert")))
        assertTrue(fc.hides(story("Der FC-Trainer geht")))
        assertTrue(fc.hides(story("Abschied vom FC")))
        val wm = muted("WM")
        assertTrue(wm.hides(story("WM 2026: Der Spielplan")))
        assertFalse(wm.hides(story("BMW mit Rekordgewinn")))
        val afd = muted("AfD")
        assertTrue(afd.hides(story("AfD legt in Umfrage zu")))
        assertFalse(afd.hides(story("Tafdienst gesucht")))
        // "ß" is one typed character: "Fuß" stays a short word and does not hide "Fußball".
        val foot = muted("Fuß")
        assertTrue(foot.hides(story("Spieler bricht sich den Fuß")))
        assertFalse(foot.hides(story("Fußball am Wochenende")))
    }

    @Test
    fun `a phrase is found as a phrase`() {
        val muted = muted("Heidi Klum")
        assertTrue(muted.hides(story("Heidi Klum kündigt neue Staffel an")))
        assertTrue(muted.hides(story("Heidi Klums Halloween-Party")))
        assertFalse(muted.hides(story("Heidi und Leni Klum auf dem Laufsteg")))
        assertFalse(muted.hides(story("Klum, Heidi")))
        assertFalse(muted.hides(story("Heidi kehrt ins Kino zurück")))
        // A short word at the edge of a phrase is a whole word there too.
        val club = muted("FC Bayern")
        assertTrue(club.hides(story("FC Bayern holt den Titel")))
        assertTrue(club.hides(story("Die Bilanz des FC Bayerns")))
        assertFalse(club.hides(story("BFC Bayern Hof spielt remis")))
        val race = muted("Formel 1")
        assertTrue(race.hides(story("Formel 1: Verstappen gewinnt")))
        assertFalse(race.hides(story("Formel 12 gesucht")))
    }

    @Test
    fun `the headline and the teaser count, nothing else`() {
        val muted = muted("Tatort")
        assertTrue(muted.hides(story("Der Sonntagskrimi", summary = "Der neue Tatort aus Kiel überzeugt.")))
        assertFalse(muted.hides(story("Der Sonntagskrimi", summary = "Ein Fall für zwei.", source = "Tatort-Blog", url = "https://example.org/tatort")))
        // A phrase does not reach from the end of the headline into the teaser.
        assertFalse(muted("Heidi Klum").hides(story("Abschied von Heidi", summary = "Klum äußert sich nicht.")))
        // A headline alone (the morning notification, a search suggestion).
        assertTrue(muted.hides("tatort heute"))
        assertFalse(muted.hides("polizeiruf heute"))
    }

    @Test
    fun `any of the words hides a story`() {
        val muted = muted("Tatort", "FC", "Heidi Klum")
        assertTrue(muted.hides(story("Tatort-Kritik")))
        assertTrue(muted.hides(story("Der FC gewinnt")))
        assertTrue(muted.hides(story("Neues von Heidi Klum")))
        assertFalse(muted.hides(story("Bundestag beschließt Haushalt")))
    }

    @Test
    fun `an empty list hides nothing and costs nothing`() {
        assertTrue(MutedWords.NONE.isEmpty)
        assertSame(MutedWords.NONE, MutedWords.of(emptyList()))
        // Nothing usable on the list is an empty list too.
        assertSame(MutedWords.NONE, MutedWords.of(listOf("", "F", "!!")))
        assertFalse(MutedWords.NONE.hides(story("Fußball am Wochenende", summary = "Tatort")))
        assertFalse(MutedWords.NONE.hides("Fußball"))
        assertFalse(muted("Tatort").isEmpty)
        // Text without a word in it never matches.
        assertFalse(muted("Tatort").hides(story("", summary = "  ")))
        assertFalse(muted("Tatort").hides("+++"))
    }

    @Test
    fun `lists that mute the same are equal`() {
        assertEquals(muted("Fußball", "FC"), muted("FUSSBALL", " fc "))
        assertEquals(muted("Fußball").hashCode(), muted("fussball").hashCode())
        assertNotEquals(muted("Fußball"), muted("Fußball", "FC"))
        assertNotEquals(muted("Fußball"), MutedWords.NONE)
    }
}
