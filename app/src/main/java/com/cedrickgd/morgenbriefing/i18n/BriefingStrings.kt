package com.cedrickgd.morgenbriefing.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Texts of "Briefing anhören": the button on "Heute", the mini player while the briefing plays,
 * and what the voice itself says (the opening, the weather, the units read out in words).
 */
interface BriefingStrings {
    /** The button on "Heute" while nothing of the briefing is loaded. */
    val play: String
    val pause: String
    val resume: String

    /** Tapped while weather and news are still loading. */
    val stillLoading: String

    /** Tapped with neither weather nor a story to read. */
    val nothingToPlay: String

    /** The mini player's status line (set like its siblings in [ListenStrings]). */
    val statusBriefing: String

    /** "3 VON 8" beside the status. */
    fun position(story: Int, stories: Int): String

    /** "Meldung 3 von 8" for the lock screen and TalkBack. */
    fun storyOf(story: Int, stories: Int): String
    val previous: String
    val next: String

    /** What the players show while the opening and the weather are read. */
    fun weatherTitle(place: String): String

    /** The briefing's name on the lock screen. */
    val name: String

    // ---- What the voice says ----

    /** The one line the briefing opens with. */
    fun opening(weekday: String, day: Int, month: String): String

    /** The temperature at home; [temp] is a formatted temperature ("9°"). No final period. */
    fun now(place: String, temp: String): String

    /** The time window of the day's weather, [place] null when it is the home place. */
    fun window(place: String?, tomorrow: Boolean, startHour: Int, endHour: Int): String

    /** "9 Grad", "minus 3 Grad". */
    fun degrees(value: Int): String
    val kilometresPerHour: String
    val percent: String

    /** [count] as written ("400", "1,5") with the unit in words. */
    fun metres(count: String): String
    fun kilometres(count: String): String

    /** The word between two numbers of a range ("10 bis 18"). */
    val rangeWord: String

    /** "15 heures" where the written texts abbreviate the hour ("15 h"); null where they do not. */
    fun hours(count: Int): String?

    /** A time of day as it is said: "7 Uhr 18" for the written "07:18". */
    fun clock(hour: Int, minute: Int): String

    companion object {
        fun of(lang: AppLanguage): BriefingStrings = when (lang) {
            AppLanguage.DE -> De
            AppLanguage.EN -> En
            AppLanguage.FR -> Fr
            AppLanguage.ES -> Es
            AppLanguage.IT -> It
        }
    }

    private object De : BriefingStrings {
        override val play = "Briefing anhören"
        override val pause = "Briefing pausieren"
        override val resume = "Briefing fortsetzen"
        override val stillLoading = "Wetter und Nachrichten laden noch."
        override val nothingToPlay = "Gerade gibt es weder Wetter noch Nachrichten zum Vorlesen."
        override val statusBriefing = "BRIEFING"
        override fun position(story: Int, stories: Int) = "$story VON $stories"
        override fun storyOf(story: Int, stories: Int) = "Meldung $story von $stories"
        override val previous = "Vorherige Meldung"
        override val next = "Nächste Meldung"
        override fun weatherTitle(place: String) = "Wetter in $place"
        override val name = "Briefing"

        override fun opening(weekday: String, day: Int, month: String) = "Dein Briefing für $weekday, den $day. $month."
        override fun now(place: String, temp: String) = "In $place sind es $temp"
        override fun window(place: String?, tomorrow: Boolean, startHour: Int, endHour: Int): String {
            val hours = "zwischen $startHour und $endHour Uhr"
            return when {
                place == null -> "${if (tomorrow) "Morgen" else "Heute"} $hours"
                tomorrow -> "In $place morgen $hours"
                else -> "In $place $hours"
            }
        }
        override fun degrees(value: Int) = if (value < 0) "minus ${-value} Grad" else "$value Grad"
        override val kilometresPerHour = "Kilometer pro Stunde"
        override val percent = "Prozent"
        override fun metres(count: String) = "$count Meter"
        override fun kilometres(count: String) = "$count Kilometer"
        override val rangeWord = "bis"
        override fun hours(count: Int): String? = null
        override fun clock(hour: Int, minute: Int) = if (minute == 0) "$hour Uhr" else "$hour Uhr $minute"
    }

    private object En : BriefingStrings {
        override val play = "Play briefing"
        override val pause = "Pause briefing"
        override val resume = "Resume briefing"
        override val stillLoading = "Weather and news are still loading."
        override val nothingToPlay = "No weather and no stories to read right now."
        override val statusBriefing = "BRIEFING"
        override fun position(story: Int, stories: Int) = "$story OF $stories"
        override fun storyOf(story: Int, stories: Int) = "Story $story of $stories"
        override val previous = "Previous story"
        override val next = "Next story"
        override fun weatherTitle(place: String) = "Weather in $place"
        override val name = "Briefing"

        override fun opening(weekday: String, day: Int, month: String) = "Your briefing for $weekday, $month $day."
        override fun now(place: String, temp: String) = "It is $temp in $place"
        override fun window(place: String?, tomorrow: Boolean, startHour: Int, endHour: Int): String {
            val format = FormatStrings.of(AppLanguage.EN)
            val hours = "between ${format.hour(startHour)} and ${format.hour(endHour)}"
            return when {
                place == null -> "${if (tomorrow) "Tomorrow" else "Today"} $hours"
                tomorrow -> "In $place tomorrow $hours"
                else -> "In $place $hours"
            }
        }
        override fun degrees(value: Int): String {
            val unit = if (value == 1 || value == -1) "degree" else "degrees"
            return if (value < 0) "minus ${-value} $unit" else "$value $unit"
        }
        override val kilometresPerHour = "kilometres per hour"
        override val percent = "percent"
        override fun metres(count: String) = if (count == "1") "1 metre" else "$count metres"
        override fun kilometres(count: String) = if (count == "1") "1 kilometre" else "$count kilometres"
        override val rangeWord = "to"
        override fun hours(count: Int): String? = null
        override fun clock(hour: Int, minute: Int) = if (minute == 0) "$hour o'clock" else "$hour:${minute.toString().padStart(2, '0')}"
    }

    private object Fr : BriefingStrings {
        override val play = "Écouter le briefing"
        override val pause = "Mettre le briefing en pause"
        override val resume = "Reprendre le briefing"
        override val stillLoading = "La météo et les infos chargent encore."
        override val nothingToPlay = "Ni météo ni infos à lire pour le moment."
        override val statusBriefing = "BRIEFING"
        override fun position(story: Int, stories: Int) = "$story SUR $stories"
        override fun storyOf(story: Int, stories: Int) = "Info $story sur $stories"
        override val previous = "Info précédente"
        override val next = "Info suivante"
        override fun weatherTitle(place: String) = "Météo à $place"
        override val name = "Briefing"

        override fun opening(weekday: String, day: Int, month: String) =
            "Ton briefing du $weekday ${if (day == 1) "1er" else "$day"} $month."
        override fun now(place: String, temp: String) = "Il fait $temp à $place"
        override fun window(place: String?, tomorrow: Boolean, startHour: Int, endHour: Int): String {
            val hours = "entre ${hourName(startHour)} et ${hourName(endHour)}"
            return when {
                place == null -> "${if (tomorrow) "Demain" else "Aujourd'hui"} $hours"
                tomorrow -> "À $place demain $hours"
                else -> "À $place $hours"
            }
        }
        private fun hourName(hour: Int) = when (val h = Math.floorMod(hour, 24)) {
            0 -> "minuit"
            12 -> "midi"
            else -> hours(h)
        }
        override fun degrees(value: Int): String {
            val unit = if (value in -1..1) "degré" else "degrés"
            return if (value < 0) "moins ${-value} $unit" else "$value $unit"
        }
        override val kilometresPerHour = "kilomètres à l'heure"
        override val percent = "pour cent"
        override fun metres(count: String) = if (count == "1") "1 mètre" else "$count mètres"
        override fun kilometres(count: String) = if (count == "1") "1 kilomètre" else "$count kilomètres"
        override val rangeWord = "à"
        override fun hours(count: Int) = if (count == 1) "1 heure" else "$count heures"
        override fun clock(hour: Int, minute: Int) = if (minute == 0) hours(hour) else "${hours(hour)} $minute"
    }

    private object Es : BriefingStrings {
        override val play = "Escuchar el briefing"
        override val pause = "Pausar el briefing"
        override val resume = "Seguir con el briefing"
        override val stillLoading = "El tiempo y las noticias aún se están cargando."
        override val nothingToPlay = "Ahora no hay previsión del tiempo ni noticias para leer."
        override val statusBriefing = "BRIEFING"
        override fun position(story: Int, stories: Int) = "$story DE $stories"
        override fun storyOf(story: Int, stories: Int) = "Noticia $story de $stories"
        override val previous = "Noticia anterior"
        override val next = "Noticia siguiente"
        override fun weatherTitle(place: String) = "El tiempo en $place"
        override val name = "Briefing"

        override fun opening(weekday: String, day: Int, month: String) = "Tu briefing del $weekday $day de $month."
        override fun now(place: String, temp: String) = "Hay $temp en $place"
        override fun window(place: String?, tomorrow: Boolean, startHour: Int, endHour: Int): String {
            val hours = "entre las $startHour y las ${hours(endHour)}"
            return when {
                place == null -> "${if (tomorrow) "Mañana" else "Hoy"} $hours"
                tomorrow -> "En $place mañana $hours"
                else -> "En $place $hours"
            }
        }
        override fun degrees(value: Int): String {
            val unit = if (value == 1 || value == -1) "grado" else "grados"
            return if (value < 0) "${-value} $unit bajo cero" else "$value $unit"
        }
        override val kilometresPerHour = "kilómetros por hora"
        override val percent = "por ciento"
        override fun metres(count: String) = if (count == "1") "1 metro" else "$count metros"
        override fun kilometres(count: String) = if (count == "1") "1 kilómetro" else "$count kilómetros"
        override val rangeWord = "a"
        override fun hours(count: Int) = if (count == 1) "1 hora" else "$count horas"
        override fun clock(hour: Int, minute: Int) = if (minute == 0) "$hour" else "$hour y $minute"
    }

    private object It : BriefingStrings {
        override val play = "Ascolta il briefing"
        override val pause = "Metti in pausa il briefing"
        override val resume = "Riprendi il briefing"
        override val stillLoading = "Meteo e notizie si stanno ancora caricando."
        override val nothingToPlay = "Al momento non ci sono né meteo né notizie da leggere."
        override val statusBriefing = "BRIEFING"
        override fun position(story: Int, stories: Int) = "$story DI $stories"
        override fun storyOf(story: Int, stories: Int) = "Notizia $story di $stories"
        override val previous = "Notizia precedente"
        override val next = "Notizia successiva"
        override fun weatherTitle(place: String) = "Meteo a $place"
        override val name = "Briefing"

        override fun opening(weekday: String, day: Int, month: String) =
            "Il tuo briefing di $weekday ${if (day == 1) "1º" else "$day"} $month."
        override fun now(place: String, temp: String) = "A $place la temperatura è di $temp"
        override fun window(place: String?, tomorrow: Boolean, startHour: Int, endHour: Int): String {
            val hours = "tra ${hourName(startHour)} e ${hourName(endHour)}"
            return when {
                place == null -> "${if (tomorrow) "Domani" else "Oggi"} $hours"
                tomorrow -> "A $place domani $hours"
                else -> "A $place $hours"
            }
        }
        private fun hourName(hour: Int) = when (val h = Math.floorMod(hour, 24)) {
            0 -> "mezzanotte"
            1 -> "l'una"
            12 -> "mezzogiorno"
            else -> "le $h"
        }
        override fun degrees(value: Int): String {
            val unit = if (value == 1 || value == -1) "grado" else "gradi"
            return if (value < 0) "meno ${-value} $unit" else "$value $unit"
        }
        override val kilometresPerHour = "chilometri orari"
        override val percent = "per cento"
        override fun metres(count: String) = if (count == "1") "1 metro" else "$count metri"
        override fun kilometres(count: String) = if (count == "1") "1 chilometro" else "$count chilometri"
        override val rangeWord = "a"
        override fun hours(count: Int): String? = null
        override fun clock(hour: Int, minute: Int) = if (minute == 0) "$hour" else "$hour e $minute"
    }
}

@Composable
@ReadOnlyComposable
fun briefingStrings(): BriefingStrings = BriefingStrings.of(LocalAppLanguage.current)
