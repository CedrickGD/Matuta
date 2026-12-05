package com.cedrickgd.morgenbriefing.data.remote

import com.cedrickgd.morgenbriefing.data.BERLIN
import com.cedrickgd.morgenbriefing.data.model.AirQuality
import com.cedrickgd.morgenbriefing.data.model.Place
import com.cedrickgd.morgenbriefing.data.model.PollenKind
import com.cedrickgd.morgenbriefing.data.model.PollenReading
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * Air quality and pollen from the Open-Meteo air-quality API (no API key, data of the Copernicus
 * Atmosphere Monitoring Service). One call per place: the readings of the running hour and two
 * days of hours, from which the day's mean per pollen species is taken. Pollen exist for Europe
 * and in their season only; everywhere else the API answers `null` for them.
 */
class AirQualityClient(
    private val http: OkHttpClient,
    json: Json,
    private val baseUrl: String = "https://air-quality-api.open-meteo.com",
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) {
    private val parser = Json(from = json) { ignoreUnknownKeys = true }

    /**
     * The air at [place] now. The model's grid is about ten kilometres wide, so the place is
     * sent rounded to two decimals.
     *
     * @throws IOException on network or HTTP errors and on an unreadable answer.
     */
    suspend fun airQuality(place: Place, now: ZonedDateTime = ZonedDateTime.now(BERLIN)): AirQuality {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegments("v1/air-quality")
            .addQueryParameter("latitude", coarseCoordinate(place.lat))
            .addQueryParameter("longitude", coarseCoordinate(place.lon))
            .addEncodedQueryParameter("current", CURRENT_FIELDS)
            .addEncodedQueryParameter("hourly", POLLEN_FIELDS)
            .addQueryParameter("forecast_days", "2")
            .addQueryParameter("timezone", "auto")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        val response = http.fetchText(request)
        if (!response.isSuccessful) throw IOException("Open-Meteo (Luftqualität): HTTP ${response.code}")
        val fetchedAt = now.withZoneSameInstant(BERLIN).truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        return withContext(compute) { parse(response.body, parser, fetchedAt) }
    }

    @Serializable
    private class AirDto(val current: CurrentDto? = null, val hourly: HourlyDto? = null)

    @Serializable
    private class CurrentDto(
        val time: String? = null,
        @SerialName("european_aqi") val europeanAqi: Double? = null,
        val pm10: Double? = null,
        @SerialName("pm2_5") val pm25: Double? = null,
        @SerialName("nitrogen_dioxide") val nitrogenDioxide: Double? = null,
        val ozone: Double? = null,
        @SerialName("alder_pollen") val alder: Double? = null,
        @SerialName("birch_pollen") val birch: Double? = null,
        @SerialName("grass_pollen") val grass: Double? = null,
        @SerialName("mugwort_pollen") val mugwort: Double? = null,
        @SerialName("olive_pollen") val olive: Double? = null,
        @SerialName("ragweed_pollen") val ragweed: Double? = null,
    ) {
        fun pollen(kind: PollenKind): Double? = when (kind) {
            PollenKind.ALDER -> alder
            PollenKind.BIRCH -> birch
            PollenKind.GRASS -> grass
            PollenKind.MUGWORT -> mugwort
            PollenKind.OLIVE -> olive
            PollenKind.RAGWEED -> ragweed
        }
    }

    @Serializable
    private class HourlyDto(
        val time: List<String?> = emptyList(),
        @SerialName("alder_pollen") val alder: List<Double?> = emptyList(),
        @SerialName("birch_pollen") val birch: List<Double?> = emptyList(),
        @SerialName("grass_pollen") val grass: List<Double?> = emptyList(),
        @SerialName("mugwort_pollen") val mugwort: List<Double?> = emptyList(),
        @SerialName("olive_pollen") val olive: List<Double?> = emptyList(),
        @SerialName("ragweed_pollen") val ragweed: List<Double?> = emptyList(),
    ) {
        fun pollen(kind: PollenKind): List<Double?> = when (kind) {
            PollenKind.ALDER -> alder
            PollenKind.BIRCH -> birch
            PollenKind.GRASS -> grass
            PollenKind.MUGWORT -> mugwort
            PollenKind.OLIVE -> olive
            PollenKind.RAGWEED -> ragweed
        }
    }

    internal companion object {
        const val CURRENT_FIELDS = "european_aqi,pm10,pm2_5,nitrogen_dioxide,ozone," +
            "alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen"
        const val POLLEN_FIELDS = "alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,olive_pollen,ragweed_pollen"

        /**
         * The body of `GET /v1/air-quality` as [AirQuality]. A species is kept when the answer
         * has a number for it, now or in an hour of the same day; `null` everywhere (outside
         * Europe, out of season) leaves it out.
         *
         * @throws IOException when the body is not the JSON Open-Meteo documents.
         */
        fun parse(body: String, parser: Json, fetchedAt: String): AirQuality {
            val dto = try {
                parser.decodeFromString(AirDto.serializer(), body)
            } catch (e: SerializationException) {
                throw IOException("Open-Meteo (Luftqualität): Antwort nicht lesbar", e)
            } catch (e: IllegalArgumentException) {
                throw IOException("Open-Meteo (Luftqualität): Antwort nicht lesbar", e)
            }
            val current = dto.current
            val hourly = dto.hourly
            val time = current?.time?.trim().orEmpty()
            // "2026-12-05T13:00": the day of the reading; without one, the first day of the hours.
            val day = time.take(DATE_LENGTH).ifEmpty { hourly?.time?.firstNotNullOfOrNull { it?.trim() }?.take(DATE_LENGTH).orEmpty() }
            val hoursOfDay = hourly?.time.orEmpty().withIndex()
                .filter { (_, t) -> day.isNotEmpty() && t?.trim()?.startsWith(day) == true }
                .map { it.index }
            val pollen = PollenKind.entries.mapNotNull { kind ->
                val now = current?.pollen(kind)?.takeIf { it.isFinite() }
                val series = hourly?.pollen(kind).orEmpty()
                val values = hoursOfDay.mapNotNull { i -> series.getOrNull(i)?.takeIf { it.isFinite() } }
                if (now == null && values.isEmpty()) return@mapNotNull null
                PollenReading(
                    kind = kind,
                    now = (now ?: values.average()).coerceAtLeast(0.0),
                    dayMean = (if (values.isEmpty()) now ?: 0.0 else values.average()).coerceAtLeast(0.0),
                )
            }
            return AirQuality(
                fetchedAt = fetchedAt,
                time = time,
                europeanAqi = current?.europeanAqi?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0),
                pm10 = current?.pm10.reading(),
                pm25 = current?.pm25.reading(),
                nitrogenDioxide = current?.nitrogenDioxide.reading(),
                ozone = current?.ozone.reading(),
                pollen = pollen,
            )
        }

        private const val DATE_LENGTH = 10

        private fun Double?.reading(): Double? = this?.takeIf { it.isFinite() }?.coerceAtLeast(0.0)
    }
}
