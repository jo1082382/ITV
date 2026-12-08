package com.example.itv.domain.coaching

import com.example.itv.infrastructure.observation.InferredAppCategory
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class RestMissionCatalogTest {

    @Before
    fun setUp() {
        MissionCooldownTracker.clear()
    }

    @Test
    fun longformStaticSelectsComboMissionAsFirstPriority() {
        // 롱폼 시청 중 + 미동 없음 (정적 자세) 환경
        val context = MissionSelectionContext(
            isLongform = true,
            isStationary = true,
            posture = UserPosture.SITTING_OR_STANDING,
            continuousUsedMs = 25 * 60 * 1000L
        )

        // 10회 연속 선택 시에도 콤보 미션 목록에서만 선정되어야 함
        repeat(10) {
            val rec = RestMissionCatalog.pick(
                posture = UserPosture.SITTING_OR_STANDING,
                isStrong = false,
                context = context
            )
            assertTrue("롱폼+미동없음 상황에서는 콤보 미션(isCombo=true)이 1순위로 선정되어야 함: ${rec.title}", rec.isCombo)
            assertTrue(
                "선정된 미션은 COMBO_RECOMMENDATIONS에 속해야 함",
                RestMissionCatalog.COMBO_RECOMMENDATIONS.any { it.title == rec.title }
            )
        }
    }

    @Test
    fun gameAppCategoryPrioritizesGameWristThumbStretching() {
        // 게임 플레이 중 (주간 환경, 롱폼 아님)
        val context = MissionSelectionContext(
            appCategory = InferredAppCategory.GAME,
            isGame = true,
            isLongform = false,
            isStationary = false,
            posture = UserPosture.SITTING_OR_STANDING,
            currentHour = 14
        )

        var gameMissionCount = 0
        val runs = 100
        val seeded = kotlin.random.Random(202601L)
        repeat(runs) {
            MissionCooldownTracker.clear()
            val rec = RestMissionCatalog.pick(
                posture = UserPosture.SITTING_OR_STANDING,
                isStrong = false,
                context = context,
                random = seeded
            )
            if (RestMissionCatalog.GAME_RECOMMENDATIONS.any { it.title == rec.title }) {
                gameMissionCount++
            }
        }

        // 3x 가중치가 반영되어 게임 미션이 높은 비율로 선정되어야 함
        assertTrue("게임 중에는 손목/엄지/손가락 스트레칭 미션이 최소 25% 이상 선정되어야 함 (실제: $gameMissionCount / $runs)", gameMissionCount >= 25)
    }

    @Test
    fun shortformPrioritizesEyeRestAndDopamineCooldown() {
        // 숏폼 시청 중 (주간 환경, 롱폼 아님)
        val context = MissionSelectionContext(
            isShortform = true,
            isLongform = false,
            isStationary = false,
            posture = UserPosture.SITTING_OR_STANDING,
            currentHour = 14
        )

        var shortformMissionCount = 0
        val runs = 100
        val seeded = kotlin.random.Random(202602L)
        repeat(runs) {
            MissionCooldownTracker.clear()
            val rec = RestMissionCatalog.pick(
                posture = UserPosture.SITTING_OR_STANDING,
                isStrong = false,
                context = context,
                random = seeded
            )
            if (RestMissionCatalog.SHORTFORM_RECOMMENDATIONS.any { it.title == rec.title }) {
                shortformMissionCount++
            }
        }

        assertTrue("숏폼 시청 중에는 도파민 쿨다운 및 20-20-20 눈 쉬기 미션이 가중 선택되어야 함 (실제: $shortformMissionCount / $runs)", shortformMissionCount >= 25)
    }

    @Test
    fun nighttimeAndBedtimeCandidatePrioritizesSleepAndEyeRest() {
        // 심야 / 암실 / 취침 후보 환경
        val context = MissionSelectionContext(
            isDarkOrBedtime = true,
            currentHour = 23,
            isLongform = false,
            isStationary = false,
            posture = UserPosture.LYING_DOWN
        )

        var nightOrEyeMissionCount = 0
        val runs = 100
        val seeded = kotlin.random.Random(202603L)
        repeat(runs) {
            MissionCooldownTracker.clear()
            val rec = RestMissionCatalog.pick(
                posture = UserPosture.LYING_DOWN,
                isStrong = false,
                context = context,
                random = seeded
            )
            if (RestMissionCatalog.NIGHT_RECOMMENDATIONS.any { it.title == rec.title } ||
                rec.targetBodyPart == "눈" || rec.targetBodyPart == "두뇌쿨다운") {
                nightOrEyeMissionCount++
            }
        }

        assertTrue("야간/취침 후보 환경에서는 수면 호흡 및 눈 휴식 미션이 주로 선정되어야 함 (실제: $nightOrEyeMissionCount / $runs)", nightOrEyeMissionCount >= 40)
    }

    @Test
    fun missionCooldownTrackerPreventsImmediateRepetition() {
        // 쿨다운 동작 검증: 5개의 콤보 미션 중 연속 3개는 서로 다른 미션이어야 함
        val context = MissionSelectionContext(
            isLongform = true,
            isStationary = true,
            posture = UserPosture.SITTING_OR_STANDING
        )

        val pickedTitles = mutableListOf<String>()
        repeat(3) {
            val rec = RestMissionCatalog.pick(
                posture = UserPosture.SITTING_OR_STANDING,
                isStrong = false,
                context = context
            )
            assertFalse(
                "방금 선택된 미션 '${rec.title}'은 쿨다운 중이 아니어야 함 (현재 쿨다운 목록: ${MissionCooldownTracker.getHistory()})",
                pickedTitles.contains(rec.title)
            )
            pickedTitles.add(rec.title)
        }

        // 3개가 모두 서로 달라야 함
        assertEquals(3, pickedTitles.distinct().size)
        assertEquals(pickedTitles, MissionCooldownTracker.getHistory())

        // 4번째 선택 시, 가장 처음 뽑혔던 미션은 쿨다운에서 해제될 수 있음
        val fourth = RestMissionCatalog.pick(
            posture = UserPosture.SITTING_OR_STANDING,
            isStrong = false,
            context = context
        )
        // 4번째 미션은 최소한 직전 2, 3번째 미션과는 달라야 함
        assertNotEquals(pickedTitles[1], fourth.title)
        assertNotEquals(pickedTitles[2], fourth.title)
    }

    @Test
    fun strongInterventionAlwaysRequiresFacedownAndHonorsCooldown() {
        repeat(5) {
            val rec = RestMissionCatalog.pick(UserPosture.LYING_DOWN, isStrong = true)
            assertTrue("강한 개입은 항상 스마트폰 엎어두기가 필수여야 함", rec.isFacedownRequired)
            assertTrue("강한 개입 미션 제목에 엎어두기가 포함되어야 함", rec.title.contains("엎어두기"))
        }
        assertEquals(3, MissionCooldownTracker.getHistory().size)
    }

    @Test
    fun pickOptionsByDurationMatchesEachTierForGentleAndStrongModes() {
        val daytimeContext = MissionSelectionContext(
            isShortform = true,
            isLongform = false,
            isStationary = false,
            posture = UserPosture.SITTING_OR_STANDING,
            currentHour = 15
        )
        val gentleOptions = RestMissionCatalog.pickOptionsByDuration(
            posture = UserPosture.SITTING_OR_STANDING,
            isStrong = false,
            context = daytimeContext,
            random = kotlin.random.Random(202610L)
        )
        assertEquals(RestDurationOption.entries.toSet(), gentleOptions.keys)
        RestDurationOption.entries.forEach { option ->
            val rec = requireNotNull(gentleOptions[option])
            assertEquals("$option 미션의 durationTier가 일치해야 함", option, rec.durationTier)
            assertFalse("부드러운 개입은 엎어두기 필수가 아니어야 함", rec.isFacedownRequired)
        }
        assertEquals(
            "30초/1분/3분 옵션은 서로 다른 미션 제목이어야 함",
            3,
            gentleOptions.values.map { it.title }.distinct().size
        )
        assertTrue(
            "옵션 미리보기 단계에서는 쿨다운 히스토리를 오염시키지 않아야 함",
            MissionCooldownTracker.getHistory().isEmpty()
        )

        val strongOptions = RestMissionCatalog.pickOptionsByDuration(
            posture = UserPosture.LYING_DOWN,
            isStrong = true,
            context = daytimeContext.copy(posture = UserPosture.LYING_DOWN),
            random = kotlin.random.Random(202611L)
        )
        assertEquals(RestDurationOption.entries.toSet(), strongOptions.keys)
        RestDurationOption.entries.forEach { option ->
            val rec = requireNotNull(strongOptions[option])
            assertEquals("강한 개입 $option 미션의 durationTier가 일치해야 함", option, rec.durationTier)
            assertTrue("강한 개입 $option 미션은 항상 엎어두기가 필수여야 함", rec.isFacedownRequired)
        }
    }

    @Test
    fun twentyTwentyTwentyMissionBelongsToQuickThirtySecondTier() {
        val eye20 = RestMissionCatalog.SHORTFORM_RECOMMENDATIONS.first { it.title.contains("20-20-20") }
        assertEquals(RestDurationOption.QUICK_30S, eye20.durationTier)
    }

    @Test
    fun adaptiveRestTimeDisplayOmitsClockUnderTwoMinutesAndRoundsForThreeMinutes() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        // 14:37:25 UTC 기준
        val baseCal = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.DECEMBER, 8, 14, 37, 25)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val baseMs = baseCal.timeInMillis

        // 30초: 시각 생략, 기간 중심 문구
        val d30 = RestTimeDisplayPolicy.buildTargetDisplay(restSeconds = 30L, prepareSeconds = 10L, nowMillis = baseMs, timeZone = utc)
        assertEquals("30초", d30.durationText)
        assertNull("30초 휴식은 혼동 방지를 위해 절대 시각을 생략해야 함", d30.approxEndTimeText)
        val c30 = RestTimeDisplayPolicy.formatNormalMissionCondition(false, 30L, d30)
        assertTrue(c30.contains("30초 동안 가볍게 쉬어가요"))
        assertFalse(c30.contains("시 "))

        // 1분: 시각 생략, 30초와 뚜렷이 구분되는 기간 문구
        val d60 = RestTimeDisplayPolicy.buildTargetDisplay(restSeconds = 60L, prepareSeconds = 10L, nowMillis = baseMs, timeZone = utc)
        assertEquals("1분", d60.durationText)
        assertNull("1분 휴식은 혼동 방지를 위해 절대 시각을 생략해야 함", d60.approxEndTimeText)
        val c60 = RestTimeDisplayPolicy.formatNormalMissionCondition(false, 60L, d60)
        assertTrue(c60.contains("1분 동안 쉬어가요"))
        assertNotEquals(c30, c60)

        // 3분: 14:37:25 + 10s + 180s = 14:40:35 -> 35초 >= 30초 이므로 반올림하여 약 14시 41분
        val d180Up = RestTimeDisplayPolicy.buildTargetDisplay(restSeconds = 180L, prepareSeconds = 10L, nowMillis = baseMs, timeZone = utc)
        assertEquals("3분", d180Up.durationText)
        assertEquals("약 14시 41분", d180Up.approxEndTimeText)
        val c180 = RestTimeDisplayPolicy.formatNormalMissionCondition(false, 180L, d180Up)
        assertTrue(c180.contains("약 14시 41분까지(3분)"))

        // 반올림 내림 케이스: 14:37:05 + 10s + 180s = 14:40:15 -> 15초 < 30초 이므로 약 14시 40분
        val roundDownCal = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.DECEMBER, 8, 14, 37, 5)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val d180Down = RestTimeDisplayPolicy.buildTargetDisplay(restSeconds = 180L, prepareSeconds = 10L, nowMillis = roundDownCal.timeInMillis, timeZone = utc)
        assertEquals("약 14시 40분", d180Down.approxEndTimeText)
    }
}
