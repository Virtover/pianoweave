package com.lumenchord.pianoweave.ui

import com.lumenchord.pianoweave.ui.components.developer.IdleStage
import com.lumenchord.pianoweave.ui.components.developer.AdArtKind
import com.lumenchord.pianoweave.ui.components.developer.idleAds
import com.lumenchord.pianoweave.ui.components.developer.idleStage
import com.lumenchord.pianoweave.ui.components.developer.randomAdGapMillis
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperIdleTest {
    @Test
    fun maxwellAfterAMinute() {
        assertEquals(IdleStage.None, idleStage(0))
        assertEquals(IdleStage.None, idleStage(59_999))
        assertEquals(IdleStage.Maxwell, idleStage(60_000))
        assertEquals(IdleStage.Maxwell, idleStage(3_600_000))
    }

    @Test
    fun randomAdsComeOneToFiveMinutesApart() {
        val random = Random(2137)
        repeat(1_000) {
            val gap = randomAdGapMillis(random)
            assertTrue(gap in 1 * 60_000L..5 * 60_000L)
        }
    }

    @Test
    fun everyAdHasItsWordsAndEveryPictureIsUsed() {
        idleAds.forEach { ad ->
            assertTrue(ad.product.isNotBlank() && ad.headline.isNotBlank() && ad.body.isNotBlank() && ad.cta.isNotBlank())
            assertTrue(ad.colors.size >= 2)
        }
        assertEquals(AdArtKind.entries.toSet(), idleAds.map { it.art }.toSet())
    }
}
