package com.spenprokeyboard

import android.app.Application
import android.util.Log

/**
 * Application class — minimal setup, NDK library loaded here once at process start.
 */
class SPenApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        loadNativeLibrary()
    }

    private fun loadNativeLibrary() {
        try {
            System.loadLibrary("spenprokeyboard")
            Log.i(TAG, "Native library loaded successfully.")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load native library: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "SPenApplication"
    }
}
