package io.github.mzainkh.alfaaz

import io.github.mzainkh.alfaaz.lyrics.isArabicScript
import io.github.mzainkh.alfaaz.lyrics.isUrdu
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Invented lines in each language; no real lyrics. */
class ScriptTest {
    @Test
    fun urduSongsAreUrdu() {
        assertTrue(isUrdu(listOf("یہ ایک آزمائشی سطر ہے", "آزمائش کی دوسری سطر")))
        assertTrue(isUrdu(listOf("کیسے گزرے گی یہ رات", "چاند بھی چپ ہے")))
    }

    @Test
    fun arabicAndPersianSongsAreNot() {
        assertFalse(isUrdu(listOf("هذا سطر تجريبي", "السطر الثاني للتجربة", "مدينة جميلة في الليل")))
        // Persian shares Urdu's ی and ک but has none of its own letters.
        assertFalse(isUrdu(listOf("این یک خط آزمایشی است", "شب و ماه و ستاره")))
    }

    @Test
    fun oneStrayLetterIsNotEnough() {
        assertFalse(isUrdu(listOf("هذا سطر تجريبي ے")))
    }

    @Test
    fun anUrduSongWithEnglishLinesIsStillUrdu() {
        assertTrue(isUrdu(listOf("Chorus", "یہ ایک آزمائشی سطر ہے", "One more time", "آخری سطر ہے")))
    }

    @Test
    fun romanisedUrduIsNotUrduScript() {
        assertFalse(isUrdu(listOf("Yeh ek aazmaishi satar hai", "Kaise guzregi yeh raat")))
    }

    @Test
    fun onlyArabicScriptLinesTakeTheFont() {
        assertTrue(isArabicScript("یہ سطر"))
        assertTrue(isArabicScript("Chorus: یہ"))
        assertFalse(isArabicScript("Chorus"))
        assertFalse(isArabicScript("Yeh satar"))
    }
}
