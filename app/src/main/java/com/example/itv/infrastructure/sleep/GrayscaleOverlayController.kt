package com.example.itv.infrastructure.sleep

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * Controls system-wide pure hardware monochrome/grayscale mode via
 * Android's Accessibility Display Daltonizer settings (SurfaceFlinger HWC matrix).
 *
 * This strips all color from every app, launcher, and video on screen.
 */
class GrayscaleOverlayController private constructor(private val context: Context) {
    private val resolver = context.contentResolver
    private val statePrefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    @Volatile private var isGrayscaleActive = false
    @Volatile private var isManualForced = false
    @Volatile private var isWarmFilter = false
    @Volatile private var enabledAtWallMs: Long = 0L

    /** Invoked on the calling thread when the user explicitly turns off grayscale/blue-light mode. */
    @Volatile var onManualDisabledListener: (() -> Unit)? = null

    /** Invoked when ambient room light (> 40 lux) automatically restores full color. */
    @Volatile var onAmbientAutoRecoveredListener: (() -> Unit)? = null

    init {
        restoreOwnershipStateIfProcessRestarted()
    }

    private fun restoreOwnershipStateIfProcessRestarted() {
        val owned = statePrefs.getBoolean(KEY_ITV_OWNED_ACTIVE, false)
        if (!owned) return
        val systemEnabled = try {
            Settings.Secure.getInt(resolver, SETTING_DALTONIZER_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }
        if (systemEnabled) {
            isGrayscaleActive = true
            isManualForced = statePrefs.getBoolean(KEY_MANUAL_FORCED, false)
            isWarmFilter = statePrefs.getBoolean(KEY_IS_WARM_FILTER, false)
            enabledAtWallMs = statePrefs.getLong(KEY_ENABLED_AT_WALL_MS, 0L)
        } else {
            clearPersistedOwnership()
        }
    }

    private fun persistOwnership(warm: Boolean, manual: Boolean, enabledAt: Long) {
        statePrefs.edit()
            .putBoolean(KEY_ITV_OWNED_ACTIVE, true)
            .putBoolean(KEY_IS_WARM_FILTER, warm)
            .putBoolean(KEY_MANUAL_FORCED, manual)
            .putLong(KEY_ENABLED_AT_WALL_MS, enabledAt)
            .apply()
    }

    private fun clearPersistedOwnership() {
        statePrefs.edit()
            .putBoolean(KEY_ITV_OWNED_ACTIVE, false)
            .putBoolean(KEY_IS_WARM_FILTER, false)
            .putBoolean(KEY_MANUAL_FORCED, false)
            .putLong(KEY_ENABLED_AT_WALL_MS, 0L)
            .apply()
    }

    fun isActive(): Boolean = isGrayscaleActive
    fun isManual(): Boolean = isManualForced

    /**
     * Enables hardware monochrome/grayscale mode across the entire device.
     * @param forceManual If true, stays in grayscale even if the room is bright,
     *                    and only releases when manually canceled.
     */
    fun enableGrayscale(
        forceManual: Boolean = false,
        snoozeNote: String? = null,
        onComplete: (() -> Unit)? = null,
    ): Boolean {
        isManualForced = forceManual

        if (!hasPermission(context)) {
            Log.w("GrayscaleController", "WRITE_SECURE_SETTINGS not granted, redirecting to permission settings tab")
            com.example.itv.presentation.components.ItvToast.warning(context, "흑백 모드를 쓰려면 권한 설정이 필요해요. 권한 설정으로 이동할게요")
            openPermissionTab(context)
            return false
        }

        return try {
            // 0: Monochrome (흑백/그레이스케일)
            Settings.Secure.putInt(
                resolver,
                SETTING_DALTONIZER,
                0
            )
            Settings.Secure.putInt(
                resolver,
                SETTING_DALTONIZER_ENABLED,
                1
            )
            val nowWall = System.currentTimeMillis()
            isGrayscaleActive = true
            isWarmFilter = false
            enabledAtWallMs = nowWall
            persistOwnership(warm = false, manual = forceManual, enabledAt = nowWall)
            Log.d("GrayscaleController", "Grayscale enabled successfully (forceManual=$forceManual)")
            showNotification(isAmber = false, snoozeNote = snoozeNote)
            onComplete?.invoke()
            true
        } catch (e: SecurityException) {
            Log.e("GrayscaleController", "WRITE_SECURE_SETTINGS security exception", e)
            com.example.itv.presentation.components.ItvToast.warning(context, "흑백 모드를 쓰려면 권한 설정이 필요해요. 권한 설정으로 이동할게요")
            openPermissionTab(context)
            false
        }
    }

    /**
     * Enables hardware warm color (blue light reduction / amber simulation).
     * Uses deuteranomaly simulation or overlay matrix where available.
     */
    fun enableWarmFilter(
        snoozeNote: String? = null,
        forceManual: Boolean = true,
        onComplete: (() -> Unit)? = null,
    ): Boolean {
        isManualForced = forceManual

        if (!hasPermission(context)) {
            Log.w("GrayscaleController", "WRITE_SECURE_SETTINGS not granted, redirecting to permission settings tab")
            com.example.itv.presentation.components.ItvToast.warning(context, "화면 색상 모드를 쓰려면 권한 설정이 필요해요")
            openPermissionTab(context)
            return false
        }

        return try {
            // 11: Deuteranomaly (녹색약/황색조 보정 - 블루라이트 성분을 대폭 억제하는 따뜻한 색감)
            Settings.Secure.putInt(
                resolver,
                SETTING_DALTONIZER,
                11
            )
            Settings.Secure.putInt(
                resolver,
                SETTING_DALTONIZER_ENABLED,
                1
            )
            val nowWall = System.currentTimeMillis()
            isGrayscaleActive = true
            isWarmFilter = true
            enabledAtWallMs = nowWall
            persistOwnership(warm = true, manual = forceManual, enabledAt = nowWall)
            Log.d("GrayscaleController", "Warm blue-light filter enabled successfully (forceManual=$forceManual)")
            showNotification(isAmber = true, snoozeNote = snoozeNote)
            onComplete?.invoke()
            true
        } catch (e: SecurityException) {
            Log.e("GrayscaleController", "WRITE_SECURE_SETTINGS security exception", e)
            false
        }
    }

    /**
     * Disables monochrome/grayscale mode and restores normal full color display.
     * @param manualByUser True when triggered explicitly by the user (notification action button
     *                     or system settings), false for ambient-light recovery or internal reset.
     */
    fun disableGrayscale(
        manualByUser: Boolean = false,
        onComplete: (() -> Unit)? = null,
    ): Boolean {
        val wasActive = isGrayscaleActive
        isManualForced = false
        isWarmFilter = false
        enabledAtWallMs = 0L
        clearPersistedOwnership()
        cancelNotification()
        return try {
            Settings.Secure.putInt(
                resolver,
                SETTING_DALTONIZER_ENABLED,
                0
            )
            isGrayscaleActive = false
            Log.d("GrayscaleController", "Grayscale disabled successfully, color restored (manualByUser=$manualByUser)")
            if (manualByUser && wasActive) {
                onManualDisabledListener?.invoke()
            }
            onComplete?.invoke()
            true
        } catch (e: SecurityException) {
            Log.e("GrayscaleController", "WRITE_SECURE_SETTINGS not granted", e)
            false
        }
    }

    /**
     * Automatically restores normal display color when the user wakes up after a completed
     * sleep cycle (>= 3h), ONLY if ITV itself turned on the bedtime screen filter (grayscale or
     * warm blue-light filter). Never modifies user-configured accessibility color settings.
     */
    fun autoRestoreAfterSleepIfOwned(): Boolean {
        if (!isGrayscaleActive) return false
        return disableGrayscale(manualByUser = false)
    }

    /**
     * Fallback morning cleanup when the app process restarted overnight and wall-clock screen-off
     * tracking was lost: if ITV enabled the screen filter >= 3h ago and it is now daytime (05:00..18:59),
     * automatically restore normal color on unlock. O(1) volatile check when inactive.
     */
    fun autoRestoreIfStaleMorning(
        nowWallMs: Long,
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
    ): Boolean {
        if (!isGrayscaleActive) return false
        val startedAt = enabledAtWallMs
        if (startedAt <= 0L) return false
        if (!shouldAutoRestoreStaleFilter(startedAt, nowWallMs, zone)) return false
        return disableGrayscale(manualByUser = false)
    }

    /**
     * Lightweight check for external disable (e.g., user turned off color correction in
     * Android Quick Settings / Accessibility settings instead of our notification button).
     * Only reads Settings.Secure when [isGrayscaleActive] is true.
     */
    fun syncSystemStateIfExternallyDisabled(): Boolean {
        if (!isGrayscaleActive) return false
        val enabled = try {
            Settings.Secure.getInt(resolver, SETTING_DALTONIZER_ENABLED, 0)
        } catch (_: Exception) {
            return false
        }
        if (enabled == 0) {
            isGrayscaleActive = false
            isManualForced = false
            isWarmFilter = false
            enabledAtWallMs = 0L
            clearPersistedOwnership()
            cancelNotification()
            Log.d("GrayscaleController", "Detected external system disable of screen filter")
            onManualDisabledListener?.invoke()
            return true
        }
        return false
    }

    fun notifyAmbientRecovered() {
        onAmbientAutoRecoveredListener?.invoke()
    }

    /**
     * Restores color (alias for disableGrayscale).
     */
    fun restoreColor(onComplete: (() -> Unit)? = null) {
        disableGrayscale(manualByUser = false, onComplete = onComplete)
    }

    private fun showNotification(isAmber: Boolean, snoozeNote: String? = null) {
        val nm = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = android.app.NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "수면 화면 모드 제어",
                android.app.NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "야간 흑백 / 블루라이트 차단 화면 모드 제어 알림입니다."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        val stopIntent = Intent(context, GrayscaleStopReceiver::class.java).apply {
            action = ACTION_STOP_GRAYSCALE
        }
        val stopPendingIntent = android.app.PendingIntent.getBroadcast(
            context,
            1,
            stopIntent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isAmber) "야간 블루라이트 차단 모드 켜짐" else "수면 흑백 모드 켜짐"
        val bodyText = snoozeNote ?: "아래 [원래 색상으로 복원] 버튼을 누르면 원래 색상으로 돌아갑니다."
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            android.app.Notification.Builder(context, NOTIFICATION_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }

        // Do NOT bind setContentIntent or setDeleteIntent to stopPendingIntent:
        // prevents accidental swipe-dismiss or stray tap from disabling bedtime screen protection.
        val notification = builder
            .setSmallIcon(com.example.itv.R.drawable.ic_coaching_notification)
            .setContentTitle(title)
            .setContentText(bodyText)
            .setOngoing(true)
            .addAction(
                android.app.Notification.Action.Builder(
                    null,
                    "원래 색상으로 복원",
                    stopPendingIntent
                ).build()
            )
            .build()

        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            try {
                nm.notify(NOTIFICATION_ID, notification)
            } catch (_: Exception) {}
        }
    }

    private fun cancelNotification() {
        val nm = context.getSystemService(android.app.NotificationManager::class.java) ?: return
        try {
            nm.cancel(NOTIFICATION_ID)
        } catch (_: Exception) {}
    }

    companion object {
        private const val PREF_NAME = "itv_screen_filter_state_v1"
        private const val KEY_ITV_OWNED_ACTIVE = "itv_owned_active"
        private const val KEY_IS_WARM_FILTER = "itv_owned_warm_filter"
        private const val KEY_MANUAL_FORCED = "itv_owned_manual_forced"
        private const val KEY_ENABLED_AT_WALL_MS = "itv_owned_enabled_at_ms"

        const val STALE_AUTO_RESTORE_ELAPSED_MS: Long = 3L * 60 * 60 * 1000L

        const val ACTION_STOP_GRAYSCALE = "com.example.itv.ACTION_STOP_GRAYSCALE"
        const val NOTIFICATION_CHANNEL_ID = "itv_screen_filter_channel"
        const val NOTIFICATION_ID = 7105

        const val SETTING_DALTONIZER = "accessibility_display_daltonizer"
        const val SETTING_DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"

        /**
         * Pure helper deciding whether an ITV-owned bedtime screen filter should auto-restore
         * on morning/daytime unlock after an overnight process restart (where screen-off timer
         * was lost): requires >= 3h elapsed AND current local hour in 05:00..18:59 (or >= 8h elapsed).
         */
        fun shouldAutoRestoreStaleFilter(
            enabledAtWallMs: Long,
            nowWallMs: Long,
            zone: java.time.ZoneId = java.time.ZoneId.systemDefault()
        ): Boolean {
            if (enabledAtWallMs <= 0L) return false
            val elapsedMs = nowWallMs - enabledAtWallMs
            if (elapsedMs < STALE_AUTO_RESTORE_ELAPSED_MS) return false
            if (elapsedMs >= 8L * 60 * 60 * 1000L) return true
            val hour = java.time.Instant.ofEpochMilli(nowWallMs).atZone(zone).hour
            return hour in 5..18
        }

        @Volatile
        private var instance: GrayscaleOverlayController? = null

        fun getInstance(context: Context): GrayscaleOverlayController {
            return instance ?: synchronized(this) {
                instance ?: GrayscaleOverlayController(context.applicationContext).also { instance = it }
            }
        }

        fun hasPermission(context: Context): Boolean {
            return context.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
        }

        fun openPermissionTab(context: Context) {
            try {
                val appIntent = Intent(context, com.example.itv.presentation.permissions.PermissionSettingsActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("initial_page", 1)
                    putExtra("permissions_only", true)
                }
                context.startActivity(appIntent)
            } catch (e: Exception) {
                Log.e("GrayscaleController", "Failed to open permission tab", e)
                openSystemSettings(context)
            }
        }

        fun openSystemSettings(context: Context) {
            // 1. Samsung One UI: 직접 '시인성 향상' (색상 조정/흑백) 페이지 열기
            val samsungIntent = Intent("com.samsung.accessibility.action.VISIBILITYENHANCEMENT").apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (context.packageManager.resolveActivity(samsungIntent, 0) != null) {
                try {
                    context.startActivity(samsungIntent)
                    return
                } catch (_: Exception) {}
            }

            // 2. 표준 안드로이드 접근성 설정
            try {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
                return
            } catch (_: Exception) {}

            // 3. 앱 자체 권한 설정 화면
            try {
                val appIntent = Intent(context, com.example.itv.presentation.permissions.PermissionSettingsActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    putExtra("initial_page", 1)
                }
                context.startActivity(appIntent)
            } catch (_: Exception) {}
        }

        fun openGrayscaleSettings(context: Context) {
            openSystemSettings(context)
        }
    }
}
