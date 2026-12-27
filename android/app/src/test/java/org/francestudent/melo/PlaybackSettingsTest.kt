package org.francestudent.melo

import org.francestudent.melo.playback.PlaybackSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSettingsTest {
    @Test
    fun normalisationQuietsLoudTracksWithAFloor() {
        assertEquals(1f, PlaybackSettings.normalizationGain(null), 0.0001f)
        assertEquals(1f, PlaybackSettings.normalizationGain(0.0), 0.0001f)
        assertEquals(1f, PlaybackSettings.normalizationGain(-7.5), 0.0001f)
        assertEquals(0.5012f, PlaybackSettings.normalizationGain(6.0), 0.001f)
        assertEquals(0.2512f, PlaybackSettings.normalizationGain(12.0), 0.001f)
        // Floor: a wrong value never mutes a track.
        assertEquals(0.25f, PlaybackSettings.normalizationGain(30.0), 0.0001f)
    }

    @Test
    fun fadeRisesAtTheStartAndFallsAtTheEnd() {
        assertEquals(1f, PlaybackSettings.fadeFactor(10.0, 200.0, 0.0), 0.0001f)
        assertEquals(0.5f, PlaybackSettings.fadeFactor(2.0, 200.0, 4.0), 0.0001f)
        assertEquals(1f, PlaybackSettings.fadeFactor(100.0, 200.0, 4.0), 0.0001f)
        assertEquals(0.25f, PlaybackSettings.fadeFactor(199.0, 200.0, 4.0), 0.0001f)
        assertEquals(0f, PlaybackSettings.fadeFactor(0.0, 200.0, 4.0), 0.0001f)
        // Without a known duration only the start fades.
        assertEquals(0.5f, PlaybackSettings.fadeFactor(2.0, null, 4.0), 0.0001f)
        assertEquals(1f, PlaybackSettings.fadeFactor(99.0, null, 4.0), 0.0001f)
    }

    @Test
    fun shortTracksUseAtMostAThirdOnEachSide() {
        // A 6 s track with a 4 s fade: 2 s each side.
        assertEquals(0.5f, PlaybackSettings.fadeFactor(1.0, 6.0, 4.0), 0.0001f)
        assertEquals(0.5f, PlaybackSettings.fadeFactor(5.0, 6.0, 4.0), 0.0001f)
        assertEquals(1f, PlaybackSettings.fadeFactor(3.0, 6.0, 4.0), 0.0001f)
        assertEquals(1f, PlaybackSettings.fadeFactor(1.0, 0.0, 4.0), 0.0001f)
    }

    @Test
    fun overlapOnlyInTheLastSeconds() {
        assertFalse(PlaybackSettings.isInOverlap(190.0, 200.0, 0.0))
        assertFalse(PlaybackSettings.isInOverlap(190.0, 200.0, 4.0))
        assertTrue(PlaybackSettings.isInOverlap(197.0, 200.0, 4.0))
        assertFalse(PlaybackSettings.isInOverlap(199.8, 200.0, 4.0))
        assertFalse(PlaybackSettings.isInOverlap(200.0, 200.0, 4.0))
        // Short track: at most a third.
        assertFalse(PlaybackSettings.isInOverlap(5.6, 6.0, 4.0))
        assertTrue(PlaybackSettings.isInOverlap(5.4, 6.0, 4.0))
    }
}
