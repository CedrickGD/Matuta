package com.cedrickgd.morgenbriefing.ui.settings

import com.cedrickgd.morgenbriefing.data.backup.BackupFormat
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.BackupStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** The backup card's logic that needs no Android: reading the picked file, names, dates and messages. */
class BackupUiTest {

    @Test
    fun `the picked file is read as UTF-8 text, a binary file is no text`() {
        val text = """{"format":"matuta-backup","note":"Fußball, café"}"""
        assertEquals(text, BackupViewModel.readText(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))))
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0xFF.toByte(), 0xFE.toByte())
        assertThrowsNotText { BackupViewModel.readText(ByteArrayInputStream(png)) }
    }

    @Test
    fun `a file bigger than any backup is refused before it fills the memory`() {
        val huge = ByteArray(BackupFormat.MAX_BYTES + 1) { 'a'.code.toByte() }
        try {
            BackupViewModel.readText(ByteArrayInputStream(huge))
            throw AssertionError("read a file over the limit")
        } catch (e: IOException) {
            assertFalse(e is BackupViewModel.Companion.NotText)
        }
    }

    @Test
    fun `the suggested file name carries the date`() {
        assertEquals("matuta-backup-2026-12-05.json", BackupFormat.fileName(LocalDate.of(2026, 12, 5)))
    }

    @Test
    fun `rejected names are listed short`() {
        assertEquals("notify_hour", BackupNames.list(listOf("notify_hour")))
        assertEquals("a, b, c, d, +2", BackupNames.list(listOf("a", "b", "c", "d", "e", "f")))
    }

    @Test
    fun `the date of a backup is shown in the phone's zone and the app's language`() {
        val at = OffsetDateTime.of(2026, 12, 5, 13, 2, 0, 0, ZoneOffset.UTC)
        val berlin = ZoneId.of("Europe/Berlin")
        val german = BackupDates.format(at, AppLanguage.DE, berlin)
        assertTrue(german, german.contains("Dezember 2026") && german.contains("14:02"))
        val english = BackupDates.format(at, AppLanguage.EN, berlin)
        assertTrue(english, english.contains("December") && english.contains("2026"))
    }

    @Test
    fun `every message is worded in every language, without an em dash`() {
        val messages = listOf(
            BackupMessage.Saved("matuta-backup-2026-12-05.json"),
            BackupMessage.SaveFailed,
            BackupMessage.Unreadable,
            BackupMessage.NotBackup,
            BackupMessage.Newer("4.0.0"),
            BackupMessage.Newer(null),
            BackupMessage.Restored(),
            BackupMessage.RestoredPartly(listOf("notify_hour")),
            BackupMessage.RestoreFailed,
            BackupMessage.FavoritesFailed,
        )
        for (lang in AppLanguage.entries) {
            val s = BackupStrings.of(lang)
            val texts = messages.map { it.text(lang) } + listOf(
                s.overline, s.title, s.saving, s.reading, s.restoring, s.intro, s.save, s.load, s.previewTitle,
                s.written("5. Dezember 2026", "3.7.0"), s.written(null, null), s.home, s.topics, s.places, s.favorites,
                s.mutedWords, s.replaces, s.invalid(1, "accent"), s.invalid(2, "accent, notify_hour"), s.nothingToLoad,
                s.replace, s.noFilePicker,
            )
            for (text in texts) {
                assertTrue("$lang: empty", text.isNotBlank())
                assertFalse("$lang: $text", EM_DASH in text)
            }
        }
        assertTrue(BackupMessage.Newer("4.0.0").text(AppLanguage.DE).contains("4.0.0"))
        assertFalse(BackupMessage.Restored(AppLanguage.FR).long)
        assertEquals(AppLanguage.FR, BackupMessage.Restored(AppLanguage.FR).language)
        assertTrue(BackupMessage.NotBackup.long)
    }

    private companion object {
        /** U+2014, written as its code so the source holds none. */
        val EM_DASH: Char = Char(0x2014)
    }

    private fun assertThrowsNotText(block: () -> Unit) {
        try {
            block()
            throw AssertionError("expected NotText")
        } catch (_: BackupViewModel.Companion.NotText) {
        }
    }
}
