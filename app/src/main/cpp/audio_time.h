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
