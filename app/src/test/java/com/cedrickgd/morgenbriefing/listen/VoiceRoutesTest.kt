package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.data.model.ListenSettings
import com.cedrickgd.morgenbriefing.data.model.VoicePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which voice reads, and what takes over: online, then the phone's own. */
class VoiceRoutesTest {
    private fun means(online: Boolean = true) = VoiceMeans(online = online)

    private fun kinds(plan: VoicePlan) = plan.routes.map { it.kind }

    private fun names(plan: VoicePlan) = plan.routes.map {
        when (it) {
            is VoiceRoute.Online -> it.voice.shortName
            is VoiceRoute.Phone -> it.voiceName ?: "phone"
        }
    }

    @Test
    fun `nothing chosen reads online, then with the phone`() {
        val plan = VoiceRoutes.plan("de", ListenSettings(), means(), "DE")
        assertEquals(listOf("de-DE-TanjaNeural", "phone"), names(plan))
        assertEquals(listOf(VoiceKind.ONLINE, VoiceKind.PHONE), kinds(plan))
        assertFalse(plan.onlineMissed)
    }

    @Test
    fun `without a connection the phone reads and the plan says an online voice was missed`() {
        val plan = VoiceRoutes.plan("de", ListenSettings(), means(online = false), "DE")
        assertEquals(listOf("phone"), names(plan))
        assertTrue(plan.onlineMissed)
    }

    @Test
    fun `offline only takes every online voice out, also a chosen one, and misses nothing`() {
        val auto = VoiceRoutes.plan("de", ListenSettings(offlineOnly = true), means(), "DE")
        assertEquals(listOf(VoiceKind.PHONE), kinds(auto))
        assertFalse(auto.onlineMissed)
        val chosen = ListenSettings(offlineOnly = true).withVoice("de", OnlineVoiceIds.choice("de-DE-ChristophNeural"))
        val plan = VoiceRoutes.plan("de", chosen, means(), "DE")
        assertEquals(listOf("phone"), names(plan))
        assertFalse(plan.onlineMissed)
    }

    @Test
    fun `a chosen online voice reads, and hands over to the phone when it cannot`() {
        val settings = ListenSettings().withVoice("de", OnlineVoiceIds.choice("de-DE-ChristophNeural"))
        assertEquals(listOf("de-DE-ChristophNeural", "phone"), names(VoiceRoutes.plan("de", settings, means(), "DE")))
        val offline = VoiceRoutes.plan("de", settings, means(online = false), "DE")
        assertEquals(listOf("phone"), names(offline))
        assertTrue(offline.onlineMissed)
    }

    @Test
    fun `an online voice the app no longer offers falls back to the phone`() {
        val settings = ListenSettings().withVoice("de", OnlineVoiceIds.choice("de-DE-KatjaNeural"))
        val plan = VoiceRoutes.plan("de", settings, means(), "DE")
        assertEquals(listOf("phone"), names(plan))
        assertFalse(plan.onlineMissed)
        // A voice of another language is not this language's voice either.
        val wrong = ListenSettings().withVoice("de", OnlineVoiceIds.choice("en-US-AvaNeural"))
        assertEquals(listOf("phone"), names(VoiceRoutes.plan("de", wrong, means(), "DE")))
    }

    @Test
    fun `a chosen voice of the phone reads alone`() {
        val settings = ListenSettings().withVoice("de", "de-de-x-deb-local")
        val plan = VoiceRoutes.plan("de", settings, means(), "DE")
        assertEquals(listOf("de-de-x-deb-local"), names(plan))
        assertFalse(plan.onlineMissed)
    }

    @Test
    fun `automatic follows the preferred gender`() {
        val male = ListenSettings(voicePreference = VoicePreference.MALE)
        assertEquals("de-DE-ChristophNeural", names(VoiceRoutes.plan("de", male, means(), "DE")).first())
        val female = ListenSettings(voicePreference = VoicePreference.FEMALE)
        assertEquals("de-DE-TanjaNeural", names(VoiceRoutes.plan("de", female, means(), "DE")).first())
    }

    @Test
    fun `automatic prefers an online voice of the edition's country`() {
        assertEquals("en-GB-SoniaNeural", names(VoiceRoutes.plan("en", ListenSettings(), means(), "GB")).first())
        assertEquals("en-US-AvaNeural", names(VoiceRoutes.plan("en", ListenSettings(), means(), "US")).first())
        assertEquals("de-AT-IngridNeural", names(VoiceRoutes.plan("de", ListenSettings(), means(), "AT")).first())
        // A country without voices of its own: the first one listed.
        assertEquals("de-DE-TanjaNeural", names(VoiceRoutes.plan("de", ListenSettings(), means(), "CH")).first())
    }

    @Test
    fun `a language without online voices reads with the phone`() {
        val plan = VoiceRoutes.plan("fi", ListenSettings(), means(), "FI")
        assertEquals(listOf("phone"), names(plan))
        assertFalse(plan.onlineMissed)
    }

    // ---- What versions 3.6.0 to 3.6.2 stored ----

    /** Choices of voices that were stored on the phone: bundled, downloaded, dropped earlier, and a broken one. */
    private val retired = listOf(
        "neural:de_DE-thorsten-high",
        "neural:de_DE-thorsten-medium",
        "neural:de_DE-kerstin-low",
        "neural:en_US-ljspeech-medium",
        "neural:en_US-norman-medium",
        "neural:",
    )

    @Test
    fun `a stored choice of a removed voice reads like automatic, online and offline`() {
        for (key in retired) {
            for (language in listOf("de", "en")) {
                val country = if (language == "de") "DE" else "US"
                val settings = ListenSettings().withVoice(language, key)
                for (online in listOf(true, false)) {
                    assertEquals(
                        "$key, $language, online=$online",
                        VoiceRoutes.plan(language, ListenSettings(), means(online), country),
                        VoiceRoutes.plan(language, settings, means(online), country),
                    )
                }
            }
        }
        // Spelled out once: online first, the phone picks its own voice, never one named "neural:…".
        val plan = VoiceRoutes.plan("de", ListenSettings().withVoice("de", "neural:de_DE-thorsten-high"), means(), "DE")
        assertEquals(listOf(VoiceRoute.Online(OnlineVoiceCatalog.find("de", "de-DE-TanjaNeural")!!), VoiceRoute.Phone(null)), plan.routes)
        val offline = VoiceRoutes.plan("de", ListenSettings().withVoice("de", "neural:de_DE-thorsten-high"), means(online = false), "DE")
        assertEquals(listOf(VoiceRoute.Phone(null)), offline.routes)
        assertTrue(offline.onlineMissed)
    }

    @Test
    fun `a removed voice keeps the other settings, offline only and the preferred gender`() {
        for (key in retired) {
            val offlineOnly = VoiceRoutes.plan("de", ListenSettings(offlineOnly = true).withVoice("de", key), means(), "DE")
            assertEquals(key, listOf(VoiceRoute.Phone(null)), offlineOnly.routes)
            assertFalse(key, offlineOnly.onlineMissed)
            val male = ListenSettings(voicePreference = VoicePreference.MALE).withVoice("de", key)
            assertEquals(key, "de-DE-ChristophNeural", names(VoiceRoutes.plan("de", male, means(), "DE")).first())
        }
    }

    @Test
    fun `a removed voice of one language leaves the choice of another alone`() {
        val settings = ListenSettings()
            .withVoice("de", "neural:de_DE-thorsten-high")
            .withVoice("en", OnlineVoiceIds.choice("en-GB-SoniaNeural"))
        assertEquals(listOf("en-GB-SoniaNeural", "phone"), names(VoiceRoutes.plan("en", settings, means(), "US")))
        assertEquals(listOf("de-DE-TanjaNeural", "phone"), names(VoiceRoutes.plan("de", settings, means(), "DE")))
    }

    @Test
    fun `the online catalog has a few voices per language, each named once, female and male`() {
        val all = OnlineVoiceCatalog.ALL
        assertEquals(all.size, all.map { it.language to it.shortName }.distinct().size)
        listOf("de", "en", "fr", "es", "it").forEach { language ->
            val voices = OnlineVoiceCatalog.forLanguage(language)
            assertTrue("$language: ${voices.size}", voices.size in 2..4)
            assertEquals(setOf(VoiceGender.FEMALE, VoiceGender.MALE), voices.map { it.gender }.toSet())
        }
        all.forEach { voice ->
            assertTrue(voice.shortName, Regex("""[a-z]{2}-[A-Z]{2}-[A-Za-z]+Neural""").matches(voice.shortName))
            // A voice reads its own language: the slow multilingual voices stay out.
            assertTrue(voice.shortName.startsWith(voice.language + "-"))
            assertFalse(voice.shortName.contains("Multilingual"))
            assertTrue(voice.name.isNotBlank())
        }
        assertEquals("online:de-DE-TanjaNeural", OnlineVoiceIds.choice("de-DE-TanjaNeural"))
        assertEquals("de-DE-TanjaNeural", OnlineVoiceIds.nameOf("online:de-DE-TanjaNeural"))
        assertNull(OnlineVoiceIds.nameOf("neural:de_DE-thorsten-high"))
        assertNull(OnlineVoiceIds.nameOf("online:"))
        assertNull(OnlineVoiceIds.nameOf(null))
        assertEquals("AT", OnlineVoiceCatalog.find("de", "de-AT-JonasNeural")?.country)
    }
}
