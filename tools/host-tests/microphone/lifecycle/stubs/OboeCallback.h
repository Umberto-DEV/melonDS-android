#pragma once
#include <oboe/Oboe.h>
#include "MelonDSAudio.h"
class OboeCallback : public oboe::AudioStreamCallback {
public:
    explicit OboeCallback(int, void (*callback)()) : legacy(callback) {}
    OboeCallback(int, void (*callback)(OboeCallback*)) : handler(callback) {}
    void disconnectForTest() { if (handler) handler(this); else legacy(); }
private:
    void (*legacy)() = nullptr;
    void (*handler)(OboeCallback*) = nullptr;
public:
    void setActiveInstance(std::weak_ptr<MelonDSAndroid::MelonInstance>) {}
    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void*, int32_t) override {
        return oboe::DataCallbackResult::Continue;
    }
};
