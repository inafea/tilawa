package app.quran.tilawa

import kotlin.math.ceil

/**
 * مقارنة تلاوة المستخدم (نص خدمة التعرف على الكلام) بنص الآية بالرسم العثماني.
 * المقارنة كلمة بكلمة بعد التوحيد، مع تسامح في الفروق الإملائية بين الرسم العثماني
 * والإملاء الحديث الذي تكتب به خدمة التعرف (الصلوة/الصلاة، الكتب/الكتاب).
 */
object Recitation {
    private val AYAH_NUMBER = Regex("""\s*[٠-٩]+$""")
    private val nonLetters = Regex("[^\\u0621-\\u064A]")
    private val spaces = Regex("\\s+")

    /** كلمات الآية كما تُعرض (دون رقم الآية)، بالترتيب نفسه الذي يرسمه المصحف */
    fun displayWords(text: String): List<String> = text.replace(AYAH_NUMBER, "").split(' ')

    /** كلمات الآية للمقارنة: (موضع الكلمة المعروضة، الكلمة بعد التوحيد)، وتُستبعد علامات الوقف المنفصلة */
    fun words(text: String): List<Pair<Int, String>> =
        displayWords(text).mapIndexedNotNull { i, w -> expectedForm(w).takeIf { normalize(w).isNotEmpty() }?.let { i to it } }

    fun heardWords(s: String): List<String> = s.split(spaces).map(::normalize).filter { it.isNotEmpty() }

    fun normalize(w: String): String = Arabic.normalize(w).replace(nonLetters, "")

    /** علامة داخلية بعد الحرف الذي قد لا يُكتب في الإملاء الحديث */
    private const val OPTIONAL = '\uE000'
    private const val MARKS = "[\\u064B-\\u065F\\u06D6-\\u06ED]*"

    // قواعد الرسم العثماني بترميز المجمع، تُطبَّق بالترتيب قبل حذف التشكيل
    private val uthmaniRules = listOf(
        // ٱلَّيۡل = الليل، ٱلَّٰتي = اللاتي
        Regex("ٱل([\\u064E\\u0651]+)(?=يۡل|\\u0670)") to "ٱلل$OPTIONAL$1",
        // ىٰ آخر الكلمة ألف مقصورة، وفي وسطها (هدىٰهم) ومثلها وٰ (الصلوٰة) كرسي لألف
        Regex("[ىي]\\u0670(?=$MARKS$)") to "ى",
        Regex("([وىي])\\u0670") to "$1${OPTIONAL}ا$OPTIONAL",
        Regex("\\u0670") to "ا$OPTIONAL",
        // السكون المستدير (U+0652) علامة الحرف الذي لا يُنطق
        Regex("([\\u0621-\\u064A])[\\u064B-\\u0651]*\\u0652") to "$1$OPTIONAL",
        // الحروف الصغيرة: داوۥد، بهۦ، إبرٰهـۧم، نـۨجي
        Regex("\\u06E5") to "و$OPTIONAL",
        Regex("[\\u06E6\\u06E7]") to "ي$OPTIONAL",
        Regex("\\u06E8") to "ن$OPTIONAL",
        // همزة على ياء (تلقآيِٕ) أو بلا كرسي (يسـَٔلون)
        Regex("[ىي][\\u064B-\\u0652]*[\\u0654\\u0655]") to "ئ",
        Regex("[\\u0654\\u0655]") to "ء",
    )

    /** كلمة المصحف بعد التوحيد، مع تعليم الحروف التي قد لا تُكتب لتستعملها [same] */
    private fun expectedForm(w: String): String =
        Arabic.normalize(uthmaniRules.fold(w) { s, (rule, to) -> s.replace(rule, to) })
            .filter { it == OPTIONAL || it in '\u0621'..'\u064A' }

    private fun isHamza(c: Char?) = c == 'ء' || c == 'ؤ' || c == 'ئ'

    /**
     * هل [heard] هي كلمة المصحف [expected] نفسها؟ يُقبل فقط ما يختلف فيه الرسم العثماني عن الإملاء الحديث،
     * فلا يُقبل تغيير حرف ولا زيادة ألف أو نقصها.
     */
    fun same(expected: String, heard: String): Boolean {
        fun go(i: Int, j: Int): Boolean {
            val e = expected.getOrNull(i)
            val h = heard.getOrNull(j)
            if (e == null && h == null) return true
            val optional = expected.getOrNull(i + 1) == OPTIONAL
            val next = if (optional) i + 2 else i + 1
            if (e != null) {
                if (e == h && go(next, j + 1)) return true
                if ((optional || isHamza(e)) && go(next, j)) return true
                if (isHamza(e) && h == 'ا' && go(next, j + 1)) return true
                // رءا = رأى
                if (e == 'ا' && h == 'ي' && next == expected.length && j == heard.lastIndex && isHamza(expected.getOrNull(i - 1))) return true
            }
            if (h == null) return false
            val previous = heard.getOrNull(j - 1)
            // جاءو = جاءوا
            if (e == null && h == 'ا' && previous == 'و' && j == heard.lastIndex) return true
            // همزة زائدة في الإملاء، أو واو وياء مكررتان (يحي = يحيي)
            return (isHamza(h) || h == previous && (h == 'و' || h == 'ي')) && go(i, j + 1)
        }
        return go(0, 0)
    }

    private val optionalLetter = Regex(".$OPTIONAL")

    /** هيكل الكلمة دون الألف والهمزة المفردة: الرسم العثماني يحذف الألف كثيراً */
    private fun skeleton(w: String) = w.replace(optionalLetter, "").filter { it != 'ا' && it != 'ء' }

    /** تشابه يكفي لمعرفة أي كلمة يقصدها المستخدم ومتابعة موضعه؛ صحة الكلمة تحددها [same] */
    fun similar(a: String, b: String): Boolean {
        if (a == b) return true
        val x = skeleton(a)
        val y = skeleton(b)
        if (x == y) return true
        val len = maxOf(x.length, y.length)
        val allowed = when {
            len <= 3 -> 0
            len <= 6 -> 1
            else -> 2
        }
        return distance(x, y) <= allowed
    }

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    /**
     * لكل كلمة متوقعة: موضع الكلمة المسموعة المقابلة لها أو -1 (أطول تتابع مشترك مع التسامح)،
     * وعند تساوي الطول يُفضَّل التتابع الأكثر كلمات صحيحة (من أخطأ في كلمة ثم أعادها صحيحة).
     */
    fun align(expected: List<String>, heard: List<String>): IntArray {
        val n = expected.size
        val m = heard.size
        // وزن المقابلة n+1 (فالعدد أولاً)، وتزيد واحداً إن كانت الكلمة صحيحة
        val weight = Array(n) { i ->
            IntArray(m) { j -> if (same(expected[i], heard[j])) n + 2 else if (similar(expected[i], heard[j])) n + 1 else 0 }
        }
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            val match = if (weight[i][j] > 0) dp[i + 1][j + 1] + weight[i][j] else 0
            dp[i][j] = maxOf(match, dp[i + 1][j], dp[i][j + 1])
        }
        val out = IntArray(n) { -1 }
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                weight[i][j] > 0 && dp[i][j] == dp[i + 1][j + 1] + weight[i][j] -> { out[i] = j; i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }
        return out
    }

    /**
     * [matched]: لكل كلمة متوقعة موضع قراءتها الصحيحة أو -1 (فائتة أو قُرئت خطأً).
     * [complete]: قُرئت الكلمة الأخيرة ومعظم الآية (٦٠٪ فأكثر) ولو مع خطأ، فتُكشف الآية وينتقل إلى التالية.
     * [consumed]: عدد الكلمات المسموعة التي تخص هذه الآية؛ ما بعدها بداية الآية التالية.
     */
    class Progress(val matched: IntArray, val complete: Boolean, val consumed: Int)

    fun progress(expected: List<String>, heard: List<String>): Progress {
        if (expected.isEmpty()) return Progress(IntArray(0), complete = true, consumed = 0)
        val a = align(expected, heard)
        val count = a.count { it >= 0 }
        val last = a.last()
        val complete = last >= 0 && count >= ceil(expected.size * 0.6).toInt()
        val correct = IntArray(a.size) { i -> if (a[i] >= 0 && same(expected[i], heard[a[i]])) a[i] else -1 }
        return Progress(correct, complete, if (complete) last + 1 else 0)
    }
}
