#ifndef AUDIO_OUTPUT_H
#define AUDIO_OUTPUT_H

#include <oboe/Oboe.h>
#include <atomic>
#include <memory>
#include <mutex>

#include "log_sink.h"
#include "timeline_buffer.h"
#include <android/log.h>

class AudioOutput;

// https://github.com/google/oboe/wiki/TechNote_HowToAvoidCrashes#avoid-deleting-objects-that-are-used-by-callbacks
/*
 * oboe data/error callbacks. oboe can invoke these even after stop()/close():
 * this object owns refs to everything the callbacks touch: a late callback can never
 * reach freed state. holds only weak_ptr to AudioOutput to break the ownership cycles
 * AudioOutput -> OboeCallbacks -> AudioOutput and
 * AudioOutput -> oboe::AudioStream -> OboeCallbacks -> AudioOutput
 */
class OboeCallbacks : public oboe::AudioStreamDataCallback,
                      public oboe::AudioStreamErrorCallback {
public:
    OboeCallbacks(std::shared_ptr<TimelineBuffer> timeline, std::shared_ptr<LogSink> log,
                  int channels)
        : mTimeline(std::move(timeline)), mLog(std::move(log)), mChannels(channels) {}

    void setClientGain(float g) { mClientGain.store(g, std::memory_order_relaxed); }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *, void *audioData,
                                          int32_t numFrames) override {
        auto *out = static_cast<int16_t *>(audioData);
        ScheduledFrameMark mark;
        const bool armed = mProbeState.load(std::memory_order_acquire) == ProbeState::Armed;
        mTimeline->read(out, numFrames, mPresentationDelayNs.load(std::memory_order_relaxed),
                        armed ? &mark : nullptr);
        if (mark.ptsNs != 0) {
            mProbeFrame = mWrittenFrames + mark.index;
            mProbePtsNs = mark.ptsNs;
            mProbeState.store(ProbeState::Ready, std::memory_order_release);
        }
        mWrittenFrames += numFrames;

        const float gain = mClientGain.load(std::memory_order_relaxed);
        if (gain < 1.0f) {
            const size_t n = (size_t)numFrames * mChannels;
            for (size_t i = 0; i < n; i++) out[i] = (int16_t)(out[i] * gain);
        }
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream *, oboe::Result error) override;  // needs AudioOutput

private:
    friend class AudioOutput;

    std::shared_ptr<TimelineBuffer> mTimeline;
    std::shared_ptr<LogSink> mLog;
    const int mChannels;
    std::atomic<float> mClientGain{1.0f};
    std::atomic<int32_t> mPresentationDelayNs{0};
    std::weak_ptr<AudioOutput> mOwner;

    // One hand-off per probe. No timestamp query, locking or logging in the callback.
    enum class ProbeState { Idle, Armed, Ready };
    std::atomic<ProbeState> mProbeState{ProbeState::Idle};
    int64_t mWrittenFrames = 0; // callback only, except before stream start
    int64_t mProbeFrame = 0;
    int64_t mProbePtsNs = 0;
};

/*
 * low-latency audio output via oboe (AAudio or OpenSL ES). data callback pulls PCM from
 * TimelineBuffer and applies sender gain; transparently handles device-loss errors
 * (e.g. BT/headset change)
 */
class AudioOutput {
public:
    static std::shared_ptr<AudioOutput> create(int sampleRate, int channels, int oboeBufferFrames,
                                               bool lowLatency,
                                               std::shared_ptr<TimelineBuffer> timeline,
                                               std::shared_ptr<LogSink> log) {
        auto out = std::make_shared<AudioOutput>(sampleRate, channels, oboeBufferFrames,
                                                 lowLatency, std::move(timeline), std::move(log));
        out->mCallbacks->mOwner = out;
        return out;
    }

    AudioOutput(int sampleRate, int channels, int oboeBufferFrames, bool lowLatency,
                std::shared_ptr<TimelineBuffer> timeline, std::shared_ptr<LogSink> log)
        : mSampleRate(sampleRate), mChannels(channels), mOboeBufferFrames(oboeBufferFrames),
          mLowLatency(lowLatency), mTimeline(std::move(timeline)), mLog(std::move(log)),
          mCallbacks(std::make_shared<OboeCallbacks>(mTimeline, mLog, channels)) {}

    ~AudioOutput() { stop(); }

    bool start() {
        std::lock_guard<std::mutex> lk(mLock);
        mClosing.store(false);
        if (!openLocked()) return false;
        if (mStream->requestStart() != oboe::Result::OK) {
            mStream->close();
            mStream.reset();
            return false;
        }
        return true;
    }

    void stop() {
        std::lock_guard<std::mutex> lk(mLock);
        mClosing.store(true);
        if (mStream) {
            mStream->stop();
            mStream->close();
            mStream.reset();
        }
    }

    void setClientGain(float g) { mCallbacks->setClientGain(g); }

    // Called on the RAOP producer, never inside onAudioReady. The stream can
    // change on route loss, so sample under the same lock as open/close.
    void samplePresentationDelay(int thresholdMs) {
        std::unique_lock<std::mutex> lk(mLock, std::try_to_lock);
        if (!lk.owns_lock() || !mStream) return;
        if (mStream->getAudioApi() != oboe::AudioApi::AAudio) {
            if (!mDelayReported) {
                mDelayReported = true;
                __android_log_print(ANDROID_LOG_WARN, "JustTVRaopSync",
                                    "RAOP delay: backend=OpenSL ES measurement=unavailable applied=0 ms");
            }
            return;
        }
        const int64_t now = monoNs();
        if (now < mNextDelaySampleNs) return;
        mNextDelaySampleNs = now + 125'000'000;
        if (mDelayReportAtNs == 0) mDelayReportAtNs = now + 3 * NS_PER_SEC;

        sampleFrameTiming(now);
        const auto result = mStream->calculateLatencyMillis();
        const bool applied = result && mDelayFilter.observe(result.value(), now, thresholdMs);
        if (applied) {
            const int32_t delay = mDelayFilter.delayNs();
            mCallbacks->mPresentationDelayNs.store(delay, std::memory_order_relaxed);
            mLog->info("RAOP output delay applied: %.1f ms (threshold %d ms)", delay / 1e6, thresholdMs);
        }
        if (applied || (!mDelayReported && now >= mDelayReportAtNs)) {
            mDelayReported = true;
            const double delayMs = mDelayFilter.delayNs() / 1e6;
            if (result) {
                const double measuredMs = result.value();
                const bool valid = measuredMs >= 0.0 && measuredMs <= 500.0;
                __android_log_print(ANDROID_LOG_WARN, "JustTVRaopSync",
                                    "RAOP delay: backend=AAudio measurement=%.1f ms applied=%.1f ms status=%s",
                                    measuredMs, delayMs, applied ? "applied" : valid ? "collecting" : "out-of-range");
            } else {
                __android_log_print(ANDROID_LOG_WARN, "JustTVRaopSync",
                                    "RAOP delay: backend=AAudio measurement=%s applied=%.1f ms",
                                    oboe::convertToText(result.error()), delayMs);
            }
        }
    }

    // packed: nests into AudioDebugData with fixed layout
    struct __attribute__((packed)) Debug {
        int32_t xrun;  // cumulative
    };
    Debug debugInfo() {
        std::unique_lock<std::mutex> lk(mLock, std::try_to_lock);
        if (lk.owns_lock() && mStream) {
            auto r = mStream->getXRunCount();
            if (r) mLastXrun = r.value();
        }
        return Debug{mLastXrun};
    }

private:
    friend class OboeCallbacks;

    void sampleFrameTiming(int64_t now) {
        using State = OboeCallbacks::ProbeState;
        if (mProbeAtNs == 0) mProbeAtNs = now + 2 * NS_PER_SEC;
        const auto state = mCallbacks->mProbeState.load(std::memory_order_acquire);
        if (state == State::Idle && now >= mProbeAtNs) {
            mCallbacks->mProbeState.store(State::Armed, std::memory_order_release);
        } else if (state == State::Ready) {
            int64_t position = 0, timestampNs = 0;
            const auto result = mStream->getTimestamp(CLOCK_MONOTONIC, &position, &timestampNs);
            const int64_t frame = mCallbacks->mProbeFrame;
            if (result == oboe::Result::OK && timestampNs > 0 && position >= frame &&
                position - frame <= mSampleRate) {
                const int64_t pts = mCallbacks->mProbePtsNs;
                const int64_t presented = timestampNs - (position - frame) * NS_PER_SEC / mSampleRate;
                __android_log_print(ANDROID_LOG_WARN, "JustTVRaopSync",
                                    "RAOP frame: frame=%lld expected_ns=%lld audio_ns=%lld late_ms=%.2f",
                                    (long long)frame, (long long)pts, (long long)presented,
                                    (presented - pts) / 1e6);
            } else if (now < mProbeAtNs + 4 * NS_PER_SEC) {
                return;
            } else {
                __android_log_print(ANDROID_LOG_WARN, "JustTVRaopSync",
                                    "RAOP frame: timestamp unavailable (%s)", oboe::convertToText(result));
            }
            mCallbacks->mProbeState.store(State::Idle, std::memory_order_release);
            mProbeAtNs = now + 5 * NS_PER_SEC;
        }
    }

    // oboe error thread, on device loss: reopen and restart unless tearing down
    void reopenAfterError() {
        std::lock_guard<std::mutex> lk(mLock);
        if (mClosing.load()) return;
        mStream.reset();
        mTimeline->reprime();
        if (openLocked()) mStream->requestStart();
    }

    bool openLocked() {  // caller holds mLock
        mDelayFilter = {};
        mNextDelaySampleNs = 0;
        mDelayReportAtNs = 0;
        mDelayReported = false;
        mProbeAtNs = 0;
        mCallbacks->mWrittenFrames = 0;
        mCallbacks->mProbeState.store(OboeCallbacks::ProbeState::Idle, std::memory_order_relaxed);
        mCallbacks->mPresentationDelayNs.store(0, std::memory_order_relaxed);
        // see: https://developer.android.com/games/sdk/oboe/low-latency-audio
        oboe::AudioStreamBuilder b;
        b.setDirection(oboe::Direction::Output)
            ->setSharingMode(oboe::SharingMode::Shared)
            ->setFormat(oboe::AudioFormat::I16)
            ->setChannelCount(mChannels)
            ->setSampleRate(mSampleRate)
            ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
            ->setContentType(oboe::ContentType::Music)
            ->setDataCallback(mCallbacks)
            ->setErrorCallback(mCallbacks);
        if (mLowLatency) {
            // game use case may enable extra latency optimizations
            b.setPerformanceMode(oboe::PerformanceMode::LowLatency)->setUsage(oboe::Usage::Game);
        } else {
            // media use case may have better quality and lower power
            b.setPerformanceMode(oboe::PerformanceMode::PowerSaving)->setUsage(oboe::Usage::Media);
        }
        oboe::Result r = b.openStream(mStream);
        if (r != oboe::Result::OK) {
            mLog->error("Failed to open Oboe stream: %s", oboe::convertToText(r));
            return false;
        }
        if (mOboeBufferFrames > 0) {
            mStream->setBufferSizeInFrames(mOboeBufferFrames);
        } else if (mLowLatency) {
            // smallest reasonable buffer in low-latency mode
            mStream->setBufferSizeInFrames(mStream->getFramesPerBurst() * 2);
        }

        // log what we actually got: oboe may clamp the buffer, fall back to a
        // higher-latency API, or deny the low-latency path
        const bool aaudio = mStream->getAudioApi() == oboe::AudioApi::AAudio;
        const char *api = aaudio ? "AAudio"
                        : mStream->getAudioApi() == oboe::AudioApi::OpenSLES ? "OpenSLES" : "?";
        const bool lowLatency = mStream->getPerformanceMode() == oboe::PerformanceMode::LowLatency;
        const bool mmap = aaudio && oboe::OboeExtensions::isMMapUsed(mStream.get());
        mLog->info("Oboe out: %s%s, mmap=%s, buffer=%d/%d frames, burst=%d, %d Hz",
                  api, lowLatency ? " (low-latency)" : "", mmap ? "yes" : "no",
                  mStream->getBufferSizeInFrames(), mStream->getBufferCapacityInFrames(),
                  mStream->getFramesPerBurst(), mStream->getSampleRate());
        // adaptive tuner needs final buffer size
        mTimeline->noteOutputBufferFrames(mStream->getBufferSizeInFrames());
        return true;
    }

    const int mSampleRate;
    const int mChannels;

    const int mOboeBufferFrames;
    const bool mLowLatency;

    std::shared_ptr<TimelineBuffer> mTimeline;
    std::shared_ptr<LogSink> mLog;
    std::atomic<bool> mClosing{false};
    std::shared_ptr<OboeCallbacks> mCallbacks;
    std::shared_ptr<oboe::AudioStream> mStream;
    std::mutex mLock;                    // guards open/close
    OutputDelayFilter mDelayFilter;       // under mLock
    int64_t mNextDelaySampleNs = 0;
    int64_t mDelayReportAtNs = 0;
    bool mDelayReported = false;
    int64_t mProbeAtNs = 0;
    int32_t mLastXrun = 0;               // debug-poll thread only
};

inline void OboeCallbacks::onErrorAfterClose(oboe::AudioStream *, oboe::Result error) {
    // device disconnect (e.g. BT/headset change): oboe already closed the stream, ask
    // AudioOutput to reopen
    mLog->error("Oboe stream error: %s - reopening", oboe::convertToText(error));
    if (auto owner = mOwner.lock()) owner->reopenAfterError();
}

#endif  // AUDIO_OUTPUT_H
