package com.example.itv.infrastructure.sleep

import android.app.AlarmManager
import android.content.Context
import com.example.itv.domain.sleep.SystemAlarmEvaluation
import com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZoneId
import java.time.ZonedDateTime

data class RawOsAlarmInfo(
    val triggerTimeWallMs: Long?,
    val creatorPackage: String?
)

data class MockWakeAlarm(
    val hour: Int,
    val minute: Int,
    val packageName: String = "com.test.mock.alarm"
)

data class SystemWakeAlarmSnapshot(
    val rawOsAlarm: RawOsAlarmInfo,
    val mockAlarm: MockWakeAlarm?,
    val evaluation: SystemAlarmEvaluation
)

/**
 * C안: Android OS의 다음 알람 시계(`AlarmManager.getNextAlarmClock()`)를 권한 없이 안전하게 조회합니다.
 * - 테스트 탭에서 기기 알람을 바꾸지 않고도 즉시 검증할 수 있도록 Mock 알람 주입 기능을 함께 제공합니다.
 */
object SystemWakeAlarmReader {

    private const val PREFS_NAME = "itv_system_wake_alarm_mock"
    private const val KEY_MOCK_ENABLED = "mock_enabled"
    private const val KEY_MOCK_HOUR = "mock_hour"
    private const val KEY_MOCK_MINUTE = "mock_minute"
    private const val KEY_MOCK_PACKAGE = "mock_package"

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun readRawOsNextAlarm(context: Context): RawOsAlarmInfo {
        return runCatching {
            val am = context.applicationContext.getSystemService(AlarmManager::class.java)
            val info = am?.nextAlarmClock
            RawOsAlarmInfo(
                triggerTimeWallMs = info?.triggerTime,
                creatorPackage = runCatching { info?.showIntent?.creatorPackage }.getOrNull()
            )
        }.getOrDefault(RawOsAlarmInfo(null, null))
    }

    fun getMockAlarm(context: Context): MockWakeAlarm? {
        val p = prefs(context)
        if (!p.getBoolean(KEY_MOCK_ENABLED, false)) return null
        val h = p.getInt(KEY_MOCK_HOUR, -1)
        val m = p.getInt(KEY_MOCK_MINUTE, -1)
        if (h !in 0..23 || m !in 0..59) return null
        val pkg = p.getString(KEY_MOCK_PACKAGE, "com.test.mock.alarm") ?: "com.test.mock.alarm"
        return MockWakeAlarm(h, m, pkg)
    }

    fun setMockAlarm(
        context: Context,
        hour: Int,
        minute: Int,
        packageName: String = "com.test.mock.alarm"
    ) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit()
            .putBoolean(KEY_MOCK_ENABLED, true)
            .putInt(KEY_MOCK_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_MOCK_MINUTE, minute.coerceIn(0, 59))
            .putString(KEY_MOCK_PACKAGE, packageName)
            .apply()
        notifyUpdated(appCtx)
    }

    fun clearMockAlarm(context: Context) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit().clear().apply()
        notifyUpdated(appCtx)
    }

    /**
     * 현재 OS 알람(또는 테스트 Mock 알람)을 조회하고,
     * [TonightBedtimeSchedulePolicy.evaluateSystemWakeAlarm]으로 기상 알람 유효성 및 조정 필요 여부를 판정합니다.
     */
    fun readAlarmSnapshot(
        context: Context,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
        usualExpectedWakeHour: Int,
        usualExpectedWakeMinute: Int
    ): SystemWakeAlarmSnapshot {
        val rawOs = readRawOsNextAlarm(context)
        val mock = getMockAlarm(context)

        val effectiveTriggerMs: Long?
        val effectivePkg: String?
        val isMocked: Boolean

        if (mock != null) {
            isMocked = true
            effectivePkg = mock.packageName
            val wakeDate = TonightBedtimeSchedulePolicy.resolveWakeDate(now)
            var mockZdt = wakeDate.atTime(mock.hour, mock.minute).atZone(now.zone)
            // 만약 현재 시각보다 이전이면(예: 09:00에 07:00 목 알람 테스트) 다음 날로 넘기지 않고
            // 테스트 편의를 위해 최소 1분 미래로 보정하되, 기상창구(04~13시) 밖 테스트(예: 15:00)는 그대로 유지
            if (!mockZdt.isAfter(now)) {
                val todayCandidate = now.toLocalDate().atTime(mock.hour, mock.minute).atZone(now.zone)
                mockZdt = if (todayCandidate.isAfter(now)) {
                    todayCandidate
                } else {
                    now.toLocalDate().plusDays(1).atTime(mock.hour, mock.minute).atZone(now.zone)
                }
            }
            effectiveTriggerMs = mockZdt.toInstant().toEpochMilli()
        } else {
            isMocked = false
            effectiveTriggerMs = rawOs.triggerTimeWallMs
            effectivePkg = rawOs.creatorPackage
        }

        val evaluation = TonightBedtimeSchedulePolicy.evaluateSystemWakeAlarm(
            triggerTimeWallMs = effectiveTriggerMs,
            creatorPackage = effectivePkg,
            now = now,
            usualExpectedWakeHour = usualExpectedWakeHour,
            usualExpectedWakeMinute = usualExpectedWakeMinute,
            isMocked = isMocked
        )

        return SystemWakeAlarmSnapshot(
            rawOsAlarm = rawOs,
            mockAlarm = mock,
            evaluation = evaluation
        )
    }

    private fun notifyUpdated(appCtx: Context) {
        _revision.value = _revision.value + 1L
        runCatching {
            com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                .getInstance(appCtx)
                .refreshBedtimeEstimates()
        }
    }
}
