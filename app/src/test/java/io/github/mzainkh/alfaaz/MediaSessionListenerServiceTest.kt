package io.github.mzainkh.alfaaz

import android.app.Application
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import io.github.mzainkh.alfaaz.media.MediaSessionListenerService
import io.github.mzainkh.alfaaz.media.NowPlayingRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Which player's song is shown as sessions appear, play and pause. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MediaSessionListenerServiceTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = shadowOf(app.getSystemService(MediaSessionManager::class.java))
    private val service = Robolectric.buildService(MediaSessionListenerService::class.java).create()

    private val youTube = "com.google.android.youtube"
    private val spotify = "com.spotify.music"
    private val shown get() = NowPlayingRepository.playback.value?.packageName

    @After
    fun tearDown() {
        service.destroy()
    }

    private fun state(state: Int) = PlaybackState.Builder().setState(state, 0, 1f).build()

    private fun player(pkg: String, artist: String? = "Artist", state: Int = PlaybackState.STATE_PAUSED) =
        MediaController(app, MediaSession(app, pkg).sessionToken).also {
            shadowOf(it).setPackageName(pkg)
            shadowOf(it).setPlaybackState(state(state))
            shadowOf(it).setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Song")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                    .build(),
            )
        }

    private fun MediaController.change(state: Int) = shadowOf(this).executeOnPlaybackStateChanged(state(state))

    @Test
    fun showsASongThatWasPausedInYouTubeBeforeAlfaazStarted() {
        manager.addController(player(youTube))
        service.get().onListenerConnected()
        assertEquals(youTube, shown)
    }

    @Test
    fun showsNothingForAPausedSessionWithoutAnArtist() {
        manager.addController(player(youTube, artist = null))
        service.get().onListenerConnected()
        assertNull(shown)
    }

    @Test
    fun aPausedGuessGivesWayWhenSpotifyOpens() {
        manager.addController(player(youTube))
        service.get().onListenerConnected()
        assertEquals(youTube, shown)
        manager.addController(player(spotify))
        assertEquals(spotify, shown)
    }

    @Test
    fun aPlayerThatWasPlayingStaysWhenSpotifyOpens() {
        val playing = player(youTube, state = PlaybackState.STATE_PLAYING)
        manager.addController(playing)
        service.get().onListenerConnected()
        playing.change(PlaybackState.STATE_PAUSED)
        manager.addController(player(spotify))
        assertEquals(youTube, shown)
    }

    @Test
    fun keepsShowingThePausedSongWhileItStartsToPlay() {
        val paused = player(youTube)
        manager.addController(paused)
        service.get().onListenerConnected()
        paused.change(PlaybackState.STATE_BUFFERING)
        assertEquals(youTube, shown)
    }
}
