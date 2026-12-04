package com.cedrickgd.morgenbriefing.listen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** What versions 3.6.0 to 3.6.2 left behind: stored choices that count as none, and a folder that goes. */
class RetiredVoicesTest {
    @get:Rule
    val disk = TemporaryFolder()

    @Test
    fun `only choices of the removed voices are retired`() {
        listOf("neural:de_DE-thorsten-high", "neural:en_US-ljspeech-medium", "neural:de_DE-kerstin-low", "neural:").forEach {
            assertTrue(it, RetiredVoices.isRetired(it))
        }
        // Online voices are called "…Neural" by Microsoft; they stay, like the phone's own.
        listOf("online:de-DE-TanjaNeural", "de-DE-TanjaNeural", "de-de-x-deb-local", "de-DE-SMTf00", "Neural:x", "", null).forEach {
            assertFalse("$it", RetiredVoices.isRetired(it))
        }
    }

    /** The folder as an update finds it: a downloaded voice, the bundled voice's unpacked data, a broken download. */
    private fun oldStore(filesDir: File): File {
        val store = File(filesDir, "neural-voices")
        File(store, "en_US-ljspeech-medium/espeak-ng-data/lang").mkdirs()
        File(store, "en_US-ljspeech-medium/en_US-ljspeech-medium.onnx").writeBytes(ByteArray(4096))
        File(store, "en_US-ljspeech-medium/tokens.txt").writeText("a 1")
        File(store, "en_US-ljspeech-medium/espeak-ng-data/phontab").writeText("x")
        File(store, "de_DE-thorsten-high/espeak-ng-data").mkdirs()
        File(store, "de_DE-thorsten-high/espeak-ng-data/.unpacked").writeText("1")
        File(store, ".partial").mkdirs()
        File(store, ".partial/vits-piper-en_US-norman-medium.tar.bz2").writeBytes(ByteArray(100))
        return store
    }

    @Test
    fun `the folder of downloaded voices goes, and only that folder`() {
        val filesDir = disk.newFolder("files")
        val store = oldStore(filesDir)
        val kept = File(filesDir, "store/verdicts.json").apply {
            parentFile!!.mkdirs()
            writeText("{}")
        }
        val settings = File(filesDir, "datastore/settings.preferences_pb").apply {
            parentFile!!.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }

        assertTrue(RetiredVoices.deleteStore(filesDir))

        assertFalse(store.exists())
        assertEquals("{}", kept.readText())
        assertEquals(3, settings.length())
        assertEquals(setOf("store", "datastore"), filesDir.list()!!.toSet())
    }

    @Test
    fun `running it again, or on a phone that never had the folder, does nothing and does not fail`() {
        val filesDir = disk.newFolder("files")
        assertTrue(RetiredVoices.deleteStore(filesDir))
        oldStore(filesDir)
        assertTrue(RetiredVoices.deleteStore(filesDir))
        assertTrue(RetiredVoices.deleteStore(filesDir))
        assertTrue(filesDir.list()!!.isEmpty())
        // A files folder that does not exist at all.
        assertTrue(RetiredVoices.deleteStore(File(filesDir, "missing")))
    }

    @Test
    fun `a file where the folder should be goes too`() {
        val filesDir = disk.newFolder("files")
        File(filesDir, "neural-voices").writeText("not a folder")
        assertTrue(RetiredVoices.deleteStore(filesDir))
        assertTrue(filesDir.list()!!.isEmpty())
    }
}
