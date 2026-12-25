#pragma once

#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <string_view>

namespace FrameSync {
    inline bool supportsServerWait(EGLDisplay display)
    {
        const char* raw = eglQueryString(display, EGL_EXTENSIONS);
        if (!raw) return false;
        std::string_view remaining(raw);
        while (!remaining.empty()) {
            auto end = remaining.find(' ');
            if (remaining.substr(0, end) == "EGL_KHR_wait_sync") return true;
            if (end == std::string_view::npos) break;
            remaining.remove_prefix(end + 1);
        }
        return false;
    }

    // Both contexts must flush their own fences. A flush here cannot submit
    // the other context's command stream.
    inline bool wait(EGLDisplay display, EGLSyncKHR fence)
    {
        if (display == EGL_NO_DISPLAY || fence == EGL_NO_SYNC_KHR) return false;
        thread_local EGLDisplay lastDisplay = EGL_NO_DISPLAY;
        thread_local bool serverWait = false;
        if (lastDisplay != display) {
            lastDisplay = display;
            serverWait = supportsServerWait(display);
        }
        if (serverWait && eglWaitSyncKHR(display, fence, 0) == EGL_TRUE)
            return true;

        // Bound each CPU wait to one nominal 60 Hz interval. A timeout is
        // never permission to access the texture.
        constexpr EGLTimeKHR timeoutNs = 16666667;
        return eglClientWaitSyncKHR(display, fence, 0, timeoutNs) == EGL_CONDITION_SATISFIED_KHR;
    }
}
