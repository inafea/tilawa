package app.quran.tilawa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningTest {
    @Test
    fun newSessionAfterAnErrorKeepsItsFirstWords() {
        val b = HeardBuffer()
        b.onPartial(listOf("a", "b", "c"))
        b.consume(3)
        b.onSessionFailed()
        b.onPartial(listOf("d", "e"))
        assertEquals(listOf("d", "e"), b.words())
    }

    @Test
    fun unusedWordsOfAFailedSessionAreKept() {
        val b = HeardBuffer()
        b.onPartial(listOf("a", "b", "c"))
        b.consume(2)
        b.onSessionFailed()
        b.onPartial(listOf("d"))
        assertEquals(listOf("c", "d"), b.words())
    }

    @Test
    fun finalResultReplacesPartialWithoutConsumedWords() {
        val b = HeardBuffer()
        b.onPartial(listOf("a", "b"))
        b.consume(1)
        b.onFinal(listOf("a", "b", "c"))
        assertEquals(listOf("b", "c"), b.words())
    }

    @Test
    fun discardDropsWhatWasHeardSoFar() {
        val b = HeardBuffer()
        b.onFinal(listOf("a"))
        b.onPartial(listOf("b"))
        b.discard()
        assertTrue(b.words().isEmpty())
        b.onPartial(listOf("b", "c"))
        assertEquals(listOf("c"), b.words())
    }

    @Test
    fun retriesStopAfterTheLimit() {
        val r = RetryLimit(3)
        repeat(3) { assertTrue(r.tryAgain()) }
        assertFalse(r.tryAgain())
    }

    @Test
    fun workingSessionResetsTheLimit() {
        val r = RetryLimit(1)
        assertTrue(r.tryAgain())
        r.reset()
        assertTrue(r.tryAgain())
        assertFalse(r.tryAgain())
    }
}
