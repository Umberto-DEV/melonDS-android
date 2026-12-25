// Exercise allocation at the Android output rate, including resets and final teardown.
// This target uses the same ASan runtime as the host core. Allow a small framework delta.
#include <NDS.h>
#include <SPU.h>
#include <cstdio>
#include <memory>
#include <sanitizer/allocator_interface.h>

using namespace melonDS;

static void exercise()
{
    NDSArgs args{};
    args.JIT = std::nullopt;
    auto nds = std::make_unique<NDS>(std::move(args), nullptr);
    nds->Reset();
    nds->SPU.SetOutputSampleRate(48000);
    nds->SPU.InitOutput();
}

int main()
{
    for (int i = 0; i < 4; ++i) exercise();
    const auto begin = __sanitizer_get_current_allocated_bytes();
    for (int i = 0; i < 24; ++i) exercise();
    const auto end = __sanitizer_get_current_allocated_bytes();
    printf("24 sessions 48 kHz: start=%zu end=%zu delta=%lld\n",
           begin, end, static_cast<long long>(end) - static_cast<long long>(begin));
    return end > begin + 4096 ? 1 : 0;
}
