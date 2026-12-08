package com.example.itv.domain.coaching

import com.example.itv.infrastructure.observation.SessionAppCategory
import com.example.itv.presentation.components.PuppyMood
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 미니 멍 펼침 카드 지표의 강조 톤.
 */
internal enum class HudMetricTone {
    POSITIVE,
    NEUTRAL,
    CAUTION,
    SLEEP,
}

/**
 * 사용량·숏폼·연속 피로·취침 근접도를 종합한 '오늘 위험도 게이지' 5단계.
 * 개입 시점이나 내부 확률(%)을 노출하지 않고, 과사용·수면 방해 위험 수준을 직관적으로 표현합니다.
 */
internal enum class HudRiskGaugeTier(val label: String) {
    RELAXED("낮음"),
    MODERATE("보통"),
    CAUTION("주의"),
    HIGH("높음"),
    REST_NEEDED("매우 높음"),
}

/**
 * 사용자용 미니 멍(플로팅 오버레이) 펼침 카드에 표시할 오늘 사용량·기준선·취침 스냅샷.
 * 내부 개입 확률(Jev %, 동적 임계값 %)이나 환산 가중치 수치는 일절 포함하지 않습니다.
 */
internal data class HudTodayUsageSnapshot(
    val totalPhoneMs: Long = 0L,
    val shortformMs: Long = 0L,
    val lastNightSleepMinutes: Double? = null,
    val baselinePhoneDailyMs: Long? = null,
    val baselineShortformDailyMs: Long? = null,
    val recommendedBedtimeMinuteOfDay: Int? = null,
    val hasLoaded: Boolean = false,
    val isYesterdayStampPending: Boolean = false,
)

/**
 * 미니 멍 펼침 카드의 말풍선 · 3열 요약 · 사용량/취침 위험도 게이지 프레젠테이션 모델.
 */
internal data class HudUsageSummaryPresentation(
    val headerTitle: String,
    val speechBubbleText: String,
    val phoneUsageText: String,
    val phoneSubLabel: String,
    val phoneTone: HudMetricTone,
    val shortformUsageText: String,
    val shortformSubLabel: String,
    val shortformTone: HudMetricTone,
    val thirdSlotLabel: String,
    val thirdSlotValue: String,
    val thirdSlotSubLabel: String,
    val thirdSlotTone: HudMetricTone,
    val riskGaugeFraction: Float,
    val riskGaugeTier: HudRiskGaugeTier,
    val riskGaugeTitle: String,
    val sessionCaption: String,
    val footerHintText: String,
)

/**
 * 미니 멍(사용자용 플로팅 동반자)의 연속 사용 피로도 기반 표정(A안),
 * 개인 기준선 대비 요약, 시간대별 수면/권장 취침 전환, 사용량·취침 위험도 게이지를 계산하는 순수 도메인 정책.
 */
internal object HudUsageSummaryPolicy {

    private const val MINUTE_MS = 60_000L
    private const val DEFAULT_PHONE_BASELINE_MS = 240L * MINUTE_MS // 4시간
    private const val DEFAULT_SHORTFORM_BASELINE_MS = 30L * MINUTE_MS // 30분
    private const val SHORTFORM_CAUTION_THRESHOLD_MS = 30L * MINUTE_MS
    private const val BEDTIME_WINDOW_BEFORE_MINUTES = 180 // 권장 취침 3시간 전부터 표시
    private const val BEDTIME_WINDOW_AFTER_MINUTES = 120 // 권장 취침 2시간 후까지 표시

    // A안: 연속 사용 피로도 환산 분 기준 (실제 환산 개입 15~20분 호흡에 맞춘 25분 만점 스케일)
    // 쉬면 0분으로 리셋되어 즉시 BRIGHT 회복
    private const val SMILE_FATIGUE_MINUTES = 6.0
    private const val SAD_FATIGUE_MINUTES = 12.0
    private const val ANGRY_FATIGUE_MINUTES = 18.0
    private const val SICK_FATIGUE_MINUTES = 25.0
    private const val PRE_BEDTIME_FATIGUE_MULTIPLIER = 1.30
    private const val PRE_BEDTIME_ACCEL_WINDOW_MINUTES = 120

    /**
     * A안: 현재 연속 사용 시간과 콘텐츠 유형(숏폼 집중도), 취침 전·심야 시간대를 반영해
     * 실제 개입 체감(15~20분)과 자연스럽게 호응하는 5단계 강아지 표정을 결정합니다.
     */
    fun resolveFatigueMood(
        sessionPhysicalMs: Long,
        activeSessionCategories: List<Pair<SessionAppCategory, Long>>,
        hourOfDay: Int,
        minutesUntilBedtime: Int? = null,
    ): PuppyMood {
        val fatigueMinutes = computeSessionFatigueMinutes(
            sessionPhysicalMs = sessionPhysicalMs,
            activeSessionCategories = activeSessionCategories,
            hourOfDay = hourOfDay,
            minutesUntilBedtime = minutesUntilBedtime,
        )
        return when {
            fatigueMinutes < SMILE_FATIGUE_MINUTES -> PuppyMood.BRIGHT
            fatigueMinutes < SAD_FATIGUE_MINUTES -> PuppyMood.SMILE
            fatigueMinutes < ANGRY_FATIGUE_MINUTES -> PuppyMood.SAD
            fatigueMinutes < SICK_FATIGUE_MINUTES -> PuppyMood.ANGRY
            else -> PuppyMood.SICK
        }
    }

    internal fun computeSessionFatigueMinutes(
        sessionPhysicalMs: Long,
        activeSessionCategories: List<Pair<SessionAppCategory, Long>>,
        hourOfDay: Int,
        minutesUntilBedtime: Int? = null,
    ): Double {
        val weightedMs = if (activeSessionCategories.isNotEmpty()) {
            activeSessionCategories.sumOf { (category, ms) ->
                val safeMs = ms.coerceAtLeast(0L).toDouble()
                safeMs * fatigueWeightFor(category)
            }
        } else {
            sessionPhysicalMs.coerceAtLeast(0L).toDouble() * 0.5
        }
        val isNearOrPastBedtime = minutesUntilBedtime != null &&
            (minutesUntilBedtime in -BEDTIME_WINDOW_AFTER_MINUTES..PRE_BEDTIME_ACCEL_WINDOW_MINUTES)
        val isLateNight = (hourOfDay >= 23) || (hourOfDay < 5)
        val effectiveMs = if (isNearOrPastBedtime || isLateNight) {
            weightedMs * PRE_BEDTIME_FATIGUE_MULTIPLIER
        } else {
            weightedMs
        }
        return effectiveMs / MINUTE_MS.toDouble()
    }

    private fun fatigueWeightFor(category: SessionAppCategory): Double = when (category) {
        SessionAppCategory.YOUTUBE_SHORTS,
        SessionAppCategory.INSTA_REELS,
        -> 1.0
        SessionAppCategory.FEED_SNS,
        SessionAppCategory.GAME,
        -> 0.60
        SessionAppCategory.YOUTUBE_LONGFORM,
        SessionAppCategory.DOC_MESSENGER,
        SessionAppCategory.WEB_GENERAL,
        -> 0.35
    }

    /**
     * 현재 시각(0..1439)에서 권장 취침 시각(0..1439)까지의 부호 있는 분 차이를 반환합니다.
     * - 양수: 취침까지 남은 분 (예: 23:30 -> 00:30 = +60)
     * - 0: 권장 취침 시각 정각
     * - 음수: 권장 취침을 지난 분 (예: 01:00 -> 00:30 = -30)
     */
    fun signedMinutesUntilBedtime(
        nowMinuteOfDay: Int,
        bedtimeMinuteOfDay: Int,
    ): Int {
        val normNow = ((nowMinuteOfDay % 1440) + 1440) % 1440
        val normBed = ((bedtimeMinuteOfDay % 1440) + 1440) % 1440
        var diff = normBed - normNow
        if (diff > 720) diff -= 1440
        if (diff <= -720) diff += 1440
        return diff
    }

    fun build(
        todayUsage: HudTodayUsageSnapshot,
        activeMood: PuppyMood,
        isSleeping: Boolean,
        previewMoodOverride: PuppyMood?,
        sessionPhysicalMs: Long,
        activeSessionCategories: List<Pair<SessionAppCategory, Long>>,
        nowMinuteOfDay: Int = 14 * 60,
    ): HudUsageSummaryPresentation {
        val normNowMinute = ((nowMinuteOfDay % 1440) + 1440) % 1440
        val hourOfDay = normNowMinute / 60
        val minutesUntilBedtime = todayUsage.recommendedBedtimeMinuteOfDay?.let { bedMin ->
            signedMinutesUntilBedtime(normNowMinute, bedMin)
        }
        val showBedtimeSlot = minutesUntilBedtime != null &&
            (minutesUntilBedtime in -BEDTIME_WINDOW_AFTER_MINUTES..BEDTIME_WINDOW_BEFORE_MINUTES)
        val isPastBedtime = isSleeping || (minutesUntilBedtime != null && minutesUntilBedtime in -BEDTIME_WINDOW_AFTER_MINUTES..0)

        val headerTitle = when {
            isSleeping -> "미니 멍 · 취침 시간 지남"
            previewMoodOverride != null -> "미니 멍 미리보기 · ${friendlyMoodLabel(previewMoodOverride)}"
            isPastBedtime -> "미니 멍 · 이제 잘 시간"
            else -> "미니 멍 · ${friendlyMoodLabel(activeMood)}"
        }

        val hasPhoneData = (todayUsage.hasLoaded) || (todayUsage.totalPhoneMs > 0L)
        val phoneUsageText = if (hasPhoneData) formatTodayDuration(todayUsage.totalPhoneMs) else "집계 중"
        val (phoneSubLabel, phoneTone) = resolvePhoneSubLabel(
            totalPhoneMs = todayUsage.totalPhoneMs,
            baselineMs = todayUsage.baselinePhoneDailyMs,
            hasData = hasPhoneData,
        )

        val hasSfData = (todayUsage.hasLoaded) || (todayUsage.shortformMs > 0L)
        val shortformUsageText = if (hasSfData) formatTodayDuration(todayUsage.shortformMs) else "집계 중"
        val (shortformSubLabel, shortformTone) = resolveShortformSubLabel(
            shortformMs = todayUsage.shortformMs,
            baselineMs = todayUsage.baselineShortformDailyMs,
            hasData = hasSfData,
        )

        val thirdSlot = resolveThirdSlot(
            todayUsage = todayUsage,
            showBedtimeSlot = showBedtimeSlot,
            minutesUntilBedtime = minutesUntilBedtime,
        )

        // 사용량 · 숏폼 · 연속 피로 · 취침 근접도를 종합한 위험도 게이지 (0.08..1.0)
        val fatigueMinutes = computeSessionFatigueMinutes(
            sessionPhysicalMs = sessionPhysicalMs,
            activeSessionCategories = activeSessionCategories,
            hourOfDay = hourOfDay,
            minutesUntilBedtime = minutesUntilBedtime,
        )
        val riskFraction = computeRiskGaugeFraction(
            todayUsage = todayUsage,
            fatigueMinutes = fatigueMinutes,
            isSleeping = isSleeping,
            minutesUntilBedtime = minutesUntilBedtime,
        )
        val riskTier = resolveRiskGaugeTier(riskFraction)
        val riskGaugeTitle = if (isPastBedtime || (minutesUntilBedtime != null && minutesUntilBedtime in 1..60)) {
            "취침·사용 위험도 · ${riskTier.label}"
        } else {
            "오늘 위험도 · ${riskTier.label}"
        }

        val sessionCaption = buildCompactSessionCaption(
            sessionPhysicalMs = sessionPhysicalMs,
            activeSessionCategories = activeSessionCategories,
        )

        val speechBubbleText = buildSpeechBubble(
            isSleeping = isSleeping,
            previewMoodOverride = previewMoodOverride,
            isYesterdayStampPending = todayUsage.isYesterdayStampPending,
            riskTier = riskTier,
            totalPhoneMs = todayUsage.totalPhoneMs,
            sessionPhysicalMs = sessionPhysicalMs,
            minutesUntilBedtime = minutesUntilBedtime,
        )

        val footerHintText = when {
            isSleeping || isPastBedtime -> "화면을 내려놓으면 내일 컨디션이 가벼워져요"
            todayUsage.isYesterdayStampPending &&
                (riskTier == HudRiskGaugeTier.RELAXED || riskTier == HudRiskGaugeTier.MODERATE) ->
                "어제 기록 도장을 찍고 보상을 받아보세요"
            riskTier == HudRiskGaugeTier.CAUTION ||
                riskTier == HudRiskGaugeTier.HIGH ||
                riskTier == HudRiskGaugeTier.REST_NEEDED ->
                "화면 3분 끄면 위험도가 내려가고 다시 웃어요"
            else -> "MungMate에서 오늘의 상세 리포트를 볼 수 있어요"
        }

        return HudUsageSummaryPresentation(
            headerTitle = headerTitle,
            speechBubbleText = speechBubbleText,
            phoneUsageText = phoneUsageText,
            phoneSubLabel = phoneSubLabel,
            phoneTone = phoneTone,
            shortformUsageText = shortformUsageText,
            shortformSubLabel = shortformSubLabel,
            shortformTone = shortformTone,
            thirdSlotLabel = thirdSlot.label,
            thirdSlotValue = thirdSlot.value,
            thirdSlotSubLabel = thirdSlot.subLabel,
            thirdSlotTone = thirdSlot.tone,
            riskGaugeFraction = riskFraction,
            riskGaugeTier = riskTier,
            riskGaugeTitle = riskGaugeTitle,
            sessionCaption = sessionCaption,
            footerHintText = footerHintText,
        )
    }

    private fun computeRiskGaugeFraction(
        todayUsage: HudTodayUsageSnapshot,
        fatigueMinutes: Double,
        isSleeping: Boolean,
        minutesUntilBedtime: Int?,
    ): Float {
        // 1. 하루 누적 배경선 (최대 0.18 + 0.14 = 0.32): 쉬고 돌아왔을 때 안전 구간 복귀를 방해하지 않도록 낮게 유지
        val phoneBaseline = (todayUsage.baselinePhoneDailyMs ?: DEFAULT_PHONE_BASELINE_MS)
            .coerceAtLeast(90L * MINUTE_MS)
            .toDouble()
        val phoneRatio = (todayUsage.totalPhoneMs.coerceAtLeast(0L).toDouble() / phoneBaseline)
            .coerceIn(0.0, 1.4)
        val phoneLoad = ((phoneRatio / 1.35) * 0.18).coerceIn(0.0, 0.18)

        val sfBaseline = (todayUsage.baselineShortformDailyMs ?: DEFAULT_SHORTFORM_BASELINE_MS)
            .coerceIn(20L * MINUTE_MS, 60L * MINUTE_MS)
            .toDouble()
        val sfRatio = (todayUsage.shortformMs.coerceAtLeast(0L).toDouble() / sfBaseline)
            .coerceIn(0.0, 1.5)
        val shortformLoad = ((sfRatio / 1.35) * 0.14).coerceIn(0.0, 0.14)

        // 2. 현재 연속 사용 피로 (최대 0.50, 환산 25분 만점): 오래 볼수록 크게 오르고, 3분 쉬면 0으로 즉시 복귀
        val sessionLoad = ((fatigueMinutes / SICK_FATIGUE_MINUTES) * 0.50).coerceIn(0.0, 0.50)

        // 3. 권장 취침 근접·초과 (최대 0.50): 취침 직전엔 시작점 자체를 높게 끌어올리고 연속 사용 시 매우 높음 도달
        val bedtimeLoad = when {
            isSleeping -> 0.50
            minutesUntilBedtime == null -> 0.0
            minutesUntilBedtime <= -30 -> 0.50
            minutesUntilBedtime <= 0 -> 0.44 + ((-minutesUntilBedtime) / 30.0) * 0.06
            minutesUntilBedtime <= 30 -> 0.32 + ((30 - minutesUntilBedtime) / 30.0) * 0.12
            minutesUntilBedtime <= 60 -> 0.16 + ((60 - minutesUntilBedtime) / 30.0) * 0.16
            minutesUntilBedtime <= 120 -> ((120 - minutesUntilBedtime) / 60.0) * 0.16
            else -> 0.0
        }

        val combined = phoneLoad + shortformLoad + sessionLoad + bedtimeLoad
        // 취침 상태여도 연속 사용이 붙을 때 더 올라갈 여지를 남기되, 기본 시작점은 '높음' 초입(0.68) 보장
        val minimumFloor = if (isSleeping) 0.68 else 0.08
        return combined.coerceIn(minimumFloor, 1.0).toFloat()
    }

    private fun resolveRiskGaugeTier(fraction: Float): HudRiskGaugeTier = when {
        fraction < 0.28f -> HudRiskGaugeTier.RELAXED
        fraction < 0.50f -> HudRiskGaugeTier.MODERATE
        fraction < 0.70f -> HudRiskGaugeTier.CAUTION
        fraction < 0.86f -> HudRiskGaugeTier.HIGH
        else -> HudRiskGaugeTier.REST_NEEDED
    }

    private fun resolvePhoneSubLabel(
        totalPhoneMs: Long,
        baselineMs: Long?,
        hasData: Boolean,
    ): Pair<String, HudMetricTone> {
        if (!hasData) return "불러오는 중" to HudMetricTone.NEUTRAL
        if (baselineMs != null && baselineMs > 0L) {
            val diffMs = totalPhoneMs - baselineMs
            return when {
                diffMs <= -15L * MINUTE_MS -> "평소보다 여유" to HudMetricTone.POSITIVE
                diffMs < 15L * MINUTE_MS -> "평소 수준" to HudMetricTone.NEUTRAL
                else -> "평소보다 +${formatCompactDiffMinutes(diffMs / MINUTE_MS)}" to HudMetricTone.CAUTION
            }
        }
        return when {
            totalPhoneMs < 120L * MINUTE_MS -> "가벼운 편" to HudMetricTone.POSITIVE
            totalPhoneMs < 240L * MINUTE_MS -> "적당한 편" to HudMetricTone.NEUTRAL
            else -> "조금 많은 편" to HudMetricTone.CAUTION
        }
    }

    private fun resolveShortformSubLabel(
        shortformMs: Long,
        baselineMs: Long?,
        hasData: Boolean,
    ): Pair<String, HudMetricTone> {
        if (!hasData) return "불러오는 중" to HudMetricTone.NEUTRAL
        if (shortformMs < MINUTE_MS) {
            return (if (shortformMs == 0L) "깔끔해요" else "1분 미만") to HudMetricTone.POSITIVE
        }
        if (baselineMs != null && baselineMs > 0L) {
            val diffMs = shortformMs - baselineMs
            val isCaution = (shortformMs >= SHORTFORM_CAUTION_THRESHOLD_MS) || (diffMs >= 10L * MINUTE_MS)
            return when {
                diffMs <= -5L * MINUTE_MS -> "평소보다 여유" to if (shortformMs >= SHORTFORM_CAUTION_THRESHOLD_MS) HudMetricTone.CAUTION else HudMetricTone.POSITIVE
                diffMs < 5L * MINUTE_MS -> "평소 수준" to if (isCaution) HudMetricTone.CAUTION else HudMetricTone.NEUTRAL
                else -> "평소보다 +${formatCompactDiffMinutes(diffMs / MINUTE_MS)}" to HudMetricTone.CAUTION
            }
        }
        return when {
            shortformMs < 15L * MINUTE_MS -> "여유 있어요" to HudMetricTone.POSITIVE
            shortformMs < SHORTFORM_CAUTION_THRESHOLD_MS -> "슬슬 조절" to HudMetricTone.NEUTRAL
            else -> "잠깐 쉬어요" to HudMetricTone.CAUTION
        }
    }

    private data class ThirdSlot(
        val label: String,
        val value: String,
        val subLabel: String,
        val tone: HudMetricTone,
    )

    private fun resolveThirdSlot(
        todayUsage: HudTodayUsageSnapshot,
        showBedtimeSlot: Boolean,
        minutesUntilBedtime: Int?,
    ): ThirdSlot {
        val bedMinute = todayUsage.recommendedBedtimeMinuteOfDay
        if (showBedtimeSlot && bedMinute != null && minutesUntilBedtime != null) {
            val clockText = formatClockMinute(bedMinute)
            val (sub, tone) = when {
                minutesUntilBedtime > 60 -> "${formatCompactDiffMinutes(minutesUntilBedtime.toLong())} 뒤" to HudMetricTone.SLEEP
                minutesUntilBedtime > 0 -> "${formatCompactDiffMinutes(minutesUntilBedtime.toLong())} 뒤" to HudMetricTone.CAUTION
                minutesUntilBedtime == 0 -> "지금 잘 시간" to HudMetricTone.CAUTION
                else -> "${formatCompactDiffMinutes(abs(minutesUntilBedtime).toLong())} 지남" to HudMetricTone.CAUTION
            }
            return ThirdSlot(
                label = "권장 취침",
                value = clockText,
                subLabel = sub,
                tone = tone,
            )
        }

        val sleepMins = todayUsage.lastNightSleepMinutes
        val hasSleep = (sleepMins != null) && (sleepMins > 0.0)
        if (!hasSleep) {
            return ThirdSlot(
                label = "간밤 수면",
                value = if (todayUsage.hasLoaded) "기록 대기" else "집계 중",
                subLabel = if (todayUsage.hasLoaded) "수면 탭 확인" else "불러오는 중",
                tone = HudMetricTone.NEUTRAL,
            )
        }
        val (sub, tone) = when {
            sleepMins >= 420.0 -> "충분한 수면" to HudMetricTone.POSITIVE
            sleepMins >= 330.0 -> "무난한 수면" to HudMetricTone.NEUTRAL
            else -> "조금 부족해요" to HudMetricTone.CAUTION
        }
        return ThirdSlot(
            label = "간밤 수면",
            value = formatSleepDuration(sleepMins),
            subLabel = sub,
            tone = tone,
        )
    }

    private fun buildSpeechBubble(
        isSleeping: Boolean,
        previewMoodOverride: PuppyMood?,
        isYesterdayStampPending: Boolean,
        riskTier: HudRiskGaugeTier,
        totalPhoneMs: Long,
        sessionPhysicalMs: Long,
        minutesUntilBedtime: Int?,
    ): String {
        if (previewMoodOverride != null) {
            return previewGuidanceFor(previewMoodOverride)
        }
        val sessionMin = (sessionPhysicalMs / MINUTE_MS).toInt()
        if (isSleeping) {
            return if (sessionMin >= 5) {
                "취침 시간인데 ${sessionMin}분째 보고 있어요. 이제 폰을 내려놓고 푹 쉬어요!"
            } else {
                "취침 시간이 지났어요. 이제 폰을 내려놓고 푹 쉬어 볼까요?"
            }
        }
        val isPastBedtime = minutesUntilBedtime != null &&
            (minutesUntilBedtime in -BEDTIME_WINDOW_AFTER_MINUTES..0)
        val isSoonBedtime = minutesUntilBedtime != null && (minutesUntilBedtime in 1..60)
        if (isYesterdayStampPending &&
            !isPastBedtime &&
            (riskTier == HudRiskGaugeTier.RELAXED || riskTier == HudRiskGaugeTier.MODERATE)
        ) {
            return "어제 강아지 도장이 기다리고 있어요! 앱에서 꾹 찍어주세요"
        }

        return when (riskTier) {
            HudRiskGaugeTier.REST_NEEDED -> when {
                isPastBedtime -> {
                    val pastMin = abs(minutesUntilBedtime)
                    if (pastMin >= 5) {
                        "권장 취침보다 ${formatCompactDiffMinutes(pastMin.toLong())} 지났어요. 지금 멈추고 푹 쉬어요!"
                    } else {
                        "권장 취침 시간이에요! 지금은 화면을 끄고 푹 쉬어야 해요"
                    }
                }
                isSoonBedtime ->
                    "취침 ${formatCompactDiffMinutes(minutesUntilBedtime.toLong())} 전인데 위험도가 매우 높아요. 이제 내려놓을까요?"
                sessionMin >= 5 ->
                    "벌써 ${sessionMin}분째 이어서 보고 있어요. 3분만 쉬고 오면 위험도가 뚝 내려가요!"
                else ->
                    "지금 위험도가 매우 높아요. 3분만 화면을 끄고 눈을 쉬어 볼까요?"
            }
            HudRiskGaugeTier.HIGH -> when {
                isPastBedtime -> {
                    val pastMin = abs(minutesUntilBedtime)
                    if (pastMin >= 5) {
                        "권장 취침보다 ${formatCompactDiffMinutes(pastMin.toLong())} 지났어요. 이제 하루를 마무리해 볼까요?"
                    } else {
                        "이제 권장 취침 시간이에요. 천천히 폰을 내려놓아 볼까요?"
                    }
                }
                isSoonBedtime -> if (sessionMin >= 5) {
                    "취침 ${formatCompactDiffMinutes(minutesUntilBedtime.toLong())} 전이에요. ${sessionMin}분째 보고 있으니 슬슬 멈춰 볼까요?"
                } else {
                    "권장 취침까지 ${formatCompactDiffMinutes(minutesUntilBedtime.toLong())} 남았어요. 잠들기 전엔 짧게만 봐요"
                }
                sessionMin >= 5 ->
                    "${sessionMin}분째 연속 사용 중이에요. 3분만 쉬다 오면 다시 편안해져요!"
                else ->
                    "위험도가 꽤 높아졌어요. 잠깐 3분만 쉬어가는 게 어떨까요?"
            }
            HudRiskGaugeTier.CAUTION -> when {
                isSoonBedtime ->
                    "권장 취침까지 ${formatCompactDiffMinutes(minutesUntilBedtime.toLong())} 남았어요. 슬슬 하루를 마무리해 볼까요?"
                sessionMin >= 5 ->
                    "${sessionMin}분째 이어서 보는 중이에요. 잠깐 3분만 쉬어가면 위험도가 낮아져요"
                else ->
                    "위험도가 주의 단계에 들어섰어요. 조금씩 속도를 늦추고 쉬어가 보세요"
            }
            HudRiskGaugeTier.MODERATE -> when {
                minutesUntilBedtime != null && minutesUntilBedtime in 1..90 ->
                    "취침까지 ${formatCompactDiffMinutes(minutesUntilBedtime.toLong())} 남았어요. 무리하지 않고 차분히 써 볼까요?"
                sessionMin >= 5 ->
                    "지금은 안정적인 리듬이에요! 중간중간 눈을 쉬어주며 사용해 보세요"
                else ->
                    "무난하게 잘 쓰고 있어요! 필요할 때만 가볍게 확인해 볼까요?"
            }
            HudRiskGaugeTier.RELAXED -> when {
                (sessionMin < 3) && (totalPhoneMs >= 15L * MINUTE_MS) ->
                    "잘 쉬다 오셨네요! 지금 위험도가 낮아 아주 여유로운 상태예요"
                else ->
                    "지금 위험도가 낮고 아주 여유로워요! 이대로 차분하게 이어가 볼까요?"
            }
        }
    }

    private fun buildCompactSessionCaption(
        sessionPhysicalMs: Long,
        activeSessionCategories: List<Pair<SessionAppCategory, Long>>,
    ): String {
        if (sessionPhysicalMs < 1_000L) return "쉬어가는 중"
        val totalText = formatSessionDuration(sessionPhysicalMs)
        val topCategory = activeSessionCategories
            .asSequence()
            .filter { (_, ms) -> ms >= 1_000L }
            .maxByOrNull { (_, ms) -> ms }
        return if (topCategory != null && topCategory.second < sessionPhysicalMs - 5_000L) {
            "연속 $totalText · ${topCategory.first.shortLabel} ${formatSessionDuration(topCategory.second)}"
        } else if (topCategory != null) {
            "연속 ${topCategory.first.shortLabel} $totalText"
        } else {
            "연속 $totalText"
        }
    }

    fun friendlyMoodLabel(mood: PuppyMood): String = when (mood) {
        PuppyMood.BRIGHT -> "아주 여유로워요"
        PuppyMood.SMILE -> "좋은 리듬이에요"
        PuppyMood.SAD -> "조금 지쳐 보여요"
        PuppyMood.ANGRY -> "쉬어갈 타이밍"
        PuppyMood.SICK -> "휴식이 필요해요"
    }

    private fun previewGuidanceFor(mood: PuppyMood): String = when (mood) {
        PuppyMood.BRIGHT -> "여유로운 상태의 미니 멍 표정이에요"
        PuppyMood.SMILE -> "안정적인 상태의 미니 멍 표정이에요"
        PuppyMood.SAD -> "조금 피곤해진 상태의 미니 멍 표정이에요"
        PuppyMood.ANGRY -> "휴식을 권하는 상태의 미니 멍 표정이에요"
        PuppyMood.SICK -> "충분한 휴식이 필요한 미니 멍 표정이에요"
    }

    fun formatClockMinute(minuteOfDay: Int): String {
        val norm = ((minuteOfDay % 1440) + 1440) % 1440
        val h = norm / 60
        val m = norm % 60
        return "%02d:%02d".format(h, m)
    }

    fun formatCompactDiffMinutes(minutes: Long): String {
        val safe = minutes.coerceAtLeast(1L)
        val h = safe / 60L
        val m = safe % 60L
        return when {
            (h > 0L) && (m > 0L) -> "${h}시간 ${m}분"
            h > 0L -> "${h}시간"
            else -> "${m}분"
        }
    }

    fun formatTodayDuration(ms: Long): String {
        if (ms <= 0L) return "0분"
        if (ms < MINUTE_MS) return "1분 미만"
        val totalMinutes = (ms / MINUTE_MS).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            (hours > 0) && (minutes > 0) -> "${hours}시간 ${minutes}분"
            hours > 0 -> "${hours}시간"
            else -> "${minutes}분"
        }
    }

    fun formatSessionDuration(ms: Long): String {
        val sec = (ms / 1_000L).coerceAtLeast(0L)
        val hours = sec / 3600L
        val minutes = (sec % 3600L) / 60L
        val remSec = sec % 60L
        return when {
            (hours > 0L) && (minutes > 0L) -> "${hours}시간 ${minutes}분"
            hours > 0L -> "${hours}시간"
            (minutes > 0L) && (remSec > 0L) -> "${minutes}분 ${remSec}초"
            minutes > 0L -> "${minutes}분"
            else -> "${remSec}초"
        }
    }

    fun formatSleepDuration(minutes: Double?): String {
        if ((minutes == null) || !minutes.isFinite() || (minutes <= 0.0)) return "기록 대기"
        val totalMinutes = minutes.roundToInt().coerceAtLeast(1)
        val hours = totalMinutes / 60
        val rem = totalMinutes % 60
        return when {
            (hours > 0) && (rem > 0) -> "${hours}시간 ${rem}분"
            hours > 0 -> "${hours}시간"
            else -> "${rem}분"
        }
    }
}
