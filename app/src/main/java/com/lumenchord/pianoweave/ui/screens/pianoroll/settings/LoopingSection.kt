package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.theme.Ink
import androidx.compose.animation.AnimatedVisibility
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.screens.pianoroll.formatTime
import com.lumenchord.pianoweave.ui.screens.pianoroll.parseTimeToMs
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.components.SettingToggleRow
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign

@Composable
fun LoopingSection(
    viewModel: PianoWeaveViewModel,
    songDurationMs: Long,
    isLooping: Boolean,
    onLoopingChange: (Boolean) -> Unit,
    startText: String,
    onStartTextChange: (String) -> Unit,
    endText: String,
    onEndTextChange: (String) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorAccent = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingToggleRow(
            title = stringResource(R.string.roll_loop),
            subtitle = stringResource(R.string.roll_loop_subtitle),
            checked = isLooping,
            onCheckedChange = {
                onLoopingChange(it)
                viewModel.isLoopingEnabled = it
            },
            accent = colorAccent
        )

        AnimatedVisibility(
            visible = isLooping,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { newText ->
                            onStartTextChange(newText)
                            val parsed = parseTimeToMs(newText)
                            if (parsed != null) {
                                viewModel.loopStartMs = parsed.coerceIn(0L, songDurationMs)
                            }
                        },
                        label = { Text(stringResource(R.string.roll_loop_start_field), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colorAccent,
                            unfocusedBorderColor = colorSlate,
                            focusedLabelColor = colorAccent,
                            unfocusedLabelColor = Ink.copy(alpha = 0.6f),
                            cursorColor = colorAccent,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink
                        )
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { newText ->
                            onEndTextChange(newText)
                            val parsed = parseTimeToMs(newText)
                            if (parsed != null) {
                                viewModel.loopEndMs = parsed.coerceIn(0L, songDurationMs)
                            }
                        },
                        label = { Text(stringResource(R.string.roll_loop_end_field), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Ink),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colorAccent,
                            unfocusedBorderColor = colorSlate,
                            focusedLabelColor = colorAccent,
                            unfocusedLabelColor = Ink.copy(alpha = 0.6f),
                            cursorColor = colorAccent,
                            focusedTextColor = Ink,
                            unfocusedTextColor = Ink
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GrowingButton {
                        OutlinedButton(
                            onClick = {
                                val currentFormatted = formatTime(viewModel.playheadMs)
                                onStartTextChange(currentFormatted)
                                viewModel.loopStartMs = viewModel.playheadMs
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp),
                            shape = PillShape,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, colorAccent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorAccent)
                        ) {
                            Text(stringResource(R.string.roll_loop_start_now), fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }

                    GrowingButton {
                        OutlinedButton(
                            onClick = {
                                val currentFormatted = formatTime(viewModel.playheadMs)
                                onEndTextChange(currentFormatted)
                                viewModel.loopEndMs = viewModel.playheadMs
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp),
                            shape = PillShape,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            border = BorderStroke(1.dp, colorAccent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorAccent)
                        ) {
                            Text(stringResource(R.string.roll_loop_end_now), fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
