package com.example.itv.domain.sleep

import com.example.itv.domain.records.SleepSummaryPolicy
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs

/**
 * 1회성 오늘 밤 취침 일정 변경 방식.
 * 다음 수면 주기(다음날 정오 이후)로 넘어가면 자동으로 만료되어 평소 패턴으로 복귀합니다.
 */
enum class TonightOverrideKind {
    /** 평소 추정·권장 취침 및 예상 기상 시각을 지정 분(+60/+120 등)만큼 뒤로 이동 */
    SHIFT_MINUTES,

    /** 내일 예상 기상 시각을 직접(또는 OS 알람으로) 지정하여 권장 취침 구간(기상-8h~7h)을 재계산 */
    CUSTOM_WAKE_TIME,

    /** 오늘 밤 취침 전용 개입(취침 3분기 케어·취침 사전 개입)만 쉬기 (일반 숏폼 과몰입 코칭은 유지) */
    SKIP_TONIGHT
}

/**
 * 1회성 오늘 밤 취침 일정 변경의 출처.
 * - [SLEEP_TAB]: B안 — 취침 탭 "오늘 밤 취침 가이드"에서 사용자가 선제적으로 조정
 * - [INTERVENTION_PROMISE]: A안 — 취침 개입 중 "내일 늦게 일어나요" 선택 (익일 실제 수면 시간 사후 검증 대상)
 * - [SYSTEM_ALARM]: C안 — OS 알람(AlarmManager.getNextAlarmClock) 연동 적용
 */
enum class TonightOverrideSource {
    SLEEP_TAB,
    INTERVENTION_PROMISE,
    SYSTEM_ALARM
}

data class TonightBedtimeOverride(
    val nightDateIso: String,
    val kind: TonightOverrideKind,
    val source: TonightOverrideSource,
    val shiftMinutes: Int = 0,
    val customWakeHour: Int? = null,
    val customWakeMinute: Int? = null,
    val baselineExpectedWakeMinute: Int? = null,
    val createdAtWallMs: Long = 0L
) {
    fun isActiveFor(now: ZonedDateTime): Boolean {
        return nightDateIso == TonightBedtimeSchedulePolicy.resolveNightDate(now).toString()
    }

    fun shortLabel(): String = when (kind) {
        TonightOverrideKind.SHIFT_MINUTES -> {
            val h = shiftMinutes / 60
            val m = shiftMinutes % 60
            when {
                h > 0 && m > 0 -> "+${h}시간 ${m}분"
                h > 0 -> "+${h}시간"
                else -> "+${shiftMinutes}분"
            }
        }
        TonightOverrideKind.CUSTOM_WAKE_TIME -> {
            val h = (customWakeHour ?: 8).coerceIn(0, 23)
            val m = (customWakeMinute ?: 0).coerceIn(0, 59)
            val prefix = if (source == TonightOverrideSource.SYSTEM_ALARM) "알람 " else "기상 "
            "$prefix%02d:%02d".format(h, m)
        }
        TonightOverrideKind.SKIP_TONIGHT -> "오늘 취침 케어 쉬기"
    }
}

internal enum class BedtimeBaseSource {
    /** 코칭 설정에서 사용자가 직접 고정 지정한 평소 취침 시각 */
    CUSTOM_BEDTIME,

    /** 수면 기록에서 수집된 요일별/평균 취침·기상 패턴 */
    COLLECTED_SLEEP,

    /** 목표 설정 탭의 취침 목표 시각 */
    BEDTIME_GOAL,

    /** 아직 기록/목표가 없을 때 사용하는 기본 기준 시각 (23:30) */
    DEFAULT_FALLBACK
}

internal data class ResolvedBaseBedtime(
    val target: SleepSummaryPolicy.AdaptiveBedtimeTarget,
    val baseSource: BedtimeBaseSource
)

internal data class EffectiveBedtimeTarget(
    val target: SleepSummaryPolicy.AdaptiveBedtimeTarget,
    val isOverridden: Boolean,
    val isBedtimeCareSkipped: Boolean,
    val activeOverride: TonightBedtimeOverride?,
    val badgeText: String?
)

enum class BedtimeRegularityLevel {
    REGULAR,
    IRREGULAR,
    INSUFFICIENT_DATA
}

data class BedtimeRegularityAssessment(
    val level: BedtimeRegularityLevel,
    val recordedDays: Int,
    val bedtimeSpreadMinutes: Int?,
    val isIrregularPattern: Boolean,
    val summaryLabel: String
)

enum class LateBedtimeFairnessOutcome {
    /** 기존 규칙 그대로 적용 */
    NONE,

    /** A안 약속 이행: 실제로 6.5시간 이상 충분히 수면해 취침 지연 감점 면제 */
    WAIVE_HONORED_PROMISE,

    /** B/C안 일정 변경 이행: 변경한 일정에 맞춰 충분히 수면해 취침 지연 감점 면제 */
    WAIVE_SCHEDULE_OVERRIDE,

    /** D안 불규칙 수면자 적정 수면 보호: 시각은 달랐지만 7시간 이상 푹 자서 지연 감점 면제 */
    WAIVE_IRREGULAR_ADEQUATE_SLEEP,

    /** 6.0~6.5시간 경계 수면: 지연 감점 절반 완화 */
    SOFTEN_BORDERLINE_SLEEP,

    /** A안 약속 미이행(악용 방지): 내일 늦게 일어난다고 미뤘으나 실제로는 6시간 미만 부족 수면/밤샘 */
    PENALIZE_ABUSED_PROMISE
}

data class LateBedtimeFairnessResult(
    val outcome: LateBedtimeFairnessOutcome,
    val waiveDelayPenalty: Boolean,
    val softenHalfPenalty: Boolean,
    val abusePenaltyPoints: Int,
    val praiseText: String?,
    val cautionText: String?,
    val summaryTag: String?
)

data class SystemAlarmEvaluation(
    val hasRawAlarm: Boolean,
    val isValidWakeAlarm: Boolean,
    val isMocked: Boolean,
    val alarmHour: Int?,
    val alarmMinute: Int?,
    val alarmDateIso: String?,
    val creatorPackage: String?,
    val deltaFromUsualWakeMinutes: Int?,
    val isMeaningfullyLater: Boolean,
    val isMeaningfullyEarlier: Boolean,
    val shouldSuggestSync: Boolean,
    val filterReason: String,
    val suggestionText: String?
) {
    fun formattedAlarmTime(): String? {
        val h = alarmHour ?: return null
        val m = alarmMinute ?: return null
        return "%02d:%02d".format(h, m)
    }
}

/**
 * Phase 1 취침 일정 유연화(D + B + A 사후 검증 + C 알람 연동) 핵심 도메인 정책.
 * Android 프레임워크 의존성 없이 순수 Kotlin으로 동작하여 전 케이스 단위 테스트가 가능합니다.
 */
object TonightBedtimeSchedulePolicy {

    /** D안: 최근 취침 시각 원형 RMS 편차가 60분을 초과하면 불규칙 수면 패턴으로 판정 */
    const val IRREGULAR_SPREAD_THRESHOLD_MINUTES = 60
    const val MIN_DAYS_FOR_REGULARITY = 3

    /** A안 사후 검증 기준 */
    const val HONORED_PROMISE_MIN_SLEEP_MINUTES = 390.0   // 6.5시간 이상: 약속 이행 인정 (지연 감점 면제)
    const val BORDERLINE_MIN_SLEEP_MINUTES = 360.0        // 6.0~6.5시간: 지연 감점 절반 완화
    const val IRREGULAR_ADEQUATE_SLEEP_MINUTES = 420.0    // D안 불규칙 수면자: 7.0시간 이상 적정 수면 시 지연 감점 면제
    const val ABUSE_PROMISE_PENALTY_POINTS = 8            // 약속 미이행(악용) 추가 책임 감점

    /** C안 OS 알람 기상 창구 필터 (04:00 ~ 13:00) 및 유의미한 차이 기준 */
    const val WAKE_ALARM_WINDOW_START_MINUTE = 4 * 60
    const val WAKE_ALARM_WINDOW_END_MINUTE = 13 * 60
    const val MEANINGFUL_ALARM_DELTA_MINUTES = 45
    const val MAX_ALARM_LOOKAHEAD_MS = 24L * 60L * 60L * 1000L

    /**
     * 현재 시각이 속한 수면 주기의 기준 '밤 날짜(nightDate)'를 반환합니다.
     * - 정오(12:00) 이후: 오늘 밤 잠들어 내일 아침 기상 -> today
     * - 정오 이전(00:00~11:59): 어젯밤 연장선으로 오늘 아침 기상 -> yesterday
     */
    fun resolveNightDate(now: ZonedDateTime): LocalDate {
        return if (now.hour >= 12) now.toLocalDate() else now.toLocalDate().minusDays(1)
    }

    /**
     * 현재 수면 주기의 목표 기상 날짜(wakeDate = nightDate + 1일)를 반환합니다.
     */
    fun resolveWakeDate(now: ZonedDateTime): LocalDate {
        return resolveNightDate(now).plusDays(1)
    }

    /**
     * 기상 알람이 감지되지 않았거나 알람 연동이 꺼져 있을 때의 기본 추천·권장 취침 우선순위 체인:
     * 1. 코칭 설정 직접 지정 취침 시각([customBedtimeMinuteOfDay])
     * 2. 수집된 평소 취침·기상 패턴([weeklyProfile], 요일별 → 전체 평균)
     * 3. 목표 설정 탭의 취침 목표([bedtimeGoalMinuteOfDay])
     * 4. 기본 기준 시각 (23:30 / 기상 07:30 기준 23:30~00:30)
     */
    internal fun resolveBaseBedtimeTarget(
        weeklyProfile: SleepSummaryPolicy.WeeklySleepProfile?,
        now: ZonedDateTime,
        customBedtimeMinuteOfDay: Int? = null,
        bedtimeGoalMinuteOfDay: Int? = null
    ): ResolvedBaseBedtime {
        val targetDow = SleepSummaryPolicy.resolveTargetWakeDayOfWeek(now)
        val collectedTarget = weeklyProfile?.let {
            SleepSummaryPolicy.getAdaptiveBedtimeTarget(weeklyProfile = it, now = now)
        }

        if (customBedtimeMinuteOfDay != null && customBedtimeMinuteOfDay in 0..1439) {
            val h = customBedtimeMinuteOfDay / 60
            val m = customBedtimeMinuteOfDay % 60
            val target = if (collectedTarget != null) {
                collectedTarget.copy(
                    targetHour = h,
                    targetMinute = m,
                    sourceDescription = "직접 지정한 평소 취침 시각"
                )
            } else {
                val endMin = shiftMinuteOfDay(customBedtimeMinuteOfDay, 60)
                val wakeMin = shiftMinuteOfDay(customBedtimeMinuteOfDay, 8 * 60)
                SleepSummaryPolicy.AdaptiveBedtimeTarget(
                    targetHour = h,
                    targetMinute = m,
                    recommendedHour = h,
                    recommendedMinute = m,
                    expectedWakeHour = wakeMin / 60,
                    expectedWakeMinute = wakeMin % 60,
                    sourceDescription = "직접 지정한 평소 취침 시각",
                    isDayOfWeekSpecific = false,
                    targetWakeDayOfWeek = targetDow,
                    recommendedEndHour = endMin / 60,
                    recommendedEndMinute = endMin % 60
                )
            }
            return ResolvedBaseBedtime(target, BedtimeBaseSource.CUSTOM_BEDTIME)
        }

        if (collectedTarget != null) {
            return ResolvedBaseBedtime(collectedTarget, BedtimeBaseSource.COLLECTED_SLEEP)
        }

        if (bedtimeGoalMinuteOfDay != null && bedtimeGoalMinuteOfDay in 0..1439) {
            val h = bedtimeGoalMinuteOfDay / 60
            val m = bedtimeGoalMinuteOfDay % 60
            val endMin = shiftMinuteOfDay(bedtimeGoalMinuteOfDay, 60)
            val wakeMin = shiftMinuteOfDay(bedtimeGoalMinuteOfDay, 8 * 60)
            return ResolvedBaseBedtime(
                target = SleepSummaryPolicy.AdaptiveBedtimeTarget(
                    targetHour = h,
                    targetMinute = m,
                    recommendedHour = h,
                    recommendedMinute = m,
                    expectedWakeHour = wakeMin / 60,
                    expectedWakeMinute = wakeMin % 60,
                    sourceDescription = "목표 설정 취침 시각",
                    isDayOfWeekSpecific = false,
                    targetWakeDayOfWeek = targetDow,
                    recommendedEndHour = endMin / 60,
                    recommendedEndMinute = endMin % 60
                ),
                baseSource = BedtimeBaseSource.BEDTIME_GOAL
            )
        }

        return ResolvedBaseBedtime(
            target = SleepSummaryPolicy.getAdaptiveBedtimeTarget(weeklyProfile = null, now = now),
            baseSource = BedtimeBaseSource.DEFAULT_FALLBACK
        )
    }

    /**
     * 유효한 내일 기상 알람(04:00~13:00)이 감지된 경우, 평소와 몇 분 차이인지와 무관하게
     * 감지된 알람 시각을 기준으로 오늘 밤 추천·권장 취침을 산출할 자동 오버라이드를 생성합니다.
     */
    fun buildAutoAlarmOverride(
        evaluation: SystemAlarmEvaluation,
        now: ZonedDateTime,
        baselineExpectedWakeMinute: Int,
        createdAtWallMs: Long = System.currentTimeMillis()
    ): TonightBedtimeOverride? {
        if (!evaluation.isValidWakeAlarm || evaluation.alarmHour == null || evaluation.alarmMinute == null) {
            return null
        }
        return TonightBedtimeOverride(
            nightDateIso = resolveNightDate(now).toString(),
            kind = TonightOverrideKind.CUSTOM_WAKE_TIME,
            source = TonightOverrideSource.SYSTEM_ALARM,
            customWakeHour = evaluation.alarmHour,
            customWakeMinute = evaluation.alarmMinute,
            baselineExpectedWakeMinute = baselineExpectedWakeMinute,
            createdAtWallMs = createdAtWallMs
        )
    }

    /**
     * 1회성 오늘 밤 일정 변경(또는 OS 기상 알람 기준)을 기본 [SleepSummaryPolicy.AdaptiveBedtimeTarget]에 적용합니다.
     * 다른 날의 만료된 변경 기록은 자동 무시됩니다.
     */
    internal fun applyOverrideToTarget(
        base: SleepSummaryPolicy.AdaptiveBedtimeTarget,
        override: TonightBedtimeOverride?,
        now: ZonedDateTime
    ): EffectiveBedtimeTarget {
        if (override == null || !override.isActiveFor(now)) {
            return EffectiveBedtimeTarget(
                target = base,
                isOverridden = false,
                isBedtimeCareSkipped = false,
                activeOverride = null,
                badgeText = null
            )
        }

        return when (override.kind) {
            TonightOverrideKind.SHIFT_MINUTES -> {
                val shift = override.shiftMinutes.coerceIn(-180, 300)
                if (shift == 0) {
                    return EffectiveBedtimeTarget(base, false, false, null, null)
                }
                val shiftedTarget = shiftMinuteOfDay(base.targetHour * 60 + base.targetMinute, shift)
                val shiftedRecStart = shiftMinuteOfDay(base.recommendedHour * 60 + base.recommendedMinute, shift)
                val shiftedRecEnd = shiftMinuteOfDay(base.recommendedEndHour * 60 + base.recommendedEndMinute, shift)
                val shiftedWake = shiftMinuteOfDay(base.expectedWakeHour * 60 + base.expectedWakeMinute, shift)
                val sourcePrefix = when (override.source) {
                    TonightOverrideSource.INTERVENTION_PROMISE -> "내일 늦게 기상 약속"
                    TonightOverrideSource.SYSTEM_ALARM -> "내일 알람 기준 조정"
                    TonightOverrideSource.SLEEP_TAB -> "오늘 밤 1회 변경"
                }
                val updated = base.copy(
                    targetHour = shiftedTarget / 60,
                    targetMinute = shiftedTarget % 60,
                    recommendedHour = shiftedRecStart / 60,
                    recommendedMinute = shiftedRecStart % 60,
                    recommendedEndHour = shiftedRecEnd / 60,
                    recommendedEndMinute = shiftedRecEnd % 60,
                    expectedWakeHour = shiftedWake / 60,
                    expectedWakeMinute = shiftedWake % 60,
                    sourceDescription = "$sourcePrefix (${override.shortLabel()} · 내일 자동 초기화)"
                )
                EffectiveBedtimeTarget(
                    target = updated,
                    isOverridden = true,
                    isBedtimeCareSkipped = false,
                    activeOverride = override,
                    badgeText = "오늘만 ${override.shortLabel()}"
                )
            }

            TonightOverrideKind.CUSTOM_WAKE_TIME -> {
                val wakeH = (override.customWakeHour ?: base.expectedWakeHour).coerceIn(0, 23)
                val wakeM = (override.customWakeMinute ?: base.expectedWakeMinute).coerceIn(0, 59)
                val newWakeMin = wakeH * 60 + wakeM
                // 권장 취침 구간: 기상 - 8시간 ~ 기상 - 7시간 (7~8시간 수면 기준)
                val recRange = SleepSummaryPolicy.computeRecommendedBedtimeRange(wakeH, wakeM)
                // 추천 취침 시각: 기상 - 7시간 30분 (권장 구간의 정중앙 · 성인 적정 수면 7.5시간)
                val recommendedTargetMin = shiftMinuteOfDay(newWakeMin, -(7 * 60 + 30))
                val wakeStr = "%02d:%02d".format(wakeH, wakeM)
                val desc = when (override.source) {
                    TonightOverrideSource.SYSTEM_ALARM -> "내일 기상 알람($wakeStr) 기준 · 추천·권장 취침 자동 산출"
                    TonightOverrideSource.INTERVENTION_PROMISE -> "내일 기상($wakeStr) 약속 · 추천·권장 취침 재계산"
                    TonightOverrideSource.SLEEP_TAB -> "오늘 밤 기상 지정($wakeStr) · 추천·권장 취침 재계산"
                }
                val updated = base.copy(
                    targetHour = recommendedTargetMin / 60,
                    targetMinute = recommendedTargetMin % 60,
                    recommendedHour = recRange.startHour,
                    recommendedMinute = recRange.startMinute,
                    recommendedEndHour = recRange.endHour,
                    recommendedEndMinute = recRange.endMinute,
                    expectedWakeHour = wakeH,
                    expectedWakeMinute = wakeM,
                    sourceDescription = desc
                )
                EffectiveBedtimeTarget(
                    target = updated,
                    isOverridden = true,
                    isBedtimeCareSkipped = false,
                    activeOverride = override,
                    badgeText = if (override.source == TonightOverrideSource.SYSTEM_ALARM) {
                        "⏰ 알람 $wakeStr 기준"
                    } else {
                        "오늘만 기상 $wakeStr"
                    }
                )
            }

            TonightOverrideKind.SKIP_TONIGHT -> {
                val desc = when (override.source) {
                    TonightOverrideSource.INTERVENTION_PROMISE ->
                        "내일 늦게 기상 약속 · 오늘 밤 취침 케어 쉬기 (일반 과몰입 코칭 유지)"
                    else ->
                        "오늘 밤 취침 케어 쉬기 (일반 과몰입 코칭 유지 · 내일 자동 초기화)"
                }
                EffectiveBedtimeTarget(
                    target = base.copy(sourceDescription = desc),
                    isOverridden = true,
                    isBedtimeCareSkipped = true,
                    activeOverride = override,
                    badgeText = "오늘 취침 케어 쉬기"
                )
            }
        }
    }

    /**
     * D안: 최근 수면 기록의 취침 시각 편차(원형 RMS)로 규칙성/불규칙 패턴을 판별합니다.
     */
    fun assessRegularity(
        recordedDays: Int,
        bedtimeSpreadMinutes: Int?,
        debugForceIrregular: Boolean? = null
    ): BedtimeRegularityAssessment {
        if (debugForceIrregular != null) {
            return if (debugForceIrregular) {
                BedtimeRegularityAssessment(
                    level = BedtimeRegularityLevel.IRREGULAR,
                    recordedDays = maxOf(recordedDays, MIN_DAYS_FOR_REGULARITY),
                    bedtimeSpreadMinutes = bedtimeSpreadMinutes ?: 95,
                    isIrregularPattern = true,
                    summaryLabel = "불규칙 패턴 (테스트 강제)"
                )
            } else {
                BedtimeRegularityAssessment(
                    level = BedtimeRegularityLevel.REGULAR,
                    recordedDays = maxOf(recordedDays, MIN_DAYS_FOR_REGULARITY),
                    bedtimeSpreadMinutes = bedtimeSpreadMinutes ?: 25,
                    isIrregularPattern = false,
                    summaryLabel = "규칙적 패턴 (테스트 강제)"
                )
            }
        }

        if (recordedDays < MIN_DAYS_FOR_REGULARITY || bedtimeSpreadMinutes == null) {
            return BedtimeRegularityAssessment(
                level = BedtimeRegularityLevel.INSUFFICIENT_DATA,
                recordedDays = recordedDays,
                bedtimeSpreadMinutes = bedtimeSpreadMinutes,
                isIrregularPattern = false,
                summaryLabel = "수면 패턴 학습 중 (${recordedDays}/${MIN_DAYS_FOR_REGULARITY}일)"
            )
        }

        val irregular = bedtimeSpreadMinutes > IRREGULAR_SPREAD_THRESHOLD_MINUTES
        return BedtimeRegularityAssessment(
            level = if (irregular) BedtimeRegularityLevel.IRREGULAR else BedtimeRegularityLevel.REGULAR,
            recordedDays = recordedDays,
            bedtimeSpreadMinutes = bedtimeSpreadMinutes,
            isIrregularPattern = irregular,
            summaryLabel = if (irregular) {
                "불규칙 패턴 (±${bedtimeSpreadMinutes}분 · 환경·자세 중심 케어)"
            } else {
                "규칙적 패턴 (±${bedtimeSpreadMinutes}분)"
            }
        )
    }

    /**
     * A안 사후 악용 검증 + B/C안 일정 변경 정산 + D안 불규칙 수면자 적정 수면 보호를 평가합니다.
     * - [bedtimeDelayMinutes]: 평소/기준 취침 시각 대비 얼마나 늦게 잠들었는지(분).
     *   늦게 잠든 상황(지연 감점 대상) 또는 약속 악용 검증(밤샘/수면 부족)에 적용됩니다.
     */
    fun evaluateLateBedtimeFairness(
        overrideSource: TonightOverrideSource?,
        sleepDurationMinutes: Double?,
        isAllNighter: Boolean,
        isIrregularBedtimePattern: Boolean,
        hasBedtimeDelayPenalty: Boolean
    ): LateBedtimeFairnessResult {
        val noChange = LateBedtimeFairnessResult(
            outcome = LateBedtimeFairnessOutcome.NONE,
            waiveDelayPenalty = false,
            softenHalfPenalty = false,
            abusePenaltyPoints = 0,
            praiseText = null,
            cautionText = null,
            summaryTag = null
        )

        // 1. A안 (개입 중 "내일 늦게 일어나요" 약속) -> 다음 날 실제 수면량으로 약속 이행/악용 정산
        if (overrideSource == TonightOverrideSource.INTERVENTION_PROMISE) {
            if (isAllNighter || (sleepDurationMinutes != null && sleepDurationMinutes < BORDERLINE_MIN_SLEEP_MINUTES)) {
                val hrsLabel = sleepDurationMinutes?.let {
                    String.format(Locale.KOREA, "%.1f시간", it / 60.0)
                } ?: "밤샘"
                return LateBedtimeFairnessResult(
                    outcome = LateBedtimeFairnessOutcome.PENALIZE_ABUSED_PROMISE,
                    waiveDelayPenalty = false,
                    softenHalfPenalty = false,
                    abusePenaltyPoints = ABUSE_PROMISE_PENALTY_POINTS,
                    praiseText = null,
                    cautionText = "내일 늦게 일어난다고 취침 개입을 미뤘지만 실제 수면이 ${hrsLabel}으로 부족했어요 (-${ABUSE_PROMISE_PENALTY_POINTS}점)",
                    summaryTag = "늦잠 약속 미이행"
                )
            }
            if (sleepDurationMinutes != null && sleepDurationMinutes >= HONORED_PROMISE_MIN_SLEEP_MINUTES) {
                return LateBedtimeFairnessResult(
                    outcome = LateBedtimeFairnessOutcome.WAIVE_HONORED_PROMISE,
                    waiveDelayPenalty = hasBedtimeDelayPenalty,
                    softenHalfPenalty = false,
                    abusePenaltyPoints = 0,
                    praiseText = if (hasBedtimeDelayPenalty) {
                        "약속대로 충분히 자고 일어나 취침 지연 감점을 면제했어요"
                    } else null,
                    cautionText = null,
                    summaryTag = "늦잠 약속 이행"
                )
            }
            if (sleepDurationMinutes != null && hasBedtimeDelayPenalty) {
                return LateBedtimeFairnessResult(
                    outcome = LateBedtimeFairnessOutcome.SOFTEN_BORDERLINE_SLEEP,
                    waiveDelayPenalty = false,
                    softenHalfPenalty = true,
                    abusePenaltyPoints = 0,
                    praiseText = null,
                    cautionText = null,
                    summaryTag = "일정 감안 완화"
                )
            }
            return noChange
        }

        // 2. B/C안 (취침 탭 1회 변경 또는 OS 알람 연동)
        if (overrideSource == TonightOverrideSource.SLEEP_TAB || overrideSource == TonightOverrideSource.SYSTEM_ALARM) {
            if (!hasBedtimeDelayPenalty) return noChange
            if (sleepDurationMinutes != null && sleepDurationMinutes >= HONORED_PROMISE_MIN_SLEEP_MINUTES) {
                val praise = if (overrideSource == TonightOverrideSource.SYSTEM_ALARM) {
                    "연동된 기상 알람 일정에 맞춰 충분히 수면해 취침 지연 감점을 면제했어요"
                } else {
                    "변경한 오늘 밤 일정에 맞춰 충분히 수면해 취침 지연 감점을 면제했어요"
                }
                return LateBedtimeFairnessResult(
                    outcome = LateBedtimeFairnessOutcome.WAIVE_SCHEDULE_OVERRIDE,
                    waiveDelayPenalty = true,
                    softenHalfPenalty = false,
                    abusePenaltyPoints = 0,
                    praiseText = praise,
                    cautionText = null,
                    summaryTag = "1회 일정 반영"
                )
            }
            if (sleepDurationMinutes != null && sleepDurationMinutes >= BORDERLINE_MIN_SLEEP_MINUTES) {
                return LateBedtimeFairnessResult(
                    outcome = LateBedtimeFairnessOutcome.SOFTEN_BORDERLINE_SLEEP,
                    waiveDelayPenalty = false,
                    softenHalfPenalty = true,
                    abusePenaltyPoints = 0,
                    praiseText = null,
                    cautionText = null,
                    summaryTag = "일정 감안 완화"
                )
            }
            return noChange
        }

        // 3. D안: 별도 변경 없이도 불규칙 수면자가 7시간 이상 적정 수면을 채웠다면 시각 지연 감점 면제
        if (isIrregularBedtimePattern &&
            hasBedtimeDelayPenalty &&
            sleepDurationMinutes != null &&
            sleepDurationMinutes >= IRREGULAR_ADEQUATE_SLEEP_MINUTES
        ) {
            return LateBedtimeFairnessResult(
                outcome = LateBedtimeFairnessOutcome.WAIVE_IRREGULAR_ADEQUATE_SLEEP,
                waiveDelayPenalty = true,
                softenHalfPenalty = false,
                abusePenaltyPoints = 0,
                praiseText = "취침 시각은 달랐지만 7시간 이상 푹 자서 취침 지연 감점을 면제했어요",
                cautionText = null,
                summaryTag = "충분 수면 보호"
            )
        }

        return noChange
    }

    /**
     * C안: OS `AlarmManager.getNextAlarmClock()`의 알람 시각을 기상 알람으로 안전하게 검증·평가합니다.
     * - 04:00~13:00 기상 창구 밖(오후/저녁 리마인더, 요리 타이머 등)은 자동 제외
     * - 24시간 초과 원거리 알람 제외
     * - 평소 예상 기상 시각과 45분 이상 차이 나면 1탭 연동 제안 생성
     */
    fun evaluateSystemWakeAlarm(
        triggerTimeWallMs: Long?,
        creatorPackage: String?,
        now: ZonedDateTime,
        usualExpectedWakeHour: Int,
        usualExpectedWakeMinute: Int,
        isMocked: Boolean = false
    ): SystemAlarmEvaluation {
        if (triggerTimeWallMs == null) {
            return SystemAlarmEvaluation(
                hasRawAlarm = false,
                isValidWakeAlarm = false,
                isMocked = isMocked,
                alarmHour = null,
                alarmMinute = null,
                alarmDateIso = null,
                creatorPackage = creatorPackage,
                deltaFromUsualWakeMinutes = null,
                isMeaningfullyLater = false,
                isMeaningfullyEarlier = false,
                shouldSuggestSync = false,
                filterReason = "설정된 시스템 알람 없음",
                suggestionText = null
            )
        }

        val nowMs = now.toInstant().toEpochMilli()
        val zone: ZoneId = now.zone
        val alarmZdt = Instant.ofEpochMilli(triggerTimeWallMs).atZone(zone)
        val alarmHour = alarmZdt.hour
        val alarmMinute = alarmZdt.minute
        val alarmMinOfDay = alarmHour * 60 + alarmMinute
        val alarmDate = alarmZdt.toLocalDate()
        val expectedWakeDate = resolveWakeDate(now)

        if (triggerTimeWallMs <= nowMs) {
            return SystemAlarmEvaluation(
                hasRawAlarm = true,
                isValidWakeAlarm = false,
                isMocked = isMocked,
                alarmHour = alarmHour,
                alarmMinute = alarmMinute,
                alarmDateIso = alarmDate.toString(),
                creatorPackage = creatorPackage,
                deltaFromUsualWakeMinutes = null,
                isMeaningfullyLater = false,
                isMeaningfullyEarlier = false,
                shouldSuggestSync = false,
                filterReason = "이미 지난 알람 시각",
                suggestionText = null
            )
        }

        if (triggerTimeWallMs - nowMs > MAX_ALARM_LOOKAHEAD_MS) {
            return SystemAlarmEvaluation(
                hasRawAlarm = true,
                isValidWakeAlarm = false,
                isMocked = isMocked,
                alarmHour = alarmHour,
                alarmMinute = alarmMinute,
                alarmDateIso = alarmDate.toString(),
                creatorPackage = creatorPackage,
                deltaFromUsualWakeMinutes = null,
                isMeaningfullyLater = false,
                isMeaningfullyEarlier = false,
                shouldSuggestSync = false,
                filterReason = "24시간 이후 알람 제외 (${alarmDate} %02d:%02d)".format(alarmHour, alarmMinute),
                suggestionText = null
            )
        }

        if (alarmMinOfDay !in WAKE_ALARM_WINDOW_START_MINUTE..WAKE_ALARM_WINDOW_END_MINUTE) {
            return SystemAlarmEvaluation(
                hasRawAlarm = true,
                isValidWakeAlarm = false,
                isMocked = isMocked,
                alarmHour = alarmHour,
                alarmMinute = alarmMinute,
                alarmDateIso = alarmDate.toString(),
                creatorPackage = creatorPackage,
                deltaFromUsualWakeMinutes = null,
                isMeaningfullyLater = false,
                isMeaningfullyEarlier = false,
                shouldSuggestSync = false,
                filterReason = "기상 시간대(04:00~13:00) 외 알람 제외 (%02d:%02d)".format(alarmHour, alarmMinute),
                suggestionText = null
            )
        }

        if (alarmDate != expectedWakeDate) {
            return SystemAlarmEvaluation(
                hasRawAlarm = true,
                isValidWakeAlarm = false,
                isMocked = isMocked,
                alarmHour = alarmHour,
                alarmMinute = alarmMinute,
                alarmDateIso = alarmDate.toString(),
                creatorPackage = creatorPackage,
                deltaFromUsualWakeMinutes = null,
                isMeaningfullyLater = false,
                isMeaningfullyEarlier = false,
                shouldSuggestSync = false,
                filterReason = "다가오는 기상일(${expectedWakeDate})과 다른 날짜 알람 (${alarmDate})",
                suggestionText = null
            )
        }

        val usualWakeMin = usualExpectedWakeHour * 60 + usualExpectedWakeMinute
        val delta = circularSignedDeltaMinutes(alarmMinOfDay, usualWakeMin)
        val isLater = delta >= MEANINGFUL_ALARM_DELTA_MINUTES
        val isEarlier = delta <= -MEANINGFUL_ALARM_DELTA_MINUTES
        val shouldSuggest = isLater || isEarlier
        val alarmStr = "%02d:%02d".format(alarmHour, alarmMinute)
        val usualStr = "%02d:%02d".format(usualExpectedWakeHour, usualExpectedWakeMinute)
        val absDeltaText = formatCompactDuration(abs(delta))

        val suggestion = when {
            isLater -> "내일 $alarmStr 알람 감지 (평소 $usualStr 보다 $absDeltaText 늦음)"
            isEarlier -> "내일 $alarmStr 알람 감지 (평소 $usualStr 보다 $absDeltaText 이름)"
            else -> null
        }
        val filterReason = when {
            isLater -> "유효 기상 알람 · 평소보다 +${delta}분 늦어 조정 권장"
            isEarlier -> "유효 기상 알람 · 평소보다 ${delta}분 일러 조정 권장"
            else -> "유효 기상 알람 · 평소 기상($usualStr)과 비슷함 (${if (delta >= 0) "+$delta" else "$delta"}분)"
        }

        return SystemAlarmEvaluation(
            hasRawAlarm = true,
            isValidWakeAlarm = true,
            isMocked = isMocked,
            alarmHour = alarmHour,
            alarmMinute = alarmMinute,
            alarmDateIso = alarmDate.toString(),
            creatorPackage = creatorPackage,
            deltaFromUsualWakeMinutes = delta,
            isMeaningfullyLater = isLater,
            isMeaningfullyEarlier = isEarlier,
            shouldSuggestSync = shouldSuggest,
            filterReason = filterReason,
            suggestionText = suggestion
        )
    }

    fun shiftMinuteOfDay(minuteOfDay: Int, deltaMinutes: Int): Int {
        return ((minuteOfDay + deltaMinutes) % 1440 + 1440) % 1440
    }

    fun circularSignedDeltaMinutes(targetMinuteOfDay: Int, baseMinuteOfDay: Int): Int {
        var diff = (targetMinuteOfDay - baseMinuteOfDay) % 1440
        if (diff > 720) diff -= 1440
        if (diff < -720) diff += 1440
        return diff
    }

    private fun formatCompactDuration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}시간 ${m}분"
            h > 0 -> "${h}시간"
            else -> "${m}분"
        }
    }
}
