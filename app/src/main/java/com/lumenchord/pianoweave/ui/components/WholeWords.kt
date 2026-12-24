package com.lumenchord.pianoweave.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * For the `autoSize` of a label in a narrow place: its usual size, [fontSize], and smaller only where a word would
 * otherwise be broken in the middle ("Abbreche|n") or cut, as longer words of some languages are on small phones or in
 * large type. A short label that only just needs a second line gets a little smaller instead, to stay on one.
 * Not for what users write, which may end in "…".
 */
@Composable
fun wholeWords(fontSize: TextUnit = LocalTextStyle.current.fontSize): TextAutoSize {
    // In large type the smallest is still as large as it is in normal type
    val smallest = SMALLEST / LocalDensity.current.fontScale.coerceIn(1f, 1.2f)
    return WholeWords(fontSize, (fontSize.value * smallest).sp)
}

/** A title on one line, smaller down to [minFontSize] where it must be; only where even that is too wide does it wrap, at its usual size. */
@Composable
fun OneLineTitle(text: String, style: TextStyle, minFontSize: TextUnit, modifier: Modifier = Modifier, stepSize: TextUnit = 0.25.sp) {
    // Asked again when the room changes
    var wraps by remember(text, LocalDensity.current, LocalConfiguration.current) { mutableStateOf(false) }
    Text(
        text = text,
        style = style,
        maxLines = if (wraps) 4 else 1,
        softWrap = wraps,
        autoSize = if (wraps) wholeWords(style.fontSize) else TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = style.fontSize, stepSize = stepSize),
        onTextLayout = { if (!wraps && it.hasVisualOverflow) wraps = true },
        modifier = modifier
    )
}

/** The hint in an empty one-line field: always one line, as what is typed there, smaller where it must be. */
@Composable
fun FieldHint(text: String, color: Color = Color.Unspecified, minFontSize: TextUnit = 8.sp) = Text(
    text = text,
    color = color,
    maxLines = 1,
    softWrap = false,
    overflow = TextOverflow.Ellipsis,
    autoSize = TextAutoSize.StepBased(
        // In large type the smallest is still as large as it is in normal type
        minFontSize = minFontSize / LocalDensity.current.fontScale.coerceIn(1f, 1.3f),
        maxFontSize = LocalTextStyle.current.fontSize,
        stepSize = 0.25.sp
    )
)

/**
 * Side by side, or one under another where that leaves too little room for words: on the smallest phones and in large type.
 * [content] gives its parts the modifier it is called with, by their weight in the row (0: as wide as it needs, at most half the row or 150 dp).
 * A layout of its own, not BoxWithConstraints, so that it can stand in a row of cards of one height (IntrinsicSize).
 */
@Composable
fun RowOrColumn(spacing: Dp, modifier: Modifier = Modifier, least: Dp = 240.dp, content: @Composable (part: (Float) -> Modifier) -> Unit) = Layout(
    content = { content { Modifier.layoutId(it) } },
    modifier = modifier.fillMaxWidth()
) { parts, constraints ->
    val width = constraints.maxWidth
    val gap = spacing.roundToPx()
    if (width < least.toPx() * fontScale) {
        val placed = parts.map { it.measure(Constraints(minWidth = if (it.layoutId is Float) width else 0, maxWidth = width)) }
        layout(width, placed.sumOf { it.height } + gap * (placed.size - 1).coerceAtLeast(0)) {
            var y = 0
            for (part in placed) { part.place(0, y); y += part.height + gap }
        }
    } else {
        val weights = parts.map { it.layoutId as? Float ?: 0f }
        val own = parts.mapIndexed { i, part -> if (weights[i] > 0f) null else part.measure(Constraints(maxWidth = minOf(width, maxOf(width / 2, 150.dp.roundToPx())))) }
        val rest = (width - own.sumOf { it?.width ?: 0 } - gap * (parts.size - 1).coerceAtLeast(0)).coerceAtLeast(0)
        val placed = parts.mapIndexed { i, part -> own[i] ?: part.measure(Constraints.fixedWidth((rest * weights[i] / weights.sum()).toInt())) }
        val height = placed.maxOfOrNull { it.height } ?: 0
        layout(width, height) {
            var x = 0
            for (part in placed) { part.place(x, (height - part.height) / 2); x += part.width + gap }
        }
    }
}

private const val SMALLEST = 0.6f

/** A label of up to this many characters gets smaller to stay on one line, but not below this part of its size. */
private const val SHORT_LABEL = 26
private const val ONE_LINE_LEAST = 0.88f

/** The spaces French sets before "?" and "!", which must not be left alone on a line. */
private const val NO_BREAK = "\u00A0\u202F"

private data class WholeWords(val maxFontSize: TextUnit, val minFontSize: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var size = maxFontSize.value
        if (text.length <= SHORT_LABEL && performLayout(constraints, text, size.sp).lineCount > 1) {
            var smaller = size - 0.25f
            while (smaller >= size * ONE_LINE_LEAST) {
                val laid = performLayout(constraints, text, smaller.sp)
                if (laid.lineCount == 1 && laid.isWhole()) return smaller.sp
                smaller -= 0.25f
            }
        }
        while (size > minFontSize.value) {
            if (performLayout(constraints, text, size.sp).isWhole()) return size.sp
            size -= 0.5f
        }
        return minFontSize
    }
}

private fun TextLayoutResult.isWhole(): Boolean {
    // hasVisualOverflow alone is also true for a fraction of a pixel
    if (multiParagraph.didExceedMaxLines || hasVisualOverflow && (multiParagraph.height > size.height + 1 || (0 until lineCount).any { getLineRight(it) - getLineLeft(it) > size.width + 1 })) return false
    val text = layoutInput.text
    return (1 until lineCount).none { line ->
        val at = getLineStart(line)
        at in 1 until text.length && (text[at - 1].isLetterOrDigit() && text[at].isLetterOrDigit() || text[at - 1] in NO_BREAK || text[at] in NO_BREAK)
    }
}
