package io.github.mzainkh.alfaaz.ui

import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import androidx.annotation.StringRes
import androidx.annotation.DrawableRes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonGroupScope
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mzainkh.alfaaz.AppGraph
import io.github.mzainkh.alfaaz.R
import io.github.mzainkh.alfaaz.lyrics.Lyrics
import io.github.mzainkh.alfaaz.lyrics.isUrdu
import io.github.mzainkh.alfaaz.media.Artwork
import io.github.mzainkh.alfaaz.media.PlayerCommands
import io.github.mzainkh.alfaaz.media.TrackPlaybackState
import io.github.mzainkh.alfaaz.media.Transport
import io.github.mzainkh.alfaaz.media.positionAt
import io.github.mzainkh.alfaaz.media.seekTarget
import io.github.mzainkh.alfaaz.state.LyricsController
import io.github.mzainkh.alfaaz.state.LyricsStatus
import io.github.mzainkh.alfaaz.state.LyricsUiState
import kotlinx.coroutines.delay

private const val OFFSET_STEP_MS = 500L
private const val HIDE_AFTER_MS = 4_000L

private val SKIP_WIDTH = 68.dp
private val SKIP_HEIGHT = 60.dp
private val PLAY_WIDTH = 104.dp
private val PLAY_HEIGHT = 72.dp
private val OFFSET_HEIGHT = 40.dp
private val BAR_HEIGHT = 24.dp
private val LOADING_SIZE = 64.dp

/** How far down the controls their background takes to reach full strength: about where the progress bar is. */
private val SCRIM_FADE = 40.dp

/** Tall enough for a big cover above the controls. */
private val TALL = 600.dp

/** Room the corner buttons need, so nothing slides under them. */
private val ACTIONS_WIDTH = 96.dp
private val ACTIONS_HEIGHT = 56.dp

/** Room below unsynced lyrics, so their end scrolls clear of the controls laid over them. */
private val PANEL_HEIGHT = 240.dp

/**
 * Hides the lyrics behind the controls: they fade out across the empty top edge, and from the progress
 * bar down nothing of them shows through, even while they are sharp for reading around.
 */
@Composable
fun Modifier.panelBackground(): Modifier {
    val color = MaterialTheme.colorScheme.surfaceContainerLowest
    return drawWithCache {
        val brush = Brush.verticalGradient(
            0f to color.copy(alpha = 0f),
            0.5f to color.copy(alpha = 0.75f),
            1f to color.copy(alpha = 0.98f),
            endY = SCRIM_FADE.toPx(),
        )
        onDrawBehind { drawRect(brush) }
    }
}

/** Remembers that a touch only brought the controls back, so it must not also seek. */
class TapGate {
    var revealing = false
}

/** Everything the now-playing screen shows, read once so the pieces below stay simple. */
class NowPlayingUi(
    val state: LyricsUiState,
    val activeIndex: () -> Int,
    val playback: TrackPlaybackState?,
    val art: Artwork?,
    val controller: LyricsController,
    val commands: PlayerCommands,
    val gate: TapGate,
    /** Urdu songs in Nastaliq, as the setting asks. */
    val nastaliq: Boolean = false,
    /** Opens the lyrics search for this song. */
    val onSearch: () -> Unit = {},
    /** Opens the sheet that moves the lyrics earlier or later. */
    val onTiming: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(graph: AppGraph, hasAccess: Boolean, onSettings: () -> Unit) {
    val lyrics = graph.controller.state.collectAsStateWithLifecycle()
    val playback by graph.nowPlaying.playback.collectAsStateWithLifecycle()
    val artwork by graph.nowPlaying.artwork.collectAsStateWithLifecycle()
    val nastaliq by graph.settings.urduNastaliq.state.collectAsStateWithLifecycle()
    val state = lyrics.value
    // The art may still belong to the previous song.
    val art = artwork?.takeIf { it.trackKey == state.trackKey }
    val gate = remember { TapGate() }
    // The song the search sheet was opened for; it closes when another song starts.
    var searchingFor by rememberSearchTarget(state.trackKey)
    // Held here, above the controls that fade, so the sheet stays open between taps.
    var timingFor by rememberSearchTarget(state.trackKey)
    val ui = NowPlayingUi(
        state, { lyrics.value.activeIndex }, playback, art, graph.controller, graph.nowPlaying.commands, gate, nastaliq,
        onSearch = { searchingFor = state.trackKey },
        onTiming = { timingFor = state.trackKey },
    )

    // Controls come up on a touch and fade a few seconds later, unless they are needed in view.
    val context = LocalContext.current
    val pinned = controlsPinned(
        playing = playback?.isPlaying == true,
        synced = (state.status as? LyricsStatus.Ready)?.lyrics is Lyrics.Synced,
        touchExploration = context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true,
    )
    var touches by remember { mutableIntStateOf(0) }
    var recent by remember { mutableStateOf(true) }
    LaunchedEffect(touches, pinned) {
        recent = true
        if (!pinned) {
            delay(HIDE_AFTER_MS)
            recent = false
        }
    }
    val visible = pinned || recent
    val visibleNow by rememberUpdatedState(visible)
    val fade = animateFloatAsState(if (visible) 1f else 0f, tween(300), label = "controls")
    val hideable = Modifier.hideable(visible) { fade.value }

    ArtTheme(art?.seed?.let(::Color) ?: DefaultSeed) {
        BoxWithConstraints(
            Modifier.fillMaxSize().pointerInput(Unit) {
                // Watches every touch without taking it from the lyrics or the buttons.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    gate.revealing = !visibleNow
                    touches++
                }
            },
        ) {
            val layout = nowPlayingLayout(maxWidth.value, maxHeight.value)
            val tall = maxHeight >= TALL
            Backdrop(art, playing = playback?.isPlaying == true)
            // Its own layer, so each step of the moving backdrop below doesn't redraw the lyrics and controls.
            Box(Modifier.fillMaxSize().graphicsLayer().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    if (!hasAccess) Box(Modifier.padding(top = ACTIONS_HEIGHT)) { PermissionCard() }
                    when {
                        state.trackKey == null -> LyricsPane(ui, Modifier.weight(1f).fillMaxWidth())
                        layout == NowPlayingLayout.TWO_PANE -> Row(Modifier.weight(1f)) {
                            Column(Modifier.weight(0.45f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                                // A phone turned sideways has no height to spare for a big cover.
                                if (tall) TrackHeader(ui, Modifier.weight(1f), large = true) else TrackHeader(ui)
                                PlayerPanel(ui, hideable)
                            }
                            LyricsPane(ui, Modifier.weight(0.55f).fillMaxHeight())
                        }
                        else -> {
                            TrackHeader(ui, Modifier.padding(end = ACTIONS_WIDTH))
                            Box(Modifier.weight(1f)) {
                                LyricsPane(ui, Modifier.fillMaxSize(), bottomPadding = PANEL_HEIGHT)
                                // Laid over the lyrics, so nothing moves when it goes.
                                androidx.compose.animation.AnimatedVisibility(
                                    visible,
                                    Modifier.align(Alignment.BottomCenter),
                                    enter = fadeIn(),
                                    exit = fadeOut(),
                                ) {
                                    // The empty input handler keeps taps between the buttons off the lyrics behind.
                                    PlayerPanel(ui, Modifier.panelBackground().padding(top = 32.dp).pointerInput(Unit) {})
                                }
                            }
                        }
                    }
                }
                ScreenActions(ui, onSettings, Modifier.align(Alignment.TopEnd).then(hideable))
            }
        }
        if (searchingFor != null && searchingFor == state.trackKey) {
            LyricsSearchSheet(state, graph.controller, onDismiss = { searchingFor = null })
        }
        if (timingFor != null && timingFor == state.trackKey) {
            // No scrim: people watch the lines while they set the timing.
            ModalBottomSheet(onDismissRequest = { timingFor = null }, scrimColor = Color.Transparent) {
                TimingControls(state, graph.controller, Modifier.padding(bottom = 24.dp))
            }
        }
    }
}

/** Fades without giving up its space; once hidden it also takes no taps. */
private fun Modifier.hideable(visible: Boolean, alpha: () -> Float): Modifier =
    graphicsLayer { this.alpha = alpha() }.then(
        if (visible) {
            Modifier
        } else {
            Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        },
    )

/** Progress, transport buttons and the timing offset. */
@Composable
fun PlayerPanel(ui: NowPlayingUi, modifier: Modifier = Modifier) {
    Column(modifier.padding(bottom = 8.dp)) {
        PlaybackBar(ui.playback, ui.commands)
        Controls(ui.playback, ui.commands)
        TimingChip(ui)
    }
}

/** Refresh, search and settings, in the corner. */
@Composable
private fun ScreenActions(ui: NowPlayingUi, onSettings: () -> Unit, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    Row(modifier.padding(top = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ui.state.trackKey != null) {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.action_more), tint = MaterialTheme.colorScheme.onSurface)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_refresh)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_refresh), null) },
                        onClick = {
                            menu = false
                            ui.controller.refresh()
                        },
                    )
                    // Also for when the wrong song's lyrics came up.
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_search_lyrics)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                        onClick = {
                            menu = false
                            ui.onSearch()
                        },
                    )
                }
            }
        }
        IconButton(onClick = onSettings) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.action_settings), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** A small cover beside the song name, or with [large] a big cover above fuller details (two-pane layout). */
@Composable
fun TrackHeader(ui: NowPlayingUi, modifier: Modifier = Modifier, large: Boolean = false) {
    if (large) {
        Column(
            modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // As large as the space allows, never taller than it.
            ArtImage(
                ui.art,
                Modifier.weight(1f, fill = false).aspectRatio(1f, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(20.dp)),
            )
            Spacer(Modifier.height(16.dp))
            TrackText(ui)
        }
    } else {
        // Three lines of text in the height the two-line header took, so the lyrics lose no room.
        Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtImage(ui.art, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    ui.state.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    ui.state.artist,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                SourceLine(ui.state)
            }
        }
    }
}

/** Where the lyrics on screen came from. */
@Composable
private fun SourceLine(state: LyricsUiState) {
    val text = sourceText(state) ?: return
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** "Synced lyrics · Picked by you · LRCLIB", or null without lyrics on screen to name a source for. */
@Composable
private fun sourceText(state: LyricsUiState): String? {
    val ready = state.status as? LyricsStatus.Ready ?: return null
    if (ready.lyrics !is Lyrics.Synced && ready.lyrics !is Lyrics.Plain) return null
    val picked = if (ready.picked) stringResource(R.string.source_picked) else null
    return listOfNotNull(stringResource(ready.label()), picked, "LRCLIB").joinToString(stringResource(R.string.separator))
}

@Composable
private fun TrackText(ui: NowPlayingUi) {
    val align = TextAlign.Center
    val playback = ui.playback
    Text(
        ui.state.title,
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
    )
    Text(
        listOfNotNull(ui.state.artist.ifBlank { null }, playback?.album).joinToString(stringResource(R.string.separator)),
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
    )
    val app by rememberAppLabel(ui.state.sourcePackage)
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        app.icon?.let {
            Image(it, contentDescription = null, modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)))
            Spacer(Modifier.width(6.dp))
        }
        // Reads in the interface's direction, so a Latin player name doesn't flip an Urdu or Arabic line.
        val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr
        Text(
            listOf(app.name, sourceText(ui.state) ?: stringResource(ui.state.status.label()))
                .joinToString(stringResource(R.string.separator)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium.copy(textDirection = direction),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtImage(art: Artwork?, modifier: Modifier) {
    if (art != null) {
        Image(
            remember(art) { art.image.asImageBitmap() },
            contentDescription = stringResource(R.string.album_art),
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        Image(
            painterResource(R.drawable.art_placeholder),
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    }
}

/** Synced lyrics, plain lyrics or a status message. */
@Composable
fun LyricsPane(ui: NowPlayingUi, modifier: Modifier = Modifier, bottomPadding: Dp = 24.dp) {
    val lyrics = (ui.state.status as? LyricsStatus.Ready)?.lyrics
    // Decided once per song, so every line of it uses the same style.
    val urdu = remember(lyrics) {
        when (lyrics) {
            is Lyrics.Synced -> isUrdu(lyrics.lines.map { it.text })
            is Lyrics.Plain -> isUrdu(lyrics.lines)
            else -> false
        }
    }
    val nastaliq = ui.nastaliq && urdu
    when (lyrics) {
        is Lyrics.Synced -> {
            val playback = ui.playback
            val onSeek = if (playback?.transport?.canSeek == true) {
                { index: Int ->
                    if (!ui.gate.revealing) {
                        ui.commands.seekTo(seekTarget(lyrics.lines[index], ui.state.offsetMs, playback.durationMs))
                    }
                }
            } else {
                null
            }
            BoxWithConstraints(modifier) {
                SyncedLyricsList(lyrics.lines, ui.activeIndex, onSeek, playback, ui.state.offsetMs, maxHeight, Modifier.fillMaxSize(), nastaliq)
            }
        }
        is Lyrics.Plain -> PlainLyricsList(lyrics.lines, modifier, bottomPadding, nastaliq)
        else -> Box(modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            if (ui.state.status == LyricsStatus.Loading && rememberAnimationsOn()) {
                Loading(stringResource(R.string.status_loading))
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(ui.state.status.label()),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    // A dead end gets a way out: try again, or look for the song under another name.
                    when {
                        ui.state.status == LyricsStatus.Failed ->
                            TextButton(onClick = ui.controller::refresh) { Text(stringResource(R.string.action_retry)) }
                        lyrics == Lyrics.NotFound ->
                            TextButton(onClick = ui.onSearch) { Text(stringResource(R.string.action_search_lyrics)) }
                    }
                }
            }
        }
    }
}

/** Material's shape-morphing loading indicator; still experimental, so it is used here alone. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Loading(label: String) {
    LoadingIndicator(Modifier.size(LOADING_SIZE).semantics { contentDescription = label })
}

/** How tall the played part's wave stands: a gentle wave while playing, flat when paused or with animations off. */
internal fun waveAmplitude(playing: Boolean, animationsOn: Boolean): Float = if (playing && animationsOn) 1f else 0f

/**
 * A bar whose played part waves while music plays. It moves every frame while only the time labels
 * recompose, once a second. A tap anywhere along it seeks there, and screen readers can read and move it like
 * a slider. Kept left to right in every language,
 * like the buttons below it: Material 3 keeps a media player's controls and progress left to right in
 * right-to-left languages too.
 */
@Composable
fun PlaybackBar(playback: TrackPlaybackState?, commands: PlayerCommands, modifier: Modifier = Modifier) {
    val track = playback ?: return
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(track) {
        now = SystemClock.elapsedRealtime()
        if (track.isPlaying) while (true) withFrameMillis { now = SystemClock.elapsedRealtime() }
    }
    val second by remember(track) { derivedStateOf { track.positionAt(now) / 1000 } }
    val accent = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val duration = track.durationMs
    val canSeek = track.transport.canSeek && duration > 0
    val seek = if (canSeek) {
        Modifier.pointerInput(track) {
            detectTapGestures { tap ->
                val fraction = (tap.x / size.width).coerceIn(0f, 1f)
                commands.seekTo((fraction * duration).toLong())
            }
        }
    } else {
        Modifier
    }
    val amplitude = waveAmplitude(track.isPlaying, rememberAnimationsOn())
    val label = stringResource(R.string.song_position)
    // In whole percents, so a screen reader isn't told of a new position on every frame.
    val percent by remember(track) { derivedStateOf { if (duration > 0) (track.positionAt(now) * 100 / duration).toInt().coerceIn(0, 100) else 0 } }
    val spoken = Modifier.clearAndSetSemantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f)
        if (canSeek) {
            setProgress { target ->
                commands.seekTo((target.coerceIn(0f, 1f) * duration).toLong())
                true
            }
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier.padding(horizontal = 24.dp)) {
            Box(Modifier.fillMaxWidth().height(BAR_HEIGHT).then(seek).then(spoken), contentAlignment = Alignment.Center) {
                LinearWavyProgressIndicator(
                    progress = { if (duration > 0) (track.positionAt(now).toFloat() / duration).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = accent,
                    trackColor = rail,
                    amplitude = { amplitude },
                )
            }
            Row(Modifier.fillMaxWidth()) {
                val elapsed = second * 1000
                Text(formatTime(elapsed), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                if (duration > 0) {
                    Text(formatRemaining(duration - elapsed), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

/**
 * Previous, play or pause, next, as one group: the pressed button widens and its neighbours make room.
 * The play button is round while paused and squarer while playing. Kept left to right in every language,
 * like other players.
 */
@Composable
fun Controls(playback: TrackPlaybackState?, commands: PlayerCommands, modifier: Modifier = Modifier) {
    val transport = playback?.transport ?: Transport()
    val playing = playback?.isPlaying == true
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        ButtonGroup(
            overflowIndicator = {},
            modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val group = this
            customItem(
                buttonGroupContent = {
                    SkipButton(group, R.drawable.ic_skip_previous, R.string.action_previous, transport.canPrevious, commands::skipToPrevious)
                },
                menuContent = {},
            )
            customItem(buttonGroupContent = { PlayButton(group, playing, transport, commands) }, menuContent = {})
            customItem(
                buttonGroupContent = {
                    SkipButton(group, R.drawable.ic_skip_next, R.string.action_next, transport.canNext, commands::skipToNext)
                },
                menuContent = {},
            )
        }
    }
}

@Composable
private fun SkipButton(group: ButtonGroupScope, @DrawableRes icon: Int, @StringRes label: Int, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = with(group) { Modifier.animateWidth(source).size(width = SKIP_WIDTH, height = SKIP_HEIGHT) },
        enabled = enabled,
        interactionSource = source,
    ) {
        Icon(painterResource(icon), stringResource(label), Modifier.size(28.dp))
    }
}

@Composable
private fun PlayButton(group: ButtonGroupScope, playing: Boolean, transport: Transport, commands: PlayerCommands) {
    val source = remember { MutableInteractionSource() }
    FilledIconButton(
        onClick = { if (playing) commands.pause() else commands.play() },
        shapes = IconButtonShapes(
            shape = if (playing) IconButtonDefaults.largeSquareShape else IconButtonDefaults.largeRoundShape,
            pressedShape = IconButtonDefaults.largePressedShape,
        ),
        modifier = with(group) { Modifier.animateWidth(source).size(width = PLAY_WIDTH, height = PLAY_HEIGHT) },
        enabled = if (playing) transport.canPause else transport.canPlay,
        interactionSource = source,
    ) {
        Icon(
            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            stringResource(if (playing) R.string.action_pause else R.string.action_play),
            Modifier.size(36.dp),
        )
    }
}

/** The current offset; a tap opens [TimingControls]. Only synced lyrics have timing to adjust. */
@Composable
private fun TimingChip(ui: NowPlayingUi) {
    if ((ui.state.status as? LyricsStatus.Ready)?.lyrics !is Lyrics.Synced) return
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val offset = stringResource(R.string.offset_value, formatOffset(ui.state.offsetMs))
        OutlinedButton(onClick = ui.onTiming, modifier = Modifier.heightIn(min = OFFSET_HEIGHT)) {
            Text(stringResource(R.string.offset_chip, offset), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Earlier, the current offset (tap to reset) and later, joined as one group. Only synced lyrics have timing to adjust. */
@Composable
fun TimingControls(state: LyricsUiState, controller: LyricsController, modifier: Modifier = Modifier) {
    if ((state.status as? LyricsStatus.Ready)?.lyrics !is Lyrics.Synced) return
    Row(
        modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OffsetButton(stringResource(R.string.offset_earlier), ButtonGroupDefaults.connectedLeadingButtonShapes()) {
            controller.nudgeOffset(-OFFSET_STEP_MS)
        }
        OffsetButton(stringResource(R.string.offset_value, formatOffset(state.offsetMs)), ButtonGroupDefaults.connectedMiddleButtonShapes()) {
            controller.resetOffset()
        }
        OffsetButton(stringResource(R.string.offset_later), ButtonGroupDefaults.connectedTrailingButtonShapes()) {
            controller.nudgeOffset(OFFSET_STEP_MS)
        }
    }
}

@Composable
private fun OffsetButton(text: String, shapes: ToggleButtonShapes, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonShapes(shape = shapes.shape, pressedShape = shapes.pressedShape),
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.heightIn(min = OFFSET_HEIGHT),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@StringRes
private fun LyricsStatus.label(): Int = when (this) {
    LyricsStatus.Idle -> R.string.status_nothing_playing
    LyricsStatus.Loading -> R.string.status_loading
    LyricsStatus.Failed -> R.string.status_failed
    is LyricsStatus.Ready -> when (lyrics) {
        is Lyrics.Synced -> R.string.status_synced
        is Lyrics.Plain -> R.string.status_plain
        Lyrics.Instrumental -> R.string.status_instrumental
        Lyrics.NotFound -> R.string.status_not_found
    }
}

/**
 * The song the lyrics search was opened for. It's cleared when another song starts, so the search doesn't open
 * again by itself if that song comes back later.
 */
@Composable
internal fun rememberSearchTarget(trackKey: String?): MutableState<String?> {
    val target = rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(trackKey) {
        if (target.value != trackKey) target.value = null
    }
    return target
}
