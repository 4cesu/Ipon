package io.github.x4cesu.ipon.ui.more

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.ipon.backup.Backup
import io.github.x4cesu.ipon.backup.BackupException
import io.github.x4cesu.ipon.backup.PasswordNeededException
import io.github.x4cesu.ipon.backup.isEncrypted
import io.github.x4cesu.ipon.data.AutoBackupSettings
import io.github.x4cesu.ipon.data.BackupEvery
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.components.ConfirmDialog
import io.github.x4cesu.ipon.ui.components.FactRow
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.LinkRow
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.PasswordInput
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.longDate
import java.time.Instant
import java.time.ZoneId

private const val FILE_TYPE = "application/octet-stream"
private const val NO_RECOVERY = "Nobody can recover a forgotten password, not even the maker of this app. Keep it somewhere safe."

private fun dateOf(millis: Long) = longDate(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate())

/** Two equal fields, or both empty for no password. */
@Composable
private fun NewPassword(
    password: String, again: String, onPassword: (String) -> Unit, onAgain: (String) -> Unit,
    whenEmpty: String = "Without a password, anyone who gets the file can read it.",
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PasswordInput("Password (recommended)", password, onChange = onPassword)
        if (password.isNotEmpty()) {
            PasswordInput("Same password again", again, onChange = onAgain)
            Hint(if (again.isNotEmpty() && again != password) "The passwords are different." else NO_RECOVERY, color = if (again.isNotEmpty() && again != password) colors.bad else colors.soft)
        } else {
            Hint(whenEmpty)
        }
    }
}

@Composable
fun BackupPage() {
    val app = LocalApp.current
    val context = LocalContext.current
    val backups = app.container.backups
    // Not saved anywhere, so a rotation clears it.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var wantsPassword by rememberSaveable { mutableStateOf(false) }
    val ready = password == again || password.isEmpty()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FILE_TYPE)) { target ->
        if (target != null && wantsPassword && password.isEmpty()) {
            // The screen was rebuilt while choosing the folder. Never save a readable file instead.
            app.say("Not saved, because the password was cleared. Type it again.")
        } else if (target != null) app.change(onDone = { app.back(); app.say("Backup saved") }) { backups.save(target, password) }
    }
    fun share() = app.change {
        val file = backups.fileToShare(password)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType(FILE_TYPE).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share backup"))
    }
    SubPage("Back up now", app::back) {
        Text(
            "The file holds everything: wallets, entries, bills, budgets, goals and settings. On your new device, install Ipon and choose Restore a backup.",
            Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        NewPassword(password, again, { password = it }, { again = it })
        MainButton("Save file", Modifier.fillMaxWidth().padding(top = 28.dp), ready) {
            wantsPassword = password.isNotEmpty()
            save.launch(backups.fileName("ipon"))
        }
        QuietButton("Share to another app", Modifier.fillMaxWidth().padding(top = 10.dp), enabled = ready) { share() }
    }
}

@Composable
fun RestorePage() {
    val app = LocalApp.current
    val backups = app.container.backups
    var goBack by remember { mutableStateOf(false) }
    SubPage("Restore a backup", app::back) {
        RestoreSteps()
        if (remember { backups.hasSafetyCopy() }) {
            Section("Before the last restore") {
                Hint("Ipon kept the data this device had before the last restore.")
                QuietButton("Bring that data back", Modifier.padding(top = 10.dp)) { goBack = true }
            }
        }
    }
    if (goBack) {
        ConfirmDialog("Bring the old data back?", "It replaces what is on this device now.", "Bring back", true, { goBack = false }) {
            app.change(onDone = { app.home(); app.say("Your old data is back") }) { backups.restoreSafetyCopy() }
        }
    }
}

/** Pick a file, type its password if it has one, look at what is inside, then confirm. Also used at first launch. */
@Composable
fun RestoreSteps() {
    val app = LocalApp.current
    val backups = app.container.backups
    var file by remember { mutableStateOf<ByteArray?>(null) }
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf<String?>(null) }
    var backup by remember { mutableStateOf<Backup?>(null) }
    fun open(bytes: ByteArray, password: String?) = app.change {
        try {
            backup = backups.open(bytes, password)
            wrong = null
        } catch (e: PasswordNeededException) {
            wrong = e.message
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source ->
        if (source != null) {
            file = null
            backup = null
            password = ""
            wrong = null
            app.change(onDone = { file?.let { if (!isEncrypted(it)) open(it, null) } }) { file = backups.readFile(source) }
        }
    }
    val bytes = file
    val found = backup
    Text("Choose the .ipon file you saved. Nothing changes until you confirm.", Modifier.padding(top = 8.dp, bottom = 16.dp))
    if (found != null) {
        BackupContents(found)
    } else if (bytes != null && isEncrypted(bytes)) {
        PasswordInput("Password of this backup", password) { password = it }
        wrong?.let { Hint(it, Modifier.padding(top = 8.dp), colors.bad) }
        MainButton("Open", Modifier.fillMaxWidth().padding(top = 16.dp), password.isNotEmpty()) { open(bytes, password) }
    }
    if (found == null && bytes == null) {
        MainButton("Choose file", Modifier.fillMaxWidth()) { pick.launch(arrayOf("*/*")) }
    } else {
        QuietButton("Choose another file", Modifier.fillMaxWidth().padding(top = 10.dp)) { pick.launch(arrayOf("*/*")) }
    }
}

@Composable
private fun BackupContents(backup: Backup) {
    val app = LocalApp.current
    val started = LocalData.current.settings.started
    var asking by remember { mutableStateOf(false) }
    fun restore() = app.change(onDone = { app.home(); app.say("Backup restored") }) { app.container.backups.restore(backup) }
    FactRow("Saved on", dateOf(backup.createdAt))
    FactRow("Currency", backup.settings.currency)
    FactRow("Wallets", backup.data.wallets.size.toString())
    FactRow("Entries", backup.data.entries.size.toString())
    FactRow("Bills", backup.data.bills.count { it.active }.toString())
    MainButton("Restore this backup", Modifier.fillMaxWidth().padding(top = 16.dp)) { if (started) asking = true else restore() }
    if (asking) {
        ConfirmDialog(
            "Replace everything?", "The data on this device is replaced by this backup. Ipon keeps a copy of the current data, so you can go back.",
            "Replace", true, { asking = false }, ::restore,
        )
    }
}

@Composable
fun AutoBackupPage() {
    val app = LocalApp.current
    val container = app.container
    val context = LocalContext.current
    val saved by container.settings.autoBackup.collectAsStateWithLifecycle(AutoBackupSettings())
    val hasPassword = saved.password != null
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var every by rememberSaveable(saved.every) { mutableStateOf(saved.every) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) folder = uri.toString() }

    fun turnOn(target: String) = app.change(onDone = { app.back(); app.say("Automatic backup is on") }) {
        val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(Uri.parse(target), access)
        container.backups.setAutoBackup(target, every, password, keepPassword = hasPassword && password.isEmpty())
        container.backups.autoBackupIfDue()?.let { throw BackupException(it) }
    }
    SubPage("Automatic backup", app::back) {
        Text(
            "Ipon saves a backup in a folder you choose and keeps the newest 5. A folder on this phone does not help if the phone is lost, so copy the files elsewhere now and then.",
            Modifier.padding(top = 8.dp, bottom = 12.dp),
        )
        if (saved.folder != null) {
            FactRow("Now", autoText(saved))
            FactRow("Password", if (hasPassword) "Set" else "None")
            saved.problem?.let { Hint(it, color = colors.bad) }
            QuietButton("Turn off", Modifier.padding(top = 8.dp)) {
                app.change(onDone = { app.say("Automatic backup is off") }) { container.backups.setAutoBackup(null, every, null) }
            }
        }
        Section(if (saved.folder == null) "Turn on" else "Change") {
            Segments(BackupEvery.entries, every, { it.label }) { every = it }
            LinkRow("Folder", folder?.let(::folderName) ?: "Not chosen yet") { pick.launch(null) }
            if (hasPassword) {
                NewPassword(password, again, { password = it }, { again = it }, "Leave empty to keep the current password. To remove it, turn automatic backup off first.")
            } else {
                NewPassword(password, again, { password = it }, { again = it })
            }
            val target = folder
            MainButton("Save", Modifier.fillMaxWidth().padding(top = 28.dp), target != null && (password.isEmpty() || password == again)) {
                if (target != null) turnOn(target)
            }
        }
    }
}

private fun folderName(uri: String) = Uri.parse(uri).lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.ifBlank { null } ?: "Chosen"
