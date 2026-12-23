package com.lumenchord.pianoweave.ui.screens.learn

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.AccentButton
import androidx.compose.foundation.BorderStroke
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.Ink
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.api.Clip
import com.lumenchord.pianoweave.api.TranscriptionMode
import com.lumenchord.pianoweave.api.describe
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.OverlapWarning

/**
 * Asked before a part of a link is made when the library already has an overlapping part (or the whole song) in
 * the same mode: making it again repeats work, and on a billed server pays for it twice. Several parts that don't
 * overlap need no asking.
 */
@Composable
internal fun PartOverlapDialog(warning: OverlapWarning, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val appTheme = LocalAppTheme.current
    val gold = appTheme.primaryColor
    val count = warning.overlapping.size
    val clip = warning.clip?.describe()
    // One whole sentence for each mode and for a part or the whole song, in the singular or the plural
    val headline = plural(
        when (warning.mode) {
            TranscriptionMode.Arrangement -> if (clip != null) R.plurals.overlap_part_arrangement else R.plurals.overlap_song_arrangement
            TranscriptionMode.Ensemble -> if (clip != null) R.plurals.overlap_part_ensemble else R.plurals.overlap_song_ensemble
            TranscriptionMode.Transcription -> if (clip != null) R.plurals.overlap_part_transcription else R.plurals.overlap_song_transcription
        },
        count, clip.orEmpty()
    )

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = gold,
                modifier = Modifier.fillMaxWidth(0.98f).wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = Ink,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DialogHeader(title = str(R.string.overlap_title), icon = Icons.Default.ContentCut, onClose = onDismiss, titleColor = gold)
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink.copy(alpha = 0.85f),
                        lineHeight = 20.sp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        warning.overlapping.forEach { part ->
                            Text(
                                text = "•  " + (part?.describe() ?: str(R.string.overlap_whole_song)),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = gold
                            )
                        }
                    }
                    Text(
                        text = str(R.string.overlap_make_anyway),
                        style = MaterialTheme.typography.bodySmall,
                        color = Ink.copy(alpha = 0.7f)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GrowingButton {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                                shape = PillShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
                            ) {
                                Text(str(R.string.common_cancel), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, textAlign = TextAlign.Center, autoSize = wholeWords(13.sp))
                            }
                        }
                        GrowingButton {
                            AccentButton(
                                onClick = onConfirm,
                                modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = gold,
                                    contentColor = if (appTheme.isLightAccent) Color.Black else Color.White
                                )
                            ) {
                                Text(
                                    text = str(if (warning.mode == TranscriptionMode.Arrangement) R.string.overlap_arrange_anyway else R.string.overlap_transcribe_anyway),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    maxLines = 3,
                                    textAlign = TextAlign.Center,
                                    autoSize = wholeWords(12.sp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
