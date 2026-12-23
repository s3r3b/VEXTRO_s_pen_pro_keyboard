#include <jni.h>
#include <android/native_window_jni.h>
#include <android/log.h>

#include "../renderer/gl_front_buffer_renderer.h"
#include "../input/stylus_processor.h"

#define LOG_TAG "JNIBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ─────────────────────────────────────────────────────────────────────────────
// Native object registry — stored as jlong handles on Kotlin side
// ─────────────────────────────────────────────────────────────────────────────

extern "C" {

// ─────────────────────────────────────────────────────────────────────────────
// GLFrontBufferRenderer JNI bindings
// ─────────────────────────────────────────────────────────────────────────────

JNIEXPORT jlong JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeCreate(
    JNIEnv* env, jobject /* this */, jobject surface)
{
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (!window) {
        LOGE("ANativeWindow_fromSurface() returned null.");
        return 0L;
    }
    // Renderer takes ownership of this reference (acquired by
    // ANativeWindow_fromSurface) and releases it in destroy().
    // Releasing here was a use-after-free: initialize() used the freed window.
    auto* renderer = new spen::GlFrontBufferRenderer(window);
    LOGI("Native renderer created @ %p", renderer);
    return reinterpret_cast<jlong>(renderer);
}

JNIEXPORT jboolean JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeInitialize(
    JNIEnv* /* env */, jobject /* this */, jlong handle)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (!renderer) return JNI_FALSE;
    return renderer->initialize() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeRecordEvent(
    JNIEnv* env, jobject /* this */, jlong handle, jobject motionEvent)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (!renderer) return;

    // AMotionEvent_fromJava is available in NDK for passing raw events
    const AInputEvent* event = AMotionEvent_fromJava(env, motionEvent);
    if (event) renderer->recordMovement(event);
}

JNIEXPORT void JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeDrawPoint(
    JNIEnv* /* env */, jobject /* this */, jlong handle,
    jfloat x, jfloat y, jfloat pressure, jfloat tiltX, jfloat tiltY)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (renderer) renderer->drawPoint(x, y, pressure, tiltX, tiltY);
}

JNIEXPORT void JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeHover(
    JNIEnv* /* env */, jobject /* this */, jlong handle,
    jfloat x, jfloat y)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (renderer) renderer->onHoverEvent(x, y);
}

JNIEXPORT void JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeFlush(
    JNIEnv* /* env */, jobject /* this */, jlong handle)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (renderer) renderer->flush();
}

JNIEXPORT void JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeClear(
    JNIEnv* /* env */, jobject /* this */, jlong handle)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (renderer) renderer->clearCanvas();
}

JNIEXPORT jint JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeProcessGesture(
    JNIEnv* /* env */, jobject /* this */, jlong handle,
    jfloat x, jfloat y, jfloat pressure, jlong time, jint action)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (renderer) return renderer->processGesture(x, y, pressure, time, action);
    return 0;
}

JNIEXPORT void JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeResize(
    JNIEnv* /* env */, jobject /* this */, jlong handle, jint width, jint height)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (renderer) renderer->resize(width, height);
}

JNIEXPORT void JNICALL
Java_com_spenprokeyboard_renderer_GlFrontBufferRendererNative_nativeDestroy(
    JNIEnv* /* env */, jobject /* this */, jlong handle)
{
    auto* renderer = reinterpret_cast<spen::GlFrontBufferRenderer*>(handle);
    if (renderer) {
        renderer->destroy();
        delete renderer;
        LOGI("Native renderer destroyed.");
    }
}

} // extern "C"
