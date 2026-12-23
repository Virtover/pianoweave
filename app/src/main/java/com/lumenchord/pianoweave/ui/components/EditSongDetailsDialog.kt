package com.lumenchord.pianoweave.ui.components
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str

import android.content.res.Configuration
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme

private const val MAX_TITLE_LENGTH = 120
private const val MAX_ARTIST_LENGTH = 80
internal val PLACEHOLDER_ARTISTS = setOf("Unknown", "Device Storage")

/** Title and artist of a song that has no source link to take them from. */
@Composable
fun EditSongDetailsDialog(
    song: StoredMidi,
    onSave: (title: String, artist: String) -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorSurface = MaterialTheme.colorScheme.surface
    val colorPrimary = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // "Device Storage" is what imports show in place of an artist, not a name to edit.
    val initialArtist = song.metadata.author.takeUnless { it in PLACEHOLDER_ARTISTS }.orEmpty()
    var title by remember(song.file) { mutableStateOf(song.metadata.title) }
    var artist by remember(song.file) { mutableStateOf(initialArtist) }
    val canSave = title.isNotBlank() &&
        (title.trim() != song.metadata.title || artist.trim() != initialArtist)
    val save = { if (canSave) onSave(title, artist) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colorPrimary,
        focusedLabelColor = colorPrimary,
        cursorColor = colorPrimary
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = colorPrimary,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(if (isLandscape) 0.88f else 0.95f)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = colorSurface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(if (isLandscape) 12.dp else 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 10.dp else 14.dp)
                ) {
                    DialogHeader(
                        title = str(R.string.comp_edit_title),
                        icon = Icons.Default.Edit,
                        onClose = onDismiss,
                        titleColor = colorPrimary
                    )

                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            TitleField(
                                title = title,
                                onTitleChange = { title = it.take(MAX_TITLE_LENGTH) },
                                fieldColors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            ArtistField(
                                artist = artist,
                                onArtistChange = { artist = it.take(MAX_ARTIST_LENGTH) },
                                onSave = save,
                                fieldColors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        TitleField(
                            title = title,
                            onTitleChange = { title = it.take(MAX_TITLE_LENGTH) },
                            fieldColors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ArtistField(
                            artist = artist,
                            onArtistChange = { artist = it.take(MAX_ARTIST_LENGTH) },
                            onSave = save,
                            fieldColors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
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
                            Text(
                                text = str(R.string.common_cancel),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                autoSize = wholeWords(13.sp)
                            )
                        }

                        AccentButton(
                            onClick = save,
                            enabled = canSave,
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
                                text = str(R.string.common_save),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                autoSize = wholeWords(13.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleField(
    title: String,
    onTitleChange: (String) -> Unit,
    fieldColors: TextFieldColors,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = title,
        onValueChange = onTitleChange,
        label = { Text(str(R.string.comp_edit_label_title)) },
        singleLine = true,
        isError = title.isBlank(),
        supportingText = if (title.isBlank()) {
            { Text(str(R.string.comp_edit_title_required)) }
        } else null,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next
        ),
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors,
        modifier = modifier
    )
}

@Composable
private fun ArtistField(
    artist: String,
    onArtistChange: (String) -> Unit,
    onSave: () -> Unit,
    fieldColors: TextFieldColors,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = artist,
        onValueChange = onArtistChange,
        label = { Text(str(R.string.comp_edit_label_artist)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onSave() }),
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors,
        modifier = modifier
    )
}

