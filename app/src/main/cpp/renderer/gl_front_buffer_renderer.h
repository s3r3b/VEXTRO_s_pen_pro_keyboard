#pragma once

#include "../input/gesture_processor.h"
// AMotionPredictor API — available only in NDK 28+ (API 35+)
// Guard with __has_include for backward compatibility with NDK 27
#if __has_include(<android/motion_predictor.h>)
  #include <android/motion_predictor.h>
  #define SPEN_HAS_MOTION_PREDICTOR 1
#else
  // NDK < 28: stub type so the class compiles without the predictor
  struct AMotionPredictor;
  #define SPEN_HAS_MOTION_PREDICTOR 0
#endif
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <android/native_window.h>
#include <cstdint>
#include <vector>

namespace spen {

/**
 * GlFrontBufferRenderer
 *
 * Renders stylus strokes directly into the Front Buffer, bypassing V-Sync.
 * This eliminates the standard double/triple-buffering latency (~16ms per frame)
 * and achieves sub-millisecond visual response to stylus input.
 *
 * Architecture:
 * - EGL surface created with EGL_SINGLE_BUFFER attribute
 * - Each stroke segment is drawn and flushed immediately (glFlush, not glFinish)
 * - Uses GLES 3.2 for wide-line / point-sprite rendering of ink strokes
 */
class GlFrontBufferRenderer {
public:
    explicit GlFrontBufferRenderer(ANativeWindow* window);
    ~GlFrontBufferRenderer();

    // Non-copyable, non-movable — owns EGL context
    GlFrontBufferRenderer(const GlFrontBufferRenderer&) = delete;
    GlFrontBufferRenderer& operator=(const GlFrontBufferRenderer&) = delete;

    /**
     * Initialize EGL context and compile GLSL shaders.
     * Must be called on the rendering thread before drawStroke().
     * @return true on success.
     */
    bool initialize();

    /**
     * Draw a single stylus point onto the Front Buffer.
     * Called directly from the input thread on ACTION_MOVE events.
     *
     * @param x         Normalized X coordinate [0.0, 1.0]
     * @param y         Normalized Y coordinate [0.0, 1.0]
     * @param pressure  Pen pressure [0.0, 1.0] from MotionEvent.getPressure()
     * @param tiltX     Pen tilt X angle
     * @param tiltY     Pen tilt Y angle
     */
    void drawPoint(float x, float y, float pressure, float tiltX = 0.0f, float tiltY = 0.0f);

    /**
     * Handle stylus hover events (ACTION_HOVER_ENTER, ACTION_HOVER_MOVE).
     */
    void onHoverEvent(float x, float y);

    /** Record movement for motion prediction (Android 16+). */
    void recordMovement(const AInputEvent* event);

    /** Draw predicted points to minimize visual latency. */
    void drawPrediction();

    /**
     * Feed point to gesture processor and return detected gesture.
     */
    int processGesture(float x, float y, float pressure, int64_t time, int action);

    /**
     * Flush a completed stroke segment to the display immediately.
     * Uses glFlush (NOT glFinish) to avoid stalling the pipeline.
     */
    void flush();

    /**
     * Clear the entire canvas (called on new stroke / page clear).
     */
    void clearCanvas();

    /**
     * Handle surface size changes.
     */
    void resize(int32_t width, int32_t height);

    /**
     * Release all EGL resources. Safe to call from any thread.
     */
    void destroy();

    [[nodiscard]] bool isInitialized() const { return mInitialized; }

private:
    bool initEgl();
    bool compileShaders();
    void setupVertexBuffer();

    // ── EGL State ─────────────────────────────────────────────────────────
    ANativeWindow*  mWindow       { nullptr };
    EGLDisplay      mEglDisplay   { EGL_NO_DISPLAY };
    EGLSurface      mEglSurface   { EGL_NO_SURFACE };
    EGLContext      mEglContext    { EGL_NO_CONTEXT };

    // ── GLES State ────────────────────────────────────────────────────────
    GLuint          mShaderProgram { 0 };
    GLuint          mVao           { 0 };
    GLuint          mVbo           { 0 };

    // ── Uniform locations ─────────────────────────────────────────────────
    GLint           mUniPointSize  { -1 };
    GLint           mUniIsHover    { -1 };

    bool            mInitialized   { false };

    AMotionPredictor* mPredictor   { nullptr };
    GestureProcessor mGestureProcessor;
    // All ink points of the current word: [x,y,pressure,tiltX,tiltY] * N.
    // Redrawn every frame: presenting an uncleared double buffer showed
    // uninitialized memory as TV static.
    std::vector<float> mInkPoints;
    int32_t         mSurfaceWidth  { 0 };
    int32_t         mSurfaceHeight { 0 };
};

} // namespace spen
