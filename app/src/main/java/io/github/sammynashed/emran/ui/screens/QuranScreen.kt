package io.github.sammynashed.emran.ui.screens

import io.github.sammynashed.emran.ui.components.EmranAlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy

import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.sammynashed.emran.tajweed.TajweedRule
import io.github.sammynashed.emran.tajweed.MushafText
import io.github.sammynashed.emran.tajweed.tajweedPage
import io.github.sammynashed.emran.tajweed.wordKey
import io.github.sammynashed.emran.recitation.RecitationAssessor
import io.github.sammynashed.emran.recitation.rememberHifzSession
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.sammynashed.emran.R
import io.github.sammynashed.emran.data.QuranChapter
import io.github.sammynashed.emran.data.QuranVerse

import io.github.sammynashed.emran.ui.localization.LocalAppLanguage
import io.github.sammynashed.emran.ui.localization.Localizations
import io.github.sammynashed.emran.ui.localization.Text
import io.github.sammynashed.emran.ui.viewmodel.QuranUiState
import io.github.sammynashed.emran.ui.viewmodel.QuranViewModel

/**
 * The three page finishes. Paper is a warm printed-page cream with ink-black text;
 * Night is warm charcoal with parchment text (not blue-grey, which reads as a screen);
 * AMOLED is true black with softened text so it does not glare. [ornament] is the
 * gilt of the frame, title cartouches and āyah rosettes.
 */
enum class QuranThemeMode(val backgroundColor: Color, val textColor: Color, val label: String, val ornament: Color) {
    DAY(Color(0xFFF7EFDF), Color(0xFF1E1912), "day_mode", Color(0xFFA9844A)),
    NIGHT(Color(0xFF16130F), Color(0xFFE8E0CF), "night_mode", Color(0xFFB59A64)),
    AMOLED(Color.Black, Color(0xFFCBC6BC), "amoled_black", Color(0xFF8A7650))
}

/**
 * The Uthmani script face used for Quran and adhkar text.
 *
 * Amiri Quran, not KFGQPC Hafs. The KFGQPC face is "all rights reserved" and
 * forbids modification, which cannot be reconciled with this repository's
 * GPL-3.0 licence -- the GPL grants every recipient the right to modify and
 * redistribute what they receive, and a file that forbids exactly that cannot
 * travel inside it. Amiri Quran is SIL OFL 1.1, purpose-built for Quranic
 * typesetting, and carries the same full harakat and Uthmani orthography.
 */
/**
 * The mushaf body face.
 *
 * Scheherazade New (SIL, OFL 1.1), which covers **every one of the 73
 * codepoints** in Emran's Uthmani text. The previous face, Amiri Quran, missed
 * `U+065E` - a mark that appears 1,807 times in the Qur'an - so those glyphs
 * fell back to whatever the system had, changing face mid-word.
 *
 * KFGQPC's own Uthmanic Hafs was the obvious candidate and was rejected on
 * measurement: it covers 1 of those 73 codepoints, because it is drawn against
 * KFGQPC's private encoding rather than Unicode and needs their text data to go
 * with it. Adopting it would mean replacing the entire bundled Qur'an, which
 * would in turn break the romaniser and the tajweed annotator, both of which
 * index into this text.
 *
 * OFL requires the licence to travel with the font - it is in
 * `assets/licenses/` - but requires no visible credit in the app.
 */
val HafsFontFamily = FontFamily(
    Font(resId = R.font.scheherazade_new)
)

/**
 * The basmala at the head of each surah.
 *
 * Amiri Quran, the same face as the ayah text. In a printed Mushaf the basmala
 * is set in the body script rather than a display face, and the previous
 * `bismillah.ttf` was a 3.5 KB single-glyph font: it carried the ligature and
 * almost nothing else, so the fully-vocalised basmala string fell back to the
 * system font mid-line, which is why it looked wrong.
 */
val BismillahFontFamily = FontFamily(
    Font(resId = R.font.scheherazade_new)
)

/**
 * Surah names in the chapter banner.
 *
 * Amiri proper -- a revival of the Bulaq Press Naskh that Mushaf headings have
 * been set in since the nineteenth century. Heavier and more ornate than the
 * body face, which is the relationship a printed Mushaf has between its
 * headings and its ayat.
 */
val SurahNameFontFamily = FontFamily(
    Font(resId = R.font.amiri_bold, FontWeight.Bold),
    Font(resId = R.font.amiri_regular, FontWeight.Normal)
)

// Decorative borders representing premium physical Mushaf page frames
fun Modifier.mushafBorder(color: Color): Modifier = drawBehind {
    val borderWidth = 1.dp.toPx()
    val padding = 12.dp.toPx()
    val doubleLineGap = 4.dp.toPx()
    
    // Draw Outer Rect
    drawRect(
        color = color.copy(alpha = 0.35f),
        topLeft = Offset(padding, padding),
        size = Size(size.width - padding * 2, size.height - padding * 2),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = borderWidth)
    )
    
    // Draw Inner Rect
    val innerPadding = padding + doubleLineGap
    drawRect(
        color = color.copy(alpha = 0.2f),
        topLeft = Offset(innerPadding, innerPadding),
        size = Size(size.width - innerPadding * 2, size.height - innerPadding * 2),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = borderWidth * 0.5f)
    )
    
    // Draw decorative corner blocks
    val cornerSize = 6.dp.toPx()
    // Top-left
    drawRect(
        color = color.copy(alpha = 0.5f),
        topLeft = Offset(padding - 1.dp.toPx(), padding - 1.dp.toPx()),
        size = Size(cornerSize, cornerSize)
    )
    // Top-right
    drawRect(
        color = color.copy(alpha = 0.5f),
        topLeft = Offset(size.width - padding - cornerSize + 1.dp.toPx(), padding - 1.dp.toPx()),
        size = Size(cornerSize, cornerSize)
    )
    // Bottom-left
    drawRect(
        color = color.copy(alpha = 0.5f),
        topLeft = Offset(padding - 1.dp.toPx(), size.height - padding - cornerSize + 1.dp.toPx()),
        size = Size(cornerSize, cornerSize)
    )
    // Bottom-right
    drawRect(
        color = color.copy(alpha = 0.5f),
        topLeft = Offset(size.width - padding - cornerSize + 1.dp.toPx(), size.height - padding - cornerSize + 1.dp.toPx()),
        size = Size(cornerSize, cornerSize)
    )
}

@Composable
fun SurahHeaderBanner(
    name: String,
    fontSizeMultiplier: Float,
    currentTheme: QuranThemeMode
) {
    val animatedTextColor by animateColorAsState(targetValue = currentTheme.textColor, animationSpec = tween(500), label = "text_header")
    val bannerBackground = if (currentTheme == QuranThemeMode.DAY) Color(0xFFEFEAE2) else currentTheme.backgroundColor.copy(alpha = 0.9f)
    val bannerBorder = if (currentTheme == QuranThemeMode.DAY) Color(0xFFC4B49F) else Color(0xFFFFD700).copy(alpha = 0.3f)
    
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .background(bannerBackground, RoundedCornerShape(12.dp))
            .border(2.dp, bannerBorder, RoundedCornerShape(12.dp))
            .padding(4.dp)
            .border(1.dp, bannerBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(vertical = 12.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "سُورَةُ $name",
            fontFamily = SurahNameFontFamily,
            fontSize = 30.sp,
            color = animatedTextColor,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun BismillahText(
    fontSizeMultiplier: Float,
    currentTheme: QuranThemeMode
) {
    val animatedTextColor by animateColorAsState(targetValue = currentTheme.textColor, animationSpec = tween(500), label = "text_bismillah")
    Text(
        text = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ",
        fontFamily = BismillahFontFamily,
        fontSize = 34.sp,
        color = animatedTextColor,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurahSelectorDialog(
    /** The surah being read, or null when choosing one for the first time. */
    currentChapter: QuranChapter?,
    allChapters: List<QuranChapter>,
    onSelect: (QuranChapter) -> Unit,
    onDismiss: () -> Unit,
    currentTheme: QuranThemeMode,
    lang: String
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredChapters = remember(searchQuery, allChapters) {
        if (searchQuery.isBlank()) {
            allChapters
        } else {
            allChapters.filter {
                it.transliteration.contains(searchQuery, ignoreCase = true) ||
                it.name.contains(searchQuery, ignoreCase = true) ||
                it.id.toString() == searchQuery
            }
        }
    }

    EmranAlertDialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .heightIn(max = 600.dp)
            .clip(RoundedCornerShape(24.dp)),
        confirmButton = {},
        dismissButton = {},
        // The page's own paper, so choosing a surah never leaves the muṣḥaf.
        containerColor = androidx.compose.ui.graphics.lerp(currentTheme.backgroundColor, currentTheme.textColor, 0.04f),
        title = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (lang == "ar") "اختر السورة" else "Select Surah",
                    color = currentTheme.textColor,
                    fontSize = 24.sp,
                    fontFamily = SurahNameFontFamily,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = if (lang == "ar") "بحث عن سورة..." else "Search Surah...",
                            color = currentTheme.textColor.copy(alpha = 0.5f)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = currentTheme.textColor.copy(alpha = 0.05f),
                        unfocusedContainerColor = currentTheme.textColor.copy(alpha = 0.05f),
                        focusedTextColor = currentTheme.textColor,
                        unfocusedTextColor = currentTheme.textColor,
                        cursorColor = currentTheme.ornament,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    singleLine = true
                )
            }
        },
        text = {
            // Opens at the surah being read, not at al-Fātiḥah.
            val listState = androidx.compose.foundation.lazy.rememberLazyListState(
                initialFirstVisibleItemIndex = (filteredChapters.indexOfFirst { it.id == currentChapter?.id } - 1).coerceAtLeast(0)
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredChapters) { chapter ->
                    val isSelected = chapter.id == currentChapter?.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) currentTheme.ornament.copy(alpha = 0.14f)
                                else Color.Transparent
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) currentTheme.ornament.copy(alpha = 0.6f) else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelect(chapter) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(
                                        if (isSelected) currentTheme.ornament else currentTheme.textColor.copy(alpha = 0.08f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = chapter.id.toString(),
                                    color = if (isSelected) currentTheme.backgroundColor else currentTheme.textColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chapter.transliteration,
                                    color = currentTheme.textColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = surahMetaLabel(chapter.type, chapter.total_verses, lang),
                                    color = currentTheme.textColor.copy(alpha = 0.55f),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = chapter.name,
                            maxLines = 1,
                            softWrap = false,
                            fontFamily = SurahNameFontFamily,
                            fontSize = 20.sp,
                            modifier = Modifier.padding(start = 8.dp),
                            color = if (isSelected) currentTheme.ornament else currentTheme.textColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    )
}

/** "meccan" / "medinan" come straight from quran.json; show them as proper words. */
internal fun surahMetaLabel(type: String, verses: Int, lang: String): String {
    val place = when (type.lowercase()) {
        "meccan" -> if (lang == "ar") "مكية" else "Meccan"
        "medinan" -> if (lang == "ar") "مدنية" else "Medinan"
        else -> type.replaceFirstChar { it.uppercase() }
    }
    return if (lang == "ar") "$place • $verses آية" else "$place • $verses Verses"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranScreen(
    modifier: Modifier = Modifier,
    viewModel: QuranViewModel = viewModel(),
    onOpenReciters: () -> Unit = {},
    onOpenPlayer: () -> Unit = {},
    onOpenGroupKhatmah: () -> Unit = {},
    onOpenMyKhatmah: () -> Unit = {},
    onOpenSaved: () -> Unit = {},
    /** Opens the video maker, on a given ayah (from its meaning sheet) or on the last choice (nulls). */
    onMakeVideo: (Int?, Int?) -> Unit = { _, _ -> },
) {
    val uiState by viewModel.uiState.collectAsState()
    val isPaginatedMode by viewModel.isPaginatedMode.collectAsState()
    val allChapters by viewModel.allChapters.collectAsState()

    val lang = LocalAppLanguage.current
    // One size: the printed page is set as large as the screen allows, and the old
    // flowing fallback below only appears if the layout file is missing.
    val fontSizeMultiplier = 1f

    // Parse the muṣḥaf text while the reader is still choosing a surah, so the page
    // (and every surah sharing it) is complete on its first frame.
    val mushafContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { MushafSource.load(mushafContext) }
    }
    val surahNames = remember(allChapters) { allChapters.associate { it.id to it.name } }
    // Tajweed colouring is part of how Emran renders the Qur'an, not a
    // preference. A reader learns the rules by seeing them applied, and a
    // switch that turns them off mostly serves people who already know them.
    val tajweedEnabled = true
    var showTajweedLegend by remember { mutableStateOf(false) }

    // Hifz mode: the same page, with everything not yet recited out of
    // focus. It is a way of reading the surah, not a separate screen, so it
    // lives here beside the other reading preferences.
    var hifzMode by remember { mutableStateOf(false) }
    val hifzContext = androidx.compose.ui.platform.LocalContext.current
    val hifzAssessor = remember { RecitationAssessor(hifzContext) }
    val hifz = rememberHifzSession(hifzAssessor)
    // The whole surah, not the current page: Hifz mode runs across all of it,
    // and in paginated reading the page only holds a slice.
    val hifzVerses = remember(uiState) {
        (uiState as? QuranUiState.SuccessVerses)
            ?.let { st -> st.verses.filter { it.chapterId == st.chapter.id } }
            ?: emptyList()
    }

    // Every word of the surah, addressed the way Hifz mode addresses them, so
    // progress counts the surah rather than whatever page happens to be on
    // screen. Word counts come from the same whitespace split the page builder
    // uses, so the two can never disagree about what a word is.
    val hifzWordKeys = remember(hifzVerses) {
        hifzVerses.flatMap { v ->
            v.text.split(Regex("""\s+""")).filter { it.isNotBlank() }
                .mapIndexed { i, _ -> wordKey(v.id, i) }
        }
    }
    val hifzWordTotal = hifzWordKeys.size
    val hifzAyahKeys = remember(hifzWordKeys) { hifzWordKeys.groupBy { it shr 12 } }

    // How much of the surah the transition is currently showing, 0..1.
    //
    // v2.3.20: the words hide the moment recording actually starts (the
    // sweep below), and appear again only as they are recited correctly -
    // that is what Hifz mode is for. v2.3.16 kept them visible because the
    // old hide ran on entry, before the reciter had even started; the hide
    // now waits for real recording, so the page is readable until then.
    val sweep = remember { androidx.compose.animation.core.Animatable(1f) }
    var sweeping by remember { mutableStateOf(false) }
    // Whether the words are hidden for this run. False on entry and while
    // the reciter has not started; true from the moment recording starts
    // until leaving Hifz (or «إظهار الكل», which reveals via the set).
    var hifzHidden by remember { mutableStateOf(false) }

    // v2.3.18: while recording, the Hifz panel («المربع») hides itself so
    // the page is full-screen. It is visible on entry and whenever recording
    // is off; a tap on the page while recording shows it for 2 seconds.
    var hifzPanelVisible by remember { mutableStateOf(true) }
    // Bumped on every page tap that shows the panel, so the 2-second
    // auto-hide timer restarts instead of racing the previous one.
    var hifzPanelTick by remember { mutableStateOf(0) }

    LaunchedEffect(hifzMode, hifzWordTotal) {
        if (hifzWordTotal == 0) return@LaunchedEffect
        if (hifzMode) {
            // Every entry into Hifz is a clean page: words revealed in an earlier
            // run (or by "Reveal all") must not carry over. The page is fully
            // visible on entry; the words hide only once recording starts.
            hifz.restart()
            hifzHidden = false
            sweeping = false
            sweep.snapTo(1f)
        } else {
            // Leaving Hifz: fill the page back in - but only if the words were
            // actually hidden. When the reciter never started, the page is
            // already fully visible and a fill-in would flash it away and
            // back for nothing.
            if (hifzHidden) {
                sweeping = true
                sweep.snapTo(0f)
                sweep.animateTo(1f, androidx.compose.animation.core.tween(HIFZ_SWEEP_MS))
                sweeping = false
            } else {
                sweep.snapTo(1f)
                sweeping = false
            }
            hifzHidden = false
        }
    }

    // v2.3.20: hide the words the moment recording actually starts.
    // The gate is the model being loaded (preparing == false): tapping
    // «ابدأ التلاوة» sets recording = true while the engine still loads,
    // and the page must stay readable until then. If the load fails,
    // recording drops back to false and the page never hides. Stopping
    // («إيقاف») leaves the words hidden - «إظهار الكل» brings them back.
    // This reverses v2.3.16 (words never hid), at Ahmed's order 2026-11-28:
    // Hifz hides the ayat until they are recited.
    LaunchedEffect(hifzMode, hifz.recording, hifz.preparing) {
        if (hifzMode && hifz.recording && !hifz.preparing && !hifzHidden) {
            hifzHidden = true
            sweeping = true
            sweep.animateTo(0f, androidx.compose.animation.core.tween(HIFZ_SWEEP_MS))
            sweeping = false
        }
    }

    // v2.3.18: hide the panel the moment recording starts, and bring it
    // back the moment recording stops — never as a result of starting.
    LaunchedEffect(hifzMode, hifz.recording) {
        if (hifzMode && hifz.recording) hifzPanelVisible = false
        else if (hifzMode) hifzPanelVisible = true
    }

    // v2.3.18: while recording, the panel auto-hides 2 seconds after each
    // page tap that showed it. The effect restarts on every tick, so each
    // tap gets a fresh 2 seconds; it never runs when recording is off.
    LaunchedEffect(hifzMode, hifz.recording, hifzPanelVisible, hifzPanelTick) {
        if (hifzMode && hifz.recording && hifzPanelVisible) {
            delay(2000)
            hifzPanelVisible = false
        }
    }

    // Show the panel (and restart its 2-second timer) on a page tap while
    // recording. Shared by the page-tap handler and the ayah tap below.
    val showHifzPanel: () -> Unit = { hifzPanelVisible = true; hifzPanelTick++ }

    // What the page shows right now. Before recording starts the whole page
    // is visible; once the words are hidden, only what has been recited
    // (plus what the sweep is still showing mid-transition) is on the page.
    val hifzShown = remember(hifz.revealed, hifz.unsure, sweep.value, sweeping, hifzWordKeys, hifzHidden) {
        val recited = hifz.revealed + hifz.unsure
        if (!hifzHidden) {
            hifzWordKeys.toSet()
        } else if (!sweeping) {
            recited
        } else {
            // Always the first n words. Direction lives in the animation, not
            // here: running n down empties from the end and leaves the opening
            // for last, running it up fills forward from the opening. One rule
            // serves both sweeps, which is why there is no branch.
            val n = (hifzWordKeys.size * sweep.value).toInt().coerceIn(0, hifzWordKeys.size)
            recited + hifzWordKeys.take(n)
        }
    }

    // Where the reciter is: the last word of the current ayah confirmed so
    // far. The highlight has to sit on a word that is actually showing:
    // the first unspoken word is hidden in Hifz, so a band on it would
    // draw over an empty space and the eye would see nothing. The last
    // confirmed word is on the page, and it steps forward word by word as
    // the reciter is recognised - the highlight follows the reading in
    // real time, with no extra delay beyond the reveal itself.
    val hifzCurrent = remember(hifz.revealed, hifz.ayahNumber, hifzWordKeys, hifz.recording) {
        if (!hifz.recording) null
        else hifzWordKeys.lastOrNull {
            (it shr 12) == hifz.ayahNumber && it in hifz.revealed
        }
    }

    // Feed assessment results into the session. Keyed on the recorder alone so
    // the collector is not torn down and restarted every time a word resolves.
    LaunchedEffect(hifz.recorder, hifzVerses) {
        hifz.recorder.results.collect { r ->
            hifz.onResult(r, hifzVerses.map { it.text }, hifzVerses.map { it.id })
        }
    }

    // Drive the reveal fade. A word arrives at full opacity in the mask layer
    // and is stepped down to nothing, so it resolves into focus rather than
    // appearing. The loop only runs while something is actually fading.
    LaunchedEffect(hifz.fading.isEmpty()) {
        while (hifz.fading.isNotEmpty()) {
            withFrameNanos { }
            hifz.tickFade(FADE_STEP)
        }
    }

    // Leaving the surah must not leave the microphone running.
    DisposableEffect(Unit) {
        onDispose {
            hifz.recorder.stop()
        }
    }
    var currentTheme by remember { mutableStateOf(QuranThemeMode.DAY) }
    var hifzNeedsMic by remember { mutableStateOf(false) }
    // Hifz needs its model: the first time, a popup offers the one-time download and Hifz opens only once it is there.
    var hifzGate by remember { mutableStateOf(false) }
    if (hifzGate) {
        val hifzAr = lang == "ar"
        PackDownloadDialog(
            packId = "hifz", ar = hifzAr,
            why = if (hifzAr) "يحتاج وضع الحفظ إلى نموذج صغير يصحّح تلاوتك كلمة بكلمة على هاتفك، دون إرسال صوتك لأحد."
            else "Hifz mode needs a small model that checks your recitation word by word on your phone, without sending your voice to anyone.",
            onReady = { hifzGate = false; hifzMode = true },
            onDismiss = { hifzGate = false },
        )
    }
    val hifzScope = rememberCoroutineScope()
    // v2.3.20: set when the reciter finishes a surah; the next surah is
    // then opened and listening restarts there on its own, so recitation
    // across a surah boundary never stalls on a dead microphone.
    var hifzAutoNext by remember { mutableStateOf(false) }
    // v2.3.20: the surah follows the reciter. When the session runs past
    // the last ayah of this surah while recording, open the next surah at
    // its first ayah. Never in a juz (a juz ends mid-surah by design), and
    // never past 114. The entry effect below clears the finished flag when
    // the new surah's session restarts.
    LaunchedEffect(hifz.surahFinished) {
        if (!hifzMode || !hifz.surahFinished) return@LaunchedEffect
        val current = (uiState as? QuranUiState.SuccessVerses)?.takeIf { it.juz == null }?.chapter
            ?: return@LaunchedEffect
        val next = allChapters.firstOrNull { it.id == current.id + 1 } ?: return@LaunchedEffect
        hifzAutoNext = true
        viewModel.loadSurah(next, 1)
    }
    // v2.3.20: once the next surah's verses have loaded, start listening
    // in it at once - the reciter never presses «ابدأ التلاوة» again at a
    // boundary. The `ayah == 0` guard is the proof the entry effect has
    // already restarted the session for the new surah (the old surah's
    // session always ends on a later ayah); without it, this effect could
    // fire on the new verses while the old session was still being reset
    // and the reset would then stop the microphone it just started.
    LaunchedEffect(hifzAutoNext, hifzVerses, hifz.ayah) {
        if (!hifzAutoNext || !hifzMode) return@LaunchedEffect
        if (hifzVerses.isEmpty() || hifz.recording || hifz.preparing || hifz.ayah != 0) return@LaunchedEffect
        hifzAutoNext = false
        hifz.toggle(hifzScope, hifzVerses.map { it.text }, hifzVerses.map { it.id }) { }
    }
    // Whether the red mistake tint is showing in Hifz mode; reset on every entry.
    var showHifzMistakes by remember { mutableStateOf(false) }
    // Fast first listen: once the Hifz pack is installed and Hifz mode is open,
    // warm the engine up in the background (it reads ~31 MB, never on the UI
    // thread), so the first "ابدأ التلاوة" starts instantly instead of showing
    // "جارٍ التحضير…". The pack-install dialog's onReady enters Hifz mode, so
    // installing the pack warms the engine up too. The engine is never loaded
    // while the pack is not installed, and it stays loaded while Hifz is open.
    val hifzPackChanges by io.github.sammynashed.emran.data.packs.Packs.changes.collectAsState()
    val hifzInstalled = remember(hifzPackChanges) {
        io.github.sammynashed.emran.data.packs.Packs.isInstalled(hifzContext, "hifz")
    }
    LaunchedEffect(hifzMode, hifzInstalled) {
        if (!hifzMode) return@LaunchedEffect
        showHifzMistakes = false
        if (hifzInstalled && !hifzAssessor.isLoaded) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { hifzAssessor.load() }
            }
        }
    }
    val askHifzMic = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hifzNeedsMic = !granted
        // Granted from the "Start reciting" button: start right away, so nobody has to press it twice.
        if (granted && !hifz.recording) {
            hifz.toggle(hifzScope, hifzVerses.map { it.text }, hifzVerses.map { it.id }) { }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        when (val state = uiState) {
            is QuranUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = io.github.sammynashed.emran.ui.design.LocalSky.current.ink)
                }
            }
            is QuranUiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Localizations.string("quran_err_fmt", lang, "Error: %s").format(state.message), color = Color.Red)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { viewModel.loadChapters() }) {
                            Text(Localizations.string("quran_retry", lang, "Retry"))
                        }
                    }
                }
            }
            is QuranUiState.SuccessChapters -> {
                // The Qur'an tab: one page (QuranHome.kt); how to read is chosen inside the reader.
                val bookmarkedChapterId by viewModel.bookmarkedChapterId.collectAsState()
                val khatmah by viewModel.khatmah.collectAsState()
                LaunchedEffect(Unit) { viewModel.refreshKhatmah() }
                QuranHomePage(
                    lang = lang,
                    chapters = state.chapters,
                    resumeChapter = state.chapters.find { it.id == bookmarkedChapterId },
                    khatmah = khatmah,
                    onOpenPlayer = onOpenPlayer,
                    onOpenSaved = onOpenSaved,
                    onOpenReciters = onOpenReciters,
                    onOpenGroupKhatmah = onOpenGroupKhatmah,
                    juzRead = viewModel.juzRead.collectAsState().value,
                    onOpenMyKhatmah = onOpenMyKhatmah,
                    onMakeVideo = { onMakeVideo(null, null) },
                    onOpen = { chapter, ayah ->
                        hifzMode = false
                        viewModel.loadSurah(chapter, ayah)
                    },
                )
            }
            is QuranUiState.SuccessVerses -> {
                BackHandler {
                    viewModel.loadChapters()
                }
                
                val animatedBackgroundColor by animateColorAsState(
                    targetValue = currentTheme.backgroundColor,
                    animationSpec = tween(500), label = "bg"
                )
                val animatedTextColor by animateColorAsState(
                    targetValue = currentTheme.textColor,
                    animationSpec = tween(500), label = "text"
                )

                val dockVisible = io.github.sammynashed.emran.LocalDockVisible.current
                
                LaunchedEffect(Unit) {
                    dockVisible.value = false
                }
                
                DisposableEffect(Unit) {
                    onDispose { dockVisible.value = true }
                }

                // The bars are always there; the bottom bar's Listen / Display open one panel at a time.
                var openPanel by remember { mutableStateOf<ReaderPanel?>(null) }
                // Sideways the page owns the whole screen, like the printed mushaf: bars and status bar are hidden
                // until a tap on the page brings them back.
                val sideways = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                var chromeOn by remember { mutableStateOf(false) }
                BackHandler(enabled = openPanel != null) { openPanel = null }
                var showSurahSelector by remember { mutableStateOf(false) }
                val recitationContext = androidx.compose.ui.platform.LocalContext.current

                // The ayah whose meaning is open (tapped on the page), and the reader's own bookmarks.
                var selectedAyah by remember(state.chapter.id) { mutableStateOf<Pair<Int, Int>?>(null) }
                // The floating menu for a tapped ayah (tafsir / copy / share /
                // share as a picture); tafsir no longer opens straight from the tap.
                var ayahMenu by remember(state.chapter.id) { mutableStateOf<Pair<Int, Int>?>(null) }
                // A search hit in this surah: the pager turns to its page.
                // The Int is a nonce, so the same ayah twice still re-triggers.
                var searchJump by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
                // The single word tapped in word-by-word mode (surah, ayah, word index).
                var selectedWord by remember(state.chapter.id) { mutableStateOf<Triple<Int, Int, Int>?>(null) }
                // True when the tapped word's own audio could not be fetched
                // (offline) and the whole ayah is being read instead; the
                // word sheet says so in one line. Reset on every tap.
                var wordAudioFallback by remember(state.chapter.id) { mutableStateOf(false) }
                // What a tap on the page does (whole ayah vs word by word, and
                // whether the tap reads the ayah aloud); persisted in SharedPreferences.
                var tapMode by remember { mutableStateOf(MushafTapPrefs.mode(recitationContext)) }
                var tapReadsAyah by remember { mutableStateOf(MushafTapPrefs.readsAyah(recitationContext)) }
                var wordByWord by remember { mutableStateOf(MushafTapPrefs.wordByWordEnabled(recitationContext)) }
                // The ayah the reciter is on: marked on the page, and the page follows it.
                val audioNow by io.github.sammynashed.emran.data.audio.QuranAudio.state.collectAsState()
                // Only when the recitation is of the surah you opened: opening another surah while one
                // plays must not pull you to the reciting one.
                val playingAyah = audioNow?.takeIf { it.ayah > 0 && it.surah == state.chapter.id }?.let { it.surah to it.ayah }
                // Hifz listens through the microphone; it must not hear the reciter.
                LaunchedEffect(hifzMode) {
                    if (hifzMode) {
                        io.github.sammynashed.emran.data.audio.QuranAudio.stop()
                        io.github.sammynashed.emran.data.audio.WordAudio.stop()
                    }
                }
                val allBookmarks by io.github.sammynashed.emran.data.hadith.HadithBookmarks.all.collectAsState()
                LaunchedEffect(Unit) { io.github.sammynashed.emran.data.hadith.HadithBookmarks.ensureLoaded(recitationContext) }
                val ayahBookmarks = remember(allBookmarks) {
                    allBookmarks.filterIsInstance<io.github.sammynashed.emran.data.hadith.Bookmark.AyahRef>()
                }
                // The verses of the page on screen, for the bookmark in the top bar.
                var visibleVerses by remember(state.chapter.id) { mutableStateOf<List<QuranVerse>>(emptyList()) }
                var bookmarkNotice by remember { mutableStateOf<String?>(null) }
                // The top-bar bookmark asks which ayah of this surah you stopped at.
                var askBookmark by remember(state.chapter.id) { mutableStateOf(false) }
                val isContinuousReading by viewModel.isContinuousMode.collectAsState()
                LaunchedEffect(bookmarkNotice) { if (bookmarkNotice != null) { delay(2800); bookmarkNotice = null } }
                // Tilawah: any ayah. Hifz: only an ayah already recited in full (or revealed),
                // so its meaning never gives away words still hidden.
                // One "I stopped here" per surah: marking a new ayah moves the surah's old mark;
                // marking the same ayah again removes it.
                fun markAyah(s: Int, a: Int) {
                    val ctx = recitationContext
                    val had = ayahBookmarks.any { it.surah == s && it.ayah == a }
                    val older = ayahBookmarks.filter { it.surah == s && it.ayah != a }
                    if (!had) older.forEach { io.github.sammynashed.emran.data.hadith.HadithBookmarks.remove(ctx, it) }
                    io.github.sammynashed.emran.data.hadith.HadithBookmarks.toggleAyah(ctx, s, a)
                    val ch = allChapters.firstOrNull { it.id == s }
                    bookmarkNotice = when {
                        had && lang == "ar" -> "أُزيلت العلامة"
                        had -> "Bookmark removed"
                        older.isNotEmpty() && lang == "ar" -> "نُقلت العلامة إلى الآية $a"
                        older.isNotEmpty() -> "Bookmark moved to ayah $a"
                        lang == "ar" -> "حُفظت العلامة: سورة ${ch?.name ?: state.chapter.name}، الآية $a"
                        else -> "Bookmarked ${ch?.transliteration ?: ""} $s:$a"
                    }
                }
                // Play one ayah aloud with the chosen reciter, from the tapped
                // ayah (the existing Listen path: the queue then continues to
                // the following ayat, as it does from the Listen panel). Only
                // when that surah is downloaded for this reciter; otherwise the
                // tap stays silent and the sheet still opens. A word sounding
                // on its own is stopped first, so the two never overlap.
                fun playTappedAyah(s: Int, a: Int) {
                    val ctx = recitationContext
                    io.github.sammynashed.emran.data.audio.WordAudio.stop()
                    val reciter = io.github.sammynashed.emran.data.audio.Reciters.chosen(ctx)
                    if (!reciter.has(s)) return
                    if (!io.github.sammynashed.emran.data.audio.AudioStore.isInstalled(ctx, reciter.id, s)) return
                    val name = allChapters.firstOrNull { it.id == s }?.name ?: state.chapter.name
                    hifzScope.launch {
                        runCatching {
                            io.github.sammynashed.emran.data.audio.QuranAudio.play(ctx, reciter, s, name, a)
                        }
                    }
                }
                // A search hit: another surah loads through the ViewModel
                // (its jump + focus handling); this surah turns its own pager.
                fun jumpToSearchHit(s: Int, a: Int) {
                    if (s != state.chapter.id) { viewModel.openAyah(s, a); return }
                    if (isPaginatedMode) searchJump = Triple(s, a, System.nanoTime().toInt())
                    else viewModel.openAyah(s, a)
                }
                val onAyahTap: (Int, Int) -> Boolean = { s, a ->
                    // v2.3.18: a tap on a word while recording also shows the
                    // Hifz panel for 2 seconds (the tap's own action below
                    // is untouched — this only adds the panel).
                    if (hifzMode && hifz.recording) showHifzPanel()
                    val allowed = when {
                        !hifzMode && !sweeping -> true
                        sweeping -> false
                        s != state.chapter.id -> true
                        else -> {
                            val shown = hifz.revealed + hifz.unsure
                            hifzAyahKeys[a]?.all { it in shown } == true
                        }
                    }
                    if (allowed) {
                        // A tap opens the floating menu, not the tafsir
                        // directly; تفسير is one of its choices.
                        ayahMenu = s to a
                        openPanel = null
                        // Hifz must not hear the reciter, so no audio while it runs.
                        if (!hifzMode && tapReadsAyah) playTappedAyah(s, a)
                    }
                    allowed
                }
                // Word-by-word mode: a tap on one word selects just that word.
                // Returning false falls through to the ayah tap (whole-ayah mode,
                // Hifz mode, or a rosette tap). The word itself is read aloud
                // in the fixed word-by-word voice (its own MP3, downloaded on
                // demand); only when that cannot be fetched — the ayah has no
                // mapping for the word, or the phone is offline and the word
                // is not cached yet — does the tap read the whole ayah instead.
                val onWordTap: (Int, Int, Int) -> Boolean = { s, a, w ->
                    if (hifzMode || !wordByWord || tapMode != MushafTapPrefs.TapMode.WORD) false
                    else {
                        selectedWord = Triple(s, a, w)
                        openPanel = null
                        wordAudioFallback = false
                        if (tapReadsAyah) {
                            hifzScope.launch {
                                val res = io.github.sammynashed.emran.data.audio.WordAudio.playWord(recitationContext, s, a, w)
                                if (res == io.github.sammynashed.emran.data.audio.WordAudio.Result.FALLBACK_AYAH) {
                                    wordAudioFallback = true
                                    playTappedAyah(s, a)
                                }
                            }
                        }
                        true
                    }
                }

                // Auto Scroll engine state (Scroll View only)
                var isAutoScrolling by remember { mutableStateOf(false) }
                var autoScrollSpeed by remember { mutableStateOf(3) } // Speeds from 1 (slow) to 10 (very fast)

                val showChrome = !sideways || chromeOn || openPanel != null || hifzMode || playingAyah != null
                val hostActivity = androidx.compose.ui.platform.LocalContext.current.let { c ->
                    var x = c
                    while (x is android.content.ContextWrapper && x !is android.app.Activity) x = x.baseContext
                    x as? android.app.Activity
                }
                DisposableEffect(showChrome, hostActivity) {
                    val w = hostActivity?.window
                    val c = w?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
                    if (c != null && !showChrome) {
                        c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        c.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                    }
                    onDispose { c?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
                }

                val arabicDigits = remember { listOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩') }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(
                                color = animatedBackgroundColor,
                                topLeft = Offset(0f, -300f),
                                size = Size(size.width, size.height + 600f)
                            )
                        }
                ) {
                    // The page owns the whole screen; the bars float over it, so showing or
                    // hiding them never re-lays-out the page underneath.
                    Column(modifier = Modifier.fillMaxSize()) {
                        // TOP BAR: always there.
                        if (showChrome) Box(Modifier.zIndex(1f)) {
                            TopAppBar(
                                title = {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showSurahSelector = true }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = state.chapter.name,
                                            color = animatedTextColor,
                                            fontFamily = SurahNameFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 22.sp
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "Select Surah",
                                            tint = animatedTextColor,
                                            modifier = Modifier.padding(start = 4.dp)
                                        )
                                    }
                                },
                                navigationIcon = {
                                    IconButton(onClick = { viewModel.loadChapters() }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = animatedTextColor)
                                    }
                                },
                                actions = {
                                    // "I stopped here": the bookmark asks for the ayah number in this surah.
                                    // (Tapping an ayah on its own only opens its meaning.)
                                    val pageMarks = ayahBookmarks.filter { b -> visibleVerses.any { it.chapterId == b.surah && it.id == b.ayah } }
                                    IconButton(onClick = {
                                        askBookmark = true
                                        openPanel = null
                                    }) {
                                        Icon(
                                            imageVector = if (pageMarks.isNotEmpty()) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                            contentDescription = if (lang == "ar") "علامة" else "Bookmark",
                                            tint = if (pageMarks.isNotEmpty()) currentTheme.ornament else animatedTextColor,
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(containerColor = animatedBackgroundColor),
                                // The reader already sits below the status bar; a second inset left an empty band.
                                windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                                // Opaque, with a hairline in the page's ornament colour: the page
                                // never ghosts through the bar.
                                modifier = Modifier.drawBehind {
                                    drawLine(
                                        currentTheme.ornament.copy(alpha = 0.45f),
                                        start = Offset(0f, size.height - 0.5.dp.toPx()),
                                        end = Offset(size.width, size.height - 0.5.dp.toPx()),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                },
                            )
                        }

                        // Search above the page: an ayah (words, or 2:255) or a
                        // surah (name or number); a tap turns to its page.
                        if (showChrome) {
                            MushafSearchBar(
                                lang = lang,
                                chapters = allChapters,
                                ink = animatedTextColor,
                                onJump = { s, a -> jumpToSearchHit(s, a) },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }

                        // PAGE BOUNDARIES BORDER FOR AUTHENTIC PHYSICAL MUSHAF FEEL
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .then(
                                    // The printed page draws its own frame.
                                    if (isPaginatedMode || mushafLayoutAvailable()) Modifier else Modifier.mushafBorder(
                                        color = when (currentTheme) {
                                            QuranThemeMode.DAY -> Color(0xFFC4B49F)
                                            QuranThemeMode.NIGHT -> Color(0xFFFFD700)
                                            QuranThemeMode.AMOLED -> Color(0xFF333333)
                                        }
                                    )
                                )
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        // A tap on the page only closes an open panel; it never hides the bars.
                                        // v2.3.18: while recording in Hifz, it also shows the
                                        // control panel for 2 seconds (it hides itself again).
                                        onTap = {
                                            openPanel = null
                                            if (sideways) chromeOn = !chromeOn
                                            if (hifzMode && hifz.recording) showHifzPanel()
                                        }
                                    )
                                }
                        ) {
                            val sortedPageKeys = remember(state.verses) {
                                state.verses.groupBy { it.page }.keys.sorted()
                            }

                            val pages = remember(state.verses, sortedPageKeys) {
                                if (sortedPageKeys.isEmpty()) {
                                    listOf(emptyList<QuranVerse>())
                                } else {
                                    val groupedByPage = state.verses.groupBy { it.page }
                                    sortedPageKeys.map { pageNum ->
                                        groupedByPage[pageNum] ?: emptyList()
                                    }
                                }
                            }

                            val continuousPref by viewModel.isContinuousMode.collectAsState()
                            // A juz spans surahs, so it reads like continuous mode (clipped to the juz by the view model).
                            val isContinuous = continuousPref || state.juz != null
                            val focusAyah by viewModel.focusAyah.collectAsState()

                            val targetPageNum = remember(state.chapter.id, state.verses) {
                                state.verses.firstOrNull { it.chapterId == state.chapter.id }?.page
                            }
                            val targetPageIndex = remember(targetPageNum, sortedPageKeys) {
                                targetPageNum?.let { sortedPageKeys.indexOf(it) } ?: -1
                            }

                            if (isPaginatedMode) {
                                val pagerState = rememberPagerState(pageCount = { pages.size })
                                
                                val bookmarkedChapterId by viewModel.bookmarkedChapterId.collectAsState()
                                val bookmarkedScrollPos by viewModel.bookmarkedScrollPos.collectAsState()
                                
                                LaunchedEffect(state.chapter.id) {
                                    val jump = viewModel.jumpToAyah.value
                                    val jumpIndex = if (jump == null) -1 else pages.indexOfFirst { pg -> pg.any { it.id == jump && (it.chapterId == state.chapter.id) } }
                                    if (jumpIndex >= 0) {
                                        pagerState.scrollToPage(jumpIndex)
                                        viewModel.consumeJump()
                                    } else if (isContinuous) {
                                        if (targetPageIndex != -1) {
                                            pagerState.scrollToPage(targetPageIndex)
                                        }
                                    } else {
                                        if (state.chapter.id == bookmarkedChapterId && bookmarkedScrollPos > 0 && bookmarkedScrollPos < pages.size) {
                                            pagerState.scrollToPage(bookmarkedScrollPos)
                                        }
                                    }
                                }

                                // The searched ayah stays marked until the reader turns to another page.
                                val focusIndex = remember(focusAyah, pages) {
                                    focusAyah?.let { (s, a) -> pages.indexOfFirst { pg -> pg.any { it.chapterId == s && it.id == a } } } ?: -1
                                }
                                var focusSeen by remember(focusAyah) { mutableStateOf(false) }
                                LaunchedEffect(pagerState.currentPage, focusIndex) {
                                    if (focusIndex < 0) return@LaunchedEffect
                                    if (pagerState.currentPage == focusIndex) focusSeen = true
                                    else if (focusSeen) viewModel.clearFocus()
                                }

                                DisposableEffect(Unit) {
                                    onDispose {
                                        val currentPage = pagerState.currentPage
                                        val versesOnCurrentPage = pages.getOrNull(currentPage) ?: emptyList()
                                        val activeChapterId = versesOnCurrentPage.firstOrNull()?.chapterId ?: state.chapter.id
                                        if (currentPage > 0) {
                                            viewModel.saveBookmark(activeChapterId, currentPage)
                                        }
                                    }
                                }

                                LaunchedEffect(pagerState.currentPage, pages) {
                                    visibleVerses = pages.getOrNull(pagerState.currentPage).orEmpty()
                                }

                                // A search hit in this surah: turn to its page.
                                LaunchedEffect(searchJump) {
                                    val jump = searchJump ?: return@LaunchedEffect
                                    val s = jump.first
                                    val a = jump.second
                                    val printed = io.github.sammynashed.emran.tajweed.MushafLayout.pageOf(recitationContext, s, a)
                                    val i = printed?.let { sortedPageKeys.indexOf(it) }?.takeIf { it >= 0 }
                                        ?: pages.indexOfFirst { pg -> pg.any { it.chapterId == s && it.id == a } }
                                    if (i >= 0 && i != pagerState.currentPage) pagerState.animateScrollToPage(i)
                                    searchJump = null
                                }

                                // Word-by-word audio for this page, fetched on
                                // first use and cached in the app's files, so
                                // it then plays offline. Only while the
                                // feature is on and taps read aloud.
                                LaunchedEffect(pagerState.currentPage, wordByWord, tapReadsAyah) {
                                    if (!wordByWord || !tapReadsAyah) return@LaunchedEffect
                                    val pageNum = sortedPageKeys.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
                                    hifzScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        runCatching { io.github.sammynashed.emran.data.audio.WordAudio.prefetchPage(recitationContext, pageNum) }
                                    }
                                }
                                LaunchedEffect(playingAyah, pages) {
                                    val (s, a) = playingAyah ?: return@LaunchedEffect
                                    // The page the ayah is printed on (not the verse list's guess).
                                    val printed = io.github.sammynashed.emran.tajweed.MushafLayout.pageOf(recitationContext, s, a)
                                    val i = printed?.let { sortedPageKeys.indexOf(it) }?.takeIf { it >= 0 }
                                        ?: pages.indexOfFirst { pg -> pg.any { it.chapterId == s && it.id == a } }
                                    if (i >= 0 && i != pagerState.currentPage) pagerState.animateScrollToPage(i)
                                }

                                // v2.3.20: the page follows the reciter - when the
                                // ayah being recited is printed on another page,
                                // turn to it automatically. Every printed page
                                // ends on a complete ayah, so an ayah never
                                // straddles two pages and its first-word page
                                // (the same lookup the player above uses) is
                                // the right one.
                                LaunchedEffect(hifz.ayahNumber, hifz.recording) {
                                    if (!hifzMode || !hifz.recording) return@LaunchedEffect
                                    val printed = io.github.sammynashed.emran.tajweed.MushafLayout.pageOf(recitationContext, state.chapter.id, hifz.ayahNumber)
                                    val i = printed?.let { sortedPageKeys.indexOf(it) }?.takeIf { it >= 0 }
                                        ?: pages.indexOfFirst { pg -> pg.any { it.chapterId == state.chapter.id && it.id == hifz.ayahNumber } }
                                    if (i >= 0 && i != pagerState.currentPage) pagerState.animateScrollToPage(i)
                                }

                                // A surah counts as read once its last page has been
                                // reached, which is the only point where "finished it"
                                // is actually true. Recorded live rather than on exit,
                                // so the widget moves while reading.
                                LaunchedEffect(pagerState.currentPage, pages.size) {
                                    // A juz ends mid-surah: its last page is not the end of any surah.
                                    if (state.juz == null && pages.isNotEmpty() && pagerState.currentPage == pages.lastIndex) {
                                        val versesOnPage = pages.getOrNull(pagerState.currentPage) ?: emptyList()
                                        val chapterId = versesOnPage.firstOrNull()?.chapterId ?: state.chapter.id
                                        viewModel.recordSurahCompleted(chapterId)
                                    }
                                }

                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        HorizontalPager(
                                            state = pagerState,
                                            modifier = Modifier.fillMaxSize()
                                        ) { pageIndex ->
                                            val pageScrollState = rememberScrollState()
                                            val versesInPage = pages[pageIndex]
                                            val actualPageNum = sortedPageKeys.getOrNull(pageIndex) ?: 1

                                            // The printed page: fifteen justified lines on the
                                            // Madinah layout. Flowing text below is only the
                                            // fallback for a missing layout file.
                                            if (mushafLayoutAvailable()) {
                                                MushafPageView(
                                                    pageNumber = actualPageNum,
                                                    loadedVerses = versesInPage,
                                                    theme = currentTheme,
                                                    tajweed = tajweedEnabled,
                                                    hifzSurah = if (hifzMode || sweeping) state.chapter.id else null,
                                                    revealed = hifzShown,
                                                    fading = hifz.fading,
                                                    current = hifzCurrent,
                                                    highlight = currentTheme.ornament.copy(alpha = 0.28f),
                                                    arabicDigits = arabicDigits,
                                                    surahNames = surahNames + (state.chapter.id to state.chapter.name),
                                                    onlySurah = if (isContinuous) null else state.chapter.id,
                                                    focusAyah = playingAyah ?: selectedAyah ?: ayahMenu ?: focusAyah,
                                                    onAyahTap = onAyahTap,
                                                    onWordTap = onWordTap,
                                                    wrongAyahs = hifz.wrongAyahs,
                                                    showMistakes = showHifzMistakes,
                                                )
                                                return@HorizontalPager
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .verticalScroll(pageScrollState)
                                                    .padding(horizontal = 28.dp, vertical = 24.dp)
                                            ) {
                                                // The printed layout when it is
                                                // available: fifteen lines, each
                                                // ayah beginning where the muṣḥaf
                                                // begins it. Falls back to flowing
                                                // text if the asset is missing, so
                                                // a broken layout file costs the
                                                // geometry and not the Qur'an.
                                                if (mushafLayoutAvailable()) {
                                                    MushafPageLines(
                                                        pageNumber = actualPageNum,
                                                        verses = versesInPage,
                                                        fontSizeMultiplier = fontSizeMultiplier,
                                                        textColor = animatedTextColor,
                                                        darkTheme = currentTheme != QuranThemeMode.DAY,
                                                        tajweed = tajweedEnabled,
                                                        hifz = hifzMode || sweeping,
                                                        revealed = hifzShown,
                                                        fading = hifz.fading,
                                                        current = hifzCurrent,
                                                        highlight = currentTheme.ornament.copy(alpha = 0.18f),
                                                        arabicDigits = arabicDigits,
                                                        currentTheme = currentTheme,
                                                    )
                                                    return@Column
                                                }

                                                // Group verses by chapter to handle transitions/headers beautifully
                                                val chaptersOnPage = remember(versesInPage) {
                                                    versesInPage.groupBy { it.chapterId }
                                                }

                                                chaptersOnPage.forEach { (chapterId, verses) ->
                                                    val firstVerse = verses.first()
                                                    val chapterName = firstVerse.chapterName

                                                    if (firstVerse.id == 1) {
                                                        SurahHeaderBanner(name = chapterName, fontSizeMultiplier = fontSizeMultiplier, currentTheme = currentTheme)
                                                        Spacer(modifier = Modifier.height(16.dp))

                                                        if (chapterId != 1 && chapterId != 9) {
                                                            BismillahText(fontSizeMultiplier = fontSizeMultiplier, currentTheme = currentTheme)
                                                            Spacer(modifier = Modifier.height(16.dp))
                                                        }
                                                    }

                                                    val chapterText = remember(verses, tajweedEnabled, currentTheme) {
                                                        verses.map { verse ->
                                                            val arabicNumber = verse.id.toString().map { c ->
                                                                if (c.isDigit()) arabicDigits[c.digitToInt()] else c
                                                            }.joinToString("")

                                                            var cleanVerseText = verse.text.replace(Regex("[\\{\\}\\(\\)\\[\\]﴿﴾۝۞۩\\u06DD\\u06DE\\uFD3E\\uFD3F]"), "")
                                                            cleanVerseText = cleanVerseText.replace(Regex("[\\s\\d٠-٩\\u200E\\u200F\\u200C]+$"), "").trim()
                                                            Triple(verse.id, cleanVerseText, " \uFD3F$arabicNumber\uFD3E")
                                                        }.let { pieces ->
                                                            tajweedPage(
                                                                verses = pieces,
                                                                separator = "  ",
                                                                darkTheme = currentTheme != QuranThemeMode.DAY,
                                                                enabled = tajweedEnabled,
                                                            )
                                                        }
                                                    }

                                                    MushafText(
                                                        page = chapterText,
                                                        fontFamily = HafsFontFamily,
                                                        fontSize = (32 * fontSizeMultiplier).sp,
                                                        lineHeight = (32 * fontSizeMultiplier * 1.6f).sp,
                                                        color = animatedTextColor,
                                                        hifz = hifzMode || sweeping,
                                                        revealed = hifzShown,
                                                        fading = hifz.fading,
                                                        current = hifzCurrent,
                                                        highlight = currentTheme.ornament.copy(alpha = 0.18f),
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                    Spacer(modifier = Modifier.height(16.dp))
                                                }

                                                Spacer(modifier = Modifier.height(32.dp))

                                                val pageLabel = if (lang == "ar") "صَفْحَة $actualPageNum" else "Page $actualPageNum"
                                                Text(
                                                    text = pageLabel,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = animatedTextColor.copy(alpha = 0.5f),
                                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                                )
                                                Spacer(modifier = Modifier.height(120.dp))
                                            }
                                        }

                                    }
                                }
                            } else {
                                val lazyListState = rememberLazyListState()
                                val bookmarkedChapterId by viewModel.bookmarkedChapterId.collectAsState()
                                val bookmarkedScrollPos by viewModel.bookmarkedScrollPos.collectAsState()

                                val scrollPages = remember(state.verses, sortedPageKeys) {
                                    if (sortedPageKeys.isEmpty()) {
                                        listOf(emptyList<QuranVerse>())
                                    } else {
                                        val groupedByPage = state.verses.groupBy { it.page }
                                        sortedPageKeys.map { pageNum ->
                                            groupedByPage[pageNum] ?: emptyList()
                                        }
                                    }
                                }

                                val focusIndexScroll = remember(focusAyah, scrollPages) {
                                    focusAyah?.let { (s, a) -> scrollPages.indexOfFirst { pg -> pg.any { it.chapterId == s && it.id == a } } } ?: -1
                                }
                                var focusSeenScroll by remember(focusAyah) { mutableStateOf(false) }
                                LaunchedEffect(playingAyah, scrollPages) {
                                    val (s, a) = playingAyah ?: return@LaunchedEffect
                                    val printed = io.github.sammynashed.emran.tajweed.MushafLayout.pageOf(recitationContext, s, a)
                                    val i = printed?.let { sortedPageKeys.indexOf(it) }?.takeIf { it >= 0 }
                                        ?: scrollPages.indexOfFirst { pg -> pg.any { it.chapterId == s && it.id == a } }
                                    if (i >= 0 && lazyListState.layoutInfo.visibleItemsInfo.none { it.index == i }) lazyListState.animateScrollToItem(i)
                                }

                                // v2.3.20: the page follows the reciter here too (see the paginated branch above).
                                LaunchedEffect(hifz.ayahNumber, hifz.recording) {
                                    if (!hifzMode || !hifz.recording) return@LaunchedEffect
                                    val printed = io.github.sammynashed.emran.tajweed.MushafLayout.pageOf(recitationContext, state.chapter.id, hifz.ayahNumber)
                                    val i = printed?.let { sortedPageKeys.indexOf(it) }?.takeIf { it >= 0 }
                                        ?: scrollPages.indexOfFirst { pg -> pg.any { it.chapterId == state.chapter.id && it.id == hifz.ayahNumber } }
                                    if (i >= 0 && lazyListState.layoutInfo.visibleItemsInfo.none { it.index == i }) lazyListState.animateScrollToItem(i)
                                }
                                LaunchedEffect(lazyListState.firstVisibleItemIndex, focusIndexScroll) {
                                    if (focusIndexScroll < 0) return@LaunchedEffect
                                    if (lazyListState.firstVisibleItemIndex == focusIndexScroll) focusSeenScroll = true
                                    else if (focusSeenScroll) viewModel.clearFocus()
                                }

                                LaunchedEffect(state.chapter.id) {
                                    val jump = viewModel.jumpToAyah.value
                                    val jumpIndex = if (jump == null) -1 else scrollPages.indexOfFirst { pg -> pg.any { it.id == jump && (it.chapterId == state.chapter.id) } }
                                    if (jumpIndex >= 0) {
                                        lazyListState.scrollToItem(jumpIndex)
                                        viewModel.consumeJump()
                                    } else if (isContinuous) {
                                        if (targetPageIndex != -1) {
                                            lazyListState.scrollToItem(targetPageIndex)
                                        }
                                    } else {
                                        if (state.chapter.id == bookmarkedChapterId && bookmarkedScrollPos > 0 && bookmarkedScrollPos < scrollPages.size) {
                                            lazyListState.scrollToItem(bookmarkedScrollPos)
                                        }
                                    }
                                }

                                DisposableEffect(Unit) {
                                    onDispose {
                                        val firstVisibleIndex = lazyListState.firstVisibleItemIndex
                                        val versesOnCurrentPage = scrollPages.getOrNull(firstVisibleIndex) ?: emptyList()
                                        val activeChapterId = versesOnCurrentPage.firstOrNull()?.chapterId ?: state.chapter.id
                                        if (firstVisibleIndex > 0) {
                                            viewModel.saveBookmark(activeChapterId, firstVisibleIndex)
                                        }
                                    }
                                }

                                LaunchedEffect(lazyListState.firstVisibleItemIndex, scrollPages) {
                                    visibleVerses = scrollPages.getOrNull(lazyListState.firstVisibleItemIndex).orEmpty()
                                }

                                // Auto scroll engine tick
                                LaunchedEffect(isAutoScrolling, autoScrollSpeed) {
                                    if (isAutoScrolling) {
                                        // Per frame, in pixels per second, so it is smooth and has no ceiling
                                        // from a timer: level 10 crosses a page in about two seconds.
                                        val pxPerSec = AUTO_SCROLL_PX_PER_SEC[(autoScrollSpeed - 1).coerceIn(0, AUTO_SCROLL_PX_PER_SEC.lastIndex)]
                                        var last = withFrameNanos { it }
                                        while (true) {
                                            val now = withFrameNanos { it }
                                            val dt = (now - last) / 1_000_000_000f
                                            last = now
                                            try {
                                                lazyListState.scrollBy(pxPerSec * dt)
                                            } catch (e: Exception) {
                                                // Ignore scroll exceptions during active interactions
                                            }
                                        }
                                    }
                                }

                                LazyColumn(
                                    state = lazyListState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = if (mushafLayoutAvailable()) PaddingValues(0.dp) else PaddingValues(top = 16.dp, bottom = 140.dp)
                                ) {
                                    itemsIndexed(scrollPages) { pageIndex, versesInPage ->
                                        val actualPageNum = sortedPageKeys.getOrNull(pageIndex) ?: 1

                                        // Scrolling, the pages are the same printed pages,
                                        // one under the other, each a screen tall.
                                        if (mushafLayoutAvailable()) {
                                            MushafPageView(
                                                pageNumber = actualPageNum,
                                                loadedVerses = versesInPage,
                                                theme = currentTheme,
                                                tajweed = tajweedEnabled,
                                                hifzSurah = if (hifzMode || sweeping) state.chapter.id else null,
                                                revealed = hifzShown,
                                                fading = hifz.fading,
                                                current = hifzCurrent,
                                                highlight = currentTheme.ornament.copy(alpha = 0.28f),
                                                arabicDigits = arabicDigits,
                                                surahNames = surahNames + (state.chapter.id to state.chapter.name),
                                                onlySurah = if (isContinuous) null else state.chapter.id,
                                                focusAyah = playingAyah ?: selectedAyah ?: ayahMenu ?: focusAyah,
                                                onAyahTap = onAyahTap,
                                                onWordTap = onWordTap,
                                                wrongAyahs = hifz.wrongAyahs,
                                                showMistakes = showHifzMistakes,
                                                flow = sideways,
                                                modifier = if (sideways) Modifier else Modifier.fillParentMaxHeight(),
                                            )
                                            return@itemsIndexed
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                        ) {
                                            // Group verses on this page by chapter to show headers nicely
                                            val chaptersOnPage = remember(versesInPage) {
                                                versesInPage.groupBy { it.chapterId }
                                            }

                                            chaptersOnPage.forEach { (chapterId, verses) ->
                                                val firstVerse = verses.first()
                                                val chapterName = firstVerse.chapterName

                                                if (firstVerse.id == 1) {
                                                    SurahHeaderBanner(name = chapterName, fontSizeMultiplier = fontSizeMultiplier, currentTheme = currentTheme)
                                                    Spacer(modifier = Modifier.height(16.dp))

                                                    if (chapterId != 1 && chapterId != 9) {
                                                        BismillahText(fontSizeMultiplier = fontSizeMultiplier, currentTheme = currentTheme)
                                                        Spacer(modifier = Modifier.height(16.dp))
                                                    }
                                                }

                                                val chapterText = remember(verses, tajweedEnabled, currentTheme) {
                                                    verses.map { verse ->
                                                        val arabicNumber = verse.id.toString().map { c ->
                                                            if (c.isDigit()) arabicDigits[c.digitToInt()] else c
                                                        }.joinToString("")

                                                        var cleanVerseText = verse.text.replace(Regex("[\\{\\}\\(\\)\\[\\]﴿﴾۝۞۩\\u06DD\\u06DE\\uFD3E\\uFD3F]"), "")
                                                        cleanVerseText = cleanVerseText.replace(Regex("[\\s\\d٠-٩\\u200E\\u200F\\u200C]+$"), "").trim()
                                                            Triple(verse.id, cleanVerseText, " \uFD3F$arabicNumber\uFD3E")
                                                    }.let { pieces ->
                                                        tajweedPage(
                                                            verses = pieces,
                                                            separator = "  ",
                                                            darkTheme = currentTheme != QuranThemeMode.DAY,
                                                            enabled = tajweedEnabled,
                                                        )
                                                    }
                                                }

                                                MushafText(
                                                        page = chapterText,
                                                        fontFamily = HafsFontFamily,
                                                        fontSize = (32 * fontSizeMultiplier).sp,
                                                        lineHeight = (32 * fontSizeMultiplier * 1.6f).sp,
                                                        color = animatedTextColor,
                                                        hifz = hifzMode || sweeping,
                                                        revealed = hifzShown,
                                                        fading = hifz.fading,
                                                        current = hifzCurrent,
                                                        highlight = currentTheme.ornament.copy(alpha = 0.18f),
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                Spacer(modifier = Modifier.height(16.dp))
                                            }

                                            Spacer(modifier = Modifier.height(16.dp))

                                            val pageLabel = if (lang == "ar") "صَفْحَة $actualPageNum" else "Page $actualPageNum"
                                            Text(
                                                text = pageLabel,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = animatedTextColor.copy(alpha = 0.5f),
                                                modifier = Modifier.align(Alignment.CenterHorizontally)
                                            )
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(1.dp)
                                                    .background(animatedTextColor.copy(alpha = 0.1f))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (showChrome) QuranBottomBar(
                            theme = currentTheme,
                            lang = lang,
                            open = openPanel,
                            hifzOn = hifzMode,
                            onListen = { openPanel = if (openPanel == ReaderPanel.LISTEN) null else ReaderPanel.LISTEN },
                            onHifz = {
                                openPanel = null
                                if (!hifzMode && !io.github.sammynashed.emran.data.packs.Packs.isInstalled(hifzContext, "hifz")) hifzGate = true
                                else hifzMode = !hifzMode
                            },
                            onDisplay = { openPanel = if (openPanel == ReaderPanel.DISPLAY) null else ReaderPanel.DISPLAY },
                        )
                    }

                    // SEARCHABLE DIRECT SURAH SELECTION MODAL

                    // A quiet confirmation when the top-bar bookmark is used.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = bookmarkNotice != null,
                        enter = fadeIn(), exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 72.dp).zIndex(2f),
                    ) {
                        var last by remember { mutableStateOf("") }
                        bookmarkNotice?.let { last = it }
                        Text(
                            last,
                            color = currentTheme.backgroundColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(currentTheme.textColor.copy(alpha = 0.9f))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }

                    if (askBookmark) {
                        // Prefilled with where you most likely are: the ayah sounding, the one being
                        // recited in Hifz, or the first ayah of this surah on the page.
                        val guess = audioNow?.takeIf { it.surah == state.chapter.id && it.ayah > 0 }?.ayah
                            ?: (if (hifzMode && hifz.revealed.isNotEmpty()) hifz.ayahNumber else null)
                            ?: visibleVerses.firstOrNull { it.chapterId == state.chapter.id }?.id
                            ?: 1
                        AyahBookmarkDialog(
                            surahName = state.chapter.name,
                            ayahCount = state.chapter.total_verses,
                            initialAyah = guess,
                            isMarked = { a -> ayahBookmarks.any { it.surah == state.chapter.id && it.ayah == a } },
                            currentMark = ayahBookmarks.filter { it.surah == state.chapter.id }.maxByOrNull { it.savedAt }?.ayah,
                            theme = currentTheme,
                            lang = lang,
                            onConfirm = { a -> markAyah(state.chapter.id, a); askBookmark = false },
                            onDismiss = { askBookmark = false },
                        )
                    }

                    if (showTajweedLegend) {
                        TajweedLegendDialog(
                            lang = lang,
                            darkTheme = currentTheme != QuranThemeMode.DAY,
                            onDismiss = { showTajweedLegend = false },
                        )
                    }


                    if (showSurahSelector) {
                        SurahSelectorDialog(
                            currentChapter = state.chapter,
                            allChapters = allChapters,
                            onSelect = { selectedChapter ->
                                viewModel.loadSurah(selectedChapter)
                                showSurahSelector = false
                            },
                            onDismiss = { showSurahSelector = false },
                            currentTheme = currentTheme,
                            lang = lang
                        )
                    }

                    // While a recitation plays and no panel is open: a small player above the bar.
                    val showMiniPlayer = audioNow != null && openPanel == null && !hifzMode
                    if (showMiniPlayer) {
                        QuranMiniPlayer(
                            theme = currentTheme, lang = lang, onOpen = onOpenPlayer,
                            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = ReaderBarHeight),
                        )
                    }

                    // THE PANEL: Listen or Display from the bottom bar, or the Hifz controls while Hifz is on.
                    androidx.compose.animation.AnimatedVisibility(
                        // v2.3.18: while recording, the Hifz panel is only
                        // there when the reader asked for it (a page tap,
                        // for 2 seconds); otherwise the page is full-screen.
                        visible = openPanel != null || (hifzMode && hifzPanelVisible),
                        enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = ReaderBarHeight)
                    ) {
                        // Page-toned and nearly opaque: the Qur'an text must never show through
                        // the controls, so this is a quiet panel in the page's own colours.
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 18.dp)
                                .border(
                                    width = 1.dp,
                                    color = currentTheme.textColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(30.dp)
                                ),
                            shape = RoundedCornerShape(30.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = androidx.compose.ui.graphics.lerp(
                                    currentTheme.backgroundColor, currentTheme.textColor, 0.07f,
                                )
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            // Display options only in the Display panel.
                            val moreTools = openPanel == ReaderPanel.DISPLAY
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // The colour key. The colouring itself is
                                // always on; what a reader still needs is a way
                                // to find out what a colour is telling them.
                                if (moreTools) Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(onClick = { showTajweedLegend = true }) {
                                        Text(
                                            text = if (lang == "ar") "دليل الألوان" else "Colour key",
                                            color = currentTheme.textColor.copy(alpha = 0.8f),
                                            fontSize = 13.sp,
                                        )
                                    }
                                }

                                if (openPanel == ReaderPanel.LISTEN) {
                                    val chapterVerses = remember(state.verses, state.chapter.id) { state.verses.filter { it.chapterId == state.chapter.id } }
                                    val surahWords = remember(chapterVerses) { chapterVerses.sumOf { v -> v.text.split(' ').count { it.any(Char::isLetter) } } }
                                    QuranListenRow(
                                        surah = state.chapter.id,
                                        surahName = state.chapter.name,
                                        surahWords = surahWords,
                                        startAyah = visibleVerses.firstOrNull { it.chapterId == state.chapter.id }?.id ?: 1,
                                        theme = currentTheme,
                                        lang = lang,
                                        onChangeReciter = onOpenReciters,
                                    )
                                }

                                // Recording controls belong to the same overlay
                                // as the other reading tools, so entering Hifz
                                // mode adds to the page rather than replacing it.
                                if (hifzMode && openPanel == null) {
                                    // Stacked, never side by side: three controls in one row left the
                                    // last one a sliver wide, and its label wrapped letter by letter
                                    // into a column hundreds of pixels tall.
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Button(
                                            onClick = {
                                                val granted = androidx.core.content.ContextCompat
                                                    .checkSelfPermission(
                                                        hifzContext,
                                                        android.Manifest.permission.RECORD_AUDIO,
                                                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                                if (!granted) {
                                                    askHifzMic.launch(
                                                        android.Manifest.permission.RECORD_AUDIO,
                                                    )
                                                } else {
                                                    hifz.toggle(
                                                        hifzScope,
                                                        hifzVerses.map { it.text },
                                                        hifzVerses.map { it.id },
                                                    ) { }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().height(56.dp),
                                            shape = RoundedCornerShape(50),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = currentTheme.textColor,
                                                contentColor = currentTheme.backgroundColor,
                                            ),
                                        ) {
                                            Text(
                                                text = when {
                                                    hifz.preparing && lang == "ar" -> "جارٍ التحضير…"
                                                    hifz.preparing -> "Preparing…"
                                                    hifz.recording && lang == "ar" -> "إيقاف"
                                                    hifz.recording -> "Stop"
                                                    lang == "ar" -> "ابدأ التلاوة"
                                                    else -> "Start reciting"
                                                },
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                        Text(
                                            text = "${hifz.revealed.size + hifz.unsure.size} / ${hifzWordTotal}",
                                            color = currentTheme.textColor.copy(alpha = 0.7f),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                        )

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(onClick = { hifz.restart() }) {
                                                Text(
                                                    text = if (lang == "ar") "من جديد" else "Start over",
                                                    color = currentTheme.textColor.copy(alpha = 0.8f),
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                            TextButton(onClick = { hifz.revealAllKeys(hifzWordKeys) }) {
                                                Text(
                                                    text = if (lang == "ar") "إظهار الكل" else "Reveal all",
                                                    color = currentTheme.textColor.copy(alpha = 0.8f),
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                        }
                                        // Mistakes, from the settled assessment: a gold button
                                        // shows them (the wrong ayah turns red on the page),
                                        // and "إعادة الآية" listens to this ayah again.
                                        if (hifz.wrongAyahs.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Button(
                                                    onClick = { showHifzMistakes = !showHifzMistakes },
                                                    modifier = Modifier.weight(1f).height(48.dp),
                                                    shape = RoundedCornerShape(50),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFFE9CB86),
                                                        contentColor = Color(0xFF0B1B33),
                                                    ),
                                                ) {
                                                    Text(
                                                        text = if (showHifzMistakes) {
                                                            if (lang == "ar") "إخفاء الأخطاء" else "Hide mistakes"
                                                        } else {
                                                            if (lang == "ar") "إظهار الأخطاء" else "Show mistakes"
                                                        },
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                    )
                                                }
                                                Button(
                                                    onClick = { hifz.retryCurrentAyah(hifzVerses.map { it.text }) },
                                                    modifier = Modifier.weight(1f).height(48.dp),
                                                    shape = RoundedCornerShape(50),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = currentTheme.textColor.copy(alpha = 0.08f),
                                                        contentColor = currentTheme.textColor,
                                                    ),
                                                ) {
                                                    Text(
                                                        text = if (lang == "ar") "إعادة الآية" else "Repeat ayah",
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                    )
                                                }
                                            }
                                            if (!showHifzMistakes) {
                                                Text(
                                                    text = if (lang == "ar") {
                                                        "✗ خطأ في الآية ${hifz.wrongAyahs.sorted().joinToString("، ")} — اضغط «إظهار الأخطاء» لترى الكلمة"
                                                    } else {
                                                        "✗ Mistake in ayah ${hifz.wrongAyahs.sorted().joinToString(", ")} — tap “Show mistakes” to see it"
                                                    },
                                                    color = Color(0xFFE57373),
                                                    fontSize = 13.sp,
                                                )
                                            }
                                        }
                                    }
                                    hifz.problem?.let { msg ->
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = msg,
                                            color = Color(0xFFE57373),
                                            fontSize = 12.sp,
                                        )
                                    }
                                }

                                if (moreTools) Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    // Each choice is a tiny page in its own colours, with its name
                                    // under it: no guessing what a dark circle means.
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        QuranThemeMode.entries.forEach { mode ->
                                            val isSelected = currentTheme == mode
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { currentTheme = mode }
                                                    .padding(2.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(width = 38.dp, height = 46.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(mode.backgroundColor)
                                                        .border(
                                                            width = if (isSelected) 2.dp else 1.dp,
                                                            color = if (isSelected) currentTheme.ornament else currentTheme.textColor.copy(alpha = 0.22f),
                                                            shape = RoundedCornerShape(7.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("بِسۡمِ", fontFamily = MushafFontFamily, fontSize = 15.sp, color = mode.textColor)
                                                }
                                                Text(
                                                    text = when (mode) {
                                                        QuranThemeMode.DAY -> if (lang == "ar") "نهاري" else "Day"
                                                        QuranThemeMode.NIGHT -> if (lang == "ar") "ليلي" else "Night"
                                                        QuranThemeMode.AMOLED -> if (lang == "ar") "أسود" else "Black"
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = currentTheme.textColor.copy(alpha = if (isSelected) 0.95f else 0.6f),
                                                    modifier = Modifier.padding(top = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                
                                // Mushaf tap settings: whole ayah vs word by word, the
                                // reciter, and whether a tap reads the ayah aloud. Tafsir
                                // follows the same choice (whole-ayah tafsir, or the
                                // tapped word's meaning).
                                if (moreTools) {
                                    HorizontalDivider(color = currentTheme.textColor.copy(alpha = 0.1f))
                                    MushafTapSettingsSection(
                                        theme = currentTheme,
                                        lang = lang,
                                        onOpenReciters = onOpenReciters,
                                        tapMode = tapMode,
                                        onTapModeChange = { tapMode = it; MushafTapPrefs.saveMode(recitationContext, it) },
                                        tapReadsAyah = tapReadsAyah,
                                        onTapReadsChange = { tapReadsAyah = it; MushafTapPrefs.saveReadsAyah(recitationContext, it) },
                                        wordByWord = wordByWord,
                                        onWordByWordChange = { wordByWord = it; MushafTapPrefs.saveWordByWordEnabled(recitationContext, it) },
                                    )
                                }

                                if (moreTools) Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val isContinuous by viewModel.isContinuousMode.collectAsState()
                                    Button(
                                        onClick = { viewModel.setContinuousMode(!isContinuous) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isContinuous) currentTheme.ornament else currentTheme.textColor.copy(alpha = 0.05f),
                                            contentColor = if (isContinuous) Color.White else currentTheme.textColor
                                        ),
                                        contentPadding = PaddingValues(vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isContinuous) Icons.Default.BookmarkAdded else Icons.Default.Bookmark,
                                            contentDescription = "Continuous Mode",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (lang == "ar") {
                                                if (isContinuous) "قراءة متصلة" else "سورة منفردة"
                                            } else {
                                                if (isContinuous) "Continuous" else "Isolated Surah"
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    
                                    Button(
                                        onClick = { viewModel.setPaginatedMode(!isPaginatedMode) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isPaginatedMode) currentTheme.ornament.copy(alpha = 0.8f) else currentTheme.textColor.copy(alpha = 0.05f),
                                            contentColor = if (isPaginatedMode) Color.White else currentTheme.textColor
                                        ),
                                        contentPadding = PaddingValues(vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ViewAgenda,
                                            contentDescription = "Layout Mode",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (lang == "ar") {
                                                if (isPaginatedMode) "صفحات" else "تمرير عمودي"
                                            } else {
                                                if (isPaginatedMode) "Swipe Pages" else "Scroll View"
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                
                                if (moreTools && !isPaginatedMode) {
                                    HorizontalDivider(color = currentTheme.textColor.copy(alpha = 0.1f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { isAutoScrolling = !isAutoScrolling },
                                                colors = IconButtonDefaults.iconButtonColors(
                                                    containerColor = if (isAutoScrolling) currentTheme.ornament else currentTheme.ornament.copy(alpha = 0.1f)
                                                ),
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isAutoScrolling) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = "Auto Scroll",
                                                    tint = if (isAutoScrolling) Color.White else currentTheme.ornament,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (lang == "ar") "التمرير التلقائي" else "Auto-Scroll",
                                                color = currentTheme.textColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    // The speed gets a line of its own: ten levels need the width.
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (lang == "ar") "السرعة" else "Speed",
                                            color = currentTheme.textColor.copy(alpha = 0.6f),
                                            fontSize = 11.sp
                                        )
                                        Slider(
                                            value = autoScrollSpeed.toFloat(),
                                            onValueChange = { autoScrollSpeed = it.toInt().coerceIn(1, 10) },
                                            valueRange = 1f..10f,
                                            steps = 8,
                                            modifier = Modifier.weight(1f),
                                            colors = SliderDefaults.colors(
                                                thumbColor = currentTheme.ornament,
                                                activeTrackColor = currentTheme.ornament,
                                                inactiveTrackColor = currentTheme.textColor.copy(alpha = 0.15f),
                                                activeTickColor = currentTheme.backgroundColor.copy(alpha = 0.7f),
                                                inactiveTickColor = currentTheme.ornament.copy(alpha = 0.7f),
                                            )
                                        )
                                        val speedLabel = if (lang == "ar") autoScrollSpeed.toString().map { arabicDigits[it.digitToInt()] }.joinToString("") else autoScrollSpeed.toString()
                                        Text(
                                            text = speedLabel,
                                            color = currentTheme.textColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // The floating menu for a tapped ayah: tafsir, copy,
                    // share, or share as a picture. Tafsir no longer opens
                    // straight from the tap.
                    val menu = ayahMenu
                    val ar = lang == "ar"
                    if (menu != null) {
                        val (s, a) = menu
                        val ayahText = remember(s, a, state.verses) {
                            state.verses.firstOrNull { it.chapterId == s && it.id == a }?.text.orEmpty()
                        }
                        val surahLabel = allChapters.firstOrNull { it.id == s }
                            ?.let { if (lang == "ar") it.name else it.transliteration }
                            ?: state.chapter.name
                        Dialog(onDismissRequest = { ayahMenu = null }) {
                            io.github.sammynashed.emran.ui.design.GlassPanel(
                                Modifier.fillMaxWidth(),
                                cornerRadius = io.github.sammynashed.emran.ui.design.Radius.row,
                                tint = 0.9f, lens = false,
                            ) {
                                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Text(
                                        if (ar) "سورة $surahLabel · الآية $a" else "$surahLabel · $s:$a",
                                        color = currentTheme.textColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                    )
                                    AyahMenuRow(Icons.Filled.MenuBook, if (ar) "تفسير" else "Tafsir", currentTheme.textColor) {
                                        ayahMenu = null
                                        selectedAyah = s to a
                                    }
                                    AyahMenuRow(Icons.Filled.ContentCopy, if (ar) "نسخ" else "Copy", currentTheme.textColor) {
                                        ayahMenu = null
                                        runCatching {
                                            val clipboard = recitationContext.getSystemService(android.content.ClipboardManager::class.java)
                                            clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("ayah", ayahText))
                                        }
                                        bookmarkNotice = if (lang == "ar") "نُسخت الآية" else "Ayah copied"
                                    }
                                    AyahMenuRow(Icons.Filled.Share, if (ar) "مشاركة" else "Share", currentTheme.textColor) {
                                        ayahMenu = null
                                        runCatching {
                                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(
                                                    android.content.Intent.EXTRA_TEXT,
                                                    "$ayahText\n— ${if (ar) "سورة $surahLabel ($s:$a)" else "$surahLabel $s:$a"}",
                                                )
                                            }
                                            recitationContext.startActivity(
                                                android.content.Intent.createChooser(send, null)
                                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                    AyahMenuRow(Icons.Filled.Image, if (ar) "مشاركة كصورة" else "Share as image", currentTheme.textColor) {
                                        ayahMenu = null
                                        runCatching {
                                            io.github.sammynashed.emran.ui.share.ShareCard.share(
                                                recitationContext,
                                                io.github.sammynashed.emran.ui.share.ShareCard.Content(
                                                    arabic = ayahText,
                                                    quran = true,
                                                    source = if (ar) "القرآن الكريم · سورة $surahLabel · $s:$a"
                                                    else "Qur'an · $surahLabel $s:$a",
                                                ),
                                                lang = lang,
                                                withCaption = false,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // The meaning of the tapped ayah, over everything else in the reader.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedAyah != null,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(260)) { it / 3 },
                        exit = fadeOut(tween(160)),
                        modifier = Modifier.zIndex(3f),
                    ) {
                        var shown by remember { mutableStateOf(1 to 1) }
                        selectedAyah?.let { shown = it }
                        val (s, a) = shown
                        AyahMeaningSheet(
                            surah = s,
                            ayah = a,
                            surahName = allChapters.firstOrNull { it.id == s }?.let { if (lang == "ar") it.name else it.transliteration }
                                ?: state.chapter.name,
                            theme = currentTheme,
                            lang = lang,
                            bookmarked = ayahBookmarks.any { it.surah == s && it.ayah == a },
                            onToggleBookmark = { io.github.sammynashed.emran.data.hadith.HadithBookmarks.toggleAyah(recitationContext, s, a) },
                            onDismiss = { selectedAyah = null },
                            onMakeVideo = { selectedAyah = null; onMakeVideo(s, a) },
                        )
                    }

                    // The single word tapped in word-by-word mode: its meaning
                    // sheet (the word itself, its meaning from the bundled
                    // gharib books when one explains it, and always the
                    // ayah's Arabic tafsir below it).
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedWord != null,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(260)) { it / 3 },
                        exit = fadeOut(tween(160)),
                        modifier = Modifier.zIndex(3f),
                    ) {
                        var shownWord by remember { mutableStateOf(Triple(1, 1, 0)) }
                        selectedWord?.let { shownWord = it }
                        val (s, a, w) = shownWord
                        val wordText = remember(s, a, w, state.verses) {
                            state.verses.firstOrNull { it.chapterId == s && it.id == a }
                                ?.let { MushafSource.words(it.text).getOrNull(w) }.orEmpty()
                        }
                        AyahMeaningSheet(
                            surah = s,
                            ayah = a,
                            surahName = allChapters.firstOrNull { it.id == s }?.let { if (lang == "ar") it.name else it.transliteration }
                                ?: state.chapter.name,
                            theme = currentTheme,
                            lang = lang,
                            bookmarked = ayahBookmarks.any { it.surah == s && it.ayah == a },
                            onToggleBookmark = { io.github.sammynashed.emran.data.hadith.HadithBookmarks.toggleAyah(recitationContext, s, a) },
                            onDismiss = { selectedWord = null },
                            word = wordText,
                            wordAudioFallback = wordAudioFallback,
                        )
                    }
                }
            }
        }
    }
}

/** One row of the tapped-ayah menu. */
@Composable
private fun AyahMenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, ink: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

private class MushafHit(val surah: Int, val ayah: Int, val text: String, val plain: String)

/**
 * Search above the muṣḥaf page: an ayah (words, or a 2:255 reference) or
 * a surah (name or number). A tap turns to its page ([onJump]).
 *
 * The full-ayah index is built once, in the background, the first time
 * anything is typed — never on opening the reader. The field uses the
 * reader's own ink, not the sky's, so it reads on the page colour.
 */
@Composable
private fun MushafSearchBar(
    lang: String,
    chapters: List<QuranChapter>,
    ink: Color,
    onJump: (surah: Int, ayah: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ar = lang == "ar"
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var index by remember { mutableStateOf<List<MushafHit>>(emptyList()) }
    LaunchedEffect(query) {
        if (query.isNotBlank() && index.isEmpty()) {
            index = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val repo = io.github.sammynashed.emran.data.repository.QuranRepository(context.applicationContext)
                    repo.getChapters().flatMap { ch ->
                        repo.getSurahVerses(ch.id).verses.map { MushafHit(ch.id, it.id, it.text, normalizeArabic(it.text)) }
                    }
                }.getOrDefault(emptyList())
            }
        }
    }
    val ref = Regex("^(\\d{1,3})\\s*[:/.\\s]\\s*(\\d{1,3})$").find(query.trim())
    val surahHits = remember(query, chapters) {
        val nq = normalizeArabic(query.trim())
        if (nq.length < 2) emptyList()
        else chapters.filter {
            normalizeArabic(it.name).contains(nq) ||
                it.transliteration.lowercase().replace("-", " ").contains(nq) ||
                it.id.toString() == query.trim()
        }.take(4)
    }
    val ayahHits = remember(query, index) {
        val q = normalizeArabic(query.trim())
        when {
            ref != null -> index.filter { it.surah == ref.groupValues[1].toInt() && it.ayah == ref.groupValues[2].toInt() }
            q.length >= 2 && q.any { it.code in 0x0600..0x06FF } -> index.filter { it.plain.contains(q) }.take(6)
            else -> emptyList()
        }
    }
    Column(modifier) {
        io.github.sammynashed.emran.ui.design.GlassPanel(
            Modifier.fillMaxWidth(),
            cornerRadius = io.github.sammynashed.emran.ui.design.Radius.row, tint = 0.9f, lens = false,
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, null, tint = ink.copy(alpha = 0.6f), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(
                        if (ar) "ابحث عن آية أو سورة… مثلاً 2:255" else "Search an ayah or surah… e.g. 2:255",
                        color = ink.copy(alpha = 0.6f), fontSize = 16.sp,
                    )
                    androidx.compose.foundation.text.BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(color = ink, fontSize = 17.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(ink),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(Icons.Filled.Close, if (ar) "مسح" else "Clear", tint = ink.copy(alpha = 0.6f), modifier = Modifier.size(22.dp).clickable { query = "" })
                }
            }
        }
        if (query.isNotBlank() && (surahHits.isNotEmpty() || ayahHits.isNotEmpty())) {
            Spacer(Modifier.height(8.dp))
            io.github.sammynashed.emran.ui.design.GlassPanel(
                Modifier.fillMaxWidth(),
                cornerRadius = io.github.sammynashed.emran.ui.design.Radius.row, tint = 0.9f, lens = false,
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    surahHits.forEach { ch ->
                        Row(
                            Modifier.fillMaxWidth().clickable { query = ""; onJump(ch.id, 1) }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (ar) "سورة ${ch.name}" else ch.transliteration,
                                color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (ar) "${ch.total_verses} آية" else "${ch.total_verses} ayat",
                                color = ink.copy(alpha = 0.6f), fontSize = 12.sp,
                            )
                        }
                    }
                    ayahHits.forEach { hit ->
                        val ch = chapters.firstOrNull { it.id == hit.surah }
                        Column(
                            Modifier.fillMaxWidth().clickable { query = ""; onJump(hit.surah, hit.ayah) }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        ) {
                            Text(
                                hit.text, color = ink, fontSize = 19.sp, lineHeight = 30.sp, maxLines = 2,
                                fontFamily = MushafFontFamily, modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                if (ar) "سورة ${ch?.name ?: hit.surah} · الآية ${hit.ayah}"
                                else "${ch?.transliteration ?: hit.surah} · ${hit.surah}:${hit.ayah}",
                                color = ink.copy(alpha = 0.6f), fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

fun Modifier.drawScrollbar(
    state: androidx.compose.foundation.ScrollState,
    color: Color,
    width: Dp = 4.dp
): Modifier = composed {
    val targetAlpha = if (state.isScrollInProgress) 0.9f else 0.3f
    val duration = if (state.isScrollInProgress) 150 else 500
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = duration),
        label = "scrollbar_alpha_scroll"
    )

    drawWithContent {
        drawContent()
        
        if (state.maxValue > 0) {
            val totalHeight = size.height + state.maxValue
            val visibleFraction = size.height / totalHeight
            val scrollbarHeight = size.height * visibleFraction
            val maxScrollbarOffsetY = size.height - scrollbarHeight
            val scrollbarOffsetY = (state.value.toFloat() / state.maxValue) * maxScrollbarOffsetY
            
            val barWidthPx = width.toPx()
            
            // Draw track
            drawRoundRect(
                color = color.copy(alpha = 0.05f),
                topLeft = Offset(size.width - barWidthPx - 4.dp.toPx(), 0f),
                size = Size(barWidthPx, size.height),
                cornerRadius = CornerRadius(barWidthPx / 2, barWidthPx / 2)
            )
            
            // Draw thumb with rounded corners, matching the primary color
            drawRoundRect(
                color = color.copy(alpha = alpha),
                topLeft = Offset(size.width - barWidthPx - 4.dp.toPx(), scrollbarOffsetY.coerceIn(0f, maxScrollbarOffsetY)),
                size = Size(barWidthPx, scrollbarHeight.coerceIn(30.dp.toPx(), size.height)),
                cornerRadius = CornerRadius(barWidthPx / 2, barWidthPx / 2)
            )
        }
    }
}

fun Modifier.drawScrollbar(
    state: LazyListState,
    color: Color,
    width: Dp = 4.dp
): Modifier = composed {
    val targetAlpha = if (state.isScrollInProgress) 0.9f else 0.3f
    val duration = if (state.isScrollInProgress) 150 else 500
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = duration),
        label = "scrollbar_alpha"
    )

    drawWithContent {
        drawContent()
        
        val layoutInfo = state.layoutInfo
        val totalItemsCount = layoutInfo.totalItemsCount
        val visibleItemsInfo = layoutInfo.visibleItemsInfo
        
        if (visibleItemsInfo.isNotEmpty() && totalItemsCount > visibleItemsInfo.size) {
            val firstVisibleItem = visibleItemsInfo.first()
            val lastVisibleItem = visibleItemsInfo.last()
            
            val totalScrollRange = totalItemsCount.toFloat()
            val visibleRange = (lastVisibleItem.index - firstVisibleItem.index + 1).toFloat()
            
            val firstItemOffset = -firstVisibleItem.offset.toFloat()
            val firstItemSize = firstVisibleItem.size.toFloat()
            val firstItemProgress = if (firstItemSize > 0f) firstItemOffset / firstItemSize else 0f
            
            val currentProgress = firstVisibleItem.index.toFloat() + firstItemProgress
            
            val scrollbarHeight = size.height * (visibleRange / totalScrollRange)
            val maxScrollbarOffsetY = size.height - scrollbarHeight
            val scrollbarOffsetY = (currentProgress / (totalScrollRange - visibleRange)) * maxScrollbarOffsetY
            
            val barWidthPx = width.toPx()
            
            // Draw track
            drawRoundRect(
                color = color.copy(alpha = 0.05f),
                topLeft = Offset(size.width - barWidthPx - 4.dp.toPx(), 0f),
                size = Size(barWidthPx, size.height),
                cornerRadius = CornerRadius(barWidthPx / 2, barWidthPx / 2)
            )
            
            // Draw thumb with rounded corners, matching the primary color
            drawRoundRect(
                color = color.copy(alpha = alpha),
                topLeft = Offset(size.width - barWidthPx - 4.dp.toPx(), scrollbarOffsetY.coerceIn(0f, maxScrollbarOffsetY)),
                size = Size(barWidthPx, scrollbarHeight.coerceIn(30.dp.toPx(), size.height)),
                cornerRadius = CornerRadius(barWidthPx / 2, barWidthPx / 2)
            )
        }
    }
}

/**
 * The key to the tajweed colours.
 *
 * Every rule states plainly what it asks the reader to *do*, because a colour
 * the reader cannot name teaches nothing. The closing note is not a disclaimer
 * bolted on: Emran marks where a rule applies, and it must never be mistaken
 * for a judgement on how the reader recited it.
 */
@Composable
private fun TajweedLegendDialog(
    lang: String,
    darkTheme: Boolean,
    onDismiss: () -> Unit,
) {
    val ar = lang == "ar"
    EmranAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ar) "دليل ألوان التجويد" else "Tajweed colour key") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TajweedRule.entries.forEach { rule ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(12.dp)
                                .background(rule.colorFor(darkTheme), CircleShape),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = rule.nameFor(lang),
                                color = rule.colorFor(darkTheme),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                text = rule.hintFor(lang),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (ar) {
                        "تُبيّن هذه الألوان مواضع الأحكام في النص المكتوب لتساعدك على " +
                            "تعلّمها، وليست حكمًا على تلاوتك."
                    } else {
                        "These colours show where each rule applies in the written " +
                            "text, to help you learn them. They are not a judgement " +
                            "of how you recite."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (ar) "تمام" else "Done") }
        },
    )
}

/**
 * How fast a revealed word comes into focus, as alpha removed per frame.
 *
 * v2.3.20: 0.08f -> 0.12f. About an eighth of a second at 60fps instead
 * of a fifth: long enough to read as a transition, short enough that a
 * fast reciter is never waiting for the page to catch up.
 */
private const val FADE_STEP = 0.12f

/** Auto-scroll speeds 1..10, in pixels per second. */
private val AUTO_SCROLL_PX_PER_SEC = floatArrayOf(25f, 45f, 75f, 120f, 190f, 300f, 450f, 650f, 900f, 1300f)

/** The sweep itself: brisk, so it reads as a transition and not a wait. v2.3.20: 900 -> 600 ms, so the words hide promptly when recording starts. */
private const val HIFZ_SWEEP_MS = 600
