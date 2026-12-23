package io.github.x4cesu.ipon.ui.reports

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.ipon.data.EntryFilter
import io.github.x4cesu.ipon.data.EntryType
import io.github.x4cesu.ipon.data.MonthTotals
import io.github.x4cesu.ipon.data.Totals
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.components.BigAmount
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.LocalWide
import io.github.x4cesu.ipon.ui.components.RoundIcon
import io.github.x4cesu.ipon.ui.components.ScreenTitle
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.edge
import io.github.x4cesu.ipon.ui.components.rememberMovable
import io.github.x4cesu.ipon.ui.components.type
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val CHART_MONTHS = 6

@Composable
fun ReportsScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = edge).padding(top = 24.dp, bottom = 40.dp)) {
        ScreenTitle("Reports")
        val spending = rememberMovable { MonthSpending() }
        val months = rememberMovable { Comparison(); InAndOut() }
        if (LocalWide.current) {
            Row(horizontalArrangement = Arrangement.spacedBy(52.dp)) {
                Column(Modifier.weight(1.05f)) { spending() }
                Column(Modifier.weight(1f)) { months() }
            }
        } else {
            spending()
            months()
        }
    }
}

@Composable
private fun MonthSpending() {
    val app = LocalApp.current
    val data = LocalData.current
    var ago by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(data.today).minusMonths(ago.toLong())
    val spending by remember(month) { app.ledger.spending(month) }.collectAsStateWithLifecycle(emptyList())
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(IponIcons.Back, "Previous month") { ago++ }
        Text(
            DateTimeFormatter.ofPattern("LLLL uuuu").format(month), Modifier.weight(1f).semantics { heading() },
            style = type.titleLarge, textAlign = TextAlign.Center,
        )
        RoundIcon(IponIcons.Next, "Next month", enabled = ago > 0) { ago-- }
    }
    Hint(if (ago == 0) "Spent this month" else "Spent")
    BigAmount(data.show(spending.sumOf { it.spent }))
    Section("Where it went") {
        val most = spending.firstOrNull()?.spent ?: 1
        spending.forEach { Bar(it.name, it.spent, most, colors.chartOut) }
        if (spending.isEmpty()) Hint("No spending in this month.")
    }
}

/** A name and its amount, with a bar below them. */
@Composable
private fun Bar(label: String, amount: Long, most: Long, color: Color) {
    val data = LocalData.current
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {}) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, Modifier.weight(1f), style = type.bodyLarge)
            Text(data.show(amount), style = type.titleMedium)
        }
        val part = if (most <= 0) 0f else amount.toFloat() / most
        Box(Modifier.padding(top = 4.dp).fillMaxWidth(part.coerceIn(0.005f, 1f)).height(14.dp).background(color, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
    }
}

@Composable
private fun Comparison() {
    val data = LocalData.current
    // The same day last month, or its last day when it was shorter.
    val before = data.today.minusMonths(1)
    val now by rememberSpent(data.today)
    val then by rememberSpent(before)
    Section("Compared with last month") {
        val less = then.expense - now.expense
        val day = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMMd")).format(before)
        Text(
            when {
                then.expense == 0L -> "There is no spending up to $day to compare with."
                less == 0L -> "You spent the same as by $day."
                less > 0 -> "You spent ${data.show(less)} less than by $day."
                else -> "You spent ${data.show(-less)} more than by $day."
            },
        )
        val most = maxOf(then.expense, now.expense)
        Bar("${shortName(YearMonth.from(before))} 1 to ${before.dayOfMonth}", then.expense, most, colors.soft)
        Bar("${shortName(YearMonth.from(data.today))} 1 to ${data.today.dayOfMonth}", now.expense, most, colors.chartOut)
    }
}

@Composable
private fun rememberSpent(until: LocalDate) = LocalApp.current.let { app ->
    remember(until) { app.ledger.totals(EntryFilter(type = EntryType.EXPENSE, from = until.withDayOfMonth(1), to = until)) }
        .collectAsStateWithLifecycle(Totals())
}

private fun shortName(month: YearMonth) = month.month.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())

@Composable
private fun InAndOut() {
    val app = LocalApp.current
    val data = LocalData.current
    val last = YearMonth.from(data.today)
    val first = last.minusMonths(CHART_MONTHS - 1L)
    val found by remember(last) { app.ledger.months(first, last) }.collectAsStateWithLifecycle(emptyList())
    val months = List(CHART_MONTHS) { index ->
        val key = first.plusMonths(index.toLong()).toString()
        found.firstOrNull { it.month == key } ?: MonthTotals(key, 0, 0)
    }
    fun numbers(month: MonthTotals) = "${shortName(YearMonth.parse(month.month))}: in ${data.show(month.income)}, out ${data.show(month.expense)}"
    var picked by rememberSaveable { mutableIntStateOf(CHART_MONTHS - 1) }
    Section("In and out, last 6 months") {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Key("In", colors.chartIn)
            Key("Out", colors.chartOut)
        }
        val most = months.maxOf { maxOf(it.income, it.expense) }.coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            months.forEachIndexed { index, month -> MonthColumn(month, most, index == picked, numbers(month), Modifier.weight(1f)) { picked = index } }
        }
        Text(numbers(months[picked]), Modifier.padding(top = 10.dp), style = type.titleMedium)
    }
}

@Composable
private fun MonthColumn(month: MonthTotals, most: Long, selected: Boolean, description: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.selectable(selected, role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            Modifier.fillMaxWidth().height(150.dp).background(if (selected) colors.line else Color.Transparent, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
            Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally), Alignment.Bottom,
        ) {
            listOf(month.income to colors.chartIn, month.expense to colors.chartOut).forEach { (amount, color) ->
                Box(Modifier.width(15.dp).fillMaxHeight(amount.toFloat() / most).background(color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.soft))
        Text(shortName(YearMonth.parse(month.month)), Modifier.padding(top = 5.dp), color = colors.soft, style = type.bodyMedium, maxLines = 1)
    }
}

@Composable
private fun Key(text: String, color: Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(12.dp).background(color, RoundedCornerShape(3.dp)))
    Hint(text, Modifier.padding(start = 6.dp))
}
