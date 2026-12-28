package com.lumenchord.pianoweave.ui.screens.pianoroll

import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.R
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import com.lumenchord.pianoweave.ui.theme.litColor
import com.lumenchord.pianoweave.ui.theme.inDaylight
import com.lumenchord.pianoweave.ui.theme.AppThemeManager
import androidx.compose.ui.platform.LocalHapticFeedback
import com.lumenchord.pianoweave.ui.theme.Ink
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lumenchord.pianoweave.audio.AcousticNoteDetector
import com.lumenchord.pianoweave.audio.PianoPlayer
import com.lumenchord.pianoweave.midi.MidiInputManager
import com.lumenchord.pianoweave.ui.components.AppDropdownMenu
import com.lumenchord.pianoweave.ui.components.AppMenuItem
import com.lumenchord.pianoweave.ui.components.MicPermissionDialog
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PLAYBACK_SPEEDS
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import kotlinx.coroutines.delay
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.widthIn

internal enum class SeekDirection { BACKWARD, FORWARD }

internal data class SeekInfo(
    val direction: SeekDirection,
    val id: Long = System.currentTimeMillis()
)

@Composable
internal fun SeekIndicatorOverlay(seekInfo: SeekInfo?) {
    val appTheme = LocalAppTheme.current
    val ColorGold = appTheme.litColor

    var visibleInfo by remember { mutableStateOf<SeekInfo?>(null) }
    var alpha by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(seekInfo) {
        if (seekInfo != null) {
            visibleInfo = seekInfo
            alpha = 1f
            delay(500)
            alpha = 0f
            delay(200)
            visibleInfo = null
        }
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = alpha,
        animationSpec = tween(durationMillis = 200),
        label = "seekAlpha"
    )

    visibleInfo?.let { info ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = animatedAlpha },
            contentAlignment = if (info.direction == SeekDirection.BACKWARD) Alignment.CenterStart else Alignment.CenterEnd
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 48.dp)
                    .size(90.dp),
                shape = CircleShape,
                color = ColorOverlay,
                border = BorderStroke(1.5.dp, ColorGold.copy(alpha = 0.8f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (info.direction == SeekDirection.BACKWARD) Icons.Default.FastRewind else Icons.Default.FastForward,
                        contentDescription = null,
                        tint = ColorGold,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(if (info.direction == SeekDirection.BACKWARD) R.string.roll_seek_back else R.string.roll_seek_forward),
                        color = Ink,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun ModernToolbar(
    viewModel: PianoWeaveViewModel,
    onBack: () -> Unit,
    onSetClick: () -> Unit,
    metronome: SpeedChipMetronome,
    /** Over the chords, which are read: just the song, its speed and the settings, and what is on (to turn it off). */
    isReading: Boolean = false,
    /** Landscape: while set, the walkthrough's invite takes the title's place (crossfading back when it's null). */
    invite: ToolbarInvite? = null,
    /** Over the chords: what the chart has in the bar (on a wide screen its facts, its pencil and [onHide] too). */
    chart: ChartBar? = null,
    onHide: () -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val ColorGold = appTheme.litColor

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val current = LocalContext.current

    var showMicPermissionDialog by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            if (AcousticNoteDetector.start(current)) {
                viewModel.isWaitModeEnabled = true
            }
        } else {
            viewModel.isPlaying = false
            PianoPlayer.stopAllNotes()
            showMicPermissionDialog = true
        }
    }

    if (showMicPermissionDialog) {
        MicPermissionDialog(
            reason = stringResource(R.string.roll_mic_reason),
            onDismiss = { showMicPermissionDialog = false },
            icon = Icons.Default.Timer
        )
    }

    // Portrait: a floating pill over the notes, as the design has it (a soft warm glow around it by day);
    // landscape: the see-through bar fading into the notes
    val isPill = isPortrait || chart != null
    val pillBorder = ColorGold.copy(alpha = if (appTheme.isLight) 0.3f else 0.22f)
    Row(
        modifier = if (isPill) Modifier
            .fillMaxWidth()
            .then(if (isPortrait) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)))
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)
            .height(52.dp)
            .then(
                if (appTheme.isLight) Modifier.drawBehind {
                    for ((spread, alpha) in listOf(14.dp to 0.06f, 8.dp to 0.09f, 3.dp to 0.12f)) {
                        val px = spread.toPx()
                        drawRoundRect(
                            Color(0xFFFFD273).copy(alpha = alpha),
                            topLeft = Offset(-px, -px),
                            size = Size(size.width + px * 2, size.height + px * 2),
                            cornerRadius = CornerRadius(size.height / 2f + px)
                        )
                    }
                } else Modifier
            )
            .background(ColorSurface.copy(alpha = if (appTheme.isLight) 0.9f else 0.85f), PillShape)
            .border(1.dp, pillBorder, PillShape)
            .clip(PillShape)
            .pointerInput(Unit) { detectTapGestures { } } // Consume gestures so UI toolbar doesn't pass taps through
            .padding(horizontal = 4.dp)
        else Modifier
            .fillMaxWidth()
            // Fades into the falling notes instead of ending in a hard edge
            .background(Brush.verticalGradient(listOf(ColorSurface.copy(alpha = 0.85f), ColorSurface.copy(alpha = 0.45f), Color.Transparent)))
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 10.dp)
            .pointerInput(Unit) { detectTapGestures { } }, // Consume gestures so UI toolbar doesn't pass taps through
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = Ink)
        }
        // In portrait the song takes the room the controls leave (less while the metronome or wait mode adds a
        // button): its title with the artist under it, shortened to fit, and left out where even a few letters wouldn't
        // The invite as last shown, so it can fade out after the caller has let it go
        var lastInvite by remember { mutableStateOf(invite) }
        if (invite != null) lastInvite = invite
        if (isPortrait) {
            val song = viewModel.activePracticeSong?.metadata
            BoxWithConstraints(
                modifier = Modifier.weight(1f).padding(start = 2.dp, end = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (maxWidth >= 64.dp && !song?.title.isNullOrBlank()) {
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = song?.title ?: "",
                            color = Ink,
                            style = MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        song?.author?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        if (!isPortrait) {
            // The song: its title, the artist under it (or, while paused, the walkthrough's invite)
            val song = viewModel.activePracticeSong?.metadata
            Crossfade(
                targetState = invite != null,
                modifier = Modifier.weight(1f),
                animationSpec = tween(300),
                label = "toolbarInvite"
            ) { showInvite ->
                val shown = lastInvite
                if (showInvite && shown != null) PianoRollInvite(shown, onStage = false)
                else if (chart != null) Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(song?.title ?: "", Modifier.weight(1f, fill = false), color = Ink, style = MaterialTheme.typography.titleSmall.copy(lineHeight = 18.sp),
                        fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    chart.facts?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = DisplayFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1) }
                }
                else Column(verticalArrangement = Arrangement.Center) {
                    Text(
                        text = song?.title ?: "",
                        color = Ink,
                        style = MaterialTheme.typography.titleSmall.copy(lineHeight = 18.sp),
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    song?.author?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isPortrait) 2.dp else if (chart != null) 6.dp else 12.dp)
        ) {
            chart?.let { Pager(it) }
            SpeedChip(
                speed = viewModel.speedMultiplier,
                onSelect = { viewModel.selectPlaybackSpeed(current, it) },
                metronome = metronome
            )
            if (metronome.isOn) {
                // Shown only while it's on, beating with it, so it's clear what's clicking and how to stop it
                RollButton(
                    isOn = true,
                    role = Role.Switch,
                    onClickLabel = stringResource(R.string.roll_metronome_turn_off),
                    horizontalPadding = if (isPortrait) 0.dp else 14.dp,
                    onClick = metronome.onToggle
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = if (isPortrait || metronome.label != null) stringResource(R.string.roll_metronome) else null,
                        modifier = Modifier
                            .size(19.dp)
                            .graphicsLayer { alpha = 0.55f + 0.45f * metronome.pulse() }
                    )
                    if (!isPortrait) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = metronome.label ?: stringResource(R.string.roll_metronome_button),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            // A longer word in another language shrinks to the room the bar has
                            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp),
                            modifier = Modifier.widthIn(max = 120.dp)
                        )
                    }
                }
            }
            // In landscape it's labelled, unless the metronome's labelled button is beside it: then both
            // labels crowd the bar, and wait mode (which turns the metronome off) keeps just its icon
            val showWaitLabel = !isPortrait && !metronome.isOn
            if (!isReading || viewModel.isWaitModeEnabled) RollButton(
                isOn = viewModel.isWaitModeEnabled,
                role = Role.Switch,
                onClickLabel = stringResource(if (viewModel.isWaitModeEnabled) R.string.roll_wait_turn_off else R.string.roll_wait_turn_on),
                horizontalPadding = if (showWaitLabel) 14.dp else 0.dp,
                onClick = {
                        if (viewModel.isWaitModeEnabled) {
                            AcousticNoteDetector.stop()
                            viewModel.isWaitModeEnabled = false
                        } else {
                            if (MidiInputManager.isMidiDeviceConnected()) {
                                viewModel.isWaitModeEnabled = true
                            } else if (AcousticNoteDetector.hasMicrophonePermission(current)) {
                                if (AcousticNoteDetector.start(current)) {
                                    viewModel.isWaitModeEnabled = true
                                }
                            } else {
                                viewModel.isPlaying = false
                                PianoPlayer.stopAllNotes()
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = if (showWaitLabel) null else stringResource(R.string.roll_wait_mode),
                    modifier = Modifier.size(19.dp)
                )
                if (showWaitLabel) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.roll_wait_mode_button),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp),
                        modifier = Modifier.widthIn(max = 120.dp)
                    )
                }
            }
            if (viewModel.isWaitModeEnabled) {
                // Quick on/off for the STRIKE banner, next to the mode it belongs to
                val isBannerOn = viewModel.isStrikeOverlayEnabled
                RollButton(
                    isOn = isBannerOn,
                    role = Role.Switch,
                    onClick = { viewModel.setStrikeOverlayEnabled(current, !isBannerOn) }
                ) {
                    Icon(
                        imageVector = if (isBannerOn) Icons.Default.Subtitles else Icons.Default.SubtitlesOff,
                        contentDescription = stringResource(if (isBannerOn) R.string.roll_banner_hide else R.string.roll_banner_show),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (!isReading || viewModel.isVoiceCommandsEnabled) VoiceCommandButton(viewModel = viewModel, onToggle = rememberVoiceCommandsToggle(viewModel))
            if (chart != null && !isPortrait) EditIcon(Icons.Outlined.VisibilityOff, stringResource(R.string.chart_hide_bars), onClick = onHide)
            Box {
                RollButton(
                    onClick = {
                        viewModel.isPlaying = false
                        PianoPlayer.stopAllNotes()
                        onSetClick()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(if (isReading) R.string.roll_settings_music else R.string.roll_settings_practice),
                        modifier = Modifier.size(20.dp)
                    )
                }
                HintAnchor(PianoRollHint.DIFFICULTY, below = true)
            }
            if (chart != null && !isPortrait) EditIcon(Icons.Outlined.Edit, stringResource(R.string.edit_chart_description)) { chart.onEdit() }
        }
    }
}

private fun speedLabel(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x"

/**
 * The metronome in the toolbar: holding the speed button calls [onToggle], and while [isOn] a metronome
 * button beside it pulses with each beat ([pulse], 0 to 1, read only when drawing) and turns it off.
 */
internal class SpeedChipMetronome(
    val isOn: Boolean,
    /** The tempo and meter being played, shown on the button in landscape; null to show the plain word. */
    val label: String? = null,
    val onToggle: () -> Unit,
    val pulse: () -> Float
)

/**
 * Current speed; tapping opens the list of speeds, holding turns the metronome on or off. Highlighted when
 * not playing at normal speed.
 */
@Composable
private fun SpeedChip(speed: Float, onSelect: (Float) -> Unit, metronome: SpeedChipMetronome) {
    val colorGold = LocalAppTheme.current.primaryColor
    val isNormal = speed == 1.0f
    var expanded by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val hints = LocalPianoRollHints.current

    Box {
        RollButton(
            isOn = !isNormal,
            onClick = { expanded = true },
            onClickLabel = stringResource(R.string.roll_speed_change),
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                // The gesture its tip teaches: only this hold finds it
                hints?.found(PianoRollHint.METRONOME)
                metronome.onToggle()
            },
            onLongClickLabel = stringResource(if (metronome.isOn) R.string.roll_metronome_turn_off else R.string.roll_metronome_turn_on)
        ) {
            Text(
                text = speedLabel(speed),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (isNormal) Ink else LocalContentColor.current,
                // Clear of the pill's rounded end
                modifier = Modifier.padding(start = 14.dp)
            )
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = stringResource(R.string.roll_speed),
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(20.dp)
            )
        }
        HintAnchor(PianoRollHint.METRONOME, below = true)
        // On the roll's own dark surface, like the toolbar buttons that open it
        AppDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            heading = stringResource(R.string.roll_speed),
            containerColor = ColorSurface
        ) {
            PLAYBACK_SPEEDS.forEach { option ->
                AppMenuItem(
                    text = speedLabel(option),
                    hint = if (option == 1.0f) stringResource(R.string.roll_speed_normal) else null,
                    selected = option == speed,
                    tint = colorGold,
                    role = Role.RadioButton,
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
            Text(
                text = stringResource(R.string.roll_speed_metronome_tip),
                color = Ink.copy(alpha = 0.5f),
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

/**
 * The notes-to-play banner shown while wait mode is paused on a note. [onDismiss] hides it for good
 * (the ✕ or a swipe up); it can be brought back from the toolbar or Settings.
 */
@Composable
internal fun WaitModeOverlay(notes: Set<Int>, isUiHidden: Boolean = false, onDismiss: () -> Unit) {
    val appTheme = LocalAppTheme.current
    val ColorWaitTarget = appTheme.waitTargetColor
    // The pale tint reads on the dark night surface; on parchment it washes out, so by day the letters
    // take the wait colour deepened until it reads, on a slightly stronger chip
    val noteTextColor = if (appTheme.isLight) ColorWaitTarget.inDaylight(0.12f) else appTheme.waitTargetLightColor
    val chipAlpha = if (appTheme.isLight) 0.18f else 0.12f
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    // Clear of the toolbar, which in portrait is a pill of its own
    val topPadding = when {
        isPortrait -> if (isUiHidden) 56.dp else 70.dp
        else -> if (isUiHidden) 12.dp else 58.dp
    }
    val dismissDistancePx = with(LocalDensity.current) { 48.dp.toPx() }

    // Follows the finger upwards while swiping; snaps back if released early
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = tween(durationMillis = 120),
        label = "strikeBannerDrag"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            modifier = Modifier
                .graphicsLayer {
                    translationY = animatedOffsetY
                    alpha = 1f - (-animatedOffsetY / dismissDistancePx).coerceIn(0f, 0.7f)
                }
                // Only the pill itself catches touches, so the notes around it stay usable
                .pointerInput(Unit) { detectTapGestures { } }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (-dragOffsetY >= dismissDistancePx) onDismiss()
                            dragOffsetY = 0f
                        },
                        onDragCancel = { dragOffsetY = 0f },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            dragOffsetY = (dragOffsetY + dy).coerceAtMost(0f)
                        }
                    )
                },
            // By day the falling notes behind are bright too, so the banner is more solid and better outlined
            color = ColorSurface.copy(alpha = if (appTheme.isLight) 0.94f else 0.85f),
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, Ink.copy(alpha = if (appTheme.isLight) 0.14f else 0.08f))
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.roll_banner_play),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink.copy(alpha = if (appTheme.isLight) 0.65f else 0.5f),
                    modifier = Modifier.padding(end = 10.dp)
                )
                // Notes change with every chord, so they fade into each other instead of snapping
                AnimatedContent(
                    targetState = notes.sorted(),
                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                    // A wide chord scrolls sideways rather than pushing the ✕ off a narrow screen
                    modifier = Modifier.weight(1f, fill = false),
                    label = "strikeNotes"
                ) { sorted ->
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sorted.forEach { NoteChip(it, ColorWaitTarget, noteTextColor, chipAlpha) }
                    }
                }
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.roll_banner_hide),
                        tint = Ink.copy(alpha = if (appTheme.isLight) 0.55f else 0.4f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * One note to strike, in the wait-target color of the notes waiting on the roll: the letter large
 * (with a real sharp sign) and the octave small beside it, so the letter is what the eye catches.
 */
@Composable
private fun NoteChip(pitch: Int, color: Color, textColor: Color, chipAlpha: Float) {
    val name = midiPitchName(pitch)
    val pitchClass = name.takeWhile { !it.isDigit() && it != '-' }
    // The ♯ glyph sits low beside a capital letter, so it's drawn smaller and raised
    val letter = buildAnnotatedString {
        append(pitchClass.take(1))
        if (pitchClass.endsWith("#")) {
            withStyle(SpanStyle(fontSize = 17.sp, baselineShift = BaselineShift(0.28f))) { append("♯") }
        }
    }
    val octave = name.drop(name.takeWhile { !it.isDigit() && it != '-' }.length)
    Row(
        modifier = Modifier
            .background(color.copy(alpha = chipAlpha), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = letter,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )
        Text(
            text = octave,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = textColor.copy(alpha = if (AppThemeManager.isLight) 0.75f else 0.6f),
            modifier = Modifier.padding(start = 1.dp, bottom = 4.dp)
        )
    }
}
