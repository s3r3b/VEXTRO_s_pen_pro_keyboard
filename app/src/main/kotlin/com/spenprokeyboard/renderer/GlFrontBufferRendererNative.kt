package com.spenprokeyboard.renderer

import android.view.Surface
import android.util.Log

/**
 * Kotlin wrapper for the native GlFrontBufferRenderer.
 * Holds a jlong handle to the C++ object — lifecycle is managed explicitly.
 *
 * Usage:
 *   val renderer = GlFrontBufferRendererNative(surface)
 *   renderer.initialize()
 *   renderer.drawPoint(x, y, pressure)
 *   renderer.flush()
 *   renderer.destroy() // Must call on cleanup
 */
class GlFrontBufferRendererNative(surface: Surface) {

    // If the native library failed to load, nativeCreate would throw
    // UnsatisfiedLinkError (an Error, not Exception) and kill the IME.
    private var nativeHandle: Long = if (nativeAvailable) {
        try { nativeCreate(surface) } catch (t: Throwable) {
            Log.e(TAG, "nativeCreate failed", t); 0L
        }
    } else 0L

    /** Initialize EGL context and GLSL shaders. Call once before drawing. */
    fun initialize(): Boolean {
        if (nativeHandle == 0L) {
            Log.e(TAG, "Cannot initialize: native handle is null.")
            return false
        }
        return nativeInitialize(nativeHandle)
    }

    /**
     * Draw a stylus point onto the Front Buffer.
     * @param x         Normalized X [0.0, 1.0]
     * @param y         Normalized Y [0.0, 1.0]
     * @param pressure  Pen pressure [0.0, 1.0]
     * @param tiltX     Pen tilt X [degrees]
     * @param tiltY     Pen tilt Y [degrees]
     */
    fun drawPoint(x: Float, y: Float, pressure: Float, tiltX: Float = 0f, tiltY: Float = 0f) {
        if (nativeHandle != 0L) {
            nativeDrawPoint(nativeHandle, x, y, pressure, tiltX, tiltY)
        }
    }

    /** Record raw MotionEvent for AI-based motion prediction. */
    fun recordEvent(event: android.view.MotionEvent) {
        if (nativeHandle != 0L) {
            nativeRecordEvent(nativeHandle, event)
        }
    }

    /** Handle stylus hover events. */
    fun hover(x: Float, y: Float) {
        if (nativeHandle != 0L) {
            nativeHover(nativeHandle, x, y)
        }
    }

    /** Flush pending draw commands to display (non-blocking). */
    fun flush() {
        if (nativeHandle != 0L) {
            nativeFlush(nativeHandle)
        }
    }

    /** Clear the canvas to white. */
    fun clear() {
        if (nativeHandle != 0L) {
            nativeClear(nativeHandle)
        }
    }

    /** Handle surface size changes. */
    fun resize(width: Int, height: Int) {
        if (nativeHandle != 0L) {
            nativeResize(nativeHandle, width, height)
        }
    }

    /** Process point for gesture detection. */
    fun processGesture(x: Float, y: Float, pressure: Float, time: Long, action: Int): Int {
        return if (nativeHandle != 0L) {
            nativeProcessGesture(nativeHandle, x, y, pressure, time, action)
        } else 0
    }

    /** Release all native resources. Must be called before abandoning this object. */
    fun destroy() {
        if (nativeHandle != 0L) {
            nativeDestroy(nativeHandle)
            nativeHandle = 0L
        }
    }

    // ── JNI Declarations ─────────────────────────────────────────────────────
    private external fun nativeCreate(surface: Surface): Long
    private external fun nativeInitialize(handle: Long): Boolean
    private external fun nativeDrawPoint(handle: Long, x: Float, y: Float, pressure: Float, tiltX: Float, tiltY: Float)
    private external fun nativeRecordEvent(handle: Long, event: android.view.MotionEvent)
    private external fun nativeHover(handle: Long, x: Float, y: Float)
    private external fun nativeFlush(handle: Long)
    private external fun nativeClear(handle: Long)
    private external fun nativeResize(handle: Long, width: Int, height: Int)
    private external fun nativeProcessGesture(handle: Long, x: Float, y: Float, pressure: Float, time: Long, action: Int): Int
    private external fun nativeDestroy(handle: Long)

    companion object {
        private const val TAG = "GlFrontBufferRendererNative"

        // Load the native shared library once; failure must not crash the IME.
        val nativeAvailable: Boolean = try {
            System.loadLibrary("spenprokeyboard")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to load native library", t)
            false
        }

        // Gesture constants matching C++ GestureType
        const val GESTURE_NONE = 0
        const val GESTURE_FLICK_LEFT = 1
        const val GESTURE_FLICK_RIGHT = 2
        const val GESTURE_FLICK_UP = 3
        const val GESTURE_FLICK_DOWN = 4
        const val GESTURE_SCRATCH_OUT = 5
    }
}
