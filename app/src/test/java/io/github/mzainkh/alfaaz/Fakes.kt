package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.lyrics.LrclibApi
import io.github.mzainkh.alfaaz.lyrics.LrclibTrack
import io.github.mzainkh.alfaaz.lyrics.LyricsDao
import io.github.mzainkh.alfaaz.lyrics.OffsetEntity
import io.github.mzainkh.alfaaz.lyrics.LyricsEntity
import kotlinx.coroutines.delay
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException

class FakeApi : LrclibApi {
    var requests = 0
    var offline = false
    var delayMs = 0L

    /** Null answers 404. */
    var answer: (String) -> LrclibTrack? = { LrclibTrack(trackName = it, syncedLyrics = "[00:01.00]$it") }

    override suspend fun get(track: String, artist: String, album: String?, durationSec: Long?): Response<LrclibTrack> {
        requests++
        delay(delayMs)
        if (offline) throw IOException("offline")
        return answer(track)?.let { Response.success(it) } ?: Response.error(404, "".toResponseBody())
    }

    /** What a free-text search finds; track and artist searches find nothing. */
    var searchAnswer: (String) -> List<LrclibTrack> = { emptyList() }

    /** One record by its id; null answers 404. */
    var recordAnswer: (Long) -> LrclibTrack? = { null }
    val recordRequests = mutableListOf<Long>()

    override suspend fun record(id: Long): Response<LrclibTrack> {
        recordRequests += id
        if (offline) throw IOException("offline")
        return recordAnswer(id)?.let { Response.success(it) } ?: Response.error(404, "".toResponseBody())
    }

    override suspend fun search(track: String?, artist: String?, q: String?): Response<List<LrclibTrack>> {
        if (offline) throw IOException("offline")
        return Response.success(q?.let(searchAnswer).orEmpty())
    }
}

class FakeDao : LyricsDao {
    val rows = mutableMapOf<String, LyricsEntity>()

    /** Writes fail, as they do when the phone's storage is full. */
    var full = false

    override suspend fun find(trackKey: String) = rows[trackKey]

    override suspend fun upsert(entity: LyricsEntity) {
        check(!full) { "disk full" }
        rows[entity.trackKey] = entity
    }

    val offsets = mutableMapOf<String, Long>()

    override suspend fun offset(trackKey: String) = offsets[trackKey]

    /** When each offset was last changed, as the real table's `changedAt`. */
    private val changed = mutableMapOf<String, Long>()

    override suspend fun upsertOffset(entity: OffsetEntity) {
        check(!full) { "disk full" }
        offsets[entity.trackKey] = entity.offsetMs
        changed[entity.trackKey] = entity.changedAt
    }

    override suspend fun deleteOffset(trackKey: String) {
        offsets.remove(trackKey)
        changed.remove(trackKey)
    }

    override suspend fun countOffsets() = offsets.size

    override suspend fun trimOffsets(keep: Int) {
        offsets.keys.sortedByDescending { changed[it] }.drop(keep).forEach { offsets.remove(it); changed.remove(it) }
    }

    var trims = 0

    override suspend fun count() = rows.size

    override suspend fun trim(keep: Int) {
        trims++
        rows.values.sortedWith(compareByDescending<LyricsEntity> { it.picked }.thenByDescending { it.fetchedAt })
            .drop(keep).forEach { rows.remove(it.trackKey) }
    }

    override suspend fun deleteLyrics() = rows.clear()

    override suspend fun deleteOffsets() {
        offsets.clear()
        changed.clear()
    }
}
