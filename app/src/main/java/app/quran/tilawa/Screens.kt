package app.quran.tilawa

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// =====================================================================
// الشاشة الرئيسية: فهرس السور
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurahListScreen(vm: QuranViewModel, snackbar: SnackbarHostState) {
    val surahs = remember(vm.query) { Surahs.search(vm.query) }
    var menuOpen by remember { mutableStateOf(false) }
    var donateOpen by remember { mutableStateOf(false) }
    if (donateOpen) DonateDialog(onDismiss = { donateOpen = false })
    var aboutOpen by remember { mutableStateOf(false) }
    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
    var reviewPicker by remember { mutableStateOf(false) }
    var byJuz by rememberSaveable { mutableStateOf(false) }

    if (reviewPicker) {
        SurahPickerDialog(
            onPick = { reviewPicker = false; vm.requestReview(it) },
            onDismiss = { reviewPicker = false },
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("القرآن الكريم", fontFamily = ThuluthFont, fontSize = 30.sp) },
                actions = {
                    IconButton(onClick = { vm.cycleTheme() }) {
                        when (vm.themeMode) {
                            1 -> Icon(Icons.Filled.LightMode, "الوضع الفاتح (اضغط للتبديل)")
                            2 -> Icon(Icons.Filled.DarkMode, "الوضع الداكن (اضغط للتبديل)")
                            else -> Icon(Icons.Filled.BrightnessAuto, "الوضع حسب النظام (اضغط للتبديل)")
                        }
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "المزيد")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("تنزيل المصحف كاملاً للقراءة دون إنترنت") },
                            leadingIcon = { Icon(Icons.Filled.CloudDownload, null) },
                            onClick = { menuOpen = false; vm.downloadMushaf() },
                        )
                        DropdownMenuItem(
                            text = { Text("الانتقال تلقائياً للسورة التالية") },
                            trailingIcon = { Switch(checked = vm.autoNext, onCheckedChange = null) },
                            onClick = { vm.toggleAutoNext() },
                        )
                        if (Donation.isEnabled()) DropdownMenuItem(
                            text = { Text("دعم التطبيق بالتبرع") },
                            leadingIcon = { Icon(Icons.Filled.Favorite, null) },
                            onClick = { menuOpen = false; donateOpen = true },
                        )
                        DropdownMenuItem(
                            text = { Text("حول التطبيق والخصوصية") },
                            leadingIcon = { Icon(Icons.Filled.Info, null) },
                            onClick = { menuOpen = false; aboutOpen = true },
                        )
                    }
                },
                colors = patternBarColors(),
                modifier = Modifier.islamicPattern(),
            )
        },
        bottomBar = {
            if (vm.playingSurah != null) {
                PlayerBar(vm, onTitleClick = { vm.playingSurah?.let { vm.openSurah(it, vm.playingAyah) } })
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { reviewPicker = true }) { Icon(Icons.Filled.Mic, "تسميع") }
        },
        // الواجهة من اليمين لليسار، فالبداية هي الجهة اليمنى
        floatingActionButtonPosition = FabPosition.Start,
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = vm.query,
                    onValueChange = { vm.query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("ابحث باسم السورة أو رقمها") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (vm.query.isNotEmpty()) {
                            IconButton(onClick = { vm.query = "" }) { Icon(Icons.Filled.Close, "مسح") }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
            }

            item {
                Text("القارئ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                ReciterChips(vm)
            }

            if (vm.downloading) {
                item {
                    val percent = Arabic.digits((vm.downloadProgress * 100).toInt())
                    Text(
                        (if (vm.downloadingFonts) "جارٍ تنزيل خطوط الصفحات" else "جارٍ تنزيل نص المصحف") + " $percent٪",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { vm.downloadProgress }, modifier = Modifier.fillMaxWidth())
                }
            }

            if (vm.lastSurah > 0 && vm.query.isBlank()) {
                item { ContinueCard(vm) }
            }

            if (vm.query.isBlank()) {
                item { IndexTabs(byJuz, onChange = { byJuz = it }) }
            }

            if (byJuz && vm.query.isBlank()) {
                for (juz in 1..Juzs.COUNT) {
                    item(key = "juz_$juz") { JuzHeader(juz) }
                    val (startSurah, startAyah) = Juzs.start(juz)
                    items(Juzs.surahsOf(juz), key = { "juz_${juz}_${it.number}" }) { s ->
                        // السورة التي يبدأ الجزء من وسطها تُفتح عند أول آية في الجزء (دون تشغيل التلاوة)
                        val ayah = if (s.number == startSurah) startAyah else 1
                        SurahRow(
                            surah = s,
                            playing = vm.playingSurah == s.number,
                            onClick = { vm.openSurah(s.number, ayah) },
                        )
                    }
                }
            } else items(surahs, key = { it.number }) { s ->
                SurahRow(
                    surah = s,
                    playing = vm.playingSurah == s.number,
                    // فتح السورة لا يبدأ التلاوة؛ يبدؤها المستخدم بزر التشغيل في المصحف
                    onClick = { vm.openSurah(s.number) },
                )
            }
        }
    }
}

@Composable
private fun ContinueCard(vm: QuranViewModel) {
    val s = Surahs.get(vm.lastSurah)
    Card(
        onClick = { vm.openSurah(s.number, vm.lastAyah) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(18.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("متابعة من حيث توقفت", style = MaterialTheme.typography.labelMedium)
                Text(
                    "سورة ${s.name} • الآية ${Arabic.digits(vm.lastAyah)}",
                    fontFamily = QuranFont, fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            FilledIconButton(onClick = { vm.openSurah(s.number, vm.lastAyah); vm.playFrom(s.number, vm.lastAyah) }) {
                Icon(Icons.Filled.PlayArrow, "استماع")
            }
        }
    }
}

@Composable
private fun SurahRow(surah: Surah, playing: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NumberBadge(surah.number)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                SurahName(surah.number, fontSize = 30.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${surah.revelation} • ${Arabic.ayahCountLabel(surah.ayahCount)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (playing) Icon(Icons.Filled.GraphicEq, "قيد التشغيل", tint = MaterialTheme.colorScheme.secondary)
        }
    }
}

/** الفهرس: بالسور أو بالأجزاء */
@Composable
private fun IndexTabs(byJuz: Boolean, onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(false to "السور", true to "الأجزاء").forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = byJuz == value,
                onClick = { onChange(value) },
                shape = SegmentedButtonDefaults.itemShape(i, 2),
                // نفس لون بطاقة "متابعة من حيث توقفت" للخيار المحدد
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) { Text(label) }
        }
    }
}

@Composable
private fun JuzHeader(juz: Int) {
    // الرقم بخط أميري: خط الثلث يرسم الأرقام العربية بأشكال الأرقام اللاتينية
    Text(
        buildAnnotatedString {
            append("الجزء ")
            withStyle(SpanStyle(fontFamily = QuranFont, fontSize = 22.sp)) { append(Arabic.digits(juz)) }
        },
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
        fontFamily = ThuluthFont,
        fontSize = 26.sp,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** اسم السورة بخط الثلث من خط أسماء السور (يُقرأ لقارئ الشاشة نصاً عادياً) */
@Composable
fun SurahName(
    number: Int,
    fontSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    lineHeight: TextUnit = fontSize * 1.3f,
) {
    val name = "سورة ${Surahs.get(number).name}"
    Text(
        surahNameCode(number),
        modifier.semantics { contentDescription = name },
        fontFamily = SurahNameFont,
        fontSize = fontSize,
        lineHeight = lineHeight,
        color = color,
        maxLines = 1,
    )
}

@Composable
private fun NumberBadge(n: Int) {
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            Arabic.digits(n),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun ReciterChips(vm: QuranViewModel) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Reciters.all.forEach { r ->
            FilterChip(
                selected = r.id == vm.reciter.id,
                onClick = { vm.selectReciter(r) },
                label = { Text(r.name) },
                leadingIcon = if (r.id == vm.reciter.id) {
                    { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }
                } else null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}

// شاشة المصحف (صفحات) في MushafScreen.kt

// =====================================================================
// شريط التحكم بالتلاوة
// =====================================================================

@Composable
fun PlayerBar(vm: QuranViewModel, onTitleClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val playing = vm.playingSurah
    val title = when {
        playing != null -> "سورة ${Surahs.get(playing).name} • " +
            if (vm.playingAyah == 0) "البسملة" else "الآية ${Arabic.digits(vm.playingAyah.coerceAtLeast(1))}"
        vm.openSurah != null -> "استمع إلى سورة ${Surahs.get(vm.openSurah!!).name}"
        else -> "اختر سورة للاستماع"
    }

    Surface(color = colors.surfaceVariant, shadowElevation = 12.dp, tonalElevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f).then(
                    if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier
                )
            ) {
                Text(title, fontFamily = QuranFont, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(vm.reciter.name, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }

            IconButton(onClick = { vm.toggleRepeat() }) {
                Icon(
                    if (vm.repeatOne) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = if (vm.repeatOne) "إيقاف تكرار الآية" else "تكرار الآية",
                    tint = if (vm.repeatOne) colors.secondary else colors.onSurfaceVariant,
                )
            }
            // في الواجهة العربية: "السابق" على اليمين بسهم يشير لليمين، و"التالي" على اليسار
            IconButton(onClick = { vm.previous() }) {
                Icon(Icons.Filled.SkipNext, "الآية السابقة")
            }
            FilledIconButton(onClick = { vm.togglePlay() }, modifier = Modifier.size(52.dp)) {
                if (vm.isBuffering && !vm.isPlaying) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = colors.onPrimary)
                } else {
                    Icon(
                        if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (vm.isPlaying) "إيقاف مؤقت" else "تشغيل",
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            IconButton(onClick = { vm.next() }) {
                Icon(Icons.Filled.SkipPrevious, "الآية التالية")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
/** الشريط شفاف لتظهر تحته الزخرفة (Modifier.islamicPattern) */
internal fun patternBarColors() = TopAppBarDefaults.topAppBarColors(
    containerColor = Color.Transparent,
    scrolledContainerColor = Color.Transparent,
    titleContentColor = MaterialTheme.colorScheme.onPrimary,
    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
)
