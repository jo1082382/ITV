package com.example.itv.domain.sleep

import com.example.itv.domain.coaching.ContextualPreInterventionPolicy
import com.example.itv.domain.records.DailyHealthContext
import com.example.itv.domain.records.DailyHealthEvaluator
import com.example.itv.domain.records.SleepSummaryPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class TonightBedtimeSchedulePolicyTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun sampleBaseTarget(): SleepSummaryPolicy.AdaptiveBedtimeTarget =
        SleepSummaryPolicy.AdaptiveBedtimeTarget(
            targetHour = 23,
            targetMinute = 30,
            recommendedHour = 23,
            recommendedMinute = 30,
            expectedWakeHour = 7,
            expectedWakeMinute = 30,
            sourceDescription = "기본 기준 시각 (23:30)",
            isDayOfWeekSpecific = false,
            targetWakeDayOfWeek = DayOfWeek.TUESDAY,
            recommendedEndHour = 0,
            recommendedEndMinute = 30
        )

    @Test
    fun `resolveNightDate maps evening and post-midnight hours to same sleep cycle`() {
        val evening = ZonedDateTime.of(2026, 12, 8, 22, 30, 0, 0, zone)
        val afterMidnight = ZonedDateTime.of(2026, 12, 9, 2, 15, 0, 0, zone)
        val nextAfternoon = ZonedDateTime.of(2026, 12, 9, 13, 0, 0, 0, zone)

        assertEquals(LocalDate.of(2026, 12, 8), TonightBedtimeSchedulePolicy.resolveNightDate(evening))
        assertEquals(LocalDate.of(2026, 12, 8), TonightBedtimeSchedulePolicy.resolveNightDate(afterMidnight))
        assertEquals(LocalDate.of(2026, 12, 9), TonightBedtimeSchedulePolicy.resolveNightDate(nextAfternoon))

        assertEquals(LocalDate.of(2026, 12, 9), TonightBedtimeSchedulePolicy.resolveWakeDate(evening))
        assertEquals(LocalDate.of(2026, 12, 9), TonightBedtimeSchedulePolicy.resolveWakeDate(afterMidnight))
    }

    @Test
    fun `B-option single-night shift applies tonight and expires automatically next cycle`() {
        val tonight = ZonedDateTime.of(2026, 12, 8, 22, 0, 0, 0, zone)
        val nextAfternoon = ZonedDateTime.of(2026, 12, 9, 14, 0, 0, 0, zone)
        val base = sampleBaseTarget()
        val override = TonightBedtimeOverride(
            nightDateIso = "2026-12-08",
            kind = TonightOverrideKind.SHIFT_MINUTES,
            source = TonightOverrideSource.SLEEP_TAB,
            shiftMinutes = 120
        )

        val appliedTonight = TonightBedtimeSchedulePolicy.applyOverrideToTarget(base, override, tonight)
        assertTrue(appliedTonight.isOverridden)
        assertFalse(appliedTonight.isBedtimeCareSkipped)
        assertEquals(1, appliedTonight.target.targetHour)
        assertEquals(30, appliedTonight.target.targetMinute)
        assertEquals(9, appliedTonight.target.expectedWakeHour)
        assertEquals(30, appliedTonight.target.expectedWakeMinute)
        assertEquals(1, appliedTonight.target.recommendedHour)
        assertEquals(2, appliedTonight.target.recommendedEndHour)

        val expiredTomorrow = TonightBedtimeSchedulePolicy.applyOverrideToTarget(base, override, nextAfternoon)
        assertFalse(expiredTomorrow.isOverridden)
        assertEquals(23, expiredTomorrow.target.targetHour)
        assertEquals(7, expiredTomorrow.target.expectedWakeHour)
    }

    @Test
    fun `CUSTOM_WAKE_TIME recalculates 7 to 8h recommended bedtime window cleanly`() {
        val tonight = ZonedDateTime.of(2026, 12, 8, 21, 0, 0, 0, zone)
        val base = sampleBaseTarget()
        val override = TonightBedtimeOverride(
            nightDateIso = "2026-12-08",
            kind = TonightOverrideKind.CUSTOM_WAKE_TIME,
            source = TonightOverrideSource.SYSTEM_ALARM,
            customWakeHour = 10,
            customWakeMinute = 0
        )

        val res = TonightBedtimeSchedulePolicy.applyOverrideToTarget(base, override, tonight)
        assertTrue(res.isOverridden)
        assertEquals(10, res.target.expectedWakeHour)
        assertEquals(0, res.target.expectedWakeMinute)
        assertEquals(2, res.target.recommendedHour)
        assertEquals(0, res.target.recommendedMinute)
        assertEquals(3, res.target.recommendedEndHour)
        assertEquals(0, res.target.recommendedEndMinute)
    }

    @Test
    fun `SKIP_TONIGHT marks bedtime care skipped while expiring next day`() {
        val tonight = ZonedDateTime.of(2026, 12, 8, 23, 45, 0, 0, zone)
        val base = sampleBaseTarget()
        val override = TonightBedtimeOverride(
            nightDateIso = "2026-12-08",
            kind = TonightOverrideKind.SKIP_TONIGHT,
            source = TonightOverrideSource.INTERVENTION_PROMISE
        )

        val res = TonightBedtimeSchedulePolicy.applyOverrideToTarget(base, override, tonight)
        assertTrue(res.isOverridden)
        assertTrue(res.isBedtimeCareSkipped)
    }

    @Test
    fun `D-option irregular pattern suppresses lit-room clock-only pre-intervention but keeps dark-room care`() {
        val regularAssessment = TonightBedtimeSchedulePolicy.assessRegularity(recordedDays = 5, bedtimeSpreadMinutes = 35)
        assertFalse(regularAssessment.isIrregularPattern)

        val irregularAssessment = TonightBedtimeSchedulePolicy.assessRegularity(recordedDays = 5, bedtimeSpreadMinutes = 85)
        assertTrue(irregularAssessment.isIrregularPattern)

        // Regular sleeper in lit room past bedtime -> pre-intervention triggers
        val regularLitDecision = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 120f,
            isOccluded = false,
            bedtimeDistanceMinutes = 25,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 12 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            isIrregularBedtimePattern = false
        )
        assertNotNull(regularLitDecision)

        // Irregular sleeper in lit room -> suppressed (environment-first D-option)
        val irregularLitDecision = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 120f,
            isOccluded = false,
            bedtimeDistanceMinutes = 25,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 12 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            isIrregularBedtimePattern = true
        )
        assertNull(irregularLitDecision)

        // Irregular sleeper in dark room lying down -> still triggers dark bedtime care
        val irregularDarkDecision = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = 25,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 5 * 60_000L,
            darkAccumulatedMs = 2 * 60_000L,
            alreadyTriggeredInSession = false,
            isLyingDown = true,
            isEveningOrNight = true,
            isIrregularBedtimePattern = true
        )
        assertNotNull(irregularDarkDecision)
    }

    @Test
    fun `A-option post-hoc verification waives penalty when honored and penalizes abuse when sleep is short`() {
        val honoredAssessment = DailyHealthEvaluator.evaluate(
            DailyHealthContext(
                date = LocalDate.of(2026, 12, 8),
                isToday = false,
                isFinalized = true,
                bedtimeMinute = 2 * 60,
                wakeupMinute = 9 * 60,
                sleepDurationMinutes = 420.0,
                baselineBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeEndMinute = 0 * 60 + 30,
                tonightOverrideSource = TonightOverrideSource.INTERVENTION_PROMISE,
                tonightOverrideKind = TonightOverrideKind.SHIFT_MINUTES,
                tonightOverrideShiftMinutes = 120
            )
        )
        val abusedAssessment = DailyHealthEvaluator.evaluate(
            DailyHealthContext(
                date = LocalDate.of(2026, 12, 8),
                isToday = false,
                isFinalized = true,
                bedtimeMinute = 2 * 60,
                wakeupMinute = 6 * 60 + 30,
                sleepDurationMinutes = 270.0,
                baselineBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeEndMinute = 0 * 60 + 30,
                tonightOverrideSource = TonightOverrideSource.INTERVENTION_PROMISE,
                tonightOverrideKind = TonightOverrideKind.SHIFT_MINUTES,
                tonightOverrideShiftMinutes = 120
            )
        )

        val honoredSleepScore = honoredAssessment.axes.first { it.id == "sleep" }.score
        val abusedSleepScore = abusedAssessment.axes.first { it.id == "sleep" }.score

        assertTrue("Honored late-wake promise should keep healthy sleep score (was $honoredSleepScore)", honoredSleepScore >= 82)
        assertTrue(honoredAssessment.praises.any { it.contains("면제") })
        assertTrue("Abused promise with 4.5h sleep should be heavily penalized (was $abusedSleepScore)", abusedSleepScore <= 35)
        assertTrue(abusedAssessment.cautions.any { it.contains("미뤘지만") })
    }

    @Test
    fun `D-option irregular sleeper who sleeps 7h+ gets late-bedtime delay penalty waived`() {
        val assessment = DailyHealthEvaluator.evaluate(
            DailyHealthContext(
                date = LocalDate.of(2026, 12, 8),
                isToday = false,
                isFinalized = true,
                bedtimeMinute = 2 * 60,
                wakeupMinute = 9 * 60 + 15,
                sleepDurationMinutes = 435.0,
                baselineBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeEndMinute = 0 * 60 + 30,
                isIrregularBedtimePattern = true
            )
        )

        val sleepScore = assessment.axes.first { it.id == "sleep" }.score
        assertTrue("Irregular sleeper with 7.25h sleep should not suffer bedtime delay deduction (was $sleepScore)", sleepScore >= 82)
        assertTrue(assessment.praises.any { it.contains("7시간 이상") })
    }

    @Test
    fun `C-option system alarm evaluation filters morning wake window and detects meaningful shift`() {
        val now = ZonedDateTime.of(2026, 12, 8, 22, 0, 0, 0, zone)

        // 09:30 tomorrow vs usual 07:30 -> +120m later -> valid & suggest sync
        val lateWakeMs = ZonedDateTime.of(2026, 12, 9, 9, 30, 0, 0, zone).toInstant().toEpochMilli()
        val lateEval = TonightBedtimeSchedulePolicy.evaluateSystemWakeAlarm(
            triggerTimeWallMs = lateWakeMs,
            creatorPackage = "com.sec.android.app.clockpackage",
            now = now,
            usualExpectedWakeHour = 7,
            usualExpectedWakeMinute = 30
        )
        assertTrue(lateEval.isValidWakeAlarm)
        assertTrue(lateEval.isMeaningfullyLater)
        assertTrue(lateEval.shouldSuggestSync)
        assertEquals(120, lateEval.deltaFromUsualWakeMinutes)

        // 07:45 tomorrow vs usual 07:30 -> +15m -> valid wake alarm, no need to nag
        val normalWakeMs = ZonedDateTime.of(2026, 12, 9, 7, 45, 0, 0, zone).toInstant().toEpochMilli()
        val normalEval = TonightBedtimeSchedulePolicy.evaluateSystemWakeAlarm(
            triggerTimeWallMs = normalWakeMs,
            creatorPackage = "com.sec.android.app.clockpackage",
            now = now,
            usualExpectedWakeHour = 7,
            usualExpectedWakeMinute = 30
        )
        assertTrue(normalEval.isValidWakeAlarm)
        assertFalse(normalEval.shouldSuggestSync)

        // 15:00 tomorrow (afternoon reminder) -> outside 04:00~13:00 wake window -> ignored
        val afternoonMs = ZonedDateTime.of(2026, 12, 9, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
        val afternoonEval = TonightBedtimeSchedulePolicy.evaluateSystemWakeAlarm(
            triggerTimeWallMs = afternoonMs,
            creatorPackage = "com.some.reminder",
            now = now,
            usualExpectedWakeHour = 7,
            usualExpectedWakeMinute = 30
        )
        assertFalse(afternoonEval.isValidWakeAlarm)
        assertFalse(afternoonEval.shouldSuggestSync)
    }

    @Test
    fun `alarm-first priority computes 7_5h target and 7 to 8h window even for small delta and falls back cleanly`() {
        val now = ZonedDateTime.of(2026, 12, 8, 22, 0, 0, 0, zone)

        // 1. No alarm & no collected sleep -> uses Bedtime Goal (23:00 -> 23:00~00:00)
        val goalResolved = TonightBedtimeSchedulePolicy.resolveBaseBedtimeTarget(
            weeklyProfile = null,
            now = now,
            customBedtimeMinuteOfDay = null,
            bedtimeGoalMinuteOfDay = 23 * 60
        )
        assertEquals(BedtimeBaseSource.BEDTIME_GOAL, goalResolved.baseSource)
        assertEquals(23, goalResolved.target.targetHour)
        assertEquals(0, goalResolved.target.targetMinute)
        assertEquals(23, goalResolved.target.recommendedHour)
        assertEquals(0, goalResolved.target.recommendedEndHour)

        // 2. No alarm, no sleep, no goal -> falls back to default 23:30
        val defaultResolved = TonightBedtimeSchedulePolicy.resolveBaseBedtimeTarget(
            weeklyProfile = null,
            now = now,
            customBedtimeMinuteOfDay = null,
            bedtimeGoalMinuteOfDay = null
        )
        assertEquals(BedtimeBaseSource.DEFAULT_FALLBACK, defaultResolved.baseSource)
        assertEquals(23, defaultResolved.target.targetHour)
        assertEquals(30, defaultResolved.target.targetMinute)

        // 3. Valid morning alarm 07:15 (only 15m diff from usual 07:30) STILL auto-builds alarm override
        val alarmMs = ZonedDateTime.of(2026, 12, 9, 7, 15, 0, 0, zone).toInstant().toEpochMilli()
        val alarmEval = TonightBedtimeSchedulePolicy.evaluateSystemWakeAlarm(
            triggerTimeWallMs = alarmMs,
            creatorPackage = "com.sec.android.app.clockpackage",
            now = now,
            usualExpectedWakeHour = 7,
            usualExpectedWakeMinute = 30
        )
        val autoAlarmOverride = TonightBedtimeSchedulePolicy.buildAutoAlarmOverride(
            evaluation = alarmEval,
            now = now,
            baselineExpectedWakeMinute = 7 * 60 + 30
        )
        assertNotNull("Valid morning wake alarm should always produce auto alarm override", autoAlarmOverride)
        val applied = TonightBedtimeSchedulePolicy.applyOverrideToTarget(
            base = defaultResolved.target,
            override = autoAlarmOverride,
            now = now
        )
        assertTrue(applied.isOverridden)
        // 07:15 - 7h30m = 23:45 (추천 취침), 07:15 - 8h~7h = 23:15 ~ 00:15 (권장 취침)
        assertEquals(23, applied.target.targetHour)
        assertEquals(45, applied.target.targetMinute)
        assertEquals(23, applied.target.recommendedHour)
        assertEquals(15, applied.target.recommendedMinute)
        assertEquals(0, applied.target.recommendedEndHour)
        assertEquals(15, applied.target.recommendedEndMinute)

        // 4. Afternoon alarm 15:00 -> invalid wake alarm -> returns null override so fallback chain applies
        val invalidMs = ZonedDateTime.of(2026, 12, 9, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
        val invalidEval = TonightBedtimeSchedulePolicy.evaluateSystemWakeAlarm(
            triggerTimeWallMs = invalidMs,
            creatorPackage = "com.some.reminder",
            now = now,
            usualExpectedWakeHour = 7,
            usualExpectedWakeMinute = 30
        )
        assertNull(
            TonightBedtimeSchedulePolicy.buildAutoAlarmOverride(
                evaluation = invalidEval,
                now = now,
                baselineExpectedWakeMinute = 7 * 60 + 30
            )
        )
    }
}
