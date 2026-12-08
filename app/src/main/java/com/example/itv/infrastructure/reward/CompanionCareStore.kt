package com.example.itv.infrastructure.reward

import android.content.Context
import android.content.SharedPreferences
import com.example.itv.domain.character.CompanionCarePolicy
import com.example.itv.domain.character.CompanionCareSnapshot
import com.example.itv.domain.character.CompanionSpeechStyle
import com.example.itv.domain.reward.RewardGrantResult
import com.example.itv.presentation.usage.DailyStampPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 캐릭터 탭 교감(도장 주기당 1회 표정 화해 · 도장 주기당 1회 쓰다듬기 보상 · 추후 말투 선호도) 영속 저장소.
 *
 * 초기화 기준은 자정이 아니라 "스탬프를 찍은 후부터 다음 스탬프를 찍기 전까지"([DailyStampPrefs.getCurrentCycleKey])입니다.
 */
object CompanionCareStore {
    private const val PREF_NAME = "itv_companion_care_store_v1"
    private const val KEY_LAST_REWARDED_CYCLE_KEY = "key_last_rewarded_cycle_key"
    private const val KEY_SOOTHED_CYCLE_KEY = "key_soothed_cycle_key"
    private const val KEY_SOOTHED_MOOD_NAME = "key_soothed_mood_name"
    private const val KEY_SPEECH_STYLE = "key_speech_style"

    private val _state = MutableStateFlow<CompanionCareSnapshot?>(null)
    val state: StateFlow<CompanionCareSnapshot?> = _state.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun readSnapshotLocked(p: SharedPreferences): CompanionCareSnapshot {
        val rewardedCycleKey = p.getString(KEY_LAST_REWARDED_CYCLE_KEY, null)
        val soothedCycleKey = p.getString(KEY_SOOTHED_CYCLE_KEY, null)
        val soothedMood = p.getString(KEY_SOOTHED_MOOD_NAME, null)
        val speechStyle = CompanionSpeechStyle.fromKey(p.getString(KEY_SPEECH_STYLE, null))
        return CompanionCareSnapshot(
            lastRewardedCycleKey = rewardedCycleKey,
            soothedCycleKey = soothedCycleKey,
            soothedMoodName = soothedMood,
            speechStyle = speechStyle
        )
    }

    @Synchronized
    fun getSnapshot(context: Context): CompanionCareSnapshot {
        val snapshot = readSnapshotLocked(prefs(context))
        _state.value = snapshot
        return snapshot
    }

    /**
     * 현재 도장 주기에서 어제 기록 기반의 슬픔/화남 기분을 3단계까지 달래 화해했음을 주기당 1회 기록합니다.
     * 이미 이번 주기에서 화해한 경우 또는 아픔/해맑/웃음인 경우 false를 반환합니다.
     */
    @Synchronized
    fun markMoodSoothedForCycle(
        context: Context,
        moodName: String,
        cycleKey: String = DailyStampPrefs.getCurrentCycleKey(context)
    ): Boolean {
        if (!CompanionCarePolicy.canReconcileMood(moodName)) return false
        val p = prefs(context)
        val current = readSnapshotLocked(p)
        if (current.isMoodSoothedInCycle(moodName, cycleKey)) return false

        p.edit()
            .putString(KEY_SOOTHED_CYCLE_KEY, cycleKey)
            .putString(KEY_SOOTHED_MOOD_NAME, moodName)
            .apply()

        _state.value = current.copy(
            soothedCycleKey = cycleKey,
            soothedMoodName = moodName
        )
        return true
    }

    /**
     * 3단계 교감 완료 시 도장 주기당 1회 한정으로 친밀도 경험치(+15 EXP)와 포인트(+20 P)를 지급합니다.
     * 이미 이번 도장 주기에서 수령했다면 null을 반환합니다.
     */
    @Synchronized
    fun claimDailyPetRewardIfEligible(
        context: Context,
        cycleKey: String = DailyStampPrefs.getCurrentCycleKey(context)
    ): RewardGrantResult? {
        val p = prefs(context)
        val current = readSnapshotLocked(p)
        if (current.hasClaimedDailyReward(cycleKey)) return null

        p.edit()
            .putString(KEY_LAST_REWARDED_CYCLE_KEY, cycleKey)
            .apply()

        _state.value = current.copy(lastRewardedCycleKey = cycleKey)

        return UserRewardStore.grantBonusReward(
            context = context,
            expGain = CompanionCarePolicy.DAILY_PET_REWARD_EXP,
            pointGain = CompanionCarePolicy.DAILY_PET_REWARD_POINTS
        )
    }

    @Synchronized
    fun setSpeechStyle(context: Context, style: CompanionSpeechStyle) {
        val p = prefs(context)
        val current = readSnapshotLocked(p)
        p.edit()
            .putString(KEY_SPEECH_STYLE, style.key)
            .apply()
        _state.value = current.copy(speechStyle = style)
    }

    @Synchronized
    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
        _state.value = CompanionCareSnapshot()
    }
}
