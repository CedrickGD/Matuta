package com.cedrickgd.morgenbriefing.data.remote

import com.cedrickgd.morgenbriefing.data.AppJson
import com.cedrickgd.morgenbriefing.data.BERLIN
import com.cedrickgd.morgenbriefing.data.model.AlertSeverity
import com.cedrickgd.morgenbriefing.data.model.Place
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.ZonedDateTime

class BrightSkyClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: BrightSkyClient

    private val berlin = Place(name = "Berlin", lat = 52.520008, lon = 13.404954)
    private val now = ZonedDateTime.of(2026, 12, 5, 14, 30, 12, 0, BERLIN)

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = BrightSkyClient(OkHttpClient(), AppJson, baseUrl = server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `reads the standing warnings with their levels, times and both languages`() {
        val read = BrightSkyClient.parse(HazardFixtures.ALERTS_BERLIN, AppJson, "2026-12-05T14:30:12+01:00")

        assertTrue(read.covered)
        assertEquals("2026-12-05T14:30:12+01:00", read.fetchedAt)
        // The test message and the repeated frost warning are gone.
        assertEquals(listOf("FROST", "GLÄTTE"), read.alerts.map { it.eventDe })
        val frost = read.alerts[0]
        assertEquals(AlertSeverity.MINOR, frost.severity)
        assertEquals("2.49.0.0.276.0.DWD.PVW.1764940620000.frost", frost.id)
        assertEquals("2026-12-05T17:00:00+00:00", frost.onset)
        assertEquals("2026-12-06T09:00:00+00:00", frost.expires)
        assertEquals("frost", frost.eventEn)
        assertEquals("Es tritt leichter Frost zwischen -1 °C und -4 °C auf.", frost.descriptionDe)
        assertEquals("There is a risk of frost (level 1 of 2).\nMinimum temperature: -1 to -4 °C", frost.descriptionEn)
    }

    @Test
    fun `a missing instruction and a missing end are no error`() {
        val read = BrightSkyClient.parse(HazardFixtures.ALERTS_BERLIN, AppJson, "t")

        assertEquals("", read.alerts[0].instructionDe)
        assertEquals("", read.alerts[0].instructionEn)
        val ice = read.alerts[1]
        assertNull(ice.expires)
        assertEquals(AlertSeverity.MODERATE, ice.severity)
        assertEquals("Achtung auf Straßen und Wegen.", ice.instructionDe)
    }

    @Test
    fun `no warnings is an empty list for a covered place`() {
        val read = BrightSkyClient.parse(HazardFixtures.ALERTS_NONE, AppJson, "t")

        assertTrue(read.covered)
        assertTrue(read.alerts.isEmpty())
    }

    @Test
    fun `an unknown level reads as the weakest, never louder than the DWD`() {
        assertEquals(AlertSeverity.MINOR, BrightSkyClient.severityOf(null))
        assertEquals(AlertSeverity.MINOR, BrightSkyClient.severityOf("unknown"))
        assertEquals(AlertSeverity.MODERATE, BrightSkyClient.severityOf(" Moderate "))
        assertEquals(AlertSeverity.SEVERE, BrightSkyClient.severityOf("severe"))
        assertEquals(AlertSeverity.EXTREME, BrightSkyClient.severityOf("EXTREME"))
    }

    @Test
    fun `a warning without an alert id falls back to the number, one without any name is dropped`() {
        val body = """{"alerts":[
            {"id":7,"severity":"severe","effective":"2026-12-05T10:00:00+00:00","event_de":"STURMBÖEN","status":"actual"},
            {"id":8,"severity":"severe","status":"actual"},
            null
        ]}"""
        val read = BrightSkyClient.parse(body, AppJson, "t")

        assertEquals(listOf("7"), read.alerts.map { it.id })
        // Without an onset the start is when the warning took effect.
        assertEquals("2026-12-05T10:00:00+00:00", read.alerts[0].onset)
    }

    @Test
    fun `a body that is not the documented JSON is an IOException`() {
        for (body in listOf("<html>Bad gateway</html>", "", """{"alerts":"none"}""")) {
            try {
                BrightSkyClient.parse(body, AppJson, "t")
                fail("accepted: $body")
            } catch (expected: IOException) {
                // as documented
            }
        }
    }

    @Test
    fun `asks with the place rounded to two decimals and nothing else`() = runBlocking {
        server.enqueue(MockResponse().setBody(HazardFixtures.ALERTS_BERLIN))

        val read = client.alerts(berlin, now)

        val request = server.takeRequest()
        assertEquals("/alerts?lat=52.52&lon=13.40", request.path)
        assertEquals("GET", request.method)
        assertNull(request.getHeader("Cookie"))
        assertNull(request.getHeader("Authorization"))
        assertEquals("2026-12-05T14:30:12+01:00", read.fetchedAt)
        assertEquals(2, read.alerts.size)
    }

    @Test
    fun `a place outside Germany answers 404 and that is an answer, not a failure`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody(HazardFixtures.ALERTS_NOT_COVERED))

        val read = client.alerts(Place(name = "Paris", lat = 48.8566, lon = 2.3522), now)

        assertFalse(read.covered)
        assertTrue(read.alerts.isEmpty())
        assertEquals("/alerts?lat=48.86&lon=2.35", server.takeRequest().path)
    }

    @Test
    fun `any other HTTP error is a failure`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503))
        try {
            client.alerts(berlin, now)
            fail("503 was accepted")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("503"))
        }
    }
}
