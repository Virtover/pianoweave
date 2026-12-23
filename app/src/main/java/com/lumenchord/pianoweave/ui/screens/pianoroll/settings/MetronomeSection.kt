package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.ui.components.SettingToggleRow
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R

/**
 * The click and count-in. The metronome follows the song's own beats ([hasBeats]), and once on says so
 * when their tempo moves a lot ([isTempoUnstable]); without beats, or in wait mode, it stays greyed out
 * and says why. Count-in works in any song outside wait mode: with the
 * metronome on it's one bar of clicks, so it sits indented under it as part of it; otherwise it's a
 * 3-second countdown on screen and stands on its own.
 */
@Composable
fun MetronomeSection(viewModel: PianoWeaveViewModel, hasBeats: Boolean, isTempoUnstable: Boolean = false) {
    val context = LocalContext.current
    val accent = LocalAppTheme.current.primaryColor
    // Wait mode stops at every chord, so neither can play along with it (turning it on turns the metronome off)
    val isWaitMode = viewModel.isWaitModeEnabled
    val isMetronomeAvailable = hasBeats && !isWaitMode
    val isMetronomeOn = isMetronomeAvailable && viewModel.isMetronomeEnabled

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingToggleRow(
            title = stringResource(R.string.roll_metronome),
            subtitle = when {
                !hasBeats -> stringResource(R.string.roll_metronome_no_beats)
                isWaitMode -> stringResource(R.string.roll_not_in_wait)
                // Said once it's on, as the clicks start to follow it
                isMetronomeOn && isTempoUnstable ->
                    stringResource(R.string.roll_metronome_setting_unstable)
                isMetronomeOn -> stringResource(R.string.roll_metronome_setting_on)
                // The quick switch is worth knowing while it's off, which is when someone would want it
                else -> stringResource(R.string.roll_metronome_setting_off)
            },
            checked = isMetronomeOn,
            onCheckedChange = { viewModel.setMetronomeEnabled(context, it) },
            enabled = isMetronomeAvailable,
            accent = accent
        )
        if (isMetronomeOn) {
            SettingToggleRow(
                title = stringResource(R.string.roll_metronome_silent),
                subtitle = stringResource(R.string.roll_metronome_silent_help),
                checked = viewModel.isMetronomeLeadInSilent,
                onCheckedChange = { viewModel.setMetronomeLeadInSilent(context, it) },
                accent = accent,
                modifier = Modifier.padding(start = 16.dp)
            )
        }
        SettingToggleRow(
            title = stringResource(R.string.roll_countin),
            subtitle = when {
                isWaitMode -> stringResource(R.string.roll_not_in_wait)
                isMetronomeOn -> stringResource(R.string.roll_countin_bar)
                else -> stringResource(R.string.roll_countin_seconds)
            },
            checked = !isWaitMode && viewModel.isCountInEnabled,
            onCheckedChange = { viewModel.setCountInEnabled(context, it) },
            enabled = !isWaitMode,
            accent = accent,
            modifier = if (isMetronomeOn) Modifier.padding(start = 16.dp) else Modifier
        )
    }
}
