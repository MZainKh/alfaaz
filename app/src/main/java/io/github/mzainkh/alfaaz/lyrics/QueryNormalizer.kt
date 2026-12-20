package io.github.mzainkh.alfaaz.lyrics

import java.text.Normalizer

/** Removes player-specific noise from titles and artists before asking LRCLIB. */
object QueryNormalizer {
    private val squareTags = Regex("""\s*\[[^\]]*]""")
    private val videoTags = Regex(
        """\s*\((?=[^)]*\b(?:official|(?:lyrics?|music|full) video|lyrics|audio|visuali[sz]er|remaster(?:ed)?)\b)[^)]*\)""",
        RegexOption.IGNORE_CASE,
    )
    private val remasterSuffix =
        Regex("""\s+-\s+(?:\d{4}\s+)?(?:digital(?:ly)?\s+)?remaster(?:ed)?\b.*$""", RegexOption.IGNORE_CASE)
    private val radioSuffix = Regex("""\s+-\s+radio\s+(?:edit|version)$""", RegexOption.IGNORE_CASE)
    private val topicSuffix = Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE)

    // Capitals only, as YouTube writes its channel names.
    private val vevoSuffix = Regex("""\s*VEVO$""")
    private val featuring = Regex(
        """\s*(?:[(\[](?:feat|ft|featuring)\b[^)\]]*[)\]]|\s(?:feat\.|ft\.|featuring\s).*$)""",
        RegexOption.IGNORE_CASE,
    )
    private val liveVenue = Regex("""(?<=[(\[]live)\s+(?:at|from|in|on)\b[^)\]]*""", RegexOption.IGNORE_CASE)

    /** Players send whatever they like; real titles are far shorter, and the patterns below cost time per character. */
    const val MAX_LENGTH = 300

    /** Video titles often repeat the [artist] in front; pass the cleaned name to drop it. */
    fun title(raw: String, artist: String = ""): String {
        val title = raw.take(MAX_LENGTH).strip(squareTags, videoTags, remasterSuffix, radioSuffix)
        if (artist.isBlank()) return title
        // Cached, since the same artist is asked about for every title of a track.
        return title.strip(artistPrefix(artist.take(MAX_LENGTH)))
    }

    fun artist(raw: String) = raw.take(MAX_LENGTH).strip(topicSuffix, vevoSuffix)

    fun withoutFeaturing(raw: String) = raw.take(MAX_LENGTH).strip(featuring)

    @Volatile
    private var lastPrefix: Pair<String, Regex>? = null

    private fun artistPrefix(artist: String): Regex {
        lastPrefix?.takeIf { it.first == artist }?.let { return it.second }
        return Regex("""^${Regex.escape(artist)}\s+[-–—]\s+""", RegexOption.IGNORE_CASE).also { lastPrefix = artist to it }
    }

    /**
     * The parts of a title like "Show | Season 14 | Song | Singers" that may be the song, at most
     * [MAX_PIPE_SEGMENTS]. Empty when there is no `|`.
     */
    fun pipeSegments(raw: String, artist: String): List<String> {
        val title = raw.take(MAX_LENGTH)
        if ('|' !in title) return emptyList()
        // The channel is often the show, so a part that names it is not the song.
        val channel = words(artist.take(MAX_LENGTH))
        val parts = title.split('|').map { songParts(it.replace(handle, "")) }
        // Second guesses go last, so they cost a request only when nothing else matched.
        return (parts.map { it.first() } + parts.flatMap { it.drop(1) })
            .map(::title)
            .filter { it.isNotBlank() && !pipeNoise.matches(it) && !channel.containsAll(words(it)) }
            .distinct()
            .take(MAX_PIPE_SEGMENTS)
    }

    /**
     * "Artist - Song" gives the song, but "Song - Unplugged" gives the song too, not the version. "A - Live in B"
     * can be either, so it gives both, likeliest first.
     */
    private fun songParts(text: String): List<String> {
        val parts = text.split(dashSeparator)
        val last = parts.last()
        if (parts.size == 1 || !versionWord.containsMatchIn(last)) return listOf(last)
        val before = parts[parts.size - 2]
        return if (parts.size == 2 && venueOrSong.containsMatchIn(last)) listOf(before, last) else listOf(before)
    }

    // The whole text must read as a version, so "Live Forever" stays a song. A bracketed note may follow.
    private const val VERSIONS = "(?:unplugged|live|acoustic|remix|reprise|cover|lofi|lo-fi|slowed|reverb)"
    private val versionWord = Regex(
        """^\s*(?:live\s+(?:at|from|in|on)\b.*|""" +
            """$VERSIONS(?:(?:\s*[+&]\s*|\s+and\s+|\s+)$VERSIONS)*""" +
            """(?:\s+(?:version|session|mix|(?:19|20)\d\d))?\s*(?:[(\[].*)?)$""",
        RegexOption.IGNORE_CASE,
    )
    private val venueOrSong = Regex("""^\s*live\s+(?:in|on)\b""", RegexOption.IGNORE_CASE)
    private const val MAX_PIPE_SEGMENTS = 3
    private val handle = Regex("""^\s*@\S+""")
    private val dashSeparator = Regex("""(?:^|\s)[-–—]\s+""")
    private fun words(text: String) = text.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }.toSet()

    // Only a part made entirely of these words is noise, so "Video Games" survives.
    private val pipeNoise = Regex(
        """\s*(?:(?:official|music|video|hd|4k|version|lyrics?|audio|(?:season|episode)\s*\d+)\s*)+""",
        RegexOption.IGNORE_CASE,
    )

    /** "(Live at the Hall)" becomes "(Live)". */
    fun withoutVenue(raw: String) = raw.take(MAX_LENGTH).replace(liveVenue, "")

    /**
     * The consonants of [raw] as one alphabet, so a title in Arabic or Urdu script can be compared with the same
     * title in Latin letters. Arabic script mostly leaves short vowels out, so vowels, weak letters (alif, waw, ya),
     * hamza and ain are dropped on both sides, close sounds share a letter, and repeats collapse.
     * "تملي معاك" and "Tamally maak" are both "tmlmk".
     */
    fun skeleton(raw: String): String {
        val out = StringBuilder()
        var previous = ' '
        val text = Normalizer.normalize(raw.take(MAX_LENGTH), Normalizer.Form.NFD).lowercase()
        for ((i, char) in text.withIndex()) {
            val mapped = when {
                char in ARABIZI && arabizi(text, i) -> ARABIZI[char]
                char.isDigit() -> Character.forDigit(Character.digit(char, 10), 10)
                // An h after a Latin consonant is part of it: kh, sh, th, dh, gh, ch, ph, bh.
                char == 'h' && previous in LATIN_CONSONANTS -> null
                else -> SKELETON[char]
            }
            if (char.isLetterOrDigit()) previous = char
            if (mapped != null && out.lastOrNull() != mapped) out.append(mapped)
        }
        return out.toString()
    }

    /** Letters and digits only, without case, accents or vowel marks. */
    fun fold(raw: String): String =
        Normalizer.normalize(raw.take(MAX_LENGTH), Normalizer.Form.NFD).filter { it.isLetterOrDigit() }.lowercase()

    /** One is written in Arabic script and the other only in Latin letters. */
    fun inOtherScripts(a: String, b: String): Boolean {
        fun arabic(text: String) = text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }
        fun latin(text: String) = text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
        return (arabic(a) && latin(b) && !arabic(b)) || (arabic(b) && latin(a) && !arabic(a))
    }

    private fun isLatin(char: Char?) =
        char != null && Character.UnicodeScript.of(char.code) == Character.UnicodeScript.LATIN

    /** A lone digit touching a Latin letter is Arabizi, as in "Ma3ak"; a number such as "Song 2" is not. */
    private fun arabizi(text: String, i: Int): Boolean {
        val before = text.getOrNull(i - 1)
        val after = text.getOrNull(i + 1)
        if (before?.isDigit() == true || after?.isDigit() == true) return false
        return isLatin(before) || isLatin(after)
    }

    /** Digits that stand for Arabic letters: 2 hamza and 3 ain are dropped like the letters, 5 kha, 7 ha. */
    private val ARABIZI: Map<Char, Char?> = mapOf('2' to null, '3' to null, '5' to 'k', '7' to 'h')

    private const val LATIN_CONSONANTS = "bcdfgjklmnpqrstvxz"

    /** Letter to consonant class. Letters not listed (vowels, alif, waw, ya, hamza, ain, do-chashmi he) are dropped. */
    private val SKELETON: Map<Char, Char> = buildMap {
        fun put(letters: String, to: Char) = letters.forEach { put(it, to) }
        put("bب", 'b')
        put("pپ", 'p')
        put("fف", 'f')
        put("tتطثٹ", 't')
        put("dدضذڈ", 'd')
        put("sسصش", 's')
        put("zزظژ", 'z')
        put("kqكکقخ", 'k')
        put("gjجغگ", 'g')
        put("cچ", 'c')
        put("hحهہۃ", 'h')
        put("lل", 'l')
        put("mم", 'm')
        put("nنں", 'n')
        put("rرڑ", 'r')
        put("x", 'k')
    }

    /** Keeps the input when stripping would leave nothing. */
    private fun String.strip(vararg patterns: Regex): String =
        patterns.fold(this) { text, pattern -> text.replace(pattern, "") }.trim().ifEmpty { trim() }
}
