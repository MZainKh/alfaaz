package io.github.mzainkh.alfaaz.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.mzainkh.alfaaz.R
import io.github.mzainkh.alfaaz.lyrics.LrclibTrack
import io.github.mzainkh.alfaaz.state.LyricsController
import io.github.mzainkh.alfaaz.state.LyricsUiState
import kotlinx.coroutines.CancellationException

private sealed interface Found {
    data object Searching : Found
    data object Failed : Found
    data class Results(val tracks: List<LrclibTrack>) : Found
}

/** A sheet over Now Playing to look the song up by hand; picking a result keeps it for this song. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSearchSheet(state: LyricsUiState, controller: LyricsController, onDismiss: () -> Unit) {
    val key = state.trackKey ?: return
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LyricsSearch(
            initial = "${state.artist} ${state.title}".trim(),
            search = controller::search,
            onPick = {
                controller.pick(key, it)
                onDismiss()
            },
        )
    }
}

/** Searches for [initial] at once; the user can edit it and search again. Results without lyrics are left out. */
@Composable
fun LyricsSearch(
    initial: String,
    search: suspend (String) -> List<LrclibTrack>,
    onPick: (LrclibTrack) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var query by rememberSaveable { mutableStateOf(initial.trim()) }
    // Counts searches, so asking again for the same words searches again.
    var tries by rememberSaveable { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<Found?>(null) }
    LaunchedEffect(query, tries) {
        if (query.isBlank()) return@LaunchedEffect
        found = Found.Searching
        found = try {
            Found.Results(search(query).filter { it.hasLyrics() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Found.Failed
        }
    }
    fun submit() {
        query = text.trim()
        tries++
    }

    Column(modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(
            stringResource(R.string.action_search_lyrics),
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            label = { Text(stringResource(R.string.search_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            trailingIcon = {
                IconButton(onClick = ::submit) {
                    Icon(painterResource(R.drawable.ic_search), stringResource(R.string.action_search))
                }
            },
        )
        when (val shown = found) {
            null -> Unit
            Found.Searching -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            Found.Failed -> Column(Modifier.padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.status_failed), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { tries++ }) { Text(stringResource(R.string.action_retry)) }
            }
            is Found.Results -> if (shown.tracks.isEmpty()) {
                Text(
                    stringResource(R.string.search_none),
                    Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn {
                    items(shown.tracks) { track -> Result(track) { onPick(track) } }
                }
            }
        }
    }
}

@Composable
private fun Result(track: LrclibTrack, onClick: () -> Unit) {
    val details = listOfNotNull(
        track.artistName.takeIf { it.isNotBlank() },
        track.albumName?.takeIf { it.isNotBlank() },
        track.duration?.let { formatTime((it * 1000).toLong()) },
    ).joinToString(" · ")
    val kind = when {
        !track.syncedLyrics.isNullOrBlank() -> R.string.status_synced
        !track.plainLyrics.isNullOrBlank() -> R.string.status_plain
        else -> R.string.status_instrumental
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(track.trackName, style = MaterialTheme.typography.titleSmall)
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(kind), style = MaterialTheme.typography.labelMedium)
    }
}

private fun LrclibTrack.hasLyrics() = instrumental || !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank()
