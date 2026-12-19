package io.github.mzainkh.alfaaz.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.mzainkh.alfaaz.AppGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Page { WELCOME, NOW_PLAYING, SETTINGS }

/** Rounded corners on Settings while a back swipe shrinks it, as Android's own back preview has. */
private val PREVIEW_CORNER = 28.dp

/**
 * Now playing, with settings one tap away. Without notification access the app opens on a welcome page that
 * explains it, and moves on once it is on.
 * Settings slides in from the end of the line. A back swipe shrinks it and lets Now Playing show beneath;
 * letting go goes back, and cancelling springs it back.
 */
@Composable
fun MainScreen(graph: AppGraph) {
    val hasAccess = rememberNotificationAccess()
    var page by rememberSaveable { mutableStateOf(if (hasAccess) Page.NOW_PLAYING else Page.WELCOME) }
    val pages = remember { SeekableTransitionState(page) }
    // How far a back swipe has gone (0 while there is none), and from which side.
    val swipe = remember { Animatable(0f) }
    var swiping by remember { mutableStateOf(false) }
    var fromLeft by remember { mutableStateOf(true) }
    val leaving = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val motion = MaterialTheme.motionScheme

    LaunchedEffect(hasAccess) {
        if (hasAccess && page == Page.WELCOME) page = Page.NOW_PLAYING
    }

    // A tap, or the end of a swipe, moves the pages to where they should be.
    LaunchedEffect(page) {
        pages.animateTo(page)
        swiping = false
        swipe.snapTo(0f)
        leaving.snapTo(0f)
    }

    PredictiveBackHandler(enabled = page == Page.SETTINGS) { events ->
        var moved = false
        try {
            events.collect { event ->
                if (!moved) {
                    moved = true
                    swiping = true
                    // Both pages stay on screen, Settings over Now Playing, until the swipe ends.
                    pages.seekTo(0f, Page.NOW_PLAYING)
                }
                fromLeft = event.swipeEdge == BackEventCompat.EDGE_LEFT
                swipe.snapTo(event.progress)
            }
            // Let go: Settings fades away over the preview, then the pages settle. Without a swipe, as with
            // the back button, it slides away like a tap on the arrow.
            if (moved) leaving.animateTo(1f, motion.fastEffectsSpec())
            page = Page.NOW_PLAYING
        } catch (cancelled: CancellationException) {
            scope.launch {
                swipe.animateTo(0f, motion.defaultSpatialSpec())
                pages.animateTo(Page.SETTINGS)
                swiping = false
            }
            throw cancelled
        }
    }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    rememberTransition(pages, label = "pages").AnimatedContent(
        transitionSpec = {
            if (swiping) {
                // Now Playing waits underneath; Settings moves with the finger and is drawn on top.
                (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished).apply { targetContentZIndex = -1f }
            } else {
                val sign = slideSign(toSettings = targetState == Page.SETTINGS || initialState == Page.WELCOME, rtl = rtl)
                (slideInHorizontally(motion.defaultSpatialSpec()) { it * sign / 4 } + fadeIn(motion.defaultEffectsSpec()))
                    .togetherWith(slideOutHorizontally(motion.defaultSpatialSpec()) { -it * sign / 4 } + fadeOut(motion.defaultEffectsSpec()))
            }
        },
    ) { shown ->
        when (shown) {
            Page.WELCOME -> WelcomeScreen(onLater = { page = Page.NOW_PLAYING })
            Page.NOW_PLAYING -> NowPlayingScreen(graph, hasAccess, onSettings = { page = Page.SETTINGS })
            Page.SETTINGS -> Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val progress = swipe.value
                    if (progress > 0f || leaving.value > 0f) {
                        val scale = previewScale(progress)
                        scaleX = scale
                        scaleY = scale
                        translationX = previewShift(progress, fromLeft, size.width / 20 - 8.dp.toPx())
                        alpha = 1f - leaving.value
                        shape = RoundedCornerShape(PREVIEW_CORNER)
                        clip = true
                    }
                },
            ) {
                SettingsScreen(graph.settings, hasAccess, onBack = { page = Page.NOW_PLAYING }, onClearSaved = graph::clearSavedLyrics)
            }
        }
    }
}
