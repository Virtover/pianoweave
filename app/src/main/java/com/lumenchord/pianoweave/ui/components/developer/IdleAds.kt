package com.lumenchord.pianoweave.ui.components.developer

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.api.DeveloperAd
import com.lumenchord.pianoweave.ui.theme.DisplayFontFamily
import com.lumenchord.pianoweave.ui.theme.LetterFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What an ad's banner shows, drawn in [AdArt]. */
enum class AdArtKind { LonelyPiano, WholeRest, ServerLog, GpuAlbum, Statue, Metronome, SpinClass, Newspaper, Coffee, Prize }

/**
 * A made-up ad for a made-up product: silly, never rude, from the app's own world. [colors] tint its banner;
 * none of them names or looks like a real brand.
 */
data class IdleAd(
    val product: String,
    val headline: String,
    val body: String,
    val cta: String,
    val art: AdArtKind,
    val colors: List<Color>,
    /** The server's ads choose one; the app's own keep the theme's. */
    val font: FontFamily? = null,
    /** A server ad's images, shown in turn instead of [art]. */
    val images: List<File> = emptyList()
)

private val artNames = mapOf(
    "lonely_piano" to AdArtKind.LonelyPiano, "whole_rest" to AdArtKind.WholeRest, "server_log" to AdArtKind.ServerLog,
    "gpu_album" to AdArtKind.GpuAlbum, "statue" to AdArtKind.Statue, "metronome" to AdArtKind.Metronome,
    "spin_class" to AdArtKind.SpinClass, "newspaper" to AdArtKind.Newspaper, "coffee" to AdArtKind.Coffee,
    "prize" to AdArtKind.Prize
)

private val fonts = mapOf(
    "display" to DisplayFontFamily, "letter" to LetterFontFamily, "sans" to FontFamily.SansSerif,
    "serif" to FontFamily.Serif, "mono" to FontFamily.Monospace, "cursive" to FontFamily.Cursive
)

/** A server's ad as the screen draws it: random font, drawing or colours where it leaves them to the app. */
internal fun DeveloperAd.toIdleAd(context: Context): IdleAd {
    val parsed = colors?.mapNotNull { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
    return IdleAd(
        product = product,
        headline = headline,
        body = body,
        cta = cta,
        art = artNames[art] ?: AdArtKind.entries.random(),
        colors = parsed?.takeIf { it.size == 2 } ?: idleAds.random().colors,
        font = fonts[font] ?: fonts.values.random(),
        images = images.orEmpty().map { DeveloperAdStore.imageFile(context, it) }
    )
}

/** The server's ads, when it has any, three times in four; else the app's own. */
internal fun pickIdleAd(context: Context): IdleAd {
    val fromServer = DeveloperAdStore.ads
    return if (fromServer.isNotEmpty() && Random.nextInt(4) != 0) fromServer.random().toIdleAd(context) else idleAds.random()
}

internal val idleAds = listOf(
    IdleAd(
        "Lonely Piano Rescue", "88 keys. 0 visitors.",
        "This piano hasn't been touched in two minutes. Adopt it today: one tap is all it takes.",
        "Adopt now", AdArtKind.LonelyPiano, listOf(Color(0xFF3A6FF7), Color(0xFF8A4DFF))
    ),
    IdleAd(
        "Silence Edition™", "We transcribed your last two minutes",
        "Result: one whole rest. 100% accurate. Zero wrong notes. Now free for developers.",
        "Download the rest", AdArtKind.WholeRest, listOf(Color(0xFF0F9D8A), Color(0xFF46D38C))
    ),
    IdleAd(
        "Server Logs Premium", "Live logs, now in colour",
        "WARN developer.idle: 120 s without input. ERROR maxwell: refuses to stop spinning. Subscribe for more.",
        "Tail -f now", AdArtKind.ServerLog, listOf(Color(0xFF1B1F2A), Color(0xFF3B4660))
    ),
    IdleAd(
        "GPU Fan Noise, Vol. 1", "The album nobody asked for",
        "Recorded live while the GPU waited two minutes for a job. 12 tracks of pure whirring.",
        "Stream it", AdArtKind.GpuAlbum, listOf(Color(0xFF76B82A), Color(0xFF2E7D32))
    ),
    IdleAd(
        "Statue Pro", "Achievement unlocked: Statue",
        "You held perfectly still for two minutes. Upgrade to Statue Pro and hold still for three!",
        "Claim trophy", AdArtKind.Statue, listOf(Color(0xFFE0A800), Color(0xFFFF7A00))
    ),
    IdleAd(
        "Metronome Plus", "Now ticks for nobody",
        "240 beats at 120 BPM and you came in zero times. Metronome Plus keeps going anyway.",
        "Tick tock", AdArtKind.Metronome, listOf(Color(0xFFD94848), Color(0xFF8E2DE2))
    ),
    IdleAd(
        "Maxwell Spin Class", "60 seconds of pure rotation",
        "Join Maxwell for his famous spin class. Dizziness included at no extra cost.",
        "Book a spin", AdArtKind.SpinClass, listOf(Color(0xFF1E1E1E), Color(0xFF5A5A5A))
    ),
    IdleAd(
        "The Daily Keys", "BREAKING: developer stares at screen",
        "Local developer goes two minutes without blinking. Experts say a spinning cat may be involved.",
        "Read more", AdArtKind.Newspaper, listOf(Color(0xFF6D5B48), Color(0xFFB39B7D))
    ),
    IdleAd(
        "Developer Fuel", "Running low on you?",
        "Two minutes idle is a sure sign. One cup and you're back to fixing the bug you made yesterday.",
        "Refuel", AdArtKind.Coffee, listOf(Color(0xFF6F4E37), Color(0xFFC08552))
    ),
    // A prize "win" for developers to laugh at: there are no tokens, and every button only brings them back
    IdleAd(
        "Piano Weave", "Dzień dobry!",
        "Wygrałeś 2137 tokenów do wykorzystania w Piano Weave! Odbierz je, zanim Maxwell je zje.",
        "Odbierz nagrodę", AdArtKind.Prize, listOf(Color(0xFFFF3D7F), Color(0xFFFFB300))
    )
)

/**
 * The idle notice as a fake full-screen ad: an "AD" badge, a drawn, gently moving banner, a call to action, and
 * "Skip ad" after a short countdown, as real ads do. Every button brings the developer back.
 */
@Composable
internal fun IdleAdScreen(onClose: () -> Unit, prize: Boolean = false) {
    val context = LocalContext.current
    val ad = remember { if (prize) idleAds.first { it.art == AdArtKind.Prize } else pickIdleAd(context) }
    // The prize "win" gets the loud layout such ads have
    if (ad.art == AdArtKind.Prize && ad.images.isEmpty()) {
        PrizeAdScreen(ad, onClose)
        return
    }
    var skipIn by remember { mutableIntStateOf(3) }
    LaunchedEffect(Unit) {
        while (skipIn > 0) {
            delay(1_000)
            skipIn--
        }
    }
    val background = MaterialTheme.colorScheme.background
    val accent = ad.colors.last()

    // Back works at once: only the button pretends to make you wait
    FullScreenWindow(onDismiss = onClose, dim = true) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(background)
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.18f), Color.Transparent)))
        ) {
            val screenHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = screenHeight)
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth().widthIn(max = 520.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "AD",
                        color = Color.Black,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFFFD43B))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Sponsored by Maxwell",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onClose,
                        enabled = skipIn == 0,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Text(if (skipIn > 0) "Skip ad in $skipIn" else "Skip ad ›", fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(16.dp))

                Surface(
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                    shadowElevation = 8.dp
                ) {
                    Column {
                        val banner = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .background(Brush.linearGradient(ad.colors))
                        if (ad.images.isNotEmpty()) AdImages(ad.images, banner) else AdArt(ad = ad, modifier = banner)
                        Column(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                ad.product.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = ad.font,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                ad.headline,
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = ad.font,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            Text(ad.body, style = MaterialTheme.typography.bodyLarge, fontFamily = ad.font, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onClose,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                            ) {
                                Text(ad.cta, fontWeight = FontWeight.Bold, fontSize = 17.sp, fontFamily = ad.font)
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(16.dp))
                Text(
                    "Not a real ad. Developer accounts only; switch it off in Settings → Developer.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * A server ad's images, one after another every two and a half seconds, fading. Decoded off the main thread at
 * about the banner's size; one that can't be decoded is skipped.
 */
@Composable
private fun AdImages(files: List<File>, modifier: Modifier) {
    val bitmaps by produceState<List<ImageBitmap>>(emptyList(), files) {
        value = withContext(Dispatchers.IO) { files.mapNotNull { decodeBanner(it) } }
    }
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(bitmaps.size) {
        while (bitmaps.size > 1) {
            delay(2_500)
            index = (index + 1) % bitmaps.size
        }
    }
    Box(modifier) {
        Crossfade(targetState = bitmaps.getOrNull(index % bitmaps.size.coerceAtLeast(1)), label = "ad image") { bitmap ->
            if (bitmap != null) {
                Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * At most about 1080 px a side whatever the image claims, so a small file declaring huge dimensions can't exhaust
 * memory; one that is still too large after sampling, or can't be read, is skipped.
 */
private fun decodeBanner(file: File): ImageBitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        null
    } else {
        var sample = 1
        while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1080) sample *= 2
        if (bounds.outWidth.toLong() / sample * (bounds.outHeight / sample) > 4_000_000L) null
        else BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }
} catch (e: Throwable) {
    // OutOfMemoryError included: a banner is never worth the app
    null
}

/** The banner's picture, drawn and slowly moving; [t] runs 0 → 1 every two seconds. */
@Composable
internal fun AdArt(ad: IdleAd, modifier: Modifier) {
    val t by rememberInfiniteTransition(label = "ad").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_000, easing = LinearEasing), RepeatMode.Restart),
        label = "t"
    )
    if (ad.art == AdArtKind.Prize) {
        // The prize: rays, confetti and a bouncing gift spilling coins, under the big number
        Box(modifier, contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize()) { prize(t) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 14.dp)) {
                Text(
                    "2137",
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFFF3B0),
                    modifier = Modifier.graphicsLayer {
                        val pop = 1f + 0.06f * sin(t * 4 * PI).toFloat()
                        scaleX = pop
                        scaleY = pop
                    },
                    style = MaterialTheme.typography.displaySmall.copy(
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xAA7A1F00), Offset(0f, 6f), 12f)
                    )
                )
                Text("TOKENÓW", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 4.sp, color = Color.White)
            }
        }
        return
    }
    if (ad.art == AdArtKind.SpinClass) {
        // Maxwell himself, turning, with stars about him
        Box(modifier, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { orbitingStars(t) }
            Maxwell(glow = Color.White, modifier = Modifier.size(170.dp), angleDegrees = t * 360f)
        }
        return
    }
    Canvas(modifier) {
        sparkles(t)
        when (ad.art) {
            AdArtKind.LonelyPiano -> lonelyPiano(t)
            AdArtKind.WholeRest -> wholeRest(t)
            AdArtKind.ServerLog -> serverLog(t)
            AdArtKind.GpuAlbum -> gpuAlbum(t)
            AdArtKind.Statue -> trophy(t)
            AdArtKind.Metronome -> metronome(t)
            AdArtKind.Newspaper -> newspaper(t)
            AdArtKind.Coffee -> coffee(t)
            AdArtKind.SpinClass, AdArtKind.Prize -> Unit
        }
    }
}

private fun wave(t: Float, phase: Float = 0f) = sin((t + phase) * 2 * PI).toFloat()

private fun DrawScope.sparkles(t: Float) {
    val spots = listOf(0.1f to 0.2f, 0.85f to 0.15f, 0.92f to 0.7f, 0.06f to 0.78f, 0.5f to 0.08f)
    spots.forEachIndexed { i, (fx, fy) ->
        val a = 0.25f + 0.25f * wave(t, i * 0.2f)
        val c = Offset(size.width * fx, size.height * fy)
        val r = 6.dp.toPx()
        drawLine(Color.White.copy(alpha = a), c - Offset(r, 0f), c + Offset(r, 0f), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Color.White.copy(alpha = a), c - Offset(0f, r), c + Offset(0f, r), 2.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.orbitingStars(t: Float) {
    val center = Offset(size.width / 2, size.height / 2)
    for (i in 0 until 5) {
        val angle = (t + i / 5f) * 2 * PI
        val p = center + Offset((cos(angle) * size.width * 0.3f).toFloat(), (sin(angle) * size.height * 0.32f).toFloat())
        drawStar(p, 9.dp.toPx(), Color(0xFFFFE066))
    }
}

private fun DrawScope.drawStar(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else radius * 0.45f
        val a = -PI / 2 + i * PI / 5
        val p = center + Offset((cos(a) * r).toFloat(), (sin(a) * r).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, color)
}

private fun DrawScope.lonelyPiano(t: Float) {
    val w = size.width.coerceAtMost(size.height * 2f) * 0.8f
    val left = (size.width - w) / 2
    val top = size.height * 0.42f
    val h = size.height * 0.42f
    val keyW = w / 14
    drawRoundRect(Color(0xFF111111), Offset(left - 6f, top - 6f), Size(w + 12f, h + 12f), CornerRadius(10f))
    for (i in 0 until 14) {
        // One key, now and then, hopefully pressed: nobody comes
        val pressed = i == ((t * 14).toInt() % 14)
        drawRoundRect(
            if (pressed) Color(0xFFE8E8F0) else Color.White,
            Offset(left + i * keyW + 1f, top),
            Size(keyW - 2f, h),
            CornerRadius(4f)
        )
    }
    for (i in 0 until 13) {
        if (i % 7 == 2 || i % 7 == 6) continue
        drawRoundRect(Color(0xFF111111), Offset(left + (i + 1) * keyW - keyW * 0.3f, top), Size(keyW * 0.6f, h * 0.6f), CornerRadius(3f))
    }
    // A sad face over it, with a tear that falls
    val face = Offset(size.width / 2, size.height * 0.2f)
    val r = size.height * 0.12f
    drawCircle(Color(0xFFFFE066), r, face)
    drawCircle(Color.Black, r * 0.12f, face + Offset(-r * 0.35f, -r * 0.15f))
    drawCircle(Color.Black, r * 0.12f, face + Offset(r * 0.35f, -r * 0.15f))
    drawArc(Color.Black, 200f, 140f, false, face + Offset(-r * 0.45f, r * 0.25f), Size(r * 0.9f, r * 0.6f), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
    drawCircle(Color(0xFF66C7FF), r * 0.12f, face + Offset(-r * 0.35f, -r * 0.05f + r * 0.7f * t))
}

private fun DrawScope.wholeRest(t: Float) {
    val left = size.width * 0.12f
    val right = size.width * 0.88f
    val gap = size.height * 0.1f
    val top = size.height * 0.28f
    for (i in 0 until 5) {
        drawLine(Color.White.copy(alpha = 0.85f), Offset(left, top + i * gap), Offset(right, top + i * gap), 2.dp.toPx())
    }
    // The whole rest hangs from the fourth line, bobbing proudly
    val bob = wave(t) * 4.dp.toPx()
    val rw = size.width * 0.12f
    drawRect(Color.White, Offset(size.width / 2 - rw / 2, top + gap + bob), Size(rw, gap * 0.55f))
    drawLine(Color.White, Offset(size.width / 2 - rw * 0.8f, top + gap + bob), Offset(size.width / 2 + rw * 0.8f, top + gap + bob), 3.dp.toPx())
    // "100%" stamp
    drawStar(Offset(size.width * 0.8f, size.height * 0.82f), size.height * 0.1f, Color(0xFFFFE066))
}

private fun DrawScope.serverLog(t: Float) {
    val l = size.width * 0.1f
    val top = size.height * 0.12f
    val w = size.width * 0.8f
    val h = size.height * 0.76f
    drawRoundRect(Color(0xFF0B0E14), Offset(l, top), Size(w, h), CornerRadius(14f))
    drawRoundRect(Color(0xFF2A3142), Offset(l, top), Size(w, 22.dp.toPx()), CornerRadius(14f))
    listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840)).forEachIndexed { i, c ->
        drawCircle(c, 4.dp.toPx(), Offset(l + 14.dp.toPx() + i * 13.dp.toPx(), top + 11.dp.toPx()))
    }
    val lineColors = listOf(Color(0xFF8BE9FD), Color(0xFFF1FA8C), Color(0xFF50FA7B), Color(0xFFFF5555), Color(0xFFF1FA8C), Color(0xFFFF5555))
    val lines = ((t * 8).toInt() % 7)
    lineColors.take(lines.coerceAtLeast(1)).forEachIndexed { i, c ->
        val y = top + 34.dp.toPx() + i * 16.dp.toPx()
        drawLine(c.copy(alpha = 0.5f), Offset(l + 14.dp.toPx(), y), Offset(l + 36.dp.toPx(), y), 6.dp.toPx(), StrokeCap.Round)
        drawLine(c, Offset(l + 44.dp.toPx(), y), Offset(l + w * (0.45f + 0.08f * (i % 4)), y), 6.dp.toPx(), StrokeCap.Round)
    }
}

private fun DrawScope.gpuAlbum(t: Float) {
    val w = size.width * 0.62f
    val h = size.height * 0.42f
    val l = (size.width - w) / 2
    val top = size.height * 0.34f
    drawRoundRect(Color(0xFF1C1C1C), Offset(l, top), Size(w, h), CornerRadius(16f))
    drawRect(Color(0xFFC9A227), Offset(l + w * 0.1f, top + h), Size(w * 0.55f, 7.dp.toPx()))
    for (i in 0 until 2) {
        val c = Offset(l + w * (0.28f + i * 0.44f), top + h / 2)
        val r = h * 0.38f
        drawCircle(Color(0xFF333333), r, c)
        rotate(t * 360f * 3, c) {
            for (b in 0 until 7) {
                rotate(b * 360f / 7, c) {
                    drawOval(Color(0xFF888888), Offset(c.x - r * 0.12f, c.y - r * 0.92f), Size(r * 0.24f, r * 0.8f))
                }
            }
        }
        drawCircle(Color(0xFF555555), r * 0.22f, c)
    }
    // Notes floating off it: the album
    for (i in 0 until 3) {
        val p = (t + i / 3f) % 1f
        val x = size.width * (0.25f + 0.25f * i)
        val y = top - p * size.height * 0.28f
        translate(x, y) { noteGlyph(Color.White.copy(alpha = 1f - p), 10.dp.toPx()) }
    }
}

private fun DrawScope.noteGlyph(color: Color, r: Float) {
    drawOval(color, Offset(-r, -r * 0.6f), Size(r * 1.6f, r * 1.2f))
    drawLine(color, Offset(r * 0.55f, 0f), Offset(r * 0.55f, -r * 3f), r * 0.3f)
    drawLine(color, Offset(r * 0.55f, -r * 3f), Offset(r * 1.5f, -r * 2.2f), r * 0.3f)
}

private fun DrawScope.trophy(t: Float) {
    val c = size.width / 2
    val gold = Color(0xFFFFD43B)
    val top = size.height * 0.16f
    val cupW = size.height * 0.5f
    val cup = Path().apply {
        moveTo(c - cupW / 2, top)
        lineTo(c + cupW / 2, top)
        quadraticTo(c + cupW / 2, top + cupW * 0.85f, c, top + cupW * 0.85f)
        quadraticTo(c - cupW / 2, top + cupW * 0.85f, c - cupW / 2, top)
        close()
    }
    drawPath(cup, gold)
    drawArc(gold, 90f, 180f, false, Offset(c - cupW * 0.72f, top + cupW * 0.05f), Size(cupW * 0.4f, cupW * 0.4f), style = Stroke(6.dp.toPx()))
    drawArc(gold, 270f, 180f, false, Offset(c + cupW * 0.32f, top + cupW * 0.05f), Size(cupW * 0.4f, cupW * 0.4f), style = Stroke(6.dp.toPx()))
    drawRect(gold, Offset(c - cupW * 0.07f, top + cupW * 0.85f), Size(cupW * 0.14f, size.height * 0.1f))
    drawRoundRect(Color(0xFF6B4B16), Offset(c - cupW * 0.35f, size.height * 0.78f), Size(cupW * 0.7f, size.height * 0.12f), CornerRadius(6f))
    drawStar(Offset(c, top + cupW * 0.35f), cupW * 0.18f * (1f + 0.12f * wave(t)), Color.White)
}

private fun DrawScope.metronome(t: Float) {
    val c = size.width / 2
    val base = size.height * 0.88f
    val top = size.height * 0.1f
    val half = size.height * 0.32f
    val body = Path().apply {
        moveTo(c - half * 0.35f, top)
        lineTo(c + half * 0.35f, top)
        lineTo(c + half, base)
        lineTo(c - half, base)
        close()
    }
    drawPath(body, Color(0xFF3B1F14))
    drawPath(Path().apply {
        moveTo(c - half * 0.22f, top + 14f)
        lineTo(c + half * 0.22f, top + 14f)
        lineTo(c + half * 0.6f, base - 30f)
        lineTo(c - half * 0.6f, base - 30f)
        close()
    }, Color(0xFFF3E3C3))
    val pivot = Offset(c, base - 34f)
    rotate(wave(t) * 28f, pivot) {
        drawLine(Color(0xFF222222), pivot, Offset(c, top + 8f), 4.dp.toPx(), StrokeCap.Round)
        drawRect(Color(0xFFC9A227), Offset(c - 9.dp.toPx(), top + (base - top) * 0.3f), Size(18.dp.toPx(), 12.dp.toPx()))
    }
}

private fun DrawScope.newspaper(t: Float) {
    val w = size.width * 0.62f
    val h = size.height * 0.8f
    rotate(-6f + 2f * wave(t)) {
        val l = (size.width - w) / 2
        val top = (size.height - h) / 2
        drawRect(Color(0xFFF7F1E3), Offset(l, top), Size(w, h))
        drawRect(Color(0xFF222222), Offset(l + w * 0.08f, top + h * 0.07f), Size(w * 0.84f, h * 0.1f))
        drawRect(Color(0xFFD94848), Offset(l + w * 0.08f, top + h * 0.22f), Size(w * 0.5f, h * 0.06f))
        // The photo: a spinning cat, obviously
        drawRect(Color(0xFFCCC4B4), Offset(l + w * 0.08f, top + h * 0.34f), Size(w * 0.4f, h * 0.36f))
        drawCircle(Color(0xFF151515), h * 0.12f, Offset(l + w * 0.28f, top + h * 0.53f))
        drawCircle(Color.White, h * 0.05f, Offset(l + w * 0.28f, top + h * 0.57f))
        for (i in 0 until 6) {
            val y = top + h * (0.36f + i * 0.07f)
            drawLine(Color(0xFF888888), Offset(l + w * 0.54f, y), Offset(l + w * 0.92f, y), 3.dp.toPx())
        }
        for (i in 0 until 2) {
            val y = top + h * (0.8f + i * 0.07f)
            drawLine(Color(0xFF888888), Offset(l + w * 0.08f, y), Offset(l + w * 0.92f, y), 3.dp.toPx())
        }
    }
}

private val confettiColors = listOf(
    Color(0xFFFFFFFF), Color(0xFFFFE066), Color(0xFF4FD8FF), Color(0xFF6BFF7A), Color(0xFFB57BFF), Color(0xFFFF8A3D)
)

private fun DrawScope.prize(t: Float) {
    val center = Offset(size.width / 2, size.height * 0.42f)
    // Rays turning slowly behind everything
    rotate(t * 30f, center) {
        for (i in 0 until 12) {
            val a0 = (i * 30.0) * PI / 180
            val a1 = (i * 30.0 + 13) * PI / 180
            val r = size.maxDimension
            drawPath(Path().apply {
                moveTo(center.x, center.y)
                lineTo(center.x + (cos(a0) * r).toFloat(), center.y + (sin(a0) * r).toFloat())
                lineTo(center.x + (cos(a1) * r).toFloat(), center.y + (sin(a1) * r).toFloat())
                close()
            }, Color.White.copy(alpha = 0.12f))
        }
    }
    // Confetti falling and turning, each piece on its own lane and pace
    for (i in 0 until 36) {
        val seed = i * 7919
        val lane = (seed % 997) / 997f
        val pace = 0.6f + (seed % 13) / 13f * 0.8f
        val p = (t * pace + (seed % 101) / 101f) % 1f
        val x = size.width * lane + sin((p * 4 + lane) * 2 * PI).toFloat() * 10.dp.toPx()
        val y = -20f + p * (size.height + 40f)
        rotate(p * 720f + i * 40f, Offset(x, y)) {
            drawRect(confettiColors[i % confettiColors.size], Offset(x - 4.dp.toPx(), y - 2.dp.toPx()), Size(8.dp.toPx(), 4.dp.toPx()))
        }
    }
    // The gift, hopping, its lid lifting as coins jump out
    val hop = kotlin.math.abs(sin(t * 2 * PI).toFloat())
    val boxW = size.height * 0.34f
    val boxH = size.height * 0.24f
    val left = size.width / 2 - boxW / 2
    val top = size.height * 0.98f - boxH - hop * 6.dp.toPx()
    for (i in 0 until 5) {
        val p = (t * 2 + i / 5f) % 1f
        val cx = size.width / 2 + (i - 2) * boxW * 0.28f * p
        val cy = top - p * size.height * 0.32f + p * p * size.height * 0.2f
        val r = 7.dp.toPx()
        drawCircle(Color(0xFFFFC107).copy(alpha = 1f - p * 0.6f), r, Offset(cx, cy))
        drawCircle(Color(0xFFFFE57F).copy(alpha = 1f - p * 0.6f), r * 0.6f, Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
    }
    drawRoundRect(Color(0xFFE53950), Offset(left, top), Size(boxW, boxH), CornerRadius(6f))
    drawRect(Color(0xFFFFD54F), Offset(size.width / 2 - boxW * 0.08f, top), Size(boxW * 0.16f, boxH))
    rotate(-8f * hop, Offset(left, top)) {
        val lidTop = top - boxH * 0.28f - hop * 8.dp.toPx()
        drawRoundRect(Color(0xFFF0475E), Offset(left - boxW * 0.06f, lidTop), Size(boxW * 1.12f, boxH * 0.28f), CornerRadius(6f))
        drawRect(Color(0xFFFFD54F), Offset(size.width / 2 - boxW * 0.08f, lidTop), Size(boxW * 0.16f, boxH * 0.28f))
        // The bow
        val knot = Offset(size.width / 2, lidTop)
        drawOval(Color(0xFFFFD54F), Offset(knot.x - boxW * 0.32f, knot.y - boxH * 0.3f), Size(boxW * 0.3f, boxH * 0.3f), style = Stroke(5.dp.toPx()))
        drawOval(Color(0xFFFFD54F), Offset(knot.x + boxW * 0.02f, knot.y - boxH * 0.3f), Size(boxW * 0.3f, boxH * 0.3f), style = Stroke(5.dp.toPx()))
        drawCircle(Color(0xFFFFB300), 5.dp.toPx(), knot)
    }
}

private fun DrawScope.coffee(t: Float) {
    val c = size.width / 2
    val cupW = size.height * 0.5f
    val top = size.height * 0.42f
    val h = size.height * 0.42f
    drawOval(Color(0xFFEEE6DA), Offset(c - cupW * 0.85f, top + h - 10f), Size(cupW * 1.7f, 26f))
    drawRoundRect(Color.White, Offset(c - cupW / 2, top), Size(cupW, h), CornerRadius(10f, 30f))
    drawArc(Color.White, -90f, 180f, false, Offset(c + cupW * 0.35f, top + h * 0.15f), Size(cupW * 0.4f, h * 0.45f), style = Stroke(7.dp.toPx()))
    drawOval(Color(0xFF4A2C1A), Offset(c - cupW * 0.45f, top - 6f), Size(cupW * 0.9f, 16f))
    // Steam rising in waves
    for (i in -1..1) {
        val path = Path()
        val x0 = c + i * cupW * 0.25f
        for (s in 0..20) {
            val f = s / 20f
            val y = top - 12f - f * size.height * 0.3f
            val x = x0 + sin((f * 3 + t) * 2 * PI).toFloat() * 8.dp.toPx()
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Color.White.copy(alpha = 0.6f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
    }
}
