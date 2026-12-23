package com.lumenchord.pianoweave.ui.screens.learn

import androidx.compose.foundation.layout.FlowRow
import androidx.annotation.StringRes
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.wholeWords
import com.lumenchord.pianoweave.ui.theme.onKeyButton
import com.lumenchord.pianoweave.ui.theme.goldLeaf
import com.lumenchord.pianoweave.ui.components.AccentButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lumenchord.pianoweave.ui.components.DialogSurface
import com.lumenchord.pianoweave.ui.components.IconBadge
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import kotlin.math.roundToInt

private data class WelcomeStep(
    val icon: ImageVector,
    @StringRes val title: Int,
    @StringRes val body: Int,
    /** A small copy of the screen the step talks about, so its buttons are easy to spot afterwards. */
    val picture: @Composable () -> Unit
)

/**
 * The walkthrough's steps. [withArrangements] (the server offers a second mode) adds the step that chooses
 * between Piano and Ensemble (or, on an old server, a piano arrangement: [ensemble] false), and speaks of any song;
 * without it the walkthrough is about piano videos.
 */
private fun welcomeSteps(withArrangements: Boolean, ensemble: Boolean): List<WelcomeStep> = listOfNotNull(
    WelcomeStep(
        icon = Icons.Default.Piano,
        title = R.string.welcome_title,
        body = if (withArrangements) R.string.welcome_intro_song else R.string.welcome_intro_video,
        picture = { PianoRollPicture() }
    ),
    WelcomeStep(
        icon = Icons.Default.Link,
        title = R.string.welcome_step_copy,
        body = if (withArrangements) R.string.welcome_copy_song else R.string.welcome_copy_video,
        picture = { CopyLinkPicture(withArrangements) }
    ),
    WelcomeStep(
        icon = Icons.Default.AutoAwesome,
        title = R.string.welcome_step_paste,
        body = if (withArrangements) R.string.welcome_paste_song else R.string.welcome_paste_video,
        picture = { TranscribePicture(withArrangements) }
    ),
    if (withArrangements) {
        WelcomeStep(
            icon = Icons.AutoMirrored.Filled.QueueMusic,
            title = if (ensemble) R.string.welcome_step_mode_ensemble else R.string.welcome_step_mode_arrange,
            body = if (ensemble) R.string.welcome_mode_ensemble else R.string.welcome_mode_arrange,
            picture = { ChooseModePicture(ensemble) }
        )
    } else null,
    WelcomeStep(
        icon = Icons.Default.PlayArrow,
        title = if (withArrangements) R.string.welcome_step_play_4 else R.string.welcome_step_play_3,
        body = R.string.welcome_play,
        picture = { PlayAlongPicture(withArrangements) }
    )
)

/** Below this the pictures get too small to read; they scroll instead. */
private const val MIN_PICTURE_SCALE = 0.6f

/**
 * Walkthrough for people new to apps like this: copy a link, transcribe it, open the piano roll. Opened from
 * the Learn tab's "How it works" path or from Settings. [onDismiss] says whether it was finished; Skip or
 * Back closes it early, which may well be a slip, so only finishing retires the path.
 *
 * Meant to fit the screen without scrolling: text above the picture in portrait, beside it in landscape,
 * and the picture shrinks into the space left. Only when it would get too small does the picture scroll,
 * with the step's buttons staying in place.
 */
@Composable
internal fun WelcomeTutorialDialog(withArrangements: Boolean, ensemble: Boolean = true, onDismiss: (finished: Boolean) -> Unit) {
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    // Fixed for as long as it is open: server info arriving midway must not add or drop a step
    val welcomeSteps = remember { welcomeSteps(withArrangements, ensemble) }
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = welcomeSteps[stepIndex]

    // Back skips like the Skip button; a stray tap outside shouldn't lose the walkthrough.
    // The platform's default width is too narrow for the side-by-side landscape layout.
    Dialog(
        onDismissRequest = { onDismiss(false) },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isWide = maxWidth > maxHeight && maxWidth >= 560.dp
            val isShort = maxHeight < 640.dp
            DialogSurface(
                light = colorGold,
                modifier = Modifier
                    .widthIn(max = if (isWide) 760.dp else 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                val controls = @Composable {
                    StepControls(
                        stepIndex = stepIndex,
                        stepCount = welcomeSteps.size,
                        onSkip = { onDismiss(false) },
                        onBack = { stepIndex-- },
                        onNext = { if (stepIndex == welcomeSteps.lastIndex) onDismiss(true) else stepIndex++ }
                    )
                }
                if (isWide) {
                    Row(
                        modifier = Modifier.padding(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(0.42f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // On a very short screen the text gives way before the buttons do
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState()),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StepText(step, iconSize = 44.dp)
                            }
                            controls()
                        }
                        StepPicture(stepIndex, step, Modifier.weight(0.58f))
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StepText(step, iconSize = if (isShort) 40.dp else 52.dp)
                        StepPicture(stepIndex, step, Modifier.weight(1f, fill = false))
                        controls()
                    }
                }
            }
        }
    }
}

@Composable
private fun StepText(step: WelcomeStep, iconSize: Dp) {
    val colorGold = LocalAppTheme.current.primaryColor
    IconBadge(step.icon, tint = colorGold, size = iconSize)
    Text(
        text = str(step.title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        color = colorGold,
        textAlign = TextAlign.Center
    )
    Text(
        text = str(step.body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        lineHeight = 23.sp,
        textAlign = TextAlign.Center
    )
}

/**
 * The step's picture, shrunk to fit the space it's given. If it would fall below [MIN_PICTURE_SCALE] it
 * scrolls instead: the cut-off edge fades out and an arrow below shows there's more.
 */
@Composable
private fun StepPicture(stepIndex: Int, step: WelcomeStep, modifier: Modifier) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        // A new step starts at its top
        val scroll = key(stepIndex) { rememberScrollState() }
        val availableHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Constraints.Infinity
        ScaledToFit(
            availableHeight = availableHeight,
            modifier = Modifier
                .fadingEdges(scroll)
                .verticalScroll(scroll)
        ) {
            step.picture()
        }
        AnimatedVisibility(
            visible = scroll.canScrollForward,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MoreBelowHint()
        }
    }
}

/**
 * Lays out [content] at full width and natural height, then scales it down (never up) to fit
 * [availableHeight], but not below [MIN_PICTURE_SCALE]. It reports its scaled size, so whatever
 * still doesn't fit can scroll.
 */
@Composable
private fun ScaledToFit(availableHeight: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val scale = if (availableHeight == Constraints.Infinity || placeable.height <= availableHeight) 1f
        else (availableHeight.toFloat() / placeable.height).coerceAtLeast(MIN_PICTURE_SCALE)
        val height = (placeable.height * scale).roundToInt()
        layout(placeable.width, height) {
            // Scaling is about the center, so center the full-size placeable on the scaled box
            placeable.placeWithLayer(0, (height - placeable.height) / 2) {
                scaleX = scale
                scaleY = scale
            }
        }
    }
}

/** Fades out the top or bottom edge while there is more to scroll that way. */
private fun Modifier.fadingEdges(scroll: ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = 28.dp.toPx()
        if (scroll.canScrollBackward) {
            drawRect(
                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = fade),
                blendMode = BlendMode.DstIn
            )
        }
        if (scroll.canScrollForward) {
            drawRect(
                brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
                blendMode = BlendMode.DstIn
            )
        }
    }

/** A gently bobbing arrow: the picture goes on below. */
@Composable
private fun MoreBelowHint() {
    val bob by rememberInfiniteTransition(label = "moreBelow").animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "moreBelowBob"
    )
    Box(
        modifier = Modifier
            .offset(y = bob.dp)
            .size(28.dp)
            .goldLeaf(LocalAppTheme.current, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.KeyboardArrowDown,
            contentDescription = str(R.string.welcome_scroll_more),
            tint = if (LocalAppTheme.current.isLightAccent) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StepControls(stepIndex: Int, stepCount: Int, onSkip: () -> Unit, onBack: () -> Unit, onNext: () -> Unit) {
    val appTheme = LocalAppTheme.current
    val colorGold = appTheme.primaryColor
    val isLast = stepIndex == stepCount - 1
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(stepCount) { i ->
                Box(
                    modifier = Modifier
                        .size(if (i == stepIndex) 8.dp else 6.dp)
                        .background(if (i == stepIndex) colorGold else MaterialTheme.colorScheme.tertiaryContainer, CircleShape)
                )
            }
        }
        // Wraps onto a second line when the words are too long to sit side by side
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            if (isLast) {
                Spacer(Modifier.width(1.dp))
            } else {
                TextButton(onClick = onSkip) {
                    Text(text = str(R.string.welcome_skip), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (stepIndex > 0) {
                    TextButton(onClick = onBack) {
                        Text(text = str(R.string.common_back), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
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
                        text = str(
                            when {
                                isLast -> R.string.welcome_lets_start
                                stepIndex == 0 -> R.string.welcome_show_me
                                else -> R.string.welcome_next
                            }
                        ),
                        fontWeight = FontWeight.Black,
                        autoSize = wholeWords(),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
