package com.cedrickgd.morgenbriefing.data.remote

/** Answers of Bright Sky (`/alerts`) and of the Open-Meteo air-quality API, cut down to what the app reads. */
object HazardFixtures {
    /** Berlin on a frosty December day: two standing warnings, one without advice, plus a test message and a repeat. */
    val ALERTS_BERLIN = """
        {
          "alerts": [
            {
              "id": 279977, "alert_id": "2.49.0.0.276.0.DWD.PVW.1764940620000.frost",
              "effective": "2026-12-05T13:17:00+00:00", "onset": "2026-12-05T17:00:00+00:00", "expires": "2026-12-06T09:00:00+00:00",
              "category": "met", "response_type": "prepare", "urgency": "immediate", "severity": "minor", "certainty": "likely",
              "event_code": 22, "event_en": "frost", "event_de": "FROST",
              "headline_en": "Official WARNING of FROST", "headline_de": "Amtliche WARNUNG vor FROST",
              "description_en": "There is a risk of frost (level 1 of 2).\nMinimum temperature: -1 to -4 °C",
              "description_de": "Es tritt leichter Frost zwischen -1 °C und -4 °C auf.",
              "instruction_en": null, "instruction_de": null, "status": "actual"
            },
            {
              "id": 279981, "alert_id": "2.49.0.0.276.0.DWD.PVW.1764940620000.ice",
              "effective": "2026-12-05T13:17:00+00:00", "onset": "2026-12-05T13:17:00+00:00", "expires": null,
              "category": "met", "response_type": "prepare", "urgency": "immediate", "severity": "moderate", "certainty": "likely",
              "event_code": 84, "event_en": "icy surfaces", "event_de": "GLÄTTE",
              "headline_en": "Official WARNING of ICY SURFACES", "headline_de": "Amtliche WARNUNG vor GLÄTTE",
              "description_en": "There is a risk of icy surfaces.", "description_de": "Es tritt Glätte auf.",
              "instruction_en": "Be careful on roads and paths.", "instruction_de": "  Achtung auf Straßen und Wegen.  ",
              "status": "actual"
            },
            {
              "id": 1, "alert_id": "test-1", "onset": "2026-12-05T13:17:00+00:00", "expires": null, "severity": "extreme",
              "event_en": "test", "event_de": "TEST", "status": "test"
            },
            {
              "id": 279977, "alert_id": "2.49.0.0.276.0.DWD.PVW.1764940620000.frost", "onset": "2026-12-05T17:00:00+00:00",
              "expires": "2026-12-06T09:00:00+00:00", "severity": "minor", "event_en": "frost", "event_de": "FROST", "status": "actual"
            }
          ],
          "location": {"warn_cell_id": 111000000, "name": "Stadt Berlin", "name_short": "Berlin", "district": "Berlin", "state": "Berlin", "state_short": "BE"}
        }
    """.trimIndent()

    const val ALERTS_NONE = """{"alerts":[],"location":{"warn_cell_id":803159016,"name":"Stadt Göttingen","state_short":"NI"}}"""

    /** What Bright Sky answers with HTTP 404 for a place outside Germany. */
    const val ALERTS_NOT_COVERED = """{"detail":"Requested position is not covered by the DWD"}"""

    /**
     * Two days of hours from [day]; [current] and the hours carry the same pollen [pollen] (null:
     * outside Europe or out of season). Grass is 10 for the first half of the first day and 30 for
     * the second, and 99 on the second day, which must not count.
     */
    fun air(day: String = "2026-06-14", pollen: Boolean = true, aqi: String = "34.6"): String {
        val next = java.time.LocalDate.parse(day).plusDays(1).toString()
        val times = (0 until 24).map { "\"${day}T%02d:00\"".format(it) } + (0 until 24).map { "\"${next}T%02d:00\"".format(it) }
        fun hours(first: String, second: String, tomorrow: String) =
            (List(12) { first } + List(12) { second } + List(24) { tomorrow }).joinToString(",")
        val none = List(48) { "null" }.joinToString(",")
        val zero = List(48) { "0.0" }.joinToString(",")
        return """
            {
              "latitude": 52.5, "longitude": 13.4, "timezone": "Europe/Berlin",
              "current_units": {"european_aqi": "EAQI", "pm10": "μg/m³"},
              "current": {
                "time": "${day}T13:00", "interval": 3600, "european_aqi": $aqi, "pm10": 12.4, "pm2_5": 8.6,
                "nitrogen_dioxide": 14.2, "ozone": 61.0,
                "alder_pollen": ${if (pollen) "0.0" else "null"}, "birch_pollen": ${if (pollen) "0.0" else "null"},
                "grass_pollen": ${if (pollen) "30.0" else "null"}, "mugwort_pollen": ${if (pollen) "0.4" else "null"},
                "olive_pollen": ${if (pollen) "0.0" else "null"}, "ragweed_pollen": ${if (pollen) "0.0" else "null"}
              },
              "hourly": {
                "time": [${times.joinToString(",")}],
                "alder_pollen": [${if (pollen) zero else none}],
                "birch_pollen": [${if (pollen) zero else none}],
                "grass_pollen": [${if (pollen) hours("10.0", "30.0", "99.0") else none}],
                "mugwort_pollen": [${if (pollen) hours("0.4", "0.4", "0.4") else none}],
                "olive_pollen": [${if (pollen) zero else none}],
                "ragweed_pollen": [${if (pollen) zero else none}]
              }
            }
        """.trimIndent()
    }
}
