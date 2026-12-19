package io.github.mzainkh.alfaaz.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

private const val MISS_TTL_MS = 24 * 60 * 60 * 1000L

/** Songs kept in the cache; the least recently fetched go first. */
const val MAX_CACHED_SONGS = 1000

/** Timing corrections kept; the least recently changed go first. */
const val MAX_SAVED_OFFSETS = 1000

data class StoredLyrics(val lyrics: Lyrics, val offsetMs: Long, val picked: Boolean = false)

class LyricsRepository(
    private val client: LrclibClient,
    private val dao: LyricsDao,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** LRCLIB asks clients to send requests one at a time. */
    private val network = Mutex()

    /** Orders writes against [clear], so that a write begun before a clear never brings data back. */
    private val writes = Mutex()

    @Volatile
    private var generation = 0L

    /** Taken when a write begins; the write is dropped if [clear] ran since. */
    fun stamp(): Long = generation

    /** Cached lyrics when usable, without touching the network. */
    suspend fun cached(query: TrackQuery): StoredLyrics? =
        dao.find(query.cacheKey)?.takeIf { it.isUsable() }?.let { stored(it) }

    /**
     * Cached lyrics when usable, otherwise a fetch. A failed or empty fetch never replaces lyrics
     * already cached. Throws [IOException] when the network is needed, fails, and nothing is cached.
     */
    suspend fun lyrics(query: TrackQuery, refresh: Boolean = false): StoredLyrics {
        val stamp = stamp()
        val cached = dao.find(query.cacheKey)
        if (cached != null && !refresh && cached.isUsable()) return stored(cached)
        // Only Search lyrics changes a pick, so a refresh fetches the same record again, or keeps it.
        val pickedId = cached?.takeIf { it.picked }?.let { it.lrclibId ?: return stored(it) }
        val kept = cached?.takeUnless { it.isMiss() }
        val found = try {
            network.withLock { if (pickedId != null) client.record(pickedId) else client.find(query) }
        } catch (e: IOException) {
            return kept?.let { stored(it) } ?: throw e
        }
        if (found == null && kept != null) return stored(kept)

        return store(query.cacheKey, found, stamp, picked = pickedId != null)
    }

    /** Free-text search, for the user to pick from. Throws [IOException] when LRCLIB can't be asked. */
    suspend fun search(text: String): List<LrclibTrack> = network.withLock { client.search(text) }

    /** Keeps [track], picked by the user, as the lyrics of [trackKey] until the user picks another. */
    suspend fun save(trackKey: String, track: LrclibTrack, stamp: Long = stamp()): StoredLyrics =
        store(trackKey, track, stamp, picked = true)

    private suspend fun store(trackKey: String, found: LrclibTrack?, stamp: Long, picked: Boolean = false): StoredLyrics {
        val entity = LyricsEntity(
            trackKey = trackKey,
            synced = found?.syncedLyrics,
            plain = found?.plainLyrics,
            instrumental = found?.instrumental == true,
            fetchedAt = now(),
            lrclibId = found?.id,
            picked = picked,
        )
        write(stamp) {
            dao.upsert(entity)
            if (dao.count() > MAX_CACHED_SONGS) dao.trim(MAX_CACHED_SONGS)
        }
        // Read after the fetch: the offset may have been changed while the request was in flight.
        return stored(entity)
    }

    suspend fun setOffset(trackKey: String, offsetMs: Long, stamp: Long = stamp()) = write(stamp) {
        if (offsetMs == 0L) {
            dao.deleteOffset(trackKey)
        } else {
            dao.upsertOffset(OffsetEntity(trackKey, offsetMs, changedAt = now()))
            if (dao.countOffsets() > MAX_SAVED_OFFSETS) dao.trimOffsets(MAX_SAVED_OFFSETS)
        }
    }

    /** Forgets every song: cached lyrics and timing corrections. */
    suspend fun clear() = writes.withLock {
        generation++
        dao.clear()
    }

    /** A write that fails, as when storage is full, is dropped: the lyrics and timing still work until the app closes. */
    private suspend fun write(stamp: Long, block: suspend () -> Unit) = writes.withLock {
        if (stamp != generation) return@withLock
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun LyricsEntity.isMiss() = synced == null && plain == null && !instrumental

    /** A miss is retried after a day. */
    private fun LyricsEntity.isUsable() = !isMiss() || now() - fetchedAt < MISS_TTL_MS

    private suspend fun stored(entity: LyricsEntity) = StoredLyrics(
        LrcParser.toLyrics(entity.synced, entity.plain, entity.instrumental),
        dao.offset(entity.trackKey) ?: 0,
        entity.picked,
    )
}
