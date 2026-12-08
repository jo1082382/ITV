package com.example.itv.domain.reward

import com.example.itv.domain.coaching.RestDurationOption
import com.example.itv.domain.records.DailyHealthTier
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 개입 휴식 미션 1회 보상 계산 결과.
 */
data class MissionRewardPlan(
    val expGain: Long,
    val basePointGain: Long,
    val boostedPointGain: Long,
    val dailyCapReached: Boolean,
    val dailyRewardCountAfter: Int,
    val dailyRewardCap: Int = DailyRestRewardPolicy.DAILY_REWARD_CAP,
    val durationBonusExp: Long = 0L,
    val durationBonusPoints: Long = 0L,
)

/**
 * 아침 스탬프(해맑음/웃음) 확정 시 정산되는 자율 조절 보너스 + 자율 산책 + 여유 휴식 시간 보너스 결과.
 */
data class AutonomousDaySettlement(
    val targetDailyWalks: Int,
    val completedMissionsOnDate: Int,
    val autonomousWalkSlots: Int,
    val baseExp: Long,
    val basePoints: Long,
    val spareRestSeconds: Long,
    val spareRestBonusPercent: Int,
    val totalExp: Long,
    val totalPoints: Long,
    val creditedAutonomousRestSeconds: Long
) {
    val spareRestMinutes: Int get() = (spareRestSeconds / 60L).toInt().coerceAtLeast(0)
}

/**
 * 휴식 미션 일일 상한(3회)과 건강 사용자(무개입 자율 조절) 보상 역전 방지 정책 (순수 도메인 로직).
 *
 * 설계 원칙:
 * 1. 사전 개입(바로 수락) >= 강한 개입(2회 무시 후): 일부러 무시할 유인을 제거합니다.
 * 2. 하루 보상·산책 카운트 상한은 3회로 고정해 반복 개입 파밍을 원천 차단합니다.
 * 3. 개입 없이 건강하게 해맑음(3회)/웃음(2회) 스탬프를 받은 유저는 아침 스탬프 정산 시
 *    남은 자율 슬롯만큼 자율 조절 보너스(EXP/P)와 자율 산책 횟수·여유 휴식 시간을 자동 획득합니다.
 * 4. 여유 휴식 시간 보너스는 최대 +15%로 완만히 제한(목표 대비 30% 절약 시 이미 만점 도달)하며,
 *    실제 사용 기록이 없는(0초) 날에는 적용하지 않아 억지로 폰을 꺼두는 비정상 패턴을 유도하지 않습니다.
 */
object DailyRestRewardPolicy {
    /** 하루 최대 보상 지급 및 산책 카운트 인정 상한 */
    const val DAILY_REWARD_CAP: Int = 3

    /** 사전 개입 미션 1회 기본 보상 */
    const val PRE_INTERVENTION_EXP: Long = 20L
    const val PRE_INTERVENTION_POINTS: Long = 35L

    /** 강한 개입(2회 무시 후) 미션 1회 기본 보상 — 사전 개입보다 낮게 유지 */
    const val STRONG_INTERVENTION_EXP: Long = 15L
    const val STRONG_INTERVENTION_POINTS: Long = 20L

    /** 아침 스탬프 등급별 하루 목표 산책 횟수 */
    const val GOLD_TARGET_DAILY_WALKS: Int = 3
    const val SILVER_TARGET_DAILY_WALKS: Int = 2

    /** 자율 조절 슬롯 1칸당 기본 보상 (무개입 건강 유저가 개입 유저보다 항상 높도록 설계) */
    const val GOLD_AUTONOMOUS_EXP_PER_SLOT: Long = 25L
    const val GOLD_AUTONOMOUS_POINTS_PER_SLOT: Long = 40L
    const val SILVER_AUTONOMOUS_EXP_PER_SLOT: Long = 20L
    const val SILVER_AUTONOMOUS_POINTS_PER_SLOT: Long = 30L

    /** 여유 휴식 시간 보너스 최대치 (+15% — 크지 않게 제한해 과도한 회피 행동 방지) */
    const val MAX_SPARE_REST_BONUS_PERCENT: Int = 15

    /** 목표 시간의 30% 이상을 아끼면 이미 여유 휴식 보너스 최대치(+15%)에 도달 */
    private const val SPARE_BONUS_SATURATION_RATIO: Double = 0.30

    /** 사용자가 일일 목표를 따로 설정하지 않았을 때 사용하는 기본 건강 기준(4시간) */
    const val DEFAULT_DAILY_GOAL_SECONDS: Long = 4L * 3600L
    private const val MIN_GOAL_SECONDS: Long = 3600L       // 1시간
    private const val MAX_GOAL_SECONDS: Long = 10L * 3600L // 10시간

    /** 자율 산책 1회당 산책 일지 누적 휴식 시간 기본/최대 캡 (과도한 누적 방지) */
    private const val BASE_AUTONOMOUS_REST_SEC_PER_SLOT: Long = 10L * 60L // 10분
    private const val MAX_AUTONOMOUS_REST_SEC_PER_SLOT: Long = 15L * 60L  // 15분

    internal fun targetDailyWalksForStamp(tier: DailyHealthTier): Int = when (tier) {
        DailyHealthTier.GOLD -> GOLD_TARGET_DAILY_WALKS
        DailyHealthTier.SILVER -> SILVER_TARGET_DAILY_WALKS
        else -> 0
    }

    /**
     * 개입 휴식 미션 1회 완료 시 지급할 EXP·포인트를 계산합니다.
     *
     * 사용자가 선택한 휴식 길이([durationOption])에 따라 단순 배수가 아닌
     * 합리적인 추가 보너스(1분 +5 EXP/+8P, 3분 +12 EXP/+20P)를 더합니다.
     */
    fun computeMissionReward(
        isStrong: Boolean,
        completedMissionsToday: Int,
        currentLevel: Int,
        durationOption: RestDurationOption = RestDurationOption.QUICK_30S
    ): MissionRewardPlan {
        val safeTodayCount = completedMissionsToday.coerceAtLeast(0)
        if (safeTodayCount >= DAILY_REWARD_CAP) {
            return MissionRewardPlan(
                expGain = 0L,
                basePointGain = 0L,
                boostedPointGain = 0L,
                dailyCapReached = true,
                dailyRewardCountAfter = safeTodayCount,
                dailyRewardCap = DAILY_REWARD_CAP,
                durationBonusExp = 0L,
                durationBonusPoints = 0L
            )
        }
        val baseExp = if (isStrong) STRONG_INTERVENTION_EXP else PRE_INTERVENTION_EXP
        val basePointsCore = if (isStrong) STRONG_INTERVENTION_POINTS else PRE_INTERVENTION_POINTS
        val exp = baseExp + durationOption.bonusExp
        val basePoints = basePointsCore + durationOption.bonusPoints
        val boostedPoints = LevelRewardPolicy.applyPointBonus(basePoints, currentLevel)
        return MissionRewardPlan(
            expGain = exp,
            basePointGain = basePoints,
            boostedPointGain = boostedPoints,
            dailyCapReached = false,
            dailyRewardCountAfter = safeTodayCount + 1,
            dailyRewardCap = DAILY_REWARD_CAP,
            durationBonusExp = durationOption.bonusExp,
            durationBonusPoints = durationOption.bonusPoints
        )
    }

    /**
     * 아침 스탬프 확정 시, 어제 개입 미션 횟수와 여유 휴식 시간을 반영해
     * 자율 조절 보너스(EXP/P)와 자율 산책 횟수·누적 휴식 시간을 계산합니다.
     */
    internal fun computeAutonomousDaySettlement(
        tier: DailyHealthTier,
        completedMissionsOnDate: Int,
        actualPhoneSeconds: Long? = null,
        dailyGoalSeconds: Long? = null
    ): AutonomousDaySettlement {
        val targetWalks = targetDailyWalksForStamp(tier)
        val safeCompleted = completedMissionsOnDate.coerceAtLeast(0)
        val autonomousSlots = (targetWalks - safeCompleted).coerceAtLeast(0)

        if (targetWalks <= 0 || autonomousSlots <= 0) {
            return AutonomousDaySettlement(
                targetDailyWalks = targetWalks,
                completedMissionsOnDate = safeCompleted,
                autonomousWalkSlots = 0,
                baseExp = 0L,
                basePoints = 0L,
                spareRestSeconds = 0L,
                spareRestBonusPercent = 0,
                totalExp = 0L,
                totalPoints = 0L,
                creditedAutonomousRestSeconds = 0L
            )
        }

        val expPerSlot = if (tier == DailyHealthTier.GOLD) GOLD_AUTONOMOUS_EXP_PER_SLOT else SILVER_AUTONOMOUS_EXP_PER_SLOT
        val pointsPerSlot = if (tier == DailyHealthTier.GOLD) GOLD_AUTONOMOUS_POINTS_PER_SLOT else SILVER_AUTONOMOUS_POINTS_PER_SLOT
        val baseExp = autonomousSlots * expPerSlot
        val basePoints = autonomousSlots * pointsPerSlot

        val effectiveGoalSec = (dailyGoalSeconds?.takeIf { it > 0L } ?: DEFAULT_DAILY_GOAL_SECONDS)
            .coerceIn(MIN_GOAL_SECONDS, MAX_GOAL_SECONDS)

        // 실제 사용 기록이 있는 날(> 0초)에만 여유 휴식 비율을 반영해, 폰을 아예 꺼둔 날에 보너스가 과도하게 붙지 않도록 방지
        val spareSeconds = if (actualPhoneSeconds != null && actualPhoneSeconds > 0L) {
            (effectiveGoalSec - actualPhoneSeconds).coerceAtLeast(0L)
        } else {
            0L
        }

        val spareRatio = (spareSeconds.toDouble() / effectiveGoalSec.toDouble()).coerceIn(0.0, 1.0)
        val normalizedSpare = (spareRatio / SPARE_BONUS_SATURATION_RATIO).coerceIn(0.0, 1.0)
        val spareBonusPercent = (normalizedSpare * MAX_SPARE_REST_BONUS_PERCENT).roundToInt()
            .coerceIn(0, MAX_SPARE_REST_BONUS_PERCENT)

        val totalExp = if (spareBonusPercent > 0) {
            (baseExp * (100.0 + spareBonusPercent) / 100.0).roundToLong()
        } else {
            baseExp
        }
        val totalPoints = if (spareBonusPercent > 0) {
            (basePoints * (100.0 + spareBonusPercent) / 100.0).roundToLong()
        } else {
            basePoints
        }

        // 산책 일지 누적 휴식 시간: 슬롯당 기본 10분 + 여유 휴식 비율에 따라 최대 15분/슬롯까지 완만히 가산
        val extraPerSlot = ((MAX_AUTONOMOUS_REST_SEC_PER_SLOT - BASE_AUTONOMOUS_REST_SEC_PER_SLOT) * normalizedSpare)
            .roundToLong()
        val creditedRestSec = autonomousSlots * (BASE_AUTONOMOUS_REST_SEC_PER_SLOT + extraPerSlot)

        return AutonomousDaySettlement(
            targetDailyWalks = targetWalks,
            completedMissionsOnDate = safeCompleted,
            autonomousWalkSlots = autonomousSlots,
            baseExp = baseExp,
            basePoints = basePoints,
            spareRestSeconds = spareSeconds,
            spareRestBonusPercent = spareBonusPercent,
            totalExp = totalExp,
            totalPoints = totalPoints,
            creditedAutonomousRestSeconds = creditedRestSec
        )
    }
}
