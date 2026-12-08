package com.example.itv.domain.coaching

import org.junit.Assert.*
import org.junit.Test

class ContextualPreInterventionPolicyTest {

    @Test
    fun postBedtimeTriggersInBothDarkAndLitRooms() {
        // 암실 + 1분 사용: 아직 미달 (2분 필요)
        val tooEarlyDark = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = 20,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 60_000L,
            darkAccumulatedMs = 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 40
        )
        assertNull(tooEarlyDark)

        // 암실 + 2분 사용 + 암실 1분 이상: 취침 초과 사전 개입 발동
        val triggeredDark = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = 20,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 2 * 60_000L,
            darkAccumulatedMs = 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 40
        )
        assertNotNull(triggeredDark)
        assertEquals(PreInterventionKind.POST_BEDTIME, triggeredDark!!.kind)
        assertTrue(triggeredDark.bubbleContent.badges.any { it.text.contains("취침 +20분") })
        assertTrue(triggeredDark.bubbleContent.badges.any { it.text.contains("암실") })
        assertTrue(triggeredDark.bubbleContent.headline.length <= 16)

        // 밝은 방(조명 켜짐)에서도 추정/추천 취침 시각 이후 3분 이상이면 사전 개입 발동
        val triggeredLit = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 120f,
            isOccluded = false,
            bedtimeDistanceMinutes = 25,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 3 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            screenBrightness = 150
        )
        assertNotNull(triggeredLit)
        assertEquals(PreInterventionKind.POST_BEDTIME, triggeredLit!!.kind)
        assertEquals(1, triggeredLit.bubbleContent.badges.size)
        assertEquals("⏰ 취침 +25분", triggeredLit.bubbleContent.badges.first().text)
    }

    @Test
    fun darkRoomWithBrightScreenTriggersEyeStrainPreIntervention() {
        // 주간·비누움: 4 lx 그림자나 90초 짧은 암실은 차단되고, 3 lx 이하 완전 암실 3분+ 지속 시 발동
        assertNull(
            ContextualPreInterventionPolicy.evaluate(
                ambientLux = 5f,
                isOccluded = false,
                bedtimeDistanceMinutes = -300,
                isPastBedtime = false,
                isApproachingBedtime = false,
                continuousUsedMs = 5 * 60_000L,
                darkAccumulatedMs = 4 * 60_000L,
                alreadyTriggeredInSession = false,
                screenBrightness = 140,
                isEveningOrNight = false
            )
        )
        assertNull(
            ContextualPreInterventionPolicy.evaluate(
                ambientLux = 2f,
                isOccluded = false,
                bedtimeDistanceMinutes = -300,
                isPastBedtime = false,
                isApproachingBedtime = false,
                continuousUsedMs = 3 * 60_000L,
                darkAccumulatedMs = 90_000L,
                alreadyTriggeredInSession = false,
                screenBrightness = 140,
                isEveningOrNight = false
            )
        )
        val triggeredDaytime = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = -300,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 4 * 60_000L,
            darkAccumulatedMs = 3 * 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 140,
            isEveningOrNight = false
        )
        assertNotNull(triggeredDaytime)
        assertEquals(PreInterventionKind.DARK_BRIGHT_SCREEN, triggeredDaytime!!.kind)
        assertEquals("⚠️ 암실·밝은 화면", triggeredDaytime.bubbleContent.badges.first().text)
        assertTrue(triggeredDaytime.bubbleContent.headline.length <= 16)

        // 야간(20시~07시) 또는 누운 자세에서는 5 lx / 90초 암실만으로 빠르게 발동
        val triggeredEvening = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 5f,
            isOccluded = false,
            bedtimeDistanceMinutes = -180,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 3 * 60_000L,
            darkAccumulatedMs = 90_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 140,
            isEveningOrNight = true
        )
        assertNotNull(triggeredEvening)
        assertEquals(PreInterventionKind.DARK_BRIGHT_SCREEN, triggeredEvening!!.kind)
    }

    @Test
    fun preBedtimePrepWindowTriggersWithinOneHourInBothLitAndDarkRooms() {
        // 취침 90분 전(1시간 밖) + 밝은 방 -> 발동 안 함
        val tooFarFromBedtime = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 100f,
            isOccluded = false,
            bedtimeDistanceMinutes = -90,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 10 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            screenBrightness = 120
        )
        assertNull(tooFarFromBedtime)

        // 취침 40분 전 + 밝은 방 + 5분 사용 -> 취침 준비 시간 사전 개입 발동
        val triggeredLit = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 100f,
            isOccluded = false,
            bedtimeDistanceMinutes = -40,
            isPastBedtime = false,
            isApproachingBedtime = true,
            continuousUsedMs = 5 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            screenBrightness = 120
        )
        assertNotNull(triggeredLit)
        assertEquals(PreInterventionKind.PRE_BEDTIME_PREP, triggeredLit!!.kind)
        assertEquals("🛌 취침 40분 전", triggeredLit.bubbleContent.badges.first().text)

        // 취침 35분 전 + 어두운 방 + 어두운 화면 + 4분 사용 + 암실 90초 -> 취침 준비 + 암실 배지 발동
        val triggeredDark = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 5f,
            isOccluded = false,
            bedtimeDistanceMinutes = -35,
            isPastBedtime = false,
            isApproachingBedtime = true,
            continuousUsedMs = 4 * 60_000L,
            darkAccumulatedMs = 90_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 40
        )
        assertNotNull(triggeredDark)
        assertEquals(PreInterventionKind.PRE_BEDTIME_PREP, triggeredDark!!.kind)
        assertTrue(triggeredDark.bubbleContent.badges.any { it.text.contains("암실") })
    }

    @Test
    fun darkRoomWithDimScreenTriggersAfterSustainedDarkUsage() {
        // 주간·비누움: 3 lx 이하 완전 암실 5분 + 사용 8분 이상이어야 발동 (3분만으로는 미달)
        val tooShortDarkDaytime = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = -400,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 10 * 60_000L,
            darkAccumulatedMs = 3 * 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 35,
            isEveningOrNight = false
        )
        assertNull(tooShortDarkDaytime)

        val triggeredDaytime = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = -400,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 8 * 60_000L,
            darkAccumulatedMs = 5 * 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 35,
            isEveningOrNight = false
        )
        assertNotNull(triggeredDaytime)
        assertEquals(PreInterventionKind.DARK_DIM_SCREEN, triggeredDaytime!!.kind)
        assertEquals("🌙 암실·어두운 화면", triggeredDaytime.bubbleContent.badges.first().text)

        // 야간 또는 누운 자세: 3분 암실 + 6분 사용으로 기존처럼 발동
        val triggeredEvening = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 4f,
            isOccluded = false,
            bedtimeDistanceMinutes = -180,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 6 * 60_000L,
            darkAccumulatedMs = 3 * 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 35,
            isEveningOrNight = true
        )
        assertNotNull(triggeredEvening)
        assertEquals(PreInterventionKind.DARK_DIM_SCREEN, triggeredEvening!!.kind)
    }

    @Test
    fun occludedOrNormalDaytimeOrAlreadyTriggeredNeverFires() {
        // 센서 가림
        assertNull(
            ContextualPreInterventionPolicy.evaluate(
                ambientLux = 0f,
                isOccluded = true,
                bedtimeDistanceMinutes = 30,
                isPastBedtime = true,
                isApproachingBedtime = false,
                continuousUsedMs = 10 * 60_000L,
                darkAccumulatedMs = 10 * 60_000L,
                alreadyTriggeredInSession = false,
                screenBrightness = 120
            )
        )
        // 일상 시간대 밝은 환경
        assertNull(
            ContextualPreInterventionPolicy.evaluate(
                ambientLux = 150f,
                isOccluded = false,
                bedtimeDistanceMinutes = -300,
                isPastBedtime = false,
                isApproachingBedtime = false,
                continuousUsedMs = 15 * 60_000L,
                darkAccumulatedMs = 0L,
                alreadyTriggeredInSession = false,
                screenBrightness = 180
            )
        )
        // 이미 현재 세션에서 사전 개입 발동됨
        assertNull(
            ContextualPreInterventionPolicy.evaluate(
                ambientLux = 2f,
                isOccluded = false,
                bedtimeDistanceMinutes = 30,
                isPastBedtime = true,
                isApproachingBedtime = false,
                continuousUsedMs = 10 * 60_000L,
                darkAccumulatedMs = 10 * 60_000L,
                alreadyTriggeredInSession = true,
                screenBrightness = 40
            )
        )
        // 이미 6시간 이상 지난 기상 후 시간대(+448분 / +460분, isPastBedtime = false)에서는 취침 초과 사전 개입이 절대 발동하지 않음
        assertNull(
            ContextualPreInterventionPolicy.evaluate(
                ambientLux = 150f,
                isOccluded = false,
                bedtimeDistanceMinutes = 448,
                isPastBedtime = false,
                isApproachingBedtime = false,
                continuousUsedMs = 15 * 60_000L,
                darkAccumulatedMs = 0L,
                alreadyTriggeredInSession = false,
                screenBrightness = 180
            )
        )
        assertNull(
            ContextualPreInterventionPolicy.evaluate(
                ambientLux = 150f,
                isOccluded = false,
                bedtimeDistanceMinutes = 460,
                isPastBedtime = false,
                isApproachingBedtime = false,
                continuousUsedMs = 15 * 60_000L,
                darkAccumulatedMs = 0L,
                alreadyTriggeredInSession = false,
                screenBrightness = 180
            )
        )
    }

    @Test
    fun shouldPrecedeBedtimeCareOnlyOnceWhenPastBedtime() {
        assertTrue(
            ContextualPreInterventionPolicy.shouldPrecedeBedtimeCare(
                isPastBedtime = true,
                ambientLux = 3f,
                isOccluded = false,
                alreadyTriggeredInSession = false
            )
        )
        assertFalse(
            ContextualPreInterventionPolicy.shouldPrecedeBedtimeCare(
                isPastBedtime = true,
                ambientLux = 3f,
                isOccluded = false,
                alreadyTriggeredInSession = true
            )
        )
        assertFalse(
            ContextualPreInterventionPolicy.shouldPrecedeBedtimeCare(
                isPastBedtime = false,
                ambientLux = 3f,
                isOccluded = false,
                alreadyTriggeredInSession = false
            )
        )
    }

    @Test
    fun gentleOfferSpeechAlwaysPreservesContextualReasonAcrossAllTones() {
        val reason = "취침 시간이 지났어요. 어두운 방에서 눈이 피로해지고 있어요 🌙"
        CoachingTone.entries.forEach { tone ->
            val candidates = CoachingSpeechCatalog.getCandidates(
                situation = SpeechSituation.GENTLE_OFFER,
                tone = tone,
                reason = reason
            )
            assertTrue("Candidates for $tone should not be empty", candidates.isNotEmpty())
            candidates.forEach { line ->
                assertTrue("Expected contextual reason in $tone speech: $line", line.contains(reason))
            }
        }
    }

    @Test
    fun effectiveDarkRoomBlocksDaytimeHeadShadowAndAllowsBedtimeOrTestMode() {
        // 주간(07~20시)·비누움 자세: 4~12 lx(머리/책상 그림자 구간)는 암실로 판정하지 않음 (3 lx 이하만)
        assertFalse(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 5f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = false,
                isLyingDown = false,
                isTestMode = false,
                isEveningOrNight = false
            )
        )
        assertTrue(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 3f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = false,
                isLyingDown = false,
                isTestMode = false,
                isEveningOrNight = false
            )
        )

        // 저녁·야간(20~07시) 비누움: 6 lx까지 허용(얼굴 반사광 수용), 7 lx는 차단
        assertTrue(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 6f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = false,
                isLyingDown = false,
                isTestMode = false,
                isEveningOrNight = true
            )
        )
        assertFalse(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 7f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = false,
                isLyingDown = false,
                isTestMode = false,
                isEveningOrNight = true
            )
        )

        // 취침 시간대 또는 누운 자세: 8 lx까지 암실 허용, 10 lx는 차단
        assertTrue(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 8f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = true,
                isLyingDown = false,
                isTestMode = false
            )
        )
        assertTrue(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 7f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = false,
                isLyingDown = true,
                isTestMode = false
            )
        )
        assertFalse(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 10f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = true,
                isLyingDown = true,
                isTestMode = false
            )
        )

        // 그림자 가드 발동 시 2 lx라도 암실 차단
        assertFalse(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 2f,
                isOccluded = false,
                isLikelyShadow = true,
                isBedtimeWindow = true,
                isLyingDown = true,
                isTestMode = false
            )
        )

        // 테스트 모드: 20 lx까지 허용하되 그림자 가드 발동 시 차단
        assertTrue(
            ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                ambientLux = 18f,
                isOccluded = false,
                isLikelyShadow = false,
                isBedtimeWindow = false,
                isLyingDown = false,
                isTestMode = true
            )
        )
    }

    @Test
    fun likelyShadowBlocksDarkPreInterventionButPreservesLitBedtimeWarning() {
        // 밝은 방에서 머리 그림자로 2 lx가 찍혀도 isLikelyShadow=true면 암실 사전 개입 차단
        val blockedDaytime = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = -300,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 10 * 60_000L,
            darkAccumulatedMs = 5 * 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 180,
            isLikelyShadow = true
        )
        assertNull(blockedDaytime)

        // 취침 초과 + 3분 이상 사용 + isLikelyShadow=true -> 취침 경과는 울리되 '암실' 배지는 붙지 않음
        val litPostBedtime = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 2f,
            isOccluded = false,
            bedtimeDistanceMinutes = 25,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 3 * 60_000L,
            darkAccumulatedMs = 2 * 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 150,
            isLikelyShadow = true
        )
        assertNotNull(litPostBedtime)
        assertEquals(PreInterventionKind.POST_BEDTIME, litPostBedtime!!.kind)
        assertFalse(litPostBedtime.bubbleContent.badges.any { it.text.contains("암실") })
    }

    @Test
    fun stepDarkAccumulationDecaysInShadowAndResetsQuicklyInBrightLight() {
        // 1. 실질 암실 사용 중 누적
        val s1 = ContextualPreInterventionPolicy.stepDarkAccumulation(
            currentDarkMs = 20_000L,
            currentBrightHoldMs = 0L,
            deltaMs = 1_000L,
            isActivelyUsingTargetApp = true,
            isEffectiveDark = true,
            ambientLux = 2f,
            isOccluded = false
        )
        assertEquals(21_000L, s1.darkAccumulatedMs)
        assertEquals(0L, s1.brightHoldMs)

        // 2. 그림자/중간 조도(12 lx < 20 lx)에서는 1배속 완만 감쇠 (누적 방지)
        val s2 = ContextualPreInterventionPolicy.stepDarkAccumulation(
            currentDarkMs = s1.darkAccumulatedMs,
            currentBrightHoldMs = s1.brightHoldMs,
            deltaMs = 1_000L,
            isActivelyUsingTargetApp = true,
            isEffectiveDark = false,
            ambientLux = 12f,
            isOccluded = false
        )
        assertEquals(20_000L, s2.darkAccumulatedMs)
        assertEquals(0L, s2.brightHoldMs)

        // 3. 밝은 환경(>= 20 lx) 1초: 4배속 감쇠 (20s -> 16s)
        val s3 = ContextualPreInterventionPolicy.stepDarkAccumulation(
            currentDarkMs = s2.darkAccumulatedMs,
            currentBrightHoldMs = s2.brightHoldMs,
            deltaMs = 1_000L,
            isActivelyUsingTargetApp = true,
            isEffectiveDark = false,
            ambientLux = 22f,
            isOccluded = false
        )
        assertEquals(16_000L, s3.darkAccumulatedMs)
        assertEquals(1_000L, s3.brightHoldMs)

        // 4. 밝은 환경(>= 20 lx) 누적 2초 도달 시 즉시 0으로 리셋
        val s4 = ContextualPreInterventionPolicy.stepDarkAccumulation(
            currentDarkMs = 50_000L,
            currentBrightHoldMs = 1_000L,
            deltaMs = 1_000L,
            isActivelyUsingTargetApp = true,
            isEffectiveDark = false,
            ambientLux = 25f,
            isOccluded = false
        )
        assertEquals(0L, s4.darkAccumulatedMs)
        assertEquals(2_000L, s4.brightHoldMs)

        // 5. deltaMs가 비정상적으로 큰 경우(예: 절전 복귀 60초) 5초로 상한 제한
        val s5 = ContextualPreInterventionPolicy.stepDarkAccumulation(
            currentDarkMs = 0L,
            currentBrightHoldMs = 0L,
            deltaMs = 60_000L,
            isActivelyUsingTargetApp = true,
            isEffectiveDark = true,
            ambientLux = 2f,
            isOccluded = false
        )
        assertEquals(5_000L, s5.darkAccumulatedMs)
    }

    @Test
    fun effectiveBedtimeDistancePrioritizesRecommendedOverEstimated() {
        val withRecommended = com.example.itv.infrastructure.observation.AmbientSnapshot(
            lux = 120f,
            proximityDistanceCm = 5f,
            proximityMaxRangeCm = 5f,
            isNear = false,
            isOccluded = false,
            screenBrightness = 120,
            nightModeActive = true,
            stateLabel = "",
            explanation = "",
            recommendedBedtimeDistanceMinutes = 17,
            bedtimeDistanceMinutes = -103
        )
        assertEquals(17, withRecommended.effectiveBedtimeDistanceMinutes)

        val fallbackEstimated = withRecommended.copy(recommendedBedtimeDistanceMinutes = null)
        assertEquals(-103, fallbackEstimated.effectiveBedtimeDistanceMinutes)

        val windowSnap = withRecommended.copy(
            recommendedBedtimeStartHour = 23,
            recommendedBedtimeStartMinute = 0,
            recommendedBedtimeEndHour = 0,
            recommendedBedtimeEndMinute = 0
        )
        assertTrue(windowSnap.isUsingRecommendedBedtime)
        assertEquals(60, windowSnap.recommendedBedtimeRangeMinutes)
        assertEquals("23:00~00:00", windowSnap.recommendedBedtimeWindowLabel)
    }

    @Test
    fun recommendedBedtimeThreeZonesProduceNaturalPreInterventionCopy() {
        // 1. 22:30 (구간 전 -30분): 취침 준비
        val prep = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 120f,
            isOccluded = false,
            bedtimeDistanceMinutes = -30,
            isPastBedtime = false,
            isApproachingBedtime = true,
            continuousUsedMs = 5 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            recommendedRangeMinutes = 60,
            recommendedWindowLabel = "23:00~00:00"
        )
        assertNotNull(prep)
        assertEquals(PreInterventionKind.PRE_BEDTIME_PREP, prep!!.kind)
        assertTrue(prep.bubbleContent.badges.any { it.text == "🛌 권장 취침 30분 전" })
        assertTrue(prep.reason.contains("23:00~00:00"))

        // 2. 23:15 (권장 구간 초입 +15분): "지났다"가 아닌 "권장 취침 중"
        val earlyWindow = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 120f,
            isOccluded = false,
            bedtimeDistanceMinutes = 15,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 4 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            recommendedRangeMinutes = 60,
            recommendedWindowLabel = "23:00~00:00"
        )
        assertNotNull(earlyWindow)
        assertEquals(PreInterventionKind.IN_RECOMMENDED_BEDTIME, earlyWindow!!.kind)
        assertTrue(earlyWindow.bubbleContent.badges.any { it.text == "🌙 권장 취침 중" })
        assertFalse(earlyWindow.reason.contains("지났"))

        // 3. 23:45 (권장 구간 후반 +45분 · 마감 15분 전): 마감 카운트다운
        val nearEndWindow = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 3f,
            isOccluded = false,
            bedtimeDistanceMinutes = 45,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 3 * 60_000L,
            darkAccumulatedMs = 80_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 40,
            recommendedRangeMinutes = 60,
            recommendedWindowLabel = "23:00~00:00"
        )
        assertNotNull(nearEndWindow)
        assertEquals(PreInterventionKind.IN_RECOMMENDED_BEDTIME, nearEndWindow!!.kind)
        assertTrue(nearEndWindow.bubbleContent.badges.any { it.text == "🌙 권장 마감 15분 전" })

        // 4. 00:10 (권장 마감 10분 초과 · 시작 기준 +70분): "+70분"이 아닌 "권장 마감 +10분"
        val pastDeadline = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 3f,
            isOccluded = false,
            bedtimeDistanceMinutes = 70,
            isPastBedtime = true,
            isApproachingBedtime = false,
            continuousUsedMs = 2 * 60_000L,
            darkAccumulatedMs = 60_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 40,
            recommendedRangeMinutes = 60,
            recommendedWindowLabel = "23:00~00:00"
        )
        assertNotNull(pastDeadline)
        assertEquals(PreInterventionKind.POST_BEDTIME, pastDeadline!!.kind)
        assertTrue(pastDeadline.bubbleContent.badges.any { it.text == "⏰ 권장 마감 +10분" })
        assertTrue(pastDeadline.reason.contains("마감 후 10분"))
        assertFalse(pastDeadline.reason.contains("70분"))

        // 5. bedtimeCarePrecedingDecision 역시 3구간 분리를 준수
        val precedingInWindow = ContextualPreInterventionPolicy.bedtimeCarePrecedingDecision(
            bedtimePassedMinutes = 20,
            isDarkRoom = true,
            recommendedRangeMinutes = 60,
            recommendedWindowLabel = "23:00~00:00"
        )
        assertEquals(PreInterventionKind.IN_RECOMMENDED_BEDTIME, precedingInWindow.kind)

        val precedingPastEnd = ContextualPreInterventionPolicy.bedtimeCarePrecedingDecision(
            bedtimePassedMinutes = 70,
            isDarkRoom = true,
            recommendedRangeMinutes = 60,
            recommendedWindowLabel = "23:00~00:00"
        )
        assertEquals(PreInterventionKind.POST_BEDTIME, precedingPastEnd.kind)
        assertTrue(precedingPastEnd.bubbleContent.badges.any { it.text == "⏰ 권장 마감 +10분" })
    }

    @Test
    fun skippedTonightStillProtectsPitchBlackBrightScreenAndRecommendsMoodLamp() {
        // 오늘 밤 취침 개입 쉬기 상태(bedtimeDistanceMinutes = null)라도 완전 암실 + 밝은 화면이면 눈 보호 발동
        val darkBright = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 3f,
            isOccluded = false,
            bedtimeDistanceMinutes = null,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 3 * 60_000L,
            darkAccumulatedMs = 120_000L,
            alreadyTriggeredInSession = false,
            screenBrightness = 140,
            isEveningOrNight = true
        )
        assertNotNull(darkBright)
        assertEquals(PreInterventionKind.DARK_BRIGHT_SCREEN, darkBright!!.kind)
        assertTrue(darkBright.bubbleContent.subline?.contains("무드등") == true)

        // 무드등·방 불(15 lx 이상)만 켜서 완전 암실을 피하면 암실 눈 보호가 울리지 않음
        val moodLampOn = ContextualPreInterventionPolicy.evaluate(
            ambientLux = 15f,
            isOccluded = false,
            bedtimeDistanceMinutes = null,
            isPastBedtime = false,
            isApproachingBedtime = false,
            continuousUsedMs = 10 * 60_000L,
            darkAccumulatedMs = 0L,
            alreadyTriggeredInSession = false,
            screenBrightness = 160,
            isEveningOrNight = true
        )
        assertNull(moodLampOn)
    }
}
