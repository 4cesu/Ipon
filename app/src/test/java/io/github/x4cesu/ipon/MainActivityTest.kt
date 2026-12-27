package io.github.x4cesu.ipon

import android.Manifest
import android.app.KeyguardManager
import android.content.res.Configuration
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36], qualifiers = "w411dp-h891dp")
class MainActivityTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val ledger get() = rule.activity.container.ledger

    private fun waitFor(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    private fun SemanticsNodeInteraction.press() = apply { runCatching { performScrollTo() } }.performClick()

    private fun tap(text: String) {
        val button = hasText(text) and hasClickAction()
        rule.waitUntilAtLeastOneExists(button, 10_000)
        rule.onAllNodes(button).onFirst().press()
    }

    private fun tapIcon(name: String) {
        rule.waitUntilAtLeastOneExists(hasContentDescription(name), 10_000)
        rule.onNodeWithContentDescription(name).press()
    }

    private fun type(label: String, text: String) = rule.onAllNodes(hasSetTextAction() and hasText(label)).onFirst().performTextInput(text)

    private fun start() {
        tap("Start fresh")
        waitFor("Set up Ipon")
        type("How much is in it now?", "5000")
        tap("Start")
        waitFor("Total balance")
    }

    private fun addExpense() {
        tapIcon("Add entry")
        waitFor("From Cash")
        listOf("1", "2", "5", "Food", "Save expense").forEach(::tap)
        waitForCash(4875_00)
    }

    private fun cash() = runBlocking { ledger.wallets.first().first { it.wallet.name == "Cash" }.balance }

    private fun waitForCash(amount: Long) = rule.waitUntil("Cash is $amount", 10_000) { cash() == amount }

    @Test
    fun `an expense is subtracted, and Undo brings the money back`() {
        start()
        addExpense()
        waitFor("4,875.00")
        tap("Undo")
        waitForCash(5000_00)
        waitFor("Nothing here yet")
    }

    @Test
    fun `saving without a category explains what is missing and keeps the amount`() {
        start()
        tapIcon("Add entry")
        waitFor("From Cash")
        tap("7")
        tap("Save expense")
        waitFor("category")
        assertEquals(5000_00L, cash())
        waitFor("From Cash")
    }

    @Test
    fun `an entry can be found, edited and deleted`() {
        start()
        addExpense()
        tap("History")
        waitFor("1 entry")
        rule.onAllNodesWithText("Food").onFirst().press()
        tap("Edit")
        waitFor("Edit entry")
        tapIcon("Delete digit")
        tap("Save expense")
        waitForCash(4988_00)
        tap("Delete")
        waitForCash(5000_00)
        waitFor("0 entries")
    }

    @Test
    fun `a bill is split, and a friend pays back`() {
        start()
        tap("More")
        tap("Utang and bill split")
        tap("Split a bill")
        type("Total", "100")
        type("Add a name", "Ana")
        tap("Add")
        tap("Save split")
        waitForCash(4900_00)
        tap("Ana")
        waitFor("Owes you")
        waitFor("They paid")
        // Robolectric never gets idle while a pop-up with a text field is open, so the pop-up itself is checked on a device.
        runBlocking {
            val utang = ledger.utang.all.first().single()
            ledger.utang.pay(utang.utang.id, utang.left, utang.start!!.walletId, LocalDate.now())
        }
        waitForCash(4950_00)
        waitFor("Settled")
    }

    @Test
    fun `a bill is added and paid`() {
        // The permission question itself belongs to Android.
        shadowOf(rule.activity.application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        start()
        tap("Bills")
        tap("Add bill")
        waitFor("Remind me")
        type("Name, such as Electricity", "Internet")
        type("Amount", "1000")
        tap("Save bill")
        waitFor("Due today")
        tap("Mark as paid")
        waitForCash(4000_00)
        val bill = runBlocking { ledger.bills.first().single().bill }
        assertEquals(LocalDate.now().plusMonths(1), bill.nextDue)
    }

    @Test
    fun `the add form is empty again after saving, but keeps its text on rotation`() {
        start()
        addExpense()
        tapIcon("Add entry")
        waitFor("From Cash")
        tap("Save expense")
        rule.waitForIdle()
        assertEquals(4875_00L, cash())
        listOf("3", "0", "Food").forEach(::tap)
        rule.activityRule.scenario.recreate()
        tap("Save expense")
        waitForCash(4845_00)
    }

    /** Turns the device. The activity is rebuilt, unless the manifest says the app handles this itself. */
    private fun rotate(qualifiers: String, orientation: Int) {
        rule.runOnUiThread { RuntimeEnvironment.setQualifiers(qualifiers) }
        rule.waitUntil("the device is turned", 10_000) { rule.activity.resources.configuration.orientation == orientation }
        rule.waitForIdle()
    }

    private fun turnSideways() = rotate("w891dp-h411dp-land", Configuration.ORIENTATION_LANDSCAPE)
    private fun turnUpright() = rotate("w411dp-h891dp-port", Configuration.ORIENTATION_PORTRAIT)

    @Test
    fun `rotation keeps pop-ups open, also where the layout changes`() {
        start()
        tapIcon("Add entry")
        waitFor("From Cash")
        tap("From Cash")
        waitFor("From which wallet?")
        turnSideways()
        waitFor("From which wallet?")
        turnUpright()
        waitFor("From which wallet?")
        tap("Cancel")
        tapIcon("Close")
        tap("History")
        tap("Category")
        waitFor("All categories")
        turnSideways()
        waitFor("All categories")
        tap("Cancel")
        tap("More")
        tap("Export to spreadsheet")
        waitFor("Export to spreadsheet?")
        turnUpright()
        waitFor("Export to spreadsheet?")
    }

    @Test
    fun `a notification does not throw away what is being typed`() {
        start()
        tapIcon("Add entry")
        waitFor("From Cash")
        tap("7")
        val link = shadowOf(MainActivity.billsIntent(rule.activity)).savedIntent
        rule.runOnUiThread { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(rule.activity, link) }
        waitFor("Save or leave this page first.")
        waitFor("From Cash")
    }

    @Test
    fun `rotation keeps the Undo message`() {
        start()
        addExpense()
        turnSideways()
        tap("Undo")
        waitForCash(5000_00)
    }

    @Test
    fun `a double tap pays only one month`() {
        shadowOf(rule.activity.application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        start()
        tap("Bills")
        tap("Add bill")
        waitFor("Remind me")
        type("Name, such as Electricity", "Internet")
        type("Amount", "1000")
        tap("Save bill")
        tap("Mark as paid")
        waitForCash(4000_00)
        tap("Mark as paid")
        rule.waitForIdle()
        assertEquals(1, runBlocking { ledger.read().payments.size })
    }

    @Test
    fun `a locked app shows nothing`() {
        start()
        shadowOf(rule.activity.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        runBlocking { rule.activity.container.settings.update { it.copy(appLock = true) } }
        rule.waitUntilDoesNotExist(hasText("Total balance"), 10_000)
        waitFor("Ipon is locked")
    }

    @Test
    @Config(sdk = [36], qualifiers = "w1280dp-h800dp")
    fun `on a tablet every page opens`() {
        start()
        addExpense()
        waitFor("4,875.00")
        listOf("History" to "Search notes", "Bills" to "Add rent", "Reports" to "Where it went").forEach { (tab, text) ->
            tap(tab)
            waitFor(text)
        }
        val pages = listOf(
            "Wallets" to "Spending", "Savings goals" to "Pick something", "Budgets" to "No limit yet", "Repeating entries" to "For money that moves",
            "Categories" to "Groceries", "Back up now" to "Password", "Restore a backup" to "Choose file", "Automatic backup" to "Folder",
        )
        tap("More")
        pages.forEach { (page, text) ->
            waitFor("Your money")
            rule.onNodeWithText(page).press()
            waitFor(text)
            tapIcon("Back")
        }
    }
}
