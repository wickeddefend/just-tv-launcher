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

    @Test fun audibleOutputCanResumeWithoutAnyProgressReports() {
        val progress = PausedAirPlayProgress()
        progress.paused(1_000)

        assertFalse(progress.audioIndicatesResume(10_000, 1_500))
        assertFalse(progress.audioIndicatesResume(20_000, 2_000))
        assertFalse(progress.audioIndicatesResume(31_000, 2_250))
        assertTrue(progress.audioIndicatesResume(42_000, 2_500))
    }

    @Test fun bufferedTailOrSilentOutputDoesNotResumePlayback() {
        val progress = PausedAirPlayProgress()
        progress.paused(1_000)

        assertFalse(progress.audioIndicatesResume(10_000, 1_250))
        assertFalse(progress.audioIndicatesResume(20_000, 2_000))
        assertFalse(progress.audioIndicatesResume(22_000, 2_250))
        assertFalse(progress.audioIndicatesResume(22_000, 2_500))
        assertFalse(progress.audioIndicatesResume(22_000, 2_750))
    }

    @Test fun outputRebuildResetsTheSignalBaseline() {
        val progress = PausedAirPlayProgress()
        progress.paused(0)

        assertFalse(progress.audioIndicatesResume(18_000, 1_000))
        assertFalse(progress.audioIndicatesResume(29_000, 1_250))
        assertFalse(progress.audioIndicatesResume(100, 1_500))
        assertFalse(progress.audioIndicatesResume(11_100, 1_750))
        assertTrue(progress.audioIndicatesResume(22_100, 2_000))
    }
}
