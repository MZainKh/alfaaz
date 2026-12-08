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

    /** "(Live at the Hall)" becomes "(Live)". */
    fun withoutVenue(raw: String) = raw.take(MAX_LENGTH).replace(liveVenue, "")

    /** Keeps the input when stripping would leave nothing. */
    private fun String.strip(vararg patterns: Regex): String =
        patterns.fold(this) { text, pattern -> text.replace(pattern, "") }.trim().ifEmpty { trim() }
}
