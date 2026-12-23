package io.github.x4cesu.ipon.ui.more

import android.content.Intent
import android.net.Uri
import android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.x4cesu.ipon.BuildConfig
import io.github.x4cesu.ipon.ui.LocalApp
import io.github.x4cesu.ipon.ui.components.Hint
import io.github.x4cesu.ipon.ui.components.IponIcons
import io.github.x4cesu.ipon.ui.components.ItemRow
import io.github.x4cesu.ipon.ui.components.MainButton
import io.github.x4cesu.ipon.ui.components.Meter
import io.github.x4cesu.ipon.ui.components.QuietButton
import io.github.x4cesu.ipon.ui.components.colors
import io.github.x4cesu.ipon.ui.components.type
import io.github.x4cesu.ipon.update.UpdateState
import java.time.ZoneId

/** Shown on Home and in More while a new version is waiting. */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val updater = LocalApp.current.container.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val card = modifier.fillMaxWidth().background(colors.bar, RoundedCornerShape(10.dp)).padding(16.dp)
    when (val now = state) {
        is UpdateState.Available -> Column(card, Arrangement.spacedBy(8.dp)) {
            Text("Ipon ${now.release.version} is ready", style = type.titleMedium)
            if (now.release.notes.isNotBlank()) Hint(now.release.notes, Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()))
            now.problem?.let { Hint(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, colors.bad) }
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) {
                InstallButton(if (now.problem == null) "Update" else "Try again")
                QuietButton("Later", onClick = updater::later)
            }
        }
        is UpdateState.Downloading -> Column(card, Arrangement.spacedBy(10.dp)) {
            Text("Downloading Ipon ${now.release.version}, ${(now.progress * 100).toInt()}%", style = type.titleMedium)
            Meter(now.progress, colors.main)
            QuietButton("Cancel", onClick = updater::cancel)
        }
        is UpdateState.Installing -> Column(card) {
            Text("Android will ask you to confirm. Your data is kept.", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        else -> Unit
    }
}

/** The first time, Android wants the user to allow installs from Ipon. */
@Composable
private fun InstallButton(text: String) {
    val updater = LocalApp.current.container.updater
    val context = LocalContext.current
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) updater.update()
    }
    MainButton(text) {
        if (context.packageManager.canRequestPackageInstalls()) {
            updater.update()
        } else {
            allow.launch(Intent(ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)))
        }
    }
}

/** The check, or the update itself once there is one, so it appears where the user tapped. */
@Composable
fun UpdateRow() {
    val updater = LocalApp.current.container.updater
    val state by updater.state.collectAsStateWithLifecycle()
    val hadRelease = remember { state.hasRelease }
    if (state.hasRelease) {
        val view = remember { BringIntoViewRequester() }
        UpdateCard(Modifier.padding(vertical = 8.dp).bringIntoViewRequester(view))
        LaunchedEffect(Unit) { if (!hadRelease) view.bringIntoView() }
        return
    }
    val version = "Version ${BuildConfig.VERSION_NAME}"
    val now = state
    val detail = when (now) {
        UpdateState.Checking -> "Checking now"
        is UpdateState.UpToDate -> "$version is the newest. Checked at ${clockText(now.at.atZone(ZoneId.systemDefault()).toLocalTime())}"
        is UpdateState.CheckFailed -> now.message
        else -> version
    }
    ItemRow("Check for updates", detail, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, onClick = updater::check) {
        if (now == UpdateState.Checking) {
            CircularProgressIndicator(Modifier.size(24.dp).padding(2.dp), colors.main, strokeWidth = 2.dp)
        } else {
            Icon(IponIcons.Next, null, tint = colors.soft)
        }
    }
}
