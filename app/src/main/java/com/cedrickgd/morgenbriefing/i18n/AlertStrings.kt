package com.cedrickgd.morgenbriefing.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.cedrickgd.morgenbriefing.data.model.AlertSeverity

/**
 * Everything around a warning of the Deutscher Wetterdienst on "Heute"
 * (`ui/components/OfficialWarnings.kt`). The warning's own text comes from the DWD, in German
 * or English; these are the labels the app puts beside it.
 */
interface AlertStrings {
    /** Over each warning, so it is not taken for one of the app's own hints. */
    val official: String

    /** "Stufe 2 von 4": the DWD's four levels, said in words beside the colour. */
    fun level(level: Int, of: Int): String

    /** What the DWD calls a warning of this level: "Markantes Wetter", "Unwetter". */
    fun severity(severity: AlertSeverity): String

    /** "ab 16:00 Uhr", "ab morgen 16:00 Uhr"; [day] is null for today. */
    fun from(day: String?, clock: String): String

    /** "bis 10:00 Uhr", "bis So 10:00 Uhr"; [day] is null for today. */
    fun until(day: String?, clock: String): String

    /** For a warning without an end. */
    val untilFurtherNotice: String

    /** A start that still lies ahead and the end, in one line. */
    fun span(from: String, until: String): String = "$from · $until"

    /** Over the DWD's advice in an open warning. */
    val whatToDo: String

    /** "Quelle: Deutscher Wetterdienst". */
    val source: String

    /** "Stand 07:42 Uhr": when the app last asked. */
    fun asOf(clock: String): String

    /** Said once in the languages the DWD does not write: why the text is English. Null where it is not needed. */
    val languageNote: String?

    /** Screen reader: what a tap on a closed and on an open warning does. */
    val read: String
    val close: String

    companion object {
        fun of(lang: AppLanguage): AlertStrings = when (lang) {
            AppLanguage.DE -> De
            AppLanguage.EN -> En
            AppLanguage.FR -> Fr
            AppLanguage.ES -> Es
            AppLanguage.IT -> It
        }
    }

    private object De : AlertStrings {
        override val official = "Amtliche Warnung"
        override fun level(level: Int, of: Int) = "Stufe $level von $of"
        override fun severity(severity: AlertSeverity) = when (severity) {
            AlertSeverity.MINOR -> "Wetterwarnung"
            AlertSeverity.MODERATE -> "Markantes Wetter"
            AlertSeverity.SEVERE -> "Unwetter"
            AlertSeverity.EXTREME -> "Extremes Unwetter"
        }
        override fun from(day: String?, clock: String) = if (day == null) "ab $clock Uhr" else "ab $day $clock Uhr"
        override fun until(day: String?, clock: String) = if (day == null) "bis $clock Uhr" else "bis $day $clock Uhr"
        override val untilFurtherNotice = "bis auf Weiteres"
        override val whatToDo = "Was tun"
        override val source = "Quelle: Deutscher Wetterdienst"
        override fun asOf(clock: String) = "Stand $clock Uhr"
        override val languageNote: String? = null
        override val read = "Warnung lesen"
        override val close = "Warnung schließen"
    }

    private object En : AlertStrings {
        override val official = "Official warning"
        override fun level(level: Int, of: Int) = "Level $level of $of"
        override fun severity(severity: AlertSeverity) = when (severity) {
            AlertSeverity.MINOR -> "Weather warning"
            AlertSeverity.MODERATE -> "Significant weather"
            AlertSeverity.SEVERE -> "Severe weather"
            AlertSeverity.EXTREME -> "Extreme weather"
        }
        override fun from(day: String?, clock: String) = if (day == null) "from $clock" else "from $day $clock"
        override fun until(day: String?, clock: String) = if (day == null) "until $clock" else "until $day $clock"
        override val untilFurtherNotice = "until further notice"
        override val whatToDo = "What to do"
        override val source = "Source: Deutscher Wetterdienst (DWD)"
        override fun asOf(clock: String) = "as of $clock"
        override val languageNote: String? = null
        override val read = "Read warning"
        override val close = "Close warning"
    }

    private object Fr : AlertStrings {
        override val official = "Alerte officielle"
        override fun level(level: Int, of: Int) = "Niveau $level sur $of"
        override fun severity(severity: AlertSeverity) = when (severity) {
            AlertSeverity.MINOR -> "Alerte météo"
            AlertSeverity.MODERATE -> "Phénomène notable"
            AlertSeverity.SEVERE -> "Phénomène violent"
            AlertSeverity.EXTREME -> "Phénomène extrême"
        }
        override fun from(day: String?, clock: String) = if (day == null) "dès $clock" else "dès $day $clock"
        override fun until(day: String?, clock: String) = if (day == null) "jusqu'à $clock" else "jusqu'à $day $clock"
        override val untilFurtherNotice = "jusqu'à nouvel ordre"
        override val whatToDo = "Que faire"
        override val source = "Source : Deutscher Wetterdienst (DWD)"
        override fun asOf(clock: String) = "relevé à $clock"
        override val languageNote: String? = "Le DWD publie ses alertes en allemand et en anglais."
        override val read = "Lire l'alerte"
        override val close = "Fermer l'alerte"
    }

    private object Es : AlertStrings {
        override val official = "Aviso oficial"
        override fun level(level: Int, of: Int) = "Nivel $level de $of"
        override fun severity(severity: AlertSeverity) = when (severity) {
            AlertSeverity.MINOR -> "Aviso meteorológico"
            AlertSeverity.MODERATE -> "Fenómeno adverso"
            AlertSeverity.SEVERE -> "Fenómeno severo"
            AlertSeverity.EXTREME -> "Fenómeno extremo"
        }
        override fun from(day: String?, clock: String) = if (day == null) "desde las $clock" else "desde $day a las $clock"
        override fun until(day: String?, clock: String) = if (day == null) "hasta las $clock" else "hasta $day a las $clock"
        override val untilFurtherNotice = "hasta nuevo aviso"
        override val whatToDo = "Qué hacer"
        override val source = "Fuente: Deutscher Wetterdienst (DWD)"
        override fun asOf(clock: String) = "consultado a las $clock"
        override val languageNote: String? = "El DWD publica sus avisos en alemán y en inglés."
        override val read = "Leer el aviso"
        override val close = "Cerrar el aviso"
    }

    private object It : AlertStrings {
        override val official = "Allerta ufficiale"
        override fun level(level: Int, of: Int) = "Livello $level di $of"
        override fun severity(severity: AlertSeverity) = when (severity) {
            AlertSeverity.MINOR -> "Allerta meteo"
            AlertSeverity.MODERATE -> "Fenomeno rilevante"
            AlertSeverity.SEVERE -> "Fenomeno intenso"
            AlertSeverity.EXTREME -> "Fenomeno estremo"
        }
        override fun from(day: String?, clock: String) = if (day == null) "dalle $clock" else "da $day alle $clock"
        override fun until(day: String?, clock: String) = if (day == null) "fino alle $clock" else "fino a $day alle $clock"
        override val untilFurtherNotice = "fino a nuovo avviso"
        override val whatToDo = "Cosa fare"
        override val source = "Fonte: Deutscher Wetterdienst (DWD)"
        override fun asOf(clock: String) = "rilevato alle $clock"
        override val languageNote: String? = "Il DWD pubblica le sue allerte in tedesco e in inglese."
        override val read = "Leggi l'allerta"
        override val close = "Chiudi l'allerta"
    }
}

@Composable
@ReadOnlyComposable
fun alertStrings(): AlertStrings = AlertStrings.of(LocalAppLanguage.current)
