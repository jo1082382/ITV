package com.example.itv.domain.coaching

/**
 * 상황별 자동 사전 개입(약하게 · [CharacterIntensity.GENTLE]) 정책:
 * Jev 확률이 임계값을 넘어 주 개입(보통/강하게)이 실행되기 전에,
 * 시력과 수면 리듬을 해치는 4가지 핵심 위험 맥락을 먼저 감지하여
 * 화면 구석에서 간결한 경고 말풍선으로 위험성을 알려줍니다.
 *
 * 1. [PreInterventionKind.POST_BEDTIME]: 추정·추천·목표 취침 시각 이후 사용
 * 2. [PreInterventionKind.DARK_BRIGHT_SCREEN]: 어두운 곳(≤20 lx)에서 밝은 화면(>75/255) 사용
 * 3. [PreInterventionKind.PRE_BEDTIME_PREP]: 취침 준비 시간(취침 전 1시간 이내) 사용
 * 4. [PreInterventionKind.DARK_DIM_SCREEN]: 어두운 곳(≤20 lx)에서 어두운 화면(≤75/255) 사용
 */
enum class PreInterventionKind(val label: String) {
    /** 추정·추천·목표 취침 시각(또는 권장 마감) 초과: 수면 부족·리듬 붕괴 경고 */
    POST_BEDTIME("추정·추천 취침 시각 초과"),
    /** 권장 취침 시간대(예: 23:00~00:00) 진행 중: 골든타임 수면 안내 */
    IN_RECOMMENDED_BEDTIME("권장 취침 시간대"),
    /** 어두운 환경 + 밝은 화면: 눈부심·시력 피로 급증 경고 */
    DARK_BRIGHT_SCREEN("어두운 곳 밝은 화면"),
    /** 취침 준비 시간(취침 전 60분 이내): 수면 골든타임 보호 경고 */
    PRE_BEDTIME_PREP("취침 준비 시간(전 1시간)"),
    /** 어두운 환경 + 어두운 화면: 암실 시청 눈 피로·수면 지연 경고 */
    DARK_DIM_SCREEN("어두운 곳 어두운 화면")
}

data class PreInterventionDecision(
    val kind: PreInterventionKind,
    val reason: String,
    val bubbleContent: OfferBubbleContent
)

object ContextualPreInterventionPolicy {
    /** 전 모듈(Jev 연속 암실 강도·호환 기준) 공통 암실 조도 상한 (20 lx 이하) */
    const val DARK_LUX_THRESHOLD = 20f
    /** 완전 암실 기준 (5 lx 이하 → 암실 강도 100%) */
    const val FULL_DARK_LUX_THRESHOLD = 5f
    /** 주간 시간대 경계 (07:00 ~ 19:59 주간, 20:00 ~ 06:59 저녁·야간) */
    const val DAYTIME_START_HOUR = 7
    const val DAYTIME_END_HOUR = 20
    /** 그림자 오판정 방지: 주간(07~20시)·비취침·비누움 자세의 실질 암실 기준 (3 lx 이하 — 4~19 lx 머리/책상/손 그림자 차단) */
    const val SHADOW_SAFE_DARK_LUX_DAYTIME = 3f
    /** 그림자 오판정 방지: 저녁·야간(20~07시)·비취침·비누움 자세의 실질 암실 기준 (6 lx 이하 — 암실 내 밝은 화면 반사광 수용) */
    const val SHADOW_SAFE_DARK_LUX_EVENING = 6f
    /** 그림자 오판정 방지: 취침 전후(±1시간/경과) 또는 누운 자세의 실질 암실 기준 (8 lx 이하) */
    const val SHADOW_SAFE_DARK_LUX_BEDTIME = 8f
    /** 밝은 환경 복귀(히스테리시스 이탈) 기준 (20 lx 이상 감지 시 암실 누적 빠른 감쇠·초기화) */
    const val BRIGHT_EXIT_LUX_THRESHOLD = 20f
    /** 밝은 환경이 이 시간 이상 지속되면 누적 암실 시간을 즉시 0으로 초기화 (2초) */
    const val BRIGHT_RESET_HOLD_MS = 2_000L
    /** 밝은 환경에서 누적 암실 시간을 차감하는 배속 (1초당 4초 차감) */
    const val BRIGHT_DECAY_MULTIPLIER = 4L

    /** 어두운 화면 / 밝은 화면 경계 기준 (0..255 중 75 이하 = 어두운 화면, 76 이상 = 밝은 화면) */
    const val DARK_SCREEN_BRIGHTNESS_THRESHOLD = 75
    /** 취침 준비 시간 범위 (추정/추천/목표 취침 시각 전 60분 이내) */
    const val PRE_BEDTIME_PREP_WINDOW_MINUTES = 60

    // 정규 모드 기준 (연속 사용 시간 / 암실 체류 시간)
    const val POST_BEDTIME_DARK_MIN_USED_MS = 2 * 60_000L
    const val POST_BEDTIME_DARK_MIN_DARK_MS = 60_000L
    const val POST_BEDTIME_LIT_MIN_USED_MS = 3 * 60_000L

    const val IN_RECOMMENDED_BEDTIME_DARK_MIN_USED_MS = 3 * 60_000L
    const val IN_RECOMMENDED_BEDTIME_DARK_MIN_DARK_MS = 75_000L
    const val IN_RECOMMENDED_BEDTIME_LIT_MIN_USED_MS = 4 * 60_000L

    const val DARK_BRIGHT_MIN_USED_MS = 3 * 60_000L
    const val DARK_BRIGHT_MIN_DARK_MS = 90_000L
    const val DARK_BRIGHT_DAYTIME_MIN_USED_MS = 4 * 60_000L
    const val DARK_BRIGHT_DAYTIME_MIN_DARK_MS = 3 * 60_000L
    const val DARK_BRIGHT_PRE_BEDTIME_MIN_USED_MS = 2 * 60_000L
    const val DARK_BRIGHT_PRE_BEDTIME_MIN_DARK_MS = 60_000L

    const val PRE_BEDTIME_DARK_MIN_USED_MS = 4 * 60_000L
    const val PRE_BEDTIME_DARK_MIN_DARK_MS = 90_000L
    const val PRE_BEDTIME_LIT_MIN_USED_MS = 5 * 60_000L

    const val DARK_DIM_MIN_USED_MS = 6 * 60_000L
    const val DARK_DIM_MIN_DARK_MS = 3 * 60_000L
    const val DARK_DIM_DAYTIME_MIN_USED_MS = 8 * 60_000L
    const val DARK_DIM_DAYTIME_MIN_DARK_MS = 5 * 60_000L

    // 테스트 모드 기준
    const val TEST_POST_BEDTIME_DARK_MIN_USED_MS = 10_000L
    const val TEST_POST_BEDTIME_DARK_MIN_DARK_MS = 5_000L
    const val TEST_POST_BEDTIME_LIT_MIN_USED_MS = 12_000L

    const val TEST_IN_RECOMMENDED_BEDTIME_DARK_MIN_USED_MS = 12_000L
    const val TEST_IN_RECOMMENDED_BEDTIME_DARK_MIN_DARK_MS = 6_000L
    const val TEST_IN_RECOMMENDED_BEDTIME_LIT_MIN_USED_MS = 15_000L

    const val TEST_DARK_BRIGHT_MIN_USED_MS = 12_000L
    const val TEST_DARK_BRIGHT_MIN_DARK_MS = 6_000L

    const val TEST_PRE_BEDTIME_DARK_MIN_USED_MS = 15_000L
    const val TEST_PRE_BEDTIME_DARK_MIN_DARK_MS = 8_000L
    const val TEST_PRE_BEDTIME_LIT_MIN_USED_MS = 18_000L

    const val TEST_DARK_DIM_MIN_USED_MS = 18_000L
    const val TEST_DARK_DIM_MIN_DARK_MS = 10_000L

    // 취침 경과 상황에서 사전 개입(약하게) 표시 후 전면 취침 케어로 승격되기 전 최소 유예 시간
    const val BEDTIME_CARE_GRACE_MS = 2 * 60_000L
    const val TEST_BEDTIME_CARE_GRACE_MS = 15_000L

    /** 20:00 ~ 06:59 저녁·야간 시간대 여부 */
    fun isEveningOrNightHour(hourOfDay: Int): Boolean {
        return hourOfDay !in DAYTIME_START_HOUR until DAYTIME_END_HOUR
    }

    /** 근접 센서 가림 단일 기준: 근접(isNear) + (조도 미측정 또는 ≤ 10 lx) */
    fun isProximityOccluded(isNear: Boolean, ambientLux: Float?): Boolean {
        return isNear && (ambientLux == null || ambientLux <= 10f)
    }

    /** 단일 조도 기준 호환 헬퍼 (테스트 모드 상한 20 lx 기준) */
    fun isDarkRoom(ambientLux: Float?, isOccluded: Boolean): Boolean {
        return !isOccluded && ambientLux != null && ambientLux <= DARK_LUX_THRESHOLD
    }

    /**
     * 현재 맥락(주간/야간/취침/자세/테스트모드)에 맞는 실질 암실 조도 상한(lx) 반환.
     * - 주간(07~20시) 비취침·비누움: 3 lx
     * - 저녁·야간(20~07시) 비취침·비누움: 6 lx
     * - 취침 시간대 또는 누운 자세: 8 lx
     * - 테스트 모드: 20 lx
     */
    fun effectiveDarkLuxThreshold(
        isBedtimeWindow: Boolean = false,
        isLyingDown: Boolean = false,
        isTestMode: Boolean = false,
        isEveningOrNight: Boolean = false
    ): Float = when {
        isTestMode -> DARK_LUX_THRESHOLD
        isBedtimeWindow || isLyingDown -> SHADOW_SAFE_DARK_LUX_BEDTIME
        isEveningOrNight -> SHADOW_SAFE_DARK_LUX_EVENING
        else -> SHADOW_SAFE_DARK_LUX_DAYTIME
    }

    /**
     * 그림자 가드(최근 밝은 환경 이력) + 시간대(주간/야간/취침) + 자세를 종합한 전 모듈 통합 실질 암실 판정.
     * - 주간·비누움 상태에서는 3 lx 이하 완전 암실만 인정하여 4~19 lx 머리/책상/손 그림자를 차단합니다.
     * - 저녁·야간(20~07시) 비누움은 6 lx 이하, 취침 전후·누운 자세는 8 lx 이하까지 실질 암실로 인정합니다.
     * - 테스트 모드에서는 빠른 검증을 위해 기존 20 lx 기준을 유지하되, 그림자 가드가 명확한 경우만 제외합니다.
     */
    fun isEffectiveDarkRoom(
        ambientLux: Float?,
        isOccluded: Boolean,
        isLikelyShadow: Boolean = false,
        isBedtimeWindow: Boolean = false,
        isLyingDown: Boolean = false,
        isTestMode: Boolean = false,
        isEveningOrNight: Boolean = false
    ): Boolean {
        if (isOccluded || ambientLux == null || !ambientLux.isFinite()) return false
        if (isLikelyShadow) return false
        val threshold = effectiveDarkLuxThreshold(
            isBedtimeWindow = isBedtimeWindow,
            isLyingDown = isLyingDown,
            isTestMode = isTestMode,
            isEveningOrNight = isEveningOrNight
        )
        return ambientLux <= threshold
    }

    /**
     * Jev 확률 보정 · 급암실 이벤트 · 주 개입 사유 점수가 공통으로 사용하는 통합 암실 강도(0.0 ~ 1.0).
     * - 센서 가림 / 그림자 의심 / 실질 암실 미충족 시 0.0
     * - 완전 암실(≤ 5 lx): 1.0 (어두운 방 밝은 화면 반사광 4~5 lx까지 100% 인정)
     * - 5 ~ 8 lx (취침·누움 실질 암실 상한): 1.0 -> 0.65 선형
     * - (테스트 모드 등에서 8 ~ 20 lx가 실질 암실로 통과된 경우): 0.65 -> 0.0 선형
     */
    fun computeUnifiedDarknessLevel(
        ambientLux: Float?,
        isOccluded: Boolean,
        isLikelyShadow: Boolean = false,
        isEffectiveDark: Boolean? = null
    ): Double {
        if (isOccluded || isLikelyShadow || ambientLux == null || !ambientLux.isFinite()) return 0.0
        val dark = isEffectiveDark ?: (ambientLux <= SHADOW_SAFE_DARK_LUX_BEDTIME)
        if (!dark) return 0.0
        return when {
            ambientLux <= FULL_DARK_LUX_THRESHOLD -> 1.0
            ambientLux <= SHADOW_SAFE_DARK_LUX_BEDTIME -> {
                val span = (SHADOW_SAFE_DARK_LUX_BEDTIME - FULL_DARK_LUX_THRESHOLD).coerceAtLeast(1f)
                (1.0 - 0.35 * ((ambientLux - FULL_DARK_LUX_THRESHOLD) / span)).coerceIn(0.65, 1.0)
            }
            ambientLux <= DARK_LUX_THRESHOLD -> {
                val span = (DARK_LUX_THRESHOLD - SHADOW_SAFE_DARK_LUX_BEDTIME).coerceAtLeast(1f)
                (0.65 * ((DARK_LUX_THRESHOLD - ambientLux) / span)).coerceIn(0.0, 0.65)
            }
            else -> 0.0
        }
    }

    data class DarkAccumulationStep(
        val darkAccumulatedMs: Long,
        val brightHoldMs: Long
    )

    /**
     * 암실 체류 시간 누적·감쇠·밝기 리셋을 한 번에 계산하는 순수 상태 전이 함수.
     * - 실질 암실 사용 중: `deltaMs` 누적, 밝은 유지 타이머 0 초기화
     * - 밝은 환경(>= 20 lx): 2초 이상 지속 시 즉시 0 리셋, 그 전에는 4배속 감쇠
     * - 그늘/중간 조도/센서 가림 등 비암실: 1배속 완만 감쇠 (간헐적 그림자 누적 방지)
     */
    fun stepDarkAccumulation(
        currentDarkMs: Long,
        currentBrightHoldMs: Long,
        deltaMs: Long,
        isActivelyUsingTargetApp: Boolean,
        isEffectiveDark: Boolean,
        ambientLux: Float?,
        isOccluded: Boolean
    ): DarkAccumulationStep {
        val dt = deltaMs.coerceIn(0L, 5_000L)
        if (dt == 0L) return DarkAccumulationStep(currentDarkMs, currentBrightHoldMs)

        if (isActivelyUsingTargetApp && isEffectiveDark) {
            return DarkAccumulationStep(
                darkAccumulatedMs = currentDarkMs + dt,
                brightHoldMs = 0L
            )
        }

        val isBrightAmbient = !isOccluded && ambientLux != null && ambientLux >= BRIGHT_EXIT_LUX_THRESHOLD
        if (isBrightAmbient) {
            val nextBright = currentBrightHoldMs + dt
            val nextDark = if (nextBright >= BRIGHT_RESET_HOLD_MS) {
                0L
            } else {
                (currentDarkMs - dt * BRIGHT_DECAY_MULTIPLIER).coerceAtLeast(0L)
            }
            return DarkAccumulationStep(
                darkAccumulatedMs = nextDark,
                brightHoldMs = nextBright
            )
        }

        // 그림자 가드 차단 / 중간 조도(4~19 lx) / 비대상 앱: 누적되지 않고 완만히 감쇠
        return DarkAccumulationStep(
            darkAccumulatedMs = (currentDarkMs - dt).coerceAtLeast(0L),
            brightHoldMs = 0L
        )
    }

    fun isBrightScreenInDark(screenBrightness: Int?): Boolean {
        return screenBrightness != null && screenBrightness > DARK_SCREEN_BRIGHTNESS_THRESHOLD
    }

    fun graceWindowMs(isTestMode: Boolean): Long {
        return if (isTestMode) TEST_BEDTIME_CARE_GRACE_MS else BEDTIME_CARE_GRACE_MS
    }

    /**
     * 현재 환경·화면 밝기·취침 시간대·자세·그림자 여부·누적 사용량을 평가해
     * 주 개입 전 사전 개입(약하게)을 띄울지 결정합니다.
     * 한 세션(휴식 전)에서는 최대 1회만 발동합니다.
     *
     * 권장 취침 구간(`recommendedRangeMinutes != null`, 예: 23:00~00:00, 60분)이 주어지면
     * 3구간(구간 전 / 권장 구간 안 / 마감 초과)으로 분리해 체감에 맞는 문구와 민감도를 적용합니다.
     */
    fun evaluate(
        ambientLux: Float?,
        isOccluded: Boolean,
        bedtimeDistanceMinutes: Int?,
        isPastBedtime: Boolean,
        isApproachingBedtime: Boolean,
        continuousUsedMs: Long,
        darkAccumulatedMs: Long,
        alreadyTriggeredInSession: Boolean,
        isTestMode: Boolean = false,
        screenBrightness: Int? = null,
        isLikelyShadow: Boolean = false,
        isLyingDown: Boolean = false,
        isEveningOrNight: Boolean = false,
        recommendedRangeMinutes: Int? = null,
        recommendedWindowLabel: String? = null,
        isIrregularBedtimePattern: Boolean = false
    ): PreInterventionDecision? {
        if (alreadyTriggeredInSession) return null
        if (isOccluded) return null

        val maxPostMin = com.example.itv.domain.sleep.SleepWakeCyclePolicy.MAX_POST_BEDTIME_MINUTES
        val rangeWidth = recommendedRangeMinutes?.coerceIn(30, 120)
        val inRecommendedWindow = rangeWidth != null &&
            bedtimeDistanceMinutes != null &&
            bedtimeDistanceMinutes in 0 until rangeWidth
        val postBedtime = if (rangeWidth != null && bedtimeDistanceMinutes != null) {
            bedtimeDistanceMinutes in rangeWidth..maxPostMin
        } else {
            isPastBedtime ||
                (bedtimeDistanceMinutes != null && bedtimeDistanceMinutes in 0..maxPostMin)
        }
        val preBedtimePrep = !postBedtime && !inRecommendedWindow && (
            isApproachingBedtime ||
                (bedtimeDistanceMinutes != null && bedtimeDistanceMinutes in -PRE_BEDTIME_PREP_WINDOW_MINUTES..-1)
            )
        val isBedtimeWindow = postBedtime || inRecommendedWindow || preBedtimePrep
        val isDark = isEffectiveDarkRoom(
            ambientLux = ambientLux,
            isOccluded = false,
            isLikelyShadow = isLikelyShadow,
            isBedtimeWindow = isBedtimeWindow,
            isLyingDown = isLyingDown,
            isTestMode = isTestMode,
            isEveningOrNight = isEveningOrNight
        )
        val isDaytimeNonLying = !isEveningOrNight && !isBedtimeWindow && !isLyingDown
        val isBrightScreen = isBrightScreenInDark(screenBrightness)
        val isRecommendedDeadline = rangeWidth != null && bedtimeDistanceMinutes != null && bedtimeDistanceMinutes >= rangeWidth
        val passedMin = when {
            isRecommendedDeadline -> (bedtimeDistanceMinutes - rangeWidth).takeIf { it > 0 }
            postBedtime -> bedtimeDistanceMinutes?.takeIf { it > 0 }
            else -> null
        }
        val remainMin = bedtimeDistanceMinutes?.takeIf { it in -PRE_BEDTIME_PREP_WINDOW_MINUTES..-1 }?.let { -it }
        val remainToRecommendedEndMin = if (inRecommendedWindow) {
            (rangeWidth!! - bedtimeDistanceMinutes!!).coerceAtLeast(1)
        } else null

        // D안: 취침 시각 변동이 큰 불규칙 수면 패턴일 때는 밝은 방에서 시각만으로 취침 사전 개입을 띄우지 않고,
        // 어두운 방(암실) 등 환경·행동 신호가 확인될 때만 취침 케어 흐름으로 진입합니다.
        val allowClockOnlyLitBedtime = !isIrregularBedtimePattern

        // 1순위: 추정·목표 취침 시각 초과 또는 권장 취침 마감 초과 (암실이면 더 빠르게, 밝은 방이어도 경고)
        if (postBedtime && (isDark || allowClockOnlyLitBedtime)) {
            val ready = if (isDark) {
                val minUsed = if (isTestMode) TEST_POST_BEDTIME_DARK_MIN_USED_MS else POST_BEDTIME_DARK_MIN_USED_MS
                val minDark = if (isTestMode) TEST_POST_BEDTIME_DARK_MIN_DARK_MS else POST_BEDTIME_DARK_MIN_DARK_MS
                continuousUsedMs >= minUsed && darkAccumulatedMs >= minDark
            } else {
                val minUsed = if (isTestMode) TEST_POST_BEDTIME_LIT_MIN_USED_MS else POST_BEDTIME_LIT_MIN_USED_MS
                continuousUsedMs >= minUsed
            }
            if (ready) {
                return buildPostBedtimeDecision(
                    passedMin = passedMin,
                    isDark = isDark,
                    isRecommendedDeadline = isRecommendedDeadline,
                    windowLabel = recommendedWindowLabel
                )
            }
        }

        // 2순위: 어두운 곳에서 밝은 화면 사용 (눈부심·망막 피로 급증)
        if (isDark && isBrightScreen) {
            val minUsed = when {
                isTestMode -> TEST_DARK_BRIGHT_MIN_USED_MS
                preBedtimePrep || inRecommendedWindow -> DARK_BRIGHT_PRE_BEDTIME_MIN_USED_MS
                isDaytimeNonLying -> DARK_BRIGHT_DAYTIME_MIN_USED_MS
                else -> DARK_BRIGHT_MIN_USED_MS
            }
            val minDark = when {
                isTestMode -> TEST_DARK_BRIGHT_MIN_DARK_MS
                preBedtimePrep || inRecommendedWindow -> DARK_BRIGHT_PRE_BEDTIME_MIN_DARK_MS
                isDaytimeNonLying -> DARK_BRIGHT_DAYTIME_MIN_DARK_MS
                else -> DARK_BRIGHT_MIN_DARK_MS
            }
            if (continuousUsedMs >= minUsed && darkAccumulatedMs >= minDark) {
                return buildDarkBrightScreenDecision(
                    remainBedtimeMin = remainMin,
                    inRecommendedWindow = inRecommendedWindow,
                    remainToRecommendedEndMin = remainToRecommendedEndMin,
                    recommendedRangeWidth = rangeWidth
                )
            }
        }

        // 3순위: 권장 취침 시간대 진행 중 (예: 23:00~00:00 구간 안 · 골든타임 수면 안내)
        if (inRecommendedWindow && remainToRecommendedEndMin != null && (isDark || allowClockOnlyLitBedtime)) {
            val ready = if (isDark) {
                val minUsed = if (isTestMode) TEST_IN_RECOMMENDED_BEDTIME_DARK_MIN_USED_MS else IN_RECOMMENDED_BEDTIME_DARK_MIN_USED_MS
                val minDark = if (isTestMode) TEST_IN_RECOMMENDED_BEDTIME_DARK_MIN_DARK_MS else IN_RECOMMENDED_BEDTIME_DARK_MIN_DARK_MS
                continuousUsedMs >= minUsed && darkAccumulatedMs >= minDark
            } else {
                val minUsed = if (isTestMode) TEST_IN_RECOMMENDED_BEDTIME_LIT_MIN_USED_MS else IN_RECOMMENDED_BEDTIME_LIT_MIN_USED_MS
                continuousUsedMs >= minUsed
            }
            if (ready) {
                return buildInRecommendedBedtimeDecision(
                    remainToEndMin = remainToRecommendedEndMin,
                    rangeWidth = rangeWidth,
                    isDark = isDark,
                    windowLabel = recommendedWindowLabel
                )
            }
        }

        // 4순위: 취침 준비 시간 (취침 전 1시간 이내 · 암실/조명 모두 지원)
        if (preBedtimePrep && (isDark || allowClockOnlyLitBedtime)) {
            val ready = if (isDark) {
                val minUsed = if (isTestMode) TEST_PRE_BEDTIME_DARK_MIN_USED_MS else PRE_BEDTIME_DARK_MIN_USED_MS
                val minDark = if (isTestMode) TEST_PRE_BEDTIME_DARK_MIN_DARK_MS else PRE_BEDTIME_DARK_MIN_DARK_MS
                continuousUsedMs >= minUsed && darkAccumulatedMs >= minDark
            } else {
                val minUsed = if (isTestMode) TEST_PRE_BEDTIME_LIT_MIN_USED_MS else PRE_BEDTIME_LIT_MIN_USED_MS
                continuousUsedMs >= minUsed
            }
            if (ready) {
                return buildPreBedtimePrepDecision(
                    remainMin = remainMin,
                    isDark = isDark,
                    isRecommended = rangeWidth != null,
                    windowLabel = recommendedWindowLabel
                )
            }
        }

        // 5순위: 어두운 곳에서 어두운 화면 사용 (장시간 암실 시청 피로·수면 지연)
        if (isDark) {
            val minUsed = when {
                isTestMode -> TEST_DARK_DIM_MIN_USED_MS
                isDaytimeNonLying -> DARK_DIM_DAYTIME_MIN_USED_MS
                else -> DARK_DIM_MIN_USED_MS
            }
            val minDark = when {
                isTestMode -> TEST_DARK_DIM_MIN_DARK_MS
                isDaytimeNonLying -> DARK_DIM_DAYTIME_MIN_DARK_MS
                else -> DARK_DIM_MIN_DARK_MS
            }
            if (continuousUsedMs >= minUsed && darkAccumulatedMs >= minDark) {
                return buildDarkDimScreenDecision()
            }
        }

        return null
    }

    /**
     * 취침 시간 경과 상황에서 전면 취침 케어가 바로 발동하려 할 때,
     * 아직 약한 사전 개입을 한 번도 주지 않았다면 약한 개입을 먼저 제공해야 하는지 판정합니다.
     */
    fun shouldPrecedeBedtimeCare(
        isPastBedtime: Boolean,
        ambientLux: Float?,
        isOccluded: Boolean,
        alreadyTriggeredInSession: Boolean
    ): Boolean {
        return isPastBedtime && !isOccluded && !alreadyTriggeredInSession &&
            (ambientLux == null || isDarkRoom(ambientLux, isOccluded) || ambientLux >= 0f)
    }

    fun bedtimeCarePrecedingDecision(
        bedtimePassedMinutes: Int? = null,
        isDarkRoom: Boolean = true,
        recommendedRangeMinutes: Int? = null,
        recommendedWindowLabel: String? = null
    ): PreInterventionDecision {
        val rangeWidth = recommendedRangeMinutes?.coerceIn(30, 120)
        if (rangeWidth != null && bedtimePassedMinutes != null) {
            if (bedtimePassedMinutes in 0 until rangeWidth) {
                return buildInRecommendedBedtimeDecision(
                    remainToEndMin = (rangeWidth - bedtimePassedMinutes).coerceAtLeast(1),
                    rangeWidth = rangeWidth,
                    isDark = isDarkRoom,
                    windowLabel = recommendedWindowLabel
                )
            }
            if (bedtimePassedMinutes >= rangeWidth) {
                return buildPostBedtimeDecision(
                    passedMin = (bedtimePassedMinutes - rangeWidth).takeIf { it > 0 },
                    isDark = isDarkRoom,
                    isRecommendedDeadline = true,
                    windowLabel = recommendedWindowLabel
                )
            }
        }
        return buildPostBedtimeDecision(
            passedMin = bedtimePassedMinutes?.takeIf { it > 0 },
            isDark = isDarkRoom
        )
    }

    private fun buildInRecommendedBedtimeDecision(
        remainToEndMin: Int,
        rangeWidth: Int,
        isDark: Boolean,
        windowLabel: String?
    ): PreInterventionDecision {
        val nearEndThreshold = (rangeWidth / 2).coerceAtMost(20)
        val isNearEnd = remainToEndMin <= nearEndThreshold
        val win = windowLabel?.let { "($it)" } ?: ""
        val badges = buildList {
            if (isNearEnd) {
                add(ReasonBadge("🌙 권장 마감 ${remainToEndMin}분 전", isAlert = true))
            } else {
                add(ReasonBadge("🌙 권장 취침 중", isAlert = true))
            }
            if (isDark) {
                add(ReasonBadge("🌑 암실", isAlert = true))
            }
        }
        val reason = when {
            isNearEnd && isDark -> "권장 취침${win} 마감 ${remainToEndMin}분 전, 어두운 방에서 보고 있어요 🌙"
            isNearEnd -> "권장 취침${win} 마감까지 ${remainToEndMin}분 남았어요 🌙"
            isDark -> "지금이 권장 취침 시간${win}인데 어두운 방에서 보고 있어요 🌙"
            else -> "지금이 권장 취침 시간${win}이에요 🌙"
        }
        return PreInterventionDecision(
            kind = PreInterventionKind.IN_RECOMMENDED_BEDTIME,
            reason = reason,
            bubbleContent = OfferBubbleContent(
                badges = badges,
                headline = if (isNearEnd) "권장 취침 마감이 다가와요 🌙" else "지금이 권장 취침 시간이에요 🌙",
                subline = if (isNearEnd) "곧 마감이에요 · 터치해 쉬기" else "지금 자면 가장 좋아요 · 터치해 쉬기"
            )
        )
    }

    private fun buildPostBedtimeDecision(
        passedMin: Int?,
        isDark: Boolean,
        isRecommendedDeadline: Boolean = false,
        windowLabel: String? = null
    ): PreInterventionDecision {
        val win = windowLabel?.let { "($it)" } ?: ""
        val badges = buildList {
            if (isRecommendedDeadline) {
                if (passedMin != null && passedMin > 0) {
                    add(ReasonBadge("⏰ 권장 마감 +${passedMin}분", isAlert = true))
                } else {
                    add(ReasonBadge("⏰ 권장 취침 마감", isAlert = true))
                }
            } else {
                if (passedMin != null && passedMin > 0) {
                    add(ReasonBadge("⏰ 취침 +${passedMin}분", isAlert = true))
                } else {
                    add(ReasonBadge("⏰ 취침 시간", isAlert = true))
                }
            }
            if (isDark) {
                add(ReasonBadge("🌑 암실", isAlert = true))
            }
        }
        val reason = if (isRecommendedDeadline) {
            when {
                passedMin != null && passedMin > 0 && isDark -> "권장 취침${win} 마감 후 ${passedMin}분 지났고 어두운 방이에요 🌙"
                passedMin != null && passedMin > 0 -> "권장 취침${win} 마감 후 ${passedMin}분 지났어요 🌙"
                isDark -> "권장 취침${win} 마감이 지났고 어두운 방에서 보고 있어요 🌙"
                else -> "권장 취침${win} 마감이 지났어요 🌙"
            }
        } else {
            when {
                passedMin != null && passedMin > 0 && isDark -> "취침 시각보다 ${passedMin}분 지났고 어두운 방이에요 🌙"
                passedMin != null && passedMin > 0 -> "추정·추천 취침 시각보다 ${passedMin}분 지났어요 🌙"
                isDark -> "취침 시간이 지났고 어두운 방에서 보고 있어요 🌙"
                else -> "추정·추천 취침 시각이 지났어요 🌙"
            }
        }
        return PreInterventionDecision(
            kind = PreInterventionKind.POST_BEDTIME,
            reason = reason,
            bubbleContent = OfferBubbleContent(
                badges = badges,
                headline = if (isRecommendedDeadline) "권장 취침 시간이 지났어요 💤" else "취침 시간이 지났어요 💤",
                subline = "내일 피로가 쌓여요 · 터치해 쉬기"
            )
        )
    }

    private fun buildDarkBrightScreenDecision(
        remainBedtimeMin: Int?,
        inRecommendedWindow: Boolean = false,
        remainToRecommendedEndMin: Int? = null,
        recommendedRangeWidth: Int? = null
    ): PreInterventionDecision {
        val nearEndThreshold = ((recommendedRangeWidth ?: 60) / 2).coerceAtMost(20)
        val badges = buildList {
            add(ReasonBadge("⚠️ 암실·밝은 화면", isAlert = true))
            when {
                inRecommendedWindow && remainToRecommendedEndMin != null && remainToRecommendedEndMin <= nearEndThreshold ->
                    add(ReasonBadge("🌙 권장 마감 ${remainToRecommendedEndMin}분 전", isAlert = true))
                inRecommendedWindow ->
                    add(ReasonBadge("🌙 권장 취침 중", isAlert = true))
                remainBedtimeMin != null ->
                    add(ReasonBadge("🛌 취침 ${remainBedtimeMin}분 전", isAlert = true))
            }
        }
        val reason = when {
            inRecommendedWindow && remainToRecommendedEndMin != null && remainToRecommendedEndMin <= nearEndThreshold ->
                "권장 취침 마감 ${remainToRecommendedEndMin}분 전 어두운 곳에서 밝은 화면을 보고 있어요"
            inRecommendedWindow ->
                "권장 취침 시간대에 어두운 곳에서 밝은 화면을 보고 있어요"
            remainBedtimeMin != null ->
                "취침 ${remainBedtimeMin}분 전 어두운 곳에서 밝은 화면을 보고 있어요"
            else ->
                "어두운 곳에서 밝은 화면을 보고 있어 눈이 피로해요"
        }
        return PreInterventionDecision(
            kind = PreInterventionKind.DARK_BRIGHT_SCREEN,
            reason = reason,
            bubbleContent = OfferBubbleContent(
                badges = badges,
                headline = "어두운데 화면이 밝아요 👀",
                subline = "방 불·무드등을 켜거나 밝기를 낮춰보세요 💡"
            )
        )
    }

    private fun buildPreBedtimePrepDecision(
        remainMin: Int?,
        isDark: Boolean,
        isRecommended: Boolean = false,
        windowLabel: String? = null
    ): PreInterventionDecision {
        val win = windowLabel?.let { "($it)" } ?: ""
        val badges = buildList {
            if (remainMin != null) {
                val badgeText = if (isRecommended) "🛌 권장 취침 ${remainMin}분 전" else "🛌 취침 ${remainMin}분 전"
                add(ReasonBadge(badgeText, isAlert = true))
            } else {
                add(ReasonBadge("🛌 취침 준비", isAlert = true))
            }
            if (isDark) {
                add(ReasonBadge("🌑 암실", isAlert = true))
            }
        }
        val reason = if (isRecommended) {
            when {
                remainMin != null && isDark -> "권장 취침${win} 시작 ${remainMin}분 전 어두운 환경에서 보고 있어요 🌙"
                remainMin != null -> "권장 취침${win} 시작까지 ${remainMin}분 남았어요 🌙"
                isDark -> "권장 취침 준비 시간에 어두운 방에서 보고 있어요 🌙"
                else -> "권장 취침${win} 준비 시간이에요 🌙"
            }
        } else {
            when {
                remainMin != null && isDark -> "취침 ${remainMin}분 전 어두운 환경에서 보고 있어요 🌙"
                remainMin != null -> "취침 준비 시간(취침 ${remainMin}분 전)이에요 🌙"
                isDark -> "취침 준비 시간에 어두운 방에서 보고 있어요 🌙"
                else -> "취침 준비 시간(취침 1시간 전)이에요 🌙"
            }
        }
        return PreInterventionDecision(
            kind = PreInterventionKind.PRE_BEDTIME_PREP,
            reason = reason,
            bubbleContent = OfferBubbleContent(
                badges = badges,
                headline = "곧 잘 시간이에요 🌙",
                subline = "화면 빛이 잠을 깨워요 · 터치해 쉬기"
            )
        )
    }

    private fun buildDarkDimScreenDecision(): PreInterventionDecision {
        return PreInterventionDecision(
            kind = PreInterventionKind.DARK_DIM_SCREEN,
            reason = "어두운 곳에서 어두운 화면을 오래 보고 있어요 🌙",
            bubbleContent = OfferBubbleContent(
                badges = listOf(ReasonBadge("🌙 암실·어두운 화면", isAlert = true)),
                headline = "어두운 곳 시청은 지쳐요 🌙",
                subline = "잠들기 어려워져요 · 터치해 쉬기"
            )
        )
    }
}
