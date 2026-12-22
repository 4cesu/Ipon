package io.github.x4cesu.ipon.ui.more

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.x4cesu.ipon.data.Category
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.LocalData
import io.github.x4cesu.ipon.ui.components.FormDialog
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IconPicker
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.Line
import io.github.x4cesu.ipon.ui.components.LinkRow
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.Section
import io.github.x4cesu.ipon.ui.components.Segments
import io.github.x4cesu.ipon.ui.components.SubPage
import io.github.x4cesu.ipon.ui.components.TextInput
import io.github.x4cesu.ipon.ui.components.rememberText

@Composable
fun CategoriesPage() {
    val app = LocalApp.current
    val data = LocalData.current
    var editing by remember { mutableStateOf<Category?>(null) }
    SubPage("Categories", app::back, { MainButton("Add") { editing = Category(name = "") } }) {
        CategoryGroup("Spending", data.categories(income = false)) { editing = it }
        CategoryGroup("Income", data.categories(income = true)) { editing = it }
        CategoryGroup("Archived", data.categories.filter { it.archived }) { editing = it }
    }
    editing?.let { CategoryDialog(it) { editing = null } }
}

@Composable
private fun CategoryGroup(title: String, categories: List<Category>, onPick: (Category) -> Unit) {
    if (categories.isEmpty()) return
    Section(title) {
        categories.sortedBy { it.name }.forEachIndexed { index, category ->
            if (index > 0) Line()
            LinkRow(category.name, icon = IponIcons.named(category.icon)) { onPick(category) }
        }
    }
}

@Composable
private fun CategoryDialog(category: Category, onClose: () -> Unit) {
    val app = LocalApp.current
    var name by rememberText(category.name)
    var icon by rememberText(category.icon)
    var income by remember { mutableStateOf(category.isIncome) }
    val isNew = category.id == 0L
    val save = { change: (Category) -> Category ->
        app.change(onClose) { app.ledger.saveCategory(change(category.copy(name = name, icon = icon, isIncome = income))) }
    }
    FormDialog(if (isNew) "Add category" else "Edit category", enabled = name.isNotBlank(), onDismiss = onClose, onConfirm = { save { it } }) {
        TextInput("Name", name) { name = it }
        if (isNew) Segments(listOf(false, true), income, { if (it) "Income" else "Spending" }) { income = it }
        IconPicker(icon) { icon = it }
        if (!isNew) {
            QuietButton(if (category.archived) "Use again" else "Archive", Modifier.fillMaxWidth().padding(top = 8.dp), enabled = name.isNotBlank()) {
                save { it.copy(archived = !category.archived) }
            }
            if (!category.archived) Hint("Archiving hides it from new entries and removes its budget. Its history is kept.")
        }
    }
}
