#pragma once

#include "stylus_processor.h"
#include <vector>
#include <chrono>

namespace spen {

enum class GestureType {
    NONE,
    FLICK_LEFT,
    FLICK_RIGHT,
    FLICK_UP,
    FLICK_DOWN,
    SCRATCH_OUT
};

/**
 * GestureProcessor
 *
 * Analyzes StylusEvent streams to detect high-speed gestures (flicks).
 * Operates on normalized coordinates.
 */
class GestureProcessor {
public:
    GestureProcessor();

    /**
     * Feed a stylus event into the gesture analyzer.
     * Returns GestureType if a gesture is completed on ACTION_UP.
     */
    GestureType processEvent(const StylusEvent& event);

    void reset();

private:
    GestureType detectFlick();

    std::vector<StylusEvent> mCurrentStroke;
    static constexpr float MIN_FLICK_VELOCITY = 2.0f; // Normalized units per second
    static constexpr float MIN_FLICK_DISTANCE = 0.1f; // 10% of screen
};

} // namespace spen
