package io.github.jqssun.airplay.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PausedAirPlayProgressTest {
    @Test fun queuedProgressAndRepeatedPositionDoNotUndoPause() {
        val progress = PausedAirPlayProgress()
        progress.paused(1_000)

        assertFalse(progress.indicatesResume(7, 5_000, 1_100))
        assertFalse(progress.indicatesResume(7, 5_200, 1_500))
        assertFalse(progress.indicatesResume(7, 5_200, 2_500))
        assertFalse(progress.indicatesResume(7, 5_200, 6_000))
    }

    @Test fun advancingSenderProgressCanResumePlayback() {
        val progress = PausedAirPlayProgress()
        progress.paused(1_000)

        assertFalse(progress.indicatesResume(7, 5_200, 3_000))
        assertTrue(progress.indicatesResume(7, 5_700, 3_500))
    }

    @Test fun closelySpacedReportsCanAccumulateEvidence() {
        val progress = PausedAirPlayProgress()
        progress.paused(1_000)

        assertFalse(progress.indicatesResume(7, 5_200, 3_000))
        assertFalse(progress.indicatesResume(7, 5_300, 3_100))
        assertTrue(progress.indicatesResume(7, 5_400, 3_200))
    }

    @Test fun seekAndTrackChangeDoNotLookLikeResume() {
        val progress = PausedAirPlayProgress()
        progress.paused(1_000)

        assertFalse(progress.indicatesResume(7, 5_200, 3_000))
        assertFalse(progress.indicatesResume(7, 45_000, 3_500))
        assertFalse(progress.indicatesResume(8, 200, 4_000))
        assertFalse(progress.indicatesResume(8, 200, 4_500))
        assertTrue(progress.indicatesResume(8, 700, 5_000))
    }

    @Test fun anotherPauseResetsAnyCandidateProgress() {
        val progress = PausedAirPlayProgress()
        progress.paused(1_000)
        assertFalse(progress.indicatesResume(7, 5_200, 3_000))

        progress.paused(3_100)
        assertFalse(progress.indicatesResume(7, 5_700, 4_500))
    }
}
