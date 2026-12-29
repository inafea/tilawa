package app.quran.tilawa

import android.app.Application
import android.content.ComponentName
import android.net.ConnectivityManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * آلية التزامن: كل آية ملف صوتي مستقل، تُرصّ في قائمة تشغيل واحدة للسورة.
 * معرّف كل عنصر "سورة:آية" (والبسملة آية رقم 0)، فعند انتقال المشغّل إلى العنصر التالي
 * نعرف تماماً الآية التي يتلوها القارئ ونبرزها في الشاشة.
 */
class QuranViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = QuranRepository(app)
    private val prefs = Prefs(app)

    // ---------- حالة الواجهة ----------
    var query by mutableStateOf("")
    var message by mutableStateOf<String?>(null)

    var reciter by mutableStateOf(Reciters.byId(prefs.reciterId))
        private set
    var fontSize by mutableFloatStateOf(prefs.fontSize)
        private set
    var autoNext by mutableStateOf(prefs.autoNext)
        private set
    /** 0 = حسب النظام، 1 = فاتح، 2 = داكن */
    var themeMode by mutableIntStateOf(prefs.themeMode)
        private set

    /** شاشة المصحف مفتوحة؟ */
    var readerOpen by mutableStateOf(false)
        private set
    /** السورة المعروضة حالياً في المصحف (سورة أول آية في الصفحة) */
    var openSurah by mutableStateOf<Int?>(null)
        private set
    /** الصفحة المعروضة حالياً (١..٦٠٤) */
    var currentPage by mutableIntStateOf(1)
        private set
    /** طلب انتقال الصفحات؛ كائن جديد في كل مرة حتى يتكرر الطلب لنفس الصفحة */
    var jump by mutableStateOf<PageJump?>(null)
        private set
    val pages = mutableStateMapOf<Int, List<PageAyah>>()
    /** خط كل صفحة محمّلة (لكل صفحة من المصحف المطبوع خط خاص بها) */
    val pageFonts = mutableStateMapOf<Int, FontFamily>()
    val pageErrors = mutableStateMapOf<Int, Boolean>()
    private val loadingPages = mutableSetOf<Int>()
    private val surahPages = HashMap<Int, IntArray>()
    var downloading by mutableStateOf(false)
        private set
    /** نسبة ما نُزّل من المرحلة الجارية (النص ثم خطوط الصفحات) */
    var downloadProgress by mutableFloatStateOf(0f)
        private set
    var downloadingFonts by mutableStateOf(false)
        private set
    /** طلب المستخدم التنزيل بنفسه، فتُنزَّل الخطوط ولو على شبكة محدودة */
    @Volatile
    private var allowMetered = false

    // ---------- حالة التشغيل ----------
    var playingSurah by mutableStateOf<Int?>(null)
        private set
    var playingAyah by mutableIntStateOf(-1) // 0 = البسملة
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var repeatOne by mutableStateOf(false)
        private set

    var lastSurah by mutableIntStateOf(prefs.lastSurah)
        private set
    var lastAyah by mutableIntStateOf(prefs.lastAyah)
        private set

    private var controller: MediaController? = null
    /** طلب التشغيل الجاري جلب روابطه (السورة والآية)، ومهمته لإلغائه */
    private var pendingPlay: Pair<Int, Int>? = null
    private var playJob: Job? = null
    private val controllerFuture: ListenableFuture<MediaController>

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updateCurrent(mediaItem)
        override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
        override fun onRepeatModeChanged(repeatMode: Int) { repeatOne = repeatMode == Player.REPEAT_MODE_ONE }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = updateBuffering()
        override fun onPlaybackStateChanged(state: Int) {
            updateBuffering()
            if (state == Player.STATE_ENDED) onSurahFinished()
        }
        override fun onPlayerError(error: PlaybackException) {
            isBuffering = false
            message = "تعذّر تشغيل التلاوة، تحقّق من الاتصال بالإنترنت"
        }
    }

    init {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(app, token).buildAsync()
        controllerFuture.addListener({
            val c = runCatching { controllerFuture.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            // استعادة الحالة إن كانت التلاوة مستمرة في الخلفية
            isPlaying = c.isPlaying
            repeatOne = c.repeatMode == Player.REPEAT_MODE_ONE
            updateCurrent(c.currentMediaItem)
        }, ContextCompat.getMainExecutor(app))
        // أول استخدام: ننزّل المصحف كاملاً، ويُستكمل ما بقي منه عند كل فتح
        downloadMushaf(auto = true)
    }

    // ---------- التصفح ----------
    fun openSurah(number: Int, scrollToAyah: Int = 0) {
        // طلب انتقال قديم (من صفحة التلاوة السابقة) لا يجب أن يعيد المستخدم إلى صفحة السورة الجارية
        jump = null
        currentPage = Pages.startOf(number)
        openSurah = number
        readerOpen = true
        if (scrollToAyah > 1) {
            viewModelScope.launch {
                val p = pageOf(number, scrollToAyah)
                if (readerOpen && p != currentPage) jump = PageJump(p, animate = false)
            }
        }
    }

    /** سورة طُلبت مراجعتها من القائمة؛ تبدأها شاشة المصحف ثم تمسحها */
    var reviewRequest by mutableStateOf<Int?>(null)
        private set

    fun requestReview(surah: Int) {
        pausePlayback()
        openSurah(surah)
        reviewRequest = surah
    }

    fun reviewRequestHandled() {
        reviewRequest = null
    }

    fun closeSurah() {
        readerOpen = false
        openSurah = null
    }

    /** تستدعيها الواجهة بعد استهلاك طلب الانتقال حتى لا يتكرر عند إعادة فتح المصحف */
    fun jumpHandled(handled: PageJump) {
        // قد يصل طلب أحدث أثناء الانتقال فلا نمسحه
        if (jump === handled) jump = null
    }

    /** تستدعيها الواجهة عند استقرار الصفحة المعروضة */
    fun onPageShown(page: Int) {
        currentPage = page
        openSurah = pages[page]?.firstOrNull()?.surah ?: Pages.surahAt(page)
        loadPage(page)
    }

    fun loadPage(page: Int) {
        if (page !in 1..Pages.COUNT || pages.containsKey(page) || !loadingPages.add(page)) return
        pageErrors.remove(page)
        viewModelScope.launch {
            runCatching { repo.getPage(page) to repo.getPageFont(page) }
                .onSuccess { (it, font) ->
                    pageFonts[page] = FontFamily(Font(font))
                    pages[page] = it
                    if (page == currentPage) openSurah = it.firstOrNull()?.surah ?: openSurah
                }
                .onFailure { pageErrors[page] = true }
            loadingPages.remove(page)
        }
    }

    /** رقم الصفحة التي فيها الآية (البسملة = الآية ١) */
    private suspend fun pageOf(surah: Int, ayah: Int): Int {
        val map = surahPages[surah] ?: runCatching {
            repo.getAyahs(surah).map { it.page }.toIntArray().also { surahPages[surah] = it }
        }.getOrNull()
        return map?.getOrNull(ayah.coerceAtLeast(1) - 1)?.takeIf { it > 0 } ?: Pages.startOf(surah)
    }

    // ---------- التشغيل ----------
    fun playFrom(surah: Int, ayah: Int) {
        playJob?.cancel()
        pendingPlay = surah to ayah
        playJob = viewModelScope.launch {
            val c = controller
            if (c == null) {
                pendingPlay = null
                message = "جارٍ تهيئة المشغّل، حاول مرة أخرى"
                return@launch
            }
            isBuffering = true
            val audio = runCatching { repo.getAudio(surah, reciter) }.getOrElse {
                if (it is CancellationException) throw it // أُلغي الطلب: لا خطأ يُعرض
                pendingPlay = null
                isBuffering = false
                message = "تعذّر جلب التلاوة، تحقّق من الاتصال بالإنترنت"
                return@launch
            }
            pendingPlay = null
            val info = Surahs.get(surah)
            val items = mutableListOf<MediaItem>()
            audio.basmala?.let { items += mediaItem(surah, 0, it, "سورة ${info.name} • البسملة") }
            audio.ayahs.forEachIndexed { i, a ->
                items += mediaItem(surah, i + 1, a, "سورة ${info.name} • الآية ${Arabic.digits(i + 1)}")
            }
            val hasBasmala = audio.basmala != null
            val first = Playback.firstAyah(hasBasmala, ayah, c.repeatMode == Player.REPEAT_MODE_ONE)
            val start = (if (hasBasmala) first else first - 1).coerceIn(0, items.lastIndex)

            c.setMediaItems(items, start, 0L)
            c.prepare()
            c.play()
            playingSurah = surah
            playingAyah = first
        }
    }

    /** التلاوة جارية أو قيد التحميل */
    private fun playbackRequested(): Boolean =
        pendingPlay != null || controller?.let { Playback.isRequested(it.isPlaying, it.playWhenReady, it.playbackState) } == true

    /** إيقاف مؤقت، ويلغي أيضاً تلاوة لم يكتمل تحميلها */
    fun pausePlayback() {
        playJob?.cancel()
        pendingPlay = null
        isBuffering = false
        controller?.pause()
    }

    fun togglePlay() {
        val c = controller ?: return
        // الإيقاف المؤقت فوري دائماً، ولا يُعيد الآية ولا يبدأ سورة أخرى
        if (playbackRequested()) {
            pausePlayback()
            return
        }
        val viewing = openSurah
        // في المصحف: إن لم تكن التلاوة الجارية في الصفحة المعروضة (تصفّح المستخدم غيرها) نبدأ من أول آية فيها
        val onPage = pages[currentPage]
        if (readerOpen && onPage != null && onPage.none { it.surah == playingSurah && it.numberInSurah == playingAyah.coerceAtLeast(1) }) {
            val first = onPage.first()
            playFrom(first.surah, first.numberInSurah)
            return
        }
        // خارج المصحف: السورة المفتوحة غير الجارية تبدأ من أولها (في المصحف تكفي الصفحة)
        if (!readerOpen && viewing != null && playingSurah != viewing) {
            playFrom(viewing, 1)
            return
        }
        if (c.mediaItemCount == 0) {
            val s = viewing ?: lastSurah.takeIf { it > 0 } ?: 1
            playFrom(s, if (s == lastSurah) lastAyah.coerceAtLeast(1) else 1)
            return
        }
        if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0L)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun next() {
        controller?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }
    }

    fun previous() {
        controller?.let {
            // مع تكرار الآية لا نرجع إلى البسملة، وإلا تكررت بلا نهاية
            val toBasmala = playingAyah == 1 && it.repeatMode == Player.REPEAT_MODE_ONE
            if (it.hasPreviousMediaItem() && !toBasmala) it.seekToPreviousMediaItem() else it.seekTo(0L)
        }
    }

    fun toggleRepeat() {
        controller?.let {
            val repeat = it.repeatMode != Player.REPEAT_MODE_ONE
            it.repeatMode = if (repeat) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            // التكرار للآية لا للبسملة
            if (repeat && playingAyah == 0 && it.hasNextMediaItem()) it.seekToNextMediaItem()
        }
    }

    fun selectReciter(r: Reciter) {
        if (r.id == reciter.id) return
        reciter = r
        prefs.reciterId = r.id
        val target = pendingPlay ?: playingSurah?.let { it to playingAyah.coerceAtLeast(1) }
        if (playbackRequested() && target != null) {
            playFrom(target.first, target.second) // نكمل من نفس الآية بصوت القارئ الجديد
        } else {
            // قبل التفريغ: المتحكم يُبلغ عن "انتهاء" فور تفريغ القائمة، فلا يُحسب انتهاءً للسورة
            playingSurah = null
            playingAyah = -1
            controller?.clearMediaItems()
        }
    }

    fun changeFontSize(delta: Float) {
        fontSize = (fontSize + delta).coerceIn(18f, 46f)
        prefs.fontSize = fontSize
    }

    /** التبديل الدوري: تلقائي ← فاتح ← داكن ← تلقائي */
    fun cycleTheme() {
        themeMode = (themeMode + 1) % 3
        prefs.themeMode = themeMode
    }

    fun toggleAutoNext() {
        autoNext = !autoNext
        prefs.autoNext = autoNext
    }

    /**
     * تنزيل ما لم يُحفظ من المصحف. النص صغير فيُنزَّل على أي شبكة، أما خطوط الصفحات (نحو ١٨٠ م.ب)
     * فتُنزَّل تلقائياً على الشبكات غير المحدودة فقط، وعلى أي شبكة إن طلبها المستخدم من القائمة.
     */
    fun downloadMushaf(auto: Boolean = false) {
        if (!auto) allowMetered = true
        if (downloading) return
        downloading = true
        viewModelScope.launch {
            try {
                val textMissing = repo.isTextMissing()
                if (auto && !textMissing && repo.missingFonts().isEmpty()) return@launch
                var failed = false
                if (textMissing) {
                    downloadProgress = 0f
                    failed = runCatching { repo.downloadText(::updateProgress) }
                        .onFailure { if (it is CancellationException) throw it }
                        .isFailure
                }
                var fonts = repo.missingFonts()
                if (!failed && fonts.isNotEmpty() && fontsAllowed()) {
                    downloadProgress = 0f
                    downloadingFonts = true
                    failed = repo.downloadFonts(fonts, ::fontsAllowed, ::updateProgress).failed > 0
                    fonts = repo.missingFonts()
                }
                MushafDownload.message(auto, textMissing, failed, fonts.size)?.let { message = it }
            } finally {
                downloading = false
                downloadingFonts = false
                allowMetered = false
            }
        }
    }

    private fun updateProgress(done: Int, total: Int) {
        downloadProgress = done.toFloat() / total
    }

    private fun fontsAllowed(): Boolean =
        allowMetered || getApplication<Application>().getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == false

    // ---------- داخلي ----------
    /** مؤشر التحميل يظهر فقط لتلاوة مطلوبة، لا لتلاوة أُوقفت أثناء التحميل */
    private fun updateBuffering() {
        isBuffering = pendingPlay != null ||
            controller?.let { it.playWhenReady && it.playbackState == Player.STATE_BUFFERING } == true
    }

    private fun mediaItem(surah: Int, ayah: Int, audio: AyahAudio, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId("$surah:$ayah")
            .setUri(audio.url)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(audio.url)).build())
            // الآية مقطع من ملف السورة عند القرّاء الذين لا تتوفر تلاواتهم آية بآية
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(audio.startMs)
                    .setEndPositionMs(audio.endMs ?: C.TIME_END_OF_SOURCE)
                    .build()
            )
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(reciter.name)
                    .setAlbumTitle("القرآن الكريم")
                    .build()
            )
            .build()

    private fun updateCurrent(item: MediaItem?) {
        val parts = item?.mediaId?.split(":") ?: return
        val s = parts.getOrNull(0)?.toIntOrNull() ?: return
        val a = parts.getOrNull(1)?.toIntOrNull() ?: return
        val prevSurah = playingSurah
        val prevAyah = playingAyah
        playingSurah = s
        playingAyah = a
        // التزامن: ننتقل إلى صفحة الآية التي يتلوها القارئ، فقط إن كان المستخدم يتابع صفحة الآية السابقة؛
        // فإن تصفّح صفحة أخرى أثناء الاستماع لا نعيده إليها
        if (readerOpen) {
            viewModelScope.launch {
                val p = pageOf(s, a)
                val following = prevSurah == null || prevAyah < 0 || pageOf(prevSurah, prevAyah) == currentPage
                if (readerOpen && following && p != currentPage && playingSurah == s && playingAyah == a) jump = PageJump(p, animate = true)
            }
        }
        if (a > 0) {
            prefs.saveLast(s, a)
            lastSurah = s
            lastAyah = a
        }
    }

    private fun onSurahFinished() {
        Playback.nextSurah(autoNext, playingSurah, controller?.mediaItemCount ?: 0)?.let { playFrom(it, 1) }
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
        super.onCleared()
    }
}

class PageJump(val page: Int, val animate: Boolean)
