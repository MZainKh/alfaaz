package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.lyrics.LrclibClient
import io.github.mzainkh.alfaaz.lyrics.LrclibTrack
import io.github.mzainkh.alfaaz.lyrics.Lyrics
import io.github.mzainkh.alfaaz.lyrics.LyricsRepository
import io.github.mzainkh.alfaaz.lyrics.MAX_CACHED_SONGS
import io.github.mzainkh.alfaaz.lyrics.MAX_SAVED_OFFSETS
import io.github.mzainkh.alfaaz.lyrics.TrackQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        assertTrue(repository.lyrics(query).lyrics is Lyrics.Synced)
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
        assertTrue(repository.lyrics(query, refresh = true).lyrics is Lyrics.Synced)
        api.offline = false
        api.answer = { null }
        assertTrue(repository.lyrics(query, refresh = true).lyrics is Lyrics.Synced)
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
        assertFalse(query.cacheKey in dao.rows)
        assertEquals(-300, repository.lyrics(query).offsetMs)
    }

    @Test
    fun resettingTheOffsetForgetsIt() = runTest {
        repository.lyrics(query)
        repository.setOffset(query.cacheKey, 400)
        repository.setOffset(query.cacheKey, 0)
        assertTrue(dao.offsets.isEmpty())
        assertEquals(0, repository.lyrics(query).offsetMs)
    }

    @Test
    fun clearForgetsLyricsAndOffsets() = runTest {
        repository.lyrics(query)
        repository.setOffset(query.cacheKey, 400)
        repository.clear()
        assertTrue(dao.rows.isEmpty() && dao.offsets.isEmpty())
        repository.lyrics(query)
        assertEquals(2, api.requests)
    }

    @Test
    fun aLookupBegunBeforeAClearSavesNothing() = runTest {
        api.delayMs = 1_000
        val lookup = async { repository.lyrics(query) }
        runCurrent()
        repository.clear()
        assertTrue(lookup.await().lyrics is Lyrics.Synced)
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun anOffsetBegunBeforeAClearIsDropped() = runTest {
        val stamp = repository.stamp()
        repository.clear()
        repository.setOffset(query.cacheKey, 400, stamp)
        assertTrue(dao.offsets.isEmpty())
        repository.setOffset(query.cacheKey, 400)
        assertEquals(400L, dao.offsets[query.cacheKey])
    }

    @Test
    fun keepsOnlyTheMostRecentlyChangedOffsets() = runTest {
        repeat(MAX_SAVED_OFFSETS + 1) {
            time++
            repository.setOffset("song $it", 100)
        }
        assertEquals(MAX_SAVED_OFFSETS, dao.offsets.size)
        assertFalse("song 0" in dao.offsets)
        assertEquals(100L, dao.offsets["song $MAX_SAVED_OFFSETS"])
    }

    @Test
    fun changingAnOffsetAgainKeepsIt() = runTest {
        repeat(MAX_SAVED_OFFSETS) {
            time++
            repository.setOffset("song $it", 100)
        }
        time++
        repository.setOffset("song 0", 200)
        time++
        repository.setOffset("one more", 100)
        assertEquals(200L, dao.offsets["song 0"])
        assertFalse("song 1" in dao.offsets)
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
    fun storedLyricsSayWhetherTheUserPickedThem() = runTest {
        api.answer = { LrclibTrack(trackName = it, syncedLyrics = "[00:01.00]$it", id = 7) }
        assertFalse(repository.lyrics(query).picked)
        assertTrue(repository.save(query.cacheKey, LrclibTrack(trackName = "Song", syncedLyrics = "[00:01.00]by hand", id = 42)).picked)
        // Read back from the cache, and after a refresh fetches the record again.
        assertTrue(repository.lyrics(query).picked)
        api.recordAnswer = { LrclibTrack(trackName = "Song", syncedLyrics = "[00:01.00]again", id = it) }
        assertTrue(repository.lyrics(query, refresh = true).picked)
    }

    @Test
    fun aPickStartedBeforeAClearIsDropped() = runTest {
        val stamp = repository.stamp()
        repository.clear()
        repository.save(query.cacheKey, LrclibTrack(trackName = "Song", plainLyrics = "by hand"), stamp)
        assertTrue(dao.rows.isEmpty())
    }

    @Test
    fun searchAsksLrclib() = runTest {
        api.searchAnswer = { listOf(LrclibTrack(trackName = it)) }
        assertEquals(listOf("Someone Song"), repository.search("Someone Song").map { it.trackName })
    }

    @Test
    fun aMatchKeepsTheIdOfItsLrclibRecord() = runTest {
        api.answer = { LrclibTrack(trackName = it, syncedLyrics = "[00:01.00]$it", id = 7) }
        repository.lyrics(query)
        assertEquals(7L, dao.rows.getValue(query.cacheKey).lrclibId)
        assertFalse(dao.rows.getValue(query.cacheKey).picked)
    }

    @Test
    fun refreshFetchesAPickedRecordAgainInsteadOfMatching() = runTest {
        repository.save(query.cacheKey, LrclibTrack(trackName = "Song", syncedLyrics = "[00:01.00]by hand", id = 42))
        api.recordAnswer = { LrclibTrack(trackName = "Song", syncedLyrics = "[00:01.00]fixed on LRCLIB", id = it) }
        val refreshed = repository.lyrics(query, refresh = true)
        assertEquals("fixed on LRCLIB", (refreshed.lyrics as Lyrics.Synced).lines.single().text)
        assertEquals(listOf(42L), api.recordRequests)
        assertEquals(0, api.requests)
        val row = dao.rows.getValue(query.cacheKey)
        assertTrue(row.picked)
        assertEquals(42L, row.lrclibId)
    }

    @Test
    fun aPickStaysWhenItsRecordIsGoneOrUnreachable() = runTest {
        repository.save(query.cacheKey, LrclibTrack(trackName = "Song", syncedLyrics = "[00:01.00]by hand", id = 42))
        api.recordAnswer = { null }
        assertEquals("by hand", (repository.lyrics(query, refresh = true).lyrics as Lyrics.Synced).lines.single().text)
        api.offline = true
        assertEquals("by hand", (repository.lyrics(query, refresh = true).lyrics as Lyrics.Synced).lines.single().text)
        assertTrue(dao.rows.getValue(query.cacheKey).picked)
        assertEquals(0, api.requests)
    }

    @Test
    fun aPickWithoutAnIdIsKeptWithoutAsking() = runTest {
        repository.save(query.cacheKey, LrclibTrack(trackName = "Song", plainLyrics = "by hand"))
        assertEquals(Lyrics.Plain(listOf("by hand")), repository.lyrics(query, refresh = true).lyrics)
        assertEquals(0, api.requests)
        assertTrue(api.recordRequests.isEmpty())
    }
}
