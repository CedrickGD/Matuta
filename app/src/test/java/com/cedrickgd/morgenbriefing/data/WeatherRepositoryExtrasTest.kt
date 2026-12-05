package com.cedrickgd.morgenbriefing.data

import com.cedrickgd.morgenbriefing.data.local.WeatherStore
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.Place
import com.cedrickgd.morgenbriefing.data.model.PollenKind
import com.cedrickgd.morgenbriefing.data.remote.AirQualityClient
import com.cedrickgd.morgenbriefing.data.remote.BrightSkyClient
import com.cedrickgd.morgenbriefing.data.remote.HazardFixtures
import com.cedrickgd.morgenbriefing.data.remote.OpenMeteoClient
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

/** The warnings and the air that ride along with the forecast in [WeatherRepository.load]. */
class WeatherRepositoryExtrasTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var forecast: MockWebServer
    private lateinit var brightSky: MockWebServer
    private lateinit var airQuality: MockWebServer
    private lateinit var store: WeatherStore
    private lateinit var repo: WeatherRepository

    private val berlin = Place(name = "Berlin", lat = 52.52, lon = 13.4049)
    private val settings = AppSettings(home = berlin, day = berlin)

    @Before
    fun setUp() {
        forecast = MockWebServer().also { it.start() }
        brightSky = MockWebServer().also { it.start() }
        airQuality = MockWebServer().also { it.start() }
        store = WeatherStore(tmp.newFolder("store"), AppJson)
        repo = repository(store)
    }

    @After
    fun tearDown() {
        forecast.shutdown()
        brightSky.shutdown()
        airQuality.shutdown()
    }

    private fun repository(store: WeatherStore): WeatherRepository {
        val http = OkHttpClient()
        val base = forecast.url("/").toString()
        return WeatherRepository(
            client = OpenMeteoClient(http, AppJson, baseUrl = base, geocodingUrl = base),
            store = store,
            alerts = BrightSkyClient(http, AppJson, baseUrl = brightSky.url("/").toString()),
            air = AirQualityClient(http, AppJson, baseUrl = airQuality.url("/").toString()),
        )
    }

    private fun forecastOk() = forecast.enqueue(MockResponse().setBody(OpenMeteoFixture.json(LocalDate.now(BERLIN))))

    @Test
    fun `the snapshot carries the warnings and the air of the home place`() = runTest {
        forecastOk()
        brightSky.enqueue(MockResponse().setBody(HazardFixtures.ALERTS_BERLIN))
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))

        val snapshot = repo.load(settings).getOrThrow()

        assertEquals(listOf("FROST", "GLÄTTE"), snapshot.alerts!!.alerts.map { it.eventDe })
        assertEquals(35, snapshot.air!!.europeanAqi)
        assertEquals(20.0, snapshot.air!!.pollen.first { it.kind == PollenKind.GRASS }.dayMean, 1e-9)
        assertEquals("/alerts?lat=52.52&lon=13.40", brightSky.takeRequest().path)
        // Both are in the offline copy too.
        assertEquals(snapshot, repository(store).cached())
    }

    @Test
    fun `with the switch off Bright Sky is never called`() = runTest {
        forecastOk()
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))

        val snapshot = repo.load(settings.copy(officialWarnings = false)).getOrThrow()

        assertNull(snapshot.alerts)
        assertEquals(0, brightSky.requestCount)
        assertNotNull(snapshot.air)
    }

    @Test
    fun `switching off drops the warnings the last snapshot had`() = runTest {
        forecastOk()
        brightSky.enqueue(MockResponse().setBody(HazardFixtures.ALERTS_BERLIN))
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))
        assertNotNull(repo.load(settings).getOrThrow().alerts)

        forecastOk()
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))
        val after = repo.load(settings.copy(officialWarnings = false)).getOrThrow()

        assertNull(after.alerts)
        assertEquals(1, brightSky.requestCount)
    }

    @Test
    fun `a place outside Germany loads without warnings and without an error`() = runTest {
        forecastOk()
        brightSky.enqueue(MockResponse().setResponseCode(404).setBody(HazardFixtures.ALERTS_NOT_COVERED))
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air(pollen = false)))

        val result = repo.load(settings)

        assertTrue(result.isSuccess)
        assertFalse(result.getOrThrow().alerts!!.covered)
        assertTrue(result.getOrThrow().alerts!!.alerts.isEmpty())
        assertTrue(result.getOrThrow().air!!.pollen.isEmpty())
    }

    @Test
    fun `failing extras never fail the weather`() = runTest {
        forecastOk()
        brightSky.enqueue(MockResponse().setResponseCode(500))
        airQuality.enqueue(MockResponse().setBody("not json"))

        val result = repo.load(settings)

        assertTrue(result.isSuccess)
        assertNull(result.getOrThrow().alerts)
        assertNull(result.getOrThrow().air)
        assertEquals(1, forecast.requestCount)
    }

    @Test
    fun `the extras are asked once, not again for the forecast's retry`() = runTest {
        forecast.enqueue(MockResponse().setResponseCode(502))
        forecastOk()
        brightSky.enqueue(MockResponse().setBody(HazardFixtures.ALERTS_NONE))
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))

        val snapshot = repo.load(settings).getOrThrow()

        assertEquals(2, forecast.requestCount)
        assertEquals(1, brightSky.requestCount)
        assertEquals(1, airQuality.requestCount)
        assertTrue(snapshot.alerts!!.covered)
    }

    @Test
    fun `without the forecast there is no snapshot, whatever the extras say`() = runTest {
        forecast.enqueue(MockResponse().setResponseCode(500))
        forecast.enqueue(MockResponse().setResponseCode(500))
        brightSky.enqueue(MockResponse().setBody(HazardFixtures.ALERTS_BERLIN))
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))

        assertTrue(repo.load(settings).isFailure)
        assertNull(repo.cached())
    }

    @Test
    fun `when an extra fails once, the last answer for the same place stays`() = runTest {
        forecastOk()
        brightSky.enqueue(MockResponse().setBody(HazardFixtures.ALERTS_BERLIN))
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))
        val first = repo.load(settings).getOrThrow()

        forecastOk()
        brightSky.enqueue(MockResponse().setResponseCode(503))
        airQuality.enqueue(MockResponse().setResponseCode(503))
        val second = repo.load(settings).getOrThrow()

        assertEquals(first.alerts, second.alerts)
        assertEquals(first.air, second.air)
    }

    @Test
    fun `an answer for another place is not kept`() = runTest {
        forecastOk()
        brightSky.enqueue(MockResponse().setBody(HazardFixtures.ALERTS_BERLIN))
        airQuality.enqueue(MockResponse().setBody(HazardFixtures.air()))
        repo.load(settings).getOrThrow()

        forecastOk()
        brightSky.enqueue(MockResponse().setResponseCode(503))
        airQuality.enqueue(MockResponse().setResponseCode(503))
        val moved = repo.load(AppSettings(home = Place.LEIPZIG, day = Place.LEIPZIG)).getOrThrow()

        assertNull(moved.alerts)
        assertNull(moved.air)
    }
}
