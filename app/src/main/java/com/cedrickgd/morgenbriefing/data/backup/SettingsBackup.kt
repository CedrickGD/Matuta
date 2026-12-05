package com.cedrickgd.morgenbriefing.data.backup

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.cedrickgd.morgenbriefing.data.AppJson
import com.cedrickgd.morgenbriefing.data.SettingsOps
import com.cedrickgd.morgenbriefing.data.SettingsRepository.Keys
import com.cedrickgd.morgenbriefing.data.model.AccentId
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.EffectsMode
import com.cedrickgd.morgenbriefing.data.model.FeedSource
import com.cedrickgd.morgenbriefing.data.model.ListenSettings
import com.cedrickgd.morgenbriefing.data.model.NewsAge
import com.cedrickgd.morgenbriefing.data.model.NewsEdition
import com.cedrickgd.morgenbriefing.data.model.Place
import com.cedrickgd.morgenbriefing.data.model.PrefetchMode
import com.cedrickgd.morgenbriefing.data.model.ReaderFont
import com.cedrickgd.morgenbriefing.data.model.ReaderSettings
import com.cedrickgd.morgenbriefing.data.model.ReaderSpacing
import com.cedrickgd.morgenbriefing.data.model.ThemeMode
import com.cedrickgd.morgenbriefing.data.model.Topic
import com.cedrickgd.morgenbriefing.data.model.VoicePreference
import com.cedrickgd.morgenbriefing.data.model.WeatherCard
import com.cedrickgd.morgenbriefing.data.news.MutedWords
import com.cedrickgd.morgenbriefing.data.news.Regions
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.abs

/**
 * The settings in the backup file: every key of the "settings" store ([Keys]) goes into the file
 * under its stored name, or stays out on purpose ([EXCLUDED]). A unit test fails for a key that
 * does neither, so a setting added later is never forgotten without a word.
 *
 * In the file a value is plain JSON a person can read: a switch is `true`, a time is `6`, a place
 * is an object, a list is an array. `null` means "not stored here" (the app's default applies);
 * loading it removes the key, so the default applies after loading too.
 *
 * Loading checks every key on its own ([read]): a value of the wrong type or out of range is
 * rejected and named, and that key keeps its current value, while the rest loads. A key the file
 * lacks keeps its current value too; a key this version does not know is ignored.
 */
internal object SettingsBackup {

    /** In the order the file lists them: look, briefing, places, news, feed, listening, reader. */
    val FIELDS: List<BackupField<*>> = listOf(
        Choice(Keys.THEME_MODE, ThemeMode.entries.names()),
        Choice(Keys.ACCENT, AccentId.entries.names()),
        Choice(Keys.EFFECTS, EffectsMode.entries.names()),
        Text(Keys.UI_LANGUAGE) { AppLanguage.fromCode(it)?.code },

        Flag(Keys.NOTIFICATIONS_ENABLED),
        Whole(Keys.NOTIFY_HOUR, 0..23),
        Whole(Keys.NOTIFY_MINUTE, 0..59),

        JsonText(Keys.HOME_PLACE, Place.serializer(), ::validPlace),
        JsonText(Keys.DAY_PLACE, Place.serializer(), ::validPlace),
        Whole(Keys.DAY_START_HOUR, 0..23),
        Whole(Keys.DAY_END_HOUR, 0..23),
        IdList(Keys.WEATHER_CARDS) { name -> WeatherCard.entries.any { it.name == name } },
        Flag(Keys.OFFICIAL_WARNINGS),

        Text(Keys.NEWS_EDITION) { NewsEdition.fromKey(it)?.key },
        Text(Keys.REGION) { key -> key.takeIf { Regions.ALL.any { it.key == key } } },
        Flag(Keys.REGION_CHOSEN),
        JsonText(Keys.FOLLOWED, ListSerializer(String.serializer())) { ids -> ids.size <= MAX_IDS && ids.all { it.isNotBlank() } },
        JsonText(Keys.CUSTOM_TOPICS, ListSerializer(Topic.serializer())) { topics ->
            topics.all { it.id.isNotBlank() && it.title.isNotBlank() } && topics.distinctBy { it.id }.size == topics.size
        },
        JsonText(Keys.LOCAL_PLACES, ListSerializer(Place.serializer())) { places -> places.size <= MAX_IDS && places.all(::validPlace) },
        JsonText(Keys.CUSTOM_FEEDS, ListSerializer(FeedSource.serializer())) { feeds ->
            feeds.all { it.id.isNotBlank() && it.topicId.isNotBlank() && webAddress(it.url) }
        },
        IdList(Keys.DISABLED_FEEDS),
        IdList(Keys.TOPIC_ORDER),
        IdList(Keys.HIDDEN_TOPICS),
        Flag(Keys.INTERNATIONAL_SOURCES),
        Flag(Keys.ENGLISH_SOURCES),

        Whole(Keys.SECTION_SIZE, AppSettings.MIN_SECTION_SIZE..AppSettings.MAX_SECTION_SIZE),
        Choice(Keys.NEWS_AGE, NewsAge.entries.names()),
        Flag(Keys.SHOW_IMAGES),
        Flag(Keys.HIDE_READ),
        Flag(Keys.HIDE_LONG),
        // Strict: a list the settings page could not have made is refused whole, not trimmed.
        JsonText(Keys.MUTED_WORDS, ListSerializer(String.serializer())) { words -> MutedWords.sanitize(words) == words },
        Flag(Keys.READ_IN_APP),
        Flag(Keys.READABLE_ONLY),
        Choice(Keys.PREFETCH, PrefetchMode.entries.names()),
        JsonText(Keys.RECENT_SEARCHES, ListSerializer(String.serializer())) { queries ->
            queries.size <= SettingsOps.MAX_RECENT_SEARCHES && queries.all { it.isNotBlank() }
        },

        Text(Keys.LISTEN_ENGINE) { name -> name.trim().takeIf { ENGINE.matches(it) } },
        JsonText(Keys.LISTEN_VOICES, MapSerializer(String.serializer(), String.serializer())) { voices ->
            voices.all { (language, voice) -> ListenSettings.cleanLanguage(language) == language && voice.isNotBlank() }
        },
        Choice(Keys.LISTEN_VOICE_PREFERENCE, VoicePreference.entries.names()),
        Step(Keys.LISTEN_RATE, ListenSettings.RATES),
        Step(Keys.LISTEN_PITCH, ListenSettings.PITCHES),
        Text(Keys.LISTEN_LANGUAGE) { code -> ListenSettings.cleanLanguage(code)?.takeIf { it == code } },
        Flag(Keys.LISTEN_OFFLINE_ONLY),

        Step(Keys.READER_TEXT_SCALE, ReaderSettings.SCALES),
        Choice(Keys.READER_FONT, ReaderFont.entries.names()),
        Choice(Keys.READER_SPACING, ReaderSpacing.entries.names()),
    )

    /**
     * Keys of the store that stay out of the file: what this phone did, not what the user chose.
     * - `onboarding_done`: the first start happened on this phone (the backup is loaded after it).
     * - `last_notified_date`: the day of the last morning notification, so none comes twice.
     * - `today_weather_expanded`: whether the weather card on "Heute" was left open.
     */
    val EXCLUDED: Set<String> = setOf(Keys.ONBOARDING_DONE.name, Keys.LAST_NOTIFIED_DATE.name, Keys.WEATHER_EXPANDED.name)

    /** Every setting as the file holds it, in the order of [FIELDS]. */
    fun export(prefs: Preferences): JsonObject = buildJsonObject {
        for (field in FIELDS) put(field.name, field.exportFrom(prefs))
    }

    /** The checked changes of the file's "settings" object; nothing is written yet. */
    fun read(settings: JsonObject): SettingsChanges {
        val byName = FIELDS.associateBy { it.name }
        val changes = ArrayList<SettingChange>()
        val accepted = LinkedHashMap<String, JsonElement>()
        val rejected = ArrayList<String>()
        val ignored = ArrayList<String>()
        for ((name, element) in settings) {
            val field = byName[name]
            if (field == null) {
                ignored += name
                continue
            }
            val change = field.change(element)
            if (change == null) {
                rejected += name
            } else {
                changes += change
                accepted[name] = element
            }
        }
        return SettingsChanges(changes, accepted, rejected, ignored)
    }

    private fun validPlace(place: Place): Boolean =
        place.name.isNotBlank() && place.lat in -90.0..90.0 && place.lon in -180.0..180.0

    private fun webAddress(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")

    private fun <E : Enum<E>> List<E>.names(): Set<String> = mapTo(LinkedHashSet()) { it.name }

    /** At most this many followed topics or places: more than any phone holds, less than a broken file can. */
    private const val MAX_IDS = 500

    /** A package name ("com.samsung.SMT"). */
    private val ENGINE = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
}

/** One checked setting of a backup, ready to be written. */
internal class SettingChange(val name: String, val write: (MutablePreferences) -> Unit)

/**
 * The settings of a backup file after the check, before anything is written.
 *
 * @property accepted the file's values that passed, by key (the preview counts from them).
 * @property rejected keys whose value is invalid; they keep their current value.
 * @property ignored keys this version does not take: unknown ones and those that stay out.
 */
internal class SettingsChanges(
    val changes: List<SettingChange>,
    val accepted: Map<String, JsonElement>,
    val rejected: List<String>,
    val ignored: List<String>,
) {
    fun writeTo(prefs: MutablePreferences) = changes.forEach { it.write(prefs) }

    companion object {
        val NONE = SettingsChanges(emptyList(), emptyMap(), emptyList(), emptyList())
    }
}

/**
 * How one stored setting travels in the backup file: under its stored key's name, as a value a
 * person can read ([export]), and back after a check of type and range ([import]).
 */
internal sealed class BackupField<T : Any>(val key: Preferences.Key<T>) {
    val name: String get() = key.name

    /** The stored [value] as the file holds it; null when the stored value is unreadable. */
    protected abstract fun export(value: T): JsonElement?

    /** [element] as it is stored, or null when it is not a valid value of this setting. */
    protected abstract fun import(element: JsonElement): T?

    /** The file's value of this setting; JSON null when nothing (readable) is stored. */
    fun exportFrom(prefs: Preferences): JsonElement = prefs[key]?.let(::export) ?: JsonNull

    /** What loading [element] does, or null when it is invalid. JSON null: back to the default. */
    fun change(element: JsonElement): SettingChange? {
        if (element is JsonNull) return SettingChange(name) { it.remove(key) }
        val value = import(element) ?: return null
        return SettingChange(name) { it[key] = value }
    }

    protected fun JsonElement.bare(): JsonPrimitive? = (this as? JsonPrimitive)?.takeUnless { it.isString }

    protected fun JsonElement.string(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
}

/** A switch: `true` or `false`. */
internal class Flag(key: Preferences.Key<Boolean>) : BackupField<Boolean>(key) {
    override fun export(value: Boolean): JsonElement = JsonPrimitive(value)
    override fun import(element: JsonElement): Boolean? = element.bare()?.booleanOrNull
}

/** A whole number in [range] (an hour, a minute, a count). */
internal class Whole(key: Preferences.Key<Int>, private val range: IntRange) : BackupField<Int>(key) {
    override fun export(value: Int): JsonElement = JsonPrimitive(value)
    override fun import(element: JsonElement): Int? = element.bare()?.intOrNull?.takeIf { it in range }
}

/** One of the [steps] a slider offers (speed, pitch, text size). */
internal class Step(key: Preferences.Key<Float>, private val steps: List<Float>) : BackupField<Float>(key) {
    override fun export(value: Float): JsonElement = JsonPrimitive(value)
    override fun import(element: JsonElement): Float? {
        val value = element.bare()?.floatOrNull ?: return null
        return steps.firstOrNull { abs(it - value) < STEP_TOLERANCE }
    }

    private companion object {
        const val STEP_TOLERANCE = 0.001f
    }
}

/** An enum stored by its name. */
internal class Choice(key: Preferences.Key<String>, private val names: Set<String>) : BackupField<String>(key) {
    override fun export(value: String): JsonElement = JsonPrimitive(value)
    override fun import(element: JsonElement): String? = element.string()?.takeIf { it in names }
}

/** A string that [clean] accepts (and returns as it is stored), or rejects with null. */
internal class Text(key: Preferences.Key<String>, private val clean: (String) -> String?) : BackupField<String>(key) {
    override fun export(value: String): JsonElement = JsonPrimitive(value)
    override fun import(element: JsonElement): String? = element.string()?.let(clean)
}

/** Ids stored comma-separated; an array of strings in the file. [allowed] checks each one. */
internal class IdList(key: Preferences.Key<String>, private val allowed: (String) -> Boolean = { true }) : BackupField<String>(key) {
    override fun export(value: String): JsonElement =
        JsonArray(value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map(::JsonPrimitive))

    override fun import(element: JsonElement): String? {
        val array = element as? JsonArray ?: return null
        val ids = array.map { it.string()?.trim() ?: return null }
        if (ids.any { it.isEmpty() || ',' in it || !allowed(it) }) return null
        return ids.distinct().joinToString(",")
    }
}

/** A value stored as JSON text (places, topics, lists): the JSON itself in the file. [valid] checks the decoded value. */
internal class JsonText<V>(
    key: Preferences.Key<String>,
    private val serializer: KSerializer<V>,
    private val valid: (V) -> Boolean,
) : BackupField<String>(key) {
    override fun export(value: String): JsonElement? =
        try {
            AppJson.parseToJsonElement(value)
        } catch (_: IllegalArgumentException) {
            null
        }

    override fun import(element: JsonElement): String? {
        val decoded = try {
            AppJson.decodeFromJsonElement(serializer, element)
        } catch (_: IllegalArgumentException) {
            // SerializationException is one too: wrong shape, missing field, wrong type.
            return null
        }
        if (!valid(decoded)) return null
        return AppJson.encodeToString(serializer, decoded)
    }
}
