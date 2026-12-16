package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartChange
import com.lumenchord.pianoweave.sheet.ChartChord
import com.lumenchord.pianoweave.sheet.ChartKey
import com.lumenchord.pianoweave.sheet.ChartSection
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.ChordChartLayout
import com.lumenchord.pianoweave.sheet.ChartLyrics
import com.lumenchord.pianoweave.sheet.LyricLine
import com.lumenchord.pianoweave.sheet.SheetMeasure
import com.lumenchord.pianoweave.sheet.SheetScore
import com.lumenchord.pianoweave.sheet.SongbookPlan
import com.lumenchord.pianoweave.sheet.SongbookSizes
import com.lumenchord.pianoweave.ui.screens.pianoroll.BarsBlock
import com.lumenchord.pianoweave.ui.screens.pianoroll.OverLine
import com.lumenchord.pianoweave.ui.screens.pianoroll.SectionLabel
import com.lumenchord.pianoweave.ui.screens.pianoroll.WordsColumn
import com.lumenchord.pianoweave.ui.screens.pianoroll.rememberSongbookPainter
import com.lumenchord.pianoweave.ui.theme.LocalAppTheme

/**
 * A made-up verse of three bars (`| C . . Am7 | F | F . G . |`) as a chart, to show what the chords' settings do,
 * drawn by the chord view's own code.
 */
internal fun previewLayout(words: List<String>): ChordChartLayout {
    val quarter = 4
    val beatMs = 500L
    val measures = (0 until 3).map { SheetMeasure(number = it + 1, start = it * 4 * quarter, length = 4 * quarter, timeMs = it * 4 * beatMs, time = if (it == 0) 4 to 4 else null) }
    val score = SheetScore("", 0, false, quarter, measures, emptyList(), endMs = 12 * beatMs)
    fun change(bar: Int, beat: Int, chord: Int) = ChartChange(bar, (bar * 4 + beat) * quarter, (bar * 4 + beat) * beatMs, chord)
    val chart = ChordChart(
        metered = true, key = ChartKey("C", 0, false, 0), relative = null, tempo = null, meter = 4 to 4,
        chords = listOf(ChartChord("C", 0, "", "", null, null), ChartChord("A", 9, "m7", "m", null, null), ChartChord("F", 5, "", "", null, null), ChartChord("G", 7, "", "", null, null)),
        changes = listOf(change(0, 0, 0), change(0, 3, 1), change(1, 0, 2), change(2, 2, 3)),
        sections = listOf(ChartSection("verse", 1, 0, 0, 3, null, null))
    )
    return ChordChartLayout(score, chart, chart.sections, words.mapIndexed { i, text -> LyricLine(i * 4 * beatMs, text, (i + 1) * 4 * beatMs) })
}

/** The chart's look with these settings: one box, always as high, with as many of its lines as it holds. */
@Composable
internal fun ChordChartPreview(choice: ChartLyrics, simple: Boolean) {
    val lyrics = choice != ChartLyrics.OFF
    val theme = LocalAppTheme.current
    val density = LocalDensity.current
    val painter = rememberSongbookPainter(SongbookSizes.PHONE)
    val words = listOf(stringResource(R.string.chords_preview_line_1), stringResource(R.string.chords_preview_line_2), stringResource(R.string.chords_preview_line_3))
    val layout = remember(words, simple) { previewLayout(words).merged(simple) }
    val over = choice == ChartLyrics.BELOW
    val name = stringResource(R.string.section_numbered, stringResource(R.string.section_verse), 1)
    val description = stringResource(R.string.chords_preview)
    val paper = if (theme.isLight) lerp(theme.palette.surface, Color.White, 0.6f) else theme.palette.stageMiddle
    val shape = RoundedCornerShape(12.dp)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            // With larger text a higher box, the same for every choice
            .height(134.dp * density.fontScale.coerceAtLeast(1f))
            .background(paper, shape)
            .border(1.dp, painter.colors.box, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clipToBounds()
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.CenterStart
    ) {
        val room = with(density) { maxWidth.toPx() }
        // A line to each lyric line and its bar; without words, the rows of equal bars they come in
        val grid = remember(painter, room, simple, lyrics) {
            if (lyrics) painter.slotGrid(layout, layout.bars.map { listOf(it.index) }, room * 0.6f, simple, 0, null)
            else painter.evenGrid(layout, layout.bars.map { it.index }, room, simple, 0)
        }
        val lines = remember(layout, grid, lyrics) {
            if (lyrics) layout.lyrics.indices.map { SongbookPlan.line(layout, 0, listOf(it), listOf(it)) }
            else SongbookPlan.rows(layout, SongbookPlan.line(layout, 0, layout.bars.map { it.index }, emptyList()), cut = grid::rows)
        }
        Column(verticalArrangement = Arrangement.spacedBy(if (over) 4.dp else if (lyrics) 3.dp else 6.dp)) {
            SectionLabel(painter, name)
            if (over) {
                val sets = remember(painter, lines, room, simple) { lines.map { it to painter.over(layout, it, layout.lyrics[it.lyrics.first()].text, room, simple, 0) } }
                val free = with(density) { (this@BoxWithConstraints.maxHeight - painter.sizes.labelLine.sp.toDp()).toPx() }
                var used = 0f
                for ((line, set) in sets) {
                    used += set.height + with(density) { 4.dp.toPx() }
                    if (used > free) break
                    OverLine(painter, layout, line, set, simple, 0, Modifier.fillMaxWidth())
                }
            } else for (line in lines) Row(Modifier.fillMaxWidth()) {
                if (lyrics) WordsColumn(painter, layout.lyrics, line.lyrics, isCurrent = false, modifier = Modifier.weight(1f).padding(end = 10.dp))
                BarsBlock(painter, layout, grid, line.bars, simple, 0)
            }
        }
    }
}
