package app.quran.tilawa

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class DownloadTest {
    @get:Rule
    val dir = TemporaryFolder()

    private fun names() = dir.root.list()!!.toList()

    @Test
    fun requestsCoverEveryAyahInFifties() {
        val r = MushafDownload.chapterRequests()
        assertEquals(190, r.size)
        assertEquals((1..6).map { 2 to it }, r.filter { it.first == 2 })
        assertEquals(listOf(1 to 1), r.filter { it.first == 1 })
        assertEquals(listOf(4 to 1, 4 to 2, 4 to 3, 4 to 4), r.filter { it.first == 4 })
    }

    @Test
    fun everyItemIsDownloadedOnceAndReported() = runBlocking {
        val seen = Collections.synchronizedList(mutableListOf<Int>())
        val done = AtomicInteger()
        val r = downloadAll((1..100).toList(), parallel = 4, onDone = { done.incrementAndGet() }) { seen += it }
        assertEquals((1..100).toList(), seen.sorted())
        assertEquals(100, done.get())
        assertEquals(0, r.failed)
        assertEquals(0, r.left)
    }

    @Test
    fun temporaryErrorIsRetried() = runBlocking {
        val tries = AtomicInteger()
        val r = downloadAll(listOf(1), parallel = 1, retryDelayMs = 0) { if (tries.incrementAndGet() < 3) throw IOException() }
        assertEquals(3, tries.get())
        assertEquals(0, r.left)
    }

    @Test
    fun oneFailureDoesNotStopTheRest() = runBlocking {
        val r = downloadAll((1..20).toList(), parallel = 2, retryDelayMs = 0) { if (it == 3) throw IOException() }
        assertEquals(1, r.failed)
        assertEquals(1, r.left)
    }

    @Test
    fun manyFailuresStopTheDownload() = runBlocking {
        val tries = AtomicInteger()
        val r = downloadAll((1..600).toList(), parallel = 1, attempts = 1, maxFailures = 10, retryDelayMs = 0) {
            tries.incrementAndGet()
            throw IOException()
        }
        assertEquals(10, tries.get())
        assertEquals(600, r.left)
    }

    @Test
    fun downloadStopsWhenNoLongerAllowed() = runBlocking {
        val done = AtomicInteger()
        val r = downloadAll((1..50).toList(), parallel = 1, allowed = { done.get() < 5 }, onDone = { done.incrementAndGet() }) {}
        assertEquals(45, r.left)
        assertEquals(0, r.failed)
    }

    @Test
    fun cancellationIsNotRetried() {
        val tries = AtomicInteger()
        runCatching {
            runBlocking {
                downloadAll(listOf(1, 2), parallel = 1, retryDelayMs = 0) {
                    tries.incrementAndGet()
                    throw CancellationException()
                }
            }
        }
        assertEquals(1, tries.get())
    }

    @Test
    fun interruptedSaveKeepsTheOldFile() {
        val f = File(dir.root, "p1.ttf").apply { writeText("old") }
        runCatching { saveAtomically(f) { it.write(1); throw IOException() } }
        assertEquals("old", f.readText())
        assertEquals(listOf("p1.ttf"), names())
    }

    @Test
    fun invalidFileIsNotSaved() {
        val f = File(dir.root, "p1.ttf")
        assertTrue(runCatching { saveAtomically(f, ::isFont) { it.write("<html>".toByteArray()) } }.isFailure)
        assertTrue(names().isEmpty())
    }

    @Test
    fun savesOfTheSameFileDoNotMix() {
        val f = File(dir.root, "p1.ttf")
        saveAtomically(f) { a ->
            a.write("aaa".toByteArray())
            saveAtomically(f) { b -> b.write("bbbbbb".toByteArray()) }
            assertEquals("bbbbbb", f.readText())
            a.write("aaa".toByteArray())
        }
        assertEquals("aaaaaa", f.readText())
        assertEquals(listOf("p1.ttf"), names())
    }

    @Test
    fun fontIsRecognisedByItsHeader() {
        val f = File(dir.root, "x")
        f.writeBytes(byteArrayOf(0, 1, 0, 0, 5))
        assertTrue(isFont(f))
        f.writeText("<!DOCTYPE html>")
        assertFalse(isFont(f))
        f.writeBytes(byteArrayOf(0, 1))
        assertFalse(isFont(f))
    }

    @Test
    fun automaticDownloadSpeaksOnlyWhenThereIsNews() {
        // لا شيء جديد: الخطوط تنتظر شبكة غير محدودة منذ فتح سابق
        assertNull(MushafDownload.message(auto = true, textDownloaded = false, failed = false, fontsLeft = 600))
        assertTrue(MushafDownload.message(auto = true, textDownloaded = true, failed = false, fontsLeft = 604)!!.contains("Wi-Fi"))
        assertNotNull(MushafDownload.message(auto = true, textDownloaded = true, failed = false, fontsLeft = 0))
        assertNotNull(MushafDownload.message(auto = true, textDownloaded = false, failed = true, fontsLeft = 3))
        assertNotNull(MushafDownload.message(auto = false, textDownloaded = false, failed = false, fontsLeft = 0))
    }
}
