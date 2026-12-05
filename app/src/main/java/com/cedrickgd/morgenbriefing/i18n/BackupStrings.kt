package com.cedrickgd.morgenbriefing.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/**
 * "Sicherung" (Einstellungen → Über & Updates): the card that saves the setup to a file and loads
 * it again, the preview before loading, and every message about how it went.
 */
interface BackupStrings {
    val overline: String
    val title: String

    /** The card's title while a file is written or read. */
    val saving: String
    val reading: String
    val restoring: String

    /** One line under the title: what the file holds and who decides where it goes. */
    val intro: String
    val save: String
    val load: String

    // The preview before loading
    val previewTitle: String

    /** "Gespeichert am 5. Dezember 2026, 14:02 mit Matuta 3.7.0"; [date] or [version] may be missing. */
    fun written(date: String?, version: String?): String
    val home: String
    val topics: String
    val places: String
    val favorites: String
    val mutedWords: String

    /** What loading does to the setup on this phone. */
    val replaces: String

    /** Entries of the file that are invalid and keep their current value. */
    fun invalid(count: Int, names: String): String

    /** The file holds nothing that could be loaded. */
    val nothingToLoad: String
    val replace: String

    // Messages
    fun saved(fileName: String): String
    val saveFailed: String
    val unreadable: String
    val notBackup: String

    /** A backup of a newer layout, written by [version] when the file says. */
    fun newer(version: String?): String
    val restored: String
    fun restoredPartly(count: Int, names: String): String
    val restoreFailed: String
    val favoritesFailed: String

    /** The phone has no system file picker to save to or open from. */
    val noFilePicker: String

    companion object {
        fun of(lang: AppLanguage): BackupStrings = when (lang) {
            AppLanguage.DE -> De
            AppLanguage.EN -> En
            AppLanguage.FR -> Fr
            AppLanguage.ES -> Es
            AppLanguage.IT -> It
        }
    }

    private object De : BackupStrings {
        override val overline = "Sicherung"
        override val title = "Deine Einrichtung als Datei"
        override val saving = "Sicherung wird gespeichert …"
        override val reading = "Datei wird gelesen …"
        override val restoring = "Sicherung wird geladen …"
        override val intro = "Einstellungen, Themen, Orte und Favoriten, etwa für ein neues Handy. Die Datei enthält auch deinen Wohnort. Wo sie liegt, entscheidest du."
        override val save = "Sicherung speichern"
        override val load = "Sicherung laden"
        override val previewTitle = "Diese Sicherung laden?"
        override fun written(date: String?, version: String?) = when {
            date != null && version != null -> "Gespeichert am $date mit Matuta $version"
            date != null -> "Gespeichert am $date"
            version != null -> "Gespeichert mit Matuta $version"
            else -> "Wann die Datei gespeichert wurde, steht nicht darin."
        }
        override val home = "Vor der Tür"
        override val topics = "Gefolgte Themen"
        override val places = "Orte mit lokalen Nachrichten"
        override val favorites = "Favoriten"
        override val mutedWords = "Stummgeschaltete Wörter"
        override val replaces = "Deine jetzige Einrichtung wird dabei ersetzt. Was die Datei nicht enthält, bleibt, wie es ist."
        override fun invalid(count: Int, names: String) =
            if (count == 1) "Ein Eintrag ist ungültig und bleibt, wie er ist: $names" else "$count Einträge sind ungültig und bleiben, wie sie sind: $names"
        override val nothingToLoad = "Die Datei enthält nichts, was sich laden lässt."
        override val replace = "Ersetzen"
        override fun saved(fileName: String) = "Gespeichert: $fileName"
        override val saveFailed = "Die Sicherung ließ sich nicht speichern. Wähl einen anderen Ort."
        override val unreadable = "Die Datei lässt sich nicht lesen."
        override val notBackup = "Das ist keine Sicherung von Matuta."
        override fun newer(version: String?) =
            (if (version != null) "Diese Sicherung stammt aus Matuta $version" else "Diese Sicherung stammt aus einer neueren Version von Matuta") +
                ". Aktualisiere die App, dann lässt sie sich laden."
        override val restored = "Sicherung geladen"
        override fun restoredPartly(count: Int, names: String) = "Sicherung geladen. Nicht übernommen: $names"
        override val restoreFailed = "Die Sicherung ließ sich nicht laden. Deine Einrichtung ist unverändert."
        override val favoritesFailed = "Einstellungen geladen, aber die Favoriten ließen sich nicht speichern."
        override val noFilePicker = "Auf diesem Handy fehlt die Dateiauswahl des Systems."
    }

    private object En : BackupStrings {
        override val overline = "Backup"
        override val title = "Your setup as a file"
        override val saving = "Saving backup …"
        override val reading = "Reading file …"
        override val restoring = "Loading backup …"
        override val intro = "Settings, topics, places and favorites, for a new phone for example. The file also holds your home place. You decide where it goes."
        override val save = "Save backup"
        override val load = "Load backup"
        override val previewTitle = "Load this backup?"
        override fun written(date: String?, version: String?) = when {
            date != null && version != null -> "Saved on $date with Matuta $version"
            date != null -> "Saved on $date"
            version != null -> "Saved with Matuta $version"
            else -> "The file does not say when it was saved."
        }
        override val home = "Outside"
        override val topics = "Followed topics"
        override val places = "Places with local news"
        override val favorites = "Favorites"
        override val mutedWords = "Muted words"
        override val replaces = "This replaces your current setup. Anything the file does not hold stays as it is."
        override fun invalid(count: Int, names: String) =
            if (count == 1) "One entry is invalid and stays as it is: $names" else "$count entries are invalid and stay as they are: $names"
        override val nothingToLoad = "The file holds nothing that can be loaded."
        override val replace = "Replace"
        override fun saved(fileName: String) = "Saved: $fileName"
        override val saveFailed = "The backup could not be saved. Pick another place."
        override val unreadable = "The file cannot be read."
        override val notBackup = "This is not a Matuta backup."
        override fun newer(version: String?) =
            (if (version != null) "This backup comes from Matuta $version" else "This backup comes from a newer version of Matuta") +
                ". Update the app, then it will load."
        override val restored = "Backup loaded"
        override fun restoredPartly(count: Int, names: String) = "Backup loaded. Not taken over: $names"
        override val restoreFailed = "The backup could not be loaded. Your setup is unchanged."
        override val favoritesFailed = "Settings loaded, but the favorites could not be saved."
        override val noFilePicker = "This phone has no system file picker."
    }

    private object Fr : BackupStrings {
        override val overline = "Sauvegarde"
        override val title = "Ta configuration dans un fichier"
        override val saving = "Enregistrement de la sauvegarde …"
        override val reading = "Lecture du fichier …"
        override val restoring = "Chargement de la sauvegarde …"
        override val intro = "Réglages, thèmes, lieux et favoris, par exemple pour un nouveau téléphone. Le fichier contient aussi ton lieu de domicile. C'est toi qui décides où il va."
        override val save = "Enregistrer une sauvegarde"
        override val load = "Charger une sauvegarde"
        override val previewTitle = "Charger cette sauvegarde ?"
        override fun written(date: String?, version: String?) = when {
            date != null && version != null -> "Enregistrée le $date avec Matuta $version"
            date != null -> "Enregistrée le $date"
            version != null -> "Enregistrée avec Matuta $version"
            else -> "Le fichier ne dit pas quand il a été enregistré."
        }
        override val home = "Dehors"
        override val topics = "Thèmes suivis"
        override val places = "Lieux avec actualité locale"
        override val favorites = "Favoris"
        override val mutedWords = "Mots masqués"
        override val replaces = "Ta configuration actuelle sera remplacée. Ce que le fichier ne contient pas reste tel quel."
        override fun invalid(count: Int, names: String) =
            if (count == 1) "Une entrée n'est pas valide et reste telle quelle : $names" else "$count entrées ne sont pas valides et restent telles quelles : $names"
        override val nothingToLoad = "Le fichier ne contient rien à charger."
        override val replace = "Remplacer"
        override fun saved(fileName: String) = "Enregistré : $fileName"
        override val saveFailed = "Impossible d'enregistrer la sauvegarde. Choisis un autre endroit."
        override val unreadable = "Impossible de lire le fichier."
        override val notBackup = "Ce n'est pas une sauvegarde de Matuta."
        override fun newer(version: String?) =
            (if (version != null) "Cette sauvegarde vient de Matuta $version" else "Cette sauvegarde vient d'une version plus récente de Matuta") +
                ". Mets l'appli à jour, et elle se chargera."
        override val restored = "Sauvegarde chargée"
        override fun restoredPartly(count: Int, names: String) = "Sauvegarde chargée. Non repris : $names"
        override val restoreFailed = "Impossible de charger la sauvegarde. Ta configuration n'a pas changé."
        override val favoritesFailed = "Réglages chargés, mais impossible d'enregistrer les favoris."
        override val noFilePicker = "Ce téléphone n'a pas de sélecteur de fichiers système."
    }

    private object Es : BackupStrings {
        override val overline = "Copia de seguridad"
        override val title = "Tu configuración en un archivo"
        override val saving = "Guardando la copia …"
        override val reading = "Leyendo el archivo …"
        override val restoring = "Cargando la copia …"
        override val intro = "Ajustes, temas, lugares y favoritos, por ejemplo para un móvil nuevo. El archivo también incluye tu lugar de casa. Tú decides dónde se guarda."
        override val save = "Guardar copia"
        override val load = "Cargar copia"
        override val previewTitle = "¿Cargar esta copia?"
        override fun written(date: String?, version: String?) = when {
            date != null && version != null -> "Guardada el $date con Matuta $version"
            date != null -> "Guardada el $date"
            version != null -> "Guardada con Matuta $version"
            else -> "El archivo no dice cuándo se guardó."
        }
        override val home = "Afuera"
        override val topics = "Temas que sigues"
        override val places = "Lugares con noticias locales"
        override val favorites = "Favoritos"
        override val mutedWords = "Palabras silenciadas"
        override val replaces = "Esto reemplaza tu configuración actual. Lo que el archivo no incluye se queda como está."
        override fun invalid(count: Int, names: String) =
            if (count == 1) "Una entrada no es válida y se queda como está: $names" else "$count entradas no son válidas y se quedan como están: $names"
        override val nothingToLoad = "El archivo no incluye nada que se pueda cargar."
        override val replace = "Reemplazar"
        override fun saved(fileName: String) = "Guardada: $fileName"
        override val saveFailed = "No se pudo guardar la copia. Elige otro lugar."
        override val unreadable = "No se puede leer el archivo."
        override val notBackup = "Esto no es una copia de Matuta."
        override fun newer(version: String?) =
            (if (version != null) "Esta copia viene de Matuta $version" else "Esta copia viene de una versión más nueva de Matuta") +
                ". Actualiza la app y se podrá cargar."
        override val restored = "Copia cargada"
        override fun restoredPartly(count: Int, names: String) = "Copia cargada. Sin aplicar: $names"
        override val restoreFailed = "No se pudo cargar la copia. Tu configuración no ha cambiado."
        override val favoritesFailed = "Ajustes cargados, pero no se pudieron guardar los favoritos."
        override val noFilePicker = "Este móvil no tiene el selector de archivos del sistema."
    }

    private object It : BackupStrings {
        override val overline = "Backup"
        override val title = "La tua configurazione in un file"
        override val saving = "Salvataggio del backup …"
        override val reading = "Lettura del file …"
        override val restoring = "Caricamento del backup …"
        override val intro = "Impostazioni, argomenti, luoghi e preferiti, per esempio per un nuovo telefono. Il file contiene anche il tuo luogo di casa. Sei tu a decidere dove salvarlo."
        override val save = "Salva backup"
        override val load = "Carica backup"
        override val previewTitle = "Caricare questo backup?"
        override fun written(date: String?, version: String?) = when {
            date != null && version != null -> "Salvato il $date con Matuta $version"
            date != null -> "Salvato il $date"
            version != null -> "Salvato con Matuta $version"
            else -> "Il file non dice quando è stato salvato."
        }
        override val home = "Fuori"
        override val topics = "Argomenti seguiti"
        override val places = "Luoghi con notizie locali"
        override val favorites = "Preferiti"
        override val mutedWords = "Parole silenziate"
        override val replaces = "La configurazione attuale verrà sostituita. Ciò che il file non contiene resta com'è."
        override fun invalid(count: Int, names: String) =
            if (count == 1) "Una voce non è valida e resta com'è: $names" else "$count voci non sono valide e restano come sono: $names"
        override val nothingToLoad = "Il file non contiene nulla da caricare."
        override val replace = "Sostituisci"
        override fun saved(fileName: String) = "Salvato: $fileName"
        override val saveFailed = "Impossibile salvare il backup. Scegli un altro posto."
        override val unreadable = "Impossibile leggere il file."
        override val notBackup = "Questo non è un backup di Matuta."
        override fun newer(version: String?) =
            (if (version != null) "Questo backup viene da Matuta $version" else "Questo backup viene da una versione più recente di Matuta") +
                ". Aggiorna l'app e potrai caricarlo."
        override val restored = "Backup caricato"
        override fun restoredPartly(count: Int, names: String) = "Backup caricato. Non applicato: $names"
        override val restoreFailed = "Impossibile caricare il backup. La tua configurazione non è cambiata."
        override val favoritesFailed = "Impostazioni caricate, ma non è stato possibile salvare i preferiti."
        override val noFilePicker = "Questo telefono non ha il selettore di file di sistema."
    }
}

@Composable
@ReadOnlyComposable
fun backupStrings(): BackupStrings = BackupStrings.of(LocalAppLanguage.current)
