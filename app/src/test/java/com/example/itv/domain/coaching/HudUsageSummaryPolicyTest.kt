package com.example.itv.domain.coaching

import com.example.itv.infrastructure.observation.SessionAppCategory
import com.example.itv.presentation.components.PuppyMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HudUsageSummaryPolicyTest {

    @Test
    fun `never exposes Jev percentages dynamic thresholds intervention words or weighted math`() {
        val forbiddenTokens = listOf("%", "Jev", "jev", "동적", "기준", "환산", "개입")
        val snapshots = listOf(
            HudTodayUsageSnapshot(),
            HudTodayUsageSnapshot(
                totalPhoneMs = 150L * 60_000L,
                shortformMs = 42L * 60_000L,
                lastNightSleepMinutes = 435.0,
                baselinePhoneDailyMs = 120L * 60_000L,
                baselineShortformDailyMs = 25L * 60_000L,
                recommendedBedtimeMinuteOfDay = 30, // 00:30
                hasLoaded = true,
                isYesterdayStampPending = true,
            ),
            HudTodayUsageSnapshot(
                totalPhoneMs = 20L * 60_000L,
                shortformMs = 5L * 60_000L,
                lastNightSleepMinutes = null,
                recommendedBedtimeMinuteOfDay = 23 * 60 + 30,
                hasLoaded = true,
                isYesterdayStampPending = false,
            ),
        )
        val categories = listOf(
            SessionAppCategory.YOUTUBE_SHORTS to 240_000L,
            SessionAppCategory.YOUTUBE_LONGFORM to 480_000L,
        )

        for (snapshot in snapshots) {
            for (mood in PuppyMood.entries) {
                for (sleeping in listOf(false, true)) {
                    for (nowMin in listOf(10 * 60, 23 * 60 + 45, 50)) {
                        val result = HudUsageSummaryPolicy.build(
                            todayUsage = snapshot,
                            activeMood = mood,
                            isSleeping = sleeping,
                            previewMoodOverride = null,
                            sessionPhysicalMs = 720_000L,
                            activeSessionCategories = categories,
                            nowMinuteOfDay = nowMin,
                        )
                        val allStrings = listOf(
                            result.headerTitle,
                            result.speechBubbleText,
                            result.phoneUsageText,
                            result.phoneSubLabel,
                            result.shortformUsageText,
                            result.shortformSubLabel,
                            result.thirdSlotLabel,
                            result.thirdSlotValue,
                            result.thirdSlotSubLabel,
                            result.riskGaugeTitle,
                            result.sessionCaption,
                            result.footerHintText,
                        )
                        for (text in allStrings) {
                            for (token in forbiddenTokens) {
                                assertFalse(
                                    "MiniMung text must not contain '$token': $text",
                                    text.contains(token),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `fatigue mood progresses through all 5 stages on 25-minute intervention-aligned scale and resets after rest`() {
        fun shortformMood(minutes: Long, hour: Int = 14, minutesUntilBedtime: Int? = null): PuppyMood =
            HudUsageSummaryPolicy.resolveFatigueMood(
                sessionPhysicalMs = minutes * 60_000L,
                activeSessionCategories = if (minutes > 0L) {
                    listOf(SessionAppCategory.YOUTUBE_SHORTS to minutes * 60_000L)
                } else {
                    emptyList()
                },
                hourOfDay = hour,
                minutesUntilBedtime = minutesUntilBedtime,
            )

        assertEquals(PuppyMood.BRIGHT, shortformMood(0))
        assertEquals(PuppyMood.BRIGHT, shortformMood(5))
        assertEquals(PuppyMood.SMILE, shortformMood(6))
        assertEquals(PuppyMood.SAD, shortformMood(12))
        assertEquals(PuppyMood.ANGRY, shortformMood(18))
        assertEquals(PuppyMood.SICK, shortformMood(25))

        // 취침 30분 전(×1.3배 가속): 10분이면 환산 13분(SAD), 15분이면 환산 19.5분(ANGRY)
        assertEquals(PuppyMood.SAD, shortformMood(10, hour = 22, minutesUntilBedtime = 30))
        assertEquals(PuppyMood.ANGRY, shortformMood(15, hour = 22, minutesUntilBedtime = 30))
    }

    @Test
    fun `signedMinutesUntilBedtime handles midnight wraparound accurately`() {
        // 23:30 -> 00:30 = +60 minutes until bedtime
        assertEquals(60, HudUsageSummaryPolicy.signedMinutesUntilBedtime(23 * 60 + 30, 30))
        // 01:00 -> 00:30 = -30 minutes past bedtime
        assertEquals(-30, HudUsageSummaryPolicy.signedMinutesUntilBedtime(60, 30))
        // 00:15 -> 23:45 = -30 minutes past bedtime
        assertEquals(-30, HudUsageSummaryPolicy.signedMinutesUntilBedtime(15, 23 * 60 + 45))
        // 22:00 -> 23:30 = +90 minutes until bedtime
        assertEquals(90, HudUsageSummaryPolicy.signedMinutesUntilBedtime(22 * 60, 23 * 60 + 30))
    }

    @Test
    fun `switches third slot from last night sleep during daytime to recommended bedtime at night`() {
        val snapshot = HudTodayUsageSnapshot(
            totalPhoneMs = 95L * 60_000L,
            shortformMs = 15L * 60_000L,
            lastNightSleepMinutes = 440.0,
            baselinePhoneDailyMs = 180L * 60_000L,
            baselineShortformDailyMs = 30L * 60_000L,
            recommendedBedtimeMinuteOfDay = 30, // 00:30
            hasLoaded = true,
        )

        // Daytime (14:00): shows 간밤 수면
        val daytime = HudUsageSummaryPolicy.build(
            todayUsage = snapshot,
            activeMood = PuppyMood.BRIGHT,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 0L,
            activeSessionCategories = emptyList(),
            nowMinuteOfDay = 14 * 60,
        )
        assertEquals("간밤 수면", daytime.thirdSlotLabel)
        assertEquals("7시간 20분", daytime.thirdSlotValue)
        assertEquals("충분한 수면", daytime.thirdSlotSubLabel)
        assertEquals("평소보다 여유", daytime.phoneSubLabel)
        assertEquals("평소보다 여유", daytime.shortformSubLabel)

        // Nighttime (23:45, 45 min before 00:30): shows 권장 취침
        val nighttime = HudUsageSummaryPolicy.build(
            todayUsage = snapshot,
            activeMood = PuppyMood.BRIGHT,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 0L,
            activeSessionCategories = emptyList(),
            nowMinuteOfDay = 23 * 60 + 45,
        )
        assertEquals("권장 취침", nighttime.thirdSlotLabel)
        assertEquals("00:30", nighttime.thirdSlotValue)
        assertEquals("45분 뒤", nighttime.thirdSlotSubLabel)
        assertTrue(nighttime.speechBubbleText.contains("45분"))
    }

    @Test
    fun `risk gauge climbs sharply during continuous use, recovers cleanly on rest, and starts elevated near bedtime`() {
        val typicalDaySnapshot = HudTodayUsageSnapshot(
            totalPhoneMs = 240L * 60_000L,
            shortformMs = 30L * 60_000L,
            baselinePhoneDailyMs = 240L * 60_000L,
            baselineShortformDailyMs = 30L * 60_000L,
            recommendedBedtimeMinuteOfDay = 23 * 60 + 30,
            hasLoaded = true,
        )

        // 1) 낮에 평소 수준 사용 후 쉬고 있을 때 -> 안전 구간(낮음)으로 깔끔하게 복귀
        val dayResting = HudUsageSummaryPolicy.build(
            todayUsage = typicalDaySnapshot,
            activeMood = PuppyMood.BRIGHT,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 0L,
            activeSessionCategories = emptyList(),
            nowMinuteOfDay = 14 * 60,
        )
        assertEquals(HudRiskGaugeTier.RELAXED, dayResting.riskGaugeTier)
        assertEquals("오늘 위험도 · 낮음", dayResting.riskGaugeTitle)

        // 2) 낮에 숏폼 24분 연속 시청 -> 위험도 크게 상승 (높음)
        val dayLongSession = HudUsageSummaryPolicy.build(
            todayUsage = typicalDaySnapshot,
            activeMood = PuppyMood.ANGRY,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 24L * 60_000L,
            activeSessionCategories = listOf(SessionAppCategory.YOUTUBE_SHORTS to 24L * 60_000L),
            nowMinuteOfDay = 14 * 60,
        )
        assertEquals(HudRiskGaugeTier.HIGH, dayLongSession.riskGaugeTier)
        assertTrue(dayLongSession.riskGaugeFraction - dayResting.riskGaugeFraction >= 0.45f)

        // 3) 취침 30분 전(23:00): 폰을 막 켠 상태(연속 0분)도 취침 가중치로 '주의'에서 높게 시작
        val preBedtimeStart = HudUsageSummaryPolicy.build(
            todayUsage = typicalDaySnapshot,
            activeMood = PuppyMood.BRIGHT,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 0L,
            activeSessionCategories = emptyList(),
            nowMinuteOfDay = 23 * 60,
        )
        assertEquals(HudRiskGaugeTier.CAUTION, preBedtimeStart.riskGaugeTier)
        assertEquals("취침·사용 위험도 · 주의", preBedtimeStart.riskGaugeTitle)

        // 4) 취침 30분 전에 숏폼 14분만 연속 시청해도 '매우 높음' 도달
        val preBedtimeContinuous = HudUsageSummaryPolicy.build(
            todayUsage = typicalDaySnapshot,
            activeMood = PuppyMood.ANGRY,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 14L * 60_000L,
            activeSessionCategories = listOf(SessionAppCategory.YOUTUBE_SHORTS to 14L * 60_000L),
            nowMinuteOfDay = 23 * 60,
        )
        assertEquals(HudRiskGaugeTier.REST_NEEDED, preBedtimeContinuous.riskGaugeTier)
        assertEquals("취침·사용 위험도 · 매우 높음", preBedtimeContinuous.riskGaugeTitle)
        assertTrue(preBedtimeContinuous.riskGaugeFraction > preBedtimeStart.riskGaugeFraction + 0.30f)

        // 5) 취침 시간 40분 초과(00:10) + 10분 연속 시청 -> '매우 높음' + 경과 안내
        val pastBedtime = HudUsageSummaryPolicy.build(
            todayUsage = typicalDaySnapshot,
            activeMood = PuppyMood.ANGRY,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 10L * 60_000L,
            activeSessionCategories = listOf(SessionAppCategory.YOUTUBE_SHORTS to 10L * 60_000L),
            nowMinuteOfDay = 10,
        )
        assertEquals(HudRiskGaugeTier.REST_NEEDED, pastBedtime.riskGaugeTier)
        assertEquals("40분 지남", pastBedtime.thirdSlotSubLabel)
        assertTrue(pastBedtime.speechBubbleText.contains("40분"))
    }

    @Test
    fun `speech bubble matches current risk tier and stays welcoming after rest even with earlier shortform usage`() {
        // 충분히 쉬다 와서 방금 켠 상태 (이전 숏폼 35분 누적이어도 현재 위험도 낮음) -> 숏폼 잔소리 없이 여유 대사
        val restedAfterEarlierShortform = HudUsageSummaryPolicy.build(
            todayUsage = HudTodayUsageSnapshot(
                totalPhoneMs = 90L * 60_000L,
                shortformMs = 35L * 60_000L,
                baselinePhoneDailyMs = 240L * 60_000L,
                baselineShortformDailyMs = 30L * 60_000L,
                hasLoaded = true,
            ),
            activeMood = PuppyMood.BRIGHT,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 0L,
            activeSessionCategories = emptyList(),
            nowMinuteOfDay = 15 * 60,
        )
        assertEquals(HudRiskGaugeTier.RELAXED, restedAfterEarlierShortform.riskGaugeTier)
        assertTrue(restedAfterEarlierShortform.speechBubbleText.contains("잘 쉬다 오셨네요"))
        assertFalse(restedAfterEarlierShortform.speechBubbleText.contains("숏폼"))

        // 연속 사용으로 위험도가 높음 단계에 도달하면 3분 휴식 안내 대사 노출
        val highRisk = HudUsageSummaryPolicy.build(
            todayUsage = HudTodayUsageSnapshot(
                totalPhoneMs = 200L * 60_000L,
                shortformMs = 30L * 60_000L,
                hasLoaded = true,
            ),
            activeMood = PuppyMood.ANGRY,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 25L * 60_000L,
            activeSessionCategories = listOf(SessionAppCategory.YOUTUBE_SHORTS to 25L * 60_000L),
            nowMinuteOfDay = 15 * 60,
        )
        assertEquals(HudRiskGaugeTier.HIGH, highRisk.riskGaugeTier)
        assertTrue(highRisk.speechBubbleText.contains("25분째"))
        assertTrue(highRisk.speechBubbleText.contains("3분만 쉬"))

        // 여유 상태에서 어제 도장 미확정이면 도장 안내 우선
        val stampPending = HudUsageSummaryPolicy.build(
            todayUsage = HudTodayUsageSnapshot(
                totalPhoneMs = 20L * 60_000L,
                shortformMs = 0L,
                hasLoaded = true,
                isYesterdayStampPending = true,
            ),
            activeMood = PuppyMood.BRIGHT,
            isSleeping = false,
            previewMoodOverride = null,
            sessionPhysicalMs = 0L,
            activeSessionCategories = emptyList(),
            nowMinuteOfDay = 10 * 60,
        )
        assertTrue(stampPending.speechBubbleText.contains("어제 강아지 도장"))
        assertEquals("쉬어가는 중", stampPending.sessionCaption)
    }
}
