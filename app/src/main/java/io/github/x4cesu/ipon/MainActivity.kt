package io.github.x4cesu.ipon

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.fragment.app.FragmentActivity
import io.github.x4cesu.ipon.bills.BillReceiver
import io.github.x4cesu.ipon.data.Bill
import io.github.x4cesu.ipon.ui.IponApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Where a notification or the widget wants to go. */
sealed interface Link {
    data object Add : Link
    data object Bills : Link
    data object Utang : Link
    data class Pay(val billId: Long, val due: String) : Link
}

class MainActivity : FragmentActivity() {
    private val link = MutableStateFlow<Link?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation the link was already followed.
        if (savedInstanceState == null) link.value = linkIn(intent)
        setContent {
            IponApp(container, link, onDarkChanged = { dark ->
                LaunchedEffect(dark) {
                    val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                    enableEdgeToEdge(bars, bars)
                }
            })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        linkIn(intent)?.let { link.value = it }
    }

    override fun onStart() {
        super.onStart()
        container.lock.onReturn()
        container.scope.launch {
            container.catchUp()
            if (container.settings.current().started) container.updater.checkIfDue()
        }
    }

    override fun onStop() {
        super.onStop()
        container.lock.onLeave()
    }

    private fun linkIn(intent: Intent): Link? = when (intent.action) {
        ADD -> Link.Add
        BILLS -> Link.Bills
        UTANG -> Link.Utang
        PAY -> intent.data?.pathSegments?.takeIf { it.size == 2 }?.let { (id, due) -> id.toLongOrNull()?.let { Link.Pay(it, due) } }
        else -> null
    }

    companion object {
        private const val ADD = "io.github.x4cesu.ipon.OPEN_ADD"
        private const val BILLS = "io.github.x4cesu.ipon.OPEN_BILLS"
        private const val UTANG = "io.github.x4cesu.ipon.OPEN_UTANG"
        private const val PAY = "io.github.x4cesu.ipon.OPEN_PAY"

        fun openIntent(context: Context) = pending(context, Intent.ACTION_MAIN)
        fun addIntent(context: Context) = pending(context, ADD)
        fun billsIntent(context: Context) = pending(context, BILLS)
        fun utangIntent(context: Context) = pending(context, UTANG)
        fun payIntent(context: Context, bill: Bill) = pending(context, PAY, BillReceiver.billUri(bill))

        private fun pending(context: Context, action: String, data: Uri? = null) = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).setAction(action).setData(data),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
