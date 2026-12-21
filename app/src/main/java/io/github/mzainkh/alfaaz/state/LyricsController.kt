package io.github.mzainkh.alfaaz.state

import io.github.mzainkh.alfaaz.lyrics.LrclibTrack
import io.github.mzainkh.alfaaz.lyrics.Lyrics
import kotlinx.coroutines.flow.StateFlow

sealed interface LyricsStatus {
    data object Idle : LyricsStatus
    data object Loading : LyricsStatus
    data object Failed : LyricsStatus
    /** [picked]: chosen by the user in Search lyrics rather than matched. */
    data class Ready(val lyrics: Lyrics, val picked: Boolean = false) : LyricsStatus
}

data class LyricsUiState(
    val trackKey: String? = null,
    val title: String = "",
    val artist: String = "",
    val sourcePackage: String = "",
    val status: LyricsStatus = LyricsStatus.Idle,
    val activeIndex: Int = -1,
    val offsetMs: Long = 0,
)

/** The single source of truth shared by the car screen and the phone UI. */
interface LyricsController {
    val state: StateFlow<LyricsUiState>
    fun refresh() {}

    /** LRCLIB's results for [text], for the user to pick from. Throws when LRCLIB can't be asked. */
    suspend fun search(text: String): List<LrclibTrack> = emptyList()

    /** Keeps [track] as the lyrics of [trackKey]; ignored unless that song is still playing. */
    fun pick(trackKey: String, track: LrclibTrack) {}
    fun nudgeOffset(deltaMs: Long) {}
    fun resetOffset() {}
}
