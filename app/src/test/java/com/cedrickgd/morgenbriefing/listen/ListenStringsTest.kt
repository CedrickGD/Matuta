package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.ListenStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenStringsTest {

    /** Every fixed text (`val`) of [ListenStrings], per language. */
    private val fixed: Map<AppLanguage, Map<String, String>> = AppLanguage.entries.associateWith { lang ->
        val strings = ListenStrings.of(lang)
        ListenStrings::class.java.methods
            .filter { it.parameterCount == 0 && it.returnType == String::class.java && it.name.startsWith("get") }
            .associate { it.name to it.invoke(strings) as String }
    }

    @Test
    fun `every fixed text exists in every language and is translated`() {
        val german = fixed.getValue(AppLanguage.DE)
        assertTrue(german.size > 40)
        fixed.forEach { (lang, texts) ->
            texts.forEach { (name, text) ->
                assertTrue("$name in $lang is blank", text.isNotBlank())
                assertEquals("$name in $lang has stray spaces", text.trim(), text)
            }
            if (lang != AppLanguage.DE) {
                val same = texts.filter { (name, text) -> german[name] == text }
                assertTrue("$lang copies German: ${same.keys}", same.size <= texts.size / 10)
            }
        }
    }

    @Test
    fun `French says tu, never vous`() {
        val french = ListenStrings.of(AppLanguage.FR)
        val texts = fixed.getValue(AppLanguage.FR).values + listOf(
            french.noVoiceFor("en"), french.onlineOnlyFor("en"), french.notInstalledVoices(3), french.languageFixedHint("de"),
        )
        val formal = Regex("""\b(vous|votre|vos)\b""", RegexOption.IGNORE_CASE)
        texts.forEach { assertFalse("formal French: $it", formal.containsMatchIn(it)) }
    }

    @Test
    fun `the honest notes name the language`() {
        assertEquals(
            "Auf diesem Handy ist keine englische Stimme installiert. Solche Artikel liest dann die Stimme in der Sprache deines Handys – installiere eine, damit sie richtig klingen.",
            ListenStrings.of(AppLanguage.DE).noVoiceFor("en"),
        )
        assertTrue(ListenStrings.of(AppLanguage.EN).noVoiceFor("de").startsWith("This phone has no German voice installed."))
        assertEquals("Stimme für Englisch", ListenStrings.of(AppLanguage.DE).voicesOverline("en"))
        assertEquals("Eine weitere Stimme kannst du noch herunterladen.", ListenStrings.of(AppLanguage.DE).notInstalledVoices(1))
        assertEquals("Liest gerade mit Tanja", ListenStrings.of(AppLanguage.DE).autoReadsWith("Tanja"))
        assertEquals("Reading with Ava right now", ListenStrings.of(AppLanguage.EN).autoReadsWith("Ava"))
    }

    @Test
    fun `the sample sentence is spoken in the voice's language`() {
        // A Dutch voice says the English sample, like "Source:" after a Dutch article.
        assertEquals(AppLanguage.EN, ListenLanguages.scriptLanguage(AppLanguage.DE, com.cedrickgd.morgenbriefing.data.model.NewsEdition("NL", "nl")))
        AppLanguage.entries.forEach { lang -> assertTrue(ListenStrings.of(lang).sampleSentence.length > 20) }
        assertEquals(5, AppLanguage.entries.map { ListenStrings.of(it).sampleSentence }.distinct().size)
    }

    @Test
    fun `an online voice is titled by its name and gender in every language`() {
        AppLanguage.entries.forEach { lang ->
            val title = ListenStrings.of(lang).onlineVoiceTitle("Tanja", VoiceGender.FEMALE)
            assertTrue(title, title.startsWith("Tanja · "))
            assertFalse("dash in $lang: $title", title.contains('—') || title.contains('–'))
        }
        assertEquals("Christoph · männlich", ListenStrings.of(AppLanguage.DE).onlineVoiceTitle("Christoph", VoiceGender.MALE))
        assertEquals("Ava · female", ListenStrings.of(AppLanguage.EN).onlineVoiceTitle("Ava", VoiceGender.FEMALE))
    }

    /** Every text of the one "Vorlesen" card. */
    private fun pickerTexts(strings: ListenStrings): List<String> =
        VoiceKind.entries.map(strings::kindName) + listOf(
            strings.showVoices, strings.hideVoices, strings.autoReadsWith("Tanja"), strings.phoneVoices(3), strings.previewNeedsInternet,
            strings.offlineOnlyTitle, strings.offlineOnlyOff, strings.offlineOnlyOn, strings.statusOfflineVoice,
            strings.sourcesTitle, strings.showSources, strings.hideSources, strings.sourcesOnline, strings.sourcesPhone,
            strings.languageAutoHint, strings.languageFixedHint("en"), strings.onlineVoiceTitle("Tanja", VoiceGender.FEMALE),
        )

    @Test
    fun `the one card's texts exist in every language, without dashes, and are honest about online voices`() {
        val formal = Regex("""(vous|votre|vos)""", RegexOption.IGNORE_CASE)
        AppLanguage.entries.forEach { lang ->
            val strings = ListenStrings.of(lang)
            pickerTexts(strings).forEach { text ->
                assertTrue("blank text in $lang", text.isNotBlank())
                assertFalse("dash in $lang: $text", text.contains('—') || text.contains('–'))
                if (lang == AppLanguage.FR) assertFalse("formal French: $text", formal.containsMatchIn(text))
            }
            // Who gets the text, and that the interface may stop working.
            assertTrue(strings.offlineOnlyOff.contains("Microsoft"))
            assertTrue(strings.sourcesOnline.contains("Microsoft Edge"))
            assertEquals(2, VoiceKind.entries.map(strings::kindName).distinct().size)
        }
        assertEquals(5, AppLanguage.entries.map { ListenStrings.of(it).offlineOnlyTitle }.distinct().size)
        assertEquals("Handy", ListenStrings.of(AppLanguage.DE).kindName(VoiceKind.PHONE))
        assertEquals("Stimmen des Handys (8)", ListenStrings.of(AppLanguage.DE).phoneVoices(8))
    }

    @Test
    fun `offline the phone's own voice reads, and every text that says so names it`() {
        // The word each language uses for the phone, as its other listen texts do.
        val phone = mapOf(
            AppLanguage.DE to "Handy", AppLanguage.EN to "phone", AppLanguage.FR to "téléphone",
            AppLanguage.ES to "teléfono", AppLanguage.IT to "telefono",
        )
        AppLanguage.entries.forEach { lang ->
            val strings = ListenStrings.of(lang)
            val word = phone.getValue(lang)
            // Switch off: what reads without internet. Switch on: what reads instead. Sources: who reads on.
            listOf(strings.offlineOnlyOff, strings.offlineOnlyOn, strings.sourcesOnline).forEach { text ->
                assertTrue("$lang does not name the phone: $text", text.contains(word, ignoreCase = true))
            }
        }
        assertEquals(
            "Aus: Online-Stimmen lesen vor, ihr Text geht an Microsoft. Ohne Internet liest die Stimme deines Handys.",
            ListenStrings.of(AppLanguage.DE).offlineOnlyOff,
        )
        assertEquals("An: Kein Text verlässt dein Handy. Es liest mit seiner eigenen Stimme.", ListenStrings.of(AppLanguage.DE).offlineOnlyOn)
    }

    @Test
    fun `no listen text mentions the voices that were removed`() {
        val gone = Regex("""piper|sherpa|espeak|thorsten|onnx|GPL|k2-fsa""", RegexOption.IGNORE_CASE)
        AppLanguage.entries.forEach { lang ->
            val strings = ListenStrings.of(lang)
            (fixed.getValue(lang).values + pickerTexts(strings)).forEach { text ->
                assertFalse("$lang still mentions a removed voice: $text", gone.containsMatchIn(text))
            }
        }
    }

    @Test
    fun `no new listen text uses an em dash`() {
        fixed.forEach { (lang, texts) ->
            texts.filterKeys { it.contains("Online") || it.contains("Sources") || it.contains("Google") }.forEach { (name, text) ->
                assertFalse("$name in $lang", text.contains('\u2014'))
            }
        }
    }
}
