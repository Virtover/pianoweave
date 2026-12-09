package com.lumenchord.pianoweave.ui.components.developer

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import kotlin.random.Random

/** What a developer left alone gets: nothing yet, Maxwell after a minute, the notice after two. */
enum class IdleStage { None, Maxwell, Notice }

const val MAXWELL_AFTER_MILLIS = 60_000L
const val IDLE_NOTICE_AFTER_MILLIS = 120_000L

fun idleStage(idleMillis: Long): IdleStage = when {
    idleMillis >= IDLE_NOTICE_AFTER_MILLIS -> IdleStage.Notice
    idleMillis >= MAXWELL_AFTER_MILLIS -> IdleStage.Maxwell
    else -> IdleStage.None
}

/**
 * When the user last did anything: [poke]d by the activity's window (MainActivity.onUserInteraction) and, as
 * dialogs are windows of their own, by every [DialogSurface][com.lumenchord.pianoweave.ui.components.DialogSurface]
 * through [reportsActivity]. A plain field, not state: written on every touch, read twice a second.
 */
object DeveloperIdle {
    @Volatile
    private var lastActivity = SystemClock.uptimeMillis()

    fun poke() {
        lastActivity = SystemClock.uptimeMillis()
    }

    fun idleMillis(): Long = SystemClock.uptimeMillis() - lastActivity
}

/** Any touch inside counts as the user being there; sees events before the content and consumes none. */
fun Modifier.reportsActivity(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            DeveloperIdle.poke()
        }
    }
}

/**
 * Developer accounts only (either background, Developer or Regular), unless switched off in Settings → Developer:
 * after a minute without a touch Maxwell spins and bounces about the screen like the DVD logo, over Learn, the
 * Library, Settings or the piano roll; after two a full-screen fake ad (IdleAds.kt) sells something silly. A touch sends Maxwell
 * away; the notice goes with its button. A playing song counts as the user being there.
 */
@Composable
fun DeveloperIdleHost(enabled: Boolean, busy: Boolean) {
    var stage by remember { mutableStateOf(IdleStage.None) }
    LaunchedEffect(enabled) {
        // Turning it on (or becoming a developer) starts the count from now, not from the last touch
        DeveloperIdle.poke()
        stage = IdleStage.None
        if (!enabled) return@LaunchedEffect
        while (true) {
            stage = idleStage(DeveloperIdle.idleMillis())
            delay(250)
        }
    }
    LaunchedEffect(busy, enabled) {
        while (busy && enabled) {
            DeveloperIdle.poke()
            delay(1_000)
        }
    }
    when (stage) {
        IdleStage.None -> Unit
        IdleStage.Maxwell -> MaxwellScreen(onTouch = { DeveloperIdle.poke(); stage = IdleStage.None })
        IdleStage.Notice -> IdleAdScreen(onClose = { DeveloperIdle.poke(); stage = IdleStage.None })
    }
}

/** A window over everything else, Settings included, with the app's system bars kept hidden. */
@Composable
internal fun FullScreenWindow(onDismiss: () -> Unit, dim: Boolean, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        LaunchedEffect(view) {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                if (!dim) window.setDimAmount(0f)
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }
        content()
    }
}

// The DVD logo's colours, one more at each wall
private val bounceColors = listOf(
    Color(0xFFFF5A5A), Color(0xFFFFB443), Color(0xFFFFF15A), Color(0xFF6BFF7A),
    Color(0xFF4FD8FF), Color(0xFF7A7BFF), Color(0xFFE266FF)
)

@Composable
private fun MaxwellScreen(onTouch: () -> Unit) {
    FullScreenWindow(onDismiss = onTouch, dim = false) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onTouch()
                    }
                }
        ) {
            val density = LocalDensity.current
            val catSize = 120.dp
            val labelHeight = 26.dp
            val boxWidth = with(density) { catSize.toPx() }
            val boxHeight = with(density) { (catSize + labelHeight).toPx() }
            val areaWidth = with(density) { maxWidth.toPx() }
            val areaHeight = with(density) { maxHeight.toPx() }
            val speed = with(density) { 110.dp.toPx() } // per second, both ways

            var x by remember { mutableFloatStateOf(Random.nextFloat() * (areaWidth - boxWidth).coerceAtLeast(0f)) }
            var y by remember { mutableFloatStateOf(Random.nextFloat() * (areaHeight - boxHeight).coerceAtLeast(0f)) }
            var dx by remember { mutableFloatStateOf(if (Random.nextBoolean()) speed else -speed) }
            var dy by remember { mutableFloatStateOf(if (Random.nextBoolean()) speed else -speed) }
            var colorIndex by remember { mutableIntStateOf(Random.nextInt(bounceColors.size)) }
            var spin by remember { mutableFloatStateOf(0f) }

            LaunchedEffect(areaWidth, areaHeight) {
                var last = 0L
                while (true) {
                    withFrameNanos { now ->
                        val seconds = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                        last = now
                        val maxX = (areaWidth - boxWidth).coerceAtLeast(0f)
                        val maxY = (areaHeight - boxHeight).coerceAtLeast(0f)
                        var hit = false
                        x += dx * seconds
                        y += dy * seconds
                        if (x <= 0f || x >= maxX) { x = x.coerceIn(0f, maxX); dx = -dx; hit = true }
                        if (y <= 0f || y >= maxY) { y = y.coerceIn(0f, maxY); dy = -dy; hit = true }
                        if (hit) colorIndex = (colorIndex + 1) % bounceColors.size
                        // One turn a second and a half, about his own upright axis
                        spin = (spin + seconds * 240f) % 360f
                    }
                }
            }

            val color = bounceColors[colorIndex]
            Column(
                modifier = Modifier
                    .offset { IntOffset(x.toInt(), y.toInt()) }
                    .width(catSize),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Maxwell(glow = color, modifier = Modifier.size(catSize), angleDegrees = spin)
                Text(
                    text = "maxwell",
                    color = color,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    letterSpacing = 2.sp,
                    modifier = Modifier.height(labelHeight)
                )
            }
        }
    }
}
