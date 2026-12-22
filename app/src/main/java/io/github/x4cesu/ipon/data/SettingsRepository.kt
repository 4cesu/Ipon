package io.github.x4cesu.ipon.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeChoice(val label: String) { SYSTEM("Device"), LIGHT("Light"), DARK("Dark") }

enum class BackupEvery(val label: String, val days: Long) { DAY("Every day", 1), WEEK("Every week", 7) }

data class Settings(
    val started: Boolean = false,
    val currency: String = "PHP",
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val hideAmounts: Boolean = false,
    val reminderMinute: Int = 9 * 60,
    val appLock: Boolean = false,
    val widgetBalance: Boolean = false,
    val lastWalletId: Long = 0,
) {
    val reminderTime: LocalTime get() = LocalTime.ofSecondOfDay(reminderMinute * 60L)
}

/** [folder] is null when automatic backup is off. [password] is encrypted by the Android Keystore. */
data class AutoBackupSettings(
    val folder: String? = null,
    val every: BackupEvery = BackupEvery.WEEK,
    val password: String? = null,
    val lastSavedAt: Long = 0,
    val problem: String? = null,
)

class SettingsRepository(private val store: DataStore<Preferences>) {
    val settings: Flow<Settings> = store.data.map { it.toSettings() }
    val autoBackup: Flow<AutoBackupSettings> = store.data.map { it.toAutoBackup() }

    suspend fun current(): Settings = settings.first()

    suspend fun update(change: (Settings) -> Settings) {
        store.edit { saved ->
            val new = change(saved.toSettings())
            saved[STARTED] = new.started
            saved[CURRENCY] = new.currency
            saved[THEME] = new.theme.name
            saved[HIDE_AMOUNTS] = new.hideAmounts
            saved[REMINDER_MINUTE] = new.reminderMinute.coerceIn(0, 24 * 60 - 1)
            saved[APP_LOCK] = new.appLock
            saved[WIDGET_BALANCE] = new.widgetBalance
            saved[LAST_WALLET] = new.lastWalletId
        }
    }

    suspend fun updateAutoBackup(change: (AutoBackupSettings) -> AutoBackupSettings) {
        store.edit { saved ->
            val new = change(saved.toAutoBackup())
            saved.put(BACKUP_FOLDER, new.folder)
            saved[BACKUP_EVERY] = new.every.name
            saved.put(BACKUP_PASSWORD, new.password)
            saved[BACKUP_LAST] = new.lastSavedAt
            saved.put(BACKUP_PROBLEM, new.problem)
        }
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.put(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun Preferences.toSettings(): Settings {
        val base = Settings()
        return Settings(
            started = this[STARTED] ?: base.started,
            currency = this[CURRENCY] ?: base.currency,
            theme = ThemeChoice.entries.firstOrNull { it.name == this[THEME] } ?: base.theme,
            hideAmounts = this[HIDE_AMOUNTS] ?: base.hideAmounts,
            reminderMinute = this[REMINDER_MINUTE] ?: base.reminderMinute,
            appLock = this[APP_LOCK] ?: base.appLock,
            widgetBalance = this[WIDGET_BALANCE] ?: base.widgetBalance,
            lastWalletId = this[LAST_WALLET] ?: base.lastWalletId,
        )
    }

    private fun Preferences.toAutoBackup() = AutoBackupSettings(
        folder = this[BACKUP_FOLDER],
        every = BackupEvery.entries.firstOrNull { it.name == this[BACKUP_EVERY] } ?: BackupEvery.WEEK,
        password = this[BACKUP_PASSWORD],
        lastSavedAt = this[BACKUP_LAST] ?: 0,
        problem = this[BACKUP_PROBLEM],
    )

    private companion object {
        val STARTED = booleanPreferencesKey("started")
        val CURRENCY = stringPreferencesKey("currency")
        val THEME = stringPreferencesKey("theme")
        val HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val WIDGET_BALANCE = booleanPreferencesKey("widget_balance")
        val LAST_WALLET = longPreferencesKey("last_wallet")
        val BACKUP_FOLDER = stringPreferencesKey("backup_folder")
        val BACKUP_EVERY = stringPreferencesKey("backup_every")
        val BACKUP_PASSWORD = stringPreferencesKey("backup_password")
        val BACKUP_LAST = longPreferencesKey("backup_last")
        val BACKUP_PROBLEM = stringPreferencesKey("backup_problem")
    }
}
