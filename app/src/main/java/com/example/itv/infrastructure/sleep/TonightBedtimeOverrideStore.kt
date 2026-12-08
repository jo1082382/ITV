package com.example.itv.infrastructure.sleep

import android.content.Context
import com.example.itv.domain.sleep.TonightBedtimeOverride
import com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy
import com.example.itv.domain.sleep.TonightOverrideKind
import com.example.itv.domain.sleep.TonightOverrideSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 오늘 밤 1회성 취침 일정 변경(B/A/C안) 및 최근 35일 변경·약속 이력을 저장합니다.
 * - 현재 주기(`nightDateIso == resolveNightDate(now)`)의 변경만 실시간 개입·가이드에 적용되어
 *   다음 수면 주기가 되면 자동으로 평소 패턴으로 복귀합니다.
 * - 이력은 최근 35일분 유지되어 다음 날 `CalendarHealthLoader`에서 A안 사후 악용 검증 및
 *   B/C안 감점 면제 정산에 정확히 반영됩니다.
 */
object TonightBedtimeOverrideStore {

    private const val PREFS_NAME = "itv_tonight_bedtime_override"
    private const val KEY_HISTORY_JSON = "override_history_json"
    private const val KEY_AUTO_SYNC_ALARM = "auto_sync_system_alarm"
    private const val KEY_DEBUG_FORCE_IRREGULAR = "debug_force_irregular" // -1=off/auto, 0=regular, 1=irregular
    private const val MAX_HISTORY_DAYS = 35L

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getActiveOverride(
        context: Context,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
    ): TonightBedtimeOverride? {
        val nightDate = TonightBedtimeSchedulePolicy.resolveNightDate(now)
        return getOverrideForNightDate(context, nightDate)
    }

    @Synchronized
    fun getOverrideForNightDate(
        context: Context,
        nightDate: LocalDate
    ): TonightBedtimeOverride? {
        val raw = prefs(context).getString(KEY_HISTORY_JSON, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val entry = root.optJSONObject(nightDate.toString()) ?: return@runCatching null
            parseEntry(nightDate.toString(), entry)
        }.getOrNull()
    }

    @Synchronized
    fun setOverride(
        context: Context,
        override: TonightBedtimeOverride,
        refreshObservers: Boolean = true
    ) {
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        val root = runCatching {
            p.getString(KEY_HISTORY_JSON, null)?.let { JSONObject(it) } ?: JSONObject()
        }.getOrDefault(JSONObject())

        root.put(override.nightDateIso, toJson(override))
        pruneOldEntries(root, LocalDate.now())
        p.edit().putString(KEY_HISTORY_JSON, root.toString()).apply()
        bumpRevisionAndNotify(appCtx, refreshObservers)
    }

    @Synchronized
    fun clearActiveOverride(
        context: Context,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
        refreshObservers: Boolean = true
    ) {
        val nightDate = TonightBedtimeSchedulePolicy.resolveNightDate(now)
        clearOverrideForNightDate(context, nightDate, refreshObservers)
    }

    @Synchronized
    fun clearOverrideForNightDate(
        context: Context,
        nightDate: LocalDate,
        refreshObservers: Boolean = true
    ) {
        val appCtx = context.applicationContext
        val p = prefs(appCtx)
        val raw = p.getString(KEY_HISTORY_JSON, null) ?: return
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (root.remove(nightDate.toString()) != null) {
            p.edit().putString(KEY_HISTORY_JSON, root.toString()).apply()
            bumpRevisionAndNotify(appCtx, refreshObservers)
        }
    }

    /**
     * 기기 기상 알람 자동 연동 여부 (기본값 ON).
     * 유효한 기상 알람(04:00~13:00)이 감지되면 알람을 최우선 기준으로 추천·권장 취침을 산출하며,
     * 감지된 알람이 없거나 사용자가 명시적으로 해제한 경우 평소 수집 패턴 → 목표 설정 순으로 폴백합니다.
     */
    fun isAutoSyncAlarmEnabled(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_AUTO_SYNC_ALARM, true)
    }

    fun setAutoSyncAlarmEnabled(
        context: Context,
        enabled: Boolean,
        refreshObservers: Boolean = true
    ) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit().putBoolean(KEY_AUTO_SYNC_ALARM, enabled).apply()
        bumpRevisionAndNotify(appCtx, refreshObservers)
    }

    /**
     * 테스트 탭 전용: D안 불규칙 수면 패턴 시뮬레이션 강제 설정.
     * - `null`: 실제 최근 수면 편차 사용
     * - `true`: 불규칙 패턴 강제 활성화
     * - `false`: 규칙적 패턴 강제 활성화
     */
    fun getDebugForceIrregular(context: Context): Boolean? {
        return when (prefs(context).getInt(KEY_DEBUG_FORCE_IRREGULAR, -1)) {
            1 -> true
            0 -> false
            else -> null
        }
    }

    fun setDebugForceIrregular(
        context: Context,
        value: Boolean?,
        refreshObservers: Boolean = true
    ) {
        val appCtx = context.applicationContext
        val encoded = when (value) {
            true -> 1
            false -> 0
            null -> -1
        }
        prefs(appCtx).edit().putInt(KEY_DEBUG_FORCE_IRREGULAR, encoded).apply()
        bumpRevisionAndNotify(appCtx, refreshObservers)
    }

    @Synchronized
    fun clearAll(context: Context) {
        val appCtx = context.applicationContext
        prefs(appCtx).edit().clear().apply()
        bumpRevisionAndNotify(appCtx, refreshObservers = true)
    }

    private fun bumpRevisionAndNotify(appCtx: Context, refreshObservers: Boolean) {
        _revision.value = _revision.value + 1L
        if (refreshObservers) {
            runCatching {
                com.example.itv.infrastructure.storage.CalendarHealthLoader.clearCache()
            }
            runCatching {
                com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                    .getInstance(appCtx)
                    .refreshBedtimeEstimates()
            }
        }
    }

    private fun toJson(override: TonightBedtimeOverride): JSONObject {
        return JSONObject().apply {
            put("kind", override.kind.name)
            put("source", override.source.name)
            put("shiftMinutes", override.shiftMinutes)
            if (override.customWakeHour != null) put("customWakeHour", override.customWakeHour)
            if (override.customWakeMinute != null) put("customWakeMinute", override.customWakeMinute)
            if (override.baselineExpectedWakeMinute != null) {
                put("baselineExpectedWakeMinute", override.baselineExpectedWakeMinute)
            }
            put("createdAtWallMs", override.createdAtWallMs)
        }
    }

    private fun parseEntry(nightDateIso: String, obj: JSONObject): TonightBedtimeOverride? {
        val kind = runCatching { TonightOverrideKind.valueOf(obj.optString("kind")) }.getOrNull() ?: return null
        val source = runCatching { TonightOverrideSource.valueOf(obj.optString("source")) }.getOrNull() ?: return null
        return TonightBedtimeOverride(
            nightDateIso = nightDateIso,
            kind = kind,
            source = source,
            shiftMinutes = obj.optInt("shiftMinutes", 0),
            customWakeHour = if (obj.has("customWakeHour")) obj.optInt("customWakeHour") else null,
            customWakeMinute = if (obj.has("customWakeMinute")) obj.optInt("customWakeMinute") else null,
            baselineExpectedWakeMinute = if (obj.has("baselineExpectedWakeMinute")) obj.optInt("baselineExpectedWakeMinute") else null,
            createdAtWallMs = obj.optLong("createdAtWallMs", 0L)
        )
    }

    private fun pruneOldEntries(root: JSONObject, today: LocalDate) {
        val cutoff = today.minusDays(MAX_HISTORY_DAYS)
        val keysToRemove = mutableListOf<String>()
        val iter = root.keys()
        while (iter.hasNext()) {
            val key = iter.next()
            val d = runCatching { LocalDate.parse(key) }.getOrNull()
            if (d == null || d.isBefore(cutoff)) {
                keysToRemove.add(key)
            }
        }
        keysToRemove.forEach { root.remove(it) }
    }
}
