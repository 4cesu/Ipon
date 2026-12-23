package io.github.x4cesu.ipon.backup

import android.content.Context
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import io.github.x4cesu.ipon.data.BackupEvery
import io.github.x4cesu.ipon.data.Ledger
import io.github.x4cesu.ipon.data.SettingsRepository
import io.github.x4cesu.ipon.data.TimeSource
import io.github.x4cesu.ipon.domain.MoneyFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val KEEP_AUTO_BACKUPS = 5
/** Some folders add ".bin" to the name of a new file. */
private val AUTO_NAME = Regex("""Ipon-auto-\d{4}-\d{2}-\d{2}-\d{6}\.ipon(\.bin)?""")

/** The daily job never runs at exactly the same time, so a backup may be a few hours early. */
private val EARLY = Duration.ofHours(6)

class Backups(
    private val context: Context,
    private val ledger: Ledger,
    private val settings: SettingsRepository,
    private val time: TimeSource,
    private val secrets: SecretBox,
) {
    private val autoBackupLock = Mutex()
    private val safetyCopy = File(context.filesDir, "before-restore.ipon")

    fun fileName(extension: String) = "Ipon-${time.today()}.$extension"

    suspend fun create(password: String?): ByteArray {
        val backup = Backup(createdAt = time.now().toEpochMilli(), settings = SavedSettings(settings.current()), data = ledger.read())
        return withContext(Dispatchers.Default) { encodeBackup(backup, password) }
    }

    suspend fun save(target: Uri, password: String?) = write(target, create(password))

    suspend fun saveCsv(target: Uri) {
        val money = MoneyFormat(settings.current().currency)
        write(target, entriesToCsv(ledger.allDetails(), money).encodeToByteArray())
    }

    /** Writes to a private folder that only the chosen app may read. */
    suspend fun fileToShare(password: String?): File {
        val bytes = create(password)
        return withContext(Dispatchers.IO) {
            val folder = File(context.cacheDir, "shared").apply { mkdirs() }
            folder.listFiles()?.forEach(File::delete)
            File(folder, fileName("ipon")).apply { writeBytes(bytes) }
        }
    }

    private suspend fun write(target: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        try {
            val output = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("No output")
            output.use { it.write(bytes) }
        } catch (e: IOException) {
            throw BackupException("The file could not be saved. Check your free space or pick another folder.", e)
        } catch (e: SecurityException) {
            throw BackupException("Android did not allow saving there. Pick another folder.", e)
        }
    }

    suspend fun readFile(source: Uri): ByteArray = withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("No input")
            input.use { it.readLimited() }
        } catch (e: IOException) {
            throw BackupException("The file could not be opened. Try picking it again.", e)
        } catch (e: SecurityException) {
            throw BackupException("Android did not allow opening this file. Try picking it again.", e)
        }
    }

    suspend fun open(bytes: ByteArray, password: String?): Backup = withContext(Dispatchers.Default) { decodeBackup(bytes, password) }

    /** Replaces everything. The old data is kept as a safety copy, and stays in use if anything goes wrong. */
    suspend fun restore(backup: Backup) {
        val old = settings.current()
        if (old.started) {
            val copy = create(password = null)
            withContext(Dispatchers.IO) { replaceFile(safetyCopy, copy) }
        }
        try {
            ledger.replaceAll(backup.data) { settings.update { backup.settings.applyTo(it) } }
        } catch (e: SQLiteException) {
            settings.update { old }
            throw BackupException("This backup does not fit together, so it was not restored. Your current data was not changed.", e)
        }
    }

    fun hasSafetyCopy() = safetyCopy.exists()

    suspend fun restoreSafetyCopy() {
        val bytes = withContext(Dispatchers.IO) { safetyCopy.readBytes() }
        restore(open(bytes, null))
    }

    suspend fun deletePrivateCopies() = withContext(Dispatchers.IO) {
        safetyCopy.delete()
        File(context.cacheDir, "shared").deleteRecursively()
        Unit
    }

    // Automatic backup

    suspend fun setAutoBackup(folder: String?, every: BackupEvery, password: String?, keepPassword: Boolean = false) = settings.updateAutoBackup {
        val locked = if (keepPassword) it.password else password?.ifEmpty { null }?.let(secrets::lock)
        it.copy(folder = folder, every = every, password = locked, lastSavedAt = 0, problem = null)
    }

    /** Returns the problem to tell the user about, or null when all is well. */
    suspend fun autoBackupIfDue(): String? = autoBackupLock.withLock {
        val auto = settings.autoBackup.first()
        val folder = auto.folder ?: return null
        val due = Instant.ofEpochMilli(auto.lastSavedAt).plus(Duration.ofDays(auto.every.days)).minus(EARLY)
        if (auto.lastSavedAt <= time.now().toEpochMilli() && time.now() < due) return null
        val problem = try {
            val password = auto.password?.let { secrets.open(it) ?: throw BackupException("Set up automatic backup again, because its password was lost.") }
            saveAutoBackup(Uri.parse(folder), create(password))
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            e.message
        } catch (e: Exception) {
            Log.w("IponBackup", "Automatic backup failed", e)
            "The automatic backup could not be saved. Pick the folder again."
        }
        settings.updateAutoBackup {
            it.copy(problem = problem, lastSavedAt = if (problem == null) time.now().toEpochMilli() else it.lastSavedAt)
        }
        problem
    }

    private suspend fun saveAutoBackup(folder: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val directory = if (folder.scheme == "file") DocumentFile.fromFile(File(folder.path.orEmpty())) else DocumentFile.fromTreeUri(context, folder)
        if (directory == null || !directory.canWrite()) throw BackupException("The backup folder is gone or no longer allowed. Pick it again.")
        val name = "Ipon-auto-" + DateTimeFormatter.ofPattern("uuuu-MM-dd-HHmmss").withZone(time.zone()).format(time.now()) + ".ipon"
        val file = directory.createFile("application/octet-stream", name) ?: throw IOException("Could not create $name")
        try {
            write(file.uri, bytes)
            // Old backups are only deleted when the new one can really be read back.
            if (!readFile(file.uri).contentEquals(bytes)) throw IOException("The saved file is different")
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        directory.listFiles().filter { it.isFile && AUTO_NAME.matches(it.name.orEmpty()) }
            .sortedByDescending { it.name }.drop(KEEP_AUTO_BACKUPS).forEach { it.delete() }
    }
}

private fun replaceFile(target: File, bytes: ByteArray) {
    val part = File(target.path + ".part")
    try {
        part.writeBytes(bytes)
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } catch (e: IOException) {
        part.delete()
        throw BackupException("The safety copy could not be saved, so nothing was changed. Check your free space.", e)
    }
}

private fun InputStream.readLimited(): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return output.toByteArray()
        output.write(buffer, 0, count)
        if (output.size() > MAX_BACKUP_BYTES) throw BackupException("This file is too large to be an Ipon backup.")
    }
}
