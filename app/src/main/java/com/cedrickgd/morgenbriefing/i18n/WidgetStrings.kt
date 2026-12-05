package com.cedrickgd.morgenbriefing.i18n

/**
 * The home-screen widget's own words (`widget/`). The widget is drawn by the launcher, so its
 * texts are set from here in the interface language; only its name and description in the widget
 * picker are Android resources (`strings.xml` in `res/values` and its language folders), which follow the phone's language.
 */
interface WidgetStrings {
    /** Before the app loaded anything: the widget's only content. */
    val emptyTitle: String
    val emptyText: String

    /** In place of the weather while there are stories but no weather yet. */
    val noWeather: String

    /** In place of a weather too old to pass for today's. */
    val weatherOutdated: String

    companion object {
        fun of(lang: AppLanguage): WidgetStrings = when (lang) {
            AppLanguage.DE -> De
            AppLanguage.EN -> En
            AppLanguage.FR -> Fr
            AppLanguage.ES -> Es
            AppLanguage.IT -> It
        }
    }

    private object De : WidgetStrings {
        override val emptyTitle = "Noch nichts da"
        override val emptyText = "Öffne Matuta einmal. Danach stehen hier das Wetter und deine Meldungen."
        override val noWeather = "Noch kein Wetter geladen"
        override val weatherOutdated = "Wetter nicht mehr aktuell"
    }

    private object En : WidgetStrings {
        override val emptyTitle = "Nothing here yet"
        override val emptyText = "Open Matuta once. After that, the weather and your stories show up here."
        override val noWeather = "No weather loaded yet"
        override val weatherOutdated = "Weather is out of date"
    }

    private object Fr : WidgetStrings {
        override val emptyTitle = "Rien pour l'instant"
        override val emptyText = "Ouvre Matuta une fois. Ensuite, la météo et tes articles s'affichent ici."
        override val noWeather = "Pas encore de météo"
        override val weatherOutdated = "La météo n'est plus à jour"
    }

    private object Es : WidgetStrings {
        override val emptyTitle = "Todavía nada"
        override val emptyText = "Abre Matuta una vez. Después verás aquí el tiempo y tus noticias."
        override val noWeather = "El tiempo aún no se ha cargado"
        override val weatherOutdated = "El tiempo ya no está al día"
    }

    private object It : WidgetStrings {
        override val emptyTitle = "Ancora niente"
        override val emptyText = "Apri Matuta una volta. Poi qui trovi il meteo e le tue notizie."
        override val noWeather = "Meteo non ancora caricato"
        override val weatherOutdated = "Il meteo non è più aggiornato"
    }
}
