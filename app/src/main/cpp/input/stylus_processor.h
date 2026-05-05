#pragma once

#include <android/input.h>
#include <cstdint>
#include <functional>

namespace spen {

/**
 * StylusEvent — normalized stylus data extracted from AMotionEvent.
 * All coordinates are normalized to [0.0, 1.0] relative to surface dimensions.
 */
struct StylusEvent {
    float x        { 0.0f }; // Normalized X position
    float y        { 0.0f }; // Normalized Y position
    float pressure { 0.0f }; // Pen pressure [0.0, 1.0]
    float tiltX    { 0.0f }; // Tilt along X axis (degrees, if available)
    float tiltY    { 0.0f }; // Tilt along Y axis (degrees, if available)
    int64_t eventTime { 0 }; // Event timestamp in nanoseconds
    int32_t action    { 0 }; // AMOTION_EVENT_ACTION_*
};

/**
 * StylusProcessor
 *
 * Filters raw AMotionEvent streams to extract ONLY stylus (S Pen) events,
 * rejecting all finger/palm touches (TOOL_TYPE_FINGER, TOOL_TYPE_ERASER).
 *
 * This is the Palm Rejection layer at the native level.
 * Events are dispatched via a callback to avoid JNI overhead on the hot path.
 */
class StylusProcessor {
public:
    using StylusCallback = std::function<void(const StylusEvent&)>;

    explicit StylusProcessor(int32_t surfaceWidth, int32_t surfaceHeight);

    /**
     * Register callback invoked for each valid stylus event.
     * Called on the input thread — must be thread-safe.
     */
    void setStylusCallback(StylusCallback callback);

    /**
     * Process a raw AMotionEvent from the JNI layer.
     * Returns true if the event was consumed (was a valid stylus event).
     */
    bool processEvent(const AInputEvent* event);

    /**
     * Update surface dimensions on rotation/resize.
     */
    void updateSurface(int32_t width, int32_t height);

private:
    /**
     * Validate that the event pointer is from a stylus tool.
     * Accepts TOOL_TYPE_STYLUS only. Rejects FINGER, ERASER, MOUSE.
     */
    [[nodiscard]] bool isStylusEvent(const AInputEvent* event) const;

    /**
     * Extract normalized StylusEvent from AMotionEvent pointer index 0.
     */
    [[nodiscard]] StylusEvent extractEvent(const AInputEvent* event) const;

    int32_t        mSurfaceWidth  { 0 };
    int32_t        mSurfaceHeight { 0 };
    StylusCallback mCallback;
};

} // namespace spen
