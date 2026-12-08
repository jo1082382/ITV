package com.example.itv.domain.coaching

/**
 * 사용자가 "쉬기" 선택 직후 원탭으로 고를 수 있는 휴식 시간 3단계.
 *
 * - 30초: 부담 없는 마이크로 휴식 (기본 보상 100%, 20-20-20 눈 휴식·손목 털기 등)
 * - 1분: 가벼운 스트레칭 (단순 2배가 아닌 합리적인 추가 보너스 +5 EXP · +8 P)
 * - 3분: 제대로 리프레시 (넉넉한 추가 보너스 +12 EXP · +20 P + 자발적 휴식 인정 수준 리셋)
 */
enum class RestDurationOption(
    val seconds: Long,
    val testModeSeconds: Long,
    val label: String,
    val shortCaption: String,
    val bonusExp: Long,
    val bonusPoints: Long,
    val bonusBadge: String,
) {
    QUICK_30S(
        seconds = 30L,
        testModeSeconds = 15L,
        label = "30초",
        shortCaption = "눈·손 풀기",
        bonusExp = 0L,
        bonusPoints = 0L,
        bonusBadge = "기본 보상",
    ),
    STANDARD_1M(
        seconds = 60L,
        testModeSeconds = 20L,
        label = "1분",
        shortCaption = "스트레칭",
        bonusExp = 5L,
        bonusPoints = 8L,
        bonusBadge = "+5 EXP · +8P",
    ),
    DEEP_3M(
        seconds = 180L,
        testModeSeconds = 30L,
        label = "3분",
        shortCaption = "리프레시",
        bonusExp = 12L,
        bonusPoints = 20L,
        bonusBadge = "+12 EXP · +20P",
    );

    fun durationSeconds(useTestMode: Boolean): Long =
        if (useTestMode) testModeSeconds else seconds

    fun durationMs(useTestMode: Boolean): Long =
        durationSeconds(useTestMode) * 1000L

    fun displayLabel(useTestMode: Boolean): String =
        if (useTestMode) "${testModeSeconds}초" else label

    companion object {
        /**
         * 현재 연속 사용 시간에 따른 기본 추천 휴식 길이.
         * - 15분 미만: 부담 없는 30초
         * - 15~30분: 1분
         * - 30분 이상: 3분 (언제든 원탭으로 30초/1분 변경 가능)
         */
        fun defaultForUsage(continuousUsedMs: Long): RestDurationOption = when {
            continuousUsedMs >= 30L * 60_000L -> DEEP_3M
            continuousUsedMs >= 15L * 60_000L -> STANDARD_1M
            else -> QUICK_30S
        }

        fun fromNameOrNull(name: String?): RestDurationOption? {
            if (name.isNullOrBlank()) return null
            return entries.firstOrNull { it.name == name }
        }
    }
}

/**
 * 휴식 목표 시간 표시 정보.
 *
 * - 1분 이하(30초·1분 등): 시각 올림으로 인한 혼동(30초와 1분이 같은 분으로 표시되는 현상)을 없애기 위해
 *   절대 시각([approxEndTimeText])을 생략하고 휴식 기간([durationText])만 직관적으로 표기합니다.
 * - 2분 이상(3분 등): 시계를 참고하기 좋도록 가장 가까운 분으로 반올림한 `약 HH시 MM분`을 함께 제공합니다.
 */
data class RestTargetDisplay(
    val durationText: String,
    val approxEndTimeText: String?,
)

object RestTimeDisplayPolicy {
    /** 절대 종료 시각(`약 HH시 MM분`)을 병기하기 시작하는 최소 휴식 길이(초) */
    const val CLOCK_TIME_MIN_SECONDS: Long = 120L

    fun formatDuration(seconds: Long): String {
        val safeSec = seconds.coerceAtLeast(1L)
        val min = safeSec / 60L
        val sec = safeSec % 60L
        return when {
            min > 0L && sec > 0L -> "${min}분 ${sec}초"
            min > 0L -> "${min}분"
            else -> "${sec}초"
        }
    }

    fun buildTargetDisplay(
        restSeconds: Long,
        prepareSeconds: Long = 0L,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault(),
    ): RestTargetDisplay {
        val safeRestSec = restSeconds.coerceAtLeast(1L)
        val durationText = formatDuration(safeRestSec)
        if (safeRestSec < CLOCK_TIME_MIN_SECONDS) {
            return RestTargetDisplay(
                durationText = durationText,
                approxEndTimeText = null,
            )
        }
        val cal = java.util.Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(java.util.Calendar.SECOND, (prepareSeconds.coerceAtLeast(0L) + safeRestSec).toInt())
            // 무조건 올림 대신 가장 가까운 분으로 반올림(30초 이상이면 +1분)
            if (get(java.util.Calendar.SECOND) >= 30) {
                add(java.util.Calendar.MINUTE, 1)
            }
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val approxTime = String.format(
            java.util.Locale.KOREA,
            "약 %02d시 %02d분",
            cal.get(java.util.Calendar.HOUR_OF_DAY),
            cal.get(java.util.Calendar.MINUTE),
        )
        return RestTargetDisplay(
            durationText = durationText,
            approxEndTimeText = approxTime,
        )
    }

    fun formatNormalMissionCondition(
        isFacedownRequired: Boolean,
        restSeconds: Long,
        display: RestTargetDisplay,
    ): String {
        val approx = display.approxEndTimeText
        return if (approx != null) {
            if (isFacedownRequired) {
                "10초 안에 폰을 바닥에 엎어두면 화면이 꺼지고 ${approx}까지(${display.durationText}) 푹 휴식해요."
            } else {
                "10초 안에 화면을 끄고 ${approx}까지(${display.durationText}) 푹 쉬어가요."
            }
        } else {
            if (isFacedownRequired) {
                "10초 안에 폰을 바닥에 엎어두면 화면이 꺼지고 ${display.durationText} 동안 휴식해요."
            } else if (restSeconds <= 30L) {
                "10초 안에 화면을 끄고 ${display.durationText} 동안 가볍게 쉬어가요."
            } else {
                "10초 안에 화면을 끄고 ${display.durationText} 동안 쉬어가요."
            }
        }
    }

    fun formatCountdownGoalBadge(display: RestTargetDisplay): String {
        val approx = display.approxEndTimeText
        return if (approx != null) {
            "목표 · $approx (${display.durationText} 휴식)"
        } else {
            "목표 · ${display.durationText} 휴식"
        }
    }

    fun formatRemainingRestBadge(display: RestTargetDisplay): String {
        val approx = display.approxEndTimeText
        return if (approx != null) {
            "남은 휴식 · ${display.durationText} ($approx)"
        } else {
            "남은 휴식 · ${display.durationText}"
        }
    }
}
