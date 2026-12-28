package app.quran.tilawa

/**
 * المسموع على دفعات: كل جلسة تعرّف تنتهي عند السكوت فنبدأ غيرها.
 * pending: كلمات جلسات سابقة لم تُنسب لآية بعد، skip: ما نُسب من كلمات الجلسة الحالية
 */
class HeardBuffer {
    private var pending = emptyList<String>()
    private var partial = emptyList<String>()
    private var skip = 0

    fun words(): List<String> = pending + partial.drop(skip)

    /** نتيجة جزئية: كل كلمات الجلسة الحالية حتى الآن */
    fun onPartial(words: List<String>) { partial = words }

    /** النتيجة النهائية للجلسة */
    fun onFinal(words: List<String>) {
        pending = pending + words.drop(skip)
        partial = emptyList()
        skip = 0
    }

    /** انتهت الجلسة بخطأ دون نتيجة نهائية: نُبقي ما لم يُنسب من كلماتها، والجلسة التالية تبدأ من أولها */
    fun onSessionFailed() = onFinal(partial)

    /** نُسبت أول [n] كلمات لآية اكتملت */
    fun consume(n: Int) {
        val fromPending = minOf(n, pending.size)
        pending = pending.drop(fromPending)
        skip += n - fromPending
    }

    /** إهمال كل ما سُمع حتى الآن */
    fun discard() {
        pending = emptyList()
        skip = partial.size
    }
}

/** حدّ لإعادة المحاولات المتتالية ([max] محاولات دون نجاح بينها) */
class RetryLimit(private val max: Int) {
    private var used = 0

    /** هل بقيت محاولة؟ وتُحسب */
    fun tryAgain(): Boolean = used++ < max

    fun reset() { used = 0 }
}
