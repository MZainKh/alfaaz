package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.lyrics.LrclibClient
import io.github.mzainkh.alfaaz.lyrics.LrclibTrack
import io.github.mzainkh.alfaaz.lyrics.Lyrics
import io.github.mzainkh.alfaaz.lyrics.LyricsRepository
import io.github.mzainkh.alfaaz.lyrics.MAX_CACHED_SONGS
import io.github.mzainkh.alfaaz.lyrics.TrackQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class LyricsRepositoryTest {
    private val api = FakeApi()
    private var time = 0L
    private val dao = FakeDao()
    private val repository = LyricsRepository(LrclibClient(api), dao) { time }
    private val query = TrackQuery("Song", "Someone", null, 200)

    @Test
    fun fetchesOnceThenServesTheCache() = runTest {
        repository.lyrics(query)
        assert(repository.lyrics(query).lyrics is Lyrics.Synced)
        assertEquals(1, api.requests)
    }

    @Test
    fun remembersAMissForADay() = runTest {
        api.answer = { null }
        assertEquals(Lyrics.NotFound, repository.lyrics(query).lyrics)
        time = 23 * 3_600_000L
        repository.lyrics(query)
        assertEquals(1, api.requests)
        time = 25 * 3_600_000L
        repository.lyrics(query)
        assertEquals(2, api.requests)
    }

    @Test
    fun refreshAsksAgainAndKeepsTheOffset() = runTest {
        repository.lyrics(query)
        repository.setOffset(query.cacheKey, 500)
        api.answer = { LrclibTrack(trackName = it, instrumental = true) }
        val refreshed = repository.lyrics(query, refresh = true)
        assertEquals(Lyrics.Instrumental, refreshed.lyrics)
        assertEquals(500, refreshed.offsetMs)
    }

    @Test
    fun failedOrEmptyRefreshKeepsCachedLyrics() = runTest {
        repository.lyrics(query)
        api.offline = true
        assert(repository.lyrics(query, refresh = true).lyrics is Lyrics.Synced)
        api.offline = false
        api.answer = { null }
        assert(repository.lyrics(query, refresh = true).lyrics is Lyrics.Synced)
    }

    @Test(expected = IOException::class)
    fun reportsFailureWhenNothingIsCached() = runTest {
        api.offline = true
        repository.lyrics(query)
    }

    @Test
    fun offsetOutlivesTheCachedLyrics() = runTest {
        repository.lyrics(query)
        repository.setOffset(query.cacheKey, -300)
        repeat(MAX_CACHED_SONGS) {
            time++
            repository.lyrics(TrackQuery("Other $it", "Someone", null, 200))
        }
        assertEquals(MAX_CACHED_SONGS, dao.rows.size)
        assert(query.cacheKey !in dao.rows)
        assertEquals(-300, repository.lyrics(query).offsetMs)
    }

    @Test
    fun resettingTheOffsetForgetsIt() = runTest {
        repository.lyrics(query)
        repository.setOffset(query.cacheKey, 400)
        repository.setOffset(query.cacheKey, 0)
        assert(dao.offsets.isEmpty())
        assertEquals(0, repository.lyrics(query).offsetMs)
    }

    @Test
    fun clearForgetsLyricsAndOffsets() = runTest {
        repository.lyrics(query)
        repository.setOffset(query.cacheKey, 400)
        repository.clear()
        assert(dao.rows.isEmpty() && dao.offsets.isEmpty())
        repository.lyrics(query)
        assertEquals(2, api.requests)
    }

    @Test
    fun aLookupBegunBeforeAClearSavesNothing() = runTest {
        api.delayMs = 1_000
        val lookup = async { repository.lyrics(query) }
        runCurrent()
        repository.clear()
        assert(lookup.await().lyrics is Lyrics.Synced)
        assert(dao.rows.isEmpty())
    }

    @Test
    fun anOffsetBegunBeforeAClearIsDropped() = runTest {
        val stamp = repository.stamp()
        repository.clear()
        repository.setOffset(query.cacheKey, 400, stamp)
        assert(dao.offsets.isEmpty())
        repository.setOffset(query.cacheKey, 400)
        assertEquals(400L, dao.offsets[query.cacheKey])
    }

    @Test
    fun trimsOnlyOverTheLimit() = runTest {
        repository.lyrics(query)
        assertEquals(0, dao.trims)
    }

    @Test
    fun aPickedResultBecomesTheSongsLyricsAndKeepsItsOffset() = runTest {
        api.answer = { null }
        repository.lyrics(query)
        repository.setOffset(query.cacheKey, 250)
        val picked = repository.save(query.cacheKey, LrclibTrack(trackName = "Song", syncedLyrics = "[00:02.00]by hand"))
        assertEquals(250, picked.offsetMs)
        assertEquals("by hand", (picked.lyrics as Lyrics.Synced).lines.single().text)
        // Played again later, the pick comes from the cache.
        val requests = api.requests
        assertEquals(picked.lyrics, repository.lyrics(query).lyrics)
        assertEquals(requests, api.requests)
    }

    @Test
    fun aPickStartedBeforeAClearIsDropped() = runTest {
        val stamp = repository.stamp()
        repository.clear()
        repository.save(query.cacheKey, LrclibTrack(trackName = "Song", plainLyrics = "by hand"), stamp)
        assert(dao.rows.isEmpty())
    }

    @Test
    fun searchAsksLrclib() = runTest {
        api.searchAnswer = { listOf(LrclibTrack(trackName = it)) }
        assertEquals(listOf("Someone Song"), repository.search("Someone Song").map { it.trackName })
    }

}
