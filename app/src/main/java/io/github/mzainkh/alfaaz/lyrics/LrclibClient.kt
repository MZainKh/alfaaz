package io.github.mzainkh.alfaaz.lyrics

import kotlinx.coroutines.delay
import retrofit2.Response
import java.io.IOException
import kotlin.math.abs
import kotlin.random.Random

private const val DURATION_TOLERANCE_SEC = 3

/** Fewer consonants than this are shared by too many titles to say two are the same song. */
private const val MIN_SKELETON = 3
private const val DEFAULT_RETRY_AFTER_SEC = 5L
private const val MAX_RETRY_AFTER_SEC = 60L

/** The longest length LRCLIB accepts, so a longer video can't be one of its songs. */
private const val MAX_DURATION_SEC = 3600L

data class TrackQuery(val title: String, val artist: String, val album: String?, val durationSec: Long?) {
    val cacheKey: String = QueryNormalizer.artist(artist).let { name ->
        "$name|${QueryNormalizer.title(title, name)}|${durationSec ?: 0}".lowercase()
    }
}

class LrclibClient(
    private val api: LrclibApi,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val jitter: () -> Double = { Random.nextDouble(0.3) },
) {
    /** The best match, or null when LRCLIB has none. Throws [IOException] if it cannot be asked. */
    suspend fun find(query: TrackQuery): LrclibTrack? {
        val duration = query.durationSec?.takeIf { it > 0 }
        if (duration != null && duration > MAX_DURATION_SEC) return null
        val artist = QueryNormalizer.artist(query.artist)
        val title = QueryNormalizer.title(query.title, artist)
        val album = query.album?.take(QueryNormalizer.MAX_LENGTH)
        body { api.get(title, artist, album, duration) }?.let { return it }
        match(title, artist, duration)?.let { return it }

        val shortTitle = QueryNormalizer.withoutFeaturing(title)
        val shortArtist = QueryNormalizer.withoutFeaturing(artist)
        if (shortTitle != title || shortArtist != artist) match(shortTitle, shortArtist, duration)?.let { return it }

        // A channel that splits its titles with | is rarely the artist, so each part is asked about by name alone.
        // That finds every song of the name, so the artist or album must be named beside it or by the channel.
        for (segment in QueryNormalizer.pipeSegments(title, artist)) {
            val named = NamesIn("${title.replace(segment, "|")} | $artist")
            best(body { api.search(track = segment) }.orEmpty(), segment, "", duration, named)?.let { return it }
        }
        return null
    }

    /** Everything a free-text search finds, synced lyrics first, for the user to choose from. */
    suspend fun search(text: String): List<LrclibTrack> {
        val q = text.trim().take(QueryNormalizer.MAX_LENGTH)
        if (q.isEmpty()) return emptyList()
        return body { api.search(q = q) }.orEmpty().sortedBy { it.syncedLyrics.isNullOrBlank() }
    }

    /** The LRCLIB record with this [id], or null when it is gone. Throws [IOException] if it cannot be asked. */
    suspend fun record(id: Long): LrclibTrack? = body { api.record(id) }

    private suspend fun match(title: String, artist: String, duration: Long?): LrclibTrack? =
        best(body { api.search(track = title, artist = artist) }.orEmpty(), title, artist, duration)
            ?: best(body { api.search(q = "$artist $title") }.orEmpty(), title, artist, duration)

    /**
     * Same title and about the same length; synced lyrics win, then the closest duration. If [named] is given, the
     * artist or album must be in it. Otherwise an equal title is enough, since a label may be reported as the
     * artist, but a title that only contains the other needs the same [artist] too.
     */
    private fun best(
        results: List<LrclibTrack>,
        title: String,
        artist: String,
        duration: Long?,
        named: NamesIn? = null,
    ): LrclibTrack? {
        val wanted = title.lowercase()
        // A live recording may be listed without saying where it was, but another venue is another song.
        val unnamedVenue = QueryNormalizer.withoutVenue(wanted)
        fun distance(track: LrclibTrack) =
            if (duration == null || track.duration == null) 0.0 else abs(track.duration - duration)
        return results
            .filter {
                val name = QueryNormalizer.title(it.trackName).lowercase()
                val equal = name == wanted || name == unnamedVenue
                val sameTitle = name.isNotEmpty() && (equal || name in wanted || wanted in name) &&
                    if (named != null) {
                        named.artist(it.artistName) || named.album(it.albumName.orEmpty())
                    } else {
                        // "Artist - Song" from a label's channel names the artist beside the title.
                        equal || sameArtist(it.artistName, artist) ||
                            (name in wanted && NamesIn(wanted.replace(name, "|")).artist(it.artistName))
                    }
                (sameTitle || sameSongInAnotherScript(it, title, artist)) && distance(it) <= DURATION_TOLERANCE_SEC
            }
            .minWithOrNull(compareBy<LrclibTrack> { it.syncedLyrics.isNullOrBlank() }.thenBy(::distance))
    }

    /**
     * LRCLIB may list a song under a Latin title that the player reports in Arabic script, or the other way round.
     * The spellings can't be compared, so the consonants must match instead, and the artist too, since short
     * consonant patterns are shared by more songs than spellings are.
     */
    private fun sameSongInAnotherScript(track: LrclibTrack, title: String, artist: String): Boolean {
        val found = QueryNormalizer.title(track.trackName)
        if (!QueryNormalizer.inOtherScripts(title, found)) return false
        val skeleton = QueryNormalizer.skeleton(title)
        return skeleton.length >= MIN_SKELETON && skeleton == QueryNormalizer.skeleton(found) && sameArtist(track.artistName, artist)
    }

    private fun sameArtist(found: String, wanted: String): Boolean {
        val a = QueryNormalizer.fold(found)
        val b = QueryNormalizer.fold(wanted)
        if (a.isNotEmpty() && a == b) return true
        // A name this short sits inside too many others to count.
        if (minOf(a.length, b.length) >= MIN_SKELETON && (a in b || b in a)) return true
        val skeleton = QueryNormalizer.skeleton(wanted)
        return skeleton.length >= MIN_SKELETON && skeleton == QueryNormalizer.skeleton(found)
    }

    /** The response body, or null for 404. One retry after a 429 that asks for a short wait. */
    private suspend fun <T> body(request: suspend () -> Response<T>): T? {
        var response = request()
        if (response.code() == 429) {
            val seconds = response.headers()["Retry-After"]?.toLongOrNull() ?: DEFAULT_RETRY_AFTER_SEC
            if (seconds <= MAX_RETRY_AFTER_SEC) {
                pause((seconds * 1000 * (1 + jitter())).toLong())
                response = request()
            }
        }
        return when {
            response.isSuccessful -> response.body()
            response.code() == 404 -> null
            else -> throw IOException("LRCLIB HTTP ${response.code()}")
        }
    }
}
