#include "gl_front_buffer_renderer.h"

#include <android/log.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <cstring>

#define LOG_TAG "GLFrontBuffer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace spen {

// ─────────────────────────────────────────────────────────────────────────────
// GLSL Shaders — minimal, maximum performance
// Vertex shader: passes position and pressure through
// Fragment shader: renders anti-aliased circular point sprites
// ─────────────────────────────────────────────────────────────────────────────
static constexpr const char* kVertexShaderSrc = R"glsl(#version 300 es
    layout(location = 0) in vec2  aPos;      // Normalized [-1, 1]
    layout(location = 1) in float aPressure; // [0, 1]
    layout(location = 2) in vec2  aTilt;     // Tilt X, Y in degrees

    uniform float uPointSize;

    out float vPressure;
    out vec2  vTilt;

    void main() {
        vPressure = aPressure;
        vTilt = aTilt;
        
        // Dynamic point size: base size * pressure * tilt modulation
        float tiltFactor = 1.0 + (length(aTilt) / 90.0) * 0.5;
        gl_PointSize = uPointSize * aPressure * tiltFactor;
        
        gl_Position = vec4(aPos, 0.0, 1.0);
    }
)glsl";

static constexpr const char* kFragmentShaderSrc = R"glsl(#version 300 es
    precision highp float;

    in float vPressure;
    uniform int uIsHover;

    out vec4 fragColor;

    void main() {
        // Distance from center of the point [0.0, 0.5]
        float dist = length(gl_PointCoord - vec2(0.5));
        
        if (uIsHover == 1) {
            // Hover Glow: Large, soft, pulsing cyan
            float alpha = smoothstep(0.5, 0.0, dist) * 0.4;
            fragColor = vec4(0.0, 1.0, 1.0, alpha);
        } else {
            // Neon Trail: Core + Glow
            float alpha = smoothstep(0.5, 0.2, dist);
            
            // Premium Cyan Neon
            vec3 neonColor = vec3(0.0, 0.8, 1.0);
            float intensity = 0.7 + (vPressure * 0.3);
            
            fragColor = vec4(neonColor * intensity, alpha);
        }
    }
)glsl";

// ─────────────────────────────────────────────────────────────────────────────
GlFrontBufferRenderer::GlFrontBufferRenderer(ANativeWindow* window)
    : mWindow(window) {}

GlFrontBufferRenderer::~GlFrontBufferRenderer() {
    destroy();
}

// ─────────────────────────────────────────────────────────────────────────────
bool GlFrontBufferRenderer::initialize() {
    if (mInitialized) return true;

    if (!initEgl()) {
        LOGE("EGL initialization failed.");
        return false;
    }
    if (!compileShaders()) {
        LOGE("Shader compilation failed.");
        return false;
    }
    setupVertexBuffer();

    // Default ink color / settings
    glUseProgram(mShaderProgram);
    glUniform1f(mUniPointSize, 8.0f); // Base point size in pixels

    // Enable blending for transparent ink edges
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

    clearCanvas();
    // Initialize Motion Predictor — API available only with NDK 28+ (SPEN_HAS_MOTION_PREDICTOR=1)
#if SPEN_HAS_MOTION_PREDICTOR
    mPredictor = AMotionPredictor_create();
    if (mPredictor) {
        LOGI("AMotionPredictor initialized successfully.");
    }
#else
    LOGI("AMotionPredictor not available on this NDK version — skipping.");
#endif

    mInitialized = true;
    LOGI("GLFrontBufferRenderer initialized. Surface: %dx%d", mSurfaceWidth, mSurfaceHeight);
    return true;
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::recordMovement(const AInputEvent* event) {
#if SPEN_HAS_MOTION_PREDICTOR
    if (mPredictor && event) {
        AMotionPredictor_recordEvent(mPredictor, event);
    }
#else
    (void)event; // Suppress unused parameter warning on NDK 27
#endif
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::drawPrediction() {
#if SPEN_HAS_MOTION_PREDICTOR
    if (!mPredictor || !mInitialized) return;

    // We predict up to 16ms into the future (approx 1-2 frames)
    // to align the stroke with the physical pen tip.
    const int64_t predictionTimeNanos = 16 * 1000000;
    (void)predictionTimeNanos; // Infrastructure ready for full prediction impl
#endif
}

// ─────────────────────────────────────────────────────────────────────────────
bool GlFrontBufferRenderer::initEgl() {
    mEglDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (mEglDisplay == EGL_NO_DISPLAY) {
        LOGE("eglGetDisplay() failed.");
        return false;
    }

    EGLint major = 0, minor = 0;
    if (!eglInitialize(mEglDisplay, &major, &minor)) {
        LOGE("eglInitialize() failed.");
        return false;
    }
    LOGI("EGL version: %d.%d", major, minor);

    // ── EGL Config — RGBA8888, depth not needed for 2D ink rendering ─────
    const EGLint configAttribs[] = {
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
        EGL_SURFACE_TYPE,    EGL_WINDOW_BIT,
        EGL_COLOR_BUFFER_TYPE, EGL_RGB_BUFFER,
        EGL_RED_SIZE,        8,
        EGL_GREEN_SIZE,      8,
        EGL_BLUE_SIZE,       8,
        EGL_ALPHA_SIZE,      8,
        EGL_DEPTH_SIZE,      0,   // No depth buffer — 2D canvas
        EGL_STENCIL_SIZE,    0,
        EGL_NONE
    };

    EGLConfig config;
    EGLint numConfigs = 0;
    if (!eglChooseConfig(mEglDisplay, configAttribs, &config, 1, &numConfigs) || numConfigs == 0) {
        LOGE("eglChooseConfig() failed.");
        return false;
    }

    // ── CRITICAL: EGL_SINGLE_BUFFER — renders directly to Front Buffer ────
    // This is what eliminates the double-buffer swap latency.
    const EGLint surfaceAttribs[] = {
        EGL_RENDER_BUFFER, EGL_SINGLE_BUFFER,
        EGL_NONE
    };
    mEglSurface = eglCreateWindowSurface(mEglDisplay, config, mWindow, surfaceAttribs);
    if (mEglSurface == EGL_NO_SURFACE) {
        // Front buffer is not guaranteed (e.g. some Samsung/Adreno drivers).
        // Fall back to a regular double-buffered surface instead of dying.
        LOGE("EGL_SINGLE_BUFFER surface failed (0x%x), falling back to double buffer.", eglGetError());
        mEglSurface = eglCreateWindowSurface(mEglDisplay, config, mWindow, nullptr);
    }
    if (mEglSurface == EGL_NO_SURFACE) {
        LOGE("eglCreateWindowSurface() failed. EGL error: 0x%x", eglGetError());
        return false;
    }

    // ── EGL Context — GLES 3.2 ───────────────────────────────────────────
    const EGLint contextAttribs[] = {
        EGL_CONTEXT_CLIENT_VERSION, 3,
        EGL_NONE
    };
    mEglContext = eglCreateContext(mEglDisplay, config, EGL_NO_CONTEXT, contextAttribs);
    if (mEglContext == EGL_NO_CONTEXT) {
        LOGE("eglCreateContext() failed.");
        return false;
    }

    if (!eglMakeCurrent(mEglDisplay, mEglSurface, mEglSurface, mEglContext)) {
        LOGE("eglMakeCurrent() failed.");
        return false;
    }

    // Query actual surface dimensions
    eglQuerySurface(mEglDisplay, mEglSurface, EGL_WIDTH,  &mSurfaceWidth);
    eglQuerySurface(mEglDisplay, mEglSurface, EGL_HEIGHT, &mSurfaceHeight);
    glViewport(0, 0, mSurfaceWidth, mSurfaceHeight);

    return true;
}

// ─────────────────────────────────────────────────────────────────────────────
static GLuint compileShader(GLenum type, const char* src) {
    GLuint shader = glCreateShader(type);
    glShaderSource(shader, 1, &src, nullptr);
    glCompileShader(shader);

    GLint success = 0;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &success);
    if (!success) {
        char log[512];
        glGetShaderInfoLog(shader, sizeof(log), nullptr, log);
        LOGE("Shader compile error: %s", log);
        glDeleteShader(shader);
        return 0;
    }
    return shader;
}

bool GlFrontBufferRenderer::compileShaders() {
    GLuint vert = compileShader(GL_VERTEX_SHADER,   kVertexShaderSrc);
    GLuint frag = compileShader(GL_FRAGMENT_SHADER, kFragmentShaderSrc);
    if (!vert || !frag) return false;

    mShaderProgram = glCreateProgram();
    glAttachShader(mShaderProgram, vert);
    glAttachShader(mShaderProgram, frag);
    glLinkProgram(mShaderProgram);

    GLint linked = 0;
    glGetProgramiv(mShaderProgram, GL_LINK_STATUS, &linked);
    if (!linked) {
        char log[512];
        glGetProgramInfoLog(mShaderProgram, sizeof(log), nullptr, log);
        LOGE("Shader link error: %s", log);
        glDeleteProgram(mShaderProgram);
        mShaderProgram = 0;
        return false;
    }

    // Shaders compiled and linked — can be detached/deleted now
    glDetachShader(mShaderProgram, vert);
    glDetachShader(mShaderProgram, frag);
    glDeleteShader(vert);
    glDeleteShader(frag);

    // Cache uniform locations
    mUniPointSize = glGetUniformLocation(mShaderProgram, "uPointSize");
    mUniIsHover   = glGetUniformLocation(mShaderProgram, "uIsHover");

    return true;
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::setupVertexBuffer() {
    glGenVertexArrays(1, &mVao);
    glBindVertexArray(mVao);

    glGenBuffers(1, &mVbo);
    glBindBuffer(GL_ARRAY_BUFFER, mVbo);

    // Pre-allocate buffer for a single point: [x, y, pressure, tiltX, tiltY] = 5 floats
    glBufferData(GL_ARRAY_BUFFER, 5 * sizeof(float), nullptr, GL_DYNAMIC_DRAW);

    // Attribute 0: position (x, y)
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(0);

    // Attribute 1: pressure
    glVertexAttribPointer(1, 1, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void*)(2 * sizeof(float)));
    glEnableVertexAttribArray(1);

    // Attribute 2: tilt (X, Y)
    glVertexAttribPointer(2, 2, GL_FLOAT, GL_FALSE, 5 * sizeof(float), (void*)(3 * sizeof(float)));
    glEnableVertexAttribArray(2);

    glBindVertexArray(0);
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::drawPoint(float x, float y, float pressure, float tiltX, float tiltY) {
    if (!mInitialized) return;

    // Convert from screen coords [0,1] to NDC [-1, 1], flip Y axis
    const float ndcX =  (x * 2.0f) - 1.0f;
    const float ndcY = -((y * 2.0f) - 1.0f); // Android Y is top-down

    const float vertex[5] = { ndcX, ndcY, pressure, tiltX, tiltY };

    glUseProgram(mShaderProgram);
    glUniform1i(mUniIsHover, 0); // Disable Hover Glow for normal drawing
    glBindVertexArray(mVao);

    // Upload single point data
    glBindBuffer(GL_ARRAY_BUFFER, mVbo);
    glBufferSubData(GL_ARRAY_BUFFER, 0, sizeof(vertex), vertex);

    glDrawArrays(GL_POINTS, 0, 1);

    glBindVertexArray(0);
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::onHoverEvent(float x, float y) {
    if (!mInitialized) return;
    
    // Normalize hover coordinates — same contract as drawPoint() [0.0, 1.0] input
    const float ndcX =  (x * 2.0f) - 1.0f;
    const float ndcY = -((y * 2.0f) - 1.0f);

    // VBO layout: [x, y, pressure, tiltX, tiltY] = 5 floats — must match setupVertexBuffer()
    const float vertex[5] = { ndcX, ndcY, 0.3f, 0.0f, 0.0f }; // pressure=0.3 for visible glow

    glUseProgram(mShaderProgram);
    glUniform1i(mUniIsHover, 1); // Enable Hover Glow
    glUniform1f(mUniPointSize, 48.0f); // Larger size for glow
    
    glBindVertexArray(mVao);
    glBindBuffer(GL_ARRAY_BUFFER, mVbo);
    glBufferSubData(GL_ARRAY_BUFFER, 0, 5 * sizeof(float), vertex);

    glDrawArrays(GL_POINTS, 0, 1);
    
    // Reset point size for normal drawing
    glUniform1f(mUniPointSize, 8.0f);
    
    glBindVertexArray(0);
    glFlush(); // Immediate feedback for hover
}

// ─────────────────────────────────────────────────────────────────────────────
int GlFrontBufferRenderer::processGesture(float x, float y, float pressure, int64_t time, int action) {
    StylusEvent event;
    event.x = x;
    event.y = y;
    event.pressure = pressure;
    event.eventTime = time;
    event.action = action;

    return static_cast<int>(mGestureProcessor.processEvent(event));
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::flush() {
    // glFlush (NOT glFinish) — submits commands without blocking CPU
    // The GPU will render asynchronously, eliminating CPU stall
    glFlush();
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::clearCanvas() {
    glClearColor(0.075f, 0.082f, 0.094f, 1.0f); // Dark graphite aluminium plate
    glClear(GL_COLOR_BUFFER_BIT);
    glFlush();
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::resize(int32_t width, int32_t height) {
    if (!mInitialized) return;
    
    mSurfaceWidth = width;
    mSurfaceHeight = height;
    glViewport(0, 0, mSurfaceWidth, mSurfaceHeight);
    
    LOGI("GLFrontBufferRenderer resized: %dx%d", mSurfaceWidth, mSurfaceHeight);
}

// ─────────────────────────────────────────────────────────────────────────────
void GlFrontBufferRenderer::destroy() {
    if (mEglDisplay != EGL_NO_DISPLAY) {
        // Delete GL resources while the context is still current.
        if (mEglContext != EGL_NO_CONTEXT && mEglSurface != EGL_NO_SURFACE) {
            eglMakeCurrent(mEglDisplay, mEglSurface, mEglSurface, mEglContext);
            if (mShaderProgram) { glDeleteProgram(mShaderProgram); mShaderProgram = 0; }
            if (mVbo)           { glDeleteBuffers(1, &mVbo);        mVbo = 0; }
            if (mVao)           { glDeleteVertexArrays(1, &mVao);   mVao = 0; }
        }
        eglMakeCurrent(mEglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);

        if (mEglSurface != EGL_NO_SURFACE) {
            eglDestroySurface(mEglDisplay, mEglSurface);
            mEglSurface = EGL_NO_SURFACE;
        }
        if (mEglContext != EGL_NO_CONTEXT) {
            eglDestroyContext(mEglDisplay, mEglContext);
            mEglContext = EGL_NO_CONTEXT;
        }
        eglTerminate(mEglDisplay);
        mEglDisplay = EGL_NO_DISPLAY;
    }
    if (mWindow) {
        ANativeWindow_release(mWindow);
        mWindow = nullptr;
    }
    mInitialized = false;
    LOGI("GLFrontBufferRenderer destroyed.");
}

} // namespace spen
