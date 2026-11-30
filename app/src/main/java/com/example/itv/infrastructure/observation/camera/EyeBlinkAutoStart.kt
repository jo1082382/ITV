package com.example.itv.infrastructure.observation.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

object EyeBlinkAutoStart {
    /** 켜져 있고 카메라 권한이 있으면 서비스를 시작한다. 앱이 화면에 보일 때만 호출할 것. */
    fun sync(c: Context) {
        if (!EyeBlinkSettings.enabled(c)) return
        val camOk = ContextCompat.checkSelfPermission(c, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        if (!camOk || EyeBlinkState.running) return
        try {
            ContextCompat.startForegroundService(c, Intent(c, EyeBlinkService::class.java))
        } catch (_: Exception) {
        }
    }

    fun stop(c: Context) {
        c.stopService(Intent(c, EyeBlinkService::class.java))
    }
}