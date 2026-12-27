package io.github.x4cesu.ipon.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** True from 700 dp, where tablets get a side bar and two columns. */
val LocalWide = staticCompositionLocalOf { false }

/** Side by side on wide screens, otherwise below each other. Both keep their open pop-ups and typed text when the device turns. */
@Composable
fun TwoColumns(first: @Composable ColumnScope.() -> Unit, second: @Composable ColumnScope.() -> Unit) {
    val wide = LocalWide.current
    Layout({ Column(content = first); Column(content = second) }) { parts, space ->
        val gap = 36.dp.roundToPx()
        val width = if (wide) (space.maxWidth - gap) / 2 else space.maxWidth
        val (one, two) = parts.map { it.measure(space.copy(minWidth = width, maxWidth = width, minHeight = 0)) }
        layout(space.maxWidth, if (wide) maxOf(one.height, two.height) else one.height + two.height) {
            one.placeRelative(0, 0)
            if (wide) two.placeRelative(width + gap, 0) else two.placeRelative(0, one.height)
        }
    }
}

/** The room at the edge of every screen. */
val edge @Composable get() = if (LocalWide.current) 36.dp else 20.dp

private val BUTTON = RoundedCornerShape(8.dp)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 48.dp), enabled, BUTTON, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
) { Text(text, style = type.labelLarge, textAlign = TextAlign.Center) }

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val color = if (danger) colors.bad else colors.main
    OutlinedButton(
        onClick, modifier.heightIn(min = 48.dp), enabled, BUTTON, border = BorderStroke(1.5.dp, if (enabled) color else colors.line),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) { Text(text, color = if (enabled) color else colors.soft, style = type.labelLarge, textAlign = TextAlign.Center) }
}

@Composable
fun RoundIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(48.dp), enabled) { Icon(icon, label) }

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null, action: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (onBack != null) RoundIcon(IponIcons.Back, "Back", onClick = onBack)
        Text(text, Modifier.weight(1f).semantics { heading() }, style = type.headlineMedium)
        action()
    }
}

/** A page opened from a tab: back button, title and content that scrolls above the keyboard. */
@Composable
fun SubPage(title: String, onBack: () -> Unit, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 32.dp).navigationBarsPadding(),
        ) {
            ScreenTitle(title, onBack = onBack, action = action)
            content()
        }
    }
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 28.dp)) {
        Text(title, Modifier.padding(bottom = 6.dp).semantics { heading() }, style = type.titleLarge)
        content()
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, color: Color = colors.soft) = Text(text, modifier, color, style = type.bodyMedium)

@Composable
fun Line() = HorizontalDivider(color = colors.line)

@Composable
fun ItemRow(
    title: String,
    detail: String? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    titleColor: Color = colors.ink,
    detailColor: Color = colors.soft,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .heightIn(min = 60.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = colors.ink)
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, style = type.titleMedium)
            if (!detail.isNullOrEmpty()) Hint(detail, color = detailColor)
        }
        trailing()
    }
}

@Composable
fun LinkRow(title: String, detail: String? = null, icon: ImageVector? = null, onClick: () -> Unit) =
    ItemRow(title, detail, icon = icon, onClick = onClick) { Icon(IponIcons.Next, null, tint = colors.soft) }

@Composable
fun SwitchRow(title: String, detail: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = ItemRow(
    title, detail, Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
) { Switch(checked, onCheckedChange = null, enabled = enabled) }

/** An amount on one line. A long one becomes smaller instead of breaking in the middle. */
@Composable
fun BigAmount(text: String, modifier: Modifier = Modifier, style: TextStyle = type.displaySmall) = BasicText(
    text, modifier.fillMaxWidth(), style.copy(color = colors.ink), maxLines = 1,
    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = style.fontSize),
)

/** A label with its value, such as "Wallet" and "Cash". */
@Composable
fun FactRow(label: String, value: String) {
    Line()
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
        Text(label, color = colors.soft)
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End)
    }
}

@Composable
fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(
        modifier.fillMaxWidth().background(colors.line, RoundedCornerShape(10.dp)).padding(4.dp).selectableGroup(),
        Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (on) colors.bar else Color.Transparent)
                    .selectable(on, role = Role.RadioButton) { onSelect(option) }.heightIn(min = 48.dp).padding(4.dp),
                Alignment.Center,
            ) { Text(label(option), color = if (on) colors.main else colors.ink, style = type.titleSmall, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val ink = if (selected) colors.onMain else colors.ink
    Row(
        modifier.clip(BUTTON).background(if (selected) colors.main else Color.Transparent)
            .then(if (selected) Modifier else Modifier.border(1.5.dp, colors.line, BUTTON))
            .selectable(selected, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = ink)
        Text(text, color = ink, style = type.labelLarge)
    }
}

/** How much of something is used. The numbers are always written next to it. */
@Composable
fun Meter(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(5.dp)
    Box(modifier.fillMaxWidth().height(10.dp).clip(shape).background(colors.line)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(10.dp).background(color, shape))
    }
}
