package io.github.x4cesu.ipon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.data.WalletBalance

class NoteColor(val name: String, val paper: Color, val ink: Color)

/** The same in light and dark. A wallet saves its position in this list. */
val NOTE_COLORS = listOf(
    NoteColor("Orange", Color(0xFFF3962F), Color(0xFF2F1500)),
    NoteColor("Violet", Color(0xFF6A45BD), Color.White),
    NoteColor("Green", Color(0xFF177A50), Color.White),
    NoteColor("Blue", Color(0xFF1964AD), Color.White),
)

fun noteColor(index: Int) = NOTE_COLORS[index.mod(NOTE_COLORS.size)]

private val SHAPE = RoundedCornerShape(10.dp)

@Composable
fun Banknote(
    color: NoteColor,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    align: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides color.ink) {
        Row(
            modifier.fillMaxWidth().clip(SHAPE).background(color.paper).drawBehind { rosette(color.ink) }
                .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = align,
            content = content,
        )
    }
}

/** The printed swirl of a banknote. */
private fun DrawScope.rosette(ink: Color) {
    val oval = Size(200.dp.toPx(), 68.dp.toPx())
    val middle = Offset(size.width - 86.dp.toPx(), size.height - 31.dp.toPx())
    repeat(18) { step ->
        rotate(step * 10f, middle) {
            drawOval(ink, Offset(middle.x - oval.width / 2, middle.y - oval.height / 2), oval, alpha = 0.22f, style = Stroke(1.dp.toPx()))
        }
    }
}

/** Overlapping notes with every name and amount visible. */
@Composable
fun NoteStack(wallets: List<WalletBalance>, money: (Long) -> String, onClick: (Long) -> Unit, modifier: Modifier = Modifier) {
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val step = 54.dp * scale
    val full = 116.dp * scale
    Box(modifier.fillMaxWidth().height(step * (wallets.size - 1).coerceAtLeast(0) + full)) {
        wallets.forEachIndexed { index, item ->
            Banknote(
                noteColor(item.wallet.color),
                Modifier.offset(y = step * index).height(full).shadow(6.dp, SHAPE),
                onClick = { onClick(item.wallet.id) },
                align = Alignment.Top,
            ) {
                Text(item.wallet.name, Modifier.weight(1f), style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(money(item.balance), style = type.titleMedium, maxLines = 1)
            }
        }
    }
}
