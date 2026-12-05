package com.cedrickgd.morgenbriefing.domain

import com.cedrickgd.morgenbriefing.data.model.AirQuality
import com.cedrickgd.morgenbriefing.data.model.PollenKind
import com.cedrickgd.morgenbriefing.data.model.PollenReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirIndexTest {

    @Test
    fun `the bands of the European index end at 20, 40, 60, 80 and 100`() {
        val expected = mapOf(
            0 to AqiBand.GOOD, 20 to AqiBand.GOOD,
            21 to AqiBand.FAIR, 40 to AqiBand.FAIR,
            41 to AqiBand.MODERATE, 60 to AqiBand.MODERATE,
            61 to AqiBand.POOR, 80 to AqiBand.POOR,
            81 to AqiBand.VERY_POOR, 100 to AqiBand.VERY_POOR,
            101 to AqiBand.EXTREMELY_POOR, 480 to AqiBand.EXTREMELY_POOR,
        )
        for ((aqi, band) in expected) assertEquals("index $aqi", band, AirIndex.band(aqi))
    }

    @Test
    fun `the mark stands inside the band its index belongs to`() {
        assertEquals(0f, AirIndex.scaleFraction(0), 1e-6f)
        assertEquals(1f, AirIndex.scaleFraction(900), 1e-6f)
        assertEquals(0f, AirIndex.scaleFraction(-5), 1e-6f)
        val bands = AqiBand.entries.size
        for (aqi in listOf(5, 20, 33, 47, 60, 75, 99, 100, 110, 119)) {
            val drawn = (AirIndex.scaleFraction(aqi) * bands).toInt().coerceAtMost(bands - 1)
            // An index on a band's upper limit is drawn on the line between two bands.
            val band = AirIndex.band(aqi).ordinal
            assertTrue("index $aqi drawn in band $drawn", drawn == band || (aqi % 20 == 0 && drawn == band + 1))
        }
    }

    @Test
    fun `each species has its own classes`() {
        fun levels(kind: PollenKind, vararg counts: Double) = counts.map { AirIndex.pollenLevel(kind, it) }
        val (none, low, moderate, high, veryHigh) = PollenLevel.entries

        assertEquals(listOf(none, none, low, low, moderate, moderate, high, high, veryHigh), levels(PollenKind.ALDER, 0.0, 0.4, 1.0, 10.0, 11.0, 69.0, 70.0, 249.0, 250.0))
        assertEquals(listOf(low, moderate, high, high, veryHigh), levels(PollenKind.BIRCH, 10.0, 11.0, 70.0, 299.0, 300.0))
        assertEquals(listOf(low, low, moderate, moderate, high, high, veryHigh), levels(PollenKind.GRASS, 1.0, 19.0, 20.0, 49.0, 50.0, 149.0, 150.0))
        assertEquals(listOf(low, low, moderate, moderate, high, high, veryHigh), levels(PollenKind.MUGWORT, 1.0, 5.0, 6.0, 14.0, 15.0, 49.0, 50.0))
        assertEquals(listOf(low, low, moderate, moderate, high, high, veryHigh), levels(PollenKind.RAGWEED, 1.0, 5.0, 6.0, 10.0, 11.0, 39.0, 40.0))
    }

    @Test
    fun `olive has no classes`() {
        assertNull(AirIndex.pollenLevel(PollenKind.OLIVE, 0.0))
        assertNull(AirIndex.pollenLevel(PollenKind.OLIVE, 500.0))
    }

    @Test
    fun `a winter answer of zeros lists nothing`() {
        val winter = PollenKind.entries.map { PollenReading(it, now = 0.0, dayMean = 0.0) }

        assertTrue(AirIndex.pollenRows(winter).isEmpty())
        assertNull(AirIndex.topLevel(AirIndex.pollenRows(winter)))
        // A trace below one grain per cubic metre is still nothing.
        assertTrue(AirIndex.pollenRows(listOf(PollenReading(PollenKind.GRASS, now = 2.0, dayMean = 0.4))).isEmpty())
    }

    @Test
    fun `the species that fly are listed, the heaviest load first`() {
        val june = listOf(
            PollenReading(PollenKind.ALDER, 0.0, 0.0),
            PollenReading(PollenKind.BIRCH, 3.0, 4.0),
            PollenReading(PollenKind.GRASS, 80.0, 62.0),
            PollenReading(PollenKind.MUGWORT, 7.0, 8.0),
            PollenReading(PollenKind.OLIVE, 12.0, 23.4),
            PollenReading(PollenKind.RAGWEED, 0.0, 0.2),
        )
        val rows = AirIndex.pollenRows(june)

        assertEquals(listOf(PollenKind.GRASS, PollenKind.MUGWORT, PollenKind.BIRCH, PollenKind.OLIVE), rows.map { it.kind })
        assertEquals(listOf(PollenLevel.HIGH, PollenLevel.MODERATE, PollenLevel.LOW, null), rows.map { it.level })
        assertEquals(23, rows.last().grains)
        assertEquals(PollenLevel.HIGH, AirIndex.topLevel(rows))
    }

    @Test
    fun `olive alone is listed with its count and gives no class`() {
        val rows = AirIndex.pollenRows(listOf(PollenReading(PollenKind.OLIVE, 40.0, 31.0), PollenReading(PollenKind.GRASS, 0.0, 0.0)))

        assertEquals(listOf(PollenRow(PollenKind.OLIVE, null, 31)), rows)
        assertNull(AirIndex.topLevel(rows))
    }

    @Test
    fun `an answer counts as air data only with an index or a reading`() {
        assertFalse(AirIndex.hasAir(AirQuality(fetchedAt = "t")))
        assertFalse(AirIndex.hasAir(AirQuality(fetchedAt = "t", pollen = listOf(PollenReading(PollenKind.GRASS, 1.0, 1.0)))))
        assertTrue(AirIndex.hasAir(AirQuality(fetchedAt = "t", europeanAqi = 0)))
        assertTrue(AirIndex.hasAir(AirQuality(fetchedAt = "t", ozone = 61.0)))
    }
}
