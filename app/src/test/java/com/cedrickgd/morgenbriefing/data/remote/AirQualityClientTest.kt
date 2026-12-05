package com.cedrickgd.morgenbriefing.data.remote

import com.cedrickgd.morgenbriefing.data.AppJson
import com.cedrickgd.morgenbriefing.data.BERLIN
import com.cedrickgd.morgenbriefing.data.model.Place
import com.cedrickgd.morgenbriefing.data.model.PollenKind
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.ZonedDateTime

class AirQualityClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: AirQualityClient

    private val now = ZonedDateTime.of(2026, 6, 14, 13, 20, 0, 0, BERLIN)

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = AirQualityClient(OkHttpClient(), AppJson, baseUrl = server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `reads the index, the four concentrations and the time of the reading`() {
        val air = AirQualityClient.parse(HazardFixtures.air(), AppJson, "2026-06-14T13:20:00+02:00")

        assertEquals("2026-06-14T13:20:00+02:00", air.fetchedAt)
        assertEquals("2026-06-14T13:00", air.time)
        // 34.6 is index 35: the index is a whole number.
        assertEquals(35, air.europeanAqi)
        assertEquals(12.4, air.pm10!!, 1e-9)
        assertEquals(8.6, air.pm25!!, 1e-9)
        assertEquals(14.2, air.nitrogenDioxide!!, 1e-9)
        assertEquals(61.0, air.ozone!!, 1e-9)
    }

    @Test
    fun `the day's mean of a species comes from today's hours only`() {
        val air = AirQualityClient.parse(HazardFixtures.air(), AppJson, "t")

        assertEquals(PollenKind.entries, air.pollen.map { it.kind })
        val grass = air.pollen.first { it.kind == PollenKind.GRASS }
        assertEquals(30.0, grass.now, 1e-9)
        // Twelve hours of 10 and twelve of 30; tomorrow's 99 stays out.
        assertEquals(20.0, grass.dayMean, 1e-9)
        val alder = air.pollen.first { it.kind == PollenKind.ALDER }
        assertEquals(0.0, alder.now, 1e-9)
        assertEquals(0.0, alder.dayMean, 1e-9)
    }

    @Test
    fun `null pollen means no data, not zero`() {
        val air = AirQualityClient.parse(HazardFixtures.air(pollen = false), AppJson, "t")

        assertTrue(air.pollen.isEmpty())
        assertEquals(35, air.europeanAqi)
    }

    @Test
    fun `an answer without readings gives nulls`() {
        val air = AirQualityClient.parse("""{"current":{"time":"2026-06-14T13:00","european_aqi":null,"pm10":null}}""", AppJson, "t")

        assertNull(air.europeanAqi)
        assertNull(air.pm10)
        assertNull(air.pm25)
        assertNull(air.nitrogenDioxide)
        assertNull(air.ozone)
        assertTrue(air.pollen.isEmpty())
    }

    @Test
    fun `a species with a number now but no hours keeps that number as its mean`() {
        val body = """{"current":{"time":"2026-06-14T13:00","birch_pollen":42.0}}"""
        val birch = AirQualityClient.parse(body, AppJson, "t").pollen.single()

        assertEquals(PollenKind.BIRCH, birch.kind)
        assertEquals(42.0, birch.now, 1e-9)
        assertEquals(42.0, birch.dayMean, 1e-9)
    }

    @Test
    fun `a body that is not the documented JSON is an IOException`() {
        for (body in listOf("<html>Bad gateway</html>", "", """{"current":[1,2]}""")) {
            try {
                AirQualityClient.parse(body, AppJson, "t")
                fail("accepted: $body")
            } catch (expected: IOException) {
                // as documented
            }
        }
    }

    @Test
    fun `asks for the current readings and two days of pollen at the rounded place`() = runBlocking {
        server.enqueue(MockResponse().setBody(HazardFixtures.air()))

        val air = client.airQuality(Place(name = "Berlin", lat = 52.520008, lon = 13.404954), now)

        val url = server.takeRequest().requestUrl!!
        assertEquals("/v1/air-quality", url.encodedPath)
        assertEquals("52.52", url.queryParameter("latitude"))
        assertEquals("13.40", url.queryParameter("longitude"))
        assertEquals(AirQualityClient.CURRENT_FIELDS, url.queryParameter("current"))
        assertEquals(AirQualityClient.POLLEN_FIELDS, url.queryParameter("hourly"))
        assertEquals("2", url.queryParameter("forecast_days"))
        assertEquals("auto", url.queryParameter("timezone"))
        assertEquals(setOf("latitude", "longitude", "current", "hourly", "forecast_days", "timezone"), url.queryParameterNames)
        assertEquals("2026-06-14T13:20:00+02:00", air.fetchedAt)
    }

    @Test
    fun `an HTTP error is a failure`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        try {
            client.airQuality(Place(name = "Berlin", lat = 52.52, lon = 13.4), now)
            fail("500 was accepted")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("500"))
        }
    }
}
