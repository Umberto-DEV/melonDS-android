#include "OboeCallback.h"
#include "MelonDSAudio.h"
#include "types.h"
#include "Platform.h"
#include "SPU.h"

using namespace melonDS;

OboeCallback::OboeCallback(int volume, void (*onErrorCallback)(OboeCallback*), std::ostream* recordingStream) : _volume(volume), onErrorCallback(onErrorCallback), _recordingStream(recordingStream) {
}

void OboeCallback::setActiveInstance(std::weak_ptr<MelonDSAndroid::MelonInstance> instance) {
    std::lock_guard<std::mutex> lock(instanceMutex);
    activeInstance = instance;
}

oboe::DataCallbackResult
OboeCallback::onAudioReady(oboe::AudioStream *stream, void *audioData, int32_t numFrames) {
    // try_lock, never lock: this runs on the real-time audio thread and must not wait for the
    // JNI thread. The lock is only ever held for a weak_ptr copy, so the worst case is a single
    // silent buffer while the active instance is being swapped.
    std::shared_ptr<MelonDSAndroid::MelonInstance> currentInstance;
    {
        std::unique_lock<std::mutex> instanceLock(instanceMutex, std::try_to_lock);
        if (instanceLock.owns_lock())
            currentInstance = activeInstance.lock();
    }

    if (!currentInstance)
    {
        memset(audioData, 0, numFrames * sizeof(u16) * 2);
        return oboe::DataCallbackResult::Continue;
    }

    int num_in = currentInstance->readAudioOutput((s16*) audioData, numFrames);

    if (num_in < 1 || MelonDSAndroid::shouldMuteAudioOutput())
    {
        memset(audioData, 0, numFrames * sizeof(s16) * 2);
        return oboe::DataCallbackResult::Continue;
    }

    if (_volume < 256)
    {
        s16* samples = (s16*) audioData;
        for (int i = 0; i < num_in * 2; i++)
            samples[i] = ((s32) samples[i] * _volume) >> 8;
    }

    if (num_in < numFrames)
    {
        int last = num_in - 1;

        for (int i = num_in; i < numFrames; i++)
            ((u32*)audioData)[i] = ((u32*)audioData)[last];
    }

    if (_recordingStream) [[unlikely]]
        _recordingStream->write((char*) audioData, numFrames * sizeof(s16) * 2);

    return oboe::DataCallbackResult::Continue;
}

void OboeCallback::onErrorAfterClose(oboe::AudioStream* stream, oboe::Result result)
{
    if (result == oboe::Result::ErrorDisconnected && onErrorCallback != nullptr) {
        onErrorCallback(this);
    }
}
