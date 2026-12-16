package com.lumenchord.pianoweave.ui.screens.export

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.sheet.ChordPosition
import com.lumenchord.pianoweave.sheet.PdfPages
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.SettingToggleRow
import com.lumenchord.pianoweave.ui.components.rememberWindowRoom
import android.widget.Toast
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.ApproximateLyricsNote
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.PillChoice
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.Setting
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.SheetExportFormat
import com.lumenchord.pianoweave.ui.viewmodel.SongExportOptions
import com.lumenchord.pianoweave.ui.viewmodel.SongForExport
import com.lumenchord.pianoweave.ui.viewmodel.SongToExport
import com.lumenchord.pianoweave.ui.viewmodel.exportLevels
import com.lumenchord.pianoweave.ui.viewmodel.shownLevel
import com.lumenchord.pianoweave.ui.viewmodel.songToExportImpl
import com.lumenchord.pianoweave.ui.viewmodel.transpositionWords
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The furthest an export moves the music: an octave each way, as the piano roll's transposition. */
private const val MAX_TRANSPOSE = 12
/** The widest a page is drawn, in pixels: sharp enlarged on any screen, a few MB each, and only the ones seen. */
private const val MAX_PAGE_PIXELS = 1_800
private const val MAX_ZOOM = 4f
private const val PAGE_RATIO = PdfPages.WIDTH.toFloat() / PdfPages.HEIGHT

/**
 * What an export of [song] as [format] will look like, page by page as the file prints it, and what there is to choose
 * for it. Everything starts as the song is shown now and changes this export alone, never the views.
 */
@Composable
fun SongExportScreen(
    viewModel: PianoWeaveViewModel,
    song: StoredMidi,
    format: SheetExportFormat,
    onExport: (SongExportOptions) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val isChords = format == SheetExportFormat.CHORDS
    var semitones by rememberSaveable { mutableIntStateOf(viewModel.transposeOffset.coerceIn(-MAX_TRANSPOSE, MAX_TRANSPOSE)) }
    var lyrics by rememberSaveable { mutableStateOf(if (isChords) viewModel.showLyricsInChords else viewModel.showLyricsInSheet) }
    var position by rememberSaveable { mutableStateOf(viewModel.chordPosition) }
    var simple by rememberSaveable { mutableStateOf(viewModel.isChordChartSimple) }
    var foldRepeats by rememberSaveable { mutableStateOf(viewModel.isChordChartFoldingRepeats) }
    val options = SongExportOptions(semitones, lyrics && format != SheetExportFormat.MUSICXML, position, simple, foldRepeats)

    // The song read once; its pages set again with every choice, the ones before kept on screen until then
    var ready by remember { mutableStateOf<SongForExport?>(null) }
    var levels by remember { mutableStateOf<List<Pair<String?, String?>>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    LaunchedEffect(song.file, format, tries) {
        problem = null
        val found = withContext(Dispatchers.IO) { runCatching { exportLevels(song) }.getOrDefault(listOf(null to null)) }
        levels = found
        val first = if (isChords) withContext(Dispatchers.IO) { shownLevel(context, song) } to null else found.first()
        when (val read = viewModel.songToExportImpl(context, song, first.first, format, first.second)) {
            is SongToExport.Ready -> ready = read.song
            is SongToExport.Problem -> problem = read.message
        }
    }
    var pages by remember { mutableStateOf<PdfPages?>(null) }
    LaunchedEffect(ready, options) {
        val from = ready ?: return@LaunchedEffect
        try {
            pages = withContext(Dispatchers.Default) { from.pages(context, format, options).also { it.count } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = "The sheet music couldn't be prepared: ${e.javaClass.simpleName}"
        } catch (e: OutOfMemoryError) {
            problem = "This song's sheet music is too large to export on this device."
        }
    }
    val pager = rememberPagerState { pages?.count ?: 1 }
    var isEnlarged by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (isEnlarged) isEnlarged = false else onClose() },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // The app runs without system bars; a dialog window brings them back unless told otherwise
        val view = LocalView.current
        LaunchedEffect(view) {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }
        val room = rememberWindowRoom()
        val preview: @Composable (Modifier) -> Unit = { modifier ->
            Preview(pages, pager, problem, onRetry = { tries++ }, onEnlarge = { isEnlarged = true }, modifier = modifier)
        }
        val settings: @Composable ColumnScope.() -> Unit = {
            val from = ready
            if (from != null) {
                if (isChords && lyrics && from.hasLyrics && from.isMetered) Setting(stringResource(R.string.chords_position)) {
                    PillChoice(ChordPosition.entries, position, { stringResource(if (it == ChordPosition.BESIDE) R.string.chords_beside else R.string.chords_above) }) { position = it }
                }
                if (from.hasLyrics && format != SheetExportFormat.MUSICXML)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val isApproximate = !isChords && from.sheetLyrics?.isMatched == false
                        SettingToggleRow(stringResource(R.string.lyrics_setting), null, lyrics, {
                            lyrics = it
                            if (it && isApproximate) Toast.makeText(context, R.string.lyrics_approximate, Toast.LENGTH_LONG).show()
                        })
                        if (lyrics && isApproximate) ApproximateLyricsNote()
                    }
                if (isChords) Setting(stringResource(R.string.chords_names)) {
                    PillChoice(listOf(false, true), simple, { stringResource(if (it) R.string.chords_names_simple else R.string.chords_names_full) }) { simple = it }
                }
                if (isChords && from.hasRepeats) Setting(stringResource(R.string.chords_repeats)) {
                    PillChoice(listOf(false, true), foldRepeats, { stringResource(if (it) R.string.chords_repeats_name else R.string.chords_repeats_full) }) { foldRepeats = it }
                }
                Transpose(semitones, { from.key(context, it) }) { semitones = it }
                // A file for each level; the preview shows the first
                val shown = levels.firstOrNull()?.second
                if (!isChords && levels.size > 1 && shown != null) Note(stringResource(R.string.export_levels_note, levels.size, shown))
                if (format == SheetExportFormat.MUSICXML) Note(stringResource(R.string.export_musicxml_note))
            }
        }
        val button: @Composable () -> Unit = {
            val theme = LocalAppTheme.current
            AccentButton(
                onClick = { onExport(options) },
                enabled = ready != null && problem == null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primaryColor, contentColor = if (theme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary)
            ) {
                Text(stringResource(if (format == SheetExportFormat.MUSICXML) R.string.export_save_musicxml else R.string.export_save_pdf), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Header(stringResource(if (isChords) R.string.export_chord_chart_title else R.string.export_sheet_title), song.metadata.title, onClose)
                if (room.isWide || room.isLandscape) Row(Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    preview(Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(if (room.isLandscape && room.isLarge) 0.6f else 0.85f).widthIn(max = 420.dp).fillMaxHeight()) {
                        SettingsCard(Modifier.weight(1f), settings)
                        Box(Modifier.padding(top = 12.dp)) { button() }
                    }
                } else Column(Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    preview(Modifier.weight(0.55f).fillMaxWidth())
                    // As high with every choice, so the page above keeps its size
                    SettingsCard(Modifier.padding(top = 10.dp).weight(0.45f), settings)
                    Box(Modifier.padding(top = 12.dp)) { button() }
                }
            }
            pages?.takeIf { isEnlarged }?.let { Enlarged(it, pager) { isEnlarged = false } }
        }
    }
}

@Composable
private fun Header(title: String, song: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.export_back), tint = MaterialTheme.colorScheme.onBackground)
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            Text(song, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SettingsCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.secondaryContainer)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    content = content
)

@Composable
private fun Note(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 16.sp)

/** The key an export is written in: down or up a semitone at a time, and back to the song's own. */
@Composable
private fun Transpose(semitones: Int, key: (Int) -> String, onChange: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    @Composable
    fun Step(icon: ImageVector, name: Int, to: Int) = IconButton(
        onClick = { onChange(to) },
        enabled = to in -MAX_TRANSPOSE..MAX_TRANSPOSE,
        modifier = Modifier.size(48.dp).padding(2.dp).border(1.dp, ink.copy(alpha = 0.2f), CircleShape)
    ) { Icon(icon, stringResource(name), tint = ink.copy(alpha = if (to in -MAX_TRANSPOSE..MAX_TRANSPOSE) 1f else 0.3f)) }

    Setting(stringResource(R.string.export_transpose)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Step(Icons.Default.Remove, R.string.export_transpose_down, semitones - 1)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                val own = key(0)
                Text(if (semitones == 0) own else stringResource(R.string.export_key_change, own, key(semitones)), color = ink, fontSize = 15.sp, lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(if (semitones == 0) stringResource(R.string.export_key_original) else transpositionWords(semitones), color = ink.copy(alpha = 0.65f),
                    fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
            }
            Step(Icons.Default.Add, R.string.export_transpose_up, semitones + 1)
        }
        // Its room is kept while there is nothing to go back from
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TextButton(
            onClick = { onChange(0) },
            enabled = semitones != 0,
            modifier = Modifier.alpha(if (semitones == 0) 0f else 1f)
                .then(if (semitones == 0) Modifier.semantics { contentDescription = "" } else Modifier),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) { Text(stringResource(R.string.export_key_back), color = LocalAppTheme.current.primaryColor, fontWeight = FontWeight.Bold, fontSize = 13.sp) } }
    }
}

/** The pages as they will be printed, one at a time, with the page's number under them; or why there are none. */
@Composable
private fun Preview(pages: PdfPages?, pager: PagerState, problem: String?, onRetry: () -> Unit, onEnlarge: () -> Unit, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                problem != null -> Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
                    OutlinedButton(onClick = onRetry, shape = PillShape) { Text(stringResource(R.string.export_retry)) }
                }
                pages == null -> CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
                else -> {
                    val width = minOf(maxWidth - 12.dp, (maxHeight - 10.dp) * PAGE_RATIO)
                    HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 12.dp) { number ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            val description = stringResource(R.string.export_page_preview, number + 1, pages.count)
                            val enlarge = stringResource(R.string.export_enlarge)
                            Page(pages, number, width, Modifier
                                .shadow(4.dp)
                                .clickable(onClickLabel = enlarge, onClick = onEnlarge)
                                .semantics { contentDescription = description })
                        }
                    }
                }
            }
        }
        Text(
            if (pages == null || problem != null) "" else stringResource(R.string.export_page_of, pager.currentPage + 1, pages.count),
            modifier = Modifier.padding(top = 6.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
        )
    }
}

/** Page [number], [width] wide: white paper at once, its ink once drawn, the one before kept until the next is. */
@Composable
private fun Page(pages: PdfPages, number: Int, width: Dp, modifier: Modifier = Modifier, sharper: Float = 1f) {
    var drawn by remember { mutableStateOf<ImageBitmap?>(null) }
    val pixels = with(LocalDensity.current) { (width.toPx() * sharper).toInt() }.coerceIn(1, MAX_PAGE_PIXELS)
    LaunchedEffect(pages, number, pixels) {
        if (number >= pages.count) return@LaunchedEffect
        withContext(Dispatchers.Default) { runCatching { pages.bitmap(number, pixels).asImageBitmap() }.getOrNull() }?.let { drawn = it }
    }
    Box(modifier.size(width, width / PAGE_RATIO).background(Color.White)) {
        drawn?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High) }
    }
}

/** The pages over the whole screen, to read: pinched or double-tapped larger, closed by a tap or back. */
@Composable
private fun Enlarged(pages: PdfPages, pager: PagerState, onClose: () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(pager.currentPage) { zoom = 1f; pan = Offset.Zero }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF202020)).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
        val width = minOf(maxWidth, maxHeight * PAGE_RATIO)
        val density = LocalDensity.current
        val space = with(density) { Offset(maxWidth.toPx(), maxHeight.toPx()) }
        val paper = with(density) { Offset(width.toPx(), width.toPx() / PAGE_RATIO) }
        fun within(at: Offset, zoom: Float): Offset {
            val x = ((paper.x * zoom - space.x) / 2).coerceAtLeast(0f)
            val y = ((paper.y * zoom - space.y) / 2).coerceAtLeast(0f)
            return Offset(at.x.coerceIn(-x, x), at.y.coerceIn(-y, y))
        }
        val state = rememberTransformableState { by, move, _ ->
            zoom = (zoom * by).coerceIn(1f, MAX_ZOOM)
            pan = within(pan * by + move, zoom)
        }
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = zoom == 1f) { number ->
            Box(
                Modifier
                    .fillMaxSize()
                    .transformable(state, canPan = { zoom > 1f })
                    .pointerInput(space) {
                        detectTapGestures(
                            onTap = { onClose() },
                            onDoubleTap = { at ->
                                if (zoom > 1f) { zoom = 1f; pan = Offset.Zero } else {
                                    zoom = 2.5f
                                    pan = within(Offset(space.x / 2 - at.x, space.y / 2 - at.y) * zoom, zoom)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val description = stringResource(R.string.export_page_preview, number + 1, pages.count)
                Page(pages, number, width, Modifier
                    .graphicsLayer { if (number == pager.currentPage) { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y } }
                    .semantics { contentDescription = description }, sharper = 2.5f)
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
            Icon(Icons.Default.Close, stringResource(R.string.export_close_page), tint = Color.White)
        }
        Text(stringResource(R.string.export_page_of, pager.currentPage + 1, pages.count), color = Color.White, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).background(Color.Black.copy(alpha = 0.55f), PillShape).padding(horizontal = 12.dp, vertical = 4.dp))
    }
}
