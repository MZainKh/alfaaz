package io.github.mzainkh.alfaaz.lyrics

/** Letters Urdu uses and Arabic and Persian don't: ٹ ڈ ڑ ں ے ۓ ہ ۂ ھ. */
private const val URDU_ONLY = "\u0679\u0688\u0691\u06BA\u06D2\u06D3\u06C1\u06C2\u06BE"

/** Arabic letters that Urdu writes differently: ة ى ي ك ه. */
private const val ARABIC_ONLY = "\u0629\u0649\u064A\u0643\u0647"

/** A song needs at least this many Urdu-only letters before it counts as Urdu. */
private const val MIN_URDU_LETTERS = 2

/**
 * Whether a song's lyrics are Urdu rather than Arabic or Persian, which share the script: it needs a few of
 * Urdu's own letters, and more of them than of Arabic's. Romanised Urdu has none, so it doesn't count.
 */
fun isUrdu(lines: List<String>): Boolean {
    var urdu = 0
    var arabic = 0
    for (line in lines) for (c in line) {
        if (c in URDU_ONLY) urdu++ else if (c in ARABIC_ONLY) arabic++
    }
    return urdu >= MIN_URDU_LETTERS && urdu > arabic
}

/** Whether [text] contains any letter of the Arabic script, which Urdu, Arabic and Persian share. */
fun isArabicScript(text: String): Boolean = text.any { c ->
    c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' || c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFC'
}
