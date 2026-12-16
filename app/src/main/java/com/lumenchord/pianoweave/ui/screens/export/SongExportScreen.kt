package com.lumenchord.pianoweave.ui.screens.export

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The furthest an export moves the music: an octave each way, as the piano roll's transposition. */
private const val MAX_TRANSPOSE = 12
/** The widest a page is drawn, in pixels: sharp enlarged on any screen, a few MB each, and only the ones seen. */
private const val MAX_PAGE_PIXELS = 1_800
private const val MAX_ZOOM = 4f
/** The choices beside the page, where the screen is wider than high. */
private val SIDE_WIDTH = 280.dp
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
            is SongToExport.Ready -> {
                // Matched to the notes once, away from the screen
                withContext(Dispatchers.Default) { read.song.isApproximate(format) }
                ready = read.song
            }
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
        val theme = LocalAppTheme.current
        val save: @Composable (Modifier) -> Unit = { modifier ->
            val spoken = stringResource(if (format == SheetExportFormat.MUSICXML) R.string.export_save_musicxml else R.string.export_save_pdf)
            AccentButton(
                onClick = { onExport(options) },
                enabled = ready != null && problem == null,
                modifier = modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken },
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primaryColor, contentColor = if (theme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary),
                contentPadding = PaddingValues(horizontal = 18.dp)
            ) {
                Icon(Icons.Default.Download, null, Modifier.size(18.dp))
                Text(stringResource(if (format == SheetExportFormat.MUSICXML) R.string.export_save_short_musicxml else R.string.export_save_short), Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false)
            }
        }
        val title = stringResource(if (isChords) R.string.export_chord_chart_title else R.string.export_sheet_title)
        val settings: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val from = ready
                if (from != null) {
                    val hasLyrics = from.hasLyrics && format != SheetExportFormat.MUSICXML
                    // The lyrics and where the chords stand by them, one choice; without lyrics, nothing to choose
                    val lyricsControl: @Composable () -> Unit = {
                        val places = if (isChords && from.isMetered) ChordPosition.entries else listOf(null)
                        Segments(listOf(false to null) + places.map { true to it }, if (lyrics) true to position.takeIf { places.size > 1 } else false to null, stringResource(R.string.lyrics_setting),
                            label = { (isOn, place) -> stringResource(if (!isOn) R.string.export_no_lyrics else when (place) { null -> R.string.lyrics_setting; ChordPosition.BESIDE -> R.string.export_beside; ChordPosition.ABOVE -> R.string.export_above }) },
                            spoken = { (isOn, place) -> stringResource(if (!isOn) R.string.export_no_lyrics else when (place) { null -> R.string.lyrics_setting; ChordPosition.BESIDE -> R.string.chords_beside; ChordPosition.ABOVE -> R.string.chords_above }) }) { (isOn, place) ->
                            if (isOn && !lyrics && from.isApproximate(format)) Toast.makeText(context, R.string.lyrics_approximate, Toast.LENGTH_LONG).show()
                            lyrics = isOn
                            place?.let { position = it }
                        }
                    }
                    JustifiedRows(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 720.dp).fillMaxWidth(), gap = 8.dp) {
                        if (hasLyrics) lyricsControl()
                        if (isChords && !hasLyrics) ChordNames(simple) { simple = it }
                        TransposeStepper(semitones, MAX_TRANSPOSE, from.shortKey(semitones), from.key(context, semitones)) { semitones = it }
                        if (isChords && hasLyrics) ChordNames(simple) { simple = it }
                        if (isChords && from.hasRepeats) Segments(listOf(false, true), foldRepeats, stringResource(R.string.chords_repeats),
                            label = { stringResource(if (it) R.string.export_repeats_short else R.string.export_repeats_all) },
                            spoken = { stringResource(if (it) R.string.chords_repeats_name else R.string.chords_repeats_full) }) { foldRepeats = it }
                    }
                    // Its line is kept while it has nothing to say, so the page above stays as it is
                    if (from.isApproximate(format)) Note(stringResource(R.string.lyrics_approximate), isShown = lyrics)
                    // A file for each level; the preview shows the first
                    val shown = levels.firstOrNull()?.second
                    if (!isChords && levels.size > 1 && shown != null) Note(stringResource(R.string.export_levels_note, levels.size, shown))
                    if (format == SheetExportFormat.MUSICXML) Note(stringResource(R.string.export_musicxml_note))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Preview(pages, pager, problem, isWide = true, onRetry = { tries++ }, onEnlarge = { isEnlarged = true }, modifier = Modifier.fillMaxSize().padding(vertical = 4.dp))
                    BackButton(onClose, Modifier.padding(4.dp))
                }
                Column(Modifier.width(SIDE_WIDTH).fillMaxHeight().padding(end = 12.dp, bottom = 10.dp)) {
                    Titles(title, song.metadata.title, Modifier.fillMaxWidth().padding(vertical = 10.dp))
                    settings(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()))
                    save(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            } else {
                val most = maxHeight * 0.3f
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        BackButton(onClose)
                        Titles(title, song.metadata.title, Modifier.weight(1f).padding(horizontal = 4.dp))
                        save(Modifier)
                    }
                    Preview(pages, pager, problem, isWide = false, onRetry = { tries++ }, onEnlarge = { isEnlarged = true }, modifier = Modifier.weight(1f).fillMaxWidth())
                    settings(Modifier.fillMaxWidth().heightIn(min = 108.dp, max = most).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp))
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            pages?.takeIf { isEnlarged }?.let { Enlarged(it, pager) { isEnlarged = false } }
        }
    }
}

@Composable
private fun ChordNames(simple: Boolean, onChange: (Boolean) -> Unit) = Segments(listOf(false, true), simple, stringResource(R.string.chords_names),
    label = { stringResource(if (it) R.string.chords_names_simple else R.string.chords_names_full) }, onSelect = onChange)

@Composable
private fun BackButton(onClose: () -> Unit, modifier: Modifier = Modifier) = IconButton(onClick = onClose, modifier = modifier) {
    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.export_back), tint = MaterialTheme.colorScheme.onBackground)
}

@Composable
private fun Titles(title: String, song: String, modifier: Modifier) = Column(modifier) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
    Text(song, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A quiet line under the choices; hidden ([isShown] false), its room is kept. */
@Composable
private fun Note(text: String, isShown: Boolean = true) = Text(
    text, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), fontSize = 11.sp, lineHeight = 14.sp, textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth().then(if (isShown) Modifier else Modifier.alpha(0f).clearAndSetSemantics { })
)

/** The pages as they will be printed, one at a time, each whole and as large as fits, with its number; or why there are none. */
@Composable
private fun Preview(pages: PdfPages?, pager: PagerState, problem: String?, isWide: Boolean, onRetry: () -> Unit, onEnlarge: () -> Unit, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            problem != null -> Column(Modifier.widthIn(max = 420.dp).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(problem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
                OutlinedButton(onClick = onRetry, shape = PillShape) { Text(stringResource(R.string.export_retry)) }
            }
            pages == null -> CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            else -> {
                // The number beside the page where there is room, else on a line of its own under it
                val ink = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    ZoomablePages(pages, pager, margin = 8.dp, onTap = onEnlarge, modifier = Modifier.weight(1f).fillMaxWidth(), tapLabel = stringResource(R.string.export_enlarge))
                    if (!isWide) PageNumber(pager.currentPage + 1, pages.count, ink, Modifier.padding(top = 2.dp))
                }
                if (isWide) PageNumber(pager.currentPage + 1, pages.count, ink, Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 8.dp))
            }
        }
    }
}

@Composable
private fun PageNumber(page: Int, count: Int, color: Color, modifier: Modifier) {
    val spoken = stringResource(R.string.export_page_of, page, count)
    Text("$page / $count", modifier.semantics { contentDescription = spoken }, fontSize = 12.sp, lineHeight = 16.sp, color = color)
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

/** The pages over the whole screen, to read: closed by a tap or back. */
@Composable
private fun Enlarged(pages: PdfPages, pager: PagerState, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xFF202020)).windowInsetsPadding(WindowInsets.safeDrawing)) {
        ZoomablePages(pages, pager, margin = 0.dp, onTap = onClose, modifier = Modifier.fillMaxSize(), tapLabel = stringResource(R.string.export_close_page))
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape)) {
            Icon(Icons.Default.Close, stringResource(R.string.export_close_page), tint = Color.White)
        }
        PageNumber(pager.currentPage + 1, pages.count, Color.White,
            Modifier.align(Alignment.BottomCenter).padding(8.dp).background(Color.Black.copy(alpha = 0.55f), PillShape).padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

/** Pages to swipe through, each whole and [margin] from the edges, pinched or double-tapped larger; a page's zoom stays while its choices change. */
@Composable
private fun ZoomablePages(pages: PdfPages, pager: PagerState, margin: Dp, onTap: () -> Unit, modifier: Modifier, tapLabel: String) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(pager.currentPage) { zoom = 1f; pan = Offset.Zero }
    val tap by rememberUpdatedState(onTap)
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val width = minOf(maxWidth - margin * 2, (maxHeight - margin) * PAGE_RATIO).coerceAtLeast(1.dp)
        val density = LocalDensity.current
        val space = with(density) { Offset(maxWidth.toPx(), maxHeight.toPx()) }
        val paper = with(density) { Offset(width.toPx(), width.toPx() / PAGE_RATIO) }
        fun within(at: Offset, zoom: Float): Offset {
            val x = ((paper.x * zoom - space.x) / 2).coerceAtLeast(0f)
            val y = ((paper.y * zoom - space.y) / 2).coerceAtLeast(0f)
            return Offset(at.x.coerceIn(-x, x), at.y.coerceIn(-y, y))
        }
        val state = rememberTransformableState { by, move, _ ->
            val next = (zoom * by).coerceIn(1f, MAX_ZOOM)
            pan = within(pan * (next / zoom) + move, next)
            zoom = next
        }
        // Drawn sharp enough for the zoom, once it has been used
        val sharper = if (zoom > 1f) 2.5f else 1f
        HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 12.dp, userScrollEnabled = zoom == 1f) { number ->
            val description = stringResource(R.string.export_page_preview, number + 1, pages.count)
            Box(
                Modifier
                    .fillMaxSize()
                    .transformable(state, canPan = { zoom > 1f })
                    .pointerInput(space, paper) {
                        detectTapGestures(
                            onTap = { tap() },
                            onDoubleTap = { at ->
                                if (zoom > 1f) { zoom = 1f; pan = Offset.Zero } else {
                                    zoom = 2.5f
                                    pan = within(Offset(space.x / 2 - at.x, space.y / 2 - at.y) * zoom, zoom)
                                }
                            }
                        )
                    }
                    .semantics { contentDescription = description; onClick(tapLabel) { tap(); true } },
                contentAlignment = Alignment.Center
            ) {
                Page(pages, number, width, Modifier
                    .graphicsLayer { if (number == pager.currentPage) { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y } }
                    .shadow(4.dp), sharper = if (number == pager.currentPage) sharper else 1f)
            }
        }
    }
}
