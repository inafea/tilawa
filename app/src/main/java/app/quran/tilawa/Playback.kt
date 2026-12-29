package app.quran.tilawa

import androidx.media3.common.Player

/** قرارات التشغيل مفصولة عن المشغّل حتى تُختبر وحدها */
object Playback {
    /** أول ما يُشغَّل (0 = البسملة). مع تكرار الآية نتجاوز البسملة، وإلا تكررت هي بلا نهاية */
    fun firstAyah(hasBasmala: Boolean, ayah: Int, repeatOne: Boolean): Int =
        if (hasBasmala && ayah <= 1 && !repeatOne) 0 else ayah.coerceAtLeast(1)

    /** التلاوة جارية أو ستبدأ فور انتهاء التحميل (isPlaying وحدها false أثناء التحميل) */
    fun isRequested(isPlaying: Boolean, playWhenReady: Boolean, state: Int): Boolean =
        isPlaying || (playWhenReady && state == Player.STATE_BUFFERING)

    /** السورة التالية بعد انتهاء [finished]؛ تفريغ القائمة يُبلَّغ كانتهاء أيضاً وليس نهاية سورة */
    fun nextSurah(autoNext: Boolean, finished: Int?, itemCount: Int): Int? =
        finished?.takeIf { autoNext && itemCount > 0 && it < 114 }?.plus(1)
}

/**
 * ينفذ طلب انتقال ثم يمسحه، ولو قُطع الانتقال. المسح قبل التمرير يغيّر مفتاح LaunchedEffect
 * فيُلغى التمرير نفسه.
 */
suspend fun consumeJump(scroll: suspend () -> Unit, handled: () -> Unit) {
    try {
        scroll()
    } finally {
        handled()
    }
}
