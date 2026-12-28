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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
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
    val playing: Color,
    /** Clefs, brace, time signatures and the final bar line: the frame of the music. */
    val accent: Color = ink,
    /** Bar numbers. */
    val muted: Color = staffLines,
    /** Notes already played on the line being played. */
    val past: Color = ink,
    /** Notes of the hand not practised. */
    val resting: Color = past
) {
    /** What joins notes marked [marks] (stems, beams, ties): as faint as the clearest of them. */
    internal fun joining(marks: List<NoteMark>): Color = when {
        marks.all { it == NoteMark.RESTING } -> resting
        marks.all { it == NoteMark.PAST || it == NoteMark.RESTING } -> past
        else -> ink
    }
}

/** How a note is drawn: by its state in practice. */
enum class NoteMark { NONE, PAST, PLAYING, WAITING, PRESSED, RESTING }

/**
 * Draws [systems] of a laid-out score, shifted up by [scrollY]. Used by the screen (only the systems in view) and by
 * the PDF export (a page's). [cursor] is the grid position being played, marked behind the notes, or null; [mark] says how to
 * draw each note of each event (by index into [SheetScore.events]).
 */
fun DrawScope.drawSheet(
    layout: SheetLayout,
    systems: List<SheetLayout.System>,
    style: SheetStyle,
    textMeasurer: TextMeasurer,
    scrollY: Float = 0f,
    cursor: Float? = null,
    /** 0 the line goes evenly through bars; 1 it stands on the notes at [cursor] (paused, or wait mode waiting). */
    onNotes: Float = 0f,
    /** The lyrics the layout has, set ([SetLyrics.texts]). */
    words: List<TextLayoutResult> = emptyList(),
    mark: (eventIndex: Int, note: SheetNote) -> NoteMark = { _, _ -> NoteMark.NONE }
) {
    val s = layout.space
    val score = layout.score
    translate(top = -scrollY) {
        for (system in systems) {
            if (cursor != null) drawPlace(layout, system, cursor, style, onNotes)
            drawStaves(layout, system, style, textMeasurer, cursor)
            val first = eventsFrom(score, system.firstMeasure)
            var end = first
            while (end < score.events.size && score.events[end].measure <= system.lastMeasure) end++
            // Where the stems of beamed notes end: on their group's beam
            val stemEnds = HashMap<Int, Float>()
            val beamLines = ArrayList<BeamLine>()
            for (k in first until end) {
                val group = layout.beamOf[k]
                if (group < 0 || layout.beams[group][0] != k) continue
                val line = beamLine(layout, system, layout.beams[group])
                beamLines += line
                for ((i, member) in line.events.withIndex()) stemEnds[member] = line.yAt(line.stemX[i])
            }
            for (k in first until end) drawEvent(layout, system, k, style, mark, stemEnds[k], cursor)
            for (line in beamLines) drawBeams(layout, line, style, mark)
            if (system.words.isNotEmpty()) drawWords(layout, system, words, style, cursor)
        }
    }
}

/** The words of [system], each under its note ([SheetLayout.System.words]). */
private fun DrawScope.drawWords(layout: SheetLayout, system: SheetLayout.System, words: List<TextLayoutResult>, style: SheetStyle, cursor: Float?) {
    val score = layout.score
    for (word in system.words) {
        val text = words.getOrNull(word.index) ?: continue
        // Played with its line's notes: the line so far is faded, as they are
        val position = layout.lyrics!!.lyrics.words[word.index].position
        val y = system.top + system.wordsTop + word.row * layout.space * MeasuredLyrics.LINE
        val ink = if (cursor != null && cursor > score.measures[score.measureAt(position.toFloat())].let { it.start + it.length }) style.past else style.ink
        withTransform({ scale(system.wordsScale, system.wordsScale, pivot = Offset(word.x, y)) }) { drawText(text, color = ink, topLeft = Offset(word.x, y)) }
    }
}

/** The words of [lyrics] set for a staff space of [space] pixels: to draw, and their widths for the layout. Blocking for a long song. */
class SetLyrics(val lyrics: SheetLyrics, val space: Float, density: Density, textMeasurer: TextMeasurer) {
    val texts: List<TextLayoutResult> = TextStyle(fontSize = with(density) { (space * MeasuredLyrics.SIZE).toSp() }).let { style ->
        lyrics.words.map { textMeasurer.measure(it.text, style, maxLines = 1, softWrap = false, density = density) }
    }
    val measured = MeasuredLyrics(lyrics, FloatArray(texts.size) { texts[it].size.width.toFloat() })
}

/**
 * The boxes (left, top, right, bottom) that what is drawn of [system] fills, by staff (1 treble, 2 bass): staff lines,
 * clefs, the bar number, heads with their ledger lines and accidentals, stems, flags, beams and ties. Rests and time
 * signatures stand on the staff.
 */
internal fun systemInk(layout: SheetLayout, system: SheetLayout.System, add: (staff: Int, x0: Float, y0: Float, x1: Float, y1: Float) -> Unit) {
    val s = layout.space
    val score = layout.score
    val left = layout.marginX
    val right = system.measures.last().let { it.x + it.width }
    for (staff in 1..2) {
        val top = if (staff == 1) layout.trebleTop(system) else layout.bassTop(system)
        add(staff, left, top, right, top + s * 4f)
    }
    layout.trebleTop(system).let { add(1, left, it - s * 2.6f, left + s * 3.6f, it + s * 6.4f) }
    var k = eventsFrom(score, system.firstMeasure)
    while (k < score.events.size && score.events[k].measure <= system.lastMeasure) {
        val event = score.events[k]
        val index = k++
        if (event.isRest) continue
        val staff = event.staff
        val x = layout.xOf(event.measure, event.start.toFloat())
        val steps = event.notes.map { layout.stepsAboveBottom(staff, it.diatonic) }
        val high = layout.yOf(system, staff, steps.max())
        val low = layout.yOf(system, staff, steps.min())
        // Heads, one to either side of the stem in a second, and the ledger lines from the staff to them
        add(staff, x - s * (if (layout.stemUp[index]) 0.45f else HEAD_WIDTH), minOf(high - s * 0.5f, layout.yOf(system, staff, 0)), x + s * (HEAD_WIDTH * 2f), maxOf(low + s * 0.5f, layout.yOf(system, staff, 8)))
        for (note in event.notes) if (note.accidental != null) layout.yOf(system, staff, layout.stepsAboveBottom(staff, note.diatonic)).let {
            add(staff, x - s * 3.6f, it - s * 2f, x, it + s * 1.4f)
        }
        val up = layout.stemUp[index]
        if (event.value.hasStem && layout.beamOf[index] < 0) {
            val end = naturalStemEnd(layout, system, staff, steps.min(), steps.max(), up, event.value.flags)
            val stem = stemXOf(x, up, s)
            add(staff, stem, minOf(end, high), stem + s * (if (event.value.flags > 0) 1.5f else 0.1f), maxOf(end, low))
        }
        val group = layout.beamOf[index]
        if (group >= 0 && layout.beams[group][0] == index) {
            val line = beamLine(layout, system, layout.beams[group])
            for (i in 0 until line.stemX.size - 1) {
                val y0 = line.yAt(line.stemX[i])
                val y1 = line.yAt(line.stemX[i + 1])
                add(staff, line.stemX[i], minOf(y0, y1) - s * (if (up) 0.1f else 1.3f), line.stemX[i + 1], maxOf(y0, y1) + s * (if (up) 1.3f else 0.1f))
            }
        }
        // A tie bends at most this far past its head, to either side of the bar line or the system's end
        if (event.tieStart || event.tieStop) {
            val next = layout.nextOnStaff[index]
            val to = if (!event.tieStart) x else if (next >= 0 && score.events[next].measure <= system.lastMeasure) layout.xOf(score.events[next].measure, score.events[next].start.toFloat()) else right
            val from = if (event.tieStop) x - s * 1.5f else x
            if (up) add(staff, from, low, to, low + s * 1.6f) else add(staff, from, high - s * 1.6f, to, high)
        }
    }
}

/**
 * Where the music is, behind the notes: a line that moves at the music's own pace. Through each bar it goes evenly
 * (as the beats go) from the bar's first notes to the next bar's, so it never speeds up or slows down where notes
 * are spaced closer or further apart than their lengths, and runs on through the bar lines; it finishes a line
 * before it starts the next. The notes sounding light up themselves.
 */
private fun DrawScope.drawPlace(layout: SheetLayout, system: SheetLayout.System, cursor: Float, style: SheetStyle, onNotes: Float) {
    val score = layout.score
    val measure = score.measureAt(cursor)
    if (measure !in system.firstMeasure..system.lastMeasure) return
    val bar = score.measures[measure]
    val fraction = ((cursor - bar.start) / bar.length).coerceIn(0f, 1f)
    val from = headsX(layout, measure)
    val to = if (measure < system.lastMeasure) headsX(layout, measure + 1)
    else layout.placed(measure).let { it.x + it.width - layout.space * 0.6f }
    val even = from + fraction * (to - from)
    // Stopped, it stands on the chord itself: where the music waits is exactly where the eye goes
    val exact = layout.xOf(measure, cursor) + layout.space * 0.65f
    drawPlaceLine(layout, system, even + (exact - even) * onNotes.coerceIn(0f, 1f), style, 1f)
}

/** The middle of the first heads of bar [measure]. */
private fun headsX(layout: SheetLayout, measure: Int): Float =
    layout.placed(measure).let { it.x + it.offsets[0] } + layout.space * 0.65f

private fun DrawScope.drawPlaceLine(layout: SheetLayout, system: SheetLayout.System, x: Float, style: SheetStyle, alpha: Float) {
    if (alpha <= 0f) return
    val s = layout.space
    val top = layout.trebleTop(system) - s * 2f
    val bottom = layout.bassBottom(system) + s * 2f
    // A soft glow behind a fine line
    drawLine(style.cursor.copy(alpha = 0.18f * alpha), Offset(x, top), Offset(x, bottom), strokeWidth = s * 1.1f, cap = StrokeCap.Round)
    drawLine(style.cursor.copy(alpha = style.cursor.alpha * alpha), Offset(x, top), Offset(x, bottom), strokeWidth = s * 0.22f, cap = StrokeCap.Round)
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

private fun DrawScope.drawStaves(layout: SheetLayout, system: SheetLayout.System, style: SheetStyle, textMeasurer: TextMeasurer, cursor: Float?) {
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
    // A line played to its end: its frame (brace, clefs, key, meter) fades with its notes
    val lineEnd = layout.score.measures[system.lastMeasure].let { it.start + it.length }
    val played = cursor != null && cursor >= lineEnd
    val frame = if (played) style.accent.copy(alpha = style.accent.alpha * PLAYED_FRAME_ALPHA) else style.accent
    val keyInk = if (played) style.past else style.ink
    // The brace's line and the bar lines join both staves: one instrument
    drawLine(style.staffLines, Offset(left, trebleTop), Offset(left, bassBottom), strokeWidth = s * 0.14f)
    drawBrace(left - s * 0.35f, trebleTop, bassBottom, s, frame)
    for (m in system.measures) {
        val x = m.x + m.width
        val isEnd = m.index == layout.score.measures.size - 1
        if (isEnd) {
            drawLine(style.accent, Offset(x - s * 0.22f, trebleTop), Offset(x - s * 0.22f, bassBottom), strokeWidth = s * 0.45f)
            drawLine(style.accent, Offset(x - s * 0.9f, trebleTop), Offset(x - s * 0.9f, bassBottom), strokeWidth = s * 0.12f)
        } else {
            // Through each staff; between them, the gap stays open, as a piano score has it
            drawLine(style.staffLines, Offset(x, trebleTop), Offset(x, bassBottom), strokeWidth = s * 0.12f)
        }
    }
    // Clefs and key at the start of every system
    drawTrebleClef(left + s * 0.6f, trebleTop, s, frame)
    drawBassClef(left + s * 0.7f, layout.bassTop(system), s, frame)
    val keyX = left + s * (1f + SheetLayout.CLEF_WIDTH)
    drawKeySignature(layout, system, keyX, keyInk)
    // The first bar's number on every system but the first
    if (system.index > 0) {
        val number = layout.score.measures[system.firstMeasure].number.toString()
        val text = textMeasurer.measure(number, TextStyle(fontSize = (s * 1.3f).toSp(), fontWeight = FontWeight.Medium, color = style.muted))
        drawText(text, topLeft = Offset(left, trebleTop - s * 2.6f))
    }
    for (m in system.measures) {
        val time = layout.score.measures[m.index].time ?: continue
        val x = m.x + s * 0.9f
        for (staff in 1..2) {
            val top = if (staff == 1) layout.trebleTop(system) else layout.bassTop(system)
            drawTimeDigits(time.first.toString(), x, top, s, frame, textMeasurer)
            drawTimeDigits(time.second.toString(), x, top + s * 2f, s, frame, textMeasurer)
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

/** How much of the frame's color a played line keeps. */
private const val PLAYED_FRAME_ALPHA = 0.42f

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
    mark: (Int, SheetNote) -> NoteMark,
    /** Where the stem ends, on its beam; null for a note that stands alone. */
    beamY: Float?,
    /** The place being played, for rests: one behind it fades as the played notes do. */
    cursor: Float?
) {
    val s = layout.space
    val event = layout.score.events[index]
    val x = layout.xOf(event.measure, event.start.toFloat())
    if (event.isRest) {
        val played = cursor != null && cursor >= event.start + event.duration
        drawRest(layout, system, event, x, if (played) style.past else style.ink)
        return
    }
    val headWidth = s * HEAD_WIDTH
    val notes = event.notes.sortedBy { it.diatonic }
    val steps = notes.map { layout.stepsAboveBottom(event.staff, it.diatonic) }
    val stemUp = layout.stemUp[index]
    val marks = notes.map { mark(index, it) }
    // Stems, ledger lines and ties take the chord's color when it is all played already
    val ink = style.joining(marks)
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
        drawLine(ink, Offset(x - s * 0.45f, y), Offset(x + headWidth + s * 0.45f, y), strokeWidth = ledger)
        step -= 2
    }
    step = 10
    while (step <= maxStep) {
        val y = layout.yOf(system, event.staff, step)
        drawLine(ink, Offset(x - s * 0.45f, y), Offset(x + headWidth + s * 0.45f, y), strokeWidth = ledger)
        step += 2
    }
    // Accidentals, in columns so they don't overlap
    var column = 0
    for (i in notes.indices.reversed()) {
        val accidental = notes[i].accidental ?: continue
        val y = layout.yOf(system, event.staff, steps[i])
        drawAccidental(accidental, x - s * (1.4f + 1.1f * (column % 3)), y, s, ink)
        column++
    }
    // Heads, colored by their state
    val dotX = x + headWidth * (if (stemUp && shifted.any { it }) 2f else 1f) + s * 0.55f
    for (i in notes.indices) {
        val y = layout.yOf(system, event.staff, steps[i])
        val state = marks[i]
        val color = when (state) {
            NoteMark.WAITING -> style.waiting
            NoteMark.PRESSED -> style.pressed
            NoteMark.PLAYING -> style.playing
            NoteMark.PAST -> style.past
            NoteMark.RESTING -> style.resting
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
    // Stem, and flags when it stands alone
    if (event.value.hasStem) {
        val stemX = stemXOf(x, stemUp, s)
        val lowY = layout.yOf(system, event.staff, minStep)
        val highY = layout.yOf(system, event.staff, maxStep)
        val to = beamY ?: naturalStemEnd(layout, system, event.staff, minStep, maxStep, stemUp, event.value.flags)
        val from = if (stemUp) lowY else highY
        drawLine(ink, Offset(stemX, from), Offset(stemX, to), strokeWidth = s * 0.12f)
        if (beamY == null) for (f in 0 until event.value.flags) drawFlag(stemX, to, f, stemUp, s, ink)
    }
    // A tie to the next chord of the staff, or to the end of the system when it is on the next
    if (event.tieStart) {
        val next = layout.nextOnStaff[index]
        val nextEvent = if (next >= 0) layout.score.events[next] else null
        val endX = if (nextEvent != null && nextEvent.measure <= system.lastMeasure) layout.xOf(nextEvent.measure, nextEvent.start.toFloat())
        else system.measures.last().let { it.x + it.width - s * 0.3f }
        for (i in notes.indices) {
            val y = layout.yOf(system, event.staff, steps[i])
            drawTie(x + headWidth + s * 0.15f, endX - s * 0.15f, y, below = stemUp, s = s, color = ink)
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
            drawTie(startX, x - s * 0.15f, y, below = stemUp, s = s, color = ink)
        }
    }
}

private const val HEAD_WIDTH = 1.3f

private fun stemXOf(x: Float, up: Boolean, s: Float) = if (up) x + s * HEAD_WIDTH - s * 0.06f else x + s * 0.06f

/** A lone stem's end: three and a half spaces from its furthest note, and at least to the middle line. */
private fun naturalStemEnd(layout: SheetLayout, system: SheetLayout.System, staff: Int, minStep: Int, maxStep: Int, up: Boolean, flags: Int): Float {
    val s = layout.space
    val middle = layout.yOf(system, staff, 4)
    val length = s * (3.5f + 0.5f * (flags - 1).coerceAtLeast(0))
    return if (up) minOf(layout.yOf(system, staff, maxStep) - length, middle)
    else maxOf(layout.yOf(system, staff, minStep) + length, middle)
}

/** A beam group's line: through the stem ends, gently sloped with the music. */
private class BeamLine(val events: IntArray, val stemX: FloatArray, val up: Boolean, val x0: Float, val y0: Float, val slope: Float) {
    fun yAt(x: Float) = y0 + slope * (x - x0)
}

private fun beamLine(layout: SheetLayout, system: SheetLayout.System, group: IntArray): BeamLine {
    val s = layout.space
    val score = layout.score
    val up = layout.stemUp[group[0]]
    val stemX = FloatArray(group.size)
    // For each stem, its furthest note's y (where the stem must reach past) and where a lone stem would end
    val far = FloatArray(group.size)
    val natural = FloatArray(group.size)
    var sixteenths = false
    for ((i, k) in group.withIndex()) {
        val event = score.events[k]
        stemX[i] = stemXOf(layout.xOf(event.measure, event.start.toFloat()), up, s)
        var minStep = Int.MAX_VALUE
        var maxStep = Int.MIN_VALUE
        for (note in event.notes) {
            val step = layout.stepsAboveBottom(event.staff, note.diatonic)
            if (step < minStep) minStep = step
            if (step > maxStep) maxStep = step
        }
        far[i] = layout.yOf(system, event.staff, if (up) maxStep else minStep)
        natural[i] = naturalStemEnd(layout, system, event.staff, minStep, maxStep, up, 1)
        if (event.value.flags >= 2) sixteenths = true
    }
    val last = group.size - 1
    val run = stemX[last] - stemX[0]
    // Half the rise of the music, and never steep
    val slope = if (run > 0f) ((natural[last] - natural[0]) / run * 0.5f).coerceIn(-0.12f, 0.12f) else 0f
    var y0 = if (up) natural.min() else natural.max()
    if (up) y0 = minOf(y0, natural[0]) else y0 = maxOf(y0, natural[0])
    // Through the first stem's end, then moved so no stem is shorter than it must be
    val shortest = s * (if (sixteenths) 3.2f else 2.6f)
    var shift = 0f
    for (i in group.indices) {
        val y = y0 + slope * (stemX[i] - stemX[0])
        shift = if (up) maxOf(shift, y - (far[i] - shortest)) else maxOf(shift, (far[i] + shortest) - y)
    }
    if (up) y0 -= shift else y0 += shift
    // Pulled back toward the notes as far as every stem allows, so a flat beam doesn't float off
    var slack = Float.MAX_VALUE
    for (i in group.indices) {
        val y = y0 + slope * (stemX[i] - stemX[0])
        slack = minOf(slack, if (up) (natural[i] - y) else (y - natural[i]))
    }
    if (slack > 0f && slack != Float.MAX_VALUE) { if (up) y0 += slack else y0 -= slack }
    return BeamLine(group, stemX, up, stemX[0], y0, slope)
}

private fun DrawScope.drawBeams(layout: SheetLayout, line: BeamLine, style: SheetStyle, mark: (Int, SheetNote) -> NoteMark) {
    val s = layout.space
    val score = layout.score
    val thickness = s * 0.5f
    val gap = s * 0.78f
    val color = style.joining(line.events.flatMap { k -> score.events[k].notes.map { mark(k, it) } })
    val half = s * 0.06f
    fun beam(fromX: Float, toX: Float, level: Int) {
        val inward = if (line.up) 1f else -1f
        val offset = inward * gap * level
        val y1 = line.yAt(fromX) + offset
        val y2 = line.yAt(toX) + offset
        val path = Path().apply {
            moveTo(fromX - half, y1)
            lineTo(toX + half, y2)
            lineTo(toX + half, y2 + inward * thickness)
            lineTo(fromX - half, y1 + inward * thickness)
            close()
        }
        drawPath(path, color)
    }
    val last = line.events.size - 1
    beam(line.stemX[0], line.stemX[last], 0)
    // Second beams: across runs of sixteenths, or a short stub for one alone, pointing into its group
    val flags = IntArray(line.events.size) { score.events[line.events[it]].value.flags }
    var i = 0
    while (i <= last) {
        if (flags[i] < 2) { i++; continue }
        var j = i
        while (j + 1 <= last && flags[j + 1] >= 2) j++
        if (j > i) beam(line.stemX[i], line.stemX[j], 1)
        else {
            val stub = s * 1.2f
            if (i == last) beam((line.stemX[i] - stub).coerceAtLeast(line.stemX[i - 1] + s * 0.4f), line.stemX[i], 1)
            else beam(line.stemX[i], (line.stemX[i] + stub).coerceAtMost(line.stemX[i + 1] - s * 0.4f), 1)
        }
        i = j + 1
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
