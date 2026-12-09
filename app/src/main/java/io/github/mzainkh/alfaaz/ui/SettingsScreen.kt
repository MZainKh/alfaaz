package io.github.mzainkh.alfaaz.ui

import android.content.Context
import android.app.LocaleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mzainkh.alfaaz.BuildConfig
import io.github.mzainkh.alfaaz.R
import io.github.mzainkh.alfaaz.Settings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.provider.Settings as SystemSettings

/** Checked again on every resume, because the user grants it on a system screen. */
@Composable
fun rememberNotificationAccess(): Boolean {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasNotificationAccess()) }
    LifecycleResumeEffect(context) {
        granted = context.hasNotificationAccess()
        onPauseOrDispose {}
    }
    return granted
}

private fun Context.hasNotificationAccess() =
    packageName in NotificationManagerCompat.getEnabledListenerPackages(this)

/** Opens the first of [intents] the phone has a screen for. Some builds lack one; that must not crash the app. */
internal fun Context.openFirst(vararg intents: Intent): Boolean = intents.any {
    try {
        startActivity(it)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun Context.appDetails() = Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())

/**
 * While shown, taps that pass under another app's window are dropped, so an overlay can't trick the user into
 * turning on the car card or clearing saved songs. It covers the window it is called in, so each dialog calls it
 * too. Only for Settings: on Now Playing it would also block taps under screen dimmers and chat bubbles.
 */
@Composable
internal fun FilterObscuredTouches() {
    val view = LocalView.current
    DisposableEffect(view) {
        val before = view.filterTouchesWhenObscured
        view.filterTouchesWhenObscured = true
        onDispose { view.filterTouchesWhenObscured = before }
    }
}

@Composable
fun PermissionCard() {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.access_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.access_body))
            Button(
                onClick = {
                    context.openFirst(
                        Intent(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                        context.appDetails(),
                        Intent(SystemSettings.ACTION_SETTINGS),
                    )
                },
            ) {
                Text(stringResource(R.string.access_open))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Text(stringResource(R.string.access_restricted), style = MaterialTheme.typography.bodySmall)
                TextButton(
                    onClick = { context.openFirst(context.appDetails(), Intent(SystemSettings.ACTION_SETTINGS)) },
                ) { Text(stringResource(R.string.access_app_info)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: Settings, hasAccess: Boolean, onBack: () -> Unit, onClearSaved: () -> Job = { CompletableDeferred(Unit) }) {
    FilterObscuredTouches()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { insets -> SettingsContent(settings, hasAccess, onClearSaved, Modifier.padding(insets)) }
}

@Composable
private fun SettingsContent(settings: Settings, hasAccess: Boolean, onClearSaved: () -> Job, modifier: Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        if (hasAccess) {
            Text(stringResource(R.string.access_granted), Modifier.padding(16.dp))
        } else {
            PermissionCard()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) LanguageRow()
        SwitchRow(R.string.setting_card, R.string.setting_card_hint, settings.lyricsCard, cardWarning)
        SwitchRow(R.string.setting_nastaliq, R.string.setting_nastaliq_hint, settings.urduNastaliq)
        ClearSavedRow(onClearSaved)
        if (BuildConfig.DEBUG) {
            SwitchRow(R.string.setting_demo, R.string.setting_demo_hint, settings.demoMode)
        }
        SelectionContainer {
            Column {
                Help(R.string.help_dhu_title, R.string.help_dhu_body, R.string.help_dhu_command)
                Help(R.string.help_car_title, R.string.help_car_body)
                Help(R.string.help_safety_title, R.string.help_safety_body)
            }
        }
    }
}

/** A setting switch. With a [warning], turning it on first asks the user to confirm. */
@Composable
private fun SwitchRow(@StringRes title: Int, @StringRes hint: Int, flag: Settings.Flag, warning: Warning? = null) {
    val checked by flag.state.collectAsStateWithLifecycle()
    var asking by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = { on -> if (on && warning != null) asking = true else flag.set(on) })
    }
    if (asking && warning != null) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(warning.title)) },
            text = {
                // The dialog is its own window, so it needs its own filter.
                FilterObscuredTouches()
                Text(stringResource(warning.body))
            },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    flag.set(true)
                }) { Text(stringResource(warning.confirm)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** Deletes the saved songs after a confirmation, then says so once they are gone. */
@Composable
private fun ClearSavedRow(onClear: () -> Job) {
    var asking by rememberSaveable { mutableStateOf(false) }
    var cleared by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { asking = true }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(stringResource(R.string.setting_clear), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(if (cleared) R.string.setting_clear_done else R.string.setting_clear_hint),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.setting_clear)) },
            text = {
                FilterObscuredTouches()
                Text(stringResource(R.string.setting_clear_hint))
            },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    val clearing = onClear()
                    scope.launch {
                        clearing.join()
                        cleared = true
                    }
                }) { Text(stringResource(R.string.action_clear)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private class Warning(@StringRes val title: Int, @StringRes val body: Int, @StringRes val confirm: Int)

private val cardWarning = Warning(R.string.card_warning_title, R.string.card_warning_body, R.string.card_warning_confirm)

/** Opens Android's own language page for this app; the app restarts in the chosen language. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    val chosen = context.getSystemService(LocaleManager::class.java).applicationLocales
    val current = if (chosen.isEmpty) stringResource(R.string.language_system) else chosen[0].let { it.getDisplayName(it) }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable {
                val uri = "package:${context.packageName}".toUri()
                context.openFirst(Intent(SystemSettings.ACTION_APP_LOCALE_SETTINGS, uri), context.appDetails())
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(stringResource(R.string.setting_language), style = MaterialTheme.typography.titleSmall)
        Text(current, style = MaterialTheme.typography.bodySmall)
    }
}

/** A help section. A [command] is shown as code, left to right in every language. */
@Composable
private fun Help(@StringRes title: Int, @StringRes body: Int, @StringRes command: Int? = null) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
        if (command != null) {
            Text(
                stringResource(command),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                textAlign = TextAlign.Left,
            )
        }
    }
}
