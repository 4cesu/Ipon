package io.github.x4cesu.ipon.ui.more

import android.text.format.DateFormat
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.ipon.data.AutoBackupSettings
import io.github.x4cesu.ipon.data.ThemeChoice
import io.github.x4cesu.ipon.lock.askToUnlock
import io.github.x4cesu.ipon.lock.canUseAppLock
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.Screen
import io.github.x4cesu.ipon.ui.components.ConfirmDialog
import io.github.x4cesu.ipon.ui.components.FormDialog
import io.github.x4cesu.ipon.ui.components.ItemRow
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.LinkRow
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.ScreenTitle
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.SwitchRow
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.edge
import io.github.x4cesu.ipon.ui.components.longDate
import io.github.x4cesu.ipon.ui.components.rememberMovable
import io.github.x4cesu.ipon.ui.utang.utangText
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun clockText(time: LocalTime): String = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(time)

@Composable
fun MoreScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = edge).padding(top = 24.dp, bottom = 40.dp)) {
        ScreenTitle("More")
        val money = rememberMovable { YourMoney(); Look() }
        val rest = rememberMovable { Privacy(); YourData(); About() }
        if (LocalWide.current) {
            Row(horizontalArrangement = Arrangement.spacedBy(52.dp)) {
                Column(Modifier.weight(1.05f)) { money() }
                Column(Modifier.weight(1f)) { rest() }
            }
        } else {
            money()
            rest()
        }
    }
}

private fun count(number: Int, one: String, many: String) = if (number == 1) "1 $one" else "$number $many"

@Composable
private fun YourMoney() {
    val app = LocalApp.current
    val data = LocalData.current
    Section("Your money") {
        LinkRow("Wallets", count(data.activeWallets.size, "wallet", "wallets")) { app.open(Screen.WALLETS) }
        Line()
        LinkRow("Utang and bill split", utangText(data)) { app.open(Screen.UTANG) }
        Line()
        LinkRow("Savings goals", if (data.goals.isEmpty()) "Save up for something" else count(data.goals.size, "goal", "goals")) { app.open(Screen.GOALS) }
        Line()
        val budgets = if (data.budgets.isEmpty()) "Set monthly limits" else data.budgets.joinToString(", ") { it.categoryName }
        LinkRow("Budgets", budgets) { app.open(Screen.BUDGETS) }
        Line()
        LinkRow("Repeating entries", if (data.rules.isEmpty()) "Salary, subscriptions and the like" else count(data.rules.size, "entry", "entries")) { app.open(Screen.RULES) }
        Line()
        LinkRow("Categories", "${data.categories(false).size} for spending, ${data.categories(true).size} for income") { app.open(Screen.CATEGORIES) }
    }
}

@Composable
private fun Look() {
    val app = LocalApp.current
    Section("Look") {
        Segments(ThemeChoice.entries, LocalData.current.settings.theme, { it.label }) { choice -> app.set { it.copy(theme = choice) } }
    }
}

@Composable
private fun Privacy() {
    val app = LocalApp.current
    val settings = LocalData.current.settings
    val activity = LocalActivity.current as? FragmentActivity
    var pickTime by remember { mutableStateOf(false) }
    fun setLock(on: Boolean) {
        if (activity == null) return
        if (!canUseAppLock(activity)) {
            app.say("Set a screen lock in your device settings first, such as a PIN or fingerprint.")
            return
        }
        // Asked for turning off too, so someone holding the phone cannot remove the lock.
        askToUnlock(activity, if (on) "Turn on app lock" else "Turn off app lock", app::say) {
            app.container.lock.unlock()
            app.set { it.copy(appLock = on) }
        }
    }
    Section("Privacy and reminders") {
        SwitchRow("App lock", "Fingerprint, face or device PIN", settings.appLock, onChange = ::setLock)
        Line()
        SwitchRow(
            "Show balance on widget",
            if (settings.appLock) "Hidden while app lock is on" else "Anyone who sees your home screen can read it",
            settings.widgetBalance && !settings.appLock, enabled = !settings.appLock,
        ) { on -> app.set { it.copy(widgetBalance = on) } }
        Line()
        LinkRow("Bill reminder time", clockText(settings.reminderTime)) { pickTime = true }
    }
    if (pickTime) TimeDialog(settings.reminderTime, { pickTime = false }) { time -> app.set { it.copy(reminderMinute = time.hour * 60 + time.minute) } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(time: LocalTime, onClose: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, DateFormat.is24HourFormat(LocalContext.current))
    FormDialog("Bill reminder time", onDismiss = onClose, onConfirm = { onClose(); onPick(LocalTime.of(state.hour, state.minute)) }) { TimePicker(state) }
}

@Composable
private fun YourData() {
    val app = LocalApp.current
    val auto by app.container.settings.autoBackup.collectAsStateWithLifecycle(AutoBackupSettings())
    var warnCsv by remember { mutableStateOf(false) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { target ->
        if (target != null) app.change(onDone = { app.say("Spreadsheet file saved") }) { app.container.backups.saveCsv(target) }
    }
    Section("Your data") {
        LinkRow("Back up now", "Save a file for a new device") { app.open(Screen.BACKUP) }
        Line()
        LinkRow("Restore a backup", "Replaces what is on this device") { app.open(Screen.RESTORE) }
        Line()
        LinkRow("Automatic backup", autoText(auto)) { app.open(Screen.AUTO_BACKUP) }
        Line()
        LinkRow("Export to spreadsheet", "CSV for Excel or Google Sheets") { warnCsv = true }
    }
    if (warnCsv) {
        ConfirmDialog(
            "Export to spreadsheet?", "The file lists your entries. It has no password and cannot be restored, so use Back up now for a new device.",
            "Choose where to save", onDismiss = { warnCsv = false },
        ) { saveCsv.launch(app.container.backups.fileName("csv")) }
    }
}

fun autoText(auto: AutoBackupSettings): String = when {
    auto.folder == null -> "Off"
    auto.problem != null -> "Last try did not work"
    auto.lastSavedAt == 0L -> "${auto.every.label}, not saved yet"
    else -> "${auto.every.label}, last saved ${longDate(Instant.ofEpochMilli(auto.lastSavedAt).atZone(ZoneId.systemDefault()).toLocalDate())}"
}

@Composable
private fun About() {
    val app = LocalApp.current
    var deleting by remember { mutableStateOf(false) }
    Section("About") {
        UpdateRow()
        Line()
        ItemRow("Currency", LocalData.current.settings.currency)
        Line()
        ItemRow("Delete all data", "Starts over with an empty app", titleColor = colors.bad, onClick = { deleting = true })
    }
    if (deleting) {
        ConfirmDialog(
            "Delete all data?",
            "This removes every wallet, entry, bill, budget and goal from this device. It cannot be undone. Backup files you saved elsewhere are kept.",
            "Delete everything", true, { deleting = false },
        ) {
            app.change(onDone = app::home) {
                app.ledger.deleteEverything()
                app.container.backups.deletePrivateCopies()
                app.container.settings.clear()
                app.container.notifier.clear()
                app.container.refresh()
            }
        }
    }
}
