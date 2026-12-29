package app.quran.tilawa

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicInteger

/** تنزيل المصحف كاملاً (يبدأ تلقائياً عند أول استخدام، ويُستكمل عند كل فتح حتى يتم) */
object MushafDownload {
    /** أقصى عدد آيات في الاستجابة الواحدة من api.quran.com */
    const val PER_REQUEST = 50

    /** طلبات نص المصحف كله: (السورة، رقم الدفعة من آياتها) */
    fun chapterRequests(): List<Pair<Int, Int>> = Surahs.all.flatMap { s ->
        (1..(s.ayahCount + PER_REQUEST - 1) / PER_REQUEST).map { s.number to it }
    }

    /** ما يُقال للمستخدم بعد انتهاء التنزيل، أو null إن لم يكن هناك جديد */
    fun message(auto: Boolean, textDownloaded: Boolean, failed: Boolean, fontsLeft: Int): String? = when {
        failed && auto -> "لم يكتمل تنزيل المصحف، وسيُستكمل عند فتح التطبيق مرة أخرى"
        failed -> "لم يكتمل التنزيل، تحقّق من الاتصال بالإنترنت ثم أعد المحاولة"
        fontsLeft == 0 -> "تم حفظ المصحف كاملاً، يمكنك القراءة دون إنترنت"
        textDownloaded -> "حُفظ نص المصحف. خطوط الصفحات (نحو ١٨٠ م.ب) تُنزَّل عند الاتصال بشبكة Wi-Fi، أو الآن من القائمة"
        else -> null
    }
}

/** [failed]: ما فشل بعد كل المحاولات، [left]: كل ما لم يُنزَّل (الفاشل وما لم يُجرَّب) */
class DownloadResult(val failed: Int, val left: Int)

/**
 * ينفذ [work] لكل عنصر، [parallel] معاً، ويعيد المحاولة عند الخطأ. فشل عنصر لا يوقف الباقي،
 * لكن نتوقف بعد [maxFailures] (انقطع الاتصال غالباً) أو حين لا يعود التنزيل مسموحاً ([allowed]).
 */
suspend fun <T> downloadAll(
    items: List<T>,
    parallel: Int,
    attempts: Int = 3,
    maxFailures: Int = 10,
    retryDelayMs: Long = 1000,
    allowed: () -> Boolean = { true },
    onDone: () -> Unit = {},
    work: suspend (T) -> Unit,
): DownloadResult {
    val next = AtomicInteger()
    val done = AtomicInteger()
    val failed = AtomicInteger()

    suspend fun succeeds(item: T): Boolean {
        repeat(attempts) { attempt ->
            if (attempt > 0) delay(retryDelayMs * attempt)
            try {
                work(item)
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // نعيد المحاولة
            }
        }
        return false
    }

    coroutineScope {
        repeat(parallel) {
            launch {
                while (failed.get() < maxFailures && allowed()) {
                    ensureActive()
                    val item = items.getOrNull(next.getAndIncrement()) ?: break
                    if (succeeds(item)) {
                        done.incrementAndGet()
                        onDone()
                    } else {
                        failed.incrementAndGet()
                    }
                }
            }
        }
    }
    return DownloadResult(failed.get(), items.size - done.get())
}

/**
 * يكتب في ملف مؤقت خاص بهذه الكتابة ثم ينقله مكان [file] إن كان سليماً، فلا يبقى ملف ناقص عند الانقطاع،
 * ولا تختلط كتابتان لنفس الملف (التنزيل الكامل وفتح الصفحة في الوقت نفسه).
 */
fun saveAtomically(file: File, valid: (File) -> Boolean = { it.length() > 0 }, write: (OutputStream) -> Unit) {
    val tmp = File.createTempFile(file.name, ".tmp", file.parentFile)
    try {
        tmp.outputStream().use(write)
        check(valid(tmp)) { "Invalid file: ${file.name}" }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } finally {
        tmp.delete()
    }
}

/** هل يبدأ الملف بترويسة خط TrueType أو OpenType؟ (لا صفحة خطأ مثلاً) */
fun isFont(file: File): Boolean {
    val head = file.inputStream().use { s -> List(4) { s.read() } }
    return head == listOf(0, 1, 0, 0) || head == "OTTO".map { it.code }
}
