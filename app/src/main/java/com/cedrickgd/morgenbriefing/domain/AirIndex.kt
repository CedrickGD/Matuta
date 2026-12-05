package com.cedrickgd.morgenbriefing.domain

import com.cedrickgd.morgenbriefing.data.model.AirQuality
import com.cedrickgd.morgenbriefing.data.model.PollenKind
import com.cedrickgd.morgenbriefing.data.model.PollenReading
import kotlin.math.roundToInt

/** The six bands of the European Air Quality Index, best first. */
enum class AqiBand { GOOD, FAIR, MODERATE, POOR, VERY_POOR, EXTREMELY_POOR }

/** How much of one species is in the air, after the classes national pollen services use. */
enum class PollenLevel { NONE, LOW, MODERATE, HIGH, VERY_HIGH }

/** One species as the pollen tile lists it: its class, or for a species without classes its count. */
data class PollenRow(
    val kind: PollenKind,
    /** Null for a species nobody publishes classes for (olive): then [grains] stands in the row. */
    val level: PollenLevel?,
    /** Mean of the day in grains per cubic metre, rounded. */
    val grains: Int,
)

/** Reading the air: the bands of the European index and the classes of the pollen counts. Pure. */
object AirIndex {
    /** Where the index scale ends: everything above 100 is "extremely poor", drawn up to here. */
    const val SCALE_TOP = 120

    /**
     * The band of an index value as the European Environment Agency defines it: up to 20 good,
     * 40 fair, 60 moderate, 80 poor, 100 very poor, above that extremely poor.
     */
    fun band(aqi: Int): AqiBand = when {
        aqi <= 20 -> AqiBand.GOOD
        aqi <= 40 -> AqiBand.FAIR
        aqi <= 60 -> AqiBand.MODERATE
        aqi <= 80 -> AqiBand.POOR
        aqi <= 100 -> AqiBand.VERY_POOR
        else -> AqiBand.EXTREMELY_POOR
    }

    /** Where [aqi] stands on a scale of six bands of equal width (0 to 1). */
    fun scaleFraction(aqi: Int): Float = (aqi.coerceIn(0, SCALE_TOP) / SCALE_TOP.toFloat())

    /**
     * The class of a day's mean count. The limits are those of MeteoSwiss ("Belastungsklassen der
     * allergenen Pollenarten", daily mean in pollen per cubic metre): each species has its own,
     * because a few ragweed grains weigh as much as many birch grains. Null for olive, which that
     * table does not carry.
     */
    fun pollenLevel(kind: PollenKind, dayMean: Double): PollenLevel? {
        val limits = POLLEN_LIMITS[kind] ?: return null
        val grains = dayMean.roundToInt()
        return when {
            grains < 1 -> PollenLevel.NONE
            grains < limits[0] -> PollenLevel.LOW
            grains < limits[1] -> PollenLevel.MODERATE
            grains < limits[2] -> PollenLevel.HIGH
            else -> PollenLevel.VERY_HIGH
        }
    }

    /**
     * The species that fly today, the heaviest load first. Empty while nothing flies: in winter
     * the answer is a row of zeros, and a row of zeros is no information.
     */
    fun pollenRows(pollen: List<PollenReading>): List<PollenRow> = pollen
        .map { PollenRow(it.kind, pollenLevel(it.kind, it.dayMean), it.dayMean.roundToInt()) }
        .filter { if (it.level == null) it.grains >= 1 else it.level != PollenLevel.NONE }
        .sortedWith(compareByDescending<PollenRow> { it.level?.ordinal ?: 0 }.thenByDescending { it.grains }.thenBy { it.kind.ordinal })

    /** The highest class among [rows]; null when none of them has a class. */
    fun topLevel(rows: List<PollenRow>): PollenLevel? = rows.mapNotNull { it.level }.maxOrNull()

    /** True when the answer says anything about the air: an index or one of the four readings. */
    fun hasAir(air: AirQuality): Boolean =
        air.europeanAqi != null || air.pm25 != null || air.pm10 != null || air.nitrogenDioxide != null || air.ozone != null

    /** From which count on a species is moderate, high and very high. */
    private val POLLEN_LIMITS: Map<PollenKind, IntArray> = mapOf(
        PollenKind.ALDER to intArrayOf(11, 70, 250),
        PollenKind.BIRCH to intArrayOf(11, 70, 300),
        PollenKind.GRASS to intArrayOf(20, 50, 150),
        PollenKind.MUGWORT to intArrayOf(6, 15, 50),
        PollenKind.RAGWEED to intArrayOf(6, 11, 40),
    )
}
