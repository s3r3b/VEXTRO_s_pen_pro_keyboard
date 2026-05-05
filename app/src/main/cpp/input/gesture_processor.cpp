#include "gesture_processor.h"
#include <cmath>
#include <algorithm>

namespace spen {

GestureProcessor::GestureProcessor() = default;

void GestureProcessor::reset() {
    mCurrentStroke.clear();
}

GestureType GestureProcessor::processEvent(const StylusEvent& event) {
    if (event.action == AMOTION_EVENT_ACTION_DOWN) {
        reset();
        mCurrentStroke.push_back(event);
        return GestureType::NONE;
    }

    if (event.action == AMOTION_EVENT_ACTION_MOVE) {
        mCurrentStroke.push_back(event);
        return GestureType::NONE;
    }

    if (event.action == AMOTION_EVENT_ACTION_UP) {
        mCurrentStroke.push_back(event);
        GestureType detected = detectFlick();
        reset();
        return detected;
    }

    return GestureType::NONE;
}

GestureType GestureProcessor::detectFlick() {
    if (mCurrentStroke.size() < 2) return GestureType::NONE;

    const auto& start = mCurrentStroke.front();
    const auto& end = mCurrentStroke.back();

    float dx = end.x - start.x;
    float dy = end.y - start.y;
    float distance = std::sqrt(dx * dx + dy * dy);
    
    // Time in seconds
    double duration = (end.eventTime - start.eventTime) / 1e9;
    if (duration <= 0) return GestureType::NONE;

    float velocity = distance / static_cast<float>(duration);

    if (velocity > MIN_FLICK_VELOCITY && distance > MIN_FLICK_DISTANCE) {
        if (std::abs(dx) > std::abs(dy)) {
            return (dx > 0) ? GestureType::FLICK_RIGHT : GestureType::FLICK_LEFT;
        } else {
            return (dy > 0) ? GestureType::FLICK_DOWN : GestureType::FLICK_UP;
        }
    }

    return GestureType::NONE;
}

} // namespace spen
