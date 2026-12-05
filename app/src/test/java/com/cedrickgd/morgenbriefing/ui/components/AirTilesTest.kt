package com.cedrickgd.morgenbriefing.ui.components

import com.cedrickgd.morgenbriefing.data.model.AirQuality
import com.cedrickgd.morgenbriefing.data.model.PollenKind
import com.cedrickgd.morgenbriefing.domain.AqiBand
import com.cedrickgd.morgenbriefing.domain.PollenLevel
import com.cedrickgd.morgenbriefing.domain.PollenRow
import com.cedrickgd.morgenbriefing.i18n.AirStrings
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AirTilesTest {
    private val air = AirQuality(fetchedAt = "t", time = "2026-06-14T13:00", europeanAqi = 35, pm10 = 12.4, pm25 = 8.6, nitrogenDioxide = 14.2, ozone = 61.0)

    @Test
    fun `the four concentrations as whole numbers under their short labels`() {
        assertEquals(listOf("PM2,5" to 9, "PM10" to 12, "NO₂" to 14, "O₃" to 61), airReadings(air, AppLanguage.DE).map { it.label to it.value })
        assertEquals("PM2.5", airReadings(air, AppLanguage.EN).first().label)
    }

    @Test
    fun `a reading the answer does not have is left out`() {
        val partial = AirQuality(fetchedAt = "t", europeanAqi = 12, ozone = 40.0)

        assertEquals(listOf("O₃"), airReadings(partial, AppLanguage.DE).map { it.label })
        assertEquals("Luftqualität, Gut, Europäischer Index 12, Ozon 40 Mikrogramm je Kubikmeter", airSpoken(partial, AppLanguage.DE))
    }

    @Test
    fun `the air tile reads as one sentence`() {
        assertEquals(
            "Luftqualität, Akzeptabel, Europäischer Index 35, Feinstaub PM 2,5 9, Feinstaub PM 10 12, Stickstoffdioxid 14, " +
                "Ozon 61 Mikrogramm je Kubikmeter",
            airSpoken(air, AppLanguage.DE),
        )
        assertEquals(
            "Air quality, Fair, European index 35, fine particles PM 2.5 9, particles PM 10 12, nitrogen dioxide 14, " +
                "ozone 61 micrograms per cubic metre",
            airSpoken(air, AppLanguage.EN),
        )
    }

    @Test
    fun `the pollen tile says that nothing flies instead of listing zeros`() {
        assertEquals("Kein Pollenflug", pollenValue(emptyList(), AppLanguage.DE))
        assertEquals("No pollen in the air", pollenValue(emptyList(), AppLanguage.EN))
    }

    @Test
    fun `the pollen tile names the day's heaviest class`() {
        val rows = listOf(PollenRow(PollenKind.GRASS, PollenLevel.HIGH, 62), PollenRow(PollenKind.BIRCH, PollenLevel.LOW, 4))

        assertEquals("Starke Belastung", pollenValue(rows, AppLanguage.DE))
        assertEquals("Niveau élevé", pollenValue(rows, AppLanguage.FR))
        assertEquals("stark", pollenRowWord(rows[0], AppLanguage.DE))
        assertEquals("low", pollenRowWord(rows[1], AppLanguage.EN))
    }

    @Test
    fun `a species without classes shows its count`() {
        val olive = listOf(PollenRow(PollenKind.OLIVE, null, 23))

        assertEquals("Pollen in der Luft", pollenValue(olive, AppLanguage.DE))
        assertEquals("23 je m³", pollenRowWord(olive[0], AppLanguage.DE))
        assertEquals("23 por m³", pollenRowWord(olive[0], AppLanguage.ES))
    }

    @Test
    fun `every language has every text, and none uses a dash`() {
        for (lang in AppLanguage.entries) {
            val s = AirStrings.of(lang)
            val texts = listOf(
                s.airLabel, s.index(35), s.pollutants, s.pm25, s.pm25Spoken, s.pm10Spoken, s.no2Spoken, s.ozoneSpoken, s.unitSpoken,
                s.pollenLabel, s.noPollen, s.pollenInAir, s.grains(23),
            ) + AqiBand.entries.map(s::band) + PollenLevel.entries.map(s::level) + PollenLevel.entries.map(s::load) +
                PollenKind.entries.map(s::species)
            texts.forEach { assertTrue("$lang: \"$it\"", it.isNotBlank() && it == it.trim()) }
            texts.forEach { assertFalse("$lang: \"$it\"", it.contains('\u2014') || it.contains('\u2013')) }
            assertEquals("$lang", AqiBand.entries.size, AqiBand.entries.map(s::band).toSet().size)
            assertEquals("$lang", PollenKind.entries.size, PollenKind.entries.map(s::species).toSet().size)
            assertEquals("$lang", PollenLevel.entries.size, PollenLevel.entries.map(s::level).toSet().size)
            assertTrue("$lang", s.pollutants.contains("µg/m³"))
        }
    }
}
