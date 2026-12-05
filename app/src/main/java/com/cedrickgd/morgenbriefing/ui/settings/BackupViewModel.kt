package com.cedrickgd.morgenbriefing.ui.settings

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.cedrickgd.morgenbriefing.MorgenbriefingApp
import com.cedrickgd.morgenbriefing.data.backup.BackupFormat
import com.cedrickgd.morgenbriefing.data.backup.BackupPlan
import com.cedrickgd.morgenbriefing.data.backup.BackupRead
import com.cedrickgd.morgenbriefing.data.backup.BackupResult
import com.cedrickgd.morgenbriefing.data.backup.Backups
import com.cedrickgd.morgenbriefing.i18n.AppLanguage
import com.cedrickgd.morgenbriefing.i18n.BackupStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.time.LocalDate

/** What the backup card is doing. */
internal enum class BackupWork { IDLE, SAVING, READING, RESTORING }

/** One-off snackbars of the backup card; worded in the interface language by [text]. */
@Immutable
internal sealed interface BackupMessage {
    data class Saved(val fileName: String) : BackupMessage
    data object SaveFailed : BackupMessage
    data object Unreadable : BackupMessage
    data object NotBackup : BackupMessage
    data class Newer(val version: String?) : BackupMessage
    /** [language]: the interface language the backup sets, so the message already speaks it. */
    data class Restored(override val language: AppLanguage? = null) : BackupMessage
    data class RestoredPartly(val rejected: List<String>, override val language: AppLanguage? = null) : BackupMessage
    data object RestoreFailed : BackupMessage
    data object FavoritesFailed : BackupMessage

    /** Failures stay longer: they say what to do. */
    val long: Boolean get() = this !is Saved && this !is Restored

    /** The language to word this message in when it is not the current one (a loaded backup changed it). */
    val language: AppLanguage? get() = null

    fun text(lang: AppLanguage): String {
        val s = BackupStrings.of(lang)
        return when (this) {
            is Saved -> s.saved(fileName)
            SaveFailed -> s.saveFailed
            Unreadable -> s.unreadable
            NotBackup -> s.notBackup
            is Newer -> s.newer(version)
            is Restored -> s.restored
            is RestoredPartly -> s.restoredPartly(rejected.size, BackupNames.list(rejected))
            RestoreFailed -> s.restoreFailed
            FavoritesFailed -> s.favoritesFailed
        }
    }
}

/** Names of rejected entries as one short line: the first few, then "+3". */
internal object BackupNames {
    private const val SHOWN = 4

    fun list(names: List<String>): String =
        names.take(SHOWN).joinToString(", ") + if (names.size > SHOWN) ", +${names.size - SHOWN}" else ""
}

/**
 * The backup card (Einstellungen → Über & Updates): writes the setup into the file the user
 * picked, reads a file the user picked and holds what it found ([preview]) until the user
 * confirms or cancels. Files come and go through the system's file picker (Storage Access
 * Framework), so the app needs no storage permission.
 */
internal class BackupViewModel(
    private val app: Application,
    private val backups: Backups,
) : ViewModel() {

    private val _work = MutableStateFlow(BackupWork.IDLE)
    val work: StateFlow<BackupWork> = _work.asStateFlow()

    private val _preview = MutableStateFlow<BackupPlan?>(null)

    /** A read backup waiting for the user's yes; null when none. */
    val preview: StateFlow<BackupPlan?> = _preview.asStateFlow()

    private val _messages = Channel<BackupMessage>(Channel.BUFFERED)
    val messages: Flow<BackupMessage> = _messages.receiveAsFlow()

    /** The name the file picker suggests for a backup made today. */
    fun suggestedName(): String = BackupFormat.fileName(LocalDate.now())

    /** Writes the backup into [uri] (created by the file picker). */
    fun save(uri: Uri) {
        if (_work.value != BackupWork.IDLE) return
        viewModelScope.launch {
            _work.value = BackupWork.SAVING
            val message = try {
                val text = backups.export()
                withContext(Dispatchers.IO) {
                    val resolver = app.contentResolver
                    // "wt" empties a file that is overwritten; a provider without it gets "w".
                    val stream = try {
                        resolver.openOutputStream(uri, "wt")
                    } catch (_: IllegalArgumentException) {
                        resolver.openOutputStream(uri, "w")
                    } ?: throw IOException("No stream for $uri")
                    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                BackupMessage.Saved(displayName(uri) ?: suggestedName())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // IOException, SecurityException, a provider that refuses: the user picks another place.
                Log.w(TAG, "Backup not saved", e)
                BackupMessage.SaveFailed
            }
            _work.value = BackupWork.IDLE
            _messages.send(message)
        }
    }

    /** Reads the file at [uri] (opened by the file picker) and shows what it holds, or why it cannot load. */
    fun open(uri: Uri) {
        if (_work.value != BackupWork.IDLE) return
        viewModelScope.launch {
            _work.value = BackupWork.READING
            val read = try {
                val text = withContext(Dispatchers.IO) {
                    val stream = app.contentResolver.openInputStream(uri) ?: throw IOException("No stream for $uri")
                    stream.use(::readText)
                }
                backups.read(text)
            } catch (e: CancellationException) {
                throw e
            } catch (_: NotText) {
                // A photo or another binary file: not a backup, rather than a file that failed to read.
                BackupRead.NotBackup
            } catch (e: Exception) {
                Log.w(TAG, "Backup unreadable", e)
                null
            }
            _work.value = BackupWork.IDLE
            when (read) {
                null -> _messages.send(BackupMessage.Unreadable)
                BackupRead.NotBackup -> _messages.send(BackupMessage.NotBackup)
                is BackupRead.Newer -> _messages.send(BackupMessage.Newer(read.appVersion))
                is BackupRead.Ready -> _preview.value = read.plan
            }
        }
    }

    /** The user said yes: loads the previewed backup. */
    fun confirm() {
        val plan = _preview.value ?: return
        if (_work.value != BackupWork.IDLE) return
        _preview.value = null
        viewModelScope.launch {
            _work.value = BackupWork.RESTORING
            val result = try {
                backups.apply(plan)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Backup not loaded", e)
                BackupResult.SETTINGS_FAILED
            }
            _work.value = BackupWork.IDLE
            _messages.send(
                when (result) {
                    BackupResult.DONE -> if (plan.rejected.isEmpty()) {
                        BackupMessage.Restored(plan.language)
                    } else {
                        BackupMessage.RestoredPartly(plan.rejected, plan.language)
                    }
                    BackupResult.SETTINGS_FAILED -> BackupMessage.RestoreFailed
                    BackupResult.FAVORITES_FAILED -> BackupMessage.FavoritesFailed
                },
            )
        }
    }

    fun dismissPreview() {
        _preview.value = null
    }

    /** The file's name as the picker shows it ("matuta-backup-2026-12-05 (1).json"), if the provider says. */
    private suspend fun displayName(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "No display name for $uri", e)
            null
        }
    }

    companion object {
        private const val TAG = "BackupViewModel"

        /**
         * The file as text: at most [BackupFormat.MAX_BYTES], strict UTF-8.
         * @throws NotText when it is not UTF-8 text (a picture, an archive).
         * @throws IOException when it cannot be read or is bigger.
         */
        internal fun readText(stream: InputStream): String {
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val read = stream.read(chunk)
                if (read < 0) break
                buffer.write(chunk, 0, read)
                if (buffer.size() > BackupFormat.MAX_BYTES) throw IOException("Backup larger than ${BackupFormat.MAX_BYTES} bytes")
            }
            return try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(buffer.toByteArray()))
                    .toString()
            } catch (e: CharacterCodingException) {
                throw NotText(e)
            }
        }

        /** The picked file is no text. */
        internal class NotText(cause: Throwable) : IOException("Not UTF-8 text", cause)

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as MorgenbriefingApp
                BackupViewModel(app, app.container.backups)
            }
        }
    }
}
