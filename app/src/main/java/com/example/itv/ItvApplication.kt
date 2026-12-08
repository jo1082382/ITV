package com.example.itv

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.core.view.ViewCompat
import com.example.itv.composition.AuthComposition
import com.example.itv.infrastructure.cloud.CloudSyncRepository
import com.example.itv.infrastructure.cloud.DailyCloudBackupWorker
import com.example.itv.infrastructure.jev.JevObservationHub
import com.example.itv.infrastructure.observation.accessibility.WritingGuard
import com.example.itv.infrastructure.observation.accessibility.WritingGuardService
import com.google.firebase.auth.FirebaseAuth
import com.kakao.sdk.common.KakaoSdk
import com.navercorp.nid.NidOAuth
import java.util.Collections
import java.util.WeakHashMap

class ItvApplication : Application() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val foregroundActivities: MutableSet<Activity> =
        Collections.newSetFromMap(WeakHashMap())
    private var startedActivities = 0
    private var resumedActivities = 0
    private var activeDiagnosticsActivities = 0

    private fun isDiagnosticsActivity(activity: Activity): Boolean {
        val simpleName = activity.javaClass.simpleName
        return simpleName == "JevTestActivity" ||
            simpleName == "CoachingTestActivity" ||
            simpleName == "ReelsProbeActivity" ||
            simpleName == "YoutubeProbeActivity" ||
            simpleName == "PermissionSettingsActivity"
    }

    /**
     * Prompts attached Compose roots (`AndroidComposeView`) to drop their cached
     * `enabledServices` list once [WritingGuardService] enters dormant mode (`feedbackType = 0`).
     *
     * Uses only public Android/AndroidX APIs ([ViewCompat.getAccessibilityDelegate] +
     * [AccessibilityManager.AccessibilityStateChangeListener]) — zero reflection and leaves real
     * screen readers like TalkBack 100% intact because Compose immediately re-queries
     * `AccessibilityManager.getEnabledAccessibilityServiceList(FEEDBACK_ALL_MASK)`.
     */
    private var pendingAccessibilityRefreshRunnable: Runnable? = null

    private fun cancelPendingAccessibilityRefresh() {
        pendingAccessibilityRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingAccessibilityRefreshRunnable = null
    }

    private fun isOwnAccessibilityServiceActiveInSystem(am: AccessibilityManager?): Boolean {
        if (am == null || !am.isEnabled) return false
        val enabled = runCatching {
            am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        }.getOrNull().orEmpty()
        val ownPkg = packageName
        return enabled.any { info ->
            // On Android 12+ (e.g. Samsung OneUI), FEEDBACK_ALL_MASK may still return services
            // whose dynamic feedbackType was cleared to 0; check feedbackType != 0 explicitly so
            // we never treat an already-dormant service as active or re-trigger refresh loops.
            info.resolveInfo?.serviceInfo?.packageName == ownPkg &&
                info.feedbackType != 0
        }
    }

    private fun refreshComposeAccessibilityCache(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        val decorView = activity.window?.decorView ?: return false
        val am = activity.getSystemService(ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val ownStillActive = isOwnAccessibilityServiceActiveInSystem(am)
        if (!ownStillActive) {
            refreshAccessibilityDelegatesInTree(decorView, am?.isEnabled == true)
        }
        return ownStillActive
    }

    private fun refreshAccessibilityDelegatesInTree(view: View, isAccessibilityEnabled: Boolean) {
        val delegate = ViewCompat.getAccessibilityDelegate(view)
        if (delegate is AccessibilityManager.AccessibilityStateChangeListener) {
            delegate.onAccessibilityStateChanged(isAccessibilityEnabled)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                refreshAccessibilityDelegatesInTree(view.getChildAt(i), isAccessibilityEnabled)
            }
        }
    }

    private fun scheduleComposeAccessibilityCacheRefresh(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        cancelPendingAccessibilityRefresh()
        // If WritingGuardService is already dormant (feedbackType == 0), one refresh suffices.
        if (!refreshComposeAccessibilityCache(activity)) return

        val weakActivity = java.lang.ref.WeakReference(activity)
        val retryDelaysMs = longArrayOf(150L, 450L)
        var attempt = 0
        val retryRunnable = object : Runnable {
            override fun run() {
                if (pendingAccessibilityRefreshRunnable !== this) return
                val target = weakActivity.get()
                if (target == null || !WritingGuard.inAppForeground || target.isFinishing || target.isDestroyed) {
                    pendingAccessibilityRefreshRunnable = null
                    return
                }
                val stillActive = refreshComposeAccessibilityCache(target)
                if (!stillActive) {
                    pendingAccessibilityRefreshRunnable = null
                    return
                }
                attempt++
                if (attempt < retryDelaysMs.size) {
                    mainHandler.postDelayed(this, retryDelaysMs[attempt])
                } else {
                    pendingAccessibilityRefreshRunnable = null
                }
            }
        }
        pendingAccessibilityRefreshRunnable = retryRunnable
        mainHandler.postDelayed(retryRunnable, retryDelaysMs[0])
    }

    private fun refreshAllForegroundComposeAccessibilityCaches() {
        val snapshot = foregroundActivities.toList()
        val top = snapshot.lastOrNull { !it.isFinishing && !it.isDestroyed } ?: return
        for (activity in snapshot) {
            if (activity !== top) {
                refreshComposeAccessibilityCache(activity)
            }
        }
        scheduleComposeAccessibilityCacheRefresh(top)
    }

    private fun enterOwnAppForegroundIfFullScreen(activity: Activity) {
        if (activity.isInMultiWindowMode) {
            // In split-screen/multi-window mode another app is visible alongside ITV;
            // keep external observation active so the paired app stays protected.
            if (WritingGuard.inAppForeground) {
                exitOwnAppForeground()
            }
            return
        }
        mainHandler.removeCallbacks(backgroundExitCheck)
        val wasForeground = WritingGuard.inAppForeground
        WritingGuard.inAppForeground = true
        JevObservationHub.foreground(packageName)
        if (!wasForeground) {
            WritingGuardService.onAppForegroundChanged(true)
            com.example.itv.presentation.coaching.CoachingMonitorService.notifyAccessibilityContextChanged()
            scheduleComposeAccessibilityCacheRefresh(activity)
        }
    }

    private fun exitOwnAppForeground() {
        cancelPendingAccessibilityRefresh()
        if (!WritingGuard.inAppForeground) return
        WritingGuard.inAppForeground = false
        WritingGuardService.onAppForegroundChanged(false)
        com.example.itv.presentation.coaching.CoachingMonitorService.notifyOwnAppExited()
        com.example.itv.presentation.coaching.LongformDiagnosticHud.notifyOwnAppExited()
        com.example.itv.presentation.coaching.MiniMungOverlay.notifyOwnAppExited()
    }

    private val backgroundExitCheck = Runnable {
        if (resumedActivities <= 0 && WritingGuard.inAppForeground) {
            exitOwnAppForeground()
        }
    }

    override fun onCreate() {
        super.onCreate()
        WritingGuardService.onDormantModeAppliedListener = {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                refreshAllForegroundComposeAccessibilityCaches()
            } else {
                mainHandler.post { refreshAllForegroundComposeAccessibilityCaches() }
            }
        }
        registerOwnAppForegroundTracker()
        AuthComposition.initialize(this)
        CloudSyncRepository.refreshStatus(this)
        val fbUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (fbUser != null && !fbUser.isAnonymous) {
            runCatching { DailyCloudBackupWorker.schedule(this) }
        }
        runCatching { com.example.itv.infrastructure.storage.DailyArchiveSyncWorker.schedule(this) }
        // 카카오 SDK 초기화 (BuildConfig에 정의된 네이티브 앱 키 사용)
        KakaoSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        // 네이버 SDK 초기화 (Client ID, Client Secret)
        NidOAuth.initialize(
            context = this,
            clientId = BuildConfig.NAVER_CLIENT_ID,
            clientSecret = BuildConfig.NAVER_CLIENT_SECRET,
            clientName = "ITV"
        )
    }

    /**
     * Tracks foreground state across ALL ITV activities (MainActivity, JevTestActivity,
     * PermissionSettingsActivity, etc.) so WritingGuardService enters zero-cost dormant mode
     * BEFORE the first Compose frame renders and resumes external-app observation the instant
     * the user leaves ITV.
     */
    private fun registerOwnAppForegroundTracker() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                foregroundActivities.add(activity)
                // Enter dormant accessibility mode before setContent / first Compose attach.
                enterOwnAppForegroundIfFullScreen(activity)
            }
            override fun onActivityStarted(activity: Activity) {
                foregroundActivities.add(activity)
                startedActivities++
                if (isDiagnosticsActivity(activity)) {
                    activeDiagnosticsActivities++
                    com.example.itv.presentation.coaching.CoachingMonitorService.setDiagnosticsUiActive(true)
                }
                // Enter dormant accessibility mode BEFORE onResume / ViewRootImpl first traversal.
                enterOwnAppForegroundIfFullScreen(activity)
            }
            override fun onActivityResumed(activity: Activity) {
                foregroundActivities.add(activity)
                resumedActivities++
                enterOwnAppForegroundIfFullScreen(activity)
            }
            override fun onActivityPaused(activity: Activity) {
                resumedActivities = (resumedActivities - 1).coerceAtLeast(0)
                if (resumedActivities == 0) {
                    // Brief debounce for internal Activity transitions; longer safety net during rotation
                    // so screen rotation never flickers AccessibilityService out of dormant mode.
                    val delayMs = if (activity.isChangingConfigurations) 600L else 200L
                    mainHandler.removeCallbacks(backgroundExitCheck)
                    mainHandler.postDelayed(backgroundExitCheck, delayMs)
                }
            }
            override fun onActivityStopped(activity: Activity) {
                foregroundActivities.remove(activity)
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (isDiagnosticsActivity(activity)) {
                    activeDiagnosticsActivities = (activeDiagnosticsActivities - 1).coerceAtLeast(0)
                    com.example.itv.presentation.coaching.CoachingMonitorService.setDiagnosticsUiActive(
                        activeDiagnosticsActivities > 0
                    )
                }
                if (startedActivities == 0 && resumedActivities == 0) {
                    if (activity.isChangingConfigurations) {
                        // Activity is being recreated for a configuration change (e.g. rotation):
                        // keep dormant mode active and rely on the 600ms safety-net debounce.
                        mainHandler.removeCallbacks(backgroundExitCheck)
                        mainHandler.postDelayed(backgroundExitCheck, 600L)
                        return
                    }
                    mainHandler.removeCallbacks(backgroundExitCheck)
                    exitOwnAppForeground()
                }
            }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {
                foregroundActivities.remove(activity)
            }
        })
    }
}
