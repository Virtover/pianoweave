package com.lumenchord.pianoweave.ui.viewmodel

import com.lumenchord.pianoweave.sheet.ChordChartParser
import com.lumenchord.pianoweave.sheet.ChordEdit
import com.lumenchord.pianoweave.sheet.ChordEdits
import com.lumenchord.pianoweave.sheet.EditedChord
import com.lumenchord.pianoweave.sheet.EditHistory
import com.lumenchord.pianoweave.sheet.SectionLayout
import com.lumenchord.pianoweave.sheet.LyricEdits
import com.lumenchord.pianoweave.sheet.LyricLine
import com.lumenchord.pianoweave.sheet.Lyrics
import com.lumenchord.pianoweave.sheet.SongLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Undo and redo of chart edits as they are kept: the state given back is written as a new edit, so another device that
 * still has the undone one takes the undo rather than bringing the edit back; a reset undone likewise.
 */
class ChartEditsRestoreTest {
    private val chart = ChordChartParser.parse(
        """{"metered": true, "key": {"tonic": "C", "pc": 0, "mode": "major", "fifths": 0}, "chords": [], "changes": [],
        "sections": [{"name": "verse", "number": 1, "group": 0, "start": 0, "end": 4},
                     {"name": "chorus", "number": 1, "group": 1, "start": 4, "end": 8}]}""", 8
    )!!
    private val numbered = { name: String, n: Int -> "$name $n" }

    @Test
    fun undoingARenameAndAResetSyncsAsAnEdit() {
        val history = EditHistory<SongChartEdits>()
        val none = SongChartEdits.NONE
        val named = SongChartEdits(SectionLayout.of(chart, 8, 10).renamed(1, "Hook", false, 10, numbered), ChordEdits(true, listOf(ChordEdit(4, EditedChord(0, "", null), 10))))
        history.record(none, named)
        val reset = SongChartEdits(named.layout!!.reset(20), named.chords!!.reset(20))
        history.record(named, reset)

        // Undo the reset: the names and chords again, newer than the reset another device may hold
        val undoReset = restore(reset, history.undo()!!, 30)
        assertEquals("Hook", undoReset.layout!!.merge(reset.layout!!).sections[1].label)
        assertEquals(1, undoReset.chords!!.merge(reset.chords!!).edits.count { !it.revert })
        // Undo the rename too: nothing of it comes back from a device that still has it
        val undoAll = restore(undoReset, history.undo()!!, 40)
        assertTrue(undoAll.layout!!.merge(named.layout!!).isReset)
        assertTrue(undoAll.chords!!.merge(named.chords!!).isEmpty())
        // And redo
        val redo = restore(undoAll, history.redo()!!, 50)
        assertEquals("Hook", redo.layout!!.merge(undoAll.layout!!).sections[1].label)
    }

    @Test
    fun undoingLyricEditsSyncsAsAnEditAndTheCaptionsComeBack() {
        val captions = SongLyrics("captions", false, "en", listOf(LyricLine(1_000, "From the captions")))
        val history = EditHistory<SongChartEdits>()
        val mine = SongChartEdits(null, null, LyricEdits(10, listOf(LyricLine(1_000, "Mine"))))
        history.record(SongChartEdits.NONE, mine)
        val reset = SongChartEdits(null, null, LyricEdits(20, emptyList(), isReset = true))
        history.record(mine, reset)
        assertEquals("From the captions", Lyrics.shown(captions, reset.lyrics).single().text)
        // Undo the reset: the user's own again, newer than the reset another device may hold
        val back = restore(reset, history.undo()!!, 30)
        assertEquals("Mine", Lyrics.shown(captions, back.lyrics!!.merge(reset.lyrics!!)).single().text)
        // Undo the edit too: the captions, also on a device that still has the edit
        val none = restore(back, history.undo()!!, 40)
        assertEquals("From the captions", Lyrics.shown(captions, none.lyrics!!.merge(mine.lyrics!!)).single().text)
    }
}
