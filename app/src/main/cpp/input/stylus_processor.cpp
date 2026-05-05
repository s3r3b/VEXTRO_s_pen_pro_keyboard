#include "stylus_processor.h"

#include <android/input.h>
#include <android/log.h>
#include <cmath>

#define LOG_TAG "StylusProcessor"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

namespace spen {

// ─────────────────────────────────────────────────────────────────────────────
StylusProcessor::StylusProcessor(int32_t surfaceWidth, int32_t surfaceHeight)
    : mSurfaceWidth(surfaceWidth)
    , mSurfaceHeight(surfaceHeight) {}

// ─────────────────────────────────────────────────────────────────────────────
void StylusProcessor::setStylusCallback(StylusCallback callback) {
    mCallback = std::move(callback);
}

// ─────────────────────────────────────────────────────────────────────────────
void StylusProcessor::updateSurface(int32_t width, int32_t height) {
    mSurfaceWidth  = width;
    mSurfaceHeight = height;
    LOGI("Surface updated: %dx%d", width, height);
}

// ─────────────────────────────────────────────────────────────────────────────
bool StylusProcessor::processEvent(const AInputEvent* event) {
    if (!event) return false;

    // Only handle motion events (not key events)
    if (AInputEvent_getType(event) != AINPUT_EVENT_TYPE_MOTION) {
        return false;
    }

    // ── Palm Rejection — STRICT STYLUS FILTER ────────────────────────────
    if (!isStylusEvent(event)) {
        // Finger, eraser, or mouse — reject silently
        return false;
    }

    // ── Historical data processing ────────────────────────────────────────
    // AMotionEvent batches multiple samples per callback invocation.
    // We must process historical samples first for smooth, low-latency curves.
    const size_t historySize = AMotionEvent_getHistorySize(event);
    for (size_t h = 0; h < historySize; ++h) {
        if (mCallback) {
            // Extract historical sample at index h
            const float rawX = AMotionEvent_getHistoricalX(event, 0, h);
            const float rawY = AMotionEvent_getHistoricalY(event, 0, h);
            const float pres = AMotionEvent_getHistoricalPressure(event, 0, h);
            const int64_t ts = AMotionEvent_getHistoricalEventTime(event, h);

            StylusEvent se;
            se.x         = (mSurfaceWidth  > 0) ? (rawX / static_cast<float>(mSurfaceWidth))  : 0.0f;
            se.y         = (mSurfaceHeight > 0) ? (rawY / static_cast<float>(mSurfaceHeight)) : 0.0f;
            se.pressure  = std::clamp(pres, 0.0f, 1.0f);
            se.eventTime = ts;
            se.action    = AMotionEvent_getAction(event) & AMOTION_EVENT_ACTION_MASK;

            // Tilt data (available on Wacom EMR digitizers)
            se.tiltX = AMotionEvent_getAxisValue(event, AMOTION_EVENT_AXIS_TILT, 0);
            se.tiltY = 0.0f; // AXIS_ORIENTATION gives pen azimuth if needed

            LOGD("Historical[%zu]: x=%.3f y=%.3f p=%.3f", h, se.x, se.y, se.pressure);
            mCallback(se);
        }
    }

    // ── Current (latest) sample ───────────────────────────────────────────
    const StylusEvent current = extractEvent(event);
    LOGD("Current: x=%.3f y=%.3f p=%.3f action=%d",
         current.x, current.y, current.pressure, current.action);

    if (mCallback) {
        mCallback(current);
    }

    return true;
}

// ─────────────────────────────────────────────────────────────────────────────
bool StylusProcessor::isStylusEvent(const AInputEvent* event) const {
    // Check pointer 0 tool type — must be TOOL_TYPE_STYLUS (Wacom EMR)
    // TOOL_TYPE_ERASER is explicitly excluded (handle separately if needed)
    const int32_t toolType = AMotionEvent_getToolType(event, 0);
    return toolType == AMOTION_EVENT_TOOL_TYPE_STYLUS;
}

// ─────────────────────────────────────────────────────────────────────────────
StylusEvent StylusProcessor::extractEvent(const AInputEvent* event) const {
    StylusEvent se;

    const float rawX = AMotionEvent_getX(event, 0);
    const float rawY = AMotionEvent_getY(event, 0);

    // Normalize to [0.0, 1.0]
    se.x        = (mSurfaceWidth  > 0) ? (rawX / static_cast<float>(mSurfaceWidth))  : 0.0f;
    se.y        = (mSurfaceHeight > 0) ? (rawY / static_cast<float>(mSurfaceHeight)) : 0.0f;
    se.pressure = std::clamp(AMotionEvent_getPressure(event, 0), 0.0f, 1.0f);

    // Tilt: AXIS_TILT = inclination from vertical [0, PI/2]
    se.tiltX    = AMotionEvent_getAxisValue(event, AMOTION_EVENT_AXIS_TILT, 0);
    se.tiltY    = AMotionEvent_getAxisValue(event, AMOTION_EVENT_AXIS_ORIENTATION, 0);

    se.eventTime = AMotionEvent_getEventTime(event);
    se.action    = AMotionEvent_getAction(event) & AMOTION_EVENT_ACTION_MASK;

    return se;
}

} // namespace spen
