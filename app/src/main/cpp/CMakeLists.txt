cmake_minimum_required(VERSION 3.22.1)
project("spenprokeyboard" LANGUAGES CXX)

# ─────────────────────────────────────────────────────────────────────────────
# Compiler settings — C++20 with full optimization pipeline
# ─────────────────────────────────────────────────────────────────────────────
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

# ─────────────────────────────────────────────────────────────────────────────
# Source files
# ─────────────────────────────────────────────────────────────────────────────
add_library(
    spenprokeyboard   # Shared library loaded via System.loadLibrary()
    SHARED

    # JNI Bridge — Kotlin ↔ C++ interface
    jni/jni_bridge.cpp

    # Front Buffer Renderer — zero-latency canvas
    renderer/gl_front_buffer_renderer.cpp

    # Stylus data processor — raw Wacom EMR event pipeline
    input/stylus_processor.cpp

    # Gesture processor — flick, scratch-out and other gesture recognition
    input/gesture_processor.cpp
)

# ─────────────────────────────────────────────────────────────────────────────
# Include directories
# ─────────────────────────────────────────────────────────────────────────────
target_include_directories(spenprokeyboard PRIVATE
    ${CMAKE_SOURCE_DIR}/include
    ${CMAKE_SOURCE_DIR}/jni
    ${CMAKE_SOURCE_DIR}/renderer
    ${CMAKE_SOURCE_DIR}/input
)

# ─────────────────────────────────────────────────────────────────────────────
# Android system libraries
# ─────────────────────────────────────────────────────────────────────────────
find_library(log-lib     log)      # Android logging (Logcat)
find_library(gles3-lib   GLESv3)   # OpenGL ES 3.2
find_library(egl-lib     EGL)      # EGL surface management
find_library(android-lib android)  # ANativeWindow, AMotionEvent

target_link_libraries(spenprokeyboard
    ${log-lib}
    ${gles3-lib}
    ${egl-lib}
    ${android-lib}
)

# ─────────────────────────────────────────────────────────────────────────────
# Compile definitions
# ─────────────────────────────────────────────────────────────────────────────
target_compile_definitions(spenprokeyboard PRIVATE
    ANDROID_API=36
    TARGET_ARCH_ARM64=1
    ENABLE_FRONT_BUFFER=1
)
