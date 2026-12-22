package io.github.x4cesu.ipon.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import io.github.x4cesu.ipon.MainActivity
import io.github.x4cesu.ipon.R
import io.github.x4cesu.ipon.container
import io.github.x4cesu.ipon.data.Ledger
import io.github.x4cesu.ipon.data.SettingsRepository
import io.github.x4cesu.ipon.domain.MoneyFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The home screen widget: the total balance and a + button. */
class BalanceWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        context.container.scope.launch {
            try {
                context.container.widget.update()
            } finally {
                pending.finish()
            }
        }
    }
}

class WidgetUpdater(private val context: Context, private val ledger: Ledger, private val settings: SettingsRepository) {
    suspend fun update() {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, BalanceWidget::class.java))
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, views())
    }

    suspend fun views(): RemoteViews {
        val settings = settings.current()
        val visible = settings.started && settings.widgetBalance && !settings.appLock
        val total = ledger.wallets.first().filter { !it.wallet.archived }.sumOf { it.balance }
        return RemoteViews(context.packageName, R.layout.widget_balance).apply {
            setTextViewText(R.id.widget_balance, if (visible) MoneyFormat(settings.currency).format(total) else context.getString(R.string.widget_hidden))
            setContentDescription(R.id.widget_balance, if (visible) null else "Balance hidden")
            setOnClickPendingIntent(R.id.widget_root, MainActivity.openIntent(context))
            setOnClickPendingIntent(R.id.widget_add, MainActivity.addIntent(context))
        }
    }
}
