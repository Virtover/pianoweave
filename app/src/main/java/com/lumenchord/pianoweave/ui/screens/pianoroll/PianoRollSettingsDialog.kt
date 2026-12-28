package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.ui.text.style.TextAlign
import com.lumenchord.pianoweave.ui.components.OneLineTitle
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.keysAndNotesSummary
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.KeysAndNotesSection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.SongMapToggle
import com.lumenchord.pianoweave.ui.components.AccentButton
import androidx.activity.compose.BackHandler
import com.lumenchord.pianoweave.ui.theme.Ink
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.lumenchord.pianoweave.ui.components.DialogHeader
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.components.isPhoneForSettings
import com.lumenchord.pianoweave.ui.components.settingsDialogProperties
import com.lumenchord.pianoweave.ui.components.settingsDialogWidth
import androidx.compose.foundation.BorderStroke
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.ToggleOff
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumenchord.pianoweave.midi.BleMidiPeripheral
import com.lumenchord.pianoweave.midi.MidiInputManager
import com.lumenchord.pianoweave.ui.components.AppThemeDialog
import com.lumenchord.pianoweave.ui.components.rememberLightThemeControl
import com.lumenchord.pianoweave.ui.components.settings.LinkRow
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.LoopingSection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.MetronomeSection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.MidiSettingsSection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.SettingsGroup
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.SpeedSection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.DifficultySection
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.TranspositionSection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.VoiceCommandsSection
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.WaitModeSection
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str

/** The settings dialog's pages: the main one, and the less-used groups, each opened from a row on it. */
internal enum class SettingsPage { Main, KeysAndNotes, Midi, WaitMode, VoiceCommands }

/**
 * Practice settings. The main page keeps what's changed while practicing (tempo, loop, transposition);
 * wait mode and voice commands each open as a page of their own from a one-line row that shows their
 * state, and Theme opens the theme picker, so the dialog stays short.
 */
@Composable
internal fun SettingsDialog(
    viewModel: PianoWeaveViewModel,
    /** The open song, for its Difficulty (shown only when it has several results). */
    song: StoredMidi?,
    songDurationMs: Long,
    hasBeats: Boolean,
    /** Whether the song's hands are told apart, so that one can be practised alone. */
    hasHands: Boolean = false,
    isTempoUnstable: Boolean = false,
    initialPage: SettingsPage = SettingsPage.Main,
    scrollToVoiceCommandsReminder: Boolean = false,
    pulseVoiceCommandsReminder: Boolean = false,
    onVoiceCommandsReminderScrolled: () -> Unit = {},
    onVoiceCommandsReminderPulseDone: () -> Unit = {},
    onOpenTutorial: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentContext = LocalContext.current
    var showThemeDialog by remember { mutableStateOf(false) }
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    val colorSlate = MaterialTheme.colorScheme.tertiaryContainer
    val scrollState = rememberScrollState()
    var page by rememberSaveable { mutableStateOf(initialPage) }

    LaunchedEffect(initialPage) {
        page = initialPage
    }

    LaunchedEffect(page, scrollToVoiceCommandsReminder) {
        if (page == SettingsPage.VoiceCommands && scrollToVoiceCommandsReminder) {
            withFrameNanos { }
            delay(140)
            if (scrollState.maxValue > 0) {
                snapshotFlow { scrollState.maxValue }
                    .filter { it > 0 }
                    .first()
                scrollState.animateScrollTo(scrollState.maxValue)
            }
            onVoiceCommandsReminderScrolled()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.isPlaying = false
    }

    var startText by remember { mutableStateOf(formatTime(viewModel.loopStartMs)) }
    var endText by remember { mutableStateOf(formatTime(viewModel.loopEndMs)) }
    var isLooping by remember { mutableStateOf(viewModel.isLoopingEnabled) }

    // On a phone the same width as the app's main settings, the same on every phone (see
    // settingsDialogWidth); tablets as they always were
    val isPhone = isPhoneForSettings()
    val phoneWidth = settingsDialogWidth()
    Dialog(onDismissRequest = onDismiss, properties = settingsDialogProperties()) {
        // System back on a page returns to the main one instead of closing the dialog
        BackHandler(enabled = page != SettingsPage.Main) { page = SettingsPage.Main }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isPhone) 0.dp else 24.dp, vertical = if (isPhone) 12.dp else 24.dp),
            contentAlignment = Alignment.Center
        ) {
            DialogSurface(
                light = colorGold,
                modifier = Modifier
                    .then(if (isPhone) Modifier.width(phoneWidth) else Modifier.fillMaxWidth(0.92f))
                    .heightIn(max = 650.dp),
                shape = RoundedCornerShape(20.dp),
                color = ColorSurface,
                contentColor = Ink,
                border = BorderStroke(1.dp, colorSlate)
            ) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        // A page slides in from the right; going back slides the other way
                        val forward = targetState != SettingsPage.Main
                        (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                            (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                    },
                    label = "settingsPage"
                ) { shown ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(horizontal = if (isPhone) 16.dp else 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        when (shown) {
                            SettingsPage.Main -> {
                                DialogHeader(
                                    title = stringResource(R.string.roll_settings),
                                    icon = Icons.Default.Tune,
                                    onClose = onDismiss,
                                    titleColor = colorGold
                                )

                                // First: it decides which notes everything below applies to
                                val hasLevels = viewModel.songVariants.size > 1
                                if (song != null && (hasLevels || hasHands)) {
                                    if (hasLevels) DifficultySection(viewModel = viewModel, song = song, context = currentContext)
                                    if (hasHands) HandsSection(viewModel)
                                    HorizontalDivider(color = colorSlate.copy(alpha = 0.6f))
                                }

                                SettingsGroup(stringResource(R.string.roll_group_tempo)) {
                                    SpeedSection(viewModel = viewModel, context = currentContext)
                                    MetronomeSection(viewModel = viewModel, hasBeats = hasBeats, isTempoUnstable = isTempoUnstable)
                                }

                                HorizontalDivider(color = colorSlate.copy(alpha = 0.6f))

                                SettingsGroup(stringResource(R.string.roll_group_practice)) {
                                    LoopingSection(
                                        viewModel = viewModel,
                                        songDurationMs = songDurationMs,
                                        isLooping = isLooping,
                                        onLoopingChange = { isLooping = it },
                                        startText = startText,
                                        onStartTextChange = { startText = it },
                                        endText = endText,
                                        onEndTextChange = { endText = it }
                                    )
                                    SongMapToggle(viewModel = viewModel, context = currentContext)
                                    TranspositionSection(viewModel = viewModel)
                                }

                                HorizontalDivider(color = colorSlate.copy(alpha = 0.6f))

                                SettingsGroup(stringResource(R.string.roll_group_more)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LinkRow(
                                            icon = Icons.Default.Piano,
                                            title = stringResource(R.string.roll_music_keyboard),
                                            subtitle = keysAndNotesSummary(viewModel),
                                            previewTheme = appTheme,
                                            onClick = { page = SettingsPage.KeysAndNotes },
                                            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
                                        )
                                        LinkRow(
                                            icon = Icons.Default.Timer,
                                            title = stringResource(R.string.roll_wait_mode),
                                            subtitle = waitModeSummary(viewModel),
                                            previewTheme = appTheme,
                                            onClick = { page = SettingsPage.WaitMode },
                                            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
                                        )
                                        LinkRow(
                                            icon = Icons.Default.RecordVoiceOver,
                                            title = stringResource(R.string.roll_voice_commands),
                                            subtitle = stringResource(if (viewModel.isVoiceCommandsEnabled) R.string.roll_state_on else R.string.roll_state_off),
                                            previewTheme = appTheme,
                                            onClick = { page = SettingsPage.VoiceCommands },
                                            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
                                        )
                                        LinkRow(
                                            icon = Icons.Default.Piano,
                                            title = stringResource(R.string.roll_midi_bluetooth),
                                            subtitle = midiSummary(),
                                            previewTheme = appTheme,
                                            onClick = { page = SettingsPage.Midi },
                                            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
                                        )
                                        LinkRow(
                                            icon = Icons.Default.Palette,
                                            title = stringResource(R.string.roll_theme),
                                            subtitle = appTheme.name,
                                            previewTheme = appTheme,
                                            onClick = { showThemeDialog = true },
                                            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
                                        )
                                        // Reopens the first-time tutorial, like "How it works" in the app's settings
                                        LinkRow(
                                            icon = Icons.Default.AutoStories,
                                            title = stringResource(R.string.roll_how_it_works),
                                            subtitle = stringResource(R.string.roll_how_it_works_subtitle),
                                            previewTheme = appTheme,
                                            onClick = onOpenTutorial,
                                            trailingIcon = Icons.AutoMirrored.Filled.KeyboardArrowRight
                                        )
                                        // Debug builds only: ensemble files put drums on channel 10; they play as piano unless off
                                        if (isDebuggableBuild(currentContext)) {
                                            LinkRow(
                                                icon = Icons.Default.Piano,
                                                title = "Drum notes (debug)",
                                                subtitle = if (viewModel.includeDrumNotes) "On: channel 10 notes are shown, played and waited for"
                                                else "Off: channel 10 notes hidden, silent, not waited for",
                                                previewTheme = appTheme,
                                                onClick = { viewModel.setIncludeDrumNotes(currentContext, !viewModel.includeDrumNotes) },
                                                trailingIcon = if (viewModel.includeDrumNotes) Icons.Default.ToggleOn else Icons.Default.ToggleOff
                                            )
                                        }
                                    }
                                }

                                // Every setting applies as it changes (the loop times as they're typed), so this only closes
                                AccentButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colorGold,
                                        contentColor = if (appTheme.isLightAccent) Color.Black else Color.White
                                    ),
                                    shape = PillShape
                                ) {
                                    Text(stringResource(R.string.common_done), fontWeight = FontWeight.Black, fontSize = 14.sp, textAlign = TextAlign.Center)
                                }
                            }

                            SettingsPage.KeysAndNotes -> {
                                PageHeader(stringResource(R.string.roll_music_keyboard), onBack = { page = SettingsPage.Main }, onClose = onDismiss)
                                KeysAndNotesSection(viewModel = viewModel, context = currentContext)
                            }

                            SettingsPage.Midi -> {
                                PageHeader(stringResource(R.string.roll_midi_bluetooth), onBack = { page = SettingsPage.Main }, onClose = onDismiss)
                                MidiSettingsSection(viewModel = viewModel, context = currentContext)
                            }

                            SettingsPage.WaitMode -> {
                                PageHeader(stringResource(R.string.roll_wait_mode), onBack = { page = SettingsPage.Main }, onClose = onDismiss)
                                WaitModeSection(viewModel = viewModel, context = currentContext)
                            }

                            SettingsPage.VoiceCommands -> {
                                PageHeader(stringResource(R.string.roll_voice_commands), onBack = { page = SettingsPage.Main }, onClose = onDismiss)
                                VoiceCommandsSection(
                                    viewModel = viewModel,
                                    highlightPillToggle = pulseVoiceCommandsReminder,
                                    onHighlightPillToggleDone = onVoiceCommandsReminderPulseDone
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showThemeDialog) {
            AppThemeDialog(
                currentThemeId = viewModel.selectedThemeId,
                onSelectTheme = { themeId ->
                    viewModel.setSelectedTheme(currentContext, themeId)
                },
                onDismiss = { showThemeDialog = false },
                light = rememberLightThemeControl(viewModel, currentContext)
            )
        }
    }
}

/** What the wait mode row says about its settings, so the page needn't be opened to check them. */
private fun waitModeSummary(viewModel: PianoWeaveViewModel): String =
    str(if (viewModel.isStrikeOverlayEnabled) R.string.roll_strike_on else R.string.roll_strike_off)

/** What the MIDI row says: what's connected, so the page needn't be opened to check. */
private fun midiSummary(): String {
    val keyboard = MidiInputManager.connectedName
    val computer = BleMidiPeripheral.connectedCentralName
    return when {
        keyboard != null && computer != null -> "$keyboard · $computer"
        keyboard != null -> when (MidiInputManager.connectedTransport) {
            MidiInputManager.Transport.Bluetooth -> "$keyboard · Bluetooth"
            MidiInputManager.Transport.Usb -> "$keyboard · USB"
            else -> keyboard
        }
        computer != null -> str(R.string.roll_midi_over_bluetooth, computer)
        else -> str(R.string.roll_midi_none)
    }
}

/** A settings page's header: back to the main page, the page's name, and close. */
@Composable
private fun PageHeader(title: String, onBack: () -> Unit, onClose: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.roll_back_to_settings), tint = LocalAppTheme.current.primaryColor)
        }
        Spacer(Modifier.width(8.dp))
        OneLineTitle(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, color = LocalAppTheme.current.primaryColor),
            minFontSize = 16.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.common_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}
