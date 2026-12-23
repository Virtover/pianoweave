package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import androidx.compose.animation.AnimatedVisibility
import com.lumenchord.pianoweave.ui.theme.Ink
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.audio.VoiceListeningMode
import com.lumenchord.pianoweave.audio.VoiceMicMode
import com.lumenchord.pianoweave.ui.screens.pianoroll.isDebuggableBuild
import com.lumenchord.pianoweave.ui.components.SettingToggleRow
import com.lumenchord.pianoweave.ui.screens.pianoroll.rememberVoiceCommandsToggle
import com.lumenchord.pianoweave.ui.screens.pianoroll.VoiceCommandGuide
import com.lumenchord.pianoweave.ui.screens.pianoroll.voiceModelProblemText
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.ui.viewmodel.VoiceModelState
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R


/**
 * Voice commands in practice settings, kept compact: the switch says what it is (and, once on, that it
 * listens), the download shows only while it matters, the way of speaking is a two-way choice with a
 * one-line example, and the full list of words folds out on request.
 */
@Composable
fun VoiceCommandsSection(
    viewModel: PianoWeaveViewModel,
    highlightPillToggle: Boolean = false,
    onHighlightPillToggleDone: () -> Unit = {}
) {
    val context = LocalContext.current
    val accent = LocalAppTheme.current.primaryColor
    val toggle = rememberVoiceCommandsToggle(viewModel)
    val enabled = viewModel.isVoiceCommandsEnabled
    val mode = viewModel.voiceListeningMode

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingToggleRow(
            title = stringResource(R.string.roll_voice_title),
            subtitle = stringResource(
                if (enabled && viewModel.voiceModelState == VoiceModelState.READY) R.string.roll_voice_setting_listening else R.string.roll_voice_setting_off
            ),
            checked = enabled,
            onCheckedChange = toggle,
            accent = accent
        )

        if (!enabled) return@Column

        VoiceDownloadStatus(viewModel, accent)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ListeningModeSwitch(
                mode = mode,
                accent = accent,
                onSelect = { viewModel.setVoiceListeningMode(context, it) }
            )
            Text(
                text = when (mode) {
                    VoiceListeningMode.WORDS -> stringResource(R.string.roll_voice_mode_words_help, "pause")
                    VoiceListeningMode.SELAH -> stringResource(R.string.roll_voice_mode_selah_help, "Selah", "Selah, pause")
                },
                color = Ink.copy(alpha = 0.6f),
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        CommandGuide(mode, accent)

        // Debug builds: compare how the phone processes the mic (see VoiceMicMode)
        if (isDebuggableBuild(context)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusText("Mic processing (debug)")
                PillChoice(
                    options = listOf(VoiceMicMode.CALL to "Call", VoiceMicMode.SPEECH to "Speech", VoiceMicMode.RAW to "Raw"),
                    selected = viewModel.voiceMicMode,
                    accent = accent,
                    onSelect = { viewModel.setVoiceMicMode(context, it) }
                )
            }
        }

        PillNoticeToggle(
            checked = viewModel.isVoiceCommandsPillEnabled,
            accent = accent,
            highlight = highlightPillToggle,
            onCheckedChange = { viewModel.setVoiceCommandsPillEnabled(context, it) },
            onHighlightDone = onHighlightPillToggleDone
        )
    }
}

/**
 * Only while the model downloads, after it failed, or when it's missing (an interrupted download);
 * once ready, the switch's subtitle says so.
 */
@Composable
private fun VoiceDownloadStatus(viewModel: PianoWeaveViewModel, accent: Color) {
    val context = LocalContext.current
    val state = viewModel.voiceModelState
    when (state) {
        VoiceModelState.DOWNLOADING -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusText(stringResource(R.string.roll_voice_getting_ready, (viewModel.voiceModelProgress * 100).toInt()))
            LinearProgressIndicator(
                progress = { viewModel.voiceModelProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PillShape),
                color = accent,
                trackColor = Ink.copy(alpha = 0.1f)
            )
        }
        VoiceModelState.FAILED, VoiceModelState.MISSING -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusText(voiceModelProblemText(state, viewModel.voiceModelError), Modifier.weight(1f))
            OutlinedButton(
                onClick = { viewModel.downloadVoiceModel(context) },
                border = BorderStroke(1.dp, accent),
                shape = PillShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    stringResource(if (state == VoiceModelState.FAILED) R.string.common_retry else R.string.roll_voice_download),
                    color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        VoiceModelState.READY -> Unit
    }
}

@Composable
private fun PillNoticeToggle(
    checked: Boolean,
    accent: Color,
    highlight: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onHighlightDone: () -> Unit
) {
    val pulse = remember { Animatable(0f) }

    LaunchedEffect(highlight) {
        if (!highlight) return@LaunchedEffect
        pulse.snapTo(0f)
        pulse.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520)
        )
        pulse.snapTo(0f)
        onHighlightDone()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                if (pulse.value > 0f) {
                    val horizontalBleed = 10.dp.toPx()
                    val center = Offset(
                        x = -horizontalBleed + pulse.value * (size.width + horizontalBleed * 2f),
                        y = size.height / 2f
                    )
                    drawIntoCanvas { canvas ->
                        canvas.saveLayer(
                            androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                            Paint()
                        )
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = pulse.value * 0.24f),
                                    accent.copy(alpha = pulse.value * 0.1f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = 44.dp.toPx()
                            ),
                            topLeft = Offset(-horizontalBleed, 0f),
                            size = androidx.compose.ui.geometry.Size(
                                size.width + horizontalBleed * 2f,
                                size.height
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                        )
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, Color.White, Color.Transparent),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.width * 0.58f
                            ),
                            topLeft = Offset(-horizontalBleed, 0f),
                            size = androidx.compose.ui.geometry.Size(
                                size.width + horizontalBleed * 2f,
                                size.height
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                            blendMode = BlendMode.DstIn
                        )
                        canvas.restore()
                    }
                }
            }
            .graphicsLayer {
                scaleX = 1f + pulse.value * 0.025f
                scaleY = 1f + pulse.value * 0.025f
                translationY = -pulse.value * 1.dp.toPx()
                alpha = 1f
            }
    ) {
        SettingToggleRow(
            title = stringResource(R.string.roll_voice_reminder),
            subtitle = stringResource(R.string.roll_voice_reminder_help, stringResource(R.string.roll_voice_on), stringResource(R.string.roll_voice_what_can_i_say)),
            checked = checked,
            onCheckedChange = onCheckedChange,
            accent = accent,
            modifier = Modifier.padding(vertical = 2.dp)
        )
    }
}

@Composable
private fun StatusText(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Ink.copy(alpha = 0.7f), fontSize = 12.sp, lineHeight = 17.sp, modifier = modifier)
}

/** "Just the word" or "Selah first", as one pill split in two (labels fit a narrow portrait screen). */
@Composable
private fun ListeningModeSwitch(mode: VoiceListeningMode, accent: Color, onSelect: (VoiceListeningMode) -> Unit) =
    PillChoice(
        options = listOf(VoiceListeningMode.WORDS to stringResource(R.string.roll_voice_mode_words), VoiceListeningMode.SELAH to stringResource(R.string.roll_voice_mode_selah, "Selah")),
        selected = mode,
        accent = accent,
        onSelect = onSelect
    )

/** One pill split into equal options, the selected one lit in the accent. */
@Composable
private fun <T> PillChoice(options: List<Pair<T, String>>, selected: T, accent: Color, onSelect: (T) -> Unit) {
    val mode = selected
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(PillShape)
            .border(1.dp, Ink.copy(alpha = 0.14f), PillShape)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { (option, label) ->
            val selected = option == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(PillShape)
                    .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
                    .then(if (selected) Modifier.border(1.dp, accent.copy(alpha = 0.8f), PillShape) else Modifier)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(option) })
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) Ink else Ink.copy(alpha = 0.65f),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** "What can I say?": one line until opened, then every command and how to combine them. */
@Composable
private fun CommandGuide(mode: VoiceListeningMode, accent: Color) {
    var open by rememberSaveable { mutableStateOf(false) }
    val arrow by animateFloatAsState(if (open) 180f else 0f, label = "voiceGuideArrow")
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Ink.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(if (open) R.string.roll_voice_hide_commands else R.string.roll_voice_show_commands)) { open = !open }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.roll_voice_what_can_i_say), color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = null,
                tint = Ink.copy(alpha = 0.6f),
                modifier = Modifier
                    .size(20.dp)
                    .rotate(arrow)
            )
        }

        AnimatedVisibility(
            visible = open,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VoiceCommandGuide(mode)
            }
        }
    }
}
