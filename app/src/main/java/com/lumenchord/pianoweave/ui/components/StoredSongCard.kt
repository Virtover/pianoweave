package com.lumenchord.pianoweave.ui.components

import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.BorderStroke
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.foundation.layout.width
import com.lumenchord.pianoweave.api.TranscriptionMode
import com.lumenchord.pianoweave.api.isUploadSourceKey
import com.lumenchord.pianoweave.api.Clip
import com.lumenchord.pianoweave.api.describe
import com.lumenchord.pianoweave.api.libraryKeyClip
import com.lumenchord.pianoweave.api.libraryKeyMode
import com.lumenchord.pianoweave.api.sourceOfLibraryKey
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PictureAsPdf
import com.lumenchord.pianoweave.ui.viewmodel.SheetExportFormat
import com.lumenchord.pianoweave.R
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.ui.viewmodel.transpositionWords
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.StepSlider
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.SubcomposeAsyncImage
import com.lumenchord.pianoweave.api.VideoMetadata
import com.lumenchord.pianoweave.api.formatDuration
import com.lumenchord.pianoweave.midi.ExportState
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme

@Composable
fun StoredSongCard(
    song: StoredMidi,
    exportState: ExportState,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    /** Null for songs whose details come from their source link. */
    onEditDetails: (() -> Unit)? = null,
    /**
     * Exports the song's sheet music as a format, moved some semitones from its key; null hides it (a server that
     * can't make sheet music).
     */
    onExportSheet: ((SheetExportFormat, Int, Boolean) -> Unit)? = null,
    /** The transposition an export starts at: the one the songs are played in. */
    sheetTranspose: Int = 0,
    lyricsInSheet: Boolean = true,
    lyricsInChords: Boolean = true
) {
    val room = rememberWindowRoom()
    val isShort = room.isShort
    val metadata = song.metadata
    val details = remember(metadata.author, metadata.duration) { songDetails(metadata) }

    val shape = RoundedCornerShape(16.dp)
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Box {
            ArtBackdrop(thumbnailUrl = metadata.thumbnail, alpha = 0.22f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SongThumbnail(
                    thumbnailUrl = metadata.thumbnail,
                    size = if (isShort) 40.dp else 48.dp
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = metadata.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isShort) 14.sp else 15.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // The piano, ensemble and arrangement versions of one link share a title; the tag tells them apart
                        song.madeAs?.let { mode ->
                            SongModeTag(mode, compact = !room.isWide, clip = song.videoUrl.libraryKeyClip)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = details ?: "MIDI file",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                ExportStatusIcon(exportState)

                SongMenu(
                    songTitle = metadata.title,
                    exportState = exportState,
                    onExport = onExport,
                    onDelete = onDelete,
                    onEditDetails = onEditDetails,
                    onExportSheet = onExportSheet,
                    sheetTranspose = sheetTranspose,
                    lyricsInSheet = lyricsInSheet,
                    lyricsInChords = lyricsInChords
                )
            }
        }
    }
}

/**
 * What the server made of the song, for songs it made: links, uploads and recordings. Null for imported
 * MIDI files and cloud copies whose source is unknown, which are neither.
 */
internal val StoredMidi.madeAs: TranscriptionMode?
    get() {
        val source = videoUrl.sourceOfLibraryKey
        val fromServer = source.startsWith("http://") || source.startsWith("https://") || source.isUploadSourceKey
        return if (fromServer) videoUrl.libraryKeyMode else null
    }

/**
 * Marks a song as a piano transcription, an ensemble or an (old) arrangement. [compact] (portrait, where the details line is
 * short) shows the icon only; the name is still read out by screen readers. A song of a part ([clip]) shows its
 * range beside the name, or a scissors when compact.
 */
@Composable
internal fun SongModeTag(mode: TranscriptionMode, compact: Boolean, clip: Clip? = null) {
    val accent = MaterialTheme.colorScheme.secondary
    val name = when (mode) {
        TranscriptionMode.Arrangement -> "Arrangement"
        TranscriptionMode.Ensemble -> "Ensemble"
        TranscriptionMode.Transcription -> "Piano"
    }
    val label = clip?.let { "$name, part ${it.describe()}" } ?: name
    Row(
        modifier = Modifier
            .clip(PillShape)
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 2.dp else 1.dp)
            .clearAndSetSemantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            when (mode) {
                TranscriptionMode.Arrangement -> Icons.AutoMirrored.Filled.QueueMusic
                TranscriptionMode.Ensemble -> Icons.Default.LibraryMusic
                TranscriptionMode.Transcription -> Icons.Default.Piano
            },
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(11.dp)
        )
        // Compact keeps the author's room: a part is a small scissors there, its range is read out
        if (compact && clip != null) {
            Spacer(Modifier.width(3.dp))
            Icon(Icons.Default.ContentCut, contentDescription = null, tint = accent, modifier = Modifier.size(10.dp))
        }
        if (!compact) {
            Spacer(Modifier.width(3.dp))
            Text(
                text = clip?.let { "$name · ${it.describe()}" } ?: name,
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/** "Artist · 3:45", leaving out whatever is unknown; null if nothing is known. */
internal fun songDetails(metadata: VideoMetadata): String? {
    val author = metadata.author.takeIf { it.isNotBlank() && it != "Unknown" }
    val duration = metadata.duration.takeIf { it > 0f }?.let { formatDuration(it) }
    return listOfNotNull(author, duration).joinToString(" · ").ifEmpty { null }
}

@Composable
internal fun SongThumbnail(thumbnailUrl: String, size: Dp) {
    val shape = RoundedCornerShape(8.dp)
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }

    Box(modifier = Modifier.size(size).clip(shape)) {
        if (thumbnailUrl.isBlank()) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = smallThumbnailUrl(thumbnailUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                loading = { fallback() },
                error = { fallback() },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Shows export progress next to the menu; nothing while idle. */
@Composable
private fun ExportStatusIcon(exportState: ExportState) {
    when (exportState) {
        ExportState.Idle -> Unit
        ExportState.Exporting -> CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp
        )
        ExportState.Done -> Icon(
            Icons.Default.CheckCircle,
            contentDescription = "Saved to Downloads",
            tint = LocalAppTheme.current.successColor,
            modifier = Modifier.size(18.dp)
        )
        ExportState.Failed -> Icon(
            Icons.Default.ErrorOutline,
            contentDescription = "Export failed",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SongMenu(
    songTitle: String,
    exportState: ExportState,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onEditDetails: (() -> Unit)?,
    onExportSheet: ((SheetExportFormat, Int, Boolean) -> Unit)?,
    sheetTranspose: Int,
    lyricsInSheet: Boolean,
    lyricsInChords: Boolean
) {
    var expanded by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var sheetFormat by remember { mutableStateOf<SheetExportFormat?>(null) }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = "More options for $songTitle",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val accent = MaterialTheme.colorScheme.secondary
        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 220.dp, max = 280.dp),
            // Which song the actions apply to, since the menu covers part of the list
            heading = songTitle,
            headingIsName = true
        ) {
            if (onEditDetails != null) {
                AppMenuItem(
                    text = "Edit details",
                    icon = Icons.Default.Edit,
                    tint = accent,
                    onClick = {
                        expanded = false
                        onEditDetails()
                    }
                )
            }
            AppMenuItem(
                text = if (exportState == ExportState.Failed) "Retry saving to Downloads" else "Save to Downloads",
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                tint = accent,
                enabled = exportState != ExportState.Exporting,
                onClick = {
                    expanded = false
                    showExportDialog = true
                }
            )
            if (onExportSheet != null) {
                // White A4 pages whatever the app's theme; MusicXML for notation programs
                SheetExportFormat.entries.forEach { format ->
                    AppMenuItem(
                        text = if (format == SheetExportFormat.CHORDS) stringResource(R.string.export_chord_chart)
                            else "Export sheet music (${format.title})",
                        icon = if (format == SheetExportFormat.MUSICXML) Icons.Default.LibraryMusic else Icons.Default.PictureAsPdf,
                        tint = accent,
                        onClick = {
                            expanded = false
                            sheetFormat = format
                        }
                    )
                }
            }
            // Set apart, so it isn't hit while reaching for the others
            AppMenuDivider()
            AppMenuItem(
                text = "Delete",
                icon = Icons.Default.Delete,
                tint = MaterialTheme.colorScheme.error,
                textColor = MaterialTheme.colorScheme.error,
                onClick = {
                    expanded = false
                    onDelete()
                }
            )
        }
    }

    val format = sheetFormat
    if (format != null && onExportSheet != null) {
        SheetExportDialog(
            songTitle = songTitle,
            format = format,
            initialTranspose = sheetTranspose,
            initialLyrics = if (format == SheetExportFormat.CHORDS) lyricsInChords else lyricsInSheet,
            onConfirm = { semitones, lyrics ->
                sheetFormat = null
                onExportSheet(format, semitones, lyrics)
            },
            onDismiss = { sheetFormat = null }
        )
    }

    if (showExportDialog) {
        ExportConfirmationDialog(
            songTitle = songTitle,
            onConfirm = {
                showExportDialog = false
                onExport()
            },
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
fun ExportConfirmationDialog(
    songTitle: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorSurface = MaterialTheme.colorScheme.surface
    val colorPrimary = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = colorPrimary,
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = colorSurface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DialogHeader(
                        title = "Export MIDI File",
                        icon = Icons.AutoMirrored.Filled.DriveFileMove,
                        onClose = onDismiss,
                        titleColor = colorPrimary
                    )

                    val message = if (!songTitle.isNullOrBlank()) {
                        "Do you want to export \"$songTitle\" as a Standard MIDI file (.mid) to your device's Downloads folder?"
                    } else {
                        "Do you want to export this track as a Standard MIDI file (.mid) to your device's Downloads folder?"
                    }

                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 46.dp),
                            shape = PillShape,
                            border = BorderStroke(1.dp, colorSlate),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                        ) {
                            Text(
                                text = "Cancel",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }

                        AccentButton(
                            onClick = onConfirm,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 46.dp),
                            shape = PillShape,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorPrimary,
                                contentColor = if (appTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(
                                text = "Export",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The furthest an export moves the music: an octave each way, as the piano roll's transposition. */
private const val MAX_SHEET_TRANSPOSE = 12

/**
 * Asks which key to export [songTitle]'s sheet music in ([format]): the song's own, or moved up to an octave each
 * way. Starts at [initialTranspose], the key the songs are played in.
 */
@Composable
private fun SheetExportDialog(
    songTitle: String,
    format: SheetExportFormat,
    initialTranspose: Int,
    initialLyrics: Boolean,
    onConfirm: (semitones: Int, lyrics: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorSurface = MaterialTheme.colorScheme.surface
    val colorPrimary = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer
    var semitones by remember { mutableStateOf(initialTranspose.coerceIn(-MAX_SHEET_TRANSPOSE, MAX_SHEET_TRANSPOSE)) }
    var lyrics by remember { mutableStateOf(initialLyrics) }
    val keyText = if (semitones == 0) "Original key" else transpositionWords(semitones).replaceFirstChar { it.uppercase() }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = colorPrimary,
                modifier = Modifier
                    .fillMaxWidth(0.98f)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = colorSurface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DialogHeader(
                        title = if (format == SheetExportFormat.CHORDS) stringResource(R.string.export_chord_chart_title)
                            else "Export sheet music (${format.title})",
                        icon = if (format == SheetExportFormat.MUSICXML) Icons.Default.LibraryMusic else Icons.Default.PictureAsPdf,
                        onClose = onDismiss,
                        titleColor = colorPrimary
                    )
                    Text(
                        text = if (format == SheetExportFormat.CHORDS) stringResource(R.string.export_chord_chart_body, songTitle)
                            else "\"$songTitle\", every difficulty, to your device's Downloads folder. ${format.hint}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Key", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(keyText, style = MaterialTheme.typography.titleSmall, color = colorPrimary)
                        }
                        StepSlider(
                            stepCount = 2 * MAX_SHEET_TRANSPOSE + 1,
                            index = semitones + MAX_SHEET_TRANSPOSE,
                            onIndexChange = { semitones = it - MAX_SHEET_TRANSPOSE },
                            originIndex = MAX_SHEET_TRANSPOSE,
                            labels = listOf(-12, -6, 0, 6, 12).associate { it + MAX_SHEET_TRANSPOSE to if (it > 0) "+$it" else "$it" },
                            accent = colorPrimary,
                            valueDescription = "Key of the sheet music, $keyText"
                        )
                    }
                    // The PDFs only (MusicXML has none): the song's lyrics, where it has them
                    if (format != SheetExportFormat.MUSICXML) Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .toggleable(value = lyrics, role = Role.Switch, onValueChange = { lyrics = it }),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.export_lyrics), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.export_lyrics_help), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = lyrics, onCheckedChange = null,
                            colors = SwitchDefaults.colors(checkedTrackColor = colorPrimary))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 46.dp),
                            shape = PillShape,
                            border = BorderStroke(1.dp, colorSlate),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Center)
                        }
                        AccentButton(
                            onClick = { onConfirm(semitones, lyrics && format != SheetExportFormat.MUSICXML) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 46.dp),
                            shape = PillShape,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorPrimary,
                                contentColor = if (appTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Export", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
