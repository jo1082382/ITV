package com.example.itv.domain.records

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepSummaryPolicyTest {

    private val zone = ZoneId.of("Asia/Seoul")

    @Test
    fun `estimateBedtimeWindow returns null when empty`() {
        val result = SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = emptyMap(),
            candidates = emptyList(),
            zone = zone
        )
        assertNull(result)
    }

    @Test
    fun `estimateBedtimeWindow automatically reflects single candidate when unconfirmed`() {
        val date1 = LocalDate.of(2026, 11, 20)
        // 23:00 to 07:00 next day (8 hours = 480 mins)
        val start1 = ZonedDateTime.of(2026, 11, 19, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end1 = ZonedDateTime.of(2026, 11, 20, 7, 0, 0, 0, zone).toInstant().toEpochMilli()

        val singleCandidate = NightSegment(
            wakeDate = date1,
            start = start1,
            end = end1,
            minutes = 480.0,
            briefWakeCount = 0
        )

        val result = SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = emptyMap(),
            candidates = listOf(singleCandidate),
            zone = zone
        )

        assertNotNull(result)
        assertEquals(1, result?.validCount)
        assertEquals(23, result?.avgStartHour)
        assertEquals(0, result?.avgStartMinute)
        assertEquals(7, result?.avgEndHour)
        assertEquals(0, result?.avgEndMinute)
        assertEquals(480L, result?.avgDurationMinutes)
    }

    @Test
    fun `estimateBedtimeWindow ignores multiple candidates when unconfirmed`() {
        val date1 = LocalDate.of(2026, 11, 20)
        val start1 = ZonedDateTime.of(2026, 11, 19, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end1 = ZonedDateTime.of(2026, 11, 20, 3, 0, 0, 0, zone).toInstant().toEpochMilli()

        val start2 = ZonedDateTime.of(2026, 11, 20, 4, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end2 = ZonedDateTime.of(2026, 11, 20, 8, 0, 0, 0, zone).toInstant().toEpochMilli()

        val cand1 = NightSegment(wakeDate = date1, start = start1, end = end1, minutes = 240.0, briefWakeCount = 0)
        val cand2 = NightSegment(wakeDate = date1, start = start2, end = end2, minutes = 240.0, briefWakeCount = 0)

        val result = SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = emptyMap(),
            candidates = listOf(cand1, cand2),
            zone = zone
        )

        assertNull(result)
    }

    @Test
    fun `estimateBedtimeWindow uses user confirmation when available`() {
        val date1 = LocalDate.of(2026, 11, 20)
        val start1 = ZonedDateTime.of(2026, 11, 19, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end1 = ZonedDateTime.of(2026, 11, 20, 6, 0, 0, 0, zone).toInstant().toEpochMilli()

        val cand1 = NightSegment(wakeDate = date1, start = start1, end = end1, minutes = 480.0, briefWakeCount = 0)

        // User confirmed a different custom time: 23:30 ~ 07:30
        val userStart = ZonedDateTime.of(2026, 11, 19, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        val userEnd = ZonedDateTime.of(2026, 11, 20, 7, 30, 0, 0, zone).toInstant().toEpochMilli()

        val confirmations = mapOf(
            date1.toString() to SleepConfirmation(
                date = date1.toString(),
                zoneId = zone.id,
                choice = "SLEEP",
                startMs = userStart,
                endMs = userEnd,
                origin = "USER_PICK",
                updatedAt = System.currentTimeMillis()
            )
        )

        val result = SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = confirmations,
            candidates = listOf(cand1),
            zone = zone
        )

        assertNotNull(result)
        assertEquals(1, result?.validCount)
        assertEquals(23, result?.avgStartHour)
        assertEquals(30, result?.avgStartMinute)
        assertEquals(7, result?.avgEndHour)
        assertEquals(30, result?.avgEndMinute)
        assertEquals(480L, result?.avgDurationMinutes)
    }

    @Test
    fun `estimateBedtimeWindow excludes NOT_SLEEP confirmation even with single candidate`() {
        val date1 = LocalDate.of(2026, 11, 20)
        val start1 = ZonedDateTime.of(2026, 11, 19, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end1 = ZonedDateTime.of(2026, 11, 20, 7, 0, 0, 0, zone).toInstant().toEpochMilli()

        val cand1 = NightSegment(wakeDate = date1, start = start1, end = end1, minutes = 480.0, briefWakeCount = 0)

        val confirmations = mapOf(
            date1.toString() to SleepConfirmation(
                date = date1.toString(),
                zoneId = zone.id,
                choice = "NOT_SLEEP",
                startMs = null,
                endMs = null,
                origin = "USER_PICK",
                updatedAt = System.currentTimeMillis()
            )
        )

        val result = SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = confirmations,
            candidates = listOf(cand1),
            zone = zone
        )

        assertNull(result)
    }

    @Test
    fun `resolveTargetWakeDayOfWeek correctly targets next morning after noon and same morning before noon`() {
        // 월요일 22:00 -> 화요일 아침 기상 목표
        val mondayNight = ZonedDateTime.of(2026, 11, 16, 22, 0, 0, 0, zone) // Monday
        assertEquals(java.time.DayOfWeek.TUESDAY, SleepSummaryPolicy.resolveTargetWakeDayOfWeek(mondayNight))

        // 화요일 02:00 (월요일 밤 늦게까지 깨어있는 심야) -> 화요일 아침 기상 목표
        val tuesdayLateNight = ZonedDateTime.of(2026, 11, 17, 2, 0, 0, 0, zone) // Tuesday 02:00
        assertEquals(java.time.DayOfWeek.TUESDAY, SleepSummaryPolicy.resolveTargetWakeDayOfWeek(tuesdayLateNight))

        // 화요일 23:00 -> 수요일 아침 기상 목표
        val tuesdayNight = ZonedDateTime.of(2026, 11, 17, 23, 0, 0, 0, zone) // Tuesday 23:00
        assertEquals(java.time.DayOfWeek.WEDNESDAY, SleepSummaryPolicy.resolveTargetWakeDayOfWeek(tuesdayNight))
    }

    @Test
    fun `estimateWeeklySleepProfile and getAdaptiveBedtimeTarget adapt to Tuesday early and Wednesday late wake`() {
        // 기록 1: 화요일 기상 (월요일 23:00 취침 ~ 화요일 07:00 기상)
        val tuesdayDate = LocalDate.of(2026, 11, 17) // Tuesday
        val startTue = ZonedDateTime.of(2026, 11, 16, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val endTue = ZonedDateTime.of(2026, 11, 17, 7, 0, 0, 0, zone).toInstant().toEpochMilli()
        val candTue = NightSegment(wakeDate = tuesdayDate, start = startTue, end = endTue, minutes = 480.0, briefWakeCount = 0)

        // 기록 2: 수요일 기상 (화요일 심야 03:00 취침 ~ 수요일 13:00 기상)
        val wednesdayDate = LocalDate.of(2026, 11, 18) // Wednesday
        val startWed = ZonedDateTime.of(2026, 11, 18, 3, 0, 0, 0, zone).toInstant().toEpochMilli()
        val endWed = ZonedDateTime.of(2026, 11, 18, 13, 0, 0, 0, zone).toInstant().toEpochMilli()
        val candWed = NightSegment(wakeDate = wednesdayDate, start = startWed, end = endWed, minutes = 600.0, briefWakeCount = 0)

        val profile = SleepSummaryPolicy.estimateWeeklySleepProfile(
            confirmations = emptyMap(),
            candidates = listOf(candTue, candWed),
            zone = zone
        )

        assertNotNull(profile)
        assertEquals(2, profile?.totalValidDays)

        val tueProfile = profile?.dayProfiles?.get(java.time.DayOfWeek.TUESDAY)
        assertNotNull(tueProfile)
        assertEquals(7, tueProfile?.avgWakeHour)
        assertEquals(23, tueProfile?.avgStartHour)

        val wedProfile = profile?.dayProfiles?.get(java.time.DayOfWeek.WEDNESDAY)
        assertNotNull(wedProfile)
        assertEquals(13, wedProfile?.avgWakeHour)
        assertEquals(3, wedProfile?.avgStartHour)

        // 시나리오 1: 월요일 밤 22:00 -> 내일(화요일) 07:00 기상 패턴에 맞춰 23:00 추정 취침 + 23:00~00:00 권장 취침(7~8h 역산)
        val monday22 = ZonedDateTime.of(2026, 11, 16, 22, 0, 0, 0, zone)
        val targetMon = SleepSummaryPolicy.getAdaptiveBedtimeTarget(profile, monday22)
        assertEquals(23, targetMon.targetHour)
        assertEquals(0, targetMon.targetMinute)
        assertEquals(23, targetMon.recommendedHour)
        assertEquals(0, targetMon.recommendedMinute)
        assertEquals(0, targetMon.recommendedEndHour)
        assertEquals(0, targetMon.recommendedEndMinute)
        assertEquals("23:00~00:00", targetMon.formatRecommendedRange())
        assertEquals(7, targetMon.expectedWakeHour)
        assertTrue(targetMon.isDayOfWeekSpecific)
        assertTrue(targetMon.sourceDescription.contains("내일(화)"))

        // 시나리오 2: 화요일 밤 22:00 -> 내일(수요일) 13:00 기상 패턴에 맞춰 03:00 추정 취침 + 05:00~06:00 권장 취침(7~8h 역산)
        val tuesday22 = ZonedDateTime.of(2026, 11, 17, 22, 0, 0, 0, zone)
        val targetTue = SleepSummaryPolicy.getAdaptiveBedtimeTarget(profile, tuesday22)
        assertEquals(3, targetTue.targetHour)
        assertEquals(0, targetTue.targetMinute)
        assertEquals(5, targetTue.recommendedHour)
        assertEquals(0, targetTue.recommendedMinute)
        assertEquals(6, targetTue.recommendedEndHour)
        assertEquals(0, targetTue.recommendedEndMinute)
        assertEquals("05:00~06:00", targetTue.formatRecommendedRange())
        assertEquals(13, targetTue.expectedWakeHour)
        assertTrue(targetTue.isDayOfWeekSpecific)
        assertTrue(targetTue.sourceDescription.contains("내일(수)"))

        // 시나리오 3: 일요일 밤 22:00 -> 월요일 기상 기록이 없으므로 전체 평균으로 자동 fallback
        val sunday22 = ZonedDateTime.of(2026, 11, 15, 22, 0, 0, 0, zone)
        val targetSun = SleepSummaryPolicy.getAdaptiveBedtimeTarget(profile, sunday22)
        assertFalse(targetSun.isDayOfWeekSpecific)
        assertTrue(targetSun.sourceDescription.contains("전체 2일 평균"))
    }

    @Test
    fun `computeRecommendedBedtimeRange produces 1-hour range matching 7 to 8 hours sleep before wake time`() {
        // 다음날 06:00 기상 -> 8시간 수면 22:00 ~ 7시간 수면 23:00
        val r6 = SleepSummaryPolicy.computeRecommendedBedtimeRange(6, 0)
        assertEquals(22, r6.startHour)
        assertEquals(0, r6.startMinute)
        assertEquals(23, r6.endHour)
        assertEquals(0, r6.endMinute)
        assertEquals("22:00~23:00", r6.formatRange())

        // 다음날 05:00 기상 -> 21:00 ~ 22:00
        val r5 = SleepSummaryPolicy.computeRecommendedBedtimeRange(5, 0)
        assertEquals("21:00~22:00", r5.formatRange())

        // 다음날 08:30 기상 -> 00:30 ~ 01:30
        val r830 = SleepSummaryPolicy.computeRecommendedBedtimeRange(8, 30)
        assertEquals("00:30~01:30", r830.formatRange())
    }

    @Test
    fun `estimateBedtimeWindow learns from multi-candidate day when daytime gap and night sleep are clearly distinct`() {
        val date = LocalDate.of(2026, 11, 20)
        // Night sleep: 00:00 ~ 07:30 (7.5h)
        val nightStart = ZonedDateTime.of(2026, 11, 20, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val nightEnd = ZonedDateTime.of(2026, 11, 20, 7, 30, 0, 0, zone).toInstant().toEpochMilli()
        // Afternoon work/class non-use: 13:00 ~ 16:30 (3.5h)
        val dayStart = ZonedDateTime.of(2026, 11, 20, 13, 0, 0, 0, zone).toInstant().toEpochMilli()
        val dayEnd = ZonedDateTime.of(2026, 11, 20, 16, 30, 0, 0, zone).toInstant().toEpochMilli()

        val nightSeg = NightSegment(wakeDate = date, start = nightStart, end = nightEnd, minutes = 450.0, briefWakeCount = 0)
        val daytimeGap = NightSegment(wakeDate = date, start = dayStart, end = dayEnd, minutes = 210.0, briefWakeCount = 0)

        val window = SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = emptyMap(),
            candidates = listOf(daytimeGap, nightSeg),
            zone = zone
        )
        assertNotNull("Clear night sleep + daytime work gap should be learned automatically", window)
        assertEquals(1, window!!.validCount)
        assertEquals(0, window.avgStartHour)
        assertEquals(0, window.avgStartMinute)
        assertEquals(7, window.avgEndHour)
        assertEquals(30, window.avgEndMinute)
        assertEquals(450L, window.avgDurationMinutes)

        val weekly = SleepSummaryPolicy.estimateWeeklySleepProfile(
            confirmations = emptyMap(),
            candidates = listOf(daytimeGap, nightSeg),
            zone = zone
        )
        assertNotNull(weekly)
        assertEquals(1, weekly!!.totalValidDays)
        assertNotNull(weekly.dayProfiles[date.dayOfWeek])
    }

    @Test
    fun `evaluateBedtimeCountdown transitions across daytime, pre-bedtime, window, and past-deadline`() {
        val target = SleepSummaryPolicy.AdaptiveBedtimeTarget(
            targetHour = 23,
            targetMinute = 30,
            recommendedHour = 23,
            recommendedMinute = 0,
            expectedWakeHour = 7,
            expectedWakeMinute = 0,
            sourceDescription = "테스트",
            isDayOfWeekSpecific = false,
            targetWakeDayOfWeek = java.time.DayOfWeek.TUESDAY,
            recommendedEndHour = 0,
            recommendedEndMinute = 0
        )

        val afternoon = SleepSummaryPolicy.evaluateBedtimeCountdown(
            target = target,
            now = ZonedDateTime.of(2026, 11, 16, 19, 30, 0, 0, zone)
        )
        assertEquals(SleepSummaryPolicy.BedtimeCountdownPhase.DAYTIME, afternoon.phase)
        assertTrue(afternoon.headline.contains("3시간 30분"))

        val preBedtime = SleepSummaryPolicy.evaluateBedtimeCountdown(
            target = target,
            now = ZonedDateTime.of(2026, 11, 16, 22, 15, 0, 0, zone)
        )
        assertEquals(SleepSummaryPolicy.BedtimeCountdownPhase.PRE_BEDTIME, preBedtime.phase)
        assertTrue(preBedtime.headline.contains("45분"))

        val inWindow = SleepSummaryPolicy.evaluateBedtimeCountdown(
            target = target,
            now = ZonedDateTime.of(2026, 11, 16, 23, 20, 0, 0, zone)
        )
        assertEquals(SleepSummaryPolicy.BedtimeCountdownPhase.IN_WINDOW, inWindow.phase)
        assertTrue(inWindow.subLabel.contains("40분"))

        val pastDeadline = SleepSummaryPolicy.evaluateBedtimeCountdown(
            target = target,
            now = ZonedDateTime.of(2026, 11, 17, 0, 35, 0, 0, zone)
        )
        assertEquals(SleepSummaryPolicy.BedtimeCountdownPhase.PAST_DEADLINE, pastDeadline.phase)
        assertTrue(pastDeadline.headline.contains("+35분"))

        val nextMorning = SleepSummaryPolicy.evaluateBedtimeCountdown(
            target = target,
            now = ZonedDateTime.of(2026, 11, 17, 8, 0, 0, 0, zone)
        )
        assertEquals(SleepSummaryPolicy.BedtimeCountdownPhase.DAYTIME, nextMorning.phase)
        assertTrue(nextMorning.headline.contains("15시간"))
    }

    @Test
    fun `computeWeeklySleepRhythmSummary counts healthy 7h nights and circular bedtime spread`() {
        val today = LocalDate.of(2026, 11, 20)
        fun seg(daysAgo: Long, bedH: Int, bedM: Int, durHours: Long): NightSegment {
            val wakeDate = today.minusDays(daysAgo)
            val bedDate = if (bedH >= 18) wakeDate.minusDays(1) else wakeDate
            val start = ZonedDateTime.of(bedDate, java.time.LocalTime.of(bedH, bedM), zone).toInstant().toEpochMilli()
            val end = start + durHours * 3_600_000L
            return NightSegment(wakeDate = wakeDate, start = start, end = end, minutes = durHours * 60.0, briefWakeCount = 0)
        }

        val segments = listOf(
            seg(0, 23, 50, 8), // 8h (healthy), 23:50
            seg(1, 0, 10, 7),  // 7h (healthy), 00:10
            seg(2, 0, 0, 5)    // 5h (short),   00:00
        )

        val summary = SleepSummaryPolicy.computeWeeklySleepRhythmSummary(
            today = today,
            segments = segments,
            confirmations = emptyMap(),
            zone = zone
        )
        assertEquals(3, summary.recordedDays)
        assertEquals(2, summary.healthySleepDays)
        assertNotNull(summary.bedtimeSpreadMinutes)
        assertTrue("Circular spread around midnight (23:50, 00:00, 00:10) should be <= 15m", summary.bedtimeSpreadMinutes!! <= 15)
        assertTrue(summary.stabilityLabel.contains("안정"))
    }
}
