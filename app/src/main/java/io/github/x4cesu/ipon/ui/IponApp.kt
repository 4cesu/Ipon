package io.github.x4cesu.ipon.ui

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.x4cesu.ipon.AppContainer
import io.github.x4cesu.ipon.Link
import io.github.x4cesu.ipon.data.ThemeChoice
import io.github.x4cesu.ipon.lock.askToUnlock
import io.github.x4cesu.ipon.lock.canUseAppLock
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.IponTheme
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.type
import io.github.x4cesu.ipon.ui.start.StartScreen
import kotlinx.coroutines.flow.MutableStateFlow

private val WIDE_FROM = 700.dp

@Composable
fun IponApp(container: AppContainer, link: MutableStateFlow<Link?>, onDarkChanged: @Composable (Boolean) -> Unit) {
    val app = viewModel<AppViewModel>(factory = viewModelFactory { initializer { AppViewModel(container, createSavedStateHandle()) } })
    val data by app.data.collectAsStateWithLifecycle()
    val unlocked by container.lock.unlocked.collectAsStateWithLifecycle()
    val dark = when (data?.settings?.theme) {
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
        else -> isSystemInDarkTheme()
    }
    onDarkChanged(dark)
    IponTheme(dark) {
        Surface(Modifier.fillMaxSize(), color = colors.background, contentColor = colors.ink) {
            // Nothing is drawn until the settings are known, so a locked app never shows its content.
            val loaded = data ?: return@Surface
            SecureWindow(loaded.settings.appLock)
            // Keeps a half-filled form while the lock screen is shown.
            val shell = rememberSaveableStateHolder()
            BoxWithConstraints {
                CompositionLocalProvider(LocalApp provides app, LocalData provides loaded, LocalWide provides (maxWidth >= WIDE_FROM)) {
                    Messages {
                        when {
                            loaded.settings.appLock && !unlocked -> LockScreen()
                            !loaded.settings.started -> MessageHost { StartScreen() }
                            else -> {
                                FollowLinks(link)
                                shell.SaveableStateProvider("shell") { MainShell() }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Blocks screenshots and hides the preview in Recents. */
@Composable
private fun SecureWindow(secure: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, secure) {
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {}
    }
}

/** Waits until the app is unlocked, because it is only used behind the lock. */
@Composable
private fun FollowLinks(links: MutableStateFlow<Link?>) {
    val app = LocalApp.current
    val link by links.collectAsStateWithLifecycle()
    LaunchedEffect(link) {
        val target = link
        // Bills closes the pages on top, and with them what was typed.
        if ((target == Link.Bills || target is Link.Pay) && decodePage(app.pages.value.last()).screen.isForm) {
            app.say("Save or leave this page first.")
            links.value = null
            return@LaunchedEffect
        }
        when (target) {
            null -> return@LaunchedEffect
            Link.Add -> app.open(Screen.ENTRY_FORM)
            Link.Bills -> app.open(Screen.BILLS)
            Link.Utang -> app.open(Screen.UTANG)
            is Link.Pay -> {
                app.open(Screen.BILLS)
                val bill = app.ledger.bill(target.billId)
                if (bill?.active == true && bill.nextDue.toString() == target.due) app.payRequest.value = bill.id else app.say("This bill is already paid.")
            }
        }
        links.value = null
    }
}

@Composable
private fun LockScreen() {
    val app = LocalApp.current
    val activity = LocalActivity.current as? FragmentActivity ?: return
    fun ask() {
        if (canUseAppLock(activity)) {
            askToUnlock(activity, "Unlock Ipon", app::say) { app.container.lock.unlock() }
        } else {
            app.set { it.copy(appLock = false) }
            app.say("App lock was turned off, because this device has no screen lock anymore.")
        }
    }
    LaunchedEffect(Unit) { ask() }
    BackHandler { activity.moveTaskToBack(true) }
    MessageHost {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Icon(IponIcons.Lock, null, Modifier.size(56.dp), tint = colors.main)
            Text("Ipon is locked", style = type.headlineMedium)
            Hint("Use your fingerprint, face or device PIN.")
            MainButton("Unlock") { ask() }
        }
    }
}

@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(vertical = 20.dp), color = colors.soft, textAlign = TextAlign.Start)
