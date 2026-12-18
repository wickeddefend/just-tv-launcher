#ifndef AUDIO_TIME_H
#define AUDIO_TIME_H

#include <algorithm>
#include <array>
#include <cstdint>
#include <ctime>

static constexpr int64_t NS_PER_SEC = 1000000000LL;

static inline int64_t clockNs(clockid_t clock) {
    struct timespec ts;
    clock_gettime(clock, &ts);
    return (int64_t)ts.tv_sec * NS_PER_SEC + ts.tv_nsec;
}

static inline int64_t monoNs() { return clockNs(CLOCK_MONOTONIC); }

// Output clock for scheduled PCM. Callback delivery is not an audio timestamp:
// use it to start or recover the clock, then advance by the actual frame count.
class RenderClock {
public:
    int64_t nextBlock(int64_t nowNs, int frames, int rate) {
        const int64_t error = nowNs - mNextNs;
        if (mNextNs == 0 || error < -250'000'000 || error > 250'000'000) {
            mNextNs = nowNs;
            mRemainder = 0;
            mPhaseErrorNs = 0;
        } else {
            // A single late callback must not remove samples from the stream.
            mPhaseErrorNs += (std::clamp<int64_t>(error, -20'000'000, 20'000'000)
                              - mPhaseErrorNs) / 32;
            if (mPhaseErrorNs > 2'000'000 || mPhaseErrorNs < -2'000'000) {
                mNextNs += std::clamp<int64_t>(mPhaseErrorNs / 256, -8'000, 8'000);
            }
        }
        const int64_t start = mNextNs;
        const int64_t frameNs = (int64_t)frames * NS_PER_SEC + mRemainder;
        mNextNs += frameNs / rate;
        mRemainder = frameNs % rate;
        return start;
    }

private:
    int64_t mNextNs = 0;
    int64_t mRemainder = 0;
    int64_t mPhaseErrorNs = 0;
};

// Producer-side filter for measured time between handing a frame to Android and
// its presentation. Estimate continuously, but publish only at interval boundaries.
class OutputDelayFilter {
public:
    bool observe(double milliseconds, int64_t nowNs, int thresholdMs) {
        if (!(milliseconds >= 0.0 && milliseconds <= 500.0)) return false;
        mSamples[mIndex] = static_cast<int32_t>(milliseconds * 1'000'000);
        mIndex = (mIndex + 1) % mSamples.size();
        if (mCount < mSamples.size() && ++mCount < mSamples.size()) return false;
        auto sorted = mSamples;
        std::sort(sorted.begin(), sorted.end());
        const int32_t median = sorted[sorted.size() / 2];
        if (mNextReviewNs == 0) {
            mEstimateNs = mDelayNs = median;
            mNextReviewNs = nowNs + 15 * NS_PER_SEC;
            return true;
        }

        // Keep smoothing noisy measurements without moving the audio clock.
        const int32_t change = (median - mEstimateNs) / 4;
        mEstimateNs += std::clamp(change, -2'000'000, 2'000'000);
        if (nowNs < mNextReviewNs) return false;

        mNextReviewNs = nowNs + 15 * NS_PER_SEC;
        const int32_t threshold = thresholdMs * 1'000'000;
        const int32_t drift = mEstimateNs - mDelayNs;
        if (drift >= -threshold && drift <= threshold) return false;
        mDelayNs = mEstimateNs;
        return true;
    }

    int32_t delayNs() const { return mDelayNs; }

private:
    std::array<int32_t, 5> mSamples{};
    size_t mCount = 0;
    size_t mIndex = 0;
    int32_t mDelayNs = 0;
    int32_t mEstimateNs = 0;
    int64_t mNextReviewNs = 0;
};

#endif  // AUDIO_TIME_H
