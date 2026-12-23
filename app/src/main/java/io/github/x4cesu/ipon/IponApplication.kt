package io.github.x4cesu.ipon

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.x4cesu.ipon.backup.Backups
import io.github.x4cesu.ipon.backup.KeystoreSecretBox
import io.github.x4cesu.ipon.bills.BillReminders
import io.github.x4cesu.ipon.bills.Notifier
import io.github.x4cesu.ipon.data.DeviceTime
import io.github.x4cesu.ipon.data.IponDatabase
import io.github.x4cesu.ipon.data.Ledger
import io.github.x4cesu.ipon.data.SettingsRepository
import io.github.x4cesu.ipon.domain.MoneyFormat
import io.github.x4cesu.ipon.lock.AppLock
import io.github.x4cesu.ipon.update.AndroidApkInstaller
import io.github.x4cesu.ipon.update.UpdateClient
import io.github.x4cesu.ipon.update.Updater
import io.github.x4cesu.ipon.widget.WidgetUpdater
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class IponApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        DailyWorker.schedule(this, DeviceTime)
    }
}

/** Creates each shared object once. */
class AppContainer(context: Context) {
    /** For work that must finish even when the screen closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    ) { context.preferencesDataStoreFile("settings") }

    val time = DeviceTime
    val settings = SettingsRepository(dataStore)
    val ledger = Ledger(IponDatabase.create(context), time)
    val notifier = Notifier(context)
    val backups = Backups(context, ledger, settings, time, KeystoreSecretBox())
    val lock = AppLock()
    val widget = WidgetUpdater(context, ledger, settings)
    val updater = Updater(
        UpdateClient(BuildConfig.UPDATE_URL, BuildConfig.DEBUG),
        AndroidApkInstaller(context),
        File(context.cacheDir, "updates"),
        BuildConfig.VERSION_NAME,
        dataStore,
        time,
        scope,
    )
    private val reminders = BillReminders(context, ledger, settings, notifier, time)

    init {
        // In its own scope, so closing the screen cannot stop it halfway.
        ledger.onChanged = { scope.launch { refresh() }.join() }
    }

    /** Updates everything outside the app's own screens. A failure here must never undo a saved entry. */
    suspend fun refresh() {
        guarded("reminders") { reminders.refresh() }
        guarded("budget warnings") {
            val money = MoneyFormat(settings.current().currency)
            ledger.takeBudgetWarnings().forEach { notifier.showBudget(it, money) }
        }
        guarded("widget") { widget.update() }
    }

    /** Runs when the app opens and once a day. */
    suspend fun catchUp() {
        if (!settings.current().started) {
            // Wallets without settings mean that the settings file was damaged. Starting fresh would erase the wallets.
            if (ledger.read().wallets.isEmpty()) return
            settings.update { it.copy(started = true) }
        }
        guarded("repeating entries") { ledger.addDueRepeats() }
        refresh()
        guarded("automatic backup") { backups.autoBackupIfDue()?.let(notifier::showBackupProblem) }
    }

    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Ipon", "Could not update $what", e)
        }
    }
}

val Context.container: AppContainer get() = (applicationContext as IponApplication).container
