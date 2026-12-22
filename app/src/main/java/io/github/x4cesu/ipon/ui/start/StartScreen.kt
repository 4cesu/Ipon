package io.github.x4cesu.ipon.ui.start

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.R
import io.github.x4cesu.ipon.data.Wallet
import io.github.x4cesu.ipon.domain.MoneyFormat
import io.github.x4cesu.ipon.domain.currencyCodes
import io.github.x4cesu.ipon.domain.suggestedCurrency
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.components.AmountInput
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.LinkRow
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.PickDialog
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.RoundIcon
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.type
import io.github.x4cesu.ipon.ui.more.RestoreSteps
import java.util.Currency
import java.util.Locale

private enum class Step { WELCOME, SETUP, RESTORE }

private data class NewWallet(val name: String, val savings: Boolean, val amount: String)

private val WalletsSaver = listSaver<List<NewWallet>, Any>(
    save = { list -> list.flatMap { listOf(it.name, it.savings, it.amount) } },
    restore = { values -> values.chunked(3).map { NewWallet(it[0] as String, it[1] as Boolean, it[2] as String) } },
)

@Composable
fun StartScreen() {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    val back = { step = Step.WELCOME }
    BackHandler(step != Step.WELCOME, back)
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        when (step) {
            Step.WELCOME -> Welcome { step = it }
            Step.SETUP -> Setup(back)
            Step.RESTORE -> SubPage("Restore a backup", back) { RestoreSteps() }
        }
    }
}

@Composable
private fun Welcome(onStep: (Step) -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
    Arrangement.Center, Alignment.CenterHorizontally,
) {
    Column(Modifier.widthIn(max = 420.dp)) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.offset(x = (-36).dp).size(140.dp))
        Text("Know where your money is", Modifier.semantics { heading() }, style = type.displaySmall)
        Text(
            "Log what you spend and Ipon keeps every balance right. No account needed, and your data stays on this device.",
            Modifier.padding(top = 12.dp, bottom = 28.dp),
        )
        MainButton("Start fresh", Modifier.fillMaxWidth()) { onStep(Step.SETUP) }
        QuietButton("Restore a backup", Modifier.fillMaxWidth().padding(top = 10.dp)) { onStep(Step.RESTORE) }
    }
}

private fun currencyName(code: String) = "$code, ${Currency.getInstance(code).displayName}"

@Composable
private fun Setup(onBack: () -> Unit) {
    val app = LocalApp.current
    val codes = remember { currencyCodes() }
    var currency by rememberSaveable { mutableStateOf(suggestedCurrency(Locale.getDefault())) }
    var wallets by rememberSaveable(stateSaver = WalletsSaver) { mutableStateOf(listOf(NewWallet("Cash", false, ""), NewWallet("Savings", true, ""))) }
    var pickCurrency by remember { mutableStateOf(false) }
    val money = remember(currency) { MoneyFormat(currency) }
    SubPage("Set up Ipon", onBack) {
        LinkRow("Currency", currencyName(currency)) { pickCurrency = true }
        Hint("Used for the whole app. It cannot be changed later without starting over.")
        Text("Your wallets", Modifier.padding(top = 28.dp).semantics { heading() }, style = type.titleLarge)
        Hint("A wallet is any place you keep money, such as cash, a bank account or an e-wallet.")
        wallets.forEachIndexed { index, wallet ->
            val remove = { wallets = wallets.filterIndexed { i, _ -> i != index } }
            WalletFields(wallet, money, remove.takeIf { wallets.size > 1 }) { changed -> wallets = wallets.mapIndexed { i, old -> if (i == index) changed else old } }
        }
        QuietButton("Add another wallet", Modifier.padding(top = 16.dp)) { wallets = wallets + NewWallet("", false, "") }
        MainButton("Start", Modifier.fillMaxWidth().padding(top = 28.dp), wallets.all { it.name.isNotBlank() }) {
            app.change(onDone = app::home) {
                app.ledger.start(wallets.mapIndexed { index, it -> it.toWallet(index, money) })
                app.container.settings.update { it.copy(started = true, currency = currency) }
            }
        }
    }
    if (pickCurrency) {
        PickDialog("Currency", codes, currency, ::currencyName, { pickCurrency = false }) { code ->
            currency = code
            // An amount with centavos does not fit a currency without them.
            val next = MoneyFormat(code)
            wallets = wallets.map { if (next.parse(it.amount) == null) it.copy(amount = "") else it }
        }
    }
}

private fun NewWallet.toWallet(color: Int, money: MoneyFormat) = Wallet(
    name = name.trim(), isSavings = savings, icon = if (savings) "savings" else "wallet", color = color, startingBalance = money.parse(amount) ?: 0,
)

@Composable
private fun WalletFields(wallet: NewWallet, money: MoneyFormat, onRemove: (() -> Unit)?, onChange: (NewWallet) -> Unit) {
    Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextInput("Name", wallet.name, Modifier.weight(1f)) { onChange(wallet.copy(name = it)) }
            if (onRemove != null) RoundIcon(IponIcons.Close, "Remove ${wallet.name}", onClick = onRemove)
        }
        Segments(listOf(false, true), wallet.savings, { if (it) "Savings" else "Spending" }) { onChange(wallet.copy(savings = it)) }
        AmountInput("How much is in it now?", wallet.amount, money) { onChange(wallet.copy(amount = it)) }
    }
}
