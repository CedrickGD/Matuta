package com.cedrickgd.morgenbriefing.listen

import java.io.File

/**
 * What versions 3.6.0 to 3.6.2 left on a phone: they read with voices stored on the phone, kept a
 * choice of one as "neural:<id>" in `ListenSettings.voices` and the models under
 * `files/neural-voices`. Those voices are gone; nothing here loads or offers them.
 */
internal object RetiredVoices {
    private const val PREFIX = "neural:"
    private const val STORE = "neural-voices"

    /** [key] names one of those voices: it counts as no choice, "Automatisch" reads. */
    fun isRetired(key: String?): Boolean = key?.startsWith(PREFIX) == true

    /**
     * Deletes the models an earlier version downloaded or unpacked under [filesDir]. Blocking: call
     * it off the main thread. Safe on every start (a missing folder is nothing to do) and never
     * throws; false = something could not be deleted, the next start tries again.
     */
    fun deleteStore(filesDir: File): Boolean = try {
        val store = File(filesDir, STORE)
        !store.exists() || store.deleteRecursively()
    } catch (e: SecurityException) {
        false
    }
}
