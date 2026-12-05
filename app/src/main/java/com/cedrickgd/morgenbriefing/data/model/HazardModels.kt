package com.cedrickgd.morgenbriefing.data.model

import kotlinx.serialization.Serializable

/**
 * What the Deutscher Wetterdienst warns of at the home place, read through Bright Sky
 * (`data/remote/BrightSkyClient`). Part of the [WeatherSnapshot], so it is cached with it.
 */
@Serializable
data class OfficialAlerts(
    /** ISO-8601 with offset of when this was fetched. */
    val fetchedAt: String,
    /** False outside Germany: the DWD has no warn cell for the place, so there is nothing to show. */
    val covered: Boolean = true,
    val alerts: List<OfficialAlert> = emptyList(),
)

/** One warning of the DWD. Its texts exist in German and English only. */
@Serializable
data class OfficialAlert(
    /** The DWD's own id of the warning; stable while the warning stands. */
    val id: String,
    val severity: AlertSeverity,
    /** From when it applies, ISO-8601 with offset; null when the answer names no start. */
    val onset: String? = null,
    /** Until when it applies, ISO-8601 with offset; null for "until further notice". */
    val expires: String? = null,
    /** "FROST" as the DWD writes it, "frost" in English. */
    val eventDe: String = "",
    val eventEn: String = "",
    val headlineDe: String = "",
    val headlineEn: String = "",
    val descriptionDe: String = "",
    val descriptionEn: String = "",
    val instructionDe: String = "",
    val instructionEn: String = "",
)

/** The four warning levels of the DWD, weakest first (CAP: minor, moderate, severe, extreme). */
enum class AlertSeverity {
    MINOR,
    MODERATE,
    SEVERE,
    EXTREME,
    ;

    /** 1 to 4, as in "Stufe 2 von 4". */
    val level: Int get() = ordinal + 1
}

/**
 * Air quality and pollen at the home place from the Open-Meteo air-quality API
 * (`data/remote/AirQualityClient`). Every reading is null when the answer has none: pollen exist
 * for Europe and in their season only.
 */
@Serializable
data class AirQuality(
    /** ISO-8601 with offset of when this was fetched. */
    val fetchedAt: String,
    /** Local time of the readings at the place, `2026-12-05T13:00`. */
    val time: String = "",
    /** European Air Quality Index, 0 and up. */
    val europeanAqi: Int? = null,
    /** Concentrations in µg/m³. */
    val pm10: Double? = null,
    val pm25: Double? = null,
    val nitrogenDioxide: Double? = null,
    val ozone: Double? = null,
    /** One entry per species the answer has numbers for; empty outside Europe. */
    val pollen: List<PollenReading> = emptyList(),
)

/** One species: what is in the air now and the mean over the day of the reading, in grains/m³. */
@Serializable
data class PollenReading(
    val kind: PollenKind,
    val now: Double,
    /** Mean of the day's hours: the pollen classes are defined on the daily mean. */
    val dayMean: Double,
)

/** The species the Open-Meteo air-quality API carries. Stored by name, never rename one. */
enum class PollenKind { ALDER, BIRCH, GRASS, MUGWORT, OLIVE, RAGWEED }
