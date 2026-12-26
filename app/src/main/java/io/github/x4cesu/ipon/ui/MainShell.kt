package io.github.x4cesu.ipon.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.ipon.ui.bills.BillDetailPage
import io.github.x4cesu.ipon.ui.bills.BillForm
import io.github.x4cesu.ipon.ui.bills.BillsScreen
import io.github.x4cesu.ipon.ui.bills.PayDialog
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.rememberMovable
import io.github.x4cesu.ipon.ui.entry.EntryScreen
import io.github.x4cesu.ipon.ui.history.EntryDetailPage
import io.github.x4cesu.ipon.ui.history.HistoryScreen
import io.github.x4cesu.ipon.ui.home.HomeScreen
import io.github.x4cesu.ipon.ui.more.AutoBackupPage
import io.github.x4cesu.ipon.ui.more.BackupPage
import io.github.x4cesu.ipon.ui.more.BudgetsPage
import io.github.x4cesu.ipon.ui.more.CategoriesPage
import io.github.x4cesu.ipon.ui.more.GoalForm
import io.github.x4cesu.ipon.ui.more.GoalsPage
import io.github.x4cesu.ipon.ui.more.MoreScreen
import io.github.x4cesu.ipon.ui.more.RestorePage
import io.github.x4cesu.ipon.ui.more.RuleForm
import io.github.x4cesu.ipon.ui.more.RulesPage
import io.github.x4cesu.ipon.ui.more.WalletForm
import io.github.x4cesu.ipon.ui.more.WalletsPage
import io.github.x4cesu.ipon.ui.reports.ReportsScreen
import io.github.x4cesu.ipon.ui.utang.PersonPage
import io.github.x4cesu.ipon.ui.utang.SplitForm
import io.github.x4cesu.ipon.ui.utang.UtangForm
import io.github.x4cesu.ipon.ui.utang.UtangPage
import kotlinx.coroutines.flow.collectLatest

private class Tab(val screen: Screen, val title: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Screen.HOME, "Home", IponIcons.Home), Tab(Screen.HISTORY, "History", IponIcons.List), Tab(Screen.BILLS, "Bills", IponIcons.Calendar),
    Tab(Screen.REPORTS, "Reports", IponIcons.Chart), Tab(Screen.MORE, "More", IponIcons.More),
)

@Composable
fun MainShell() {
    val app = LocalApp.current
    val pages by app.pages.collectAsStateWithLifecycle()
    val page = decodePage(pages.last())
    val saved = rememberSaveableStateHolder()
    BackHandler(pages.size > 1, app::back)
    PayRequest()

    val key = "${pages.size}/${pages.last()}"
    // A closed form must open empty next time. Rotation and the lock screen keep it, because its page is still open.
    if (!page.screen.isTab) {
        DisposableEffect(key) {
            onDispose {
                val open = app.pages.value
                if (open.indices.none { "${it + 1}/${open[it]}" == key }) saved.removeState(key)
            }
        }
    }
    val content = rememberMovable { saved.SaveableStateProvider(key) { PageContent(page) } }
    if (!page.screen.isTab) {
        // At the top, because forms have their Save button at the bottom.
        MessageHost(atTop = true) { Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(TOP_AND_SIDES))) { content() } }
    } else if (LocalWide.current) {
        Row(Modifier.fillMaxSize()) {
            SideBar(page.screen, app::open)
            MessageHost(Modifier.weight(1f), aboveAddButton = page.screen.hasAdd) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))) {
                    content()
                    if (page.screen.hasAdd) AddButton(Modifier.align(Alignment.BottomEnd).padding(28.dp)) { app.open(Screen.ENTRY_FORM) }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            MessageHost(Modifier.weight(1f), aboveAddButton = page.screen.hasAdd) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(TOP_AND_SIDES))) {
                    content()
                    if (page.screen.hasAdd) AddButton(Modifier.align(Alignment.BottomCenter).padding(20.dp)) { app.open(Screen.ENTRY_FORM) }
                }
            }
            BottomBar(page.screen, app::open)
        }
    }
}

private val TOP_AND_SIDES = WindowInsetsSides.Top + WindowInsetsSides.Horizontal
private val Screen.hasAdd get() = this == Screen.HOME || this == Screen.HISTORY

@Composable
private fun BottomBar(current: Screen, onOpen: (Screen) -> Unit) = NavigationBar(containerColor = colors.bar) {
    TABS.forEach { tab ->
        NavigationBarItem(tab.screen == current, { onOpen(tab.screen) }, { Icon(tab.icon, null) }, label = { Text(tab.title, maxLines = 1) })
    }
}

@Composable
private fun SideBar(current: Screen, onOpen: (Screen) -> Unit) = NavigationRail(Modifier.fillMaxHeight(), containerColor = colors.bar) {
    Column(Modifier.fillMaxHeight(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        TABS.forEach { tab ->
            NavigationRailItem(tab.screen == current, { onOpen(tab.screen) }, { Icon(tab.icon, null) }, label = { Text(tab.title, maxLines = 1) })
        }
    }
}

@Composable
private fun AddButton(modifier: Modifier, onClick: () -> Unit) = FloatingActionButton(
    onClick, modifier.size(66.dp), shape = RoundedCornerShape(18.dp), containerColor = colors.main, contentColor = colors.onMain,
) { Icon(IponIcons.Plus, "Add entry", Modifier.size(32.dp)) }

@Composable
private fun PageContent(page: Page) = when (page.screen) {
    Screen.HOME -> HomeScreen()
    Screen.HISTORY -> HistoryScreen()
    Screen.BILLS -> BillsScreen()
    Screen.REPORTS -> ReportsScreen()
    Screen.MORE -> MoreScreen()
    Screen.ENTRY_FORM -> EntryScreen(page.id)
    Screen.ENTRY -> EntryDetailPage(page.id)
    Screen.BILL_FORM -> BillForm(page.id)
    Screen.BILL -> BillDetailPage(page.id)
    Screen.WALLETS -> WalletsPage()
    Screen.WALLET_FORM -> WalletForm(page.id)
    Screen.GOALS -> GoalsPage()
    Screen.GOAL_FORM -> GoalForm(page.id)
    Screen.BUDGETS -> BudgetsPage()
    Screen.RULES -> RulesPage()
    Screen.RULE_FORM -> RuleForm(page.id)
    Screen.CATEGORIES -> CategoriesPage()
    Screen.BACKUP -> BackupPage()
    Screen.RESTORE -> RestorePage()
    Screen.AUTO_BACKUP -> AutoBackupPage()
    Screen.UTANG -> UtangPage()
    Screen.PERSON -> PersonPage(page.id)
    Screen.UTANG_FORM -> UtangForm(page.id)
    Screen.SPLIT_FORM -> SplitForm()
}

/** Asks for the amount when a bill has none, or when a notification asked for the payment. */
@Composable
private fun PayRequest() {
    val app = LocalApp.current
    val id by app.payRequest.collectAsStateWithLifecycle()
    val bill = LocalData.current.bills.firstOrNull { it.bill.id == id }?.bill ?: return
    PayDialog(bill) { app.payRequest.value = null }
}

private val LocalSnackbars = staticCompositionLocalOf<SnackbarHostState> { error("No messages") }

/** Receives messages for the whole app, so one that arrives while a page closes is not lost. */
@Composable
fun Messages(content: @Composable () -> Unit) {
    val app = LocalApp.current
    val snackbars = remember { SnackbarHostState() }
    LaunchedEffect(app) {
        app.messages.collectLatest { message ->
            val result = snackbars.showSnackbar(message.text, message.undo?.let { "Undo" }, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) message.undo?.let { undo -> app.change { undo.run() } }
        }
    }
    CompositionLocalProvider(LocalSnackbars provides snackbars, content = content)
}

/** Shows results and offers Undo above whatever is on screen. */
@Composable
fun MessageHost(modifier: Modifier = Modifier, atTop: Boolean = false, aboveAddButton: Boolean = false, content: @Composable () -> Unit) {
    val place = when {
        atTop -> Alignment.TopCenter
        LocalWide.current -> Alignment.BottomEnd
        else -> Alignment.BottomCenter
    }
    Box(modifier.fillMaxSize()) {
        content()
        SnackbarHost(
            LocalSnackbars.current,
            Modifier.align(place).then(if (atTop) Modifier else Modifier.imePadding())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(if (atTop) TOP_AND_SIDES else WindowInsetsSides.Horizontal)).padding(8.dp)
                .padding(bottom = if (aboveAddButton) 88.dp else 0.dp).widthIn(max = 420.dp),
        )
    }
}
