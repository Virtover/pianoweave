package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.midi.HandChoice
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.PillChoice
import com.lumenchord.pianoweave.ui.screens.pianoroll.settings.Setting
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import com.lumenchord.pianoweave.ui.theme.onKeyButton
import com.lumenchord.pianoweave.ui.viewmodel.PianoWeaveViewModel

/** Which hands to practise, in the settings: the same at every difficulty, until the song is closed. */
@Composable
internal fun HandsSection(viewModel: PianoWeaveViewModel) =
    Setting(stringResource(R.string.roll_hands), stringResource(R.string.roll_hands_help)) {
        PillChoice(
            HandChoice.entries, viewModel.handChoice,
            label = {
                stringResource(
                    when (it) {
                        HandChoice.LEFT -> R.string.roll_hands_left
                        HandChoice.BOTH -> R.string.roll_hands_both
                        HandChoice.RIGHT -> R.string.roll_hands_right
                    }
                )
            },
            description = {
                stringResource(
                    when (it) {
                        HandChoice.LEFT -> R.string.roll_hand_left_spoken
                        HandChoice.BOTH -> R.string.roll_hands_both_spoken
                        HandChoice.RIGHT -> R.string.roll_hand_right_spoken
                    }
                )
            },
            onSelect = { viewModel.handChoice = it }
        )
    }

/**
 * The same choice on the piano roll, in the free middle of the line under the progress bar: a letter for each hand, lit
 * while its notes are there. A tap on one leaves only that hand; on the only one lit, both are back.
 */
@Composable
internal fun HandsSwitch(choice: HandChoice, style: TextStyle, onSelect: (HandChoice) -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalAppTheme.current
    Row(modifier.clip(PillShape).background(ColorSlate.copy(alpha = 0.6f)), Arrangement.Center, Alignment.CenterVertically) {
        for (hand in listOf(HandChoice.LEFT, HandChoice.RIGHT)) {
            val isLeft = hand == HandChoice.LEFT
            val isOnly = choice == hand
            val spoken = stringResource(if (isLeft) R.string.roll_hand_left_spoken else R.string.roll_hand_right_spoken)
            Box(
                Modifier
                    .toggleable(value = isOnly, role = Role.Switch) { onSelect(if (isOnly) HandChoice.BOTH else hand) }
                    .semantics { contentDescription = spoken }
                    .heightIn(min = 18.dp)
                    .widthIn(min = 27.dp)
                    // Filled only while the other hand is away: a whole song looks as quiet as the times beside it
                    .then(if (isOnly) Modifier.background(theme.primaryColor, PillShape) else Modifier)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(if (isLeft) R.string.roll_hand_left_letter else R.string.roll_hand_right_letter),
                    style = style.copy(
                        fontWeight = FontWeight.Black,
                        color = when {
                            isOnly -> theme.onKeyButton
                            choice == HandChoice.BOTH -> Ink.copy(alpha = 0.75f)
                            else -> Ink.copy(alpha = 0.3f)
                        }
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
        }
    }
}
