package io.github.mzainkh.alfaaz.lyrics

/** Longer names than this are not looked for. */
private const val MAX_NAME_WORDS = 5

/** A single letter is more likely a word, as in "A day out", than a name. */
private const val MIN_NAME_LETTERS = 2

/** Fewer consonants than this are shared by too many names. */
private const val MIN_NAME_SKELETON = 3

private val notAWord = Regex("""[^\p{L}\p{N}\p{M}]+""")
private val brackets = Regex("""[(\[][^)\]]*[)\]]""")
private val betweenNames = Regex("""[,;&•·/|+]|\s(?:x|and|with|featuring|(?:feat|ft)\.?)\s""", RegexOption.IGNORE_CASE)

/** The artists and albums a video title and its channel may be naming: every run of whole words in [text]. */
internal class NamesIn(text: String) {
    private val runs = text.split(notAWord).filter { it.isNotEmpty() }.let { words ->
        words.indices.flatMap { from ->
            (from + 1..minOf(from + MAX_NAME_WORDS, words.size)).map { words.subList(from, it).joinToString(" ") }
        }
    }
    private val folded = runs.map(QueryNormalizer::fold).toSet()
    private val skeletons = runs.map { it to QueryNormalizer.skeleton(it) }.filter { it.second.length >= MIN_NAME_SKELETON }

    /** Whether any of the artists in [credit], such as "One x Two feat. Three", is named, in either script. */
    fun artist(credit: String): Boolean = (credit.split(betweenNames) + credit).any { name ->
        val wanted = QueryNormalizer.fold(name)
        val skeleton = QueryNormalizer.skeleton(name)
        wanted.length >= MIN_NAME_LETTERS && (
            wanted in folded ||
                skeletons.any { (run, found) -> found == skeleton && QueryNormalizer.inOtherScripts(run, name) }
            )
    }

    /** Whether [name] is here, leaving out notes such as "(Original Motion Picture Soundtrack)". */
    fun album(name: String): Boolean = QueryNormalizer.fold(name.replace(brackets, "")).let { it.length >= MIN_NAME_LETTERS && it in folded }
}
