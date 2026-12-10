package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.lyrics.LrclibClient
import io.github.mzainkh.alfaaz.lyrics.QueryNormalizer
import io.github.mzainkh.alfaaz.lyrics.TrackQuery
import io.github.mzainkh.alfaaz.lyrics.lrclibApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class LrclibClientTest {
    private val server = MockWebServer()
    private val pauses = mutableListOf<Long>()
    private val client by lazy {
        LrclibClient(lrclibApi("Test/1 (url)", server.url("/").toString()), pause = { pauses += it }, jitter = { 0.1 })
    }
    private val query = TrackQuery("Song (Official Video)", "Someone", "Album", 200)

    @After
    fun tearDown() = server.shutdown()

    private fun reply(body: String, code: Int = 200) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private fun track(name: String = "Song", duration: Int = 200, synced: String? = null) =
        """{"trackName":"$name","artistName":"Someone","duration":$duration,"instrumental":false,""" +
            """"syncedLyrics":${synced?.let { "\"$it\"" }},"plainLyrics":"p","unknownField":1}"""

    @Test
    fun sendsTheCleanedQueryAndIdentifiesItself() = runTest {
        reply(track(synced = "[00:01.00]a"))
        assertEquals("[00:01.00]a", client.find(query)?.syncedLyrics)
        val request = server.takeRequest()
        val url = request.requestUrl!!
        assertEquals("/api/get", url.encodedPath)
        assertEquals("Song", url.queryParameter("track_name"))
        assertEquals("Someone", url.queryParameter("artist_name"))
        assertEquals("Album", url.queryParameter("album_name"))
        assertEquals("200", url.queryParameter("duration"))
        assertEquals("Test/1 (url)", request.getHeader("User-Agent"))
    }

    @Test
    fun omitsUnknownAlbumAndDuration() = runTest {
        reply(track())
        client.find(query.copy(album = null, durationSec = null))
        val url = server.takeRequest().requestUrl!!
        assertEquals(setOf("track_name", "artist_name"), url.queryParameterNames)
    }

    @Test
    fun cutsAHugeAlbumLikeTitleAndArtist() = runTest {
        reply(track())
        client.find(query.copy(album = "a".repeat(100_000)))
        val url = server.takeRequest().requestUrl!!
        assertEquals("a".repeat(QueryNormalizer.MAX_LENGTH), url.queryParameter("album_name"))
    }

    @Test
    fun searchesAfterA404AndPrefersSyncedLyricsOfAboutTheSameLength() = runTest {
        reply("""{"name":"TrackNotFound"}""", 404)
        reply(
            "[" + listOf(
                track(duration = 200),
                track(duration = 202, synced = "[00:01.00]right"),
                track(duration = 260, synced = "[00:01.00]too long"),
                track(name = "Another", synced = "[00:01.00]other song"),
            ).joinToString() + "]",
        )
        assertEquals("[00:01.00]right", client.find(query)?.syncedLyrics)
        server.takeRequest()
        assertEquals("/api/search", server.takeRequest().requestUrl!!.encodedPath)
    }

    @Test
    fun fallsBackToAFreeTextSearchThenGivesUp() = runTest {
        reply("{}", 404)
        reply("[]")
        reply("[]")
        assertNull(client.find(query))
        server.takeRequest()
        server.takeRequest()
        assertEquals("Someone Song", server.takeRequest().requestUrl!!.queryParameter("q"))
        assertEquals(3, server.requestCount)
    }

    @Test
    fun takesALiveRecordingListedWithoutItsVenueButNotOneFromElsewhere() = runTest {
        val elsewhere = track(name = "Song (Live at the Barn)", synced = "[00:01.00]elsewhere")
        val unnamed = track(name = "Song (Live)", synced = "[00:01.00]unnamed")
        reply("{}", 404)
        reply("[$elsewhere, $unnamed]")
        assertEquals("[00:01.00]unnamed", client.find(query.copy(title = "Song (Live at the Hall)"))?.syncedLyrics)

        reply("{}", 404)
        reply("[$elsewhere]")
        reply("[$elsewhere]")
        assertNull(client.find(query.copy(title = "Song (Live at the Hall)")))
    }

    @Test
    fun retriesWithoutFeaturedArtists() = runTest {
        reply("{}", 404)
        reply("[]")
        reply("[]")
        reply("[${track()}]")
        assertEquals("Song", client.find(query.copy(title = "Song (feat. Guest)"))?.trackName)
        repeat(3) { server.takeRequest() }
        assertEquals("Song", server.takeRequest().requestUrl!!.queryParameter("track_name"))
    }

    @Test
    fun waitsAsAskedAfterA429() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "2"))
        reply(track())
        assertEquals("Song", client.find(query)?.trackName)
        assertEquals(listOf(2_200L), pauses)
    }

    @Test
    fun treatsARedirectAsAFailureInsteadOfFollowingIt() = runTest {
        val elsewhere = MockWebServer()
        try {
            elsewhere.enqueue(MockResponse().setBody(track()))
            elsewhere.enqueue(MockResponse().setBody(track()))
            // A plain http:// target too: following it would send the query in the clear.
            val target = elsewhere.url("/api/get").newBuilder().scheme("http").build()
            listOf(301, 302).forEach { code ->
                server.enqueue(MockResponse().setResponseCode(code).addHeader("Location", target))
                assertThrows(IOException::class.java) { runBlocking { client.find(query) } }
            }
            assertEquals(2, server.requestCount)
            assertEquals(0, elsewhere.requestCount)
        } finally {
            elsewhere.shutdown()
        }
    }

    @Test(expected = IOException::class)
    fun reportsServerErrors() = runTest {
        reply("", 500)
        client.find(query)
    }

    @Test
    fun searchesEachPartOfAPipeTitleByNameAlone() = runTest {
        val pipe = query.copy(title = "Show | Season 1 | Song | Singer", artist = "Show Channel")
        reply("{}", 404)
        reply("[]")
        reply("[]")
        reply("[${track(synced = "[00:01.00]found")}]")
        assertEquals("[00:01.00]found", client.find(pipe)?.syncedLyrics)
        repeat(3) { server.takeRequest() }
        val url = server.takeRequest().requestUrl!!
        assertEquals("Song", url.queryParameter("track_name"))
        assertNull(url.queryParameter("artist_name"))
    }

    @Test
    fun aPipeSegmentStillNeedsTheRightLength() = runTest {
        reply("{}", 404)
        reply("[]")
        reply("[]")
        reply("[${track(duration = 260, synced = "[00:01.00]too long")}]")
        reply("[]")
        assertNull(client.find(query.copy(title = "Show | Song | Singer", artist = "Show Channel")))
        assertEquals(5, server.requestCount)
    }
}
