package com.lumenchord.pianoweave.ui.screens.learn

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.AccentButton
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.components.DialogSurface
import androidx.compose.foundation.BorderStroke
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.api.TranscriptionMode
import com.lumenchord.pianoweave.ui.components.DangerButton
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme

@Composable
internal fun CancelTranscriptionDialog(
    progressPercent: Int,
    isBilledServer: Boolean = false,
    mode: TranscriptionMode = TranscriptionMode.Transcription,
    onConfirmCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorSurface = MaterialTheme.colorScheme.surface
    val colorGold = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

    Dialog(onDismissRequest = onDismiss) {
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
                contentColor = Ink,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DialogHeader(
                        title = when (mode) {
                            TranscriptionMode.Arrangement -> str(R.string.cancel_title_arrangement)
                            TranscriptionMode.Ensemble -> str(R.string.cancel_title_ensemble)
                            TranscriptionMode.Transcription -> str(R.string.cancel_title_transcription)
                        },
                        icon = Icons.Default.StopCircle,
                        onClose = onDismiss,
                        titleColor = colorGold
                    )

                    val bodyText = str(
                        when (mode) {
                            TranscriptionMode.Arrangement -> if (isBilledServer) R.string.cancel_body_arrangement_billed else R.string.cancel_body_arrangement
                            TranscriptionMode.Ensemble -> if (isBilledServer) R.string.cancel_body_ensemble_billed else R.string.cancel_body_ensemble
                            TranscriptionMode.Transcription -> if (isBilledServer) R.string.cancel_body_transcription_billed else R.string.cancel_body_transcription
                        },
                        progressPercent
                    )

                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink.copy(alpha = 0.85f),
                        lineHeight = 20.sp
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GrowingButton {
                            AccentButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorGold,
                                    contentColor = if (appTheme.isLightAccent) Color.Black else Color.White
                                )
                            ) {
                                Text(
                                    text = str(if (mode == TranscriptionMode.Arrangement) R.string.cancel_keep_arranging else R.string.cancel_keep_transcribing),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 12.sp,
                                    maxLines = 3,
                                    textAlign = TextAlign.Center,
                                    autoSize = wholeWords(12.sp)
                                )
                            }
                        }

                        GrowingButton {
                            DangerButton(
                                onClick = onConfirmCancel,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp),
                                shape = PillShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = str(R.string.cancel_job),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 3,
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
}
