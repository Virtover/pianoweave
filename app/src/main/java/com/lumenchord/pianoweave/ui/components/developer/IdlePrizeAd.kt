package com.lumenchord.pianoweave.ui.components.developer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val Scream = Color(0xFFE0001B)
private val Gold = Color(0xFFFFD000)
private val Go = Color(0xFF1DB954)

/**
 * The prize "win", as loud as such ads get, to laugh at: a sunburst, confetti, a flashing frame, a countdown that
 * runs out and starts again, a count of winners that only grows, bouncing arrows and a button that won't sit still.
 * There are no tokens: every button only brings the developer back, and the small print says so.
 */
@Composable
internal fun PrizeAdScreen(ad: IdleAd, onClose: () -> Unit) {
    val t by rememberInfiniteTransition(label = "prize").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2_000, easing = LinearEasing), RepeatMode.Restart), label = "t"
    )
    var secondsLeft by remember { mutableIntStateOf(59) }
    var extended by remember { mutableStateOf(false) }
    var winners by remember { mutableIntStateOf(2136) }
    var skipIn by remember { mutableIntStateOf(5) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            if (skipIn > 0) skipIn--
            if (secondsLeft == 0) {
                // The offer "expires", then is generously extended, forever
                secondsLeft = 59
                extended = true
            } else {
                secondsLeft--
            }
            if (Random.nextInt(3) == 0) winners += Random.nextInt(1, 4)
        }
    }
    val flash = (t * 8).toInt() % 2 == 0
    val pulse = 1f + 0.07f * sin(t * 6 * PI).toFloat()

    FullScreenWindow(onDismiss = onClose, dim = true) {
        Box(Modifier.fillMaxSize().background(Color(0xFF2B0057))) {
            Canvas(Modifier.fillMaxSize()) { sunburst(t); screenConfetti(t) }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Marquee("!!! DARMOWE TOKENY !!! KLIKNIJ TERAZ !!! TYLKO DZIŚ !!! 100% LEGIT !!! ", Gold, Scream)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().widthIn(max = 520.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "AD",
                        color = Color.Black,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFFFFD43B))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sponsored by Maxwell", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    // The tiny close, as such ads hide it
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (skipIn == 0) 0.25f else 0.1f))
                            .clickable(enabled = skipIn == 0, onClick = onClose),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (skipIn > 0) "$skipIn" else "✕", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(10.dp))

                Text(
                    "🎉 GRATULACJE! 🎉",
                    color = if (flash) Gold else Color(0xFF00FF66),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    // The cheapest look there is
                    fontFamily = FontFamily.Cursive,
                    textAlign = TextAlign.Center,
                    style = TextStyle(shadow = Shadow(Scream, Offset(3f, 3f), 0f)),
                    modifier = Modifier.rotate(-3f + 3f * sin(t * 2 * PI).toFloat())
                )
                Text(
                    "Jesteś 1 000 000. pianistą dzisiaj!!!",
                    color = Color(0xFFFFFF00),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Cursive,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.background(Color(0xFFFF00AA)).padding(horizontal = 8.dp, vertical = 2.dp)
                )
                Text("★★★★★  2137 opinii  „Działa!!!” – Maxwell", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))

                Surface(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .rotate(sin(t * 4 * PI).toFloat() * 0.8f),
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(6.dp, if (flash) Scream else Gold),
                    shadowElevation = 16.dp
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AdArt(
                            ad = ad,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .background(Brush.linearGradient(ad.colors))
                        )
                        Column(
                            Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(ad.headline, color = Color(0xFF111111), fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                            Text(ad.body, color = Color(0xFF222222), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Text(
                                if (extended) "⏰ PRZEDŁUŻYLIŚMY OFERTĘ! Wygasa za 00:%02d".format(secondsLeft)
                                else "⏰ Oferta wygasa za 00:%02d".format(secondsLeft),
                                color = Scream,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (flash) Color(0xFFFFF0F0) else Color.White)
                                    .border(2.dp, Scream, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                            Text(
                                "🔥 Nagrodę odebrało już ${"%,d".format(winners).replace(',', ' ')} osób!",
                                color = Color(0xFF444444),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "👇 👇 👇",
                                fontSize = 26.sp,
                                modifier = Modifier.offset(y = (6 * sin(t * 6 * PI)).dp)
                            )
                            Button(
                                onClick = onClose,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp)
                                    .graphicsLayer {
                                        scaleX = pulse
                                        scaleY = pulse
                                        // A wiggle now and then, as if it wanted to be pressed
                                        rotationZ = if ((t * 4).toInt() % 4 == 0) sin(t * 40 * PI).toFloat() * 3f else 0f
                                    },
                                shape = RoundedCornerShape(30.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Go, contentColor = Color.White),
                                border = BorderStroke(3.dp, Color(0xFF0E7A36))
                            ) {
                                Text("✅ ${ad.cta.uppercase()}!!!", fontSize = 20.sp, fontWeight = FontWeight.Black)
                            }
                            Text(
                                "Nie, dziękuję, nie lubię darmowych tokenów",
                                color = Color(0xFF999999),
                                fontSize = 12.sp,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier.clickable(onClick = onClose).padding(4.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Marquee("🎁 WYGRAŁEŚ 🎁 2137 TOKENÓW 🎁 ODBIERZ 🎁 NIE ZAMYKAJ TEJ STRONY 🎁 ", Color.White, Color(0xFF00A2FF), reverse = true)
                Spacer(Modifier.height(10.dp))
                Text(
                    "* To nie jest prawdziwa nagroda. Tokenów nie ma, Maxwell je zjadł. Konta developera tylko; " +
                        "wyłączysz to w Settings → Developer.",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 520.dp)
                )
            }
        }
    }
}

/** A strip of shouting that scrolls by forever, like the cheapest banners. */
@Composable
private fun Marquee(text: String, color: Color, background: Color, reverse: Boolean = false) {
    Box(
        Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(background)
            .padding(vertical = 3.dp)
    ) {
        Text(
            text.repeat(3),
            color = color,
            fontSize = 14.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            modifier = Modifier.basicMarquee(
                iterations = Int.MAX_VALUE,
                initialDelayMillis = 0,
                repeatDelayMillis = 0,
                velocity = if (reverse) (-70).dp else 70.dp
            )
        )
    }
}

/** Gold and purple rays turning behind the whole screen. */
private fun DrawScope.sunburst(t: Float) {
    val center = Offset(size.width / 2, size.height * 0.3f)
    val r = size.maxDimension * 1.2f
    rotate(t * 45f, center) {
        for (i in 0 until 16) {
            val a0 = i * 2 * PI / 16
            val a1 = a0 + PI / 16
            drawPath(Path().apply {
                moveTo(center.x, center.y)
                lineTo(center.x + (cos(a0) * r).toFloat(), center.y + (sin(a0) * r).toFloat())
                lineTo(center.x + (cos(a1) * r).toFloat(), center.y + (sin(a1) * r).toFloat())
                close()
            }, Color(0xFF6A00C9).copy(alpha = 0.55f))
        }
    }
    drawCircle(
        Brush.radialGradient(listOf(Gold.copy(alpha = 0.5f), Color.Transparent), center = center, radius = size.minDimension * 0.6f),
        radius = size.minDimension * 0.6f,
        center = center
    )
}

private val screenConfettiColors = listOf(Gold, Scream, Color(0xFF4FD8FF), Color(0xFF6BFF7A), Color.White, Color(0xFFFF66C4))

private fun DrawScope.screenConfetti(t: Float) {
    for (i in 0 until 60) {
        val seed = i * 104729
        val lane = (seed % 1009) / 1009f
        val pace = 0.35f + (seed % 17) / 17f * 0.5f
        val p = (t * pace + (seed % 97) / 97f) % 1f
        val x = size.width * lane + sin((p * 3 + lane) * 2 * PI).toFloat() * 14.dp.toPx()
        val y = -30f + p * (size.height + 60f)
        rotate(p * 900f + i * 30f, Offset(x, y)) {
            drawRect(screenConfettiColors[i % screenConfettiColors.size], Offset(x - 5.dp.toPx(), y - 2.5.dp.toPx()), Size(10.dp.toPx(), 5.dp.toPx()))
        }
    }
}
