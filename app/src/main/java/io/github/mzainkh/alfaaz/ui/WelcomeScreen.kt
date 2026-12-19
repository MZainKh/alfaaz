package io.github.mzainkh.alfaaz.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.mzainkh.alfaaz.R

/** Lines longer than this are hard to read on a tablet or a phone turned sideways. */
private val TEXT_WIDTH = 560.dp

/**
 * Shown on opening until notification access is on: what it is for, what Alfaaz does and doesn't do with it, and
 * how to turn it on. The buttons stay in view while the text scrolls.
 */
@Composable
fun WelcomeScreen(onLater: () -> Unit) {
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = TEXT_WIDTH).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(colorResource(R.color.ic_launcher_background)),
                )
                Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.welcome_intro), style = MaterialTheme.typography.bodyLarge)
                Part(R.string.welcome_uses_title, R.string.welcome_uses)
                Part(R.string.welcome_never_title, R.string.welcome_never)
                Part(R.string.welcome_online_title, R.string.welcome_online)
                Part(R.string.welcome_steps_title, R.string.welcome_steps)
                // Android 13 and up block the switch for apps installed from a file.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Part(R.string.welcome_blocked_title, R.string.welcome_blocked)
                    OutlinedButton(onClick = context::openAppInfo) { Text(stringResource(R.string.access_app_info)) }
                }
            }
            Column(Modifier.widthIn(max = TEXT_WIDTH).padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = context::openAccessSettings, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.access_open)) }
                TextButton(onClick = onLater) { Text(stringResource(R.string.welcome_later)) }
            }
        }
    }
}

@Composable
private fun Part(@StringRes title: Int, @StringRes body: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(title),
            Modifier.semantics { heading() },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
    }
}
