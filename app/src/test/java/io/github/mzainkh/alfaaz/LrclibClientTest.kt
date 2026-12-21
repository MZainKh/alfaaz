package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.lyrics.LrclibClient
import io.github.mzainkh.alfaaz.lyrics.QueryNormalizer
import io.github.mzainkh.alfaaz.lyrics.TrackQuery
import io.github.mzainkh.alfaaz.lyrics.lrclibApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.QueueDispatcher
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
        reply("[" + named("Song", "Singer", 200, "[00:01.00]found") + "]")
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

    private fun named(name: String, artist: String, duration: Int, synced: String, album: String = "") =
        """{"trackName":"$name","artistName":"$artist","albumName":"$album","duration":$duration,"instrumental":false,""" +
            """"syncedLyrics":"$synced","plainLyrics":"p"}"""

    /** A miss on /api/get, then [candidates] from the first search, and nothing from a second one if it's asked. */
    private fun searchFinds(vararg candidates: String, secondSearch: Boolean = true) {
        reply("""{"name":"TrackNotFound"}""", 404)
        reply("[" + candidates.joinToString() + "]")
        if (secondSearch) reply("[]")
    }

    private val arabic = TrackQuery("تملي معاك", "عمرو دياب", null, 267)

    @Test
    fun acceptsTheSameSongListedUnderALatinTitle() = runTest {
        searchFinds(
            named("Saaban alaya", "عمرو دياب", 268, "[00:01.00]another song"),
            named("Tamally maak", "عمرو دياب", 269, "[00:01.00]right"),
            secondSearch = false,
        )
        assertEquals("[00:01.00]right", client.find(arabic)?.syncedLyrics)

        searchFinds(named("Tamally Maak", "Amr Diab", 266, "[00:01.00]artist in Latin too"), secondSearch = false)
        assertEquals("[00:01.00]artist in Latin too", client.find(arabic)?.syncedLyrics)
    }

    @Test
    fun aLatinTitleMustAlsoMatchTheArtistAndLength() = runTest {
        listOf(
            named("Tamally maak", "Someone Else", 269, "[00:01.00]other artist"),
            named("Tamally maak", "عمرو دياب", 300, "[00:01.00]other recording"),
            named("Saaban alaya", "عمرو دياب", 267, "[00:01.00]other song"),
        ).forEach {
            searchFinds(it)
            assertNull(it, client.find(arabic))
        }
    }

    @Test
    fun aVeryShortArtistNameIsNotFoundInsideAnother() = runTest {
        // "A" sits inside almost any name, so a part that short can't vouch for the artist.
        searchFinds(named("Tamally maak", "Amr Diab", 268, "[00:01.00]another artist"))
        assertNull(client.find(arabic.copy(artist = "A")))
    }

    @Test
    fun tooShortASkeletonIsNotEnough() = runTest {
        // "آه يا ليل" and "Ah Ya Leil" both come down to two letters, which too many titles share.
        searchFinds(named("Ah Ya Leil", "شيرين", 300, "[00:01.00]too little to go on"))
        assertNull(client.find(TrackQuery("آه يا ليل", "شيرين", null, 300)))
    }

    @Test
    fun titlesInTheSameScriptStillNeedTheSameWords() = runTest {
        // "Song" and "Sing" share a skeleton, but within one script the spelling decides.
        searchFinds(named("Sing", "Someone", 200, "[00:01.00]another song"))
        assertNull(client.find(TrackQuery("Song", "Someone", null, 200)))
    }

    @Test
    fun aPipeSegmentHasNoArtistToMatchAcrossScripts() = runTest {
        reply("{}", 404)
        reply("[]")
        reply("[]")
        reply("[" + named("Tamally maak", "Show Channel", 200, "[00:01.00]unproven artist") + "]")
        reply("[]")
        assertNull(client.find(query.copy(title = "Show | تملي معاك | Singer", artist = "Show Channel")))
        assertEquals(5, server.requestCount)
    }

    @Test
    fun aSimilarTitleCountsOnlyForTheSameArtist() = runTest {
        val home = TrackQuery("Home", "Someone", null, 240)
        searchFinds(named("Home Again", "Another Band", 241, "[00:01.00]another song"))
        assertNull(client.find(home))

        searchFinds(named("Home Again", "Someone & Friend", 241, "[00:01.00]same artist"), secondSearch = false)
        assertEquals("[00:01.00]same artist", client.find(home)?.syncedLyrics)
    }

    @Test
    fun aLabelUploadNamesTheArtistBesideTheTitle() = runTest {
        reply("{}", 404)
        repeat(10) { reply("[" + named("Perfect", "Ed Sheeran", 263, "[00:01.00]p") + "]") }
        val upload = TrackQuery("Ed Sheeran - Perfect (Official Music Video)", "Atlantic Records", null, 263)
        assertEquals("[00:01.00]p", client.find(upload)?.syncedLyrics)
    }

    @Test
    fun aLengthMayDifferByThreeSecondsAndNoMore() = runTest {
        searchFinds(named("Song", "Someone", 203, "[00:01.00]close"), secondSearch = false)
        assertEquals("[00:01.00]close", client.find(query)?.syncedLyrics)
        searchFinds(named("Song", "Someone", 204, "[00:01.00]another recording"))
        assertNull(client.find(query))
    }

    @Test
    fun anEqualTitleMayNameTheArtistDifferently() = runTest {
        searchFinds(named("Song", "Some One Official", 200, "[00:01.00]right"), secondSearch = false)
        assertEquals("[00:01.00]right", client.find(query)?.syncedLyrics)
    }

    @Test
    fun aPipeSegmentNeedsItsArtistOrAlbumNamedBesideIt() = runTest {
        suspend fun finds(title: String, artist: String, album: String = ""): Boolean {
            server.dispatcher = QueueDispatcher()
            reply("{}", 404)
            repeat(2) { reply("[]") }
            repeat(3) { reply("[" + named("Song", artist, 200, "[00:01.00]a", album) + "]") }
            return client.find(query.copy(title = title, artist = "A Channel")) != null
        }
        listOf("Another Singer", "Morn", "A", "Song", "").forEach {
            assertEquals(it, false, finds("Song | Morning Routine | Day 12", it, album = "Song"))
        }
        assertEquals(true, finds("Song | Film | The Singer, Second Singer", "Second Singer feat. Unknown"))
        assertEquals(true, finds("Song | @TheSinger", "The Singer"))
        assertEquals(true, finds("Song | علي سيتي", "Ali Seti"))
        assertEquals(true, finds("Song | Live Session", "A Channel"))
        assertEquals(true, finds("Song | The Film | An Actor", "Another Singer", album = "The Film (Original Soundtrack)"))
    }

    @Test
    fun aVideoLongerThanAnySongAsksNothing() = runTest {
        assertNull(client.find(query.copy(durationSec = 3_601)))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun searchesByFreeTextAndListsSyncedResultsFirst() = runTest {
        reply("[${track("Song (Live)")}, ${track("Song", duration = 90, synced = "[00:01.00]la")}]")
        val results = client.search("  Someone Song  ")
        assertEquals(listOf("Song", "Song (Live)"), results.map { it.trackName })
        val url = server.takeRequest().requestUrl!!
        assertEquals("/api/search", url.encodedPath)
        assertEquals("Someone Song", url.queryParameter("q"))
    }

    @Test
    fun searchResultsCarryTheirAlbum() = runTest {
        reply("""[{"id":7,"trackName":"Song","artistName":"Someone","albumName":"Album","duration":200}]""")
        assertEquals("Album", client.search("Song").single().albumName)
    }

    @Test
    fun aBlankSearchAsksNothing() = runTest {
        assertEquals(emptyList<Any>(), client.search("   "))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetchesOneRecordByItsId() = runTest {
        reply(track(synced = "[00:01.00]fixed"))
        assertEquals("[00:01.00]fixed", client.record(42)?.syncedLyrics)
        assertEquals("/api/get/42", server.takeRequest().requestUrl!!.encodedPath)

        reply("""{"name":"TrackNotFound"}""", 404)
        assertNull(client.record(42))
    }
}
