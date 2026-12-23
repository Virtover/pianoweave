package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.midi.MidiVariants
import com.lumenchord.pianoweave.api.isEnsembleKey
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.ui.components.AppDropdownMenu
import com.lumenchord.pianoweave.ui.components.AppMenuItem
import com.lumenchord.pianoweave.ui.screens.pianoroll.ColorSurface
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel
import com.lumenchord.pianoweave.util.AppPrefs
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.str

/** What each choice is, in the menu and under the title. */
internal fun difficultyHint(variant: String, isEnsemble: Boolean = true): String = when (variant) {
    MidiVariants.FULL -> str(R.string.roll_level_full)
    MidiVariants.ADVANCED -> str(R.string.roll_level_advanced)
    MidiVariants.INTERMEDIATE -> str(R.string.roll_level_intermediate)
    MidiVariants.EASY -> str(R.string.roll_level_easy)
    MidiVariants.BEGINNER -> str(R.string.roll_level_beginner)
    MidiVariants.RAW -> str(if (isEnsemble) R.string.roll_level_raw_ensemble else R.string.roll_level_raw_piano)
    else -> ""
}

/**
 * The difficulty of an ensemble song, as one row like Speed: exactly the levels the server made for it (a simple
 * song has only those that differ), and Raw, the multi-track as transcribed. Shown only for a song with two or
 * more; the choice switches the notes at once and is kept with the song.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DifficultySection(viewModel: PianoWeaveViewModel, song: StoredMidi, context: Context) {
    val variants = viewModel.songVariants
    val selected = viewModel.selectedVariant ?: return
    val isEnsemble = song.videoUrl.isEnsembleKey
    if (variants.size < 2) return
    val colorAccent = LocalAppTheme.current.primaryColor
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var expanded by remember { mutableStateOf(false) }
    val tooltipState = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(stringResource(R.string.roll_difficulty), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            // Only what is chosen is explained: at the other levels, Raw's words would read as a warning about them
            if (selected == MidiVariants.RAW) {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
                    tooltip = {
                        RichTooltip(title = { Text(MidiVariants.label(MidiVariants.RAW, isEnsemble)) }) {
                            Text(rawExplanation(viewModel.includeDrumNotes, isEnsemble), lineHeight = 18.sp)
                        }
                    },
                    state = tooltipState
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClickLabel = stringResource(R.string.roll_difficulty_explain, MidiVariants.label(MidiVariants.RAW, isEnsemble))) { scope.launch { tooltipState.show() } }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(difficultyHint(selected, isEnsemble), fontSize = 12.sp, lineHeight = 16.sp, color = muted, modifier = Modifier.weight(1f, fill = false))
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
                    }
                }
            } else {
                Text(difficultyHint(selected, isEnsemble), fontSize = 12.sp, lineHeight = 16.sp, color = muted)
            }
        }
        Box {
            OutlinedButton(
                onClick = {
                    expanded = true
                    // Opened without the hint: it never needs to show
                    viewModel.markPianoRollHintDone(context, AppPrefs.HINT_DIFFICULTY)
                },
                border = BorderStroke(1.dp, colorAccent),
                shape = PillShape,
                contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
            ) {
                Text(MidiVariants.label(selected, isEnsemble), color = colorAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Icon(Icons.Default.ArrowDropDown, contentDescription = stringResource(R.string.roll_difficulty), tint = colorAccent, modifier = Modifier.size(20.dp))
            }
            AppDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                heading = stringResource(R.string.roll_difficulty),
                containerColor = ColorSurface
            ) {
                variants.forEach { option ->
                    AppMenuItem(
                        text = MidiVariants.label(option, isEnsemble),
                        hint = difficultyHint(option, isEnsemble),
                        selected = option == selected,
                        tint = colorAccent,
                        role = Role.RadioButton,
                        onClick = {
                            expanded = false
                            viewModel.selectSongVariant(context, song, option)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Raw explained. A piano song's (Original) is the transcription as the pianist played it, nothing to warn about;
 * an ensemble's is every instrument, unarranged. Drums are mentioned only where they can be on: a debug build
 * with its drum switch on.
 */
internal fun rawExplanation(withDrums: Boolean, isEnsemble: Boolean = true): String =
    str(
        when {
            !isEnsemble -> R.string.roll_raw_piano
            withDrums -> R.string.roll_raw_ensemble_drums
            else -> R.string.roll_raw_ensemble
        }
    )
