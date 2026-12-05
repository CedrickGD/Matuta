package com.cedrickgd.morgenbriefing.domain

import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SpokenWeatherTest {

    @Test
    fun `the opening line names the day in every language`() {
        val day = LocalDate.of(2026, 12, 5)
        assertEquals("Dein Briefing für Samstag, den 5. Dezember.", SpokenWeather.opening(day, AppLanguage.DE))
        assertEquals("Your briefing for Saturday, December 5.", SpokenWeather.opening(day, AppLanguage.EN))
        assertEquals("Ton briefing du samedi 5 décembre.", SpokenWeather.opening(day, AppLanguage.FR))
        assertEquals("Tu briefing del sábado 5 de diciembre.", SpokenWeather.opening(day, AppLanguage.ES))
        assertEquals("Il tuo briefing di sabato 5 dicembre.", SpokenWeather.opening(day, AppLanguage.IT))
        // The first of a month where the language says it its own way.
        val first = LocalDate.of(2026, 8, 1)
        assertEquals("Ton briefing du samedi 1er août.", SpokenWeather.opening(first, AppLanguage.FR))
        assertEquals("Il tuo briefing di sabato 1º agosto.", SpokenWeather.opening(first, AppLanguage.IT))
    }

    @Test
    fun `a foggy morning in German, sentence by sentence`() {
        assertEquals(
            listOf(
                "In Bad Düben sind es 9 Grad, gefühlt 8 Grad.",
                "Noch dunkel, Sonnenaufgang 7 Uhr 18, neblig, aber die nächsten Stunden trocken. Sicht stellenweise nur gut 1 Kilometer, beim Fahren Licht an.",
                "In Leipzig zwischen 10 und 18 Uhr: Von 13 Grad auf 21 Grad, ab Mittag Sonne pur, kein Regen, kaum Wind.",
                "Morgens Jacke, ab Mittag T-Shirt, kein Schirm.",
            ),
            SpokenWeather.sentences(WeatherFixtures.foggyAutumn, AppLanguage.DE),
        )
    }

    @Test
    fun `the temperature at home is a spoken sentence in every language`() {
        val fog = WeatherFixtures.foggyAutumn
        assertEquals("It is 9 degrees in Bad Düben, feels like 8 degrees.", SpokenWeather.sentences(fog, AppLanguage.EN).first())
        assertEquals("Il fait 9 degrés à Bad Düben, ressenti 8 degrés.", SpokenWeather.sentences(fog, AppLanguage.FR).first())
        assertEquals("Hay 9 grados en Bad Düben, sensación 8 grados.", SpokenWeather.sentences(fog, AppLanguage.ES).first())
        assertEquals("A Bad Düben la temperatura è di 9 gradi, percepita 8 gradi.", SpokenWeather.sentences(fog, AppLanguage.IT).first())
    }

    @Test
    fun `frost is said with its word, not with a sign`() {
        val frost = WeatherFixtures.frostyWinter
        assertEquals("In Bad Düben sind es minus 2 Grad, gefühlt minus 7 Grad.", SpokenWeather.sentences(frost, AppLanguage.DE).first())
        assertEquals("It is minus 2 degrees in Bad Düben, feels like minus 7 degrees.", SpokenWeather.sentences(frost, AppLanguage.EN).first())
        assertEquals("Il fait moins 2 degrés à Bad Düben, ressenti moins 7 degrés.", SpokenWeather.sentences(frost, AppLanguage.FR).first())
        assertEquals("Hay 2 grados bajo cero en Bad Düben, sensación 7 grados bajo cero.", SpokenWeather.sentences(frost, AppLanguage.ES).first())
        assertEquals("A Bad Düben la temperatura è di meno 2 gradi, percepita meno 7 gradi.", SpokenWeather.sentences(frost, AppLanguage.IT).first())
    }

    @Test
    fun `the day window is said with its hours, tomorrow by name`() {
        val evening = WeatherFixtures.tomorrowEvening
        assertEquals(
            "In Leipzig morgen zwischen 10 und 18 Uhr: Von 12 Grad auf 15 Grad, Regen ab 14 Uhr, bis 70 Prozent, kaum Wind.",
            SpokenWeather.sentences(evening, AppLanguage.DE)[2],
        )
        assertTrue(SpokenWeather.sentences(evening, AppLanguage.EN)[2].startsWith("In Leipzig tomorrow between 10 am and 6 pm: "))
        assertTrue(SpokenWeather.sentences(evening, AppLanguage.FR)[2].startsWith("À Leipzig demain entre 10 heures et 18 heures: "))
        assertTrue(SpokenWeather.sentences(evening, AppLanguage.ES)[2].startsWith("En Leipzig mañana entre las 10 y las 18 horas: "))
        assertTrue(SpokenWeather.sentences(evening, AppLanguage.IT)[2].startsWith("A Leipzig domani tra le 10 e le 18: "))

        // The day at the home place itself: "Heute", no place said twice.
        val fog = WeatherFixtures.foggyAutumn
        val atHome = fog.copy(day = fog.day.copy(place = fog.home.place))
        assertTrue(SpokenWeather.sentences(atHome, AppLanguage.DE)[2].startsWith("Heute zwischen 10 und 18 Uhr: "))
        assertTrue(SpokenWeather.sentences(atHome, AppLanguage.EN)[2].startsWith("Today between 10 am and 6 pm: "))
        assertTrue(SpokenWeather.sentences(atHome, AppLanguage.FR)[2].startsWith("Aujourd'hui entre 10 heures et 18 heures: "))
        assertTrue(SpokenWeather.sentences(atHome, AppLanguage.ES)[2].startsWith("Hoy entre las 10 y las 18 horas: "))
        assertTrue(SpokenWeather.sentences(atHome, AppLanguage.IT)[2].startsWith("Oggi tra le 10 e le 18: "))
    }

    @Test
    fun `nothing a voice stumbles over is left in any language`() {
        val written = Regex("""°|km/h|%|[–—]|\d\s?(km|m|h)\b""")
        for (lang in AppLanguage.entries) {
            for ((name, snapshot) in WeatherFixtures.allNamed) {
                val sentences = SpokenWeather.sentences(snapshot, lang)
                assertTrue("$name in $lang", sentences.size == 4)
                sentences.forEach { sentence ->
                    assertFalse("$name in $lang: $sentence", written.containsMatchIn(sentence))
                    assertEquals("$name in $lang has stray spaces: $sentence", sentence.trim(), sentence)
                    assertFalse("$name in $lang: $sentence", "  " in sentence || " ," in sentence)
                }
            }
        }
    }

    @Test
    fun `units, ranges and clock times are put into words`() {
        val de = AppLanguage.DE
        assertEquals("Böen bis 46 Kilometer pro Stunde, der Schirm hat's schwer.", SpokenWeather.speakable("Böen bis 46 km/h – der Schirm hat's schwer.", de))
        assertEquals("Regen, bis 80 Prozent", SpokenWeather.speakable("Regen, bis 80 %", de))
        assertEquals("Sicht nur 400 Meter", SpokenWeather.speakable("Sicht nur 400 m", de))
        assertEquals("Sicht gut 1,5 Kilometer", SpokenWeather.speakable("Sicht gut 1,5 km", de))
        assertEquals("10 bis 18 Uhr", SpokenWeather.speakable("10–18 Uhr", de))
        assertEquals("Sonnenaufgang 7 Uhr 18", SpokenWeather.speakable("Sonnenaufgang 07:18", de))
        assertEquals("Sonnenuntergang 19 Uhr", SpokenWeather.speakable("Sonnenuntergang 19:00", de))
        assertEquals("minus 3 Grad, später 0 Grad", SpokenWeather.speakable("-3°, später 0°", de))
        // A temperature nobody knows is not said.
        assertEquals("gefühlt", SpokenWeather.speakable("gefühlt –°", de))

        assertEquals("gusts up to 50 kilometres per hour", SpokenWeather.speakable("gusts up to 50 km/h", AppLanguage.EN))
        assertEquals("1 degree, minus 1 degree, 2 degrees", SpokenWeather.speakable("1°, -1°, 2°", AppLanguage.EN))
        assertEquals("sunrise at 7:05", SpokenWeather.speakable("sunrise at 07:05", AppLanguage.EN))
        assertEquals("up to 80 percent", SpokenWeather.speakable("up to 80%", AppLanguage.EN))

        assertEquals("orages possibles dès 16 heures", SpokenWeather.speakable("orages possibles dès 16 h", AppLanguage.FR))
        assertEquals("lever du soleil à 7 heures 18", SpokenWeather.speakable("lever du soleil à 07:18", AppLanguage.FR))
        assertEquals("1 degré, moins 4 degrés", SpokenWeather.speakable("1°, -4°", AppLanguage.FR))
        assertEquals("rafales jusqu'à 50 kilomètres à l'heure", SpokenWeather.speakable("rafales jusqu'à 50 km/h", AppLanguage.FR))

        assertEquals("lluvia hasta las 12 horas", SpokenWeather.speakable("lluvia hasta las 12 h", AppLanguage.ES))
        assertEquals("amanece a las 7 y 18", SpokenWeather.speakable("amanece a las 07:18", AppLanguage.ES))
        assertEquals("3 grados bajo cero", SpokenWeather.speakable("-3°", AppLanguage.ES))
        assertEquals("hasta un 80 por ciento", SpokenWeather.speakable("hasta un 80 %", AppLanguage.ES))

        assertEquals("il sole sorge alle 7 e 18", SpokenWeather.speakable("il sole sorge alle 07:18", AppLanguage.IT))
        assertEquals("raffiche fino a 46 chilometri orari", SpokenWeather.speakable("raffiche fino a 46 km/h", AppLanguage.IT))
        assertEquals("meno 1 grado", SpokenWeather.speakable("-1°", AppLanguage.IT))
        assertEquals("probabilità 80 per cento", SpokenWeather.speakable("probabilità 80%", AppLanguage.IT))
    }

    @Test
    fun `the clothing tip can be left out, an unknown temperature is not said`() {
        val fog = WeatherFixtures.foggyAutumn
        assertEquals(3, SpokenWeather.sentences(fog, AppLanguage.DE, clothingTip = false).size)

        val unknown = fog.copy(home = fog.home.copy(current = fog.home.current.copy(temp = Double.NaN)))
        val sentences = SpokenWeather.sentences(unknown, AppLanguage.DE)
        assertEquals(3, sentences.size)
        assertTrue(sentences.first().startsWith("Noch dunkel"))

        // Feels like what it is: said once.
        val same = fog.copy(home = fog.home.copy(current = fog.home.current.copy(feels = 9.0)))
        assertEquals("In Bad Düben sind es 9 Grad.", SpokenWeather.sentences(same, AppLanguage.DE).first())
    }
}
