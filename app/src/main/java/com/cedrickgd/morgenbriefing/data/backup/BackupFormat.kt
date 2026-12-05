package com.cedrickgd.morgenbriefing.data.backup

import com.cedrickgd.morgenbriefing.data.AppJson
import com.cedrickgd.morgenbriefing.data.SettingsRepository.Keys
import com.cedrickgd.morgenbriefing.data.local.HistoryEntry
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * The backup file ("matuta-backup-2026-12-05.json"): one JSON object a person can read.
 *
 * ```
 * {
 *   "format": "matuta-backup",          the marker: anything else is not a Matuta backup
 *   "schema": 1,                         the layout of this file (see SCHEMA)
 *   "appVersion": "3.7.0",               the app that wrote it
 *   "exportedAt": "2026-12-05T14:02:11+01:00",
 *   "settings": { "theme_mode": "DARK", "notify_hour": 6, "muted_words": ["Tatort"], ... },
 *   "favorites": [ { "key": "...", "title": "...", "url": "https://...", "starredAt": 1764... }, ... ]
 * }
 * ```
 *
 * Settings are written by key name ([SettingsBackup]); the order of keys means nothing. Reading
 * refuses a file without the marker or from a newer [SCHEMA], and checks everything else entry by
 * entry ([BackupPlan.rejected]).
 */
internal object BackupFormat {
    const val MARKER = "matuta-backup"

    /**
     * The layout this version writes and the newest it reads. New settings keys do not change it
     * (an older app ignores keys it does not know); it goes up only when a newer app could not be
     * read correctly by an older one, which then refuses the file instead of half-loading it.
     */
    const val SCHEMA = 1

    /** Bigger than any real backup by far: favourites are never pruned, but a thousand fit in 1 MB. */
    const val MAX_BYTES = 8 * 1024 * 1024

    const val MIME_TYPE = "application/json"

    private val Pretty = Json(from = AppJson) { prettyPrint = true }
    private val FAVORITES = ListSerializer(HistoryEntry.serializer())

    /** The suggested file name for a backup made on [date]. */
    fun fileName(date: LocalDate): String = "matuta-backup-$date.json"

    fun encode(settings: JsonObject, favorites: List<HistoryEntry>, appVersion: String, exportedAt: OffsetDateTime): String {
        val root = buildJsonObject {
            put("format", MARKER)
            put("schema", SCHEMA)
            put("appVersion", appVersion)
            put("exportedAt", exportedAt.truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            put("settings", settings)
            put("favorites", AppJson.encodeToJsonElement(FAVORITES, favorites))
        }
        return Pretty.encodeToString(JsonElement.serializer(), root) + "\n"
    }

    /** Reads and checks [text]; nothing is written. */
    fun read(text: String): BackupRead {
        val parsed = try {
            AppJson.parseToJsonElement(text.removePrefix(BYTE_ORDER_MARK))
        } catch (_: IllegalArgumentException) {
            return BackupRead.NotBackup
        }
        val root = parsed as? JsonObject ?: return BackupRead.NotBackup
        if (root.string("format") != MARKER) return BackupRead.NotBackup
        val schema = (root["schema"] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull ?: return BackupRead.NotBackup
        val appVersion = root.string("appVersion")?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_VERSION_LENGTH }
        if (schema < 1) return BackupRead.NotBackup
        if (schema > SCHEMA) return BackupRead.Newer(appVersion)

        val rejected = ArrayList<String>()
        val settings = when (val element = root["settings"]) {
            null -> SettingsChanges.NONE
            is JsonObject -> SettingsBackup.read(element)
            else -> SettingsChanges.NONE.also { rejected += "settings" }
        }
        rejected += settings.rejected
        val favorites = when (val element = root["favorites"]) {
            null -> null
            is JsonArray -> favorites(element, rejected)
            else -> null.also { rejected += "favorites" }
        }
        val exportedAt = root.string("exportedAt")?.let {
            try {
                OffsetDateTime.parse(it)
            } catch (_: DateTimeParseException) {
                null
            }
        }
        return BackupRead.Ready(BackupPlan(appVersion, exportedAt, settings, favorites, rejected))
    }

    /** The valid favourites of [array], each story once; invalid entries are named in [rejected] as `favorites[3]`. */
    private fun favorites(array: JsonArray, rejected: MutableList<String>): List<HistoryEntry> {
        val kept = LinkedHashMap<String, HistoryEntry>()
        array.forEachIndexed { index, element ->
            val entry = try {
                AppJson.decodeFromJsonElement(HistoryEntry.serializer(), element)
            } catch (_: IllegalArgumentException) {
                null
            }
            val valid = entry?.takeIf {
                it.key.isNotBlank() && it.key !in kept && webAddress(it.url) && (it.starredAt ?: 0L) > 0L
            }
            // A favourite is only a favourite: what the reading history knows stays on this phone.
            if (valid == null) rejected += "favorites[$index]" else kept[valid.key] = valid.copy(readAt = null, hiddenAt = null)
        }
        return kept.values.toList()
    }

    private fun webAddress(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** U+FEFF, which some editors put before the text. */
    private val BYTE_ORDER_MARK = Char(0xFEFF).toString()
    private const val MAX_VERSION_LENGTH = 40
}

/** What reading a backup file found. */
internal sealed interface BackupRead {
    /** A Matuta backup this version can load: [plan] says what, nothing is written yet. */
    data class Ready(val plan: BackupPlan) : BackupRead

    /** Not JSON, or JSON without the marker: not a Matuta backup. */
    data object NotBackup : BackupRead

    /** A backup of a newer layout ([BackupFormat.SCHEMA]), written by [appVersion] when it says. */
    data class Newer(val appVersion: String?) : BackupRead
}

/**
 * A checked backup, ready to load. Keys the file lacks are not in it and keep their values.
 *
 * @property favorites the starred stories, or null when the file has none to load (then the
 *   favourites stay as they are); an empty list removes every star.
 * @property rejected what is invalid and keeps its current value: settings keys by name,
 *   favourites as `favorites[3]`.
 */
internal class BackupPlan(
    val appVersion: String?,
    val exportedAt: OffsetDateTime?,
    val settings: SettingsChanges,
    val favorites: List<HistoryEntry>?,
    val rejected: List<String>,
) {
    /** Nothing in the file would change anything. */
    val isEmpty: Boolean get() = settings.changes.isEmpty() && favorites == null

    /** The name of the home place, when the file sets one. */
    val home: String? get() = (settings.accepted[Keys.HOME_PLACE.name] as? JsonObject)?.let { (it["name"] as? JsonPrimitive)?.content }

    /** How many topics the file follows, when it sets them. */
    val topics: Int? get() = count(Keys.FOLLOWED.name)

    /** How many places with local news the file has, when it sets them. */
    val places: Int? get() = count(Keys.LOCAL_PLACES.name)

    val mutedWords: Int? get() = count(Keys.MUTED_WORDS.name)

    val favoriteCount: Int? get() = favorites?.size

    /**
     * The interface language after loading, when the file sets one (null in the file: the
     * phone's language); null when the file leaves it as it is.
     */
    val language: AppLanguage? get() = when (val value = settings.accepted[Keys.UI_LANGUAGE.name]) {
        null -> null
        JsonNull -> AppLanguage.system()
        else -> AppLanguage.fromCode((value as? JsonPrimitive)?.content)
    }

    private fun count(key: String): Int? = (settings.accepted[key] as? JsonArray)?.size
}
