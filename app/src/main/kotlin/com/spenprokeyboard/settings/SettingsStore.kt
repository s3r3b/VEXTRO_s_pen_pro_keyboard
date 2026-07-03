package com.spenprokeyboard.settings

import android.content.Context
import android.content.SharedPreferences

object SettingsStore {
    const val PREFS_NAME = "spen_settings"

    const val KEY_STRICT_STYLUS_ONLY = "strict_stylus_only"
    const val KEY_HOVER_ENABLED = "hover_enabled"
    const val KEY_HOVER_CURSOR_MODE = "hover_cursor_mode"
    const val KEY_HOVER_DOT_SIZE_DP = "hover_dot_size_dp"
    const val KEY_AI_ENABLED = "ai_enabled"
    const val KEY_LANGUAGE = "language"
    const val KEY_FLOATING_WIDTH_PX = "floating_width_px"
    const val KEY_FLOATING_HEIGHT_PX = "floating_height_px"
    const val KEY_LOCK_ON_START = "lock_on_start"

    const val HOVER_CURSOR_SYSTEM = "system"
    const val HOVER_CURSOR_CUSTOM_DOT = "custom_dot"

    const val DEFAULT_STRICT_STYLUS_ONLY = true
    const val DEFAULT_HOVER_ENABLED = true
    const val DEFAULT_HOVER_CURSOR_MODE = HOVER_CURSOR_SYSTEM
    const val DEFAULT_HOVER_DOT_SIZE_DP = 18
    const val DEFAULT_AI_ENABLED = true
    const val DEFAULT_LANGUAGE = "pl-PL"
    const val DEFAULT_FLOATING_WIDTH_PX = 1000
    const val DEFAULT_FLOATING_HEIGHT_PX = 800
    const val DEFAULT_LOCK_ON_START = false

    fun prefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
