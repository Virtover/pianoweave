package com.lumenchord.pianoweave.ui.screens.pianoroll

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.theme.Ink
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * The sheet music swipe's tip, shown as the gesture itself rather than told: a fingertip glides across the falling
 * notes, left and then right, a short trail behind it, while the notes give a little the same way ([onNudge], px,
 * for the stage to follow) and the side the sheet music would come from glows. A short caption under it names
 * what the swipe brings; a tap on the caption closes it. It draws over the notes and takes no touches but the
 * caption's, so a real swipe made while it shows simply works.
 */
@Composable
internal fun BoxScope.SheetSwipeHint(visible: Boolean, onDismiss: () -> Unit, onNudge: (Float) -> Unit) {
    val accent = LocalAppTheme.current.primaryColor
    val nudge by rememberUpdatedState(onNudge)
    // One stroke at a time: its direction (-1 left, 1 right) and how far along it is (0..1)
    val stroke = remember { Animatable(0f) }
    var direction by remember { mutableIntStateOf(-1) }
    var shown by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(visible) {
        if (!visible) {
            nudge(0f)
            return@LaunchedEffect
        }
        try {
            delay(250)
            // Left (the sheet comes in from the right), right, and left once more; then it rests
            for (dir in intArrayOf(-1, 1, -1)) {
                direction = dir
                stroke.snapTo(0f)
                shown = 1f
                stroke.animateTo(1f, tween(STROKE_MILLIS, easing = FastOutSlowInEasing))
                shown = 0f
                delay(PAUSE_MILLIS)
            }
        } finally {
            nudge(0f)
        }
    }
    val density = LocalDensity.current.density
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        // The stage follows the fingertip a little and springs back, as if it was being pulled aside
        snapshotFlow { if (shown > 0f) direction * NUDGE_DP * density * sin(PI * stroke.value).toFloat() else 0f }
            .collect { nudge(it) }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240, easing = LinearEasing)),
        exit = fadeOut(tween(220)),
        modifier = Modifier.matchParentSize()
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (shown == 0f) return@Canvas
            val t = stroke.value
            val reach = TRAVEL_DP.dp.toPx()
            val centre = Offset(size.width / 2f, size.height * 0.42f)
            val x = centre.x + direction * reach * t
            // In over the first part of the stroke, out over the last
            val alpha = (minOf(t / 0.18f, (1f - t) / 0.3f)).coerceIn(0f, 1f)
            // The side the sheet comes from: the edge the finger moves away from
            val edgeWidth = 36.dp.toPx()
            val edgeAlpha = 0.28f * sin(PI * t).toFloat()
            val fromRight = direction < 0
            drawRect(
                Brush.horizontalGradient(
                    if (fromRight) listOf(Color.Transparent, accent.copy(alpha = edgeAlpha))
                    else listOf(accent.copy(alpha = edgeAlpha), Color.Transparent),
                    startX = if (fromRight) size.width - edgeWidth else 0f,
                    endX = if (fromRight) size.width else edgeWidth
                ),
                topLeft = Offset(if (fromRight) size.width - edgeWidth else 0f, 0f),
                size = Size(edgeWidth, size.height)
            )
            // The trail: from where the stroke began to the fingertip, fading behind it
            val start = centre.x
            drawLine(
                Brush.horizontalGradient(
                    listOf(Ink.copy(alpha = 0f), Ink.copy(alpha = 0.35f * alpha)),
                    startX = start,
                    endX = x
                ),
                Offset(start, centre.y),
                Offset(x, centre.y),
                strokeWidth = 10.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
            // The fingertip: a soft light disc with an accent ring
            val radius = 17.dp.toPx()
            drawCircle(Ink.copy(alpha = 0.16f * alpha), radius = radius * 1.7f, center = Offset(x, centre.y))
            drawCircle(Ink.copy(alpha = 0.55f * alpha), radius = radius, center = Offset(x, centre.y))
            drawCircle(accent.copy(alpha = 0.9f * alpha), radius = radius, center = Offset(x, centre.y), style = Stroke(width = 2.dp.toPx()))
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(220)),
        modifier = Modifier
            .align(Alignment.Center)
            .padding(top = 120.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = ColorSurface.copy(alpha = 0.92f),
                border = BorderStroke(0.5.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .clickable(onClickLabel = "Close tip", onClick = onDismiss)
            ) {
                Text(
                    "‹  Swipe for sheet music  ›",
                    color = Ink.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

private const val STROKE_MILLIS = 900
private const val PAUSE_MILLIS = 380L
private const val TRAVEL_DP = 90f
private const val NUDGE_DP = 14f
