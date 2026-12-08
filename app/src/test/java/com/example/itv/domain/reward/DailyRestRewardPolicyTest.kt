package com.example.itv.domain.reward

import com.example.itv.domain.records.DailyHealthTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyRestRewardPolicyTest {

    @Test
    fun preInterventionRewardExceedsStrongInterventionReward() {
        val pre = DailyRestRewardPolicy.computeMissionReward(
            isStrong = false,
            completedMissionsToday = 0,
            currentLevel = 1
        )
        val strong = DailyRestRewardPolicy.computeMissionReward(
            isStrong = true,
            completedMissionsToday = 0,
            currentLevel = 1
        )

        assertFalse(pre.dailyCapReached)
        assertFalse(strong.dailyCapReached)
        assertTrue(pre.expGain > strong.expGain)
        assertTrue(pre.basePointGain > strong.basePointGain)
        assertTrue(pre.boostedPointGain > strong.boostedPointGain)
    }

    @Test
    fun missionRewardEnforcesThreePerDayCap() {
        val first = DailyRestRewardPolicy.computeMissionReward(false, completedMissionsToday = 0, currentLevel = 1)
        val second = DailyRestRewardPolicy.computeMissionReward(false, completedMissionsToday = 1, currentLevel = 1)
        val third = DailyRestRewardPolicy.computeMissionReward(false, completedMissionsToday = 2, currentLevel = 1)
        val fourth = DailyRestRewardPolicy.computeMissionReward(false, completedMissionsToday = 3, currentLevel = 1)

        assertFalse(first.dailyCapReached)
        assertEquals(1, first.dailyRewardCountAfter)
        assertFalse(second.dailyCapReached)
        assertEquals(2, second.dailyRewardCountAfter)
        assertFalse(third.dailyCapReached)
        assertEquals(3, third.dailyRewardCountAfter)

        assertTrue(fourth.dailyCapReached)
        assertEquals(0L, fourth.expGain)
        assertEquals(0L, fourth.basePointGain)
        assertEquals(0L, fourth.boostedPointGain)
        assertEquals(3, fourth.dailyRewardCountAfter)
    }

    @Test
    fun healthyGoldUserWithZeroInterventionsOutEarnsThreeInterventionUser() {
        val threePreExp = DailyRestRewardPolicy.PRE_INTERVENTION_EXP * 3
        val threePrePoints = DailyRestRewardPolicy.PRE_INTERVENTION_POINTS * 3

        val goldAutonomous = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.GOLD,
            completedMissionsOnDate = 0,
            actualPhoneSeconds = 4L * 3600L, // 목표 시간 딱 맞춤 (여유 휴식 0%)
            dailyGoalSeconds = 4L * 3600L
        )

        assertEquals(3, goldAutonomous.targetDailyWalks)
        assertEquals(3, goldAutonomous.autonomousWalkSlots)
        assertEquals(0, goldAutonomous.spareRestBonusPercent)
        assertTrue(goldAutonomous.totalExp > threePreExp)
        assertTrue(goldAutonomous.totalPoints > threePrePoints)
        assertEquals(3L * 10L * 60L, goldAutonomous.creditedAutonomousRestSeconds)
    }

    @Test
    fun silverUserWithZeroInterventionsGetsTwoAutonomousWalks() {
        val silverAutonomous = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.SILVER,
            completedMissionsOnDate = 0,
            actualPhoneSeconds = 4L * 3600L,
            dailyGoalSeconds = 4L * 3600L
        )

        assertEquals(2, silverAutonomous.targetDailyWalks)
        assertEquals(2, silverAutonomous.autonomousWalkSlots)
        assertEquals(DailyRestRewardPolicy.SILVER_AUTONOMOUS_EXP_PER_SLOT * 2, silverAutonomous.totalExp)
        assertEquals(DailyRestRewardPolicy.SILVER_AUTONOMOUS_POINTS_PER_SLOT * 2, silverAutonomous.totalPoints)
    }

    @Test
    fun partialInterventionsFillOnlyRemainingSlotsWithoutDoubleDipping() {
        val goldAfterOne = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.GOLD,
            completedMissionsOnDate = 1
        )
        assertEquals(2, goldAfterOne.autonomousWalkSlots)
        assertEquals(DailyRestRewardPolicy.GOLD_AUTONOMOUS_EXP_PER_SLOT * 2, goldAfterOne.baseExp)

        val goldAfterThree = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.GOLD,
            completedMissionsOnDate = 3
        )
        assertEquals(0, goldAfterThree.autonomousWalkSlots)
        assertEquals(0L, goldAfterThree.totalExp)
        assertEquals(0L, goldAfterThree.totalPoints)
        assertEquals(0L, goldAfterThree.creditedAutonomousRestSeconds)
    }

    @Test
    fun nonPositiveTiersReceiveZeroAutonomousSettlement() {
        listOf(
            DailyHealthTier.BRONZE,
            DailyHealthTier.WARNING,
            DailyHealthTier.CRITICAL,
            DailyHealthTier.NO_DATA,
            DailyHealthTier.IN_PROGRESS
        ).forEach { tier ->
            val result = DailyRestRewardPolicy.computeAutonomousDaySettlement(
                tier = tier,
                completedMissionsOnDate = 0,
                actualPhoneSeconds = 3600L,
                dailyGoalSeconds = 4L * 3600L
            )
            assertEquals("Expected 0 walks for $tier", 0, result.autonomousWalkSlots)
            assertEquals("Expected 0 exp for $tier", 0L, result.totalExp)
            assertEquals("Expected 0 points for $tier", 0L, result.totalPoints)
        }
    }

    @Test
    fun spareRestBonusScalesSmoothlyAndCapsAtFifteenPercentAndIgnoresZeroUsage() {
        val goalSec = 4L * 3600L // 4시간

        // 15% 절약 (3시간 24분 사용) -> 포화 비율 30%의 절반 -> 약 +8% 보너스
        val halfSaved = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.GOLD,
            completedMissionsOnDate = 0,
            actualPhoneSeconds = (goalSec * 0.85).toLong(),
            dailyGoalSeconds = goalSec
        )
        assertEquals(8, halfSaved.spareRestBonusPercent)
        assertTrue(halfSaved.totalExp > halfSaved.baseExp)
        assertTrue(halfSaved.totalPoints > halfSaved.basePoints)

        // 30% 절약 -> 최대 +15%
        val saturatedSaved = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.GOLD,
            completedMissionsOnDate = 0,
            actualPhoneSeconds = (goalSec * 0.70).toLong(),
            dailyGoalSeconds = goalSec
        )
        assertEquals(DailyRestRewardPolicy.MAX_SPARE_REST_BONUS_PERCENT, saturatedSaved.spareRestBonusPercent)
        assertEquals(3L * 15L * 60L, saturatedSaved.creditedAutonomousRestSeconds)

        // 80% 절약 (극단적 미사용) -> 30% 절약과 동일하게 +15%에서 정지 (억지 회피 유인 차단)
        val extremeSaved = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.GOLD,
            completedMissionsOnDate = 0,
            actualPhoneSeconds = (goalSec * 0.20).toLong(),
            dailyGoalSeconds = goalSec
        )
        assertEquals(saturatedSaved.spareRestBonusPercent, extremeSaved.spareRestBonusPercent)
        assertEquals(saturatedSaved.totalExp, extremeSaved.totalExp)
        assertEquals(saturatedSaved.totalPoints, extremeSaved.totalPoints)

        // 0초 사용 (폰을 꺼둔 날) -> 여유 휴식 보너스 0% (악용 방지)
        val zeroUsage = DailyRestRewardPolicy.computeAutonomousDaySettlement(
            tier = DailyHealthTier.GOLD,
            completedMissionsOnDate = 0,
            actualPhoneSeconds = 0L,
            dailyGoalSeconds = goalSec
        )
        assertEquals(0, zeroUsage.spareRestBonusPercent)
        assertEquals(zeroUsage.baseExp, zeroUsage.totalExp)
    }

    @Test
    fun restDurationAwardsIncrementalBonusRatherThanLinearMultiplier() {
        val quick30s = DailyRestRewardPolicy.computeMissionReward(
            isStrong = false,
            completedMissionsToday = 0,
            currentLevel = 1,
            durationOption = com.example.itv.domain.coaching.RestDurationOption.QUICK_30S
        )
        val standard1m = DailyRestRewardPolicy.computeMissionReward(
            isStrong = false,
            completedMissionsToday = 0,
            currentLevel = 1,
            durationOption = com.example.itv.domain.coaching.RestDurationOption.STANDARD_1M
        )
        val deep3m = DailyRestRewardPolicy.computeMissionReward(
            isStrong = false,
            completedMissionsToday = 0,
            currentLevel = 1,
            durationOption = com.example.itv.domain.coaching.RestDurationOption.DEEP_3M
        )

        assertEquals(0L, quick30s.durationBonusExp)
        assertEquals(0L, quick30s.durationBonusPoints)

        // 1분 휴식은 30초 기본 보상에 +5 EXP, +8 P 보너스 (단순 2배가 아님)
        assertEquals(com.example.itv.domain.coaching.RestDurationOption.STANDARD_1M.bonusExp, standard1m.durationBonusExp)
        assertEquals(com.example.itv.domain.coaching.RestDurationOption.STANDARD_1M.bonusPoints, standard1m.durationBonusPoints)
        assertEquals(quick30s.expGain + 5L, standard1m.expGain)
        assertEquals(quick30s.basePointGain + 8L, standard1m.basePointGain)
        assertTrue("1분 보상은 30초 보상의 2배 미만이어야 함", standard1m.expGain < quick30s.expGain * 2)
        assertTrue("1분 포인트 보상은 30초 보상의 2배 미만이어야 함", standard1m.basePointGain < quick30s.basePointGain * 2)

        // 3분 휴식은 1분보다 더 큰 추가 보너스 (+12 EXP, +20 P)
        assertEquals(com.example.itv.domain.coaching.RestDurationOption.DEEP_3M.bonusExp, deep3m.durationBonusExp)
        assertEquals(com.example.itv.domain.coaching.RestDurationOption.DEEP_3M.bonusPoints, deep3m.durationBonusPoints)
        assertEquals(quick30s.expGain + 12L, deep3m.expGain)
        assertEquals(quick30s.basePointGain + 20L, deep3m.basePointGain)
        assertTrue(deep3m.expGain > standard1m.expGain)
        assertTrue(deep3m.basePointGain > standard1m.basePointGain)

        // 일일 3회 상한 도달 시 3분 휴식도 추가 보너스 없이 0 지급
        val cappedDeep3m = DailyRestRewardPolicy.computeMissionReward(
            isStrong = false,
            completedMissionsToday = 3,
            currentLevel = 1,
            durationOption = com.example.itv.domain.coaching.RestDurationOption.DEEP_3M
        )
        assertTrue(cappedDeep3m.dailyCapReached)
        assertEquals(0L, cappedDeep3m.expGain)
        assertEquals(0L, cappedDeep3m.basePointGain)
        assertEquals(0L, cappedDeep3m.durationBonusExp)
        assertEquals(0L, cappedDeep3m.durationBonusPoints)
    }
}
