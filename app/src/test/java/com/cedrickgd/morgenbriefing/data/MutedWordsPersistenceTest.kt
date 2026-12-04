package com.cedrickgd.morgenbriefing.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cedrickgd.morgenbriefing.data.news.MutedWords
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the muted words are stored with the settings. */
class MutedWordsPersistenceTest {

    /** A preferences DataStore in memory, with DataStore's semantics (atomic, serialized updates). */
    private class MemoryStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)
        private val lock = Mutex()
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            lock.withLock { transform(state.value).also { state.value = it } }
    }

    private val key = stringPreferencesKey("muted_words")
    private val store = MemoryStore()
    private val repository = SettingsRepository(store)

    @Test
    fun `a fresh install and an install from before the setting mute nothing`() = runBlocking {
        assertTrue(repository.current().mutedWords.isEmpty())
        store.edit { it[stringPreferencesKey("theme_mode")] = "DARK" }
        assertTrue(repository.current().mutedWords.isEmpty())
    }

    @Test
    fun `the words are stored as typed and read back in order, and the rest stays as it was`() = runBlocking {
        val before = repository.current()
        val words = listOf("Fußball", "Heidi Klum", "FC")
        repository.update { it.copy(mutedWords = words) }
        assertEquals(before.copy(mutedWords = words), repository.current())
        assertEquals("""["Fußball","Heidi Klum","FC"]""", store.data.first()[key])
        // Another write (any setting) leaves them alone.
        repository.update { it.copy(hideRead = true) }
        assertEquals(words, repository.current().mutedWords)
    }

    @Test
    fun `adding and removing a word goes through the rules`() = runBlocking {
        repository.update { it.copy(mutedWords = MutedWords.add(it.mutedWords, "  Fußball ")) }
        repository.update { it.copy(mutedWords = MutedWords.add(it.mutedWords, "fussball")) }
        repository.update { it.copy(mutedWords = MutedWords.add(it.mutedWords, "F")) }
        repository.update { it.copy(mutedWords = MutedWords.add(it.mutedWords, "Tatort")) }
        assertEquals(listOf("Fußball", "Tatort"), repository.current().mutedWords)
        repository.update { it.copy(mutedWords = MutedWords.remove(it.mutedWords, "Fußball")) }
        assertEquals(listOf("Tatort"), repository.current().mutedWords)
        repository.update { it.copy(mutedWords = MutedWords.remove(it.mutedWords, "Tatort")) }
        assertTrue(repository.current().mutedWords.isEmpty())
        assertEquals("[]", store.data.first()[key])
    }

    @Test
    fun `a list that breaks the rules is stored and read as the rules allow it`() = runBlocking {
        // Written past the settings page: spaces, a repeat, a letter, a novel.
        repository.update { it.copy(mutedWords = listOf(" Tatort ", "TATORT", "F", "x".repeat(41), "Heidi   Klum")) }
        assertEquals("""["Tatort","Heidi Klum"]""", store.data.first()[key])
        assertEquals(listOf("Tatort", "Heidi Klum"), repository.current().mutedWords)
        // The same for what a backup or an older file holds.
        store.edit { it[key] = """["  Fußball","fussball","","Formel 1"]""" }
        assertEquals(listOf("Fußball", "Formel 1"), repository.current().mutedWords)
        store.edit { prefs -> prefs[key] = (1..80).joinToString(prefix = "[", postfix = "]") { "\"wort$it\"" } }
        assertEquals(MutedWords.MAX_WORDS, repository.current().mutedWords.size)
    }

    @Test
    fun `an unreadable list mutes nothing`() = runBlocking {
        for (broken in listOf("", "not json", """{"word":"Tatort"}""", """["Tatort""")) {
            store.edit { it[key] = broken }
            assertTrue("\"$broken\"", repository.current().mutedWords.isEmpty())
        }
    }
}
