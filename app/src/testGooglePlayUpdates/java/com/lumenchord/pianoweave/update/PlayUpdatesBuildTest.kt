package com.lumenchord.pianoweave.update

import com.lumenchord.pianoweave.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayUpdatesBuildTest {
    @Test
    fun thisBuildIsUpdatedByGooglePlay() {
        assertEquals("google_play", BuildConfig.UPDATE_SOURCE)
        assertEquals("", BuildConfig.UPDATE_REPOSITORY)
        // Play draws its own update screens: no previews of ours
        assertEquals(emptyList<String>(), AppUpdates.PREVIEW_CASES)
    }
}
