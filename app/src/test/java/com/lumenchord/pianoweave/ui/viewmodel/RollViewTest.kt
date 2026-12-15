package com.lumenchord.pianoweave.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The piano roll's views go round both ways: falling notes, sheet music, chords, and back to the falling notes. */
class RollViewTest {
    @Test
    fun swipesGoRoundBothWays() {
        assertEquals(RollView.SHEET_MUSIC, RollView.FALLING_NOTES.next)
        assertEquals(RollView.CHORDS, RollView.SHEET_MUSIC.next)
        assertEquals(RollView.FALLING_NOTES, RollView.CHORDS.next)
        assertEquals(RollView.CHORDS, RollView.FALLING_NOTES.previous)
        assertEquals(RollView.SHEET_MUSIC, RollView.CHORDS.previous)
        assertEquals(RollView.FALLING_NOTES, RollView.SHEET_MUSIC.previous)
        RollView.entries.forEach { assertEquals(it, it.next.previous) }
    }

    @Test
    fun aStoredViewIsReadByName() {
        assertEquals(RollView.CHORDS, RollView.fromName("CHORDS"))
        assertNull(RollView.fromName(null))
        assertNull(RollView.fromName("TABS"))
    }
}
