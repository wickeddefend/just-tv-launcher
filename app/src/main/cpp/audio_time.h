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
// its presentation. Median rejects individual jitter spikes; the update is slew-limited.
class OutputDelayFilter {
public:
    bool observe(double milliseconds) {
        if (!(milliseconds >= 0.0 && milliseconds <= 500.0)) return false;
        mSamples[mIndex] = static_cast<int32_t>(milliseconds * 1'000'000);
        mIndex = (mIndex + 1) % mSamples.size();
        if (mCount < mSamples.size() && ++mCount < mSamples.size()) return false;
        auto sorted = mSamples;
        std::sort(sorted.begin(), sorted.end());
        const int32_t median = sorted[sorted.size() / 2];
        if (!mValid) {
            mDelayNs = median;
            mValid = true;
        } else {
            const int32_t change = (median - mDelayNs) / 4;
            mDelayNs += std::clamp(change, -2'000'000, 2'000'000);
        }
        return true;
    }

    int32_t delayNs() const { return mDelayNs; }

private:
    std::array<int32_t, 5> mSamples{};
    size_t mCount = 0;
    size_t mIndex = 0;
    int32_t mDelayNs = 0;
    bool mValid = false;
};

#endif  // AUDIO_TIME_H
