package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Undo and redo: in order, a new edit clearing what could be redone, at most a bounded number of steps. */
class EditHistoryTest {
    @Test
    fun undoAndRedoGoBackAndForth() {
        val history = EditHistory<String>()
        history.record("a", "b")
        history.record("b", "c")
        assertEquals("b", history.undo())
        assertEquals("a", history.undo())
        assertNull(history.undo())
        assertEquals("b", history.redo())
        assertEquals("c", history.redo())
        assertNull(history.redo())
        // No change, no step
        history.record("c", "c")
        assertEquals("b", history.undo())
    }

    @Test
    fun aNewEditClearsWhatCouldBeRedone() {
        val history = EditHistory<String>()
        history.record("a", "b")
        history.record("b", "reset")
        assertEquals("b", history.undo())
        assertTrue(history.canRedo)
        history.record("b", "x")
        assertFalse(history.canRedo)
        assertEquals("b", history.undo())
        assertEquals("a", history.undo())
    }

    /** A message's own undo takes back exactly its edit: not another made since, and not twice. */
    @Test
    fun oneEditIsUndoneOnlyWhileItIsTheLast() {
        val history = EditHistory<String>()
        history.record("a", "b")
        val paste = history.record("b", "pasted")
        assertEquals(paste, history.last)
        assertEquals(0L, history.record("pasted", "pasted"))
        assertEquals(paste, history.last)
        val later = history.record("pasted", "c")
        assertNull(history.undo(only = paste))
        assertEquals("pasted", history.undo(only = later))
        // The later edit undone, the paste is the last again
        assertEquals("b", history.undo(only = paste))
        assertNull(history.undo(only = paste))
        // Redo brings it back, as the same edit
        assertEquals("pasted", history.redo())
        assertEquals(paste, history.last)
    }

    @Test
    fun theHistoryIsBounded() {
        val history = EditHistory<Int>(limit = 3)
        for (i in 0 until 10) history.record(i, i + 1)
        assertEquals(9, history.undo())
        assertEquals(8, history.undo())
        assertEquals(7, history.undo())
        assertNull(history.undo())
        assertEquals(EditHistory.LIMIT, 200)
    }
}
