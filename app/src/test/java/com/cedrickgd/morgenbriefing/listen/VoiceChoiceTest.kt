package com.cedrickgd.morgenbriefing.listen

import com.cedrickgd.morgenbriefing.data.model.VoicePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which voice reads: chosen > preferred gender > the engine's best offline voice (as before) > engine default. */
class VoiceChoiceTest {

    private fun voice(name: String, country: String, quality: Int = VoiceInfo.QUALITY_NORMAL, network: Boolean = false, notInstalled: Boolean = false) =
        VoiceInfo(name, "en", country, quality, VoiceInfo.LATENCY_NORMAL, network, notInstalled)

    /** A Samsung-like engine: a female and a male US voice, a female UK voice, a newer voice of unknown gender. */
    private val samsung = listOf(
        voice("en-US-SMTl03", "US", quality = VoiceInfo.QUALITY_VERY_HIGH),
        voice("en-GB-SMTf00", "GB", quality = VoiceInfo.QUALITY_HIGH),
        voice("en-US-SMTf00", "US", quality = VoiceInfo.QUALITY_HIGH),
        voice("en-US-SMTm00", "US", quality = VoiceInfo.QUALITY_HIGH),
        voice("en-US-SMTm01", "US", quality = VoiceInfo.QUALITY_VERY_HIGH, notInstalled = true),
    )

    @Test
    fun `nothing configured picks the best offline voice, the very high quality ones first`() {
        val pick = VoiceChoice.resolve(samsung, "en", chosen = null, preference = VoicePreference.ANY, preferredCountry = "US")
        assertEquals("en-US-SMTl03", pick.voice?.name)
        assertEquals(VoiceSource.BEST_OFFLINE, pick.source)
        assertFalse(pick.chosenMissing)
        // Equal quality: the edition's country, then the one that starts sooner, then the engine's order.
        val tie = listOf(voice("en-GB-a", "GB"), voice("en-US-b", "US"))
        assertEquals("en-US-b", VoiceChoice.resolve(tie, "en", null, VoicePreference.ANY, "US").voice?.name)
        assertEquals("en-GB-a", VoiceChoice.resolve(tie, "en", null, VoicePreference.ANY, null).voice?.name)
        val slow = listOf(
            VoiceInfo("en-US-slow", "en", "US", VoiceInfo.QUALITY_HIGH, VoiceInfo.LATENCY_HIGH),
            VoiceInfo("en-US-quick", "en", "US", VoiceInfo.QUALITY_HIGH, VoiceInfo.LATENCY_NORMAL),
        )
        assertEquals("en-US-quick", VoiceChoice.resolve(slow, "en", null, VoicePreference.ANY, "US").voice?.name)
        // A very high quality voice of another country beats a normal one of the edition's country.
        val mixed = listOf(voice("en-US-plain", "US"), voice("en-GB-great", "GB", quality = VoiceInfo.QUALITY_VERY_HIGH))
        assertEquals("en-GB-great", VoiceChoice.resolve(mixed, "en", null, VoicePreference.ANY, "US").voice?.name)
        // Never a network voice, however good.
        val online = listOf(voice("en-US-net", "US", quality = VoiceInfo.QUALITY_VERY_HIGH, network = true), voice("en-US-local", "US"))
        assertEquals("en-US-local", VoiceChoice.resolve(online, "en", null, VoicePreference.ANY, "US").voice?.name)
    }

    @Test
    fun `a chosen voice wins over the preference`() {
        val pick = VoiceChoice.resolve(samsung, "en", chosen = "en-US-SMTm00", preference = VoicePreference.FEMALE, preferredCountry = "US")
        assertEquals("en-US-SMTm00", pick.voice?.name)
        assertEquals(VoiceSource.CHOSEN, pick.source)
        // Even an online voice, when that is what the user picked.
        val online = listOf(voice("en-us-x-iol-network", "US", network = true), voice("en-us-x-iol-local", "US"))
        assertEquals("en-us-x-iol-network", VoiceChoice.resolve(online, "en", "en-us-x-iol-network", VoicePreference.ANY).voice?.name)
    }

    @Test
    fun `the preference picks a voice of that gender, offline and of the edition's country first`() {
        val female = VoiceChoice.resolve(samsung, "en", chosen = null, preference = VoicePreference.FEMALE, preferredCountry = "US")
        assertEquals("en-US-SMTf00", female.voice?.name)
        assertEquals(VoiceSource.PREFERENCE, female.source)
        assertEquals("en-GB-SMTf00", VoiceChoice.resolve(samsung, "en", null, VoicePreference.FEMALE, "GB").voice?.name)
        // The male voice that is not installed is never picked.
        assertEquals("en-US-SMTm00", VoiceChoice.resolve(samsung, "en", null, VoicePreference.MALE, "US").voice?.name)
        val google = listOf(
            voice("en-us-x-iom-network", "US", quality = VoiceInfo.QUALITY_VERY_HIGH, network = true),
            voice("en-us-x-iom-local", "US"),
        )
        assertEquals("en-us-x-iom-local", VoiceChoice.resolve(google, "en", null, VoicePreference.MALE, "US").voice?.name)
    }

    @Test
    fun `a chosen voice that is gone falls back to the preference, then to the best offline voice`() {
        val toPreference = VoiceChoice.resolve(samsung, "en", chosen = "en-us-x-sfg-local", preference = VoicePreference.MALE, preferredCountry = "US")
        assertEquals("en-US-SMTm00", toPreference.voice?.name)
        assertEquals(VoiceSource.PREFERENCE, toPreference.source)
        assertTrue(toPreference.chosenMissing)

        // Not installed counts as gone.
        val notInstalled = VoiceChoice.resolve(samsung, "en", chosen = "en-US-SMTm01", preference = VoicePreference.ANY, preferredCountry = "US")
        assertEquals("en-US-SMTl03", notInstalled.voice?.name)
        assertEquals(VoiceSource.BEST_OFFLINE, notInstalled.source)
        assertTrue(notInstalled.chosenMissing)
    }

    @Test
    fun `a preference no voice can serve reads as without one`() {
        // Google voices outside the table reveal nothing: "Weiblich" changes nothing there.
        val unknown = listOf(voice("en-au-x-aua-local", "AU"), voice("en-au-x-aub-local", "AU", quality = VoiceInfo.QUALITY_HIGH))
        val pick = VoiceChoice.resolve(unknown, "en", null, VoicePreference.FEMALE, "AU")
        assertEquals("en-au-x-aub-local", pick.voice?.name)
        assertEquals(VoiceSource.BEST_OFFLINE, pick.source)
    }

    @Test
    fun `without an offline voice the engine's default reads, and online-only is flagged`() {
        val online = listOf(voice("en-us-x-iob-network", "US", network = true), voice("en-us-x-iog-local", "US", notInstalled = true))
        val pick = VoiceChoice.resolve(online, "en", null, VoicePreference.ANY, "US")
        assertNull(pick.voice)
        assertEquals(VoiceSource.ENGINE_DEFAULT, pick.source)
        assertTrue(VoiceChoice.onlineOnly(online, "en"))
        // No voices listed at all (engines that do not list them): trusted, not "online only".
        assertFalse(VoiceChoice.onlineOnly(emptyList(), "en"))
        assertFalse(VoiceChoice.onlineOnly(samsung, "en"))
        // Voices of other languages do not count.
        assertEquals(VoiceSource.ENGINE_DEFAULT, VoiceChoice.resolve(samsung, "de", null, VoicePreference.ANY, "DE").source)
    }

    @Test
    fun `offline only never picks a voice that reads over the network`() {
        val mixed = listOf(
            voice("en-us-x-iol-network", "US", quality = VoiceInfo.QUALITY_VERY_HIGH, network = true),
            voice("en-us-x-sfg-local", "US"),
        )
        // The chosen network voice waits; the offline one reads.
        val chosen = VoiceChoice.resolve(mixed, "en", "en-us-x-iol-network", VoicePreference.ANY, "US", offlineOnly = true)
        assertEquals("en-us-x-sfg-local", chosen.voice?.name)
        assertEquals(VoiceSource.BEST_OFFLINE, chosen.source)
        // Nor for the preferred gender: the only female voice reads over the network, so the offline male one reads.
        val gendered = listOf(voice("en-us-x-tpf-network", "US", network = true), voice("en-us-x-iol-local", "US"))
        assertEquals("en-us-x-tpf-network", VoiceChoice.resolve(gendered, "en", null, VoicePreference.FEMALE, "US").voice?.name)
        assertEquals("en-us-x-iol-local", VoiceChoice.resolve(gendered, "en", null, VoicePreference.FEMALE, "US", offlineOnly = true).voice?.name)
        // A chosen offline voice still reads.
        assertEquals(VoiceSource.CHOSEN, VoiceChoice.resolve(samsung, "en", "en-US-SMTm00", VoicePreference.ANY, "US", offlineOnly = true).source)
        // Only network voices: nothing to pick, and the reading has to ask for an offline voice.
        val online = listOf(voice("en-us-x-iob-network", "US", network = true), voice("en-us-x-iog-local", "US", notInstalled = true))
        assertNull(VoiceChoice.resolve(online, "en", "en-us-x-iob-network", VoicePreference.ANY, "US", offlineOnly = true).voice)
        assertTrue(VoiceChoice.needsNetwork(online, "en", null))
    }

    @Test
    fun `a voice needs the network unless it is one of the offline voices`() {
        val mixed = listOf(voice("en-us-x-iol-network", "US", network = true), voice("en-us-x-sfg-local", "US"))
        assertFalse(VoiceChoice.needsNetwork(mixed, "en", "en-us-x-sfg-local"))
        assertTrue(VoiceChoice.needsNetwork(mixed, "en", "en-us-x-iol-network"))
        // A voice the engine does not list reads with whatever the engine picks: not known to be offline.
        assertTrue(VoiceChoice.needsNetwork(mixed, "en", "en-us-x-gone-local"))
        // The engine's own pick reads offline when there is an offline voice.
        assertFalse(VoiceChoice.needsNetwork(mixed, "en", null))
        // An engine that lists no voice of the language is trusted, as for "online only".
        assertFalse(VoiceChoice.needsNetwork(emptyList(), "en", null))
        assertFalse(VoiceChoice.needsNetwork(samsung, "de", null))
    }
}
