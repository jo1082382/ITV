package com.example.itv.domain.reward

import java.time.LocalDate

/**
 * 도장(스탬프) 기반 "하루 주기" 식별 정책.
 *
 * 자정(00:00)이 아니라 **"스탬프를 찍은 후부터 다음 스탬프를 찍기 전까지"**를
 * 하나의 일일 주기로 정의합니다.
 *
 * 캐릭터 쓰다듬기 보상 · 표정 화해뿐 아니라, 추후 일일 광고 시청 한도 ·
 * 일일 미션 한도 등 모든 일일 초기화 기능에서 동일한 주기 키를 공통으로 사용합니다.
 *
 * 규칙:
 * - 아직 스탬프를 한 번도 찍지 않은 초기 상태: [INITIAL_PRE_STAMP_CYCLE_KEY] (`"pre_stamp"`)
 * - 스탬프 기록이 1개 이상 있는 경우: 가장 최근 도장 날짜(`max`) 기반 `"stamp:YYYY-MM-DD"`
 *   - 같은 도장을 다시 보거나(리플레이) 이미 더 최근 도장이 있는 상태에서 과거 누락일을 보충해도
 *     최신 도장 날짜가 유지되므로 중복 초기화가 발생하지 않습니다.
 *   - 다음 날 새 도장을 찍는 순간 최신 도장 날짜가 갱신되며, 새 주기가 즉시 시작됩니다.
 *   - 자정이 지나더라도 다음 도장을 찍기 전까지는 기존 주기가 유지됩니다.
 */
object DailyStampCyclePolicy {
    const val INITIAL_PRE_STAMP_CYCLE_KEY: String = "pre_stamp"
    private const val STAMP_PREFIX: String = "stamp:"

    /**
     * 저장된 도장 날짜 집합(`YYYY-MM-DD`)으로부터 현재 일일 주기 키를 계산합니다.
     */
    fun resolveCycleKey(stampedDates: Set<String>): String {
        val latestDate = stampedDates
            .asSequence()
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .maxOrNull()
        return if (latestDate != null) {
            cycleKeyForStampDate(latestDate)
        } else {
            INITIAL_PRE_STAMP_CYCLE_KEY
        }
    }

    /**
     * 특정 도장 날짜에 대응하는 주기 키를 생성합니다.
     */
    fun cycleKeyForStampDate(date: LocalDate): String = "$STAMP_PREFIX$date"
}
