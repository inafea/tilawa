package app.quran.tilawa

import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTest {
    @Test
    fun surahStartsWithBasmala() {
        assertEquals(0, Playback.firstAyah(hasBasmala = true, ayah = 1, repeatOne = false))
        assertEquals(1, Playback.firstAyah(hasBasmala = false, ayah = 1, repeatOne = false))
        assertEquals(5, Playback.firstAyah(hasBasmala = true, ayah = 5, repeatOne = false))
    }

    @Test
    fun repeatSkipsBasmalaSoTheAyahIsRepeated() {
        assertEquals(1, Playback.firstAyah(hasBasmala = true, ayah = 1, repeatOne = true))
        assertEquals(1, Playback.firstAyah(hasBasmala = true, ayah = 0, repeatOne = true))
    }

    @Test
    fun bufferingCountsAsRequestedPlayback() {
        assertTrue(Playback.isRequested(isPlaying = false, playWhenReady = true, state = Player.STATE_BUFFERING))
        assertTrue(Playback.isRequested(isPlaying = true, playWhenReady = true, state = Player.STATE_READY))
    }

    @Test
    fun pausedOrEndedIsNotRequestedPlayback() {
        assertFalse(Playback.isRequested(isPlaying = false, playWhenReady = false, state = Player.STATE_BUFFERING))
        assertFalse(Playback.isRequested(isPlaying = false, playWhenReady = false, state = Player.STATE_READY))
        assertFalse(Playback.isRequested(isPlaying = false, playWhenReady = true, state = Player.STATE_ENDED))
        assertFalse(Playback.isRequested(isPlaying = false, playWhenReady = true, state = Player.STATE_IDLE))
    }

    @Test
    fun finishedSurahIsFollowedByTheNext() {
        assertEquals(3, Playback.nextSurah(autoNext = true, finished = 2, itemCount = 287))
        assertNull(Playback.nextSurah(autoNext = false, finished = 2, itemCount = 287))
        assertNull(Playback.nextSurah(autoNext = true, finished = 114, itemCount = 7))
        assertNull(Playback.nextSurah(autoNext = true, finished = null, itemCount = 287))
    }

    @Test
    fun clearingThePlaylistIsNotTheEndOfTheSurah() {
        assertNull(Playback.nextSurah(autoNext = true, finished = 2, itemCount = 0))
    }

    @Test
    fun jumpIsClearedOnlyAfterTheScrollFinishes() = runBlocking {
        val events = mutableListOf<String>()
        consumeJump(scroll = { events += "scrolled" }, handled = { events += "handled" })
        assertEquals(listOf("scrolled", "handled"), events)
    }

    @Test
    fun interruptedJumpIsStillCleared() = runBlocking {
        var handled = false
        runCatching { consumeJump(scroll = { throw CancellationException() }, handled = { handled = true }) }
        assertTrue(handled)
    }
}
