package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.lyrics.QueryNormalizer
import io.github.mzainkh.alfaaz.lyrics.TrackQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryNormalizerTest {
    @Test
    fun stripsPlayerNoiseFromTitles() {
        listOf(
            "Song (Official Video)", "Song (Official Music Video)", "Song (Lyric Video)", "Song (Audio)",
            "Song [4K]", "Song - Remastered 2011", "Song - 2011 Remaster", "Song (Remastered)",
            "Song - Radio Edit", "Song - radio version", "Song - Radio Edit (Official Video)",
        ).forEach { assertEquals(it, "Song", QueryNormalizer.title(it)) }
    }

    @Test
    fun keepsMeaningfulText() {
        listOf("Song (Live)", "Video Games", "Song (Part 2)", "One - Two", "Song - Radio Silence").forEach {
            assertEquals(it, QueryNormalizer.title(it))
        }
    }

    @Test
    fun dropsTheArtistRepeatedInFrontOfATitle() {
        listOf("Someone - Song", "SOMEONE – Song", "Someone - Song (Official Video)").forEach {
            assertEquals(it, "Song", QueryNormalizer.title(it, "Someone"))
        }
        listOf("Someone Else - Song", "Song - Someone", "Someone", "Someone-Song").forEach {
            assertEquals(it, QueryNormalizer.title(it, "Someone"))
        }
        // Names are text, not patterns.
        assertEquals("Song", QueryNormalizer.title("Some (One)? - Song", "Some (One)?"))
    }

    @Test
    fun dropsOnlyTheVenueOfALiveTitle() {
        assertEquals("Song (Live)", QueryNormalizer.withoutVenue("Song (Live at the Hall)"))
        assertEquals("Song [live]", QueryNormalizer.withoutVenue("Song [live from Somewhere]"))
        listOf("Song (Live)", "Live at the Hall", "Song (Lively at Dawn)").forEach {
            assertEquals(it, QueryNormalizer.withoutVenue(it))
        }
    }

    @Test
    fun neverReturnsAnEmptyQuery() {
        assertEquals("[Intro]", QueryNormalizer.title("[Intro]"))
    }

    @Test
    fun cleansArtistsAndFeaturedCredits() {
        assertEquals("Someone", QueryNormalizer.artist("Someone - Topic"))
        assertEquals("Someone", QueryNormalizer.artist("SomeoneVEVO"))
        assertEquals("VEVO", QueryNormalizer.artist("VEVO"))
        assertEquals("Stevevo", QueryNormalizer.artist("Stevevo"))
        assertEquals("Song", QueryNormalizer.withoutFeaturing("Song (feat. Guest)"))
        assertEquals("Song", QueryNormalizer.withoutFeaturing("Song ft. Guest"))
        assertEquals("Defeat", QueryNormalizer.withoutFeaturing("Defeat"))
    }

    @Test
    fun cacheKeyIgnoresNoiseAndCaseButNotDuration() {
        val a = TrackQuery("Song (Official Video)", "Someone - Topic", null, 200)
        assertEquals(a.cacheKey, TrackQuery("song", "SOMEONE", "Album", 200).cacheKey)
        assertEquals(a.cacheKey, TrackQuery("Someone - Song", "SomeoneVEVO", null, 200).cacheKey)
        assert(a.cacheKey != a.copy(durationSec = 260).cacheKey)
    }

    @Test
    fun cutsHugeInputsBeforeCleaningThem() {
        val long = "a".repeat(100_000)
        assertEquals(QueryNormalizer.MAX_LENGTH, QueryNormalizer.title(long).length)
        assertEquals(QueryNormalizer.MAX_LENGTH, QueryNormalizer.artist(long).length)
        assertEquals(QueryNormalizer.MAX_LENGTH, QueryNormalizer.withoutFeaturing(long).length)
        assertEquals(QueryNormalizer.MAX_LENGTH, QueryNormalizer.withoutVenue(long).length)
        assertEquals(QueryNormalizer.MAX_LENGTH, QueryNormalizer.title(long, long).length)
        // Only the first 300 characters are scanned.
        val started = System.nanoTime()
        QueryNormalizer.title("(" + "official ".repeat(20_000))
        assertTrue((System.nanoTime() - started) / 1_000_000 < 1_000)
    }

    @Test
    fun theArtistPrefixStillWorksWhenTheArtistChanges() {
        assertEquals("Song", QueryNormalizer.title("One - Song", "One"))
        assertEquals("Song", QueryNormalizer.title("Two - Song", "Two"))
        assertEquals("Song", QueryNormalizer.title("One - Song", "One"))
    }

    @Test
    fun picksTheSongOutOfATitleSplitWithPipes() {
        assertEquals(
            listOf("Kana Yaari", "Kaifi Khalil x Eva B x Abdul Wahab Bugti"),
            QueryNormalizer.pipeSegments(
                "Coke Studio | Season 14 | Kana Yaari | Kaifi Khalil x Eva B x Abdul Wahab Bugti", "Coke Studio Pakistan",
            ),
        )
        assertEquals(
            listOf("Pasoori", "Ali Sethi x Shae Gill"),
            QueryNormalizer.pipeSegments("Coke Studio | Season 14 | Pasoori | Ali Sethi x Shae Gill", "Coke Studio Pakistan"),
        )
        assertEquals(
            listOf("Tamally Maak", "تملي معاك"),
            QueryNormalizer.pipeSegments(
                "@AmrDiab - Tamally Maak | Official Music Video - HD Version | عمرو دياب - تملي معاك", "Mazzika - مزيكا",
            ),
        )
    }

    @Test
    fun aTitleWithoutPipesHasNoSegments() {
        assertEquals(emptyList<String>(), QueryNormalizer.pipeSegments("Song (Official Video)", "Someone"))
        assertEquals(
            listOf("A", "B", "C"),
            QueryNormalizer.pipeSegments("A | B | C | D", "Someone"),
        )
    }

    @Test
    fun aShortTitleInsideAChannelWordIsKept() {
        assertEquals(
            listOf("Tu", "Singer"),
            QueryNormalizer.pipeSegments("Coke Studio | Tu | Singer", "Coke Studio Bharat"),
        )
    }

    @Test
    fun aTitleThatOnlyContainsANoiseWordIsKept() {
        assertEquals(
            listOf("Video Games", "Lana Del Rey"),
            QueryNormalizer.pipeSegments("Video Games | Lana Del Rey | Official Video", "Someone"),
        )
    }

    @Test
    fun skeletonsAgreeAcrossArabicAndLatinSpellings() {
        listOf(
            "تملي معاك" to "Tamally maak",
            "عمرو دياب" to "Amr Diab",
            "نور العين" to "Nour El Ain",
            "3 دقات" to "3 Daqat",
            // Urdu letters: ٹ, ھ, ڑ and ی.
            "علی سیٹھی" to "Ali Sethi",
            "پسوڑی" to "Pasoori",
        ).forEach { (arabic, latin) ->
            assertEquals("$arabic / $latin", QueryNormalizer.skeleton(latin), QueryNormalizer.skeleton(arabic))
        }
        assertEquals("tmlmk", QueryNormalizer.skeleton("تملي معاك"))
    }

    @Test
    fun skeletonsOfDifferentTitlesDiffer() {
        assertTrue(QueryNormalizer.skeleton("تملي معاك") != QueryNormalizer.skeleton("Saaban alaya"))
        assertTrue(QueryNormalizer.skeleton("نور العين") != QueryNormalizer.skeleton("El Alem Alla"))
        // Vowel marks and letter case don't count.
        assertEquals(QueryNormalizer.skeleton("تملي معاك"), QueryNormalizer.skeleton("تَمَلِّي مَعَاكْ"))
        assertEquals(QueryNormalizer.skeleton("tamally maak"), QueryNormalizer.skeleton("TAMALLY MAAK"))
    }

    @Test
    fun aVersionAfterTheDashKeepsTheSongBeforeIt() {
        assertEquals(
            listOf("Tum Hi Ho", "Arijit Singh"),
            QueryNormalizer.pipeSegments("Tum Hi Ho - Unplugged | Arijit Singh", "Someone"),
        )
        assertEquals(
            listOf("Pasoori", "Ali Sethi"),
            QueryNormalizer.pipeSegments("Pasoori - Live at Lahore | Ali Sethi", "Someone"),
        )
        assertEquals(
            listOf("Kana Yaari", "Coke Studio"),
            QueryNormalizer.pipeSegments("Kaifi Khalil - Kana Yaari | Coke Studio", "Someone"),
        )
    }

    @Test
    fun aSongThatStartsWithAVersionWordIsKept() {
        assertEquals(listOf("Live Forever"), QueryNormalizer.pipeSegments("Oasis - Live Forever | Official Video", "Someone"))
        assertEquals(
            listOf("Live and Let Die"),
            QueryNormalizer.pipeSegments("Wings - Live and Let Die | Official Video", "Someone"),
        )
    }

    /** "Live in …" and "Live on …" can be a song's name or a place, so both sides of the dash are tried. */
    @Test
    fun aSongThatReadsLikeALiveVenueIsTriedToo() {
        assertEquals(
            listOf("Portugal. The Man", "Live in the Moment"),
            QueryNormalizer.pipeSegments("Portugal. The Man - Live in the Moment | Official Video", "Some Label"),
        )
        assertEquals(listOf("Band", "Live On"), QueryNormalizer.pipeSegments("Band - Live On | Official Video", "Some Label"))
    }

    @Test
    fun aLiveVenueIsTriedAfterEveryOtherPart() {
        assertEquals(
            listOf("Song", "Singer", "Live in Lahore"),
            QueryNormalizer.pipeSegments("Song - Live in Lahore | Singer", "Someone"),
        )
        // With an artist in front as well, the song is already known.
        assertEquals(
            listOf("Song", "Show"),
            QueryNormalizer.pipeSegments("Singer - Song - Live in Lahore | Show", "Someone"),
        )
    }

    @Test
    fun aBracketMayFollowTheVersion() {
        listOf("Live (2019)", "Live at Lahore (2019)", "Acoustic Version [HD]").forEach {
            assertEquals(it, listOf("Song"), QueryNormalizer.pipeSegments("Song - $it | Official Video", "Someone"))
        }
    }

    @Test
    fun severalVersionWordsTogetherAreStillAVersion() {
        listOf("Slowed + Reverb", "Slowed & Reverb", "Lofi Remix", "Acoustic and Unplugged").forEach {
            assertEquals(it, listOf("Song"), QueryNormalizer.pipeSegments("Song - $it | Official Video", "Someone"))
        }
    }

    @Test
    fun arabiziDigitsReadAsTheLettersTheyStandFor() {
        assertEquals(QueryNormalizer.skeleton("معاك"), QueryNormalizer.skeleton("Ma3ak"))
        assertEquals(QueryNormalizer.skeleton("حبيبي"), QueryNormalizer.skeleton("7abibi"))
        assertEquals(QueryNormalizer.skeleton("خليني"), QueryNormalizer.skeleton("5aleeni"))
        assertEquals(QueryNormalizer.skeleton("سأل"), QueryNormalizer.skeleton("sa2al"))
    }

    @Test
    fun aNumberAgainstAnArabicWordStaysANumber() {
        assertEquals(QueryNormalizer.skeleton("3 دقات"), QueryNormalizer.skeleton("3دقات"))
        assertEquals(QueryNormalizer.skeleton("3 Daqat"), QueryNormalizer.skeleton("3دقات"))
    }

    @Test
    fun aNumberOnItsOwnStaysANumber() {
        assertEquals("sng2", QueryNormalizer.skeleton("Song 2"))
        assertEquals("l37", QueryNormalizer.skeleton("Love 37"))
    }
}
