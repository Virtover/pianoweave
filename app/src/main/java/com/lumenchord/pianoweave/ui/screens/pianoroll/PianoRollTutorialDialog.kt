package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalDensity
import com.lumenchord.pianoweave.ui.components.AccentButton
import androidx.compose.foundation.BorderStroke
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.components.IconBadge
import com.lumenchord.pianoweave.ui.components.DialogSurface
import androidx.compose.ui.res.stringResource
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.AppLanguage
import com.lumenchord.pianoweave.Language
import androidx.annotation.StringRes
import androidx.compose.material.icons.filled.Language as LanguageIcon

/** A line under a step: its [icon], its words, and the English words to say that it quotes (they stay English in every language). */
private data class Highlight(val icon: ImageVector, @StringRes val textRes: Int, val said: List<String> = emptyList())

private class TutorialStep(
    val icon: ImageVector,
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val bodySaid: List<String> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    /** Whether this step is about the voice commands, which say in other languages that the words to say are English. */
    val aboutVoice: Boolean = false
)

private val tutorialSteps = listOf(
    TutorialStep(
        icon = Icons.Default.TouchApp,
        titleRes = R.string.roll_tutorial_play_title,
        bodyRes = R.string.roll_tutorial_play_body
    ),
    TutorialStep(
        icon = Icons.Default.Timer,
        titleRes = R.string.roll_tutorial_wait_title,
        bodyRes = R.string.roll_tutorial_wait_body,
        highlights = listOf(
            Highlight(Icons.Default.Mic, R.string.roll_tutorial_wait_acoustic),
            Highlight(Icons.Default.Hearing, R.string.roll_tutorial_wait_quiet),
            Highlight(Icons.Default.Piano, R.string.roll_tutorial_wait_midi)
        )
    ),
    TutorialStep(
        icon = Icons.Default.RecordVoiceOver,
        titleRes = R.string.roll_tutorial_voice_title,
        bodyRes = R.string.roll_tutorial_voice_body,
        bodySaid = listOf("pause", "wait", "loop"),
        highlights = listOf(
            Highlight(Icons.Default.Mic, R.string.roll_tutorial_voice_alone, listOf("full screen, play")),
            Highlight(Icons.AutoMirrored.Filled.Undo, R.string.roll_voice_tip_undo, listOf("undo")),
            Highlight(Icons.Default.Tune, R.string.roll_tutorial_voice_all, listOf("Selah"))
        ),
        aboutVoice = true
    ),
    TutorialStep(
        icon = Icons.Default.Tune,
        titleRes = R.string.roll_tutorial_yours_title,
        bodyRes = R.string.roll_tutorial_yours_body
    )
)

/** How the walkthrough was left: [Later] (its first step) keeps the invite; the others retire it. */
internal enum class TutorialExit { Finished, Skipped, Later }

/**
 * Short walkthrough, opened from the invite on the stage (see PianoRollInvite) or from Settings. Closes only via its
 * own buttons; [onDismiss] says how it was left.
 */
@Composable
internal fun PianoRollTutorialDialog(onDismiss: (TutorialExit) -> Unit) {
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = tutorialSteps[stepIndex]
    val isLast = stepIndex == tutorialSteps.lastIndex
    // A landscape phone is too short for the roomy layout (the buttons, its only way out, fell off the
    // bottom), so there it's compact: icon beside the title, tighter spacing, step dots between the buttons
    val compact = LocalConfiguration.current.screenHeightDp < 480
    val spacing = if (compact) 8.dp else 14.dp

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        DialogSurface(
            light = colorGold,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(20.dp),
            color = ColorSurface,
            border = BorderStroke(1.dp, ColorSlate)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = if (compact) 16.dp else 20.dp, vertical = if (compact) 12.dp else 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing)
            ) {
                // Last resort for unusually short screens: only the step's content scrolls, the buttons stay
                // put. On ordinary phones, in either orientation, everything fits and nothing scrolls.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    if (compact) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(step.icon, tint = colorGold, size = 32.dp)
                            Spacer(Modifier.width(10.dp))
                            StepTitle(step, colorGold)
                        }
                    } else {
                        IconBadge(step.icon, tint = colorGold, size = 56.dp)
                        StepTitle(step, colorGold)
                    }
                    Text(
                        text = stringResource(step.bodyRes, *step.bodySaid.toTypedArray()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = if (compact) 19.sp else 22.sp,
                        textAlign = TextAlign.Center
                    )
                    if (step.highlights.isNotEmpty()) {
                        StepHighlights(step, colorGold, compact)
                    }
                }
                if (!compact) StepDots(stepIndex, colorGold)
                StepButtons(stepIndex, isLast, showDots = compact, onSkip = { onDismiss(if (stepIndex == 0) TutorialExit.Later else TutorialExit.Skipped) },
                    onBack = { stepIndex-- }) {
                    if (isLast) onDismiss(TutorialExit.Finished) else stepIndex++
                }
            }
        }
    }
}

@Composable
private fun StepTitle(step: TutorialStep, colorGold: Color) {
    Text(
        text = stringResource(step.titleRes),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        color = colorGold,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun StepHighlights(step: TutorialStep, colorGold: Color, compact: Boolean) {
    // The words to say are English in every language of the app: said here, where the commands are first met
    val highlights = if (step.aboutVoice && AppLanguage.current != Language.ENGLISH) {
        step.highlights + Highlight(Icons.Default.LanguageIcon, R.string.roll_voice_tip_english)
    } else step.highlights
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorGold.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
    ) {
        highlights.forEach { (icon, textRes, said) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = colorGold, modifier = Modifier.size(if (compact) 18.dp else 20.dp))
                Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
                Text(
                    text = stringResource(textRes, *said.toTypedArray()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = if (compact) 16.sp else 18.sp
                )
            }
        }
    }
}

@Composable
private fun StepDots(stepIndex: Int, colorGold: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        tutorialSteps.indices.forEach { i ->
            Box(
                modifier = Modifier
                    .size(if (i == stepIndex) 8.dp else 6.dp)
                    .background(if (i == stepIndex) colorGold else ColorSlate, CircleShape)
            )
        }
    }
}

/**
 * Later (first step) or Skip on the left, Back and Next/Got it on the right; in the compact layout the step dots sit
 * between them.
 */
@Composable
private fun StepButtons(
    stepIndex: Int,
    isLast: Boolean,
    showDots: Boolean,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    val skip = @Composable {
        TextButton(onClick = onSkip) {
            // On the first step nothing has been read yet: "Later" keeps the offer for another time
            Text(text = stringResource(if (stepIndex == 0) R.string.roll_tutorial_later else R.string.roll_tutorial_skip), fontWeight = FontWeight.Bold, color = ColorTextDim, textAlign = TextAlign.Center)
        }
    }
    val steps = @Composable {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (stepIndex > 0) {
                TextButton(onClick = onBack) {
                    Text(text = stringResource(R.string.common_back), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                }
            }
            AccentButton(
                onClick = onNext,
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorGold,
                    contentColor = if (appTheme.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = stringResource(if (isLast) R.string.roll_got_it else R.string.roll_tutorial_next),
                    fontWeight = FontWeight.Black,
                    autoSize = wholeWords(),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
    // Never words laid over each other: longer ones in another language push the dots, or without them take a second line
    BoxWithConstraints { if (showDots && maxWidth >= 260.dp * LocalDensity.current.fontScale) Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!isLast) skip()
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { StepDots(stepIndex, colorGold) }
        steps()
    } else FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        if (isLast) Spacer(Modifier.width(1.dp)) else skip()
        steps()
    } }
}
