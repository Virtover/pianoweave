package com.lumenchord.pianoweave.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One video is one song, however its link was shared: another form of the link must never pay for it again. */
class VideoLinksTest {

    private val watch = "https://www.youtube.com/watch?v=jNQXAC9IVRw"

    @Test
    fun everyWayToShareAVideo_isTheSameLink() {
        for (link in listOf(
            watch, "  $watch  ", "youtube.com/watch?v=jNQXAC9IVRw", "http://youtube.com/watch?v=jNQXAC9IVRw&t=5s",
            "https://m.youtube.com/watch?v=jNQXAC9IVRw&feature=share", "https://music.youtube.com/watch?v=jNQXAC9IVRw&si=AbC",
            "https://www.youtube.com/watch?app=desktop&list=PLx&v=jNQXAC9IVRw&index=2#x", "HTTPS://WWW.YouTube.com/watch?v=jNQXAC9IVRw",
            "https://youtu.be/jNQXAC9IVRw", "youtu.be/jNQXAC9IVRw?si=Zz9-x_1&t=3", "https://youtu.be/jNQXAC9IVRw&t=3",
            "https://youtube.com/shorts/jNQXAC9IVRw?si=one", "https://www.youtube.com/shorts/jNQXAC9IVRw/", "https://www.youtube.com/live/jNQXAC9IVRw?si=two",
            "https://www.youtube.com/embed/jNQXAC9IVRw"
        )) assertEquals(link, watch, canonicalVideoLink(link))
    }

    @Test
    fun otherLinks_stayAsTheyAre() {
        for (link in listOf(
            "https://www.tiktok.com/@a/video/7312345678901234567?x=1", "https://vm.tiktok.com/ZMabc/", "https://example.com/watch?v=jNQXAC9IVRw",
            "https://notyoutube.com/watch?v=jNQXAC9IVRw", "https://www.youtube.com/@channel", "https://www.youtube.com/playlist?list=PLx", "https://youtu.be/", "upload://job", ""
        )) assertEquals(link, canonicalVideoLink(link))
    }

    @Test
    fun aSongSavedUnderAnOlderFormOfItsLink_isFound_inItsOwnModeAndPart() {
        val old = "https://youtube.com/shorts/jNQXAC9IVRw?si=one"
        assertTrue(isSameSong(old, watch))
        assertTrue(isSameSong("https://youtu.be/jNQXAC9IVRw", watch))
        assertFalse(isSameSong(old, libraryKey(watch, TranscriptionMode.Ensemble)))
        assertTrue(isSameSong(libraryKey(old, TranscriptionMode.Ensemble), libraryKey(watch, TranscriptionMode.Ensemble)))
        assertFalse(isSameSong(old, clipSourceKey(watch, Clip(5, 10))))
        assertFalse(isSameSong(watch, "https://www.youtube.com/watch?v=AAAAAAAAAAA"))
        assertEquals(listOf<Clip?>(null), overlappingParts(listOf(old), watch, TranscriptionMode.Transcription, Clip(5, 10)))
    }
}
