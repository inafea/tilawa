package app.quran.tilawa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecitationTest {
    // البقرة ٣ بنص مجمع الملك فهد (text_qpc_hafs) كما تعرضه الصفحة
    private val baqarah3 = "ٱلَّذِينَ يُؤۡمِنُونَ بِٱلۡغَيۡبِ وَيُقِيمُونَ ٱلصَّلَوٰةَ وَمِمَّا رَزَقۡنَٰهُمۡ يُنفِقُونَ ٣"
    private val expected = Recitation.words(baqarah3).map { it.second }

    @Test
    fun ayahNumberIsNotAWord() {
        assertEquals(8, expected.size)
        assertEquals(8, Recitation.displayWords(baqarah3).size)
    }

    @Test
    fun uthmaniSpellingMatchesModernSpelling() {
        assertTrue(Recitation.similar(Recitation.normalize("ٱلصَّلَوٰةَ"), Recitation.normalize("الصلاة")))
        assertTrue(Recitation.similar(Recitation.normalize("ٱلۡكِتَٰبُ"), Recitation.normalize("الكتاب")))
        assertTrue(Recitation.similar(Recitation.normalize("رَزَقۡنَٰهُمۡ"), Recitation.normalize("رزقناهم")))
        assertFalse(Recitation.similar(Recitation.normalize("ٱلصَّلَوٰةَ"), Recitation.normalize("الزكاة")))
    }

    @Test
    fun fullRecitationCompletesAyah() {
        val heard = Recitation.heardWords("الذين يؤمنون بالغيب ويقيمون الصلاة ومما رزقناهم ينفقون")
        val p = Recitation.progress(expected, heard)
        assertTrue(p.complete)
        assertTrue(p.matched.all { it >= 0 })
        assertEquals(heard.size, p.consumed)
    }

    @Test
    fun partialRecitationDoesNotComplete() {
        val p = Recitation.progress(expected, Recitation.heardWords("الذين يؤمنون بالغيب"))
        assertFalse(p.complete)
    }

    @Test
    fun skippedWordIsReportedAsMissed() {
        val p = Recitation.progress(expected, Recitation.heardWords("الذين يؤمنون بالغيب الصلاة ومما رزقناهم ينفقون"))
        assertTrue(p.complete)
        assertEquals(-1, p.matched[3]) // ويقيمون
        assertEquals(7, p.matched.count { it >= 0 })
    }

    @Test
    fun wordsAfterTheAyahAreLeftForTheNextOne() {
        val heard = Recitation.heardWords("الذين يؤمنون بالغيب ويقيمون الصلاة ومما رزقناهم ينفقون والذين يؤمنون")
        val p = Recitation.progress(expected, heard)
        assertTrue(p.complete)
        assertEquals(8, p.consumed)
    }

    /** هل تُحسب كل كلمات [ayah] صحيحة إذا سُمع [heard]؟ */
    private fun allCorrect(ayah: String, heard: String) =
        Recitation.progress(Recitation.words(ayah).map { it.second }, Recitation.heardWords(heard)).matched.all { it >= 0 }

    @Test
    fun changedLetterIsAMistake() {
        assertFalse(allCorrect("يَعۡلَمُونَ", "تعلمون"))
        assertFalse(allCorrect("ٱلۡمُؤۡمِنُونَ", "المؤمنين"))
    }

    @Test
    fun addedOrDroppedAlifIsAMistake() {
        assertFalse(allCorrect("لَا", "إلا"))
        assertFalse(allCorrect("إِلَّا", "لا"))
        assertFalse(allCorrect("إِنَّ", "أنا"))
    }

    @Test
    fun wrongWordStillCompletesTheAyahAndIsReported() {
        val heard = Recitation.heardWords("الذين يؤمنون بالغيب ويقيمون الصلاة ومما رزقناهم تنفقون")
        val p = Recitation.progress(expected, heard)
        assertTrue(p.complete)
        assertEquals(listOf(7), p.matched.indices.filter { p.matched[it] < 0 })
    }

    @Test
    fun correctedWordIsAccepted() {
        assertTrue(allCorrect("وَمَا يَعۡلَمُونَ", "وما تعلمون يعلمون"))
    }

    @Test
    fun spellingDifferencesAreNotMistakes() {
        assertTrue(allCorrect("ٱلصَّلَوٰةَ", "الصلاة"))
        assertTrue(allCorrect("ٱلۡكِتَٰبُ", "الكتاب"))
        assertTrue(allCorrect("ٱلرَّحۡمَٰنِ", "الرحمن"))
        assertTrue(allCorrect("ءَامَنُواْ", "آمنوا"))
        assertTrue(allCorrect("مُوسَىٰ", "موسى"))
        assertTrue(allCorrect("ذَٰلِكَ", "ذلك"))
        assertTrue(allCorrect("ٱلسَّمَآءِ", "السماء"))
    }

    @Test
    fun uthmaniOnlySpellingsAreNotMistakes() {
        assertTrue(allCorrect("ٱلَّيۡلِ", "الليل"))
        assertTrue(allCorrect("ٱلَّٰتِي", "اللاتي"))
        assertTrue(allCorrect("يَتۡلُواْ", "يتلو")) // حرف لا يُنطق
        assertTrue(allCorrect("لِشَاْيۡءٍ", "لشيء"))
        assertTrue(allCorrect("جَآءُو", "جاءوا"))
        assertTrue(allCorrect("دَاوُۥدَ", "داوود"))
        assertTrue(allCorrect("إِبۡرَٰهِـۧمَ", "إبراهيم"))
        assertTrue(allCorrect("يُحۡيِۦ", "يحيي"))
        assertTrue(allCorrect("رَءَا", "رأى"))
        assertTrue(allCorrect("تِلۡقَآيِٕ", "تلقاء"))
        assertTrue(allCorrect("شَيۡـٔٗا", "شيئا"))
    }

    @Test
    fun similarLookingWordsAreStillMistakes() {
        assertFalse(allCorrect("لَهُۥ", "لله"))
        assertFalse(allCorrect("إِلَٰهَ", "الله"))
        assertFalse(allCorrect("إِلَىٰ", "إلا"))
        assertFalse(allCorrect("أَنَا۠", "أني"))
    }
}
