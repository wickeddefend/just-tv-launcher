package io.github.jqssun.airplay.audio

/**
 * RAOP progress messages include positions, not playback state. After a pause the sender can
 * still report old positions or a seek. Look for actual progression before inferring resume.
 * Called on the service's main looper; times are monotonic milliseconds.
 */
internal class PausedAirPlayProgress {
    private var pausedAtMs = 0L
    private var previous: Sample? = null
    private var lastSignalFrames = -1L
    private var consecutiveSignalSamples = 0

    fun paused(nowMs: Long) {
        pausedAtMs = nowMs
        previous = null
        lastSignalFrames = -1L
        consecutiveSignalSamples = 0
    }

    fun indicatesResume(trackStart: Long, positionMs: Long, nowMs: Long): Boolean {
        if (nowMs - pausedAtMs < SETTLE_MS) return false
        val last = previous
        val sample = Sample(trackStart, positionMs, nowMs)
        if (last == null || last.trackStart != trackStart) {
            previous = sample
            return false
        }
        val elapsed = nowMs - last.timeMs
        val advanced = positionMs - last.positionMs
        if (elapsed < MIN_SAMPLE_GAP_MS && advanced >= 0) return false
        previous = sample
        // Duplicates, rewinds and a single large position jump are not evidence of playback.
        return elapsed >= MIN_SAMPLE_GAP_MS && advanced > 0 && advanced <= elapsed + SEEK_TOLERANCE_MS
    }

    fun audioIndicatesResume(frames: Long, nowMs: Long): Boolean {
        if (nowMs - pausedAtMs < SETTLE_MS) return false
        val last = lastSignalFrames
        lastSignalFrames = frames
        if (last < 0 || frames < last || frames - last < MIN_SIGNAL_FRAMES) {
            consecutiveSignalSamples = 0
            return false
        }
        consecutiveSignalSamples++
        return consecutiveSignalSamples >= 2
    }

    private data class Sample(val trackStart: Long, val positionMs: Long, val timeMs: Long)

    private companion object {
        const val SETTLE_MS = 1_000L
        const val MIN_SAMPLE_GAP_MS = 150L
        const val SEEK_TOLERANCE_MS = 500L
        const val MIN_SIGNAL_FRAMES = 1_024L
    }
}
