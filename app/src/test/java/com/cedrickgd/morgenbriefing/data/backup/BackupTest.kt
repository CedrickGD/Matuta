package com.cedrickgd.morgenbriefing.data.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.cedrickgd.morgenbriefing.data.AppJson
import com.cedrickgd.morgenbriefing.data.SettingsRepository
import com.cedrickgd.morgenbriefing.data.local.FavoritesStore
import com.cedrickgd.morgenbriefing.data.model.AccentId
import com.cedrickgd.morgenbriefing.data.model.AppSettings
import com.cedrickgd.morgenbriefing.data.model.ArticleImage
import com.cedrickgd.morgenbriefing.data.model.EffectsMode
import com.cedrickgd.morgenbriefing.data.model.FeedSource
import com.cedrickgd.morgenbriefing.data.model.ListenSettings
import com.cedrickgd.morgenbriefing.data.model.NewsAge
import com.cedrickgd.morgenbriefing.data.model.NewsEdition
import com.cedrickgd.morgenbriefing.data.model.NewsItem
import com.cedrickgd.morgenbriefing.data.model.Place
import com.cedrickgd.morgenbriefing.data.model.PrefetchMode
import com.cedrickgd.morgenbriefing.data.model.ReaderFont
import com.cedrickgd.morgenbriefing.data.model.ReaderSettings
import com.cedrickgd.morgenbriefing.data.model.ReaderSpacing
import com.cedrickgd.morgenbriefing.data.model.ThemeMode
import com.cedrickgd.morgenbriefing.data.model.Topic
import com.cedrickgd.morgenbriefing.data.model.Topics
import com.cedrickgd.morgenbriefing.data.model.VoicePreference
import com.cedrickgd.morgenbriefing.data.model.WeatherCard
import com.cedrickgd.morgenbriefing.data.news.Regions
import com.cedrickgd.morgenbriefing.data.news.Taxonomy
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** The backup file: what goes in, what stays out, and how loading checks it key by key. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackupTest {

    /** A preferences DataStore in memory, with DataStore's semantics (atomic, serialized updates). */
    private class MemoryStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)
        private val lock = Mutex()
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            lock.withLock { transform(state.value).also { state.value = it } }
    }

    private lateinit var dir: File
    private var clock = 1_800_000_000_000L
    private val exportedAt = OffsetDateTime.of(2026, 12, 5, 14, 2, 11, 0, ZoneOffset.ofHours(1))

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("backup").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun TestScope.favorites(name: String) = FavoritesStore(File(dir, name), AppJson, backgroundScope, clock = { clock })

    private fun item(id: String) = NewsItem(
        id = id, headline = "Bundestag beschließt neues Gesetz zur Rente $id", url = "https://www.tagesschau.de/inland/$id.html",
        source = "tagesschau", sourceId = "src", topicId = "politik", publishedAt = "2026-12-01T08:00:00+01:00",
        publisherDomain = "tagesschau.de", image = ArticleImage("https://img.example/$id.jpg"),
    )

    /** Every setting away from its default, so a key that does not travel shows. */
    private val full: AppSettings = run {
        val edition = NewsEdition.of("AT", "de")!!
        val own = Topic("custom:midterms", "Midterms", "", 0xFF0E7C9BL, custom = true, query = "midterms")
        val feedTopic = Topic("custom:blogs", "Blogs", "", 0xFF2E8B57L, custom = true)
        val leipzig = Place.LEIPZIG.copy(localName = "Leipzig")
        AppSettings(
            themeMode = ThemeMode.DARK,
            accent = AccentId.OZEAN,
            notificationsEnabled = false,
            notifyHour = 7,
            notifyMinute = 45,
            home = Place.BAD_DUEBEN,
            day = leipzig,
            dayStartHour = 8,
            dayEndHour = 20,
            onboardingDone = true,
            lastNotifiedDate = "2026-12-04",
            topicOrder = Topics.DEFAULT_ORDER.reversed(),
            hiddenTopics = setOf(Topics.DEFAULT_ORDER.last()),
            customTopics = listOf(own, feedTopic),
            customFeeds = listOf(FeedSource("custom:feed1", "Ein Blog", "https://example.org/feed.xml", feedTopic.id, builtIn = false)),
            disabledFeeds = setOf("tagesschau-inland"),
            region = Regions.ALL.last().key,
            regionChosenByUser = true,
            sectionSize = 7,
            showImages = false,
            readInApp = false,
            newsAge = NewsAge.WEEK,
            weatherCards = setOf(WeatherCard.CURVE),
            officialWarnings = false,
            uiLanguage = AppLanguage.FR,
            edition = edition,
            followed = Taxonomy.defaultFollowed(edition).take(3) + own.id + feedTopic.id + Topics.localId(leipzig),
            localPlaces = listOf(leipzig),
            readableOnly = false,
            internationalSources = false,
            englishSources = true,
            hideRead = true,
            hideLong = false,
            mutedWords = listOf("Fußball", "Heidi Klum", "FC"),
            prefetch = PrefetchMode.ALWAYS,
            recentSearches = listOf("Midterms", "Rente"),
            effects = EffectsMode.LIGHT,
            listen = ListenSettings(
                engine = "com.google.android.tts",
                voices = mapOf("de" to "online:Tanja", "en" to "en-gb-x-gba-local"),
                voicePreference = VoicePreference.FEMALE,
                rate = 1.25f,
                pitch = 0.9f,
                language = "de",
                offlineOnly = true,
            ),
            reader = ReaderSettings(textScale = 1.15f, font = ReaderFont.SANS, spacing = ReaderSpacing.WIDE),
        )
    }

    private fun backup(text: String): BackupPlan {
        val read = BackupFormat.read(text)
        assertTrue("$read", read is BackupRead.Ready)
        return (read as BackupRead.Ready).plan
    }

    private fun file(settings: String = "{}", extra: String = ""): String =
        """{"format":"matuta-backup","schema":1,"appVersion":"3.7.0","exportedAt":"2026-12-05T14:02:11+01:00","settings":$settings$extra}"""

    // ---------------------------------------------------------------------------------------
    // Round trip
    // ---------------------------------------------------------------------------------------

    @Test
    fun `export then import gives identical settings, favourites, topics, places and muted words`() = runTest(StandardTestDispatcher()) {
        val sourceStore = MemoryStore()
        val source = SettingsRepository(sourceStore)
        source.update { full }
        val sourceFavorites = favorites("a.json")
        sourceFavorites.star(item("a"))
        clock += 60_000
        sourceFavorites.star(item("b"))
        val text = Backups(source, sourceFavorites, "3.7.0", clock = { exportedAt }).export()

        // Another phone, set up differently.
        val targetStore = MemoryStore()
        val target = SettingsRepository(targetStore)
        target.update { AppSettings(onboardingDone = true, themeMode = ThemeMode.LIGHT, mutedWords = listOf("Tatort"), uiLanguage = AppLanguage.IT) }
        val targetFavorites = favorites("b.json")
        targetFavorites.star(item("z"))

        val backups = Backups(target, targetFavorites, "3.7.0")
        val plan = (backups.read(text) as BackupRead.Ready).plan
        assertEquals(emptyList<String>(), plan.rejected)
        assertEquals(emptyList<String>(), plan.settings.ignored)
        assertEquals("3.7.0", plan.appVersion)
        assertEquals(exportedAt, plan.exportedAt)
        assertEquals("Bad Düben", plan.home)
        assertEquals(full.followed.size, plan.topics)
        assertEquals(1, plan.places)
        assertEquals(3, plan.mutedWords)
        assertEquals(2, plan.favoriteCount)
        assertEquals(BackupResult.DONE, backups.apply(plan))

        // Everything the user chose travelled; the day of the last notification stays on its phone.
        val expected = source.current()
        assertEquals(full.followed, expected.followed)
        assertEquals(expected.copy(lastNotifiedDate = null), target.current())
        assertNull(target.current().lastNotifiedDate)
        val sourcePrefs = sourceStore.data.first()
        val targetPrefs = targetStore.data.first()
        for (field in SettingsBackup.FIELDS) assertEquals(field.name, sourcePrefs[field.key], targetPrefs[field.key])

        assertEquals(sourceFavorites.state.value.entries, targetFavorites.state.value.entries)
        // And on disk: the next start finds them.
        val reopened = favorites("b.json")
        reopened.warm()
        assertEquals(listOf("b", "a"), reopened.state.value.entries.map { it.key })
    }

    @Test
    fun `the file is readable JSON with the marker, the schema, the version and the time, and nothing of this phone`() = runTest(StandardTestDispatcher()) {
        val repository = SettingsRepository(MemoryStore())
        repository.update { full }
        repository.setWeatherExpanded(true)
        val text = Backups(repository, favorites("f.json"), "3.7.0", clock = { exportedAt }).export()

        val root = AppJson.parseToJsonElement(text).jsonObject
        assertEquals(JsonPrimitive("matuta-backup"), root["format"])
        assertEquals(JsonPrimitive(1), root["schema"])
        assertEquals(JsonPrimitive("3.7.0"), root["appVersion"])
        assertEquals(JsonPrimitive("2026-12-05T14:02:11+01:00"), root["exportedAt"])
        assertTrue(text.contains("\n    \"settings\""))
        val settings = root["settings"]!!.jsonObject
        assertEquals(JsonPrimitive("DARK"), settings["theme_mode"])
        assertEquals(JsonPrimitive(7), settings["notify_hour"])
        assertEquals(JsonPrimitive(false), settings["official_warnings"])
        assertEquals("Bad Düben", (settings["home_place"] as JsonObject)["name"].let { (it as JsonPrimitive).content })
        for (left in SettingsBackup.EXCLUDED) assertFalse(left, settings.containsKey(left))
        assertFalse(text.contains("2026-12-04"))
        assertFalse(text.contains("today_weather_expanded"))
    }

    @Test
    fun `a setting at its default is written as null, and null brings the default back`() = runBlocking {
        val repository = SettingsRepository(MemoryStore())
        repository.update { AppSettings(onboardingDone = true) }
        val settings = SettingsBackup.export(repository.storedPreferences())
        assertEquals(JsonNull, settings["ui_language"])
        assertEquals(JsonNull, settings["listen_engine"])

        repository.update { it.copy(uiLanguage = AppLanguage.FR) }
        val plan = backup(file("""{"ui_language":null}"""))
        repository.editPreferences(plan.settings::writeTo)
        assertNull(repository.current().uiLanguage)
    }

    // ---------------------------------------------------------------------------------------
    // Loading, key by key
    // ---------------------------------------------------------------------------------------

    @Test
    fun `the language a backup sets is known before it loads, so its messages can speak it`() {
        assertEquals(AppLanguage.FR, backup(file("""{"ui_language":"fr"}""")).language)
        assertEquals(AppLanguage.system(), backup(file("""{"ui_language":null}""")).language)
        assertNull(backup(file("""{"theme_mode":"DARK"}""")).language)
        assertNull(backup(file("""{"ui_language":"xx"}""")).language)
    }

    @Test
    fun `keys this version does not know are ignored`() = runBlocking {
        val repository = SettingsRepository(MemoryStore())
        repository.update { AppSettings(onboardingDone = true) }
        val plan = backup(file("""{"theme_mode":"DARK","weather_radar":true,"onboarding_done":false}""", extra = ""","comments":[1,2]"""))
        assertEquals(emptyList<String>(), plan.rejected)
        assertEquals(listOf("weather_radar", "onboarding_done"), plan.settings.ignored)
        repository.editPreferences(plan.settings::writeTo)
        assertEquals(ThemeMode.DARK, repository.current().themeMode)
        assertTrue(repository.current().onboardingDone)
    }

    @Test
    fun `keys the file lacks keep their current values`() = runTest(StandardTestDispatcher()) {
        val repository = SettingsRepository(MemoryStore())
        repository.update { full }
        val starred = favorites("keep.json")
        starred.star(item("a"))
        val before = repository.current()

        val backups = Backups(repository, starred, "3.7.0")
        val plan = (backups.read(file("""{"theme_mode":"LIGHT"}""")) as BackupRead.Ready).plan
        assertNull(plan.favorites)
        assertNull(plan.topics)
        assertEquals(BackupResult.DONE, backups.apply(plan))

        assertEquals(before.copy(themeMode = ThemeMode.LIGHT), repository.current())
        assertEquals(listOf("a"), starred.state.value.entries.map { it.key })
    }

    @Test
    fun `an invalid value is rejected for its key alone and named, the rest loads`() = runBlocking {
        val repository = SettingsRepository(MemoryStore())
        repository.update { full }
        val before = repository.current()
        val plan = backup(
            file(
                """{
                  "theme_mode": "LIGHT",
                  "section_size": 3,
                  "notify_hour": 25,
                  "notify_minute": "30",
                  "accent": "PINK",
                  "show_images": "yes",
                  "home_place": {"name": "", "lat": 51.3, "lon": 12.4},
                  "day_place": {"name": "Nowhere", "lat": 120.0, "lon": 12.4},
                  "muted_words": ["F"],
                  "followed_topics": "top",
                  "listen_rate": 1.3,
                  "weather_cards": ["CURVE", "RADAR"],
                  "news_edition": "XX:de",
                  "custom_feeds": [{"id": "custom:x", "name": "x", "url": "javascript:alert(1)", "topicId": "custom:blogs"}]
                }""",
            ),
        )
        assertEquals(
            listOf(
                "notify_hour", "notify_minute", "accent", "show_images", "home_place", "day_place", "muted_words",
                "followed_topics", "listen_rate", "weather_cards", "news_edition", "custom_feeds",
            ),
            plan.rejected,
        )
        repository.editPreferences(plan.settings::writeTo)
        assertEquals(before.copy(themeMode = ThemeMode.LIGHT, sectionSize = 3), repository.current())
    }

    @Test
    fun `invalid favourites are left out one by one, a broken list keeps the favourites`() {
        val ok = """{"key":"a","title":"A","url":"https://example.org/a","starredAt":1764940000000}"""
        val plan = backup(
            file(
                extra = ""","favorites":[
                    {"key":"b","title":"B","url":"ftp://example.org/b","starredAt":1764940000000},
                    {"key":"","title":"C","url":"https://example.org/c","starredAt":1764940000000},
                    {"key":"d","title":"D","url":"https://example.org/d"},
                    $ok,
                    $ok,
                    "e"
                ]""",
            ),
        )
        assertEquals(listOf("favorites[0]", "favorites[1]", "favorites[2]", "favorites[4]", "favorites[5]"), plan.rejected)
        assertEquals(listOf("a"), plan.favorites!!.map { it.key })

        val broken = backup(file(extra = ""","favorites":{"a":1}"""))
        assertEquals(listOf("favorites"), broken.rejected)
        assertNull(broken.favorites)
    }

    @Test
    fun `files that are not Matuta backups are refused`() {
        for (text in listOf(
            "",
            "not json",
            "[1,2,3]",
            """{"format":"something-else","schema":1,"settings":{}}""",
            """{"schema":1,"settings":{"theme_mode":"DARK"}}""",
            """{"format":"matuta-backup","settings":{}}""",
            """{"format":"matuta-backup","schema":"1","settings":{}}""",
            """{"format":"matuta-backup","schema":0,"settings":{}}""",
        )) {
            assertEquals(text, BackupRead.NotBackup, BackupFormat.read(text))
        }
    }

    @Test
    fun `a backup of a newer schema is refused with the version that wrote it`() {
        assertEquals(BackupRead.Newer("4.0.0"), BackupFormat.read("""{"format":"matuta-backup","schema":2,"appVersion":"4.0.0","settings":{}}"""))
        assertEquals(BackupRead.Newer(null), BackupFormat.read("""{"format":"matuta-backup","schema":9}"""))
    }

    @Test
    fun `a byte order mark and an unreadable date do not stop a backup`() {
        val plan = backup(Char(0xFEFF) + """{"format":"matuta-backup","schema":1,"exportedAt":"yesterday","settings":{"theme_mode":"DARK"}}""")
        assertNull(plan.exportedAt)
        assertNull(plan.appVersion)
        assertFalse(plan.isEmpty)
        assertTrue(backup("""{"format":"matuta-backup","schema":1}""").isEmpty)
    }

    // ---------------------------------------------------------------------------------------
    // Coverage: no key of the store is forgotten
    // ---------------------------------------------------------------------------------------

    /** Every key [SettingsRepository.Keys] declares, read from the object itself. */
    private fun declaredKeys(): List<String> =
        SettingsRepository.Keys::class.java.declaredFields
            .filter { Preferences.Key::class.java.isAssignableFrom(it.type) }
            .map { field ->
                field.isAccessible = true
                (field.get(SettingsRepository.Keys) as Preferences.Key<*>).name
            }

    @Test
    fun `every key of the settings store is either in the backup or explicitly left out`() {
        val declared = declaredKeys()
        assertTrue("found ${declared.size} keys", declared.size >= 40)
        val exported = SettingsBackup.FIELDS.map { it.name }
        assertEquals("a key listed twice", exported.size, exported.toSet().size)
        assertTrue("both exported and excluded", exported.intersect(SettingsBackup.EXCLUDED).isEmpty())
        val forgotten = declared.filter { it !in exported && it !in SettingsBackup.EXCLUDED }
        assertEquals("keys neither exported nor excluded", emptyList<String>(), forgotten)
        val unknown = (exported + SettingsBackup.EXCLUDED).filter { it !in declared }
        assertEquals("keys the store does not have", emptyList<String>(), unknown)
    }

    @Test
    fun `every key the repository writes is either in the backup or explicitly left out`() = runBlocking {
        val store = MemoryStore()
        val repository = SettingsRepository(store)
        repository.update { full }
        repository.setWeatherExpanded(true)
        val written = store.data.first().asMap().keys.map { it.name }
        val covered = SettingsBackup.FIELDS.map { it.name }.toSet() + SettingsBackup.EXCLUDED
        assertEquals(emptyList<String>(), written.filter { it !in covered })
        assertNotNull(store.data.first().asMap().keys.firstOrNull { it.name == "muted_words" })
    }
}
