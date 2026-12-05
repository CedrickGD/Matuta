package com.cedrickgd.morgenbriefing.data

import com.cedrickgd.morgenbriefing.data.local.WeatherStore
import com.cedrickgd.morgenbriefing.data.model.AirQuality
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.OfficialAlerts
import com.cedrickgd.morgenbriefing.data.model.Place
import com.cedrickgd.morgenbriefing.data.model.WeatherSnapshot
import com.cedrickgd.morgenbriefing.data.remote.AirQualityClient
import com.cedrickgd.morgenbriefing.data.remote.BrightSkyClient
import com.cedrickgd.morgenbriefing.data.remote.OpenMeteoClient
import com.cedrickgd.morgenbriefing.data.remote.coarseCoordinate
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.util.isOlderThan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.time.Duration
import java.time.ZonedDateTime

/**
 * Live weather from Open-Meteo plus the offline copy kept in [WeatherStore].
 *
 * With [alerts] and [air] the snapshot also carries the official warnings and the air at the home
 * place. Both ride along with the forecast (same refresh, same offline copy) and are extras:
 * when one of them fails, the weather still loads.
 */
class WeatherRepository(
    private val client: OpenMeteoClient,
    private val store: WeatherStore,
    private val alerts: BrightSkyClient? = null,
    private val air: AirQualityClient? = null,
) {
    private val _latest = MutableStateFlow<WeatherSnapshot?>(null)

    /**
     * The newest snapshot this process has seen (live fetch or offline copy), so every screen
     * (Heute, the place cards in Einstellungen) shows the same weather. Null until one is known.
     */
    val latest: StateFlow<WeatherSnapshot?> = _latest.asStateFlow()

    /** Live fetch (one retry after 1.5 s on failure); a success is also saved for an offline start. */
    suspend fun load(settings: AppSettings): Result<WeatherSnapshot> = coroutineScope {
        val now = ZonedDateTime.now(BERLIN)
        val previous = if (alerts != null || air != null) cached() else null
        // Asked once, next to the forecast and not again for its retry.
        val alertsJob = async { officialAlerts(settings, previous, now) }
        val airJob = async { airQuality(settings, previous, now) }
        val forecast = try {
            fetch(settings)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            delay(RETRY_DELAY_MS)
            try {
                fetch(settings)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                alertsJob.cancel()
                airJob.cancel()
                return@coroutineScope Result.failure(e)
            }
        }
        val snapshot = forecast.copy(alerts = alertsJob.await(), air = airJob.await())
        _latest.value = snapshot
        persist(snapshot)
        Result.success(snapshot)
    }

    /** Last successful snapshot, for offline start. */
    suspend fun cached(): WeatherSnapshot? {
        _latest.value?.let { return it }
        val stored = store.loadLatest() ?: return null
        _latest.compareAndSet(null, stored)
        return _latest.value ?: stored
    }

    suspend fun search(query: String, lang: AppLanguage): Result<List<Place>> = try {
        Result.success(client.searchPlaces(query, lang))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun fetch(settings: AppSettings): WeatherSnapshot {
        val now = ZonedDateTime.now(BERLIN)
        return client.snapshot(settings.home, settings.day, settings.dayStartHour, settings.dayEndHour, now)
    }

    /**
     * The DWD's warnings at the home place, or null. With the switch off Bright Sky is not
     * called at all and nothing older is kept. Without an answer the last one stays while it is
     * for the same place and fresh enough.
     */
    private suspend fun officialAlerts(settings: AppSettings, previous: WeatherSnapshot?, now: ZonedDateTime): OfficialAlerts? {
        val source = alerts ?: return null
        if (!settings.officialWarnings) return null
        return try {
            source.alerts(settings.home, now)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            previous?.alerts?.takeIf { samePlace(previous, settings.home) && !isOlderThan(it.fetchedAt, now.toInstant(), EXTRAS_KEPT) }
        }
    }

    /** Air quality and pollen at the home place, or null; without an answer the last one stays as in [officialAlerts]. */
    private suspend fun airQuality(settings: AppSettings, previous: WeatherSnapshot?, now: ZonedDateTime): AirQuality? {
        val source = air ?: return null
        return try {
            source.airQuality(settings.home, now)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            previous?.air?.takeIf { samePlace(previous, settings.home) && !isOlderThan(it.fetchedAt, now.toInstant(), EXTRAS_KEPT) }
        }
    }

    /** Both extras are asked with the place rounded ([coarseCoordinate]), so that is what "the same place" means. */
    private fun samePlace(previous: WeatherSnapshot, home: Place): Boolean {
        val before = previous.home.place
        return coarseCoordinate(before.lat) == coarseCoordinate(home.lat) && coarseCoordinate(before.lon) == coarseCoordinate(home.lon)
    }

    /** Storage problems must never turn a successful live fetch into a failure. */
    private suspend fun persist(snapshot: WeatherSnapshot) {
        try {
            store.saveLatest(snapshot)
        } catch (_: IOException) {
            // Offline start simply falls back to an older copy.
        }
    }

    private companion object {
        const val RETRY_DELAY_MS = 1_500L

        /** How long warnings and air readings outlive a failed refresh. */
        val EXTRAS_KEPT: Duration = Duration.ofHours(3)
    }
}
