package com.lumenchord.pianoweave.ui.screens.pianoroll

import android.os.SystemClock
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.Songbook
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A page is turned this long before its first line is due, to be read in time; no sooner than the line before has half sounded. */
private const val AHEAD_MS = 1_400L
/** A step of the song's place longer than this, past what playing takes it on meanwhile, is a seek. */
private const val SEEK_MS = 1_000L
private val TURNER_HEIGHT = 52.dp

/**
 * A chart on pages as high as the screen has room for, one under another: a drag settles on
 * a whole page, so every column is seen whole. [pagesIn] puts the chart's items on pages for a height; [key] tells when that changes,
 * and the page then shown is the one with the line the user was at. Playing, a page is turned a little before its first
 * line is due, unless the user turned one by hand: that stays until play or a seek. [held]: the item in hand, whose
 * page is shown and, with the foot of the page [hidden] under a panel, moved clear of it.
 */
@Composable
internal fun ChartPages(
    pagesIn: (height: Float) -> List<List<Songbook.PageColumn>>,
    key: Any,
    /** When the first music from an item on starts, and the item playing at a time. */
    startOf: (item: Int) -> Long,
    itemAt: (ms: Long) -> Int,
    current: () -> Int,
    headMs: () -> Long,
    isPlaying: Boolean,
    held: Int,
    /** Where the item in hand ends in the window, and how far a page is moved up for it. */
    heldBottom: FloatState,
    lift: MutableFloatState,
    hidden: Dp,
    note: List<Int>,
    /** Shows the page and turns it, over the chart; in full screen ([hasTurner]) arrows at the foot do. */
    bar: ChartBar,
    hasTurner: Boolean,
    top: @Composable () -> Unit,
    padding: PaddingValues,
    modifier: Modifier,
    page: @Composable (columns: List<Songbook.PageColumn>) -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    Column(modifier) {
        Box(Modifier.padding(padding)) { top() }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val turner = if (hasTurner || note.isNotEmpty()) TURNER_HEIGHT else 0.dp
            val high = with(density) { (maxHeight - PAGE_TOP - PAGE_FOOT - turner).toPx() }
            val pages = remember(key, high) { pagesIn(high) }
            val shown by rememberUpdatedState(pages)
            val start by rememberUpdatedState(startOf)
            val find by rememberUpdatedState(itemAt)
            val now by rememberUpdatedState(current)
            val head by rememberUpdatedState(headMs)
            fun pageOf(item: Int): Int = shown.indexOfLast { p -> p.first().items.first <= item }.coerceAtLeast(0)
            val pager = rememberPagerState(pageOf(itemAt(headMs()))) { shown.size.coerceAtLeast(1) }
            // The line the user is at: the one playing where it is in sight, else the page's first
            var atMs by remember { mutableLongStateOf(-1L) }
            /** Turned by hand while the song plays: kept there. */
            var isByHand by remember { mutableStateOf(false) }
            val isDragged by pager.interactionSource.collectIsDraggedAsState()
            LaunchedEffect(isDragged) { if (isDragged) isByHand = true }

            LaunchedEffect(pages) {
                if (atMs >= 0) pageOf(find(atMs)).let { if (it != pager.currentPage) pager.scrollToPage(it) }
                snapshotFlow { pager.settledPage to now() }.collect { (p, item) ->
                    val first = shown.getOrNull(p)?.first()?.items?.first ?: return@collect
                    atMs = start(if (item >= 0 && pageOf(item) == p) item else first)
                }
            }
            LaunchedEffect(held) { if (held >= 0) pageOf(held).let { if (it != pager.currentPage) pager.scrollToPage(it) } }
            // A seek, or play: to the place it plays from
            LaunchedEffect(isPlaying) {
                if (isPlaying) isByHand = false
                var last = -1L
                var lastAt = 0L
                snapshotFlow { head() }.collect { ms ->
                    val isSeek = last >= 0 && (ms < last || ms - last > SEEK_MS + 2 * (SystemClock.uptimeMillis() - lastAt) || !isPlaying && ms != last)
                    if (isSeek) isByHand = false
                    if (isSeek && held < 0) pageOf(find(ms)).let { if (it != pager.currentPage) pager.scrollToPage(it) }
                    else if (isPlaying && !isByHand && !pager.isScrollInProgress) {
                        val at = pageOf(find(ms))
                        // The first line of the page after is nearly due
                        val next = shown.getOrNull(at + 1)?.first()?.items?.first
                        val due = next != null && start(next).let { it - ms <= minOf(AHEAD_MS, (it - start(now().coerceAtLeast(0))) / 2) }
                        val to = if (due) at + 1 else at
                        if (to != pager.currentPage) scope.launch { pager.animateScrollToPage(to) }
                    }
                    last = ms
                    lastAt = SystemClock.uptimeMillis()
                }
            }

            LaunchedEffect(bar) { snapshotFlow { pager.currentPage }.collect { bar.page = it } }
            SideEffect {
                bar.pages = pages.size
                bar.onTurn = { by -> isByHand = true; scope.launch { pager.animateScrollToPage((pager.targetPage + by).coerceIn(0, shown.size - 1)) } }
            }
            DisposableEffect(bar) { onDispose { bar.pages = 1 } }

            val divider = songbookColors().box
            // The item in hand clear of the panel over the page's foot
            var foot by remember { mutableFloatStateOf(0f) }
            val hiddenPx = with(density) { hidden.toPx() }
            LaunchedEffect(heldBottom.floatValue, hiddenPx, foot, held) {
                lift.floatValue = if (held < 0 || hiddenPx <= 0f) 0f else (heldBottom.floatValue + with(density) { 28.dp.toPx() } - (foot - hiddenPx)).coerceAtLeast(0f)
            }
            Column(Modifier.fillMaxSize().onGloballyPositioned { foot = it.boundsInWindow().bottom }) {
                VerticalPager(pager, Modifier.weight(1f).fillMaxWidth().clipToBounds(), key = { it }) { number ->
                    val columns = pages.getOrNull(number) ?: return@VerticalPager
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBehind {
                                // Between the columns
                                val x = (padding.calculateLeftPadding(layoutDirection).toPx() + size.width - padding.calculateRightPadding(layoutDirection).toPx()) / 2
                                if (columns.size > 1) drawLine(divider, Offset(x, PAGE_TOP.toPx()), Offset(x, size.height - PAGE_FOOT.toPx()), 1.dp.toPx())
                            }
                            .offset { IntOffset(0, -lift.floatValue.roundToInt()) }
                            .wrapContentHeight(Alignment.Top, unbounded = true)
                            .padding(padding)
                            .padding(top = PAGE_TOP, bottom = PAGE_FOOT)
                    ) { page(columns) }
                }
                if (turner > 0.dp) Row(
                    Modifier.fillMaxWidth().height(TURNER_HEIGHT).padding(padding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.weight(1f)) {
                        if (note.isNotEmpty()) Text(note.map { stringResource(it) }.joinToString(" "), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (hasTurner) Pager(bar)
                    Box(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Over a page (a chorus's frame stands a little out), and under it. */
private val PAGE_TOP = 8.dp
private val PAGE_FOOT = 6.dp
