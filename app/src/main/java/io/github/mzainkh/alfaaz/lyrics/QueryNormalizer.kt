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

    /** Video titles often repeat the [artist] in front; pass the cleaned name to drop it. */
    fun title(raw: String, artist: String = ""): String {
        val title = raw.strip(squareTags, videoTags, remasterSuffix, radioSuffix)
        if (artist.isBlank()) return title
        return title.strip(Regex("""^${Regex.escape(artist)}\s+[-–—]\s+""", RegexOption.IGNORE_CASE))
    }

    fun artist(raw: String) = raw.strip(topicSuffix, vevoSuffix)

    fun withoutFeaturing(raw: String) = raw.strip(featuring)

    /** "(Live at the Hall)" becomes "(Live)". */
    fun withoutVenue(raw: String) = raw.replace(liveVenue, "")

    /** Keeps the input when stripping would leave nothing. */
    private fun String.strip(vararg patterns: Regex): String =
        patterns.fold(this) { text, pattern -> text.replace(pattern, "") }.trim().ifEmpty { trim() }
}
