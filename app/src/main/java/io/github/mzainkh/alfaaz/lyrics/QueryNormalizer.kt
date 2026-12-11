package io.github.mzainkh.alfaaz.lyrics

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
        return title.split('|')
            .map { songPart(it.replace(handle, "")).let(::title) }
            .filter { it.isNotBlank() && !pipeNoise.matches(it) && !channel.containsAll(words(it)) }
            .distinct()
            .take(MAX_PIPE_SEGMENTS)
    }

    /** "Artist - Song" gives the song, but "Song - Unplugged" gives the song too, not the version. */
    private fun songPart(text: String): String {
        val parts = text.split(dashSeparator)
        val last = parts.last()
        return if (parts.size > 1 && versionWord.containsMatchIn(last)) parts[parts.size - 2] else last
    }

    private val versionWord = Regex("""^\s*(?:unplugged|live|acoustic|remix|reprise|cover|lofi|lo-fi|slowed|reverb)\b""", RegexOption.IGNORE_CASE)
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

    /** Keeps the input when stripping would leave nothing. */
    private fun String.strip(vararg patterns: Regex): String =
        patterns.fold(this) { text, pattern -> text.replace(pattern, "") }.trim().ifEmpty { trim() }
}
