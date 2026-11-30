package com.example.itv.infrastructure.observation.camera

import android.content.Context

/** 눈 깜빡임 코칭 사용 여부 (기본: 꺼짐) */
object EyeBlinkSettings {
    private const val PREFS = "eye_blink_prefs"
    private const val KEY_ENABLED = "enabled"

    fun enabled(c: Context): Boolean =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(c: Context, value: Boolean) {
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, value).apply()
    }
}
