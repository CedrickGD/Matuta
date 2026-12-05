package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.data.model.ListenSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The one voice picker of the settings: both kinds in one list, the right one marked, and MP3 framing for the online ones. */
class VoicePickerTest {
    private val phone = listOf(
        VoiceInfo("de-de-x-deb-local", "de", "DE", quality = 400),
        VoiceInfo("de-de-x-nfh-local", "de", "DE", quality = 400),
        VoiceInfo("de-at-x-abc-local", "de", "AT", quality = 300),
        VoiceInfo("en-us-x-sfg-local", "en", "US", quality = 400),
    )

    private fun means(online: Boolean = true) = VoiceMeans(online = online)

    private fun build(language: String = "de", settings: ListenSettings = ListenSettings(), means: VoiceMeans = means()) =
        VoicePicker.build(language, settings, means, phone, if (language == "de") "DE" else "US")

    @Test
    fun `one list holds the online voices, and the phone's own apart`() {
        val model = build()
        assertEquals(
            listOf("de-DE-TanjaNeural", "de-DE-ChristophNeural", "de-AT-IngridNeural", "de-AT-JonasNeural"),
            model.voices.map { it.voice.shortName },
        )
        assertEquals(listOf("de-de-x-deb-local", "de-de-x-nfh-local"), model.phone.map { it.key })
        assertEquals(listOf("de-at-x-abc-local"), model.phoneElsewhere.map { it.key })
        assertEquals(3, model.phoneCount)
        assertEquals(PickerVoice.Auto, model.selected)
        assertFalse(model.chosenMissing)
        assertEquals(VoiceKind.ONLINE, model.reading.kind)
        assertEquals(setOf(VoiceGender.FEMALE, VoiceGender.MALE), model.genders)
        assertFalse(model.empty)
    }

    @Test
    fun `the chosen voice of each kind is the marked one`() {
        val online = build(settings = ListenSettings().withVoice("de", "online:de-DE-ChristophNeural"))
        assertEquals("online:de-DE-ChristophNeural", online.selected.key)
        assertEquals(VoiceKind.ONLINE, online.reading.kind)
        // The engine's "-network" twin of a listed voice is the same choice.
        val phoneChoice = build(settings = ListenSettings().withVoice("de", "de-de-x-nfh-network"))
        assertEquals("de-de-x-nfh-local", phoneChoice.selected.key)
        assertEquals(VoiceKind.PHONE, phoneChoice.reading.kind)
        assertEquals("de-de-x-nfh-local", phoneChoice.readingPhone?.key)
        // "Automatisch" would still read online: the row under it says so.
        assertEquals(VoiceKind.ONLINE, phoneChoice.auto.kind)
    }

    @Test
    fun `offline only hides the online voices and a chosen one waits behind automatic`() {
        val model = build(settings = ListenSettings(offlineOnly = true).withVoice("de", "online:de-DE-TanjaNeural"))
        assertTrue(model.voices.isEmpty())
        assertEquals(PickerVoice.Auto, model.selected)
        // Hidden, not gone: no warning.
        assertFalse(model.chosenMissing)
        assertEquals(VoiceRoute.Phone(null), model.reading)
        assertFalse(model.onlineMissed)
        // The phone's own voices are still there to choose from.
        assertEquals(3, model.phoneCount)
        assertFalse(model.empty)
    }

    @Test
    fun `offline only also hides the phone's voices that read over the network`() {
        val voices = listOf(
            VoiceInfo("de-de-x-deb-local", "de", "DE", quality = 400),
            VoiceInfo("de-de-x-dea-network", "de", "DE", quality = 400, networkRequired = true),
        )
        val chosen = ListenSettings().withVoice("de", "de-de-x-dea-network")
        val open = VoicePicker.build("de", chosen, means(), voices, "DE")
        assertEquals(listOf("de-de-x-dea-network", "de-de-x-deb-local"), open.phone.map { it.key })
        assertEquals("de-de-x-dea-network", open.selected.key)

        val offline = VoicePicker.build("de", chosen.copy(offlineOnly = true), means(), voices, "DE")
        assertEquals(listOf("de-de-x-deb-local"), offline.phone.map { it.key })
        // Hidden, not gone: "Automatisch" is marked without a warning, and its offline voice reads.
        assertEquals(PickerVoice.Auto, offline.selected)
        assertFalse(offline.chosenMissing)
        assertEquals("de-de-x-deb-local", offline.autoPhone?.key)

        // Only network voices: nothing of the phone is left to choose.
        val none = VoicePicker.build("de", ListenSettings(offlineOnly = true), means(), voices.drop(1), "DE")
        assertEquals(0, none.phoneCount)
        assertTrue(none.empty)
    }

    @Test
    fun `a chosen voice that is gone is said to be missing and automatic is marked`() {
        val gone = build(settings = ListenSettings().withVoice("de", "de-de-x-gone-local"))
        assertEquals(PickerVoice.Auto, gone.selected)
        assertTrue(gone.chosenMissing)
        val dropped = build(settings = ListenSettings().withVoice("de", "online:de-DE-KatjaNeural"))
        assertEquals(PickerVoice.Auto, dropped.selected)
        assertTrue(dropped.chosenMissing)
    }

    @Test
    fun `a voice versions 3_6_0 to 3_6_2 stored on the phone is automatic, without a warning`() {
        val automatic = build()
        val old = listOf(
            "neural:de_DE-thorsten-high",
            "neural:de_DE-thorsten-medium",
            "neural:de_DE-kerstin-low",
            "neural:en_US-ljspeech-medium",
            "neural:",
        )
        for (key in old) {
            val model = build(settings = ListenSettings().withVoice("de", key))
            assertEquals(key, PickerVoice.Auto, model.selected)
            assertFalse(key, model.chosenMissing)
            assertEquals(key, automatic.reading, model.reading)
            assertEquals(key, automatic.auto, model.auto)
            assertEquals(key, automatic.voices, model.voices)
            assertFalse(key, model.onlineMissed)
            // Offline it is the phone's own voice, like for everyone else.
            val offline = build(settings = ListenSettings().withVoice("de", key), means = means(online = false))
            assertEquals(key, VoiceRoute.Phone(null), offline.reading)
            assertEquals(key, "de-de-x-deb-local", offline.readingPhone?.key)
            assertFalse(key, offline.chosenMissing)
            val offlineOnly = build(settings = ListenSettings(offlineOnly = true).withVoice("de", key))
            assertEquals(key, PickerVoice.Auto, offlineOnly.selected)
            assertFalse(key, offlineOnly.chosenMissing)
        }
    }

    @Test
    fun `without a connection the picker says who reads instead`() {
        val model = build(settings = ListenSettings().withVoice("de", "online:de-DE-TanjaNeural"), means = means(online = false))
        // The choice stays marked; the phone's voice reads until the connection is back.
        assertEquals("online:de-DE-TanjaNeural", model.selected.key)
        assertTrue(model.onlineMissed)
        assertEquals(VoiceRoute.Phone(null), model.reading)
        assertEquals("de-de-x-deb-local", model.readingPhone?.key)
    }

    @Test
    fun `a language nobody can read has an empty picker`() {
        val alone = VoicePicker.build("fi", ListenSettings(), means(), emptyList(), "FI")
        assertTrue(alone.empty)
        assertTrue(alone.voices.isEmpty())
        assertNull(alone.readingPhone)
        // A language with online voices only is not empty, and not with the phone's voices only either.
        assertFalse(VoicePicker.build("de", ListenSettings(), means(), emptyList(), "DE").empty)
        assertFalse(VoicePicker.build("de", ListenSettings(offlineOnly = true), means(), phone, "DE").empty)
    }

    // ---- MP3 framing (what the decoder is fed) ----

    /** One MPEG-2 Layer III frame at 24 kHz, 48 kbit/s, mono: 144 bytes, as the service sends them. */
    private fun frame(fill: Int): ByteArray = ByteArray(144) { fill.toByte() }.also {
        it[0] = 0xFF.toByte()
        it[1] = 0xF3.toByte()
        it[2] = 0x64
        it[3] = 0xC4.toByte()
    }

    @Test
    fun `the header of the service's audio is read correctly`() {
        val header = Mp3Header.parse(frame(0), 0)!!
        assertEquals(24_000, header.sampleRate)
        assertEquals(1, header.channels)
        assertEquals(144, header.frameBytes)
        assertEquals(576, header.samples)
        // MPEG-1, 128 kbit/s, 44.1 kHz, stereo.
        val cd = Mp3Header.parse(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00), 0)!!
        assertEquals(44_100, cd.sampleRate)
        assertEquals(2, cd.channels)
        assertEquals(417, cd.frameBytes)
        assertEquals(1152, cd.samples)
        assertNull(Mp3Header.parse(byteArrayOf(0x49, 0x44, 0x33, 0x04), 0))
        assertNull(Mp3Header.parse(byteArrayOf(0xFF.toByte(), 0xF3.toByte()), 0))
    }

    @Test
    fun `pieces of any size come out as whole frames`() {
        val stream = frame(1) + frame(2) + frame(3)
        listOf(1, 7, 100, 144, 145, 300, 1000).forEach { size ->
            val frames = Mp3Frames()
            var out = ByteArray(0)
            stream.toList().chunked(size).forEach { piece ->
                val whole = frames.add(piece.toByteArray())
                assertEquals("whole frames only (pieces of $size)", 0, whole.size % 144)
                out += whole
            }
            assertEquals("pieces of $size", stream.toList(), out.toList())
            assertEquals(24_000, frames.header?.sampleRate)
        }
    }

    @Test
    fun `a tag before the audio and stray bytes are skipped`() {
        val tag = byteArrayOf(0x49, 0x44, 0x33, 0x04, 0, 0, 0, 0, 0, 20) + ByteArray(20) { 0x55 }
        val frames = Mp3Frames()
        var out = frames.add(tag.copyOfRange(0, 12))
        out += frames.add(tag.copyOfRange(12, tag.size) + frame(1) + byteArrayOf(1, 2, 3))
        out += frames.add(frame(2))
        assertEquals((frame(1) + frame(2)).toList(), out.toList())
        assertTrue(Mp3Frames().add(ByteArray(0)).isEmpty())
    }
}
