package com.example.itv.infrastructure.observation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

enum class BedtimePhase {
    ACTIVE_HOURS,   // 기준 취침 시간과 먼 일상 활동 시간대
    APPROACHING,    // 기준 취침 시각 60분 이내 (취침 임박)
    PAST_BEDTIME,   // 기준 취침 시각 진입·경과 (심야 수면 시간대)
    UNKNOWN         // 추정 취침 시각 정보 없음
}

enum class UserEnvironmentState {
    OUTDOOR_BRIGHT,       // 야외/강한 햇빛
    INDOOR_ACTIVE,        // 주간/실내 일상 활동
    INDOOR_DARK_ACTIVE,   // 일상 시간대 암실 사용
    PRE_SLEEP_REST,       // 취침 전 불 끄고 수면 준비 (어두운 조도 + 어두운 화면)
    BEDTIME_DELAY_WATCH,  // 취침 시간대 수면 지연 (어두운 조도 + 밝은 화면 응시)
    NIGHT_ACTIVE,         // 취침 시간대이나 조명 켜고 활동 중
    SENSOR_OCCLUDED,      // 센서 가림 (손/침구류 차단)
    UNKNOWN
}

data class AmbientSnapshot(
    val lux: Float?,
    val proximityDistanceCm: Float?,
    val proximityMaxRangeCm: Float?,
    val isNear: Boolean,
    val isOccluded: Boolean, // 센서가 물체/손에 의해 가려짐
    val screenBrightness: Int?, // 0..255
    val nightModeActive: Boolean,
    val stateLabel: String,
    val explanation: String,
    val isSampling: Boolean = false, // 현재 센서 측정 중(윈도우 동작) 여부
    val lastTriggerReason: String = "초기 상태",
    val estimatedBedtimeHour: Int? = null,
    val estimatedBedtimeMinute: Int? = null,
    val recommendedBedtimeStartHour: Int? = null,
    val recommendedBedtimeStartMinute: Int? = null,
    val recommendedBedtimeEndHour: Int? = null,
    val recommendedBedtimeEndMinute: Int? = null,
    val recommendedBedtimeDistanceMinutes: Int? = null,
    val bedtimeDistanceMinutes: Int? = null,
    val bedtimePhase: BedtimePhase = BedtimePhase.UNKNOWN,
    val userEnvironmentState: UserEnvironmentState = UserEnvironmentState.INDOOR_ACTIVE,
    val estimatedBedtimeSource: String = "미측정",
    val posture: com.example.itv.domain.coaching.UserPosture = com.example.itv.domain.coaching.UserPosture.UNKNOWN,
    val pitchDegrees: Float? = null,
    val rollDegrees: Float? = null,
    val gravityZ: Float? = null,
    val postureExplanation: String = "자세 판별 대기 중",
    val isStationary: Boolean = false,
    val isCharging: Boolean? = null,
    val isWifiConnected: Boolean? = null,
    val bedtimeScore: Int = 0,
    val isBedtimeCandidate: Boolean = false,
    val bedtimeScoreBreakdown: String = "",
    val hasWokenUpFromSleep: Boolean = false,
    val isLikelyShadowInLitRoom: Boolean = false,
    val recentPeakLux: Float? = null,
    val isEffectiveDarkRoom: Boolean? = null,
    val isIrregularBedtimePattern: Boolean = false,
    val bedtimeSpreadMinutes: Int? = null,
    val tonightOverrideLabel: String? = null,
    val isBedtimeCareSkippedTonight: Boolean = false
) {
    /**
     * Jev 개입 판단·사전 개입·취침 케어가 공통으로 참조하는 기준 취침 시각 거리(분).
     * 권장 취침 시각이 산출되어 있으면 1순위로 우선 사용하고, 없을 때만 평소 추정 취침 시각을 폴백으로 사용합니다.
     */
    val effectiveBedtimeDistanceMinutes: Int?
        get() = recommendedBedtimeDistanceMinutes ?: bedtimeDistanceMinutes

    /**
     * 전 모듈 통합 실질 암실 여부 (그림자 가드 + 주간 3lx / 야간 6lx / 취침·누움 8lx 적용).
     * 테스트 등에서 [isEffectiveDarkRoom]이 명시되지 않은 경우 취침·누움 기준(≤8 lx)으로 안전 폴백합니다.
     */
    val effectiveDarkRoom: Boolean
        get() = isEffectiveDarkRoom ?: (
            !isOccluded && !isLikelyShadowInLitRoom && lux != null &&
                lux <= com.example.itv.domain.coaching.ContextualPreInterventionPolicy.SHADOW_SAFE_DARK_LUX_BEDTIME
            )

    /** 현재 기준 취침 시각으로 권장 취침 시간대(구간)를 사용 중인지 여부 */
    val isUsingRecommendedBedtime: Boolean
        get() = recommendedBedtimeDistanceMinutes != null

    /**
     * 권장 취침 시간대 폭(분). 시작·종료 시각이 모두 있으면 실제 폭을 30~120분 범위로 산출하고,
     * 없으면 기본 60분(7~8시간 수면 구간)을 반환합니다.
     */
    val recommendedBedtimeRangeMinutes: Int
        get() {
            val sh = recommendedBedtimeStartHour ?: return 60
            val sm = recommendedBedtimeStartMinute ?: return 60
            val eh = recommendedBedtimeEndHour ?: return 60
            val em = recommendedBedtimeEndMinute ?: return 60
            val diff = ((eh * 60 + em) - (sh * 60 + sm) + 1440) % 1440
            return if (diff == 0) 60 else diff.coerceIn(30, 120)
        }

    /** 권장 취침 구간 표시 라벨 (예: "23:00~00:00") */
    val recommendedBedtimeWindowLabel: String?
        get() {
            val sh = recommendedBedtimeStartHour ?: return null
            val sm = recommendedBedtimeStartMinute ?: return null
            val eh = recommendedBedtimeEndHour ?: return null
            val em = recommendedBedtimeEndMinute ?: return null
            return "%02d:%02d~%02d:%02d".format(sh, sm, eh, em)
        }
}

data class EffectiveDarkRoomStatus(
    val isDark: Boolean,
    val isLikelyShadow: Boolean,
    val isBedtimeWindow: Boolean,
    val isLyingDown: Boolean,
    val lux: Float?,
    val isOccluded: Boolean,
    val recentPeakLux: Float?,
    val isEveningOrNight: Boolean = false
)

class LightAndBrightnessTracker(context: Context) : SensorEventListener {
    private val appContext = context.applicationContext
    private val sm = appContext.getSystemService(SensorManager::class.java)
    private val powerManager = appContext.getSystemService(PowerManager::class.java)
    private val lightSensor: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val proximitySensor: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val gravitySensor: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile private var currentLux: Float? = null
    @Volatile private var currentProximity: Float? = null
    @Volatile private var currentGx: Float? = null
    @Volatile private var currentGy: Float? = null
    @Volatile private var currentGz: Float? = null
    private val shadowGuard = com.example.itv.domain.coaching.AmbientLightShadowGuard()
    @Volatile private var facedownMonitoring = false
    @Volatile private var facedownObserved = false
    @Volatile private var facedownAccumulatedMs = 0L
    @Volatile private var lastFacedownSampleAt = 0L
    @Volatile private var lastSampleWasFacedown = false

    private val motionSamples = java.util.ArrayDeque<FloatArray>(20)
    @Volatile private var isCurrentlyStationary = false

    private fun trackMotion(gx: Float, gy: Float, gz: Float) {
        synchronized(motionSamples) {
            motionSamples.addLast(floatArrayOf(gx, gy, gz))
            if (motionSamples.size > 15) {
                motionSamples.removeFirst()
            }
            if (motionSamples.size >= 8) {
                var sumX = 0f; var sumY = 0f; var sumZ = 0f
                for (s in motionSamples) {
                    sumX += s[0]; sumY += s[1]; sumZ += s[2]
                }
                val n = motionSamples.size.toFloat()
                val meanX = sumX / n; val meanY = sumY / n; val meanZ = sumZ / n
                var varX = 0f; var varY = 0f; var varZ = 0f
                for (s in motionSamples) {
                    val dx = s[0] - meanX; val dy = s[1] - meanY; val dz = s[2] - meanZ
                    varX += dx * dx; varY += dy * dy; varZ += dz * dz
                }
                val totalVariance = (varX + varY + varZ) / n
                isCurrentlyStationary = totalVariance < 0.035f
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sensorLifecycleLock = Any()
    private val updateLock = Any()
    private val facedownLock = Any()
    @Volatile private var sensorThread: HandlerThread? = null
    @Volatile private var sensorHandler: Handler? = null

    @Volatile private var refCount = 0
    @Volatile private var isScreenOn = powerManager?.isInteractive ?: true
    @Volatile private var isSensorsRegistered = false
    private var screenOffAtWallMs: Long? = null
    @Volatile private var lastEstimateLoadDate: LocalDate? = null

    private var sampleJob: Job? = null
    private var periodicJob: Job? = null
    @Volatile private var lastObservedBrightness: Int? = null
    @Volatile private var cachedScreenBrightness: Int? = null
    @Volatile private var lastBrightnessReadElapsed: Long = 0L
    @Volatile private var cachedIsCharging: Boolean? = null
    @Volatile private var cachedIsWifi: Boolean? = null
    @Volatile private var lastNightContextFetchElapsed: Long = 0L
    @Volatile private var lastSensorUpdateDispatchElapsed: Long = 0L

    private fun ensureSensorHandler(): Handler {
        sensorHandler?.let { existing ->
            if (sensorThread?.isAlive == true) return existing
        }
        synchronized(sensorLifecycleLock) {
            sensorHandler?.let { existing ->
                if (sensorThread?.isAlive == true) return existing
            }
            val thread = HandlerThread("ItvSensorWorker", Process.THREAD_PRIORITY_BACKGROUND).apply {
                start()
            }
            val handler = Handler(thread.looper)
            sensorThread = thread
            sensorHandler = handler
            return handler
        }
    }

    private fun releaseSensorThread() {
        synchronized(sensorLifecycleLock) {
            if (isSensorsRegistered || continuousPostureClients > 0 || facedownMonitoring) return
            sensorHandler?.removeCallbacksAndMessages(null)
            sensorThread?.quitSafely()
            sensorThread = null
            sensorHandler = null
        }
    }

    @Volatile private var estimatedStartHour: Int? = null
    @Volatile private var estimatedStartMinute: Int? = null
    @Volatile private var cachedHabitualRef: com.example.itv.domain.records.HabitualSleepReference? = null
    @Volatile private var recommendedStartHour: Int? = null
    @Volatile private var recommendedStartMinute: Int? = null
    @Volatile private var recommendedEndHour: Int? = null
    @Volatile private var recommendedEndMinute: Int? = null
    @Volatile private var estimatedSource: String = "미측정"
    @Volatile private var irregularBedtimePattern: Boolean = false
    @Volatile private var bedtimeSpreadMinutes: Int? = null
    @Volatile private var tonightOverrideLabel: String? = null
    @Volatile private var bedtimeCareSkippedTonight: Boolean = false
    @Volatile private var hasManualBedtimeOrOverride: Boolean = false

    private val _snapshot = MutableStateFlow(
        readCurrent(
            lux = null,
            proximity = null,
            isSampling = false,
            triggerReason = "초기 상태"
        )
    )
    val snapshot = _snapshot.asStateFlow()

    companion object {
        @Volatile
        private var defaultInstance: LightAndBrightnessTracker? = null

        fun getInstance(context: Context): LightAndBrightnessTracker {
            return defaultInstance ?: synchronized(this) {
                defaultInstance ?: LightAndBrightnessTracker(context.applicationContext).also {
                    defaultInstance = it
                }
            }
        }

        fun notifyAppSwitched() {
            defaultInstance?.onAppSwitched()
        }
    }

    init {
        if (defaultInstance == null) {
            defaultInstance = this
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff()
                Intent.ACTION_SCREEN_ON -> onScreenOn()
            }
        }
    }

    private val brightnessObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            onBrightnessChanged()
        }
    }

    fun start() {
        refCount++
        if (refCount > 1) return

        // 1. 화면 On/Off 브로드캐스트 리시버 등록
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(screenReceiver, filter)
            }
        } catch (_: Exception) {}

        // 2. 화면 밝기 변경 ContentObserver 등록
        try {
            appContext.contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
                false,
                brightnessObserver
            )
        } catch (_: Exception) {}

        // 3. 현재 화면 상태 체크
        isScreenOn = powerManager?.isInteractive ?: true
        loadBedtimeEstimates()
        if (isScreenOn) {
            triggerSampleWindow(durationMs = 3500L, reason = "감지 시작 (초기 샘플링)", force = true)
            schedulePeriodicSampling()
        } else {
            stopSensors()
        }
    }

    fun stop() {
        if (refCount <= 0) return
        refCount--
        if (refCount > 0) return

        try {
            appContext.unregisterReceiver(screenReceiver)
        } catch (_: Exception) {}

        try {
            appContext.contentResolver.unregisterContentObserver(brightnessObserver)
        } catch (_: Exception) {}

        periodicJob?.cancel()
        periodicJob = null
        sampleJob?.cancel()
        sampleJob = null

        shadowGuard.recordGap(android.os.SystemClock.elapsedRealtime())
        stopSensors()
        releaseSensorThread()
    }

    fun refresh() {
        loadBedtimeEstimates()
        triggerSampleWindow(durationMs = 3500L, reason = "수동 새로고침", force = true)
    }

    private fun loadBedtimeEstimates() {
        scope.launch(Dispatchers.IO) {
            try {
                val db = com.example.itv.data.local.ItvDatabase.get(appContext)
                val today = LocalDate.now()
                val dates = (0L..30L).map { today.minusDays(it).toString() }
                val confirmationStore = com.example.itv.infrastructure.records.RoomSleepConfirmationStore(db, "demo-guest")
                val confirmations = dates.mapNotNull { d -> confirmationStore.read(d)?.let { d to it } }.toMap()
                val nightReport = try {
                    com.example.itv.composition.queryNightReport(appContext, 30)
                } catch (_: Exception) { null }

                val zone = nightReport?.zone ?: ZoneId.systemDefault()
                val nowZdt = ZonedDateTime.now(zone)
                val weeklyProfile = com.example.itv.domain.records.SleepSummaryPolicy.estimateWeeklySleepProfile(
                    confirmations = confirmations,
                    candidates = nightReport?.candidates.orEmpty(),
                    zone = zone
                )
                val habitualRef = com.example.itv.domain.records.SleepPlausibilityPolicy.referenceForWakeDate(
                    wakeDate = today,
                    weeklyProfile = weeklyProfile
                )
                cachedHabitualRef = habitualRef

                // Sync completed sleep (>= 3h) into SleepWakeCycleStore so post-wake morning usage
                // never gets misclassified as "취침 +448분 지연" even after process restarts,
                // while rejecting premature early-night / evening non-use gaps (e.g. 19:30~01:00).
                val todayConf = confirmations[today.toString()]
                if (todayConf != null && todayConf.choice == "NOT_SLEEP") {
                    val prev = com.example.itv.infrastructure.sleep.SleepWakeCycleStore.getLastCompletedSleep(appContext)
                    if (prev != null && Instant.ofEpochMilli(prev.sleepEndWallMs).atZone(zone).toLocalDate() == today) {
                        com.example.itv.infrastructure.sleep.SleepWakeCycleStore.clear(appContext)
                    }
                } else if (todayConf != null && todayConf.choice == "SLEEP" &&
                    todayConf.startMs != null && todayConf.endMs != null
                ) {
                    com.example.itv.infrastructure.sleep.SleepWakeCycleStore.recordWakeUp(
                        context = appContext,
                        sleepStartWallMs = todayConf.startMs,
                        sleepEndWallMs = todayConf.endMs,
                        source = "CONFIRMATION"
                    )
                } else {
                    val todayCandidates = nightReport?.candidates.orEmpty().filter {
                        it.wakeDate == today && it.end != null &&
                            (it.end - it.start) >= com.example.itv.domain.sleep.SleepWakeCyclePolicy.MIN_SLEEP_CYCLE_MS
                    }
                    val mainTodaySeg = com.example.itv.domain.records.SleepPlausibilityPolicy.selectMainSegment(
                        candidates = todayCandidates,
                        zone = zone,
                        reference = habitualRef
                    ) ?: nightReport?.segments.orEmpty().firstOrNull {
                        it.wakeDate == today && it.end != null &&
                            (it.end - it.start) >= com.example.itv.domain.sleep.SleepWakeCyclePolicy.MIN_SLEEP_CYCLE_MS
                    }
                    if (mainTodaySeg != null && mainTodaySeg.end != null) {
                        val endHour = Instant.ofEpochMilli(mainTodaySeg.end).atZone(zone).hour
                        val isPremature = endHour >= 18 ||
                            com.example.itv.domain.records.SleepPlausibilityPolicy.isPrematureAutoWakeup(
                                segment = mainTodaySeg,
                                zone = zone,
                                nowTime = nowZdt.toLocalTime(),
                                reference = habitualRef
                            )
                        if (!isPremature) {
                            com.example.itv.infrastructure.sleep.SleepWakeCycleStore.recordWakeUp(
                                context = appContext,
                                sleepStartWallMs = mainTodaySeg.start,
                                sleepEndWallMs = mainTodaySeg.end,
                                source = "NIGHT_REPORT"
                            )
                        }
                    }
                }
                lastEstimateLoadDate = today

                val weeklyRhythm = com.example.itv.domain.records.SleepSummaryPolicy.computeWeeklySleepRhythmSummary(
                    today = today,
                    segments = nightReport?.segments.orEmpty(),
                    confirmations = confirmations,
                    zone = zone
                )
                val regularity = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.assessRegularity(
                    recordedDays = weeklyRhythm.recordedDays,
                    bedtimeSpreadMinutes = weeklyRhythm.bedtimeSpreadMinutes,
                    debugForceIrregular = com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                        .getDebugForceIrregular(appContext)
                )

                val coachingSettings = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore(appContext).loadSettings()
                val customBedtimeMinute = if (
                    coachingSettings.customBedtimeHour != null && coachingSettings.customBedtimeMinute != null
                ) {
                    coachingSettings.customBedtimeHour * 60 + coachingSettings.customBedtimeMinute
                } else {
                    null
                }
                val bedtimeGoalMinute = runCatching {
                    val goal = db.dao().goal("demo-guest", "BEDTIME")
                    val goalDetail = goal?.goalId?.let { db.dao().bedtimeGoal(it) }
                    if (goal?.enabled == true && goalDetail != null) goalDetail.localMinuteOfDay else null
                }.getOrNull()

                // 기본 폴백 체인: 직접 지정 → 수집된 평소 수면 패턴 → 목표 설정 취침 시각 → 기본 23:30
                val baseResolved = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.resolveBaseBedtimeTarget(
                    weeklyProfile = weeklyProfile,
                    now = nowZdt,
                    customBedtimeMinuteOfDay = customBedtimeMinute,
                    bedtimeGoalMinuteOfDay = bedtimeGoalMinute
                )
                val baseTargetForOverride = baseResolved.target
                val expectedWakeH = baseTargetForOverride.expectedWakeHour
                val expectedWakeM = baseTargetForOverride.expectedWakeMinute
                val hasCustomFixedBedtime =
                    baseResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.CUSTOM_BEDTIME ||
                        baseResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.BEDTIME_GOAL

                // 오늘 밤 최종 기준: 수동 1회 변경(B/A) > 유효 기상 알람 자동 연동(C, 기본 ON) > 기본 폴백 체인
                val storedOverride = com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                    .getActiveOverride(appContext, nowZdt)
                val autoAlarmOverride = if (storedOverride == null &&
                    com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.isAutoSyncAlarmEnabled(appContext)
                ) {
                    val alarmSnap = com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.readAlarmSnapshot(
                        context = appContext,
                        now = nowZdt,
                        usualExpectedWakeHour = expectedWakeH,
                        usualExpectedWakeMinute = expectedWakeM
                    )
                    com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.buildAutoAlarmOverride(
                        evaluation = alarmSnap.evaluation,
                        now = nowZdt,
                        baselineExpectedWakeMinute = expectedWakeH * 60 + expectedWakeM
                    )
                } else null

                val effectiveOverride = storedOverride ?: autoAlarmOverride
                val effectiveTarget = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.applyOverrideToTarget(
                    base = baseTargetForOverride,
                    override = effectiveOverride,
                    now = nowZdt
                )

                val h = effectiveTarget.target.targetHour
                val m = effectiveTarget.target.targetMinute
                val recStartH = effectiveTarget.target.recommendedHour
                val recStartM = effectiveTarget.target.recommendedMinute
                val recEndH = effectiveTarget.target.recommendedEndHour
                val recEndM = effectiveTarget.target.recommendedEndMinute
                val src = effectiveTarget.target.sourceDescription

                withContext(Dispatchers.Main) {
                    estimatedStartHour = h
                    estimatedStartMinute = m
                    recommendedStartHour = recStartH
                    recommendedStartMinute = recStartM
                    recommendedEndHour = recEndH
                    recommendedEndMinute = recEndM
                    estimatedSource = src
                    irregularBedtimePattern = regularity.isIrregularPattern
                    bedtimeSpreadMinutes = regularity.bedtimeSpreadMinutes
                    tonightOverrideLabel = effectiveTarget.badgeText
                    bedtimeCareSkippedTonight = effectiveTarget.isBedtimeCareSkipped
                    hasManualBedtimeOrOverride = hasCustomFixedBedtime || effectiveTarget.isOverridden
                    update(force = true, isSampling = _snapshot.value.isSampling, triggerReason = "취침 추정 정보 갱신")
                }
            } catch (_: Exception) {}
        }
    }

    fun refreshBedtimeEstimates() {
        loadBedtimeEstimates()
    }

    fun onAppSwitched() {
        if (refCount <= 0 || !isScreenOn) return
        triggerSampleWindow(durationMs = 3500L, reason = "앱 전환 감지", force = false)
    }

    fun onWakeUpFromSleep(
        sleepStartWallMs: Long,
        sleepEndWallMs: Long,
        source: String = "LIVE_WAKE"
    ): Boolean {
        val isUserConfirmed = source == "CONFIRMATION" || source == "PRE_STAMP_CONFIRM"
        if (!isUserConfirmed) {
            val zone = ZoneId.systemDefault()
            val endZdt = Instant.ofEpochMilli(sleepEndWallMs).atZone(zone)
            val nowZdt = ZonedDateTime.now(zone)
            val targetBedtimeMin = (estimatedStartHour ?: 23) * 60 + (estimatedStartMinute ?: 30)
            val isNighttimeBedtime = targetBedtimeMin >= 18 * 60 || targetBedtimeMin < 6 * 60
            if (isNighttimeBedtime) {
                if (endZdt.hour >= 18) return false
                val seg = com.example.itv.domain.records.NightSegment(
                    wakeDate = endZdt.toLocalDate(),
                    start = sleepStartWallMs,
                    end = sleepEndWallMs,
                    minutes = (sleepEndWallMs - sleepStartWallMs).coerceAtLeast(0L) / 60_000.0,
                    briefWakeCount = 0
                )
                if (com.example.itv.domain.records.SleepPlausibilityPolicy.isPrematureAutoWakeup(
                        segment = seg,
                        zone = zone,
                        nowTime = nowZdt.toLocalTime(),
                        reference = cachedHabitualRef
                    )
                ) {
                    return false
                }
            }
        }
        val updated = com.example.itv.infrastructure.sleep.SleepWakeCycleStore.recordWakeUp(
            context = appContext,
            sleepStartWallMs = sleepStartWallMs,
            sleepEndWallMs = sleepEndWallMs,
            source = source
        )
        scope.launch(Dispatchers.Main.immediate) {
            update(force = true, isSampling = _snapshot.value.isSampling, triggerReason = "기상 감지 (취침 상태 초기화)")
        }
        if (updated) {
            loadBedtimeEstimates()
        }
        return true
    }

    private fun onScreenOff() {
        isScreenOn = false
        if (screenOffAtWallMs == null) {
            screenOffAtWallMs = System.currentTimeMillis()
        }
        // 화면이 꺼지면 즉시 센서 등록 해제 및 타이머 취소 (배터리 소모 0)
        periodicJob?.cancel()
        periodicJob = null
        sampleJob?.cancel()
        sampleJob = null
        shadowGuard.recordGap(android.os.SystemClock.elapsedRealtime())
        stopSensors()
        _snapshot.value = _snapshot.value.copy(
            isSampling = false,
            lastTriggerReason = "화면 꺼짐 (센서 즉시 해제됨)"
        )
    }

    private fun onScreenOn() {
        isScreenOn = true
        val offAt = screenOffAtWallMs
        screenOffAtWallMs = null
        val nowWall = System.currentTimeMillis()
        val offDuration = if (offAt != null) (nowWall - offAt).coerceAtLeast(0L) else 0L
        val today = LocalDate.now()
        if (offDuration >= 60 * 60 * 1000L || lastEstimateLoadDate != today) {
            loadBedtimeEstimates()
        }
        triggerSampleWindow(durationMs = 3500L, reason = "화면 켜짐 감지", force = false)
        schedulePeriodicSampling()
    }

    private fun onBrightnessChanged() {
        if (refCount <= 0 || !isScreenOn) return
        val currentBrightness = readScreenBrightness(forceRefresh = true) ?: return
        val last = lastObservedBrightness
        lastObservedBrightness = currentBrightness
        if (last == null || abs(currentBrightness - last) >= 15) {
            triggerSampleWindow(durationMs = 3500L, reason = "화면 밝기 변경 감지", force = false)
        }
    }

    private fun schedulePeriodicSampling() {
        periodicJob?.cancel()
        periodicJob = scope.launch {
            while (isActive && isScreenOn) {
                delay(5 * 60 * 1000L) // 5분
                if (isActive && isScreenOn) {
                    val ownAppIdle = com.example.itv.infrastructure.observation.accessibility.WritingGuard.inAppForeground &&
                        continuousPostureClients == 0 &&
                        !facedownMonitoring
                    if (!ownAppIdle) {
                        triggerSampleWindow(durationMs = 3500L, reason = "5분 정기 절전 측정", force = false)
                    }
                }
            }
        }
    }

    fun triggerSampleWindow(durationMs: Long = 3500L, reason: String = "측정", force: Boolean = false) {
        if (!isScreenOn) return

        startSensors()
        _snapshot.value = _snapshot.value.copy(
            isSampling = true,
            lastTriggerReason = reason
        )

        sampleJob?.cancel()
        sampleJob = scope.launch {
            delay(durationMs)
            stopSensors()
            update(force = force, isSampling = false, triggerReason = "$reason (측정 완료)")
        }
    }

    private fun startSensors() {
        synchronized(sensorLifecycleLock) {
            if (isSensorsRegistered) return
            if (sm != null) {
                val worker = ensureSensorHandler()
                lightSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, worker) }
                proximitySensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, worker) }
                gravitySensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI, worker) }
                isSensorsRegistered = true
            }
        }
    }

    @Volatile private var continuousPostureClients = 0

    fun startContinuousPostureListening() {
        synchronized(sensorLifecycleLock) {
            continuousPostureClients++
        }
        startSensors()
    }

    fun stopContinuousPostureListening() {
        val shouldStop = synchronized(sensorLifecycleLock) {
            continuousPostureClients = maxOf(0, continuousPostureClients - 1)
            continuousPostureClients == 0 && sampleJob?.isActive != true && !facedownMonitoring
        }
        if (shouldStop) {
            stopSensors()
        }
    }

    private fun stopSensors() {
        synchronized(sensorLifecycleLock) {
            if (continuousPostureClients > 0 || facedownMonitoring) return
            if (!isSensorsRegistered) return
            sm?.unregisterListener(this)
            isSensorsRegistered = false
            if (refCount <= 0) {
                releaseSensorThread()
            }
        }
    }

    @Volatile var onFacedownDetectedWhileScreenOn: (() -> Unit)? = null

    fun currentPosture(): com.example.itv.domain.coaching.UserPosture = _snapshot.value.posture

    /**
     * `TYPE_LIGHT`가 `REPORTING_MODE_ON_CHANGE` 특성상 정적인 어둠 속에서 새 콜백을 보내지 않더라도
     * 현재 시점(`nowElapsedMs`) 기준으로 그림자 가드와 실질 암실 여부를 즉시 평가합니다.
     */
    fun evaluateEffectiveDarkRoom(
        nowElapsedMs: Long = android.os.SystemClock.elapsedRealtime(),
        isTestMode: Boolean = false
    ): EffectiveDarkRoomStatus {
        val snap = _snapshot.value
        val lux = currentLux ?: snap.lux
        val prox = currentProximity ?: snap.proximityDistanceCm
        val maxRange = proximitySensor?.maximumRange ?: 5f
        val isNearNow = prox != null && (prox < maxRange || prox == 0f)
        val isOccluded = if (prox != null) {
            com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isProximityOccluded(isNearNow, lux)
        } else {
            snap.isOccluded
        }
        val isBedtimeWindow = !snap.hasWokenUpFromSleep && (
            snap.bedtimePhase == BedtimePhase.APPROACHING ||
                snap.bedtimePhase == BedtimePhase.PAST_BEDTIME
            )
        val isLyingDown = snap.posture == com.example.itv.domain.coaching.UserPosture.LYING_DOWN
        val isEveningOrNight = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isEveningOrNightHour(
            java.time.LocalTime.now().hour
        )
        val assessment = shadowGuard.evaluate(
            nowMs = nowElapsedMs,
            currentLux = lux,
            isOccluded = isOccluded,
            isBedtimeWindow = isBedtimeWindow,
            isLyingDown = isLyingDown,
            isTestMode = isTestMode,
            isEveningOrNight = isEveningOrNight
        )
        val isDark = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isEffectiveDarkRoom(
            ambientLux = lux,
            isOccluded = isOccluded,
            isLikelyShadow = assessment.isLikelyShadowInLitRoom,
            isBedtimeWindow = isBedtimeWindow,
            isLyingDown = isLyingDown,
            isTestMode = isTestMode,
            isEveningOrNight = isEveningOrNight
        )
        return EffectiveDarkRoomStatus(
            isDark = isDark,
            isLikelyShadow = assessment.isLikelyShadowInLitRoom,
            isBedtimeWindow = isBedtimeWindow,
            isLyingDown = isLyingDown,
            lux = lux,
            isOccluded = isOccluded,
            recentPeakLux = assessment.recentPeakLux,
            isEveningOrNight = isEveningOrNight
        )
    }

    @Volatile private var facedownOnscreenStartTime = 0L
    private var facedownTickerJob: Job? = null

    fun isFacedown(): Boolean {
        val gz = currentGz ?: _snapshot.value.gravityZ ?: return false
        val gy = currentGy ?: 0f
        val gx = currentGx ?: 0f

        val prox = currentProximity ?: _snapshot.value.proximityDistanceCm
        val maxRange = proximitySensor?.maximumRange ?: 5f
        val hasProximitySensor = proximitySensor != null
        val isNear = if (hasProximitySensor && prox != null) (prox < maxRange || prox == 0f) else _snapshot.value.isNear
        val lux = currentLux ?: _snapshot.value.lux
        val screenInteractive = powerManager?.isInteractive ?: isScreenOn

        // 울퉁불퉁한 바닥(침대, 소파, 카펫)이나 두꺼운 케이스(카드 수납, 링, 카툭튀, 돌출 턱)로 인해
        // 완전 밀착되지 않아 빛이 새어 들어오거나 기울어져 있어도 화면이 아래를 향해 엎어져 있다면 안정적으로 감지
        // 1. 화면이 꺼져 있는 경우 (휴식 미션 실행 중):
        if (!screenInteractive) {
            val isAngleFacedown = gz <= -2.5f && abs(gy) < 9.5f && abs(gx) < 9.5f
            val isRestingOrDark = isNear || isCurrentlyStationary || (lux != null && lux <= 35f)
            return isAngleFacedown && isRestingOrDark
        }

        // 2. 화면이 켜져 있는 경우 (바닥에 엎어두면 자동 화면 끄기용):
        // 누워서 폰을 위로 든 채로 볼 때(고개를 하늘로 하고 폰을 위로 든 상태)는 허공 상태(isNear == false)이므로
        // 화면이 절대 꺼지지 않아야 함! 사용자가 화면을 확실히 안 보고 표면에 엎어두었을 때만 감지.
        val isAngleFacedown = gz <= -3.5f && abs(gy) < 9.0f && abs(gx) < 9.0f
        if (!isAngleFacedown) return false

        // (1) 근접 센서 감지: 바닥/침구류/책상 등에 화면을 엎어두면 0~5cm 이내로 밀착되어 isNear == true가 됨.
        // 누워서 폰을 위로 든 상태(얼굴과 20~40cm 거리)는 isNear == false이므로 화면이 꺼지지 않음!
        val nearFacedown = isNear && (lux == null || lux <= 120f)

        // (2) 근접 센서가 없는 기기이거나 특수 상황:
        // 손을 떼고 바닥에 완전히 올려둔 정지 상태(isCurrentlyStationary) + 완전 수평 엎어둠(gz <= -7.5f) + 조도 완벽 차단(lux <= 2f)만 제한적 허용
        val strictStationaryFacedown = !hasProximitySensor && isCurrentlyStationary && gz <= -7.5f && abs(gy) < 6.0f && abs(gx) < 6.0f && (lux != null && lux <= 2f)

        return nearFacedown || strictStationaryFacedown
    }

    fun startFacedownMonitoring() {
        synchronized(facedownLock) {
            facedownMonitoring = true
            facedownObserved = false
            facedownAccumulatedMs = 0L
            facedownOnscreenStartTime = 0L
            lastFacedownSampleAt = android.os.SystemClock.elapsedRealtime()
            lastSampleWasFacedown = !(powerManager?.isInteractive ?: isScreenOn) && isFacedown()
        }
        startSensors()
        facedownTickerJob?.cancel()
        facedownTickerJob = scope.launch {
            while (isActive && facedownMonitoring) {
                checkFacedownProgress(android.os.SystemClock.elapsedRealtime())
                delay(80L)
            }
        }
    }

    fun onMissionScreenOff() {
        synchronized(facedownLock) {
            facedownMonitoring = true
            facedownObserved = false
            facedownAccumulatedMs = 0L
            facedownOnscreenStartTime = 0L
            lastFacedownSampleAt = android.os.SystemClock.elapsedRealtime()
            lastSampleWasFacedown = isFacedown()
        }
        startSensors()
        facedownTickerJob?.cancel()
        facedownTickerJob = scope.launch {
            while (isActive && facedownMonitoring) {
                checkFacedownProgress(android.os.SystemClock.elapsedRealtime())
                delay(80L)
            }
        }
    }

    fun stopFacedownMonitoring(): Boolean {
        facedownTickerJob?.cancel()
        facedownTickerJob = null
        onFacedownDetectedWhileScreenOn = null
        val wasFacedown = synchronized(facedownLock) {
            facedownOnscreenStartTime = 0L
            val now = android.os.SystemClock.elapsedRealtime()
            if (facedownMonitoring && lastSampleWasFacedown && isFacedown() && lastFacedownSampleAt > 0L) {
                val dt = (now - lastFacedownSampleAt).coerceIn(0L, 5000L)
                facedownAccumulatedMs += dt
            }
            // 화면이 꺼진 상태에서 최소 3초 이상 실제로 스마트폰이 바닥에 엎어져 있었으면 성공으로 인정
            val result = facedownObserved || facedownAccumulatedMs >= 3_000L
            facedownMonitoring = false
            facedownObserved = false
            facedownAccumulatedMs = 0L
            lastFacedownSampleAt = 0L
            lastSampleWasFacedown = false
            result
        }
        if ((!isScreenOn || refCount <= 0) && continuousPostureClients == 0) stopSensors()
        return wasFacedown
    }

    private fun checkFacedownProgress(now: Long) {
        var callbackToInvoke: (() -> Unit)? = null
        synchronized(facedownLock) {
            if (!facedownMonitoring) return
            val screenOff = !(powerManager?.isInteractive ?: isScreenOn)
            if (!screenOff) {
                if (isFacedown()) {
                    if (facedownOnscreenStartTime == 0L) {
                        facedownOnscreenStartTime = now
                    } else if (now - facedownOnscreenStartTime >= 1000L) {
                        callbackToInvoke = onFacedownDetectedWhileScreenOn
                        facedownOnscreenStartTime = 0L
                    }
                } else {
                    facedownOnscreenStartTime = 0L
                }
            } else {
                facedownOnscreenStartTime = 0L
                val currentlyFacedown = isFacedown()
                if (currentlyFacedown) {
                    val dt = if (lastFacedownSampleAt > 0L && lastSampleWasFacedown) {
                        (now - lastFacedownSampleAt).coerceIn(0L, 5000L)
                    } else {
                        60L
                    }
                    facedownAccumulatedMs += dt
                    if (facedownAccumulatedMs >= 3_000L) {
                        facedownObserved = true
                    }
                }
                lastSampleWasFacedown = currentlyFacedown
                lastFacedownSampleAt = now
            }
        }
        callbackToInvoke?.let { cb -> mainHandler.post { cb.invoke() } }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val isContinuous = continuousPostureClients > 0
        val now = android.os.SystemClock.elapsedRealtime()
        var reasonForUpdate: String? = null
        var immediate = false
        when (event?.sensor?.type) {
            Sensor.TYPE_LIGHT -> {
                val prevLux = currentLux
                val nextLux = event.values.firstOrNull()
                currentLux = nextLux
                val prox = currentProximity
                val maxRange = proximitySensor?.maximumRange ?: 5f
                val isNearNow = prox != null && (prox < maxRange || prox == 0f)
                val isOccludedNow = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isProximityOccluded(isNearNow, nextLux)
                shadowGuard.record(now, nextLux, isOccludedNow)
                checkFacedownProgress(now)
                immediate = prevLux == null
                reasonForUpdate = if (isContinuous) "실시간 조도 갱신" else _snapshot.value.lastTriggerReason
            }
            Sensor.TYPE_PROXIMITY -> {
                val nextProx = event.values.firstOrNull()
                currentProximity = nextProx
                val maxRange = proximitySensor?.maximumRange ?: 5f
                val isNearNow = nextProx != null && (nextProx < maxRange || nextProx == 0f)
                val luxNow = currentLux
                if (isNearNow && (luxNow == null || luxNow <= 10f)) {
                    shadowGuard.record(now, luxNow, isOccluded = true)
                }
                checkFacedownProgress(now)
                immediate = true
                reasonForUpdate = if (isContinuous) "실시간 근접 갱신" else _snapshot.value.lastTriggerReason
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val gx = event.values.getOrNull(0)
                val gy = event.values.getOrNull(1)
                val gz = event.values.getOrNull(2)
                currentGx = gx
                currentGy = gy
                currentGz = gz
                if (gx != null && gy != null && gz != null) {
                    trackMotion(gx, gy, gz)
                }
                checkFacedownProgress(now)
                reasonForUpdate = if (isContinuous) "실시간 자세 감지" else _snapshot.value.lastTriggerReason
            }
        }
        if (reasonForUpdate != null && (immediate || now - lastSensorUpdateDispatchElapsed >= 180L)) {
            lastSensorUpdateDispatchElapsed = now
            update(force = isContinuous, isSampling = true, triggerReason = reasonForUpdate)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    @Volatile private var lastContinuousUpdateMs = 0L

    private fun update(force: Boolean, isSampling: Boolean, triggerReason: String) {
        synchronized(updateLock) {
            val candidate = readCurrent(currentLux, currentProximity, isSampling, triggerReason)
            val current = _snapshot.value
            val now = android.os.SystemClock.elapsedRealtime()

            val isContinuous = continuousPostureClients > 0
            if (isContinuous) {
                // 실시간 감지 중에는 최소 200ms 스로틀링 적용 (초당 50~60회 방출로 인한 Compose 전체 리컴포지션 렉 방지)
                if (!force && now - lastContinuousUpdateMs < 200L) {
                    return
                }
                if (force || shouldPublishUpdate(current, candidate) || (now - lastContinuousUpdateMs >= 1000L) || current.isSampling != isSampling) {
                    lastContinuousUpdateMs = now
                    _snapshot.value = candidate
                }
                return
            }

            if (force || shouldPublishUpdate(current, candidate) || current.isSampling != isSampling) {
                _snapshot.value = candidate
            }
        }
    }

    private fun shouldPublishUpdate(old: AmbientSnapshot, new: AmbientSnapshot): Boolean {
        // 1. 센서 최초 감지 (대기 상태에서 첫 값이 들어온 경우)
        if (old.lux == null && new.lux != null) return true
        if (old.proximityDistanceCm == null && new.proximityDistanceCm != null) return true

        // 2. 가림/그림자 판정 여부 변경 (손/물체 가림 또는 그림자 상태 전환)
        if (old.isOccluded != new.isOccluded) return true
        if (old.isLikelyShadowInLitRoom != new.isLikelyShadowInLitRoom) return true

        // 3. 근접 상태 변경 (원거리 ↔ 근접)
        if (old.isNear != new.isNear) return true

        // 4. 환경 상태 판별 라벨 또는 세부 상태 변경
        if (old.stateLabel != new.stateLabel) return true
        if (old.userEnvironmentState != new.userEnvironmentState) return true
        if (old.bedtimePhase != new.bedtimePhase) return true
        if (old.posture != new.posture) return true
        if (old.isStationary != new.isStationary) return true
        if (old.bedtimeScore != new.bedtimeScore) return true
        if (old.isBedtimeCandidate != new.isBedtimeCandidate) return true
        if (old.isCharging != new.isCharging) return true
        if (old.isWifiConnected != new.isWifiConnected) return true
        val oldPitch = old.pitchDegrees ?: 0f
        val newPitch = new.pitchDegrees ?: 0f
        if (abs(newPitch - oldPitch) >= 2f) return true
        val oldRoll = old.rollDegrees ?: 0f
        val newRoll = new.rollDegrees ?: 0f
        if (abs(newRoll - oldRoll) >= 2f) return true

        // 5. 다크 모드 또는 화면 밝기 대폭 변경
        if (old.nightModeActive != new.nightModeActive) return true
        if (old.screenBrightness != new.screenBrightness &&
            abs((old.screenBrightness ?: 0) - (new.screenBrightness ?: 0)) >= 30
        ) return true

        // 6. 조도 센서: 판단이 바뀌지 않는 미세 변동(예: 2~5 lux 플리커링)은 초기값 유지
        val oldLux = old.lux
        val newLux = new.lux
        if (oldLux != null && newLux != null) {
            val diff = abs(newLux - oldLux)
            val relDiff = diff / max(oldLux, 1f)
            if (diff >= 30f && relDiff >= 0.5f) {
                return true
            }
        }

        return false
    }

    private fun readScreenBrightness(forceRefresh: Boolean = false): Int? {
        val now = android.os.SystemClock.elapsedRealtime()
        val existing = cachedScreenBrightness
        if (!forceRefresh && existing != null && now - lastBrightnessReadElapsed < 5_000L) {
            return existing
        }
        val fetched = try {
            Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        } catch (_: Exception) {
            existing
        }
        cachedScreenBrightness = fetched
        lastBrightnessReadElapsed = now
        return fetched
    }

    private fun readCurrent(
        lux: Float?,
        proximity: Float?,
        isSampling: Boolean,
        triggerReason: String
    ): AmbientSnapshot {
        val brightness = readScreenBrightness(forceRefresh = false)

        val nightModeFlags = appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val nightMode = nightModeFlags == Configuration.UI_MODE_NIGHT_YES

        val maxRange = proximitySensor?.maximumRange ?: 5f
        val isNear = proximity != null && (proximity < maxRange || proximity == 0f)
        val isOccluded = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isProximityOccluded(isNear, lux)

        val isBrightAmbient = lux != null && lux > 150f
        val isVeryBrightAmbient = lux != null && lux > 1000f
        val isDarkScreen = brightness != null && brightness <= com.example.itv.domain.coaching.ContextualPreInterventionPolicy.DARK_SCREEN_BRIGHTNESS_THRESHOLD
        val isBrightScreen = brightness != null && brightness > 180

        // 평소 추정 취침 시각 연계 계산 (이미 수면 완료 후 기상한 경우 전날 취침 경과를 초기화하고 다음 취침까지 남은 시간으로 전환)
        val nowWallMs = System.currentTimeMillis()
        val nowElapsedForShadow = android.os.SystemClock.elapsedRealtime()
        val zone = ZoneId.systemDefault()
        val lastSleep = com.example.itv.infrastructure.sleep.SleepWakeCycleStore.getLastCompletedSleep(appContext)

        val h = estimatedStartHour
        val m = estimatedStartMinute
        val hasBedtime = h != null && m != null
        val targetMinuteOfDay = if (hasBedtime) (h!! * 60 + m!!) else (23 * 60 + 30)
        val isLastSleepConfirmed = lastSleep?.source == "CONFIRMATION" || lastSleep?.source == "PRE_STAMP_CONFIRM"
        val estResolved = com.example.itv.domain.sleep.SleepWakeCyclePolicy.resolveEffectiveBedtimeDistance(
            nowWallMs = nowWallMs,
            targetMinuteOfDay = targetMinuteOfDay,
            zone = zone,
            lastSleepEndWallMs = lastSleep?.sleepEndWallMs,
            lastSleepDurationMs = lastSleep?.durationMs,
            lastSleepStartWallMs = lastSleep?.sleepStartWallMs,
            isUserConfirmed = isLastSleepConfirmed
        )
        val diffMinutes = estResolved.effectiveDiffMinutes

        val recStartH = recommendedStartHour
        val recStartM = recommendedStartMinute
        val recEndH = recommendedEndHour
        val recEndM = recommendedEndMinute
        val recResolved = if (recStartH != null && recStartM != null) {
            com.example.itv.domain.sleep.SleepWakeCyclePolicy.resolveEffectiveBedtimeDistance(
                nowWallMs = nowWallMs,
                targetMinuteOfDay = recStartH * 60 + recStartM,
                zone = zone,
                lastSleepEndWallMs = lastSleep?.sleepEndWallMs,
                lastSleepDurationMs = lastSleep?.durationMs,
                lastSleepStartWallMs = lastSleep?.sleepStartWallMs,
                isUserConfirmed = isLastSleepConfirmed
            )
        } else {
            null
        }
        val recDiffMinutes = recResolved?.effectiveDiffMinutes
        val hasWokenUp = estResolved.hasWokenUpForCycle || (recResolved?.hasWokenUpForCycle == true)
        val hasRecommendedBedtime = recStartH != null && recStartM != null && recDiffMinutes != null
        val hasActiveBedtime = hasRecommendedBedtime || hasBedtime
        val effectiveBedtimeDiffMinutes = recDiffMinutes ?: diffMinutes

        val isSkippedTonight = bedtimeCareSkippedTonight
        val bedtimePhase = when {
            isSkippedTonight -> BedtimePhase.ACTIVE_HOURS
            !hasActiveBedtime -> BedtimePhase.UNKNOWN
            hasWokenUp -> BedtimePhase.ACTIVE_HOURS
            effectiveBedtimeDiffMinutes in -60..-1 -> BedtimePhase.APPROACHING // 기준 취침 1시간 이내(60분)만 임박으로 인정 (2시간 전 등 먼 시간대는 일상 활동)
            effectiveBedtimeDiffMinutes in 0..com.example.itv.domain.sleep.SleepWakeCyclePolicy.MAX_POST_BEDTIME_MINUTES -> BedtimePhase.PAST_BEDTIME
            else -> BedtimePhase.ACTIVE_HOURS
        }

        val (posture, pitchRoll, postureExplain) = computePosture(
            currentGx, currentGy, currentGz,
            isNear, lux, isCurrentlyStationary
        )
        val isBedtimeTimeWindow = bedtimePhase == BedtimePhase.APPROACHING || bedtimePhase == BedtimePhase.PAST_BEDTIME
        val isLyingDown = posture == com.example.itv.domain.coaching.UserPosture.LYING_DOWN
        val isEveningOrNight = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isEveningOrNightHour(
            java.time.LocalTime.now().hour
        )
        val shadowAssessment = shadowGuard.evaluate(
            nowMs = nowElapsedForShadow,
            currentLux = lux,
            isOccluded = isOccluded,
            isBedtimeWindow = isBedtimeTimeWindow,
            isLyingDown = isLyingDown,
            isTestMode = false,
            isEveningOrNight = isEveningOrNight
        )
        val isLikelyShadow = shadowAssessment.isLikelyShadowInLitRoom
        val isDarkAmbient = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isEffectiveDarkRoom(
            ambientLux = lux,
            isOccluded = isOccluded,
            isLikelyShadow = isLikelyShadow,
            isBedtimeWindow = isBedtimeTimeWindow,
            isLyingDown = isLyingDown,
            isTestMode = false,
            isEveningOrNight = isEveningOrNight
        )

        val recRangeWidth = if (hasRecommendedBedtime && recEndH != null && recEndM != null) {
            val diff = ((recEndH * 60 + recEndM) - (recStartH!! * 60 + recStartM!!) + 1440) % 1440
            if (diff == 0) 60 else diff.coerceIn(30, 120)
        } else {
            60
        }
        val isInRecommendedWindow = hasRecommendedBedtime && effectiveBedtimeDiffMinutes in 0 until recRangeWidth
        val bedtimeKindLabel = if (hasRecommendedBedtime) "권장 취침 시간대" else "평소 추정 취침 시각"
        val bedtimeShortLabel = if (hasRecommendedBedtime) "권장 취침" else "평소 취침"
        val bedtimeText = when {
            hasRecommendedBedtime && recEndH != null && recEndM != null ->
                "%02d:%02d~%02d:%02d".format(recStartH, recStartM, recEndH, recEndM)
            hasRecommendedBedtime -> "%02d:%02d".format(recStartH, recStartM)
            hasBedtime -> "%02d:%02d".format(h, m)
            else -> "23:30(기준)"
        }
        val bedtimeDistanceText = when {
            effectiveBedtimeDiffMinutes < 0 -> {
                val remTotal = -effectiveBedtimeDiffMinutes
                val remH = remTotal / 60
                val remM = remTotal % 60
                if (remH > 0) "${remH}시간 ${remM}분 전" else "${remM}분 전"
            }
            isInRecommendedWindow -> {
                val remToEnd = recRangeWidth - effectiveBedtimeDiffMinutes
                "권장 구간 중 (마감 ${remToEnd}분 전)"
            }
            hasRecommendedBedtime -> {
                val pastEnd = effectiveBedtimeDiffMinutes - recRangeWidth
                if (pastEnd <= 0) {
                    "권장 마감 시각"
                } else {
                    val passedH = pastEnd / 60
                    val passedM = pastEnd % 60
                    if (passedH > 0) "마감 후 ${passedH}시간 ${passedM}분 경과" else "마감 후 ${passedM}분 경과"
                }
            }
            effectiveBedtimeDiffMinutes == 0 -> "지금이 취침 시각"
            else -> {
                val passedH = effectiveBedtimeDiffMinutes / 60
                val passedM = effectiveBedtimeDiffMinutes % 60
                if (passedH > 0) "${passedH}시간 ${passedM}분 경과" else "${passedM}분 경과"
            }
        }

        val (state, label, explanation) = when {
            // [CASE 0] 상단 센서 가림 (물체/손/침구류 차단)
            isOccluded -> {
                val detail = if (bedtimePhase == BedtimePhase.PAST_BEDTIME || bedtimePhase == BedtimePhase.APPROACHING) {
                    "취침 시간대($bedtimeShortLabel $bedtimeText, $bedtimeDistanceText)에 근접 센서(${proximity}cm)와 조도 센서가 동시에 가려져 있습니다. 스마트폰이 침대/이불에 엎어져 있거나 손으로 상단을 덮고 있을 가능성이 높습니다."
                } else {
                    "활동 시간대($bedtimeShortLabel ${bedtimeText}까지 $bedtimeDistanceText)이나 근접 센서가 근접 상태(${proximity}cm)이고 조도가 극도로 낮습니다(${lux?.toInt() ?: 0} lux). 손이나 물체에 의해 상단 센서가 가려져 있을 가능성이 높습니다."
                }
                Triple(
                    UserEnvironmentState.SENSOR_OCCLUDED,
                    "센서 가림 감지 (손/침구류 차단 의심)",
                    detail
                )
            }

            // 센서 대기 상태
            lux == null -> {
                Triple(
                    UserEnvironmentState.UNKNOWN,
                    "조도 센서 대기 중",
                    "센서 샘플링 대기 중이거나 측정값을 수신하는 중입니다. ($bedtimeKindLabel: $bedtimeText)"
                )
            }

            // [CASE 1] 기준 취침 시각(권장 우선, 추정 폴백)과 가깝거나 그 이후 (APPROACHING 또는 PAST_BEDTIME)
            bedtimePhase == BedtimePhase.APPROACHING || bedtimePhase == BedtimePhase.PAST_BEDTIME -> {
                val timePrefix = when {
                    isInRecommendedWindow ->
                        "$bedtimeKindLabel($bedtimeText) 안에 들어온 시간대입니다 ($bedtimeDistanceText)."
                    bedtimePhase == BedtimePhase.PAST_BEDTIME ->
                        "$bedtimeKindLabel($bedtimeText)을 $bedtimeDistanceText 넘긴 심야 시간대입니다."
                    else ->
                        "$bedtimeKindLabel($bedtimeText)이 ${bedtimeDistanceText}으로 임박한 취침 준비 시간대입니다."
                }

                when {
                    // 1-1. 어두운 방 + 어두운 화면 (취침 준비 / 수면 전 누워서 사용)
                    isDarkAmbient && isDarkScreen -> {
                        Triple(
                            UserEnvironmentState.PRE_SLEEP_REST,
                            "취침 전 수면 준비 상태 (어두운 조도 + 어두운 화면)",
                            "$timePrefix 방 조명을 끄고(조도 ${lux.toInt()} lux) 화면 밝기도 낮춘(${brightness}/255, ${if (nightMode) "다크모드 ON" else "다크모드 OFF"}) 상태로, 곧 잠자리에 들 준비 중일 가능성이 높습니다."
                        )
                    }
                    // 1-2. 어두운 방 + 보통/밝은 화면 (수면 지연 / 베드타임 프로크래스티네이션)
                    isDarkAmbient && !isDarkScreen -> {
                        Triple(
                            UserEnvironmentState.BEDTIME_DELAY_WATCH,
                            "취침 지연 과몰입 상태 (어두운 조명 + 밝은 화면 응시)",
                            "$timePrefix 불을 끈 어두운 방(조도 ${lux.toInt()} lux)에서 밝은 화면(${brightness}/255)을 계속 응시하고 있어, 눈 피로도 증가와 멜라토닌 분비 억제로 인한 수면 지연(취침 미루기) 위험이 큽니다."
                        )
                    }
                    // 1-3. 밝은 실내에서 머리/물체 그림자로 조도만 일시 하락
                    isLikelyShadow -> {
                        val peakTxt = shadowAssessment.recentPeakLux?.toInt()?.let { "${it} lux" } ?: "밝음"
                        val state = if (bedtimePhase == BedtimePhase.PAST_BEDTIME) {
                            UserEnvironmentState.NIGHT_ACTIVE
                        } else {
                            UserEnvironmentState.INDOOR_ACTIVE
                        }
                        Triple(
                            state,
                            "실내 조명·그림자 감지 (암실 오판정 방지)",
                            "$timePrefix 현재 조도(${lux.toInt()} lux)는 낮지만 최근 10분 내 실내 조명($peakTxt)이 감지되어 머리·그늘 가림으로 판단하고 암실 개입을 보류 중입니다."
                        )
                    }
                    // 1-4. 조명 켜짐 (취침 시간대이나 실내 불을 켜두고 활동 중)
                    else -> {
                        val state = if (bedtimePhase == BedtimePhase.PAST_BEDTIME) {
                            UserEnvironmentState.NIGHT_ACTIVE
                        } else {
                            UserEnvironmentState.INDOOR_ACTIVE
                        }
                        val title = if (bedtimePhase == BedtimePhase.PAST_BEDTIME) {
                            "야간 활동 유지 상태 (취침 시간 경과 · 실내 조명 켜짐)"
                        } else {
                            "취침 전 일상 활동 상태 (실내 조명 켜짐)"
                        }
                        Triple(
                            state,
                            title,
                            "$timePrefix 아직 실내 조명(조도 ${lux.toInt()} lux)이 켜져 있고 화면(${brightness ?: "-"} / 255)을 사용 중으로, 조명을 켜둔 채 정상적인 활동을 이어가고 있습니다."
                        )
                    }
                }
            }

            // [CASE 2] 기준 취침 시각과 멀 때 (ACTIVE_HOURS)
            else -> {
                val timePrefix = if (effectiveBedtimeDiffMinutes < 0) {
                    "$bedtimeKindLabel($bedtimeText)까지 아직 $bedtimeDistanceText 남아있는 일상 활동 시간대입니다."
                } else {
                    "$bedtimeKindLabel($bedtimeText)으로부터 $bedtimeDistanceText 지난 일상 활동 시간대입니다."
                }

                when {
                    // 2-1. 야외 / 매우 밝은 직사광선 환경
                    isVeryBrightAmbient && isBrightScreen -> {
                        Triple(
                            UserEnvironmentState.OUTDOOR_BRIGHT,
                            "야외 활동 상태 (직사광선/밝은 야외 + 고화면 밝기)",
                            "$timePrefix 주변 조도가 매우 밝은(${lux.toInt()} lux) 야외 환경이며, 화면 밝기(${brightness}/255)도 높아 활발한 야외 활동 상태입니다."
                        )
                    }
                    // 2-2. 주간 / 밝은 실내 환경
                    isBrightAmbient -> {
                        Triple(
                            UserEnvironmentState.INDOOR_ACTIVE,
                            "주간/밝은 실내 활동 상태 (밝은 조도 + 활동형 화면)",
                            "$timePrefix 주변 환경이 밝고(${lux.toInt()} lux) 화면도 적정 밝기(${brightness ?: "-"} / 255)인 정상적인 주간 활동 상태입니다."
                        )
                    }
                    // 2-3. 밝은 실내에서 머리/책상 그림자로 조도만 일시 하락
                    isLikelyShadow -> {
                        val peakTxt = shadowAssessment.recentPeakLux?.toInt()?.let { "${it} lux" } ?: "밝음"
                        Triple(
                            UserEnvironmentState.INDOOR_ACTIVE,
                            "실내 일상 활동 상태 (그림자 감지 · 암실 제외)",
                            "$timePrefix 현재 조도(${lux.toInt()} lux)는 낮지만 최근 실내 조명($peakTxt) 이력이 있어 머리·책상 그림자로 판단했습니다."
                        )
                    }
                    // 2-4. 보통 실내 조명 환경
                    !isDarkAmbient -> {
                        Triple(
                            UserEnvironmentState.INDOOR_ACTIVE,
                            "실내 일상 활동 상태 (실내 조명 + 일반 화면)",
                            "$timePrefix 실내 조명 조도(${lux.toInt()} lux) 환경에서 일반적인 화면 밝기(${brightness ?: "-"} / 255, ${if (nightMode) "다크모드 ON" else "다크모드 OFF"})로 활동 중인 상태입니다."
                        )
                    }
                    // 2-5. 활동 시간대이나 어두운 실내 (암실 시청)
                    !isDarkScreen -> {
                        Triple(
                            UserEnvironmentState.INDOOR_DARK_ACTIVE,
                            "활동 시간대 암실 시청 상태 (어두운 실내 + 밝은 화면 응시)",
                            "$timePrefix 주변 조명이 어두우나(${lux.toInt()} lux) 밝은 화면(${brightness}/255)을 응시하고 있어 눈 피로도가 증가할 수 있습니다."
                        )
                    }
                    // 2-6. 활동 시간대 어두운 실내 절전
                    else -> {
                        Triple(
                            UserEnvironmentState.INDOOR_DARK_ACTIVE,
                            "활동 시간대 암실 절전 상태 (어두운 실내 + 어두운 화면)",
                            "$timePrefix 어두운 실내 공간(조도 ${lux.toInt()} lux)에서 화면 밝기를 낮추어(${brightness}/255) 사용 중인 절전 활동 상태입니다."
                        )
                    }
                }
            }
        }

        // 배터리 소모 0을 위해 시간대가 취침 시간대(임박/경과)에 진입했을 때만 1회성 소프트 맥락 조회
        val isLikelyNight = isBedtimeTimeWindow

        var isCharging: Boolean? = null
        var isWifi: Boolean? = null

        if (isLikelyNight) {
            val nowElapsed = android.os.SystemClock.elapsedRealtime()
            if (cachedIsCharging == null || cachedIsWifi == null || nowElapsed - lastNightContextFetchElapsed >= 15_000L) {
                try {
                    val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
                    cachedIsCharging = plugged == BatteryManager.BATTERY_PLUGGED_AC ||
                        plugged == BatteryManager.BATTERY_PLUGGED_USB ||
                        plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS
                } catch (_: Exception) {}

                try {
                    val cm = appContext.getSystemService(ConnectivityManager::class.java)
                    val activeNetwork = cm?.activeNetwork
                    val caps = cm?.getNetworkCapabilities(activeNetwork)
                    cachedIsWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                } catch (_: Exception) {}

                lastNightContextFetchElapsed = nowElapsed
            }
            isCharging = cachedIsCharging
            isWifi = cachedIsWifi
        }

        // 취침 확신도 점수 계산 (100점 만점)
        // 취침 케어는 '평소 취침 시각 전후에 불을 끈 어두운 방에서 잠에 들지 못하고 사용하는 수면 지연(베드타임 프로크래스티네이션)'을 방지하기 위함입니다.
        // 불을 켜고 생활 중인 경우(lux > 20f)에는 취침 개입 대상이 아니므로 조도 가중치를 엄격하게 반영하고,
        // 어두운 방(isDarkAmbient) 상태에서만 취침 확신도 후보(isBedtimeCandidate)로 인정합니다.
        // D안: 불규칙 수면 패턴(취침 편차 > 60분)이고 수동 지정/1회 변경이 없을 때는 시각 가중치를 낮추고 어두운 방·누운 자세 중심 가중치로 자동 전환합니다.
        val isIrregularEnvFocus = irregularBedtimePattern && !hasManualBedtimeOrOverride
        var score = 0
        val breakdownList = mutableListOf<String>()

        if (isSkippedTonight) {
            breakdownList.add("오늘 취침 케어 쉬기 적용 중")
        } else {
            // 1) 시간대 (규칙적: 최대 40점 / 불규칙 환경 중심: 최대 25점)
            when (bedtimePhase) {
                BedtimePhase.PAST_BEDTIME -> {
                    val pts = if (isIrregularEnvFocus) 25 else 40
                    score += pts
                    breakdownList.add(if (isIrregularEnvFocus) "심야·불규칙완화(+$pts)" else "심야취침(+$pts)")
                }
                BedtimePhase.APPROACHING -> {
                    val pts = if (isIrregularEnvFocus) 15 else 30
                    score += pts
                    breakdownList.add(if (isIrregularEnvFocus) "임박·불규칙완화(+$pts)" else "취침1시간내(+$pts)")
                }
                else -> {}
            }

            // 2) 암실/조도 (최대 30점): 그림자가 아닌 실질 암실(취침·누움 ≤ 8 lx) 환경에서만 가점
            if (lux != null && isDarkAmbient && !isLikelyShadow) {
                when {
                    lux <= 3f -> {
                        score += 30
                        breakdownList.add("완전암실(+30)")
                    }
                    lux <= com.example.itv.domain.coaching.ContextualPreInterventionPolicy.SHADOW_SAFE_DARK_LUX_BEDTIME -> {
                        score += 25
                        breakdownList.add("어두운방(+25)")
                    }
                }
            }

            // 3) 자세 (누움: 기본 15점, 불규칙 패턴 환경 중심 모드에서는 20점)
            if (posture == com.example.itv.domain.coaching.UserPosture.LYING_DOWN) {
                val posturePts = if (isIrregularEnvFocus) 20 else 15
                score += posturePts
                breakdownList.add("누운자세(+$posturePts)")
            }

            // 4) 정지 상태 (가만히 있음 최대 5점)
            if (isCurrentlyStationary) {
                score += 5
                breakdownList.add("정지상태(+5)")
            }

            // 5) [보조 소프트 맥락] 충전 중 (+5점)
            if (isCharging == true) {
                score += 5
                breakdownList.add("충전중(+5)")
            }

            // 6) [보조 소프트 맥락] Wi-Fi 연결 (+5점)
            if (isWifi == true) {
                score += 5
                breakdownList.add("Wi-Fi(+5)")
            }
        }

        val bedtimeScore = score.coerceIn(0, 100)
        // 불을 켜고 생활 중이거나 그림자 의심 상태, 오늘 밤 쉬기 적용, 또는 취침 1시간 이전(ACTIVE_HOURS)인 경우에는 절대 취침 후보로 인정하지 않음
        val isBedtimeCandidate = !isSkippedTonight && isDarkAmbient && !isLikelyShadow && isBedtimeTimeWindow && bedtimeScore >= 60
        val bedtimeScoreBreakdown = if (breakdownList.isEmpty()) "점수 없음 (0점)" else breakdownList.joinToString(" · ")

        return AmbientSnapshot(
            lux = lux,
            proximityDistanceCm = proximity,
            proximityMaxRangeCm = proximitySensor?.maximumRange,
            isNear = isNear,
            isOccluded = isOccluded,
            screenBrightness = brightness,
            nightModeActive = nightMode,
            stateLabel = label,
            explanation = explanation,
            isSampling = isSampling,
            lastTriggerReason = triggerReason,
            estimatedBedtimeHour = h,
            estimatedBedtimeMinute = m,
            recommendedBedtimeStartHour = recStartH,
            recommendedBedtimeStartMinute = recStartM,
            recommendedBedtimeEndHour = recEndH,
            recommendedBedtimeEndMinute = recEndM,
            recommendedBedtimeDistanceMinutes = if (isSkippedTonight) null else recDiffMinutes,
            bedtimeDistanceMinutes = if (isSkippedTonight) null else diffMinutes,
            bedtimePhase = if (isSkippedTonight) BedtimePhase.ACTIVE_HOURS else bedtimePhase,
            userEnvironmentState = state,
            estimatedBedtimeSource = (estimatedSource as String?).orEmpty().ifEmpty { "미측정" },
            posture = posture,
            pitchDegrees = pitchRoll.first,
            rollDegrees = pitchRoll.second,
            gravityZ = currentGz,
            postureExplanation = postureExplain,
            isStationary = isCurrentlyStationary,
            isCharging = isCharging,
            isWifiConnected = isWifi,
            bedtimeScore = bedtimeScore,
            isBedtimeCandidate = isBedtimeCandidate,
            bedtimeScoreBreakdown = bedtimeScoreBreakdown,
            hasWokenUpFromSleep = hasWokenUp,
            isLikelyShadowInLitRoom = isLikelyShadow,
            recentPeakLux = shadowAssessment.recentPeakLux,
            isEffectiveDarkRoom = isDarkAmbient,
            isIrregularBedtimePattern = isIrregularEnvFocus,
            bedtimeSpreadMinutes = bedtimeSpreadMinutes,
            tonightOverrideLabel = tonightOverrideLabel,
            isBedtimeCareSkippedTonight = isSkippedTonight
        )
    }

    private fun computePosture(
        gx: Float?,
        gy: Float?,
        gz: Float?,
        isNear: Boolean,
        lux: Float?,
        isStationary: Boolean
    ): Triple<com.example.itv.domain.coaching.UserPosture, Pair<Float?, Float?>, String> {
        if (gx == null || gy == null || gz == null) {
            if ((isNear && (lux != null && lux <= 1.5f)) || (lux != null && lux <= 0.1f)) {
                return Triple(
                    com.example.itv.domain.coaching.UserPosture.FACEDOWN,
                    Pair(null, null),
                    "화면이 엎어져 있습니다 (조도 센서 차단 감지)"
                )
            }
            return Triple(
                com.example.itv.domain.coaching.UserPosture.UNKNOWN,
                Pair(null, null),
                "자세 판별 중 (중력 센서 대기)"
            )
        }

        val gMag = kotlin.math.sqrt((gx * gx + gy * gy + gz * gz).toDouble()).toFloat().coerceAtLeast(0.1f)

        // Pitch: 스마트폰 전면 거치 각도 (수평 0° ~ 수직 90°)
        // 세운 방향일수록 gy가 양수로 증가: arcsin(gy / |g|) -> 0°(바닥 평평) ~ 90°(직립)
        val pitch = Math.toDegrees(kotlin.math.asin((gy / gMag).coerceIn(-1f, 1f).toDouble())).toFloat()

        // Roll: 좌우 기울기 (-180° ~ +180°)
        // 바로 세움 = ~0°, 오른쪽 기울임 = +, 왼쪽 기울임 = -, 뒤집어 엎음 = ±180°
        val roll = Math.toDegrees(kotlin.math.atan2(gx.toDouble(), gz.toDouble())).toFloat()
        val absRoll = abs(roll)

        val screenInteractive = powerManager?.isInteractive ?: isScreenOn
        val isPitchBlack = lux != null && lux <= 0.8f
        val isFlatResting = gz < -8.5f && abs(gy) < 2.5f && abs(gx) < 2.5f

        val postureTriple = when {
            // 1. 스마트폰 화면 하향 각도 (Z축 음수 또는 반전 135° 이상)
            // -> 바닥/침대에 엎어둔 것인지 vs 얼굴 위로 들고 시청 중인 것인지 조도/근접/화면상태로 정밀 분기
            gz < -2.5f || (gz < -1.5f && absRoll > 135f && abs(gy) < 6.5f) -> {
                val isTrulyFacedown = when {
                    // 화면 꺼짐: 미션 중 화면을 끄고 실제로 바닥을 향해 엎어둔 각도만 인정
                    !screenInteractive -> gz <= -6.5f && abs(gy) < 6.0f
                    // 근접 센서가 밀착 가림 (침구류/베개/바닥) + 하향 각도
                    isNear && gz <= -6.0f && abs(gy) < 6.5f && (isPitchBlack || gz < -6.5f) -> true
                    // 조도 0 lux 차단 및 바닥 수평 거치
                    isPitchBlack && isFlatResting -> true
                    isPitchBlack && gz < -6.5f && absRoll > 150f && abs(gy) < 3.5f -> true
                    else -> false
                }

                if (isTrulyFacedown) {
                    Triple(
                        com.example.itv.domain.coaching.UserPosture.FACEDOWN,
                        Pair(pitch, roll),
                        "화면이 바닥에 엎어져 있습니다 (조도 차단 %.1f lux · Z축 %.1f m/s²). 강한 개입 차단 조건 충족.".format(lux ?: 0f, gz)
                    )
                } else {
                    // 화면이 켜져 있고 조도가 유입되거나 근접 센서가 열려 있는 경우:
                    // 얼굴 위로 스마트폰을 들고 있는 고하중 오버헤드 각도
                    Triple(
                        com.example.itv.domain.coaching.UserPosture.LYING_DOWN,
                        Pair(pitch, roll),
                        "얼굴 위로 폰을 들고 시청 중 (전면 %.0f° · 팔·목 근육 피로 누적 각도). 목·어깨 이완 필요.".format(pitch)
                    )
                }
            }

            // 2. 테이블/거치대 고정 각도 (TABLE_OR_DESK)
            // 특징: 기기가 미세 떨림 없이 완전 정지(isStationary) 상태
            isStationary && (
                (gz > 7.5f && pitch < 25f && absRoll < 30f) ||
                (pitch in 25f..85f && absRoll < 30f) ||
                (absRoll in 65f..115f && pitch < 35f)
            ) -> {
                val modeDesc = when {
                    absRoll in 65f..115f -> "가로 모드 거치"
                    gz > 7.5f && pitch < 25f -> "테이블 수평 내려놓음"
                    else -> "거치대에 세워둠"
                }
                Triple(
                    com.example.itv.domain.coaching.UserPosture.TABLE_OR_DESK,
                    Pair(pitch, roll),
                    "테이블 거치 상태 ($modeDesc · 고정 응시). 장시간 고개 숙임과 식사 중 시청에 주의하세요."
                )
            }

            // 3. 수평/하향 각도 (LYING_DOWN: 경추 고하중 거북목 각도)
            // 전면 거치 각도가 22° 미만으로 낮아 고개를 아래로 깊게 떨구거나 누워 올려다보는 각도
            pitch < 22f && gz > 5.5f -> {
                Triple(
                    com.example.itv.domain.coaching.UserPosture.LYING_DOWN,
                    Pair(pitch, roll),
                    "스마트폰이 수평으로 눕혀져 있어(전면 %.0f°) 목(경추)에 최대 27kg 하중이 실리는 각도입니다. 턱 당기기 스트레칭을 권유합니다.".format(pitch)
                )
            }

            // 4. 좌우 비대칭 기울임 파지 (한쪽으로 기울여 쥠)
            absRoll > 40f && pitch < 55f -> {
                Triple(
                    com.example.itv.domain.coaching.UserPosture.SITTING_OR_STANDING,
                    Pair(pitch, roll),
                    "스마트폰이 좌우로 기울어져 있어(기울기 %.0f°) 척추와 어깨 좌우 불균형이 발생할 수 있는 각도입니다. 어깨와 허리 스트레칭을 권유합니다.".format(roll)
                )
            }

            // 5. 정면 파지 시청 (SITTING_OR_STANDING)
            // 전면 거치 각도가 22°~88° 사이인 일반적인 파지 상태
            pitch in 22f..88f && absRoll <= 40f && gz > -3.5f -> {
                Triple(
                    com.example.itv.domain.coaching.UserPosture.SITTING_OR_STANDING,
                    Pair(pitch, roll),
                    "균형 잡힌 파지 각도(전면 %.0f°, 좌우 %.0f°)입니다. 다만 장시간 고정 시 목·어깨가 굳으므로 가벼운 스트레칭을 권유합니다.".format(pitch, roll)
                )
            }

            // Fallbacks:
            pitch >= 20f && gz > -2.0f -> {
                Triple(
                    com.example.itv.domain.coaching.UserPosture.SITTING_OR_STANDING,
                    Pair(pitch, roll),
                    "정면 파지 각도(전면 %.0f°)입니다. 가벼운 스트레칭을 권유합니다.".format(pitch)
                )
            }
            gz > 6.0f -> {
                Triple(
                    com.example.itv.domain.coaching.UserPosture.LYING_DOWN,
                    Pair(pitch, roll),
                    "수평에 가까운 각도(전면 %.0f°)로 경추 부담이 큽니다. 목 스트레칭을 권유합니다.".format(pitch)
                )
            }
            else -> {
                Triple(
                    com.example.itv.domain.coaching.UserPosture.UNKNOWN,
                    Pair(pitch, roll),
                    "각도 측정 중 (전면 %.0f°, 좌우 %.0f°)".format(pitch, roll)
                )
            }
        }

        return postureTriple
    }
}
