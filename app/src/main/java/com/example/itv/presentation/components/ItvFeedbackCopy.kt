package com.example.itv.presentation.components

import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.infrastructure.theme.SeasonThemeMode

/**
 * ITV 앱 전역의 일시적 안내 문구(Toast 등)를 한곳에서 일관되게 관리합니다.
 *
 * UX Writing 기준:
 * - 토스·당근·카카오 등 국내 주요 소비자 앱의 원칙을 따릅니다:
 *   1) 이모지·과한 감탄부호(!) 제거
 *   2) 일관된 해요체와 능동형 동사(대상 + 결과 1줄 구성)
 *   3) 오류·부족 안내는 탓하지 않고 필요한 조건이나 다음 행동을 차분히 안내
 * - ITV만의 반려 강아지 다이어리 감성을 더해 따뜻하고 손에 잡히는 표현을 사용합니다.
 */
internal object ItvFeedbackCopy {

    // ── 꾸미기 장착 & 구매 ─────────────────────────────────────────

    fun bubbleEquipped(title: String): String =
        "'$title' 말풍선으로 갈아입혔어요"

    fun bubblePurchased(title: String): String =
        "'$title' 말풍선을 열어 바로 갈아입혔어요"

    fun calendarThemeEquipped(title: String): String =
        "'$title' 다이어리 테마로 바꿨어요"

    fun calendarThemePurchased(title: String): String =
        "'$title' 다이어리 테마를 열어 바로 바꿨어요"

    fun seasonEquipped(mode: SeasonThemeMode): String = when (mode) {
        SeasonThemeMode.OFF -> "계절 배경을 끄고 기본 모눈으로 돌아왔어요"
        SeasonThemeMode.AUTO -> "계절에 맞춰 배경이 바뀌도록 켰어요"
        else -> "'${mode.label}' 배경으로 물들였어요"
    }

    fun seasonPurchased(mode: SeasonThemeMode, unlockedAutoSeasonBonus: Boolean): String =
        if (unlockedAutoSeasonBonus) {
            "네 계절을 모두 모아 '자동 계절 전환'도 함께 열렸어요"
        } else {
            "'${mode.label}' 배경을 열어 바로 물들였어요"
        }

    fun stampStyleEquipped(title: String): String =
        "'$title' 도장 테두리로 바꿨어요"

    fun titleEquipped(title: String): String =
        "'$title' 칭호를 달았어요"

    fun profileFrameEquipped(title: String): String =
        "'$title' 프로필 테두리로 갈아입혔어요"

    fun dogChewPurchased(): String =
        "강아지 껌 1개를 간식함에 챙겨뒀어요"

    fun dogChewAlreadyFull(): String =
        "간식함이 이미 가득 찼어요"

    fun insufficientPoints(requiredPoints: Number): String =
        "포인트가 조금 모자라요 (${requiredPoints} P 필요)"

    // ── 스트릭 보호 ────────────────────────────────────────────────

    fun streakProtected(source: StreakProtectionSource, priorStreak: Int, pointCost: Number): String =
        when (source) {
            StreakProtectionSource.SHIELD ->
                "강아지 껌 1개를 건네 ${priorStreak}일 스트릭을 지켰어요"
            StreakProtectionSource.POINTS ->
                "${pointCost} P로 강아지 껌을 건네 ${priorStreak}일 스트릭을 지켰어요"
        }

    fun streakProtectionUnavailable(): String =
        "강아지 껌이나 포인트가 모자라 스트릭을 이어가지 못했어요"

    // ── 휴식·수면·화면 케어 ────────────────────────────────────────

    const val FACEDOWN_DETECTED_LOCK_FALLBACK: String =
        "폰을 엎어뒀어요. 전원 버튼을 눌러 화면을 꺼 주세요"

    const val FACEDOWN_GUIDE_TOUCH: String =
        "스마트폰을 바닥에 엎어두면 화면이 꺼지고 휴식이 이어져요"

    const val SLEEP_SOUND_STOPPED: String =
        "수면 사운드를 껐어요"

    const val SCREEN_COLOR_RESTORED: String =
        "화면 색상을 원래대로 돌려놨어요"
}
