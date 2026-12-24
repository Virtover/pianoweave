package com.lumenchord.pianoweave.ui.screens.learn.cards

import com.lumenchord.pianoweave.ui.components.RowOrColumn
import com.lumenchord.pianoweave.ui.components.wholeWords
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.heightIn
import com.lumenchord.pianoweave.plural
import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.ui.components.GrowingButton
import com.lumenchord.pianoweave.ui.theme.goldLeaf
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import com.lumenchord.pianoweave.ui.theme.onKeyButton
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme
import com.lumenchord.pianoweave.ui.theme.PillShape
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.ui.viewmodel.SelectedMediaFile
import com.lumenchord.pianoweave.ui.viewmodel.TranscriptionSource
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.lumenchord.pianoweave.ui.theme.Moods

/**
 * Link, file or microphone: what the card transcribes. Hand-built rather than a Material SegmentedButton,
 * which always reserves room for a checkmark and never shrinks its label, so "Record" ran into the
 * rounded end of a three-way row in portrait. Portrait says "Mic" instead, so the three segments share the width equally.
 */
@Composable
internal fun SourceSelector(
    selected: TranscriptionSource,
    enabled: Boolean,
    isCompact: Boolean,
    onSelect: (TranscriptionSource) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        Triple(TranscriptionSource.Link, str(R.string.source_link), Icons.Default.Link),
        Triple(TranscriptionSource.File, str(R.string.source_file), Icons.Default.AudioFile),
        Triple(TranscriptionSource.Record, str(R.string.source_mic), Icons.Default.Mic)
    )
    val accent = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val pill = RoundedCornerShape(percent = 50)
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // One size for every label, the largest at which all of them fit, so the segments read as a set
        // rather than each shrinking on its own.
        val segmentWidth = (maxWidth - WellPadding * 2 - SegmentDivider * (options.size - 1)) / options.size
        // With the icons if the labels fit beside them, closer together where a language's words are long; else the
        // icons give way: a label is never cut (a narrow card, a large font scale)
        val fit = remember(segmentWidth, labelStyle, density, options.map { it.second }) {
            fun fontSizeFor(iconRoom: Dp, least: Float = LabelMinFontSize, isTight: Boolean = false): Float? {
                val labelWidthsPx = options.indices.map { index ->
                    val padding = segmentPadding(isFirst = index == 0, isLast = index == options.lastIndex, isTight)
                    with(density) { (segmentWidth - padding - iconRoom).toPx() }
                }
                var size = LabelMaxFontSize
                while (options.indices.any { index ->
                        // Bold, as the chosen one is written
                        textMeasurer.measure(options[index].second, labelStyle.copy(fontSize = size.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                            .size.width > labelWidthsPx[index]
                    }) {
                    if (size <= least) return null
                    size -= 0.5f
                }
                return size
            }
            // Large type on a small phone, where equal segments would make the labels tiny: each as wide as its label needs
            fun byLabel(): SelectorFit {
                val room = with(density) { (segmentWidth * options.size).toPx() }
                val paddings = options.indices.map { with(density) { segmentPadding(it == 0, it == options.lastIndex).toPx() } }
                var size = LabelMaxFontSize
                while (true) {
                    val needed = options.indices.map { index ->
                        paddings[index] + textMeasurer.measure(options[index].second, labelStyle.copy(fontSize = size.sp, fontWeight = FontWeight.Bold), maxLines = 1).size.width
                    }
                    val spare = (room - needed.sum()) / options.size
                    if (spare >= 0f || size <= LabelLastFontSize) return SelectorFit(size, false, false, needed.map { it + spare.coerceAtLeast(0f) })
                    size -= 0.5f
                }
            }
            val equal = options.map { 1f }
            fontSizeFor(SegmentIconWithGap, LabelRoomyFontSize)?.let { SelectorFit(it, true, false, equal) }
                ?: fontSizeFor(TightIcon + TightIconGap, isTight = true)?.let { SelectorFit(it, true, true, equal) }
                ?: fontSizeFor(0.dp)?.let { SelectorFit(it, false, false, equal) }
                ?: byLabel()
        }
        val labelFontSize = fit.fontSize.sp
        val showIcons = fit.showIcons

        // A recessed well, the chosen part lifted out of it: in warm light by day, in the theme's gold by night
        val theme = LocalAppTheme.current
        val well = if (theme.isLight) MaterialTheme.colorScheme.tertiaryContainer else Color.Black.copy(alpha = 0.28f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 42.dp else 36.dp)
                .clip(pill)
                .background(well, pill)
                .border(1.dp, outline.copy(alpha = 0.5f), pill)
                .padding(WellPadding)
                .selectableGroup()
        ) {
            options.forEachIndexed { index, (source, label, icon) ->
                val isFirst = index == 0
                val isLast = index == options.lastIndex
                val isSelected = source == selected
                val shape = pill
                val contentColor = (if (isSelected) theme.onKeyButton else MaterialTheme.colorScheme.onSurfaceVariant)
                    .copy(alpha = if (enabled) 1f else 0.38f)

                if (!isFirst) Spacer(Modifier.width(SegmentDivider))
                Row(
                    modifier = Modifier
                        .weight(fit.shares[index])
                        .fillMaxHeight()
                        .then(
                            // Lit like the key buttons: gold leaf by day, the accent lit from above by night
                            if (isSelected) Modifier.goldLeaf(theme, shape) else Modifier
                        )
                        // The touch ripple in the segment's own pill, not its square
                        .clip(shape)
                        .selectable(
                            selected = isSelected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { onSelect(source) }
                        )
                        // The rounded ends eat into the outer segments, so their content keeps clear of the curve:
                        // the same on both sides, or the icon and label would sit off-centre in their segment
                        .padding(horizontal = segmentSidePadding(isFirst, isLast, fit.isTight)),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showIcons) {
                        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(if (fit.isTight) TightIcon else 18.dp))
                        Spacer(Modifier.width(if (fit.isTight) TightIconGap else 6.dp))
                    }
                    Text(
                        text = label,
                        color = contentColor,
                        style = labelStyle.copy(fontSize = labelFontSize, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                        maxLines = 1,
                        softWrap = false,
                        // Never an ellipsis: the sizes above leave the label room, and if even the smallest is
                        // too wide it is let out over the segment's padding rather than cut
                        overflow = TextOverflow.Visible
                    )
                }
            }
        }
    }
}

/**
 * The least width at which [SourceSelector] still shows its icons and its labels in full, at the current font
 * scale: three equal segments, each with room for its widest label at the smallest size, its icon and its
 * padding, plus the dividers and the well's own padding. A card that can give the selector this much keeps it
 * in the title row; otherwise it gets a row of its own.
 */
@Composable
internal fun rememberSourceSelectorMinWidth(): Dp {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.labelLarge.copy(fontSize = LabelMinFontSize.sp, fontWeight = FontWeight.Bold)
    return remember(density, labelStyle, str(R.string.source_link), str(R.string.source_file), str(R.string.source_mic)) {
        val labels = listOf(str(R.string.source_link), str(R.string.source_file), str(R.string.source_mic))
        val segment = labels.mapIndexed { index, label ->
            val textPx = textMeasurer.measure(label, labelStyle, maxLines = 1).size.width
            with(density) { textPx.toDp() } + SegmentIconWithGap + segmentPadding(index == 0, index == labels.lastIndex)
        }.max()
        // The well's padding at each end, and a little to spare for rounding
        segment * labels.size + SegmentDivider * (labels.size - 1) + WellPadding * 2 + 2.dp
    }
}

/** How [SourceSelector] fits its card: the labels' size, and the segments' shares of the width. */
private class SelectorFit(val fontSize: Float, val showIcons: Boolean, val isTight: Boolean, val shares: List<Float>)

private val SegmentDivider = 1.dp
/** Between the well's edge and the segments. */
private val WellPadding = 3.dp
/** Icon (18dp) plus the gap before the label. */
private val SegmentIconWithGap = 24.dp
/** The icon and its gap beside long words. */
private val TightIcon = 14.dp
private val TightIconGap = 3.dp
/** What the three icons take of [rememberSourceSelectorMinWidth]. */
internal val SourceIconsWidth = SegmentIconWithGap * 3
private const val LabelMaxFontSize = 14f
/** Below this, the icons and the space around them get smaller first ([TightIcon]). */
private const val LabelRoomyFontSize = 12f
private const val LabelMinFontSize = 10f
private const val LabelLastFontSize = 7f
/** Matches the segment padding: the outer ends keep clear of the pill's curve. */
private fun segmentPadding(isFirst: Boolean, isLast: Boolean, isTight: Boolean = false): Dp = segmentSidePadding(isFirst, isLast, isTight) * 2

/** Each side of a segment's content: more at the outer ends, equal left and right so the content is centred. */
private fun segmentSidePadding(isFirst: Boolean, isLast: Boolean, isTight: Boolean): Dp = when {
    isTight -> 5.dp
    isFirst || isLast -> 9.dp
    else -> 6.dp
}

/** The empty file slot: one large target that also says which files work and how big they may be. */
@Composable
internal fun ChooseFileArea(
    maxSizeMb: Float?,
    maxMinutes: Float?,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.secondary
    val limits = listOfNotNull(
        maxSizeMb?.let { str(R.string.source_limit_size, it.roundToInt()) },
        maxMinutes?.let { plural(R.plurals.source_limit_minutes, it.roundToInt()) }
    ).joinToString(" · ")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
                drawRoundRect(
                    color = accent.copy(alpha = 0.55f),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = DrawStroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
                    )
                )
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Default.UploadFile, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
        Text(
            text = str(R.string.source_choose_recording),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
            textAlign = TextAlign.Center
        )
        // No format list: the picker only offers files the server accepts.
        if (limits.isNotEmpty()) {
            Text(
                text = limits,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
        }
    }
}
/** The picked file in place of the link field: name, length and size. Tapping it picks another; × removes it. */
@Composable
internal fun SelectedFileRow(
    file: SelectedMediaFile,
    enabled: Boolean,
    onChange: () -> Unit,
    onClear: () -> Unit,
    icon: ImageVector = Icons.Default.AudioFile,
    changeLabel: String = str(R.string.source_change),
    clearLabel: String = str(R.string.source_remove_file)
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = if (enabled) 0.6f else 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClickLabel = changeLabel, onClick = onChange)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val details = listOfNotNull(
                    file.durationSeconds?.let { formatFileDuration(it) },
                    file.sizeBytes?.let { str(R.string.source_size_mb, it / (1024.0 * 1024.0)) }
                ).joinToString(" · ")
                Text(
                    text = buildAnnotatedString {
                        if (details.isNotEmpty()) append("$details · ")
                        if (enabled) {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)) {
                                append(changeLabel)
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = wholeWords(MaterialTheme.typography.bodySmall.fontSize)
                )
            }
            if (enabled) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Clear, contentDescription = clearLabel)
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}
/** The empty recording slot: tapping it starts recording from the microphone. */
@Composable
internal fun StartRecordingArea(
    maxMinutes: Float?,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.secondary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
                drawRoundRect(
                    color = accent.copy(alpha = 0.55f),
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    style = DrawStroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
                    )
                )
            }
            .clickable(onClickLabel = str(R.string.source_start_recording), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // The mic lit like a flame: a warm gradient and a soft glow around it, not a flat red disc
        val flame = RecordRed
        Box(
            modifier = Modifier
                .size(52.dp)
                .drawBehind {
                    drawCircle(Brush.radialGradient(listOf(flame.copy(alpha = 0.28f), Color.Transparent)), radius = size.minDimension * 0.75f)
                }
                .padding(2.dp)
                .background(Brush.verticalGradient(listOf(lerp(flame, Color.White, 0.25f), flame)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = str(R.string.source_tap_to_record),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        maxMinutes?.let {
            Text(
                text = plural(R.plurals.source_up_to_minutes, it.roundToInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center
            )
        }
    }
}
/** While recording: a pulsing dot, the elapsed time, a level meter, and stop / discard. */
@Composable
internal fun RecordingArea(
    elapsedMs: Long,
    level: Float,
    maxMinutes: Float?,
    onStop: () -> Unit,
    onDiscard: () -> Unit
) {
    val pulse by rememberInfiniteTransition(label = "recording").animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
        label = "recordingDot"
    )
    val elapsed = formatFileDuration(elapsedMs / 1000f)
    val limit = maxMinutes?.let { " / ${formatFileDuration(it * 60f)}" }.orEmpty()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RecordRed.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, RecordRed.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RowOrColumn(10.dp, least = 215.dp) { part ->
                Row(part(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .graphicsLayer { alpha = pulse }
                            .background(RecordRed, CircleShape)
                    )
                    Text(
                        text = str(R.string.source_recording),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        autoSize = wholeWords(MaterialTheme.typography.titleSmall.fontSize)
                    )
                }
                Text(
                    text = elapsed + limit,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ProgressLine(fraction = level, color = RecordRed)
            RowOrColumn(8.dp, least = 215.dp) { part ->
                GrowingButton {
                    OutlinedButton(
                        onClick = onDiscard,
                        modifier = part(1f).heightIn(min = 44.dp),
                        shape = PillShape,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = str(R.string.discard_action),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 3,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f, fill = false),
                            autoSize = wholeWords(13.sp)
                        )
                    }
                }
                GrowingButton {
                    Button(
                        onClick = onStop,
                        modifier = part(1f).heightIn(min = 44.dp),
                        shape = PillShape,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RecordRed, contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = str(R.string.source_stop),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            maxLines = 3,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f, fill = false),
                            autoSize = wholeWords(13.sp)
                        )
                    }
                }
            }
        }
    }
}
/**
 * Recording is courage, not danger: [Moods.Furnace], the fire that did not harm the three in it
 * (Daniel 3:27).
 */
// A getter: the mood follows Night / Day
private val RecordRed: Color get() = Moods.Furnace.core
/** A rounded bar filled to [fraction] with [color]. */
@Composable
private fun ProgressLine(fraction: Float, color: Color, height: Dp = 6.dp) {
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(percent = 50)),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
}
/** Takes longer than this ask before they are thrown away. */
internal const val DISCARD_CONFIRM_SECONDS = 10f
private fun formatFileDuration(seconds: Float): String {
    val total = seconds.toInt()
    return if (total >= 3600) "%d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
    else "%d:%02d".format(total / 60, total % 60)
}
