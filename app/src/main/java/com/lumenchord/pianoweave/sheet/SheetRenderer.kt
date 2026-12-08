package com.lumenchord.pianoweave.sheet

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.abs

/** The colors of sheet music: the theme's on screen, ink on white in a PDF. */
data class SheetStyle(
    val ink: Color,
    val staffLines: Color,
    val cursor: Color,
    /** Notes wait mode waits for. */
    val waiting: Color,
    /** Of those, the ones already pressed. */
    val pressed: Color,
    /** The chord under the cursor while playing. */
    val playing: Color
)

/** How a note is drawn: by its state in practice. */
enum class NoteMark { NONE, PLAYING, WAITING, PRESSED }

/**
 * Draws [systems] of a laid-out score, shifted up by [scrollY]. Used by the screen (only the systems in view) and by
 * the PDF export (a page's). [cursor] is a grid position to mark with the moving line, or null; [mark] says how to
 * draw each note of each event (by index into [SheetScore.events]).
 */
fun DrawScope.drawSheet(
    layout: SheetLayout,
    systems: List<SheetLayout.System>,
    style: SheetStyle,
    textMeasurer: TextMeasurer,
    scrollY: Float = 0f,
    cursor: Float? = null,
    mark: (eventIndex: Int, note: SheetNote) -> NoteMark = { _, _ -> NoteMark.NONE }
) {
    val s = layout.space
    val score = layout.score
    translate(top = -scrollY) {
        for (system in systems) {
            drawStaves(layout, system, style, textMeasurer)
            val first = eventsFrom(score, system.firstMeasure)
            var k = first
            while (k < score.events.size && score.events[k].measure <= system.lastMeasure) {
                drawEvent(layout, system, k, style, mark)
                k++
            }
            if (cursor != null) {
                val measure = score.measureAt(cursor)
                if (measure in system.firstMeasure..system.lastMeasure) {
                    val x = layout.xOf(measure, cursor)
                    val top = layout.trebleTop(system) - s * 2f
                    val bottom = layout.bassBottom(system) + s * 2f
                    // A soft glow behind a fine line
                    drawLine(style.cursor.copy(alpha = 0.18f), Offset(x, top), Offset(x, bottom), strokeWidth = s * 1.1f, cap = StrokeCap.Round)
                    drawLine(style.cursor, Offset(x, top), Offset(x, bottom), strokeWidth = s * 0.22f, cap = StrokeCap.Round)
                }
            }
        }
    }
}

/** Index of the first event in bar [measure] or later (events are sorted by bar). */
private fun eventsFrom(score: SheetScore, measure: Int): Int {
    var low = 0
    var high = score.events.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (score.events[mid].measure < measure) low = mid + 1 else high = mid
    }
    return low
}

private fun DrawScope.drawStaves(layout: SheetLayout, system: SheetLayout.System, style: SheetStyle, textMeasurer: TextMeasurer) {
    val s = layout.space
    val left = layout.marginX
    val right = system.measures.last().let { it.x + it.width }
    val line = s * 0.1f
    for (staff in 1..2) {
        val top = if (staff == 1) layout.trebleTop(system) else layout.bassTop(system)
        for (i in 0..4) drawLine(style.staffLines, Offset(left, top + i * s), Offset(right, top + i * s), strokeWidth = line)
    }
    val trebleTop = layout.trebleTop(system)
    val bassBottom = layout.bassBottom(system)
    // The brace's line and the bar lines join both staves: one instrument
    drawLine(style.ink, Offset(left, trebleTop), Offset(left, bassBottom), strokeWidth = s * 0.14f)
    drawBrace(left - s * 0.35f, trebleTop, bassBottom, s, style.ink)
    for (m in system.measures) {
        val x = m.x + m.width
        val isEnd = m.index == layout.score.measures.size - 1
        drawLine(style.ink, Offset(x, trebleTop), Offset(x, bassBottom), strokeWidth = s * (if (isEnd) 0.45f else 0.12f))
        if (isEnd) drawLine(style.ink, Offset(x - s * 0.7f, trebleTop), Offset(x - s * 0.7f, bassBottom), strokeWidth = s * 0.12f)
    }
    // Clefs and key at the start of every system
    drawTrebleClef(left + s * 0.6f, trebleTop, s, style.ink)
    drawBassClef(left + s * 0.7f, layout.bassTop(system), s, style.ink)
    val keyX = left + s * (1f + SheetLayout.CLEF_WIDTH)
    drawKeySignature(layout, system, keyX, style.ink)
    // The first bar's number on every system but the first
    if (system.index > 0) {
        val number = layout.score.measures[system.firstMeasure].number.toString()
        val text = textMeasurer.measure(number, TextStyle(fontSize = (s * 1.3f).toSp(), color = style.staffLines))
        drawText(text, topLeft = Offset(left, trebleTop - s * 2.6f))
    }
    for (m in system.measures) {
        val time = layout.score.measures[m.index].time ?: continue
        val x = m.x + s * 0.9f
        for (staff in 1..2) {
            val top = if (staff == 1) layout.trebleTop(system) else layout.bassTop(system)
            drawTimeDigits(time.first.toString(), x, top, s, style.ink, textMeasurer)
            drawTimeDigits(time.second.toString(), x, top + s * 2f, s, style.ink, textMeasurer)
        }
    }
}

private fun DrawScope.drawTimeDigits(digits: String, x: Float, top: Float, s: Float, color: Color, textMeasurer: TextMeasurer) {
    val text = textMeasurer.measure(
        digits,
        TextStyle(fontSize = (s * 2.5f).toSp(), fontWeight = FontWeight.Black, color = color, lineHeight = (s * 2f).toSp())
    )
    drawText(text, topLeft = Offset(x, top + s - text.size.height / 2f))
}

private val SHARP_STEPS = intArrayOf(8, 5, 9, 6, 3, 7, 4)
private val FLAT_STEPS = intArrayOf(4, 7, 3, 6, 2, 5, 1)

private fun DrawScope.drawKeySignature(layout: SheetLayout, system: SheetLayout.System, x: Float, color: Color) {
    val s = layout.space
    val fifths = layout.score.fifths
    val steps = if (fifths >= 0) SHARP_STEPS else FLAT_STEPS
    for (i in 0 until abs(fifths)) {
        for (staff in 1..2) {
            // The bass staff's signs sit a third lower: its bottom line is G, not E
            val y = layout.yOf(system, staff, steps[i] - if (staff == 2) 2 else 0)
            drawAccidental(if (fifths >= 0) 1 else -1, x + i * s * 1.05f, y, s, color)
        }
    }
}

private fun DrawScope.drawEvent(
    layout: SheetLayout,
    system: SheetLayout.System,
    index: Int,
    style: SheetStyle,
    mark: (Int, SheetNote) -> NoteMark
) {
    val s = layout.space
    val event = layout.score.events[index]
    val x = layout.xOf(event.measure, event.start.toFloat())
    if (event.isRest) {
        drawRest(layout, system, event, x, style.ink)
        return
    }
    val headWidth = s * 1.3f
    val notes = event.notes.sortedBy { it.diatonic }
    val steps = notes.map { layout.stepsAboveBottom(event.staff, it.diatonic) }
    val stemUp = steps.average() < 4.0
    // Seconds in a chord: every other head of a run of steps goes to the other side of the stem
    val shifted = BooleanArray(notes.size)
    for (i in 1 until notes.size) {
        if (steps[i] - steps[i - 1] == 1 && !shifted[i - 1]) shifted[i] = true
    }
    val headX = FloatArray(notes.size) { i ->
        if (!shifted[i]) x else if (stemUp) x + headWidth - s * 0.1f else x - headWidth + s * 0.1f
    }
    // Ledger lines, as far as the furthest head
    val ledger = s * 0.12f
    val minStep = steps.first()
    val maxStep = steps.last()
    var step = -2
    while (step >= minStep) {
        val y = layout.yOf(system, event.staff, step)
        drawLine(style.ink, Offset(x - s * 0.45f, y), Offset(x + headWidth + s * 0.45f, y), strokeWidth = ledger)
        step -= 2
    }
    step = 10
    while (step <= maxStep) {
        val y = layout.yOf(system, event.staff, step)
        drawLine(style.ink, Offset(x - s * 0.45f, y), Offset(x + headWidth + s * 0.45f, y), strokeWidth = ledger)
        step += 2
    }
    // Accidentals, in columns so they don't overlap
    var column = 0
    for (i in notes.indices.reversed()) {
        val accidental = notes[i].accidental ?: continue
        val y = layout.yOf(system, event.staff, steps[i])
        drawAccidental(accidental, x - s * (1.4f + 1.1f * (column % 3)), y, s, style.ink)
        column++
    }
    // Heads, colored by their state
    val dotX = x + headWidth * (if (stemUp && shifted.any { it }) 2f else 1f) + s * 0.55f
    for (i in notes.indices) {
        val y = layout.yOf(system, event.staff, steps[i])
        val state = mark(index, notes[i])
        val color = when (state) {
            NoteMark.WAITING -> style.waiting
            NoteMark.PRESSED -> style.pressed
            NoteMark.PLAYING -> style.playing
            NoteMark.NONE -> style.ink
        }
        if (state == NoteMark.WAITING || state == NoteMark.PRESSED) {
            // A halo, so the notes to play stand out from across the room
            drawCircle(color.copy(alpha = 0.22f), radius = s * 1.35f, center = Offset(headX[i] + headWidth / 2f, y))
        }
        drawHead(headX[i], y, headWidth, s, event.value.isOpen, color, event.value == NoteValue.WHOLE)
        if (event.dots > 0) {
            // A dot on a line moves up into the space
            val dotY = if (steps[i] % 2 == 0) y - s / 2f else y
            drawCircle(color, radius = s * 0.18f, center = Offset(dotX, dotY))
        }
    }
    // Stem and flags
    if (event.value.hasStem) {
        val stemX = if (stemUp) x + headWidth - s * 0.06f else x + s * 0.06f
        val lowY = layout.yOf(system, event.staff, minStep)
        val highY = layout.yOf(system, event.staff, maxStep)
        val length = s * (3.4f + 0.6f * event.value.flags.coerceAtMost(1))
        val (from, to) = if (stemUp) lowY to highY - length else highY to lowY + length
        drawLine(style.ink, Offset(stemX, from), Offset(stemX, to), strokeWidth = s * 0.12f)
        for (f in 0 until event.value.flags) drawFlag(stemX, to, f, stemUp, s, style.ink)
    }
    // A tie to the next chord of the staff, or to the end of the system when it is on the next
    if (event.tieStart) {
        val next = layout.nextOnStaff[index]
        val nextEvent = if (next >= 0) layout.score.events[next] else null
        val endX = if (nextEvent != null && nextEvent.measure <= system.lastMeasure) layout.xOf(nextEvent.measure, nextEvent.start.toFloat())
        else system.measures.last().let { it.x + it.width - s * 0.3f }
        for (i in notes.indices) {
            val y = layout.yOf(system, event.staff, steps[i])
            drawTie(x + headWidth + s * 0.15f, endX - s * 0.15f, y, below = stemUp, s = s, color = style.ink)
        }
    }
    val tiedFrom = layout.previousOnStaff[index]
    if (event.tieStop && tiedFrom >= 0 &&
        layout.systemOfMeasure(layout.score.events[tiedFrom].measure).index != system.index
    ) {
        // The second half of a tie broken by the end of the system before
        val startX = layout.xOf(event.measure, layout.score.measures[event.measure].start.toFloat()) - s * 1.5f
        for (i in notes.indices) {
            val y = layout.yOf(system, event.staff, steps[i])
            drawTie(startX, x - s * 0.15f, y, below = stemUp, s = s, color = style.ink)
        }
    }
}

private fun DrawScope.drawHead(x: Float, y: Float, width: Float, s: Float, open: Boolean, color: Color, whole: Boolean) {
    // An oval tilted up a little, as engraved; a whole note's lies flat
    rotate(if (whole) 0f else -20f, pivot = Offset(x + width / 2f, y)) {
        val size = Size(width * (if (whole) 1.1f else 1f), s * 0.9f)
        val topLeft = Offset(x + width / 2f - size.width / 2f, y - size.height / 2f)
        if (open) drawOval(color, topLeft, size, style = Stroke(width = s * (if (whole) 0.28f else 0.2f)))
        else drawOval(color, topLeft, size)
    }
}

private fun DrawScope.drawFlag(stemX: Float, end: Float, index: Int, up: Boolean, s: Float, color: Color) {
    val dir = if (up) 1f else -1f
    val y0 = end + dir * index * s * 0.9f
    val path = Path().apply {
        moveTo(stemX, y0)
        cubicTo(stemX + s * 0.15f, y0 + dir * s * 1.1f, stemX + s * 1.4f, y0 + dir * s * 1.4f, stemX + s * 0.95f, y0 + dir * s * 3f)
    }
    drawPath(path, color, style = Stroke(width = s * 0.24f, cap = StrokeCap.Round))
}

private fun DrawScope.drawTie(fromX: Float, toX: Float, y: Float, below: Boolean, s: Float, color: Color) {
    if (toX <= fromX) return
    val dir = if (below) 1f else -1f
    val y0 = y + dir * s * 0.55f
    val bend = dir * s * (0.6f + ((toX - fromX) / s * 0.04f).coerceAtMost(0.6f))
    val path = Path().apply {
        moveTo(fromX, y0)
        cubicTo(fromX + (toX - fromX) * 0.25f, y0 + bend, fromX + (toX - fromX) * 0.75f, y0 + bend, toX, y0)
    }
    drawPath(path, color, style = Stroke(width = s * 0.16f, cap = StrokeCap.Round))
}

/** [kind]: 1 sharp, -1 flat, 0 natural; [x] its left edge, [y] the line or space it marks. */
private fun DrawScope.drawAccidental(kind: Int, x: Float, y: Float, s: Float, color: Color) {
    val thin = s * 0.11f
    val thick = s * 0.3f
    when (kind) {
        1 -> {
            drawLine(color, Offset(x + s * 0.3f, y - s * 1.3f), Offset(x + s * 0.3f, y + s * 1.4f), strokeWidth = thin)
            drawLine(color, Offset(x + s * 0.7f, y - s * 1.4f), Offset(x + s * 0.7f, y + s * 1.3f), strokeWidth = thin)
            drawLine(color, Offset(x, y - s * 0.3f), Offset(x + s, y - s * 0.6f), strokeWidth = thick)
            drawLine(color, Offset(x, y + s * 0.6f), Offset(x + s, y + s * 0.3f), strokeWidth = thick)
        }
        -1 -> {
            drawLine(color, Offset(x + s * 0.2f, y - s * 2f), Offset(x + s * 0.2f, y + s * 0.5f), strokeWidth = thin * 1.2f)
            val bowl = Path().apply {
                moveTo(x + s * 0.2f, y - s * 0.1f)
                cubicTo(x + s * 0.9f, y - s * 0.75f, x + s * 1.2f, y + s * 0.05f, x + s * 0.2f, y + s * 0.5f)
            }
            drawPath(bowl, color, style = Stroke(width = s * 0.17f))
        }
        else -> {
            drawLine(color, Offset(x + s * 0.2f, y - s * 1.4f), Offset(x + s * 0.2f, y + s * 0.55f), strokeWidth = thin)
            drawLine(color, Offset(x + s * 0.75f, y - s * 0.55f), Offset(x + s * 0.75f, y + s * 1.4f), strokeWidth = thin)
            drawLine(color, Offset(x + s * 0.2f, y - s * 0.3f), Offset(x + s * 0.75f, y - s * 0.5f), strokeWidth = thick * 0.85f)
            drawLine(color, Offset(x + s * 0.2f, y + s * 0.5f), Offset(x + s * 0.75f, y + s * 0.3f), strokeWidth = thick * 0.85f)
        }
    }
}

private fun DrawScope.drawRest(layout: SheetLayout, system: SheetLayout.System, event: SheetEvent, x: Float, color: Color) {
    val s = layout.space
    val top = if (event.staff == 1) layout.trebleTop(system) else layout.bassTop(system)
    // A whole-bar rest sits in the middle of its bar
    val restX = if (event.wholeMeasure) layout.placed(event.measure).let { it.x + it.width / 2f - s * 0.6f } else x
    when (event.value) {
        NoteValue.WHOLE -> drawRect(color, Offset(restX, top + s), Size(s * 1.2f, s * 0.5f))
        NoteValue.HALF -> drawRect(color, Offset(restX, top + s * 1.5f), Size(s * 1.2f, s * 0.5f))
        NoteValue.QUARTER -> {
            val path = Path().apply {
                moveTo(restX + s * 0.35f, top + s * 0.6f)
                lineTo(restX + s * 1.0f, top + s * 1.5f)
                lineTo(restX + s * 0.45f, top + s * 2.2f)
                lineTo(restX + s * 1.0f, top + s * 3.0f)
                cubicTo(restX + s * 0.3f, top + s * 2.6f, restX + s * 0.1f, top + s * 3.3f, restX + s * 0.6f, top + s * 3.7f)
            }
            drawPath(path, color, style = Stroke(width = s * 0.26f, cap = StrokeCap.Round))
        }
        NoteValue.EIGHTH, NoteValue.SIXTEENTH -> {
            val hooks = if (event.value == NoteValue.EIGHTH) 1 else 2
            for (h in 0 until hooks) {
                val hy = top + s * (1.5f + h)
                drawCircle(color, radius = s * 0.3f, center = Offset(restX + s * (0.35f - 0.25f * h), hy))
                val hook = Path().apply {
                    moveTo(restX + s * (0.35f - 0.25f * h), hy + s * 0.15f)
                    quadraticTo(restX + s * (0.8f - 0.25f * h), hy + s * 0.3f, restX + s * (1.15f - 0.25f * h), hy - s * 0.3f)
                }
                drawPath(hook, color, style = Stroke(width = s * 0.16f, cap = StrokeCap.Round))
            }
            drawLine(color, Offset(restX + s * 1.15f, top + s * 1.2f), Offset(restX + s * 0.55f, top + s * (3.2f + hooks - 1)), strokeWidth = s * 0.16f)
        }
    }
    if (event.dots > 0 && !event.wholeMeasure) drawCircle(color, radius = s * 0.18f, center = Offset(restX + s * 1.7f, top + s * 1.5f))
}

private fun DrawScope.drawTrebleClef(x: Float, top: Float, s: Float, color: Color) {
    // Staff spaces from the top line; the curl winds round the G line (3)
    fun p(px: Float, py: Float) = Offset(x + px * s, top + py * s)
    val path = Path().apply {
        p(1.85f, 3.25f).let { moveTo(it.x, it.y) }
        cubic(this, p(1.85f, 3.85f), p(0.85f, 3.85f), p(0.85f, 3.1f))
        cubic(this, p(0.85f, 2.25f), p(2.35f, 2.0f), p(2.4f, 3.0f))
        cubic(this, p(2.45f, 4.05f), p(1.35f, 4.45f), p(0.8f, 4.05f))
        cubic(this, p(-0.25f, 3.35f), p(0.15f, 2.0f), p(1.2f, 1.2f))
        cubic(this, p(1.95f, 0.6f), p(2.35f, -0.5f), p(2.0f, -1.3f))
        cubic(this, p(1.75f, -2.0f), p(1.25f, -1.55f), p(1.3f, -0.8f))
        p(1.75f, 5.4f).let { lineTo(it.x, it.y) }
        cubic(this, p(1.85f, 6.25f), p(0.85f, 6.45f), p(0.7f, 5.8f))
    }
    drawPath(path, color, style = Stroke(width = s * 0.22f, cap = StrokeCap.Round))
    drawCircle(color, radius = s * 0.36f, center = p(0.95f, 5.75f))
}

private fun DrawScope.drawBassClef(x: Float, top: Float, s: Float, color: Color) {
    // Its head on the F line (1), the dots either side of it
    fun p(px: Float, py: Float) = Offset(x + px * s, top + py * s)
    drawCircle(color, radius = s * 0.42f, center = p(0.45f, 1.0f))
    val path = Path().apply {
        p(0.2f, 0.95f).let { moveTo(it.x, it.y) }
        cubic(this, p(0.25f, -0.15f), p(2.35f, -0.3f), p(2.35f, 1.25f))
        cubic(this, p(2.35f, 2.7f), p(1.2f, 3.6f), p(0.05f, 4.2f))
    }
    drawPath(path, color, style = Stroke(width = s * 0.26f, cap = StrokeCap.Round))
    drawCircle(color, radius = s * 0.19f, center = p(2.85f, 0.5f))
    drawCircle(color, radius = s * 0.19f, center = p(2.85f, 1.5f))
}

private fun DrawScope.drawBrace(x: Float, top: Float, bottom: Float, s: Float, color: Color) {
    val middle = (top + bottom) / 2f
    val path = Path().apply {
        moveTo(x, top)
        cubicTo(x - s * 1.1f, top + s * 1.5f, x + s * 0.2f, middle - s * 2f, x - s * 0.9f, middle)
        cubicTo(x + s * 0.2f, middle + s * 2f, x - s * 1.1f, bottom - s * 1.5f, x, bottom)
    }
    drawPath(path, color, style = Stroke(width = s * 0.28f, cap = StrokeCap.Round))
}

private fun cubic(path: Path, c1: Offset, c2: Offset, end: Offset) = path.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
