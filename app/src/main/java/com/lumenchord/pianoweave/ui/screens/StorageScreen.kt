package com.lumenchord.pianoweave.ui.screens

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import com.lumenchord.pianoweave.ui.components.AccentButton
import androidx.compose.ui.graphics.Color
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import android.Manifest
import com.lumenchord.pianoweave.ui.components.OneLineTitle
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.PillShape
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.material.icons.filled.Mic
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.lumenchord.pianoweave.ui.components.rememberWindowRoom
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.lumenchord.pianoweave.midi.ExportState
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.midi.hasEditableDetails
import com.lumenchord.pianoweave.ui.components.quietFieldColors
import com.lumenchord.pianoweave.ui.components.EditSongDetailsDialog
import com.lumenchord.pianoweave.ui.components.CloudSyncDialogs
import com.lumenchord.pianoweave.ui.components.DangerButton
import com.lumenchord.pianoweave.ui.components.PillButton
import com.lumenchord.pianoweave.ui.components.StoredSongCard
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.SheetExportFormat
import com.lumenchord.pianoweave.ui.viewmodel.exportSongSheetMusicToDownloadsImpl
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.plural

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    viewModel: PianoWeaveViewModel,
    songs: List<StoredMidi>,
    onSongsChange: (List<StoredMidi>) -> Unit,
    context: Context,
    onSongSelect: (StoredMidi) -> Unit,
    onDeleteClick: (StoredMidi) -> Unit,
    /** A song's sheet music or chord chart to export: its export screen opens over the app. */
    onExportSheet: (StoredMidi, SheetExportFormat) -> Unit,
    onImportMidi: (Uri) -> Unit,
    importError: String? = null,
    onClearImportError: () -> Unit = {}
) {
    val room = rememberWindowRoom()
    val isLandscape = room.isLandscape
    // Compact sizes only where height is short (phones in landscape), not on a tablet held sideways
    val isShort = room.isShort
    // Two columns of cards where a single one would be a long, mostly empty strip
    val gridColumns = if (room.isLarge && room.isLandscape) 2 else 1
    val appTheme = LocalAppTheme.current

    val colorSurface = MaterialTheme.colorScheme.surface
    val colorGold = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

    var searchQuery by remember { mutableStateOf("") }
    var songPendingDelete by remember { mutableStateOf<StoredMidi?>(null) }
    var songBeingEdited by remember { mutableStateOf<StoredMidi?>(null) }

    songBeingEdited?.let { song ->
        EditSongDetailsDialog(
            song = song,
            onSave = { title, artist ->
                songBeingEdited = null
                viewModel.updateSongDetails(context, song, title, artist)
            },
            onDismiss = { songBeingEdited = null }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val askNotificationPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { onImportMidi(it) }
    }

    val listState = rememberLazyGridState()
    val previousSongsSize = remember { mutableIntStateOf(songs.size) }

    LaunchedEffect(songs.size) {
        if (songs.size > previousSongsSize.intValue) {
            listState.scrollToItem(0)
        }
        previousSongsSize.intValue = songs.size
    }

    // Invalid File Alert Dialog
    importError?.let { errorMsg ->
        Dialog(onDismissRequest = onClearImportError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                DialogSurface(
                    light = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = colorSurface,
                    border = BorderStroke(1.dp, colorSlate)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DialogHeader(
                            title = stringResource(R.string.storage_invalid_file_title),
                            icon = Icons.Default.ErrorOutline,
                            onClose = onClearImportError,
                            titleColor = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 22.sp
                        )
                        AccentButton(
                            onClick = onClearImportError,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp),
                            shape = PillShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorGold,
                                contentColor = if (LocalAppTheme.current.isLightAccent) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text(stringResource(R.string.common_ok), fontWeight = FontWeight.Black, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }

    // Delete confirmation dialog
    songPendingDelete?.let { song ->
        Dialog(onDismissRequest = { songPendingDelete = null }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                DialogSurface(
                    light = colorGold,
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(20.dp),
                    color = colorSurface,
                    border = BorderStroke(1.dp, colorSlate)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DialogHeader(
                            title = stringResource(R.string.storage_delete_title),
                            icon = Icons.Default.Delete,
                            onClose = { songPendingDelete = null },
                            titleColor = colorGold
                        )

                        Text(
                            text = stringResource(R.string.storage_delete_message, song.metadata.title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 22.sp
                        )

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { songPendingDelete = null },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                border = BorderStroke(1.dp, colorSlate),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.common_cancel),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }

                            DangerButton(
                                onClick = {
                                    onDeleteClick(song)
                                    songPendingDelete = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 46.dp),
                                shape = PillShape
                            ) {
                                Text(
                                    text = stringResource(R.string.common_delete),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Cloud Sync Dialogs (confirmation, progress, error)
    CloudSyncDialogs(viewModel = viewModel, context = context)

    val filteredSongs = remember(songs, searchQuery) {
        if (searchQuery.isBlank()) {
            songs
        } else {
            songs.filter {
                it.videoUrl.contains(searchQuery, ignoreCase = true)
                        || it.metadata.title.contains(searchQuery, ignoreCase = true)
                        || it.metadata.author.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    @Composable
    fun AddFromDeviceButton() {
        PillButton(
            onClick = {
                filePickerLauncher.launch(
                    arrayOf(
                        "audio/midi", "audio/x-midi", "application/x-midi",
                        "audio/mid", "audio/sp-midi"
                    )
                )
            },
            icon = Icons.Default.Add,
            text = stringResource(R.string.storage_import),
            height = if (isShort) 32.dp else 36.dp
        )
    }

    // Cloud sync status variables
    val (statusIcon, statusTint, statusText) = when {
        !viewModel.isCloudSyncEnabled -> Triple(
            Icons.Default.CloudOff,
            MaterialTheme.colorScheme.secondary,
            stringResource(R.string.storage_on_device)
        )
        viewModel.hasCloudSyncError -> Triple(
            Icons.Default.ErrorOutline,
            MaterialTheme.colorScheme.error,
            stringResource(R.string.storage_sync_error)
        )
        else -> Triple(
            Icons.Default.Cloud,
            MaterialTheme.colorScheme.secondary,
            stringResource(R.string.storage_online)
        )
    }

    @Composable
    fun CloudStatusBadge() {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = statusTint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = if (viewModel.isCloudSyncEnabled && viewModel.hasCloudSyncError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (viewModel.isCloudSyncEnabled && viewModel.hasCloudSyncError) {
                    Modifier.clickable { viewModel.showCloudSyncErrorDialog = true }
                } else {
                    Modifier
                }
            )
        }
    }

    /** Invites turning sync on; turning it off is a rarely used setting and lives in Settings. */
    @Composable
    fun BackUpToDriveLink() {
        Text(
            text = stringResource(R.string.storage_back_up_to_drive),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = colorGold,
            modifier = Modifier
                .clickable { viewModel.requestTurnOnCloudSync(context) }
                .padding(vertical = 2.dp, horizontal = 2.dp)
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (isShort) 6.dp else 8.dp)
    ) {
        // --- Header Section ---
        if (isLandscape) {
            // Compact Header for Landscape: All-in-one top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = stringResource(R.string.storage_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = libraryTitleColor(),
                        maxLines = 1,
                        autoSize = wholeWords(MaterialTheme.typography.titleLarge.fontSize)
                    )

                    FlowRow(
                        itemVerticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CloudStatusBadge()

                        Text("•", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        Text(
                            text = plural(R.plurals.storage_tracks, songs.size),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            autoSize = wholeWords(11.sp)
                        )

                        if (!viewModel.isCloudSyncEnabled) {
                            Text("•", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            BackUpToDriveLink()
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (viewModel.isCloudSyncEnabled) {
                        IconButton(
                            onClick = { viewModel.refreshCloudSync(context) },
                            enabled = !viewModel.isRefreshingCloud,
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (viewModel.isRefreshingCloud) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.storage_sync_cloud),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    AddFromDeviceButton()
                }
            }
        } else {
            // Portrait Header
            @Composable
            fun Buttons() {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (viewModel.isCloudSyncEnabled) {
                        IconButton(
                            onClick = { viewModel.refreshCloudSync(context) },
                            enabled = !viewModel.isRefreshingCloud,
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (viewModel.isRefreshingCloud) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.storage_sync_cloud),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    AddFromDeviceButton()
                }
            }

            // Beside the title if it keeps (nearly) its size there; else beside the status, under a title of full size
            val titleStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, color = libraryTitleColor())
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val titleSize = with(density) {
                    val title = measurer.measure(stringResource(R.string.storage_title), titleStyle, maxLines = 1).size.width.toDp()
                    val import = measurer.measure(
                        stringResource(R.string.storage_import),
                        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1
                    ).size.width.toDp()
                    // The import button around its word, the refresh button, and a gap after the title; 2 dp for rounding
                    val room = maxWidth - import - 49.dp - (if (viewModel.isCloudSyncEnabled) 38.dp else 0.dp) - 8.dp - 2.dp
                    titleStyle.fontSize * (room / title).coerceAtMost(1f)
                }
                val beside = titleSize.value >= titleStyle.fontSize.value * 0.85f
                Column(verticalArrangement = Arrangement.spacedBy(if (isShort) 6.dp else 8.dp)) {
                    if (beside) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.storage_title),
                                style = titleStyle.copy(fontSize = titleSize),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(1f)
                            )
                            Buttons()
                        }
                    } else {
                        OneLineTitle(text = stringResource(R.string.storage_title), style = titleStyle, minFontSize = 16.sp)
                    }

                    // Portrait Sub-header bar (Status, Track Count & Cloud Sync toggle); in large type the link goes under them
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CloudStatusBadge()

                            Text("•", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            Text(
                                text = plural(R.plurals.storage_tracks, songs.size),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                autoSize = wholeWords(11.sp)
                            )
                        }

                        if (!beside) Buttons()

                        if (!viewModel.isCloudSyncEnabled) BackUpToDriveLink()
                    }
                }
            }
        }

        // --- Compact Search Field ---
        val interactionSource = remember { MutableInteractionSource() }
        // Voice search: the mic shows only where the device has speech input (some have none)
        val voiceSearchIntent = remember {
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                .putExtra(RecognizerIntent.EXTRA_PROMPT, str(R.string.storage_voice_prompt))
        }
        val canSearchByVoice = remember {
            voiceSearchIntent.resolveActivity(context.packageManager) != null
        }
        val voiceSearch = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val heard = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (result.resultCode == Activity.RESULT_OK && !heard.isNullOrEmpty()) searchQuery = heard
        }
        BasicTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isShort) 38.dp else 44.dp),
            interactionSource = interactionSource,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = if (isShort) 13.sp else 14.sp
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
            decorationBox = { innerTextField ->
                OutlinedTextFieldDefaults.DecorationBox(
                    value = searchQuery,
                    innerTextField = innerTextField,
                    enabled = true,
                    singleLine = true,
                    visualTransformation = VisualTransformation.None,
                    interactionSource = interactionSource,
                    placeholder = {
                        Text(
                            stringResource(R.string.storage_search_hint),
                            fontSize = if (isShort) 13.sp else 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            autoSize = wholeWords(if (isShort) 13.sp else 14.sp)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(if (isShort) 16.dp else 18.dp)
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Clear,
                                    contentDescription = stringResource(R.string.storage_clear_search),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else if (canSearchByVoice) {
                        {
                            IconButton(
                                onClick = {
                                    // The system's own speech input: no microphone permission of ours needed
                                    try {
                                        voiceSearch.launch(voiceSearchIntent)
                                    } catch (_: ActivityNotFoundException) {
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Mic,
                                    contentDescription = stringResource(R.string.storage_search_by_voice),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (isShort) 16.dp else 18.dp)
                                )
                            }
                        }
                    } else null,
                    contentPadding = PaddingValues(
                        horizontal = 12.dp,
                        vertical = if (isShort) 2.dp else 6.dp
                    ),
                    container = {
                        OutlinedTextFieldDefaults.Container(
                            enabled = true,
                            isError = false,
                            interactionSource = interactionSource,
                            // The same quiet well as the Transcribe card's link field
                            colors = quietFieldColors(),
                            shape = PillShape
                        )
                    }
                )
            }
        )

        // --- Songs List ---
        if (filteredSongs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (songs.isEmpty()) Icons.Default.LibraryMusic else Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(if (isShort) 42.dp else 56.dp)
                    )
                    Text(
                        text = stringResource(if (songs.isEmpty()) R.string.storage_empty else R.string.storage_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(if (isShort) 6.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    filteredSongs,
                    key = { it.file.absolutePath }
                ) { song ->
                    StoredSongCard(
                        song = song,
                        exportState = viewModel.exportStates[song.file.absolutePath] ?: ExportState.Idle,
                        onExport = {
                            askNotificationPermissionIfNeeded()
                            viewModel.exportLocalSong(context, song)
                        },
                        onDelete = { songPendingDelete = song },
                        modifier = Modifier.clickable { onSongSelect(song) },
                        onEditDetails = if (song.hasEditableDetails) {
                            { songBeingEdited = song }
                        } else null,
                        onExportSheet = { format -> askNotificationPermissionIfNeeded()
                            onExportSheet(song, format) }
                    )
                }
            }
        }
    }
}

/** The Library title: the ink at night; by day the theme's gold, as the deep ink read too heavy there. */
@Composable
private fun libraryTitleColor(): Color {
    val theme = LocalAppTheme.current
    return if (theme.isLight) theme.primaryColor else MaterialTheme.colorScheme.primary
}
