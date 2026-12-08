package com.example.itv.domain.character

/**
 * Companion speech register (extensible for future survey / user preference selection).
 */
enum class CompanionSpeechStyle(val key: String) {
    /** 기본: 해요체 (레벨이 오르면 장난기 섞인 해요체로 발전) */
    POLITE("polite"),
    /** 추후 사용자 선택용: 반말 / 친근한 반존대 */
    CASUAL("casual");

    companion object {
        fun fromKey(key: String?): CompanionSpeechStyle =
            entries.firstOrNull { it.key == key } ?: POLITE
    }
}

/**
 * Level-based intimacy tier reflecting how close the user and puppy have grown.
 *
 * - [SHY]: Lv.1 ~ 4 (약 첫 1주일, 낯가림 · 조심스러운 존대)
 * - [FRIENDLY]: Lv.5 ~ 14 (약 1주 ~ 1.5개월, 따뜻한 단짝)
 * - [BEST_FRIEND]: Lv.15+ (약 1.5~2개월+, 장난기·애교가 묻어나는 찐단짝)
 */
enum class CompanionIntimacyTier(
    val displayLabel: String,
    val minLevel: Int
) {
    SHY(displayLabel = "낯가림", minLevel = 1),
    FRIENDLY(displayLabel = "친해짐", minLevel = 5),
    BEST_FRIEND(displayLabel = "찐단짝", minLevel = 15);

    companion object {
        fun fromLevel(level: Int): CompanionIntimacyTier = when {
            level >= BEST_FRIEND.minLevel -> BEST_FRIEND
            level >= FRIENDLY.minLevel -> FRIENDLY
            else -> SHY
        }
    }
}

/**
 * 3-stage petting progression driven by petting count and continuous rubbing duration.
 */
enum class CompanionAffectionStage {
    /** 1단계: 처음 토닥이거나 쓰다듬기 시작했을 때 (어제 상태의 감정이 가장 뚜렷함) */
    INITIAL,
    /** 2단계: 여러 번 토닥이거나 2~3초 이상 문질렀을 때 (표정과 말투가 서서히 누그러짐) */
    WARMING,
    /** 3단계: 충분히 오래 쓰다듬어 주었을 때 (슬픔/화남은 웃음으로 화해, 아픔은 기침 말투 유지) */
    SOOTHED
}

/**
 * Contextual source of the puppy's current mood so speech never contradicts yesterday's real record.
 */
enum class CompanionSpeechContext {
    /** 실제 어제 스탬프(또는 하단 표정 미리보기)가 확정된 상태 */
    CONFIRMED_MOOD,
    /** 어제 도장이 아직 확정되기 전(자정 직후·첫날 등) 중립 웃음 폴백 상태 — 어제 칭찬 금지 */
    UNSTAMPED_NEUTRAL,
    /** 어제 슬픔/화남을 이번 도장 주기에서 이미 3단계까지 달래 화해한 뒤 다시 들러 교감하는 상태 */
    RECONCILED_RETURN
}

/**
 * Persisted companion care state keyed by stamp cycle
 * ("스탬프를 찍은 후부터 다음 스탬프를 찍기 전까지").
 */
data class CompanionCareSnapshot(
    val lastRewardedCycleKey: String? = null,
    val soothedCycleKey: String? = null,
    val soothedMoodName: String? = null,
    val speechStyle: CompanionSpeechStyle = CompanionSpeechStyle.POLITE
) {
    fun hasClaimedDailyReward(cycleKey: String): Boolean =
        lastRewardedCycleKey == cycleKey

    fun isMoodSoothedInCycle(moodName: String, cycleKey: String): Boolean =
        CompanionCarePolicy.canReconcileMood(moodName) &&
            soothedCycleKey == cycleKey &&
            soothedMoodName == moodName
}

/**
 * Pure domain rules for stamp-cycle petting rewards, gradual facial comfort morphing, and reconciliation.
 */
object CompanionCarePolicy {
    /** 3단계 교감 완료 시 도장 주기당 1회 지급되는 기본 경험치·포인트 */
    const val DAILY_PET_REWARD_EXP: Long = 15L
    const val DAILY_PET_REWARD_POINTS: Long = 20L

    /** 도장 주기당 1회 쓰다듬기로 표정이 풀릴 수 있는 기분인지 여부 (아픔은 쓰다듬어도 낫지 않음) */
    fun canReconcileMood(moodName: String): Boolean =
        moodName == "SAD" || moodName == "ANGRY"

    /**
     * 현재 기분과 3단계 교감 진행도에 따른 표정 완화 계수 (0f = 원래 표정, 0.5f = 절반 풀림, 1f = 완전히 풀림).
     * - SAD / ANGRY: 1단계 0f -> 2단계 0.52f -> 3단계 1.0f (서서히 웃는 얼굴로 완화)
     * - SICK: 아픔은 표정이 낫지 않으므로 항상 0f 유지
     * - BRIGHT / SMILE: 이미 밝은 표정이므로 0f
     */
    fun comfortProgressFor(
        moodName: String,
        stage: CompanionAffectionStage,
        alreadySoothedInCycle: Boolean = false
    ): Float {
        if (!canReconcileMood(moodName)) return 0f
        if (alreadySoothedInCycle) return 1f
        return when (stage) {
            CompanionAffectionStage.INITIAL -> 0f
            CompanionAffectionStage.WARMING -> 0.52f
            CompanionAffectionStage.SOOTHED -> 1f
        }
    }
}
