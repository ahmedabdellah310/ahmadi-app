package io.github.sammynashed.emran.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.sammynashed.emran.R
import io.github.sammynashed.emran.data.QuranVerse
import io.github.sammynashed.emran.tajweed.MushafLayout
import io.github.sammynashed.emran.tajweed.Tajweed
import io.github.sammynashed.emran.tajweed.wordKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * KFGQPC Uthmanic Script HAFS (v22), the King Fahd Complex's own font for the
 * Madinah muṣḥaf, paired with the Complex's text in `quran.json`. It draws the
 * āyah rosette itself from the Arabic-Indic number alone (no U+06DD needed).
 */
val MushafFontFamily = FontFamily(Font(R.font.kfgqpc_hafs))

/**
 * One page of the Madinah muṣḥaf, as it is printed.
 *
 * - The real page: the same fifteen lines, the same words on each line, every page
 *   ending on the āyah the printed muṣḥaf ends on, in the Complex's own font.
 * - Each line is DRAWN, word by word, on one canvas: words are measured whole and
 *   placed from the right edge, so no layout box can ever cut a word short (the old
 *   per-word Text boxes showed "أَلَآ" as "أ" and "أُولَٰٓئِكَ" without its last letter).
 * - Lines are set edge to edge. One type size for the page; a line wider than the
 *   page is first condensed slightly (up to 10%, which the eye does not notice) and
 *   only then set smaller, so the page keeps the largest size the screen allows.
 * - Empty lines the layout reserves become the surah's ornamented title and the
 *   basmala. ۞ opens each quarter-ḥizb; ۩ marks a prostration.
 *
 * Hifz and tajweed are unchanged: words are addressed by āyah and position
 * ([wordKey]); hiding, fading in and the current-word highlight are applied when
 * drawing, so they never re-measure a line.
 */
@Composable
fun MushafPageView(
    pageNumber: Int,
    /** Verses already loaded for this page; used until the full text is ready. */
    loadedVerses: List<QuranVerse>,
    theme: QuranThemeMode,
    tajweed: Boolean,
    /** The surah Hifz is running over, or null when not in Hifz. */
    hifzSurah: Int?,
    revealed: Set<Int>,
    fading: Map<Int, Float>,
    current: Int?,
    highlight: Color,
    arabicDigits: List<Char>,
    /**
     * Arabic surah names by number, from the chapter list the reader already holds, so
     * titles are right on the very first frame (the full text is parsed in the background).
     */
    surahNames: Map<Int, String>,
    /** Isolated reading: only this surah's lines are drawn, the rest of the page stays blank. */
    onlySurah: Int? = null,
    /** (surah, ayah) to mark with a soft band: the ayah a search led here. */
    focusAyah: Pair<Int, Int>? = null,
    /**
     * A tap on a word or rosette that is showing: (surah, ayah). Returns true when it was
     * used, so the reader's own tap (show / hide the bars) does not fire as well.
     */
    onAyahTap: ((surah: Int, ayah: Int) -> Boolean)? = null,
    /**
     * A tap on one word that is showing: (surah, ayah, word index in the ayah).
     * Tried before [onAyahTap]; returning false falls through to the ayah tap,
     * so a rosette tap (not a word) and word mode's "whole ayah" choice still
     * reach [onAyahTap].
     */
    onWordTap: ((surah: Int, ayah: Int, word: Int) -> Boolean)? = null,
    /** Āyah numbers (within [hifzSurah]) the settled assessment got wrong. */
    wrongAyahs: Set<Int> = emptySet(),
    /** When true, [wrongAyahs] are painted red; when false they look normal. */
    showMistakes: Boolean = false,
    /** Sideways inside a list: the page is as tall as its lines and the list scrolls, instead of scrolling inside itself. */
    flow: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val source by produceState<MushafSource.Data?>(MushafSource.cached(), Unit) {
        if (value == null) value = withContext(Dispatchers.Default) { MushafSource.load(context) }
    }
    val lines = remember(pageNumber) { MushafLayout.linesOf(context, pageNumber) }
    val nextFirst = remember(pageNumber) { MushafLayout.linesOf(context, pageNumber + 1).firstOrNull { it.isNotEmpty() }?.firstOrNull() }

    // Until the full text is parsed (a fraction of a second, once), draw from what the
    // reader already loaded; lines of other surahs simply stay empty for that moment.
    val loadedWords = remember(loadedVerses) {
        loadedVerses.associate { (it.chapterId to it.id) to MushafSource.words(it.text) }
    }
    fun nameOf(s: Int): String = surahNames[s] ?: source?.nameOf(s).orEmpty()
    val slots = remember(lines, source, nextFirst, loadedWords, onlySurah) {
        val data = source
        buildSlots(
            lines, nextFirst,
            wordsOf = { s, a -> data?.wordsOf(s, a) ?: loadedWords[s to a].orEmpty() },
            rub = { s, a -> data?.isRub(s, a) == true },
            sajda = { s, a -> data?.sajdaWord(s, a) ?: -1 },
        ).map { slot ->
            // A surah always starts on a fresh line, so a line belongs to one surah only:
            // isolating a surah blanks whole lines and the page keeps its geometry.
            if (onlySurah == null || slot.surah == null || slot.surah == onlySurah) slot else Slot.Blank
        }
    }
    val special = pageNumber <= 2
    val dark = theme != QuranThemeMode.DAY
    val ink = theme.textColor
    val ornament = theme.ornament
    // Odd pages are right-hand pages in a muṣḥaf (it opens from the right), so their
    // binding is on the left; even pages are bound on the right.
    val spineLeft = pageNumber % 2 == 1

    // Geometry is plain left-to-right; the words are placed right to left by hand.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                .drawBehind {
                    if (theme != QuranThemeMode.AMOLED) {
                        // The binding: the page curves away into the spine.
                        val w = 26.dp.toPx()
                        val shade = Color.Black.copy(alpha = if (dark) 0.30f else 0.075f)
                        drawRect(
                            Brush.horizontalGradient(
                                if (spineLeft) listOf(shade, Color.Transparent) else listOf(Color.Transparent, shade),
                                startX = if (spineLeft) 0f else size.width - w,
                                endX = if (spineLeft) w else size.width,
                            ),
                            topLeft = Offset(if (spineLeft) 0f else size.width - w, 0f),
                            size = Size(w, size.height),
                        )
                    }
                },
        ) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer(cacheSize = 0)
            val sideMargin = 15.dp
            val stripH = 26.dp
            // Turned sideways the screen is wider than the page is tall: instead of shrinking a whole page into the
            // height (a tiny strip of text in a sea of margin), the page is set as wide as the screen and scrolls.
            val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val areaW = maxWidth - sideMargin * 2
            val areaH = maxHeight - stripH * 2
            val areaWPx = with(density) { areaW.toPx() }

            // Vertical rhythm: fifteen equal lines; a surah title takes a little more.
            val weights = slots.map { if (it is Slot.Header) HEADER_WEIGHT else 1f }
            val unitH = if (special) areaH / 9.5f else areaH / weights.sum().coerceAtLeast(15f)

            // Page type size, in sp: as wide as the page allows (FIT_EMS covers 89% of all
            // lines without any condensing), and never so tall that diacritics touch.
            val fontSp = remember(areaW, unitH, slots, special) {
                with(density) {
                    val byHeight = if (landscape) Float.MAX_VALUE else unitH.toPx() / LINE_HEIGHT_EMS
                    val byWidth = if (special) {
                        // Pages 1-2: short centred lines, set larger, inside a narrower column.
                        val widest = slots.filterIsInstance<Slot.Line>()
                            .maxOfOrNull { naturalEms(it.items, measurer, density) } ?: 8f
                        areaWPx * 0.80f / widest
                    } else {
                        areaWPx / FIT_EMS
                    }
                    minOf(byWidth, byHeight).toSp().value
                }
            }

            // Portrait: the lines share the height. Landscape: each line is as tall as its type needs and the page scrolls.
            val fixedH = special || landscape
            val lineH = if (landscape) with(density) { fontSp.sp.toDp() } * LINE_HEIGHT_EMS else unitH
            // The page is only as wide as its type needs, centred, so justified lines are not stretched across the screen.
            val pageMaxW = maxWidth

            // The band fades in, so the eye catches it arriving rather than finding it already there.
            val focusIn = remember(focusAyah) { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(focusAyah) { if (focusAyah != null) focusIn.animateTo(1f, androidx.compose.animation.core.tween(700)) }
            val draw = DrawParams(
                ink, ornament, dark, tajweed, hifzSurah, revealed, fading, current, highlight,
                focus = focusAyah, focusColor = ornament.copy(alpha = (if (dark) 0.26f else 0.20f) * focusIn.value),
                wrongAyahs = wrongAyahs, showMistakes = showMistakes,
            )

            Column(
                Modifier
                    .then(if (landscape) Modifier.widthIn(max = pageMaxW).align(Alignment.TopCenter).then(if (flow) Modifier else Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) else Modifier.fillMaxSize()),
            ) {
                // Running head: the surah on the right, the juzʾ on the left.
                RunningHead(
                    right = nameOf(firstSurahOf(lines)).takeIf { it.isNotEmpty() }?.let { "سورة $it" } ?: "",
                    left = "الجزء ${juzOf(pageNumber).toArabic(arabicDigits)}",
                    color = ornament,
                    height = stripH,
                    sideMargin = sideMargin,
                )

                Box(
                    Modifier
                        .then(if (landscape) Modifier.height(lineH * weights.sum() + 8.dp) else Modifier.weight(1f))
                        .fillMaxWidth()
                        .drawBehind {
                            // A fine double rule around the text block, as on the printed page.
                            val i1 = 5.dp.toPx()
                            val i2 = 8.dp.toPx()
                            drawRoundRect(
                                ornament.copy(alpha = 0.55f),
                                topLeft = Offset(i1, 0f), size = Size(size.width - i1 * 2, size.height),
                                cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(1.2.dp.toPx()),
                            )
                            drawRoundRect(
                                ornament.copy(alpha = 0.35f),
                                topLeft = Offset(i2, 3.dp.toPx()), size = Size(size.width - i2 * 2, size.height - 6.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx()), style = Stroke(0.7.dp.toPx()),
                            )
                        },
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = sideMargin, vertical = 4.dp),
                        verticalArrangement = if (special && !landscape) Arrangement.Center else Arrangement.Top,
                    ) {
                        slots.forEachIndexed { i, slot ->
                            val slotModifier = Modifier
                                .fillMaxWidth()
                                .then(if (fixedH) Modifier.height(lineH * weights[i]) else Modifier.weight(weights[i]))
                            when (slot) {
                                is Slot.Header -> Box(slotModifier) {
                                    SurahHeader(nameOf(slot.surah), ink, ornament)
                                }
                                is Slot.Basmala -> Box(slotModifier, contentAlignment = Alignment.Center) { Basmala(ink, fontSp) }
                                Slot.Blank -> Spacer(slotModifier)
                                is Slot.Line -> MushafLine(
                                    items = slot.items,
                                    fontSp = fontSp,
                                    mode = if (special) LineMode.Centre else LineMode.Justify,
                                    stretch = lineMayStretch(slots, i, nextFirst),
                                    availPx = areaWPx,
                                    params = draw,
                                    measurer = measurer,
                                    onAyahTap = onAyahTap,
                                    onWordTap = onWordTap,
                                    modifier = slotModifier,
                                )
                            }
                        }
                    }
                }

                // v2.6.0: the folio strip names the page out of the whole
                // Mushaf — «صفحة ٢٨ من ٦٠٤» — and follows the page as it turns.
                PageNumber("صفحة ${pageNumber.toArabic(arabicDigits)} من ${604.toArabic(arabicDigits)}", ornament, stripH)
            }
        }
    }
}

/** Ems of line width the page size is chosen for (89% of lines fit at this size untouched). */
private const val FIT_EMS = 16.6f

/** A line's height, in ems: the font's ascent + descent (1.76) and a breath. */
private const val LINE_HEIGHT_EMS = 1.95f

/** How much taller than a text line the surah title is. */
private const val HEADER_WEIGHT = 1.35f

/** Smallest space between words, in ems. */
private const val MIN_GAP_EM = 0.12f

/** Space between words on a centred line, in ems. */
private const val NATURAL_GAP_EM = 0.28f

/** Lines may be condensed this much before they are set smaller. */
private const val MAX_CONDENSE = 0.90f

private const val BASMALA = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"

private val INDIC = "٠١٢٣٤٥٦٧٨٩".toList()

private val JUZ_STARTS = intArrayOf(
    1, 22, 42, 62, 82, 102, 121, 142, 162, 182, 201, 222, 242, 262, 282,
    302, 322, 342, 362, 382, 402, 422, 442, 462, 482, 502, 522, 542, 562, 582,
)

internal fun juzOf(page: Int): Int = JUZ_STARTS.indexOfLast { page >= it } + 1

private fun firstSurahOf(lines: List<List<MushafLayout.Run>>): Int =
    lines.firstOrNull { it.isNotEmpty() }?.first()?.surah ?: 1

private fun Int.toArabic(digits: List<Char>): String =
    toString().map { c -> if (c.isDigit()) digits[c.digitToInt()] else c }.joinToString("")

/** One printed word or ornament on a line. [word] is the word's index in its āyah, or one of the KIND_ values. */
private data class Item(val text: String, val surah: Int, val ayah: Int, val word: Int) {
    val isWord get() = word >= 0
}

private const val KIND_MARKER = -1
private const val KIND_RUB = -2
private const val KIND_SAJDA = -3

private sealed interface Slot {
    /** The surah this slot belongs to, or null for an empty line. */
    val surah: Int?

    data class Header(override val surah: Int) : Slot
    data class Basmala(override val surah: Int) : Slot
    data object Blank : Slot { override val surah: Int? = null }
    data class Line(val items: List<Item>) : Slot { override val surah: Int? = items.firstOrNull()?.surah }
}

private enum class LineMode { Justify, Centre }

private class DrawParams(
    val ink: Color,
    val ornament: Color,
    val dark: Boolean,
    val tajweed: Boolean,
    val hifzSurah: Int?,
    val revealed: Set<Int>,
    val fading: Map<Int, Float>,
    val current: Int?,
    val highlight: Color,
    val focus: Pair<Int, Int>? = null,
    val focusColor: Color = Color.Transparent,
    val wrongAyahs: Set<Int> = emptySet(),
    val showMistakes: Boolean = false,
) {
    /** True for a word of a wrongly-recited ayah, while mistakes are shown. */
    fun isWrong(item: Item): Boolean =
        showMistakes && hifzSurah != null && item.isWord &&
            item.surah == hifzSurah && item.ayah in wrongAyahs
}

private fun mushafStyle(sp: Float) = TextStyle(
    fontFamily = MushafFontFamily,
    fontSize = sp.sp,
    textDirection = TextDirection.Rtl,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/**
 * A word laid out for drawing. [width] is the shaped width of the whole word and
 * [left] where its ink starts inside [layout].
 *
 * Why not just `layout.size.width`: a single-line Text is sized from Compose's width
 * estimate, and for an Arabic word split into tajweed colour runs that estimate is too
 * small. The word wrapped inside its own box and the tail was dropped: "وَمِمَّا" drew
 * as "وَمِمَّ", "قَبۡلِكَ" as "قَبۡلِ", "أَلَآ" as "أ". Laying the word out in a fixed,
 * very wide box, left-aligned, and asking the line for its real extent is exact.
 */
private class Laid(val layout: TextLayoutResult, val left: Float, val width: Float)

private fun measureItem(item: Item, sp: Float, params: DrawParams?, measurer: TextMeasurer): Laid {
    // A wrongly-recited word, while mistakes are shown: plain red, no tajweed
    // colours on top of it — the red is the verdict, and a tajweed colour
    // would read as a second one. UNCERTAIN words never reach here: they are
    // never recorded as wrong (see HifzSession), so they are never red.
    val red = params?.isWrong(item) == true
    val text: AnnotatedString = if (red) {
        AnnotatedString(item.text)
    } else if (params != null && params.tajweed && item.isWord) {
        buildAnnotatedString {
            append(item.text)
            Tajweed.annotate(item.text).forEach { span ->
                addStyle(SpanStyle(color = span.rule.colorFor(params.dark)), span.start, span.end)
            }
        }
    } else AnnotatedString(item.text)
    val color = when {
        params == null -> Color.Unspecified
        red -> if (params.dark) Color(0xFFEF9A9A) else Color(0xFFC62828)
        item.isWord -> params.ink
        else -> params.ornament
    }
    val layout = measurer.measure(
        text = text,
        style = mushafStyle(sp).copy(color = color, textAlign = TextAlign.Left),
        overflow = TextOverflow.Visible,
        softWrap = true,
        maxLines = 1,
        // A FIXED width. Given any freedom, Compose sizes the box from its width estimate,
        // which for coloured Arabic runs is too short; the word then wraps inside its own
        // box and maxLines = 1 throws the wrapped tail away.
        constraints = Constraints.fixedWidth(WIDE_BOX_PX),
    )
    val left = layout.getLineLeft(0)
    val right = layout.getLineRight(0)
    return Laid(layout, left, (right - left).coerceAtLeast(0f))
}

/** Room for any single word at any size, so a word is never broken or squeezed while measured. */
private const val WIDE_BOX_PX = 20_000

/** Width of a line at 1 em, with minimum gaps. */
private fun naturalEms(items: List<Item>, measurer: TextMeasurer, density: Density): Float {
    val ref = 20f
    val px = with(density) { ref.sp.toPx() }
    val words = items.sumOf { measureItem(it, ref, null, measurer).width.toDouble() }.toFloat()
    return words / px + MIN_GAP_EM * (items.size - 1).coerceAtLeast(0)
}

/**
 * One line of the page, drawn: every word measured whole, then placed from the right.
 * Justified lines spread their words to both edges; a line too wide for the page is
 * condensed (then, if it must, set smaller) so nothing is ever cut.
 */
@Composable
private fun MushafLine(
    items: List<Item>,
    fontSp: Float,
    mode: LineMode,
    /** False for a line that ends its surah: it keeps its natural width, centred, as in print. */
    stretch: Boolean = true,
    /** The line's width in px: what kashida stretching fills the line to. */
    availPx: Float = 0f,
    params: DrawParams,
    measurer: TextMeasurer,
    onAyahTap: ((Int, Int) -> Boolean)?,
    onWordTap: ((Int, Int, Int) -> Boolean)? = null,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    // Where each word that is actually showing was drawn, filled by the draw pass (so a hidden
    // Hifz word can never be tapped). x from, x to, and the item; a word's box takes in half the
    // gap on each side, so a tap between two words still lands on one of them.
    val hits = remember(items) { ArrayList<Triple<Float, Float, Item>>(items.size) }
    val tap by androidx.compose.runtime.rememberUpdatedState(onAyahTap)
    val wordTap by androidx.compose.runtime.rememberUpdatedState(onWordTap)
    val tapModifier = if (onAyahTap == null && onWordTap == null) Modifier else Modifier.pointerInput(items) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            val x = up.position.x
            val hit = hits.firstOrNull { x >= it.first && x <= it.second }?.third ?: return@awaitEachGesture
            // A word tap first: in word-by-word mode it selects just that word.
            // Anything it does not use (whole-ayah mode, Hifz mode, a rosette)
            // falls through to the ayah tap below.
            if (hit.isWord && wordTap?.invoke(hit.surah, hit.ayah, hit.word) == true) {
                up.consume()
                return@awaitEachGesture
            }
            if (tap?.invoke(hit.surah, hit.ayah) == true) up.consume()
        }
    }
    // Measured once per line and colour scheme. Hifz state is applied in the draw pass.
    // Mistake display is part of the measure: a wrong word is drawn red, so the
    // layout is re-measured when the toggle (or the wrong set) changes.
    // Kashida justification: stretch the line to both edges by lengthening
    // letters, the printed muṣḥaf's way, instead of widening the spaces
    // between words or centring a short line with empty margins both sides.
    val drawItems = remember(items, fontSp, mode, stretch, availPx) {
        if (mode == LineMode.Justify && stretch) stretchLineItems(items, fontSp, measurer, density, availPx) else items
    }
    val laid = remember(drawItems, fontSp, params.tajweed, params.dark, params.ink, params.ornament, params.showMistakes, params.wrongAyahs) {
        drawItems.map { measureItem(it, fontSp, params, measurer) }
    }
    Canvas(modifier.then(tapModifier)) {
        hits.clear()
        if (laid.isEmpty()) return@Canvas
        val em = with(density) { fontSp.sp.toPx() }
        val avail = size.width
        val wordsW = laid.sumOf { it.width.toDouble() }.toFloat()
        val gaps = (laid.size - 1).coerceAtLeast(0)
        val natural = wordsW + gaps * MIN_GAP_EM * em
        // Squeeze factor across the line: condense first, shrink after.
        val fit = if (natural > avail) avail / natural else 1f
        val sx = maxOf(fit, MAX_CONDENSE)
        val shrink = if (fit < MAX_CONDENSE) fit / MAX_CONDENSE else 1f
        val scaleX = sx * shrink
        val scaleY = shrink
        val inkW = wordsW * scaleX

        val shortLine = mode == LineMode.Justify && natural < avail * 0.70f
        val gap = when {
            mode == LineMode.Justify && !shortLine && gaps > 0 -> (avail - inkW) / gaps
            else -> NATURAL_GAP_EM * em * scaleX
        }
        val lineW = inkW + gap * gaps
        var right = when {
            mode == LineMode.Centre || shortLine -> (avail + lineW) / 2f
            else -> avail
        }
        val cy = size.height / 2f
        val p = params
        laid.forEachIndexed { i, word ->
            val item = drawItems[i]
            val layout = word.layout
            val w = word.width * scaleX
            val x = right - w
            right = x - gap

            val inHifz = p.hifzSurah != null && item.surah == p.hifzSurah
            var alpha = if (p.hifzSurah != null && !inHifz) 0.32f else 1f
            if (inHifz && item.word != KIND_RUB) {
                // An āyah's rosette shows once its last word does; words hide until recited.
                val key = if (item.isWord) wordKey(item.ayah, item.word) else null
                val shown = if (key != null) key in p.revealed else true
                if (!shown) return@forEachIndexed
                val remaining = key?.let { p.fading[it] }
                if (remaining != null && remaining > 0f) alpha *= (1f - remaining)
                if (key != null && key == p.current) {
                    val pad = 0.12f * em
                    drawRoundRect(
                        p.highlight,
                        topLeft = Offset(x - pad, cy - layout.size.height * scaleY / 2f),
                        size = Size(w + pad * 2, layout.size.height * scaleY),
                        cornerRadius = CornerRadius(0.25f * em),
                    )
                }
            }
            // The searched-for (or opened) ayah, only where its words show: one continuous band under its words (each word's box
            // reaches half a gap either side, so neighbours meet).
            if (p.focus != null && item.surah == p.focus.first && item.ayah == p.focus.second && item.word != KIND_RUB) {
                val bandH = layout.size.height * scaleY * 0.92f
                drawRect(
                    p.focusColor,
                    topLeft = Offset(x - gap / 2f, cy - bandH / 2f),
                    size = Size(w + gap, bandH),
                )
            }
            // A wrongly-recited ayah, while mistakes are shown: the whole ayah
            // carries a red tint behind its words, rosette included, so the
            // mistake is visible at a glance without opening anything.
            if (p.showMistakes && p.hifzSurah != null && item.surah == p.hifzSurah &&
                item.ayah in p.wrongAyahs && item.word != KIND_RUB
            ) {
                val bandH = layout.size.height * scaleY * 0.92f
                drawRoundRect(
                    Color(0xFFFF5252).copy(alpha = 0.14f),
                    topLeft = Offset(x - gap / 2f, cy - bandH / 2f),
                    size = Size(w + gap, bandH),
                    cornerRadius = CornerRadius(0.25f * em),
                )
            }
            if (item.word != KIND_RUB) hits += Triple(x - gap / 2f, x + w + gap / 2f, item)
            val top = cy - layout.size.height / 2f
            withTransform({ scale(scaleX, scaleY, pivot = Offset(x, cy)) }) {
                drawText(layout, topLeft = Offset(x - word.left, top), alpha = alpha)
            }
        }
    }
}

/** U+0640 ARABIC TATWEEL (kashida): the stroke the printed muṣḥaf lengthens to fill a line. */
private const val TATWEEL = '\u0640'

/** Most tatweels on one insertion point before the word gaps take the rest. */
private const val MAX_TATWEEL_PER_POINT = 6

/** A line is only stretched when it is at least this full already; a shorter line is a genuine end-of-surah line and stays centred. */
private const val MIN_STRETCH_FILL = 0.55f

/** Letters that do not join to the following letter, so no kashida can follow them. */
private val NO_FORWARD_JOIN = setOf(
    'ا', 'أ', 'إ', 'آ', 'ٱ', 'د', 'ذ', 'ر', 'ز', 'و', 'ؤ', 'ة', 'ء', 'ۓ', 'ۃ',
)

/** Letters that do not join from the preceding letter, so no kashida can precede them. */
private val NO_BACKWARD_JOIN = setOf('ا', 'أ', 'إ', 'آ', 'ٱ', 'ء')

private fun isCombiningMark(c: Char): Boolean {
    val t = Character.getType(c)
    return t == Character.NON_SPACING_MARK.toInt() ||
        t == Character.ENCLOSING_MARK.toInt() ||
        t == Character.COMBINING_SPACING_MARK.toInt()
}

/**
 * Insertion offsets in [word] where a tatweel may go: after a forward-joining base
 * letter (and its marks) and before a backward-joining base letter.
 */
private fun stretchPoints(word: String): List<Int> {
    val points = ArrayList<Int>()
    val chars = word.toCharArray()
    var prevBase: Char? = null
    var prevEnd = 0
    var i = 0
    while (i < chars.size) {
        val c = chars[i]
        if (isCombiningMark(c) || c == TATWEEL) { i++; continue }
        if (prevBase != null && prevBase !in NO_FORWARD_JOIN && c !in NO_BACKWARD_JOIN) {
            points.add(prevEnd)
        }
        prevBase = c
        i++
        while (i < chars.size && (isCombiningMark(chars[i]) || chars[i] == TATWEEL)) i++
        prevEnd = i
    }
    return points
}

/**
 * Kashida justification: lengthen a justified line to both edges by stretching
 * letters, the way the printed muṣḥaf does, instead of widening the spaces
 * between words (wide gaps) or centring a short line (empty margins both sides).
 * A line too short to stretch honestly is returned untouched and stays centred.
 */
private fun stretchLineItems(
    items: List<Item>,
    fontSp: Float,
    measurer: TextMeasurer,
    density: Density,
    availPx: Float,
): List<Item> {
    if (items.isEmpty() || availPx <= 0f) return items
    val em = with(density) { fontSp.sp.toPx() }
    val widths = items.map { measureItem(it, fontSp, null, measurer).width }
    val gaps = (items.size - 1).coerceAtLeast(0)
    val natural = widths.sum() + gaps * MIN_GAP_EM * em
    if (natural >= availPx || natural < availPx * MIN_STRETCH_FILL) return items
    val flat = ArrayList<Pair<Int, Int>>()
    items.forEachIndexed { idx, item ->
        if (item.isWord) stretchPoints(item.text).forEach { flat.add(idx to it) }
    }
    if (flat.isEmpty()) return items
    // Per word, the (offset, count) pairs that stretch it, in reading order.
    val counts = Array<MutableList<Pair<Int, Int>>?>(items.size) { null }
    fun buildItem(idx: Int): Item {
        val item = items[idx]
        val ins = counts[idx] ?: return item
        val sb = StringBuilder(item.text)
        ins.filter { it.second > 0 }.sortedByDescending { it.first }
            .forEach { (off, n) -> repeat(n) { sb.insert(off, TATWEEL) } }
        return item.copy(text = sb.toString())
    }
    val result = items.toMutableList()
    val wArr = widths.toMutableList()
    var total = natural
    // Add tatweels one at a time, round-robin over the points, re-measuring
    // the touched word each time: a tatweel's width varies by position, so a
    // single probe estimate under-fills some lines by up to a fifth. Stop
    // just short of the edge; the last tatweel can overshoot slightly.
    val perPoint = IntArray(flat.size)
    var cursor = 0
    var guard = 0
    while (total < availPx - 0.005f * availPx && guard < flat.size * MAX_TATWEEL_PER_POINT) {
        val k = cursor % flat.size
        cursor++
        guard++
        if (perPoint[k] >= MAX_TATWEEL_PER_POINT) continue
        perPoint[k]++
        val (idx, off) = flat[k]
        val list = counts[idx] ?: ArrayList<Pair<Int, Int>>().also { counts[idx] = it }
        val j = list.indexOfFirst { it.first == off }
        if (j >= 0) list[j] = off to (list[j].second + 1) else list.add(off to 1)
        val oldW = wArr[idx]
        result[idx] = buildItem(idx)
        wArr[idx] = measureItem(result[idx], fontSp, null, measurer).width
        total += wArr[idx] - oldW
        // A tatweel that adds nothing in this font is a dead point: never try it again.
        if (wArr[idx] <= oldW) perPoint[k] = MAX_TATWEEL_PER_POINT
    }
    // Trim any overshoot one tatweel at a time from the last point, so the
    // line never needs condensing or shrinking to stay inside the page.
    while (total > availPx) {
        var trimmed = false
        for (idx in items.indices.reversed()) {
            val list = counts[idx] ?: continue
            val j = list.indexOfLast { (_, n) -> n > 0 }
            if (j < 0) continue
            val (off, n) = list[j]
            list[j] = off to (n - 1)
            val oldW = wArr[idx]
            result[idx] = buildItem(idx)
            wArr[idx] = measureItem(result[idx], fontSp, null, measurer).width
            total += wArr[idx] - oldW
            trimmed = true
            break
        }
        if (!trimmed) break
    }
    return result
}

/**
 * A line may be stretched unless it ends its surah: the printed page leaves an
 * end-of-surah line at its natural width. The next content after the line — a
 * surah title, a basmala, or a next page opening a new surah — says so.
 */
private fun lineMayStretch(slots: List<Slot>, i: Int, nextFirst: MushafLayout.Run?): Boolean {
    val nextContent = slots.drop(i + 1).firstOrNull { it !is Slot.Blank }
    if (nextContent is Slot.Header || nextContent is Slot.Basmala) return false
    if (nextContent == null) {
        if (nextFirst == null) return false
        if (nextFirst.ayah == 1 && nextFirst.from == 0) return false
    }
    return true
}

/**
 * Turns the page's fifteen lines into what each one shows.
 *
 * An empty line in the layout is not empty on paper: before a surah it holds the
 * surah's title frame, then (except for al-Fātiḥah and at-Tawbah) the basmala. Empty
 * lines at the foot of a page introduce the surah that begins on the next page.
 */
private fun buildSlots(
    lines: List<List<MushafLayout.Run>>,
    nextPageFirst: MushafLayout.Run?,
    wordsOf: (Int, Int) -> List<String>,
    rub: (Int, Int) -> Boolean,
    sajda: (Int, Int) -> Int,
): List<Slot> = lines.mapIndexed { i, runs ->
    if (runs.isNotEmpty()) {
        val items = buildList {
            runs.forEach { r ->
                val words = wordsOf(r.surah, r.ayah)
                val from = r.from.coerceIn(0, words.size)
                val until = r.until.coerceIn(from, words.size)
                if (from == 0 && until > 0 && rub(r.surah, r.ayah)) add(Item("۞", r.surah, r.ayah, KIND_RUB))
                val sajdaAt = sajda(r.surah, r.ayah)
                for (w in from until until) {
                    add(Item(words[w], r.surah, r.ayah, w))
                    if (w == sajdaAt) add(Item("۩", r.surah, r.ayah, KIND_SAJDA))
                }
                if (until == words.size && words.isNotEmpty()) add(Item(r.ayah.toArabic(INDIC), r.surah, r.ayah, KIND_MARKER))
            }
        }
        if (items.isEmpty()) Slot.Blank else Slot.Line(items)
    } else {
        val j = (i + 1 until lines.size).firstOrNull { lines[it].isNotEmpty() }
        if (j != null) {
            // Empty lines just before a surah's first āyah: title, then basmala.
            val first = lines[j].first()
            val remaining = j - i
            when {
                first.ayah != 1 || first.from != 0 -> Slot.Blank
                first.surah == 1 || first.surah == 9 -> if (remaining == 1) Slot.Header(first.surah) else Slot.Blank
                remaining == 2 -> Slot.Header(first.surah)
                remaining == 1 -> Slot.Basmala(first.surah)
                else -> Slot.Blank
            }
        } else {
            // Empty lines at the foot of the page belong to the surah opening the next one.
            val firstTrailing = lines.indexOfLast { it.isNotEmpty() } + 1
            val next = nextPageFirst
            when {
                next == null || next.ayah != 1 || next.from != 0 -> Slot.Blank
                i == firstTrailing -> Slot.Header(next.surah)
                i == firstTrailing + 1 && next.surah != 1 && next.surah != 9 -> Slot.Basmala(next.surah)
                else -> Slot.Blank
            }
        }
    }
}

@Composable
private fun Basmala(color: Color, fontSp: Float) {
    androidx.compose.material3.Text(
        text = BASMALA,
        style = mushafStyle(fontSp),
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * The surah's title: the illuminated cartouche (an arabesque frame, tinted to the
 * page's ornament colour) with the name in its medallion.
 */
@Composable
private fun SurahHeader(name: String, ink: Color, ornament: Color) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val h = maxHeight * 0.94f
        // The art is 4.2:1; it may stretch to 5.4:1 to span the line, no further.
        val w = minOf(maxWidth, h * 5.4f)
        Box(Modifier.width(w).height(h), contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(R.drawable.surah_header),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ornament),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
            )
            // Never "سورة" on its own.
            if (name.isEmpty()) return@Box
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val title = "سورة $name"
            // Sized to sit inside the medallion (about a third of the frame's width).
            val sp = remember(title, w, h) {
                with(density) {
                    val ref = measurer.measure(
                        title,
                        TextStyle(fontFamily = SurahNameFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp),
                        softWrap = false, maxLines = 1,
                    ).size.width.coerceAtLeast(1)
                    val byWidth = 20f * (w * 0.33f).toPx() / ref
                    val byHeight = (h * 0.42f).toSp().value
                    minOf(byWidth, byHeight)
                }
            }
            androidx.compose.material3.Text(
                text = title,
                fontFamily = SurahNameFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = sp.sp,
                color = ink,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }
    }
}

@Composable
private fun RunningHead(right: String, left: String, color: Color, height: Dp, sideMargin: Dp) {
    Row(
        Modifier.fillMaxWidth().height(height).padding(horizontal = sideMargin + 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(left, color = color, fontSize = 13.sp, fontFamily = SurahNameFontFamily, fontWeight = FontWeight.Bold)
        androidx.compose.material3.Text(right, color = color, fontSize = 13.sp, fontFamily = SurahNameFontFamily, fontWeight = FontWeight.Bold)
    }
}

/** The folio number, between two short rules. */
@Composable
private fun PageNumber(text: String, color: Color, height: Dp) {
    Row(
        Modifier.fillMaxWidth().height(height),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.width(22.dp).height(1.dp)) { drawRect(color.copy(alpha = 0.6f)) }
        androidx.compose.material3.Text(
            text, color = color, fontSize = 14.sp, fontFamily = SurahNameFontFamily, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        Canvas(Modifier.width(22.dp).height(1.dp)) { drawRect(color.copy(alpha = 0.6f)) }
    }
}

/**
 * The whole Qur'an's words, by surah and āyah, plus where the quarter-ḥizb marks and
 * prostrations fall. Parsed once from `quran.json` and `mushaf_marks.json`, off the
 * main thread.
 */
object MushafSource {
    class Data(
        private val words: Map<Long, List<String>>,
        private val names: Map<Int, String>,
        private val rub: Set<Long>,
        private val sajda: Map<Long, Int>,
    ) {
        fun wordsOf(s: Int, a: Int): List<String> = words[key(s, a)].orEmpty()
        fun nameOf(s: Int): String = names[s].orEmpty()
        fun isRub(s: Int, a: Int): Boolean = key(s, a) in rub
        fun sajdaWord(s: Int, a: Int): Int = sajda[key(s, a)] ?: -1
    }

    @Volatile private var data: Data? = null

    fun cached(): Data? = data

    private fun key(s: Int, a: Int): Long = (s.toLong() shl 16) or a.toLong()

    @Synchronized
    fun load(context: Context): Data {
        data?.let { return it }
        val root = JSONArray(context.assets.open("quran.json").bufferedReader().use { it.readText() })
        val words = HashMap<Long, List<String>>(6300)
        val names = HashMap<Int, String>(114)
        for (i in 0 until root.length()) {
            val surah = root.getJSONObject(i)
            val id = surah.getInt("id")
            names[id] = surah.getString("name")
            val verses = surah.getJSONArray("verses")
            for (v in 0 until verses.length()) {
                val verse = verses.getJSONObject(v)
                words[key(id, verse.getInt("id"))] = words(verse.getString("text"))
            }
        }
        val rub = HashSet<Long>()
        val sajda = HashMap<Long, Int>()
        runCatching {
            val marks = JSONObject(context.assets.open("mushaf_marks.json").bufferedReader().use { it.readText() })
            val r = marks.getJSONArray("rub")
            for (i in 0 until r.length()) {
                val (s, a) = r.getString(i).split(":").map { it.toInt() }
                rub += key(s, a)
            }
            val sj = marks.getJSONArray("sajda")
            for (i in 0 until sj.length()) {
                val e = sj.getJSONArray(i)
                sajda[key(e.getInt(0), e.getInt(1))] = e.getInt(2)
            }
        }
        return Data(words, names, rub, sajda).also { data = it }
    }

    /** Ornaments the renderer draws itself are stripped, so they never appear twice. */
    fun words(text: String): List<String> =
        text.replace(Regex("[\\{\\}\\(\\)\\[\\]﴿﴾۝۞۩\\u06DD\\u06DE\\uFD3E\\uFD3F]"), "")
            .replace(Regex("[\\s\\d٠-٩\\u200E\\u200F\\u200C]+$"), "")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
}
