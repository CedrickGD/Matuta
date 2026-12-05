package com.cedrickgd.morgenbriefing.data.remote

import com.cedrickgd.morgenbriefing.data.BERLIN
import com.cedrickgd.morgenbriefing.data.model.AlertSeverity
import com.cedrickgd.morgenbriefing.data.model.OfficialAlert
import com.cedrickgd.morgenbriefing.data.model.OfficialAlerts
import com.cedrickgd.morgenbriefing.data.model.Place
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
import java.util.Locale

/**
 * The warnings of the Deutscher Wetterdienst for one place, through Bright Sky
 * (https://brightsky.dev, no API key, the DWD's open data). One call: `GET /alerts?lat=&lon=`.
 *
 * Bright Sky is a third party of its own, so it gets as little as the answer needs: the place
 * rounded to two decimals (about a kilometre, the warn cells are whole municipalities) and
 * nothing else. The caller decides whether to ask at all (`AppSettings.officialWarnings`).
 */
class BrightSkyClient(
    private val http: OkHttpClient,
    json: Json,
    private val baseUrl: String = "https://api.brightsky.dev",
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) {
    private val parser = Json(from = json) { ignoreUnknownKeys = true }

    /**
     * The warnings that stand at [place] right now. Outside Germany Bright Sky answers 404
     * ("not covered by the DWD"): that is an answer, not a failure, and comes back as
     * [OfficialAlerts.covered] = false.
     *
     * @throws IOException on network problems, any other HTTP error or an unreadable answer.
     */
    suspend fun alerts(place: Place, now: ZonedDateTime = ZonedDateTime.now(BERLIN)): OfficialAlerts {
        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("alerts")
            .addQueryParameter("lat", coarseCoordinate(place.lat))
            .addQueryParameter("lon", coarseCoordinate(place.lon))
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()
        val response = http.fetchText(request)
        val fetchedAt = now.withZoneSameInstant(BERLIN).truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        if (response.code == NOT_COVERED) return OfficialAlerts(fetchedAt = fetchedAt, covered = false)
        if (!response.isSuccessful) throw IOException("Bright Sky: HTTP ${response.code}")
        return withContext(compute) { parse(response.body, parser, fetchedAt) }
    }

    @Serializable
    private class AlertsDto(val alerts: List<AlertDto?>? = null)

    @Serializable
    private class AlertDto(
        val id: Long? = null,
        @SerialName("alert_id") val alertId: String? = null,
        val onset: String? = null,
        val effective: String? = null,
        val expires: String? = null,
        val severity: String? = null,
        val status: String? = null,
        @SerialName("event_de") val eventDe: String? = null,
        @SerialName("event_en") val eventEn: String? = null,
        @SerialName("headline_de") val headlineDe: String? = null,
        @SerialName("headline_en") val headlineEn: String? = null,
        @SerialName("description_de") val descriptionDe: String? = null,
        @SerialName("description_en") val descriptionEn: String? = null,
        @SerialName("instruction_de") val instructionDe: String? = null,
        @SerialName("instruction_en") val instructionEn: String? = null,
    )

    internal companion object {
        /** Bright Sky's answer for a position without a DWD warn cell. */
        const val NOT_COVERED = 404

        /**
         * The body of `GET /alerts` as [OfficialAlerts]. Test and exercise messages of the DWD
         * (`status` other than "actual") are left out, and so is a warning without any name.
         *
         * @throws IOException when the body is not the JSON Bright Sky documents.
         */
        fun parse(body: String, parser: Json, fetchedAt: String): OfficialAlerts {
            val dto = try {
                parser.decodeFromString(AlertsDto.serializer(), body)
            } catch (e: SerializationException) {
                throw IOException("Bright Sky: Antwort nicht lesbar", e)
            } catch (e: IllegalArgumentException) {
                throw IOException("Bright Sky: Antwort nicht lesbar", e)
            }
            val alerts = dto.alerts.orEmpty().filterNotNull().mapNotNull { it.toAlert() }
            return OfficialAlerts(fetchedAt = fetchedAt, covered = true, alerts = alerts.distinctBy { it.id })
        }

        private fun AlertDto.toAlert(): OfficialAlert? {
            if (status != null && !status.trim().equals("actual", ignoreCase = true)) return null
            val eventDe = eventDe.clean()
            val eventEn = eventEn.clean()
            val headlineDe = headlineDe.clean()
            val headlineEn = headlineEn.clean()
            if (eventDe.isEmpty() && eventEn.isEmpty() && headlineDe.isEmpty() && headlineEn.isEmpty()) return null
            val start = onset.clean().ifEmpty { effective.clean() }
            return OfficialAlert(
                id = alertId.clean().ifEmpty { id?.toString().orEmpty() }.ifEmpty { "$eventDe|$eventEn|$start" },
                severity = severityOf(severity),
                onset = start.ifEmpty { null },
                expires = expires.clean().ifEmpty { null },
                eventDe = eventDe,
                eventEn = eventEn,
                headlineDe = headlineDe,
                headlineEn = headlineEn,
                descriptionDe = descriptionDe.clean(),
                descriptionEn = descriptionEn.clean(),
                instructionDe = instructionDe.clean(),
                instructionEn = instructionEn.clean(),
            )
        }

        /** An unknown or missing severity reads as the weakest level: never louder than the DWD said. */
        fun severityOf(raw: String?): AlertSeverity = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "moderate" -> AlertSeverity.MODERATE
            "severe" -> AlertSeverity.SEVERE
            "extreme" -> AlertSeverity.EXTREME
            else -> AlertSeverity.MINOR
        }

        private fun String?.clean(): String = this?.trim().orEmpty()
    }
}
