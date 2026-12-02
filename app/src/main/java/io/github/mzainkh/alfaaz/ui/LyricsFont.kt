package io.github.mzainkh.alfaaz.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mzainkh.alfaaz.R
import io.github.mzainkh.alfaaz.lyrics.isArabicScript

/** Noto Nastaliq Urdu at its boldest; the font varies in weight, so the one file covers it. */
private val Nastaliq = FontFamily(
    Font(R.font.noto_nastaliq_urdu, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

/**
 * Nastaliq letters climb and hang far beyond their line, so a line needs about twice the height of its
 * text, centred, with nothing trimmed. Sizes are for the synced lyrics; plain lyrics use smaller ones.
 */
internal val NASTALIQ_SIZE = 28.sp
internal val NASTALIQ_LINE_HEIGHT = 60.sp
private val NASTALIQ_PLAIN_SIZE = 22.sp
private val NASTALIQ_PLAIN_LINE_HEIGHT = 48.sp

/**
 * Extra room on every side inside a lyric row's blur layer: Nastaliq letters hang below their line, climb
 * above it, and the long stroke of a starting ک reaches past the line's start.
 */
internal val NASTALIQ_ROW_PADDING: Dp = 8.dp

/**
 * [base], or Nastaliq for a line of an Urdu song when [nastaliq] is on. Lines in other scripts, such as
 * English within an Urdu song, keep [base].
 */
internal fun lyricStyle(base: TextStyle, nastaliq: Boolean, text: String, plain: Boolean = false): TextStyle =
    if (nastaliq && isArabicScript(text)) {
        base.copy(
            fontFamily = Nastaliq,
            fontWeight = FontWeight.Bold,
            fontSize = if (plain) NASTALIQ_PLAIN_SIZE else NASTALIQ_SIZE,
            lineHeight = if (plain) NASTALIQ_PLAIN_LINE_HEIGHT else NASTALIQ_LINE_HEIGHT,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    } else {
        base
    }
