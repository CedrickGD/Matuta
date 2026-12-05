package com.cedrickgd.morgenbriefing.data.backup

import com.cedrickgd.morgenbriefing.data.SettingsRepository
import com.cedrickgd.morgenbriefing.data.local.FavoritesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.OffsetDateTime

/**
 * Einstellungen → Über & Updates → Sicherung: the user's setup as one file and back. In the file:
 * the settings ([SettingsBackup]: places, topics, sources, muted words, look, voice) and the
 * favourites. Not in it: caches (weather, news, articles, covers), the reading history (up to a
 * thousand entries, gone after 60 days anyway), the updater's state and what this phone did
 * (onboarding, the last notification, permission prompts). Nothing secret exists to leave out.
 *
 * Where the file goes is up to the user (the system's file picker); nothing leaves the phone
 * otherwise.
 */
internal class Backups(
    private val settings: SettingsRepository,
    private val favorites: FavoritesStore,
    private val appVersion: String,
    private val clock: () -> OffsetDateTime = { OffsetDateTime.now() },
) {
    /**
     * The whole backup file as text.
     * @throws IOException when the settings cannot be read.
     */
    suspend fun export(): String {
        val prefs = settings.storedPreferences()
        favorites.warm()
        val starred = favorites.state.value.entries
        return withContext(Dispatchers.Default) {
            BackupFormat.encode(SettingsBackup.export(prefs), starred, appVersion, clock())
        }
    }

    /** Reads and checks a backup file's [text]; nothing is written. */
    suspend fun read(text: String): BackupRead = withContext(Dispatchers.Default) { BackupFormat.read(text) }

    /**
     * Loads [plan]: the settings in one atomic write (they apply like a change on the settings
     * page: theme, language, topics, widget, the morning alarm all follow), then the favourites.
     */
    suspend fun apply(plan: BackupPlan): BackupResult {
        if (plan.settings.changes.isNotEmpty()) {
            try {
                settings.editPreferences(plan.settings::writeTo)
            } catch (_: IOException) {
                return BackupResult.SETTINGS_FAILED
            }
        }
        val starred = plan.favorites ?: return BackupResult.DONE
        return try {
            favorites.replaceAll(starred)
            BackupResult.DONE
        } catch (_: IOException) {
            BackupResult.FAVORITES_FAILED
        }
    }
}

/** How loading a backup ended. */
internal enum class BackupResult {
    DONE,

    /** Nothing was written: the setup is as it was. */
    SETTINGS_FAILED,

    /** The settings are loaded; the favourites show, but could not be written to disk. */
    FAVORITES_FAILED,
}
