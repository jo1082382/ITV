package com.example.itv.infrastructure.reward

import android.content.Context
import android.content.SharedPreferences
import com.example.itv.domain.customization.AppCustomizationPolicy
import com.example.itv.domain.reward.DailyRestRewardPolicy
import com.example.itv.domain.reward.LevelCalculator
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.reward.RewardGrantResult
import com.example.itv.domain.reward.UserReward
import com.example.itv.infrastructure.subscription.SubscriptionEntitlementStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

object UserRewardStore {
    internal const val PREF_NAME = "itv_user_reward_store_v1"
    private const val KEY_TOTAL_EXP = "key_total_exp"
    private const val KEY_POINTS = "key_points"
    private const val KEY_TOTAL_MISSIONS = "key_total_missions"
    private const val KEY_DAILY_MISSION_COUNTS = "key_daily_mission_counts_v1"
    private const val DAILY_COUNT_RETENTION_DAYS = 14L

    private val _rewardState = MutableStateFlow<UserReward?>(null)
    val rewardState: StateFlow<UserReward?> = _rewardState.asStateFlow()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    /**
     * 현재 유저의 레벨 및 보상 상태를 조회합니다.
     */
    @Synchronized
    fun getReward(context: Context): UserReward {
        val p = prefs(context)
        val totalExp = p.getLong(KEY_TOTAL_EXP, 0L)
        val points = p.getLong(KEY_POINTS, 0L)
        val totalMissions = p.getInt(KEY_TOTAL_MISSIONS, 0)
        val current = LevelCalculator.calculate(totalExp, points, totalMissions)
        _rewardState.value = current
        return current
    }

    private fun readDailyMissionCounts(p: SharedPreferences): MutableMap<LocalDate, Int> {
        val rawSet = p.getStringSet(KEY_DAILY_MISSION_COUNTS, emptySet()) ?: emptySet()
        val result = mutableMapOf<LocalDate, Int>()
        rawSet.forEach { entry ->
            val parts = entry.split('=')
            if (parts.size == 2) {
                val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull()
                val count = parts[1].toIntOrNull()?.coerceAtLeast(0)
                if (date != null && count != null) {
                    result[date] = count
                }
            }
        }
        return result
    }

    private fun encodeDailyMissionCounts(counts: Map<LocalDate, Int>, cutoff: LocalDate): Set<String> =
        counts.entries
            .filter { !it.key.isBefore(cutoff) && it.value > 0 }
            .map { "${it.key}=${it.value}" }
            .toSet()

    /**
     * 특정 날짜에 보상이 지급된 개입 휴식 미션 횟수를 조회합니다 (일일 상한 및 아침 자율 정산 공용).
     */
    @Synchronized
    fun getMissionCountForDate(context: Context, date: LocalDate = LocalDate.now()): Int {
        val counts = readDailyMissionCounts(prefs(context))
        return counts[date] ?: 0
    }

    @Synchronized
    fun exportDailyMissionCounts(
        context: Context,
        today: LocalDate = LocalDate.now()
    ): Map<String, Int> {
        val cutoff = today.minusDays(DAILY_COUNT_RETENTION_DAYS)
        return readDailyMissionCounts(prefs(context))
            .filter { !it.key.isBefore(cutoff) && it.value > 0 }
            .mapKeys { it.key.toString() }
    }

    internal fun mergeDailyMissionCounts(
        local: Map<LocalDate, Int>,
        remote: Map<LocalDate, Int>,
        mergeWithLocal: Boolean,
        today: LocalDate = LocalDate.now()
    ): Map<LocalDate, Int> {
        val cutoff = today.minusDays(DAILY_COUNT_RETENTION_DAYS)
        val merged = mutableMapOf<LocalDate, Int>()
        if (mergeWithLocal) {
            local.forEach { (date, cnt) ->
                if (!date.isBefore(cutoff) && cnt > 0) merged[date] = cnt
            }
            remote.forEach { (date, cnt) ->
                if (!date.isBefore(cutoff) && cnt > 0) {
                    merged[date] = maxOf(merged[date] ?: 0, cnt)
                }
            }
        } else {
            remote.forEach { (date, cnt) ->
                if (!date.isBefore(cutoff) && cnt > 0) merged[date] = cnt
            }
        }
        return merged
    }

    @Synchronized
    fun restoreDailyMissionCounts(
        context: Context,
        remoteCounts: Map<String, Int>,
        mergeWithLocal: Boolean,
        today: LocalDate = LocalDate.now()
    ) {
        val p = prefs(context)
        val parsedRemote = buildMap {
            remoteCounts.forEach { (k, v) ->
                val d = runCatching { LocalDate.parse(k) }.getOrNull()
                if (d != null && v > 0) put(d, v.coerceAtMost(DailyRestRewardPolicy.DAILY_REWARD_CAP * 2))
            }
        }
        val merged = mergeDailyMissionCounts(
            local = readDailyMissionCounts(p),
            remote = parsedRemote,
            mergeWithLocal = mergeWithLocal,
            today = today
        )
        val cutoff = today.minusDays(DAILY_COUNT_RETENTION_DAYS)
        p.edit()
            .putStringSet(KEY_DAILY_MISSION_COUNTS, encodeDailyMissionCounts(merged, cutoff))
            .commit()
    }

    /**
     * 미션 성공 시 보상을 지급하고 레벨업 여부를 반환합니다.
     * - 하루 최대 [DailyRestRewardPolicy.DAILY_REWARD_CAP]회(3회)까지만 EXP·포인트를 지급합니다.
     * - 사전 개입(바로 수락) 보상이 강한 개입(2회 무시 후) 보상보다 높도록 유지해 역인센티브를 차단합니다.
     */
    @Synchronized
    fun grantMissionReward(
        context: Context,
        isStrong: Boolean,
        today: LocalDate = LocalDate.now(),
        durationOption: com.example.itv.domain.coaching.RestDurationOption = com.example.itv.domain.coaching.RestDurationOption.QUICK_30S
    ): RewardGrantResult {
        val p = prefs(context)
        val oldExp = p.getLong(KEY_TOTAL_EXP, 0L)
        val oldPoints = p.getLong(KEY_POINTS, 0L)
        val oldMissions = p.getInt(KEY_TOTAL_MISSIONS, 0)
        val oldReward = LevelCalculator.calculate(oldExp, oldPoints, oldMissions)

        val dailyCounts = readDailyMissionCounts(p)
        val completedToday = dailyCounts[today] ?: 0
        val plan = DailyRestRewardPolicy.computeMissionReward(
            isStrong = isStrong,
            completedMissionsToday = completedToday,
            currentLevel = oldReward.currentLevel,
            durationOption = durationOption
        )

        if (plan.dailyCapReached) {
            val newMissions = oldMissions + 1
            p.edit()
                .putInt(KEY_TOTAL_MISSIONS, newMissions)
                .apply()
            val unchangedReward = LevelCalculator.calculate(oldExp, oldPoints, newMissions)
            _rewardState.value = unchangedReward
            return RewardGrantResult(
                expGained = 0L,
                pointsGained = 0L,
                didLevelUp = false,
                oldLevel = oldReward.currentLevel,
                newLevel = unchangedReward.currentLevel,
                currentLevelExp = unchangedReward.currentLevelExp,
                nextLevelExpRequired = unchangedReward.nextLevelExpRequired,
                totalExp = oldExp,
                currentPoints = oldPoints,
                dailyCapReached = true,
                dailyRewardCount = completedToday,
                dailyRewardCap = plan.dailyRewardCap
            )
        }

        val expGain = plan.expGain
        val isPlusActive = SubscriptionEntitlementStore.isPlusActive(context)
        val boostedPointGain = AppCustomizationPolicy.applyPlusPointBonus(plan.boostedPointGain, isPlusActive)
        val newExp = oldExp + expGain
        val newMissions = oldMissions + 1
        val previewReward = LevelCalculator.calculate(newExp, oldPoints, newMissions)
        val didLevelUp = previewReward.currentLevel > oldReward.currentLevel
        val levelUpBonus = if (didLevelUp) {
            (previewReward.currentLevel - oldReward.currentLevel).coerceAtLeast(1) *
                LevelRewardPolicy.LEVEL_UP_BONUS_POINTS
        } else {
            0L
        }
        val totalPointGain = boostedPointGain + levelUpBonus
        val newPoints = oldPoints + totalPointGain

        dailyCounts[today] = plan.dailyRewardCountAfter
        val cutoff = today.minusDays(DAILY_COUNT_RETENTION_DAYS)

        p.edit()
            .putLong(KEY_TOTAL_EXP, newExp)
            .putLong(KEY_POINTS, newPoints)
            .putInt(KEY_TOTAL_MISSIONS, newMissions)
            .putStringSet(KEY_DAILY_MISSION_COUNTS, encodeDailyMissionCounts(dailyCounts, cutoff))
            .apply()

        val newReward = LevelCalculator.calculate(newExp, newPoints, newMissions)
        _rewardState.value = newReward

        if (didLevelUp) {
            LevelRewardStore.notifyLevelUp(
                context = context,
                oldLevel = oldReward.currentLevel,
                newLevel = newReward.currentLevel
            )
        }

        return RewardGrantResult(
            expGained = expGain,
            pointsGained = totalPointGain,
            didLevelUp = didLevelUp,
            oldLevel = oldReward.currentLevel,
            newLevel = newReward.currentLevel,
            currentLevelExp = newReward.currentLevelExp,
            nextLevelExpRequired = newReward.nextLevelExpRequired,
            totalExp = newExp,
            currentPoints = newPoints,
            dailyCapReached = false,
            dailyRewardCount = plan.dailyRewardCountAfter,
            dailyRewardCap = plan.dailyRewardCap
        )
    }

    /**
     * 월간 보물상자 등 추가 보상 지급 (완료 미션 횟수는 변경하지 않고 경험치·포인트만 적립합니다).
     */
    @Synchronized
    fun grantBonusReward(context: Context, expGain: Long, pointGain: Long): RewardGrantResult {
        val p = prefs(context)
        val oldExp = p.getLong(KEY_TOTAL_EXP, 0L)
        val oldPoints = p.getLong(KEY_POINTS, 0L)
        val missions = p.getInt(KEY_TOTAL_MISSIONS, 0)
        val oldReward = LevelCalculator.calculate(oldExp, oldPoints, missions)

        val safeExp = expGain.coerceAtLeast(0L)
        val isPlusActive = SubscriptionEntitlementStore.isPlusActive(context)
        val levelBoostedPoints = LevelRewardPolicy.applyPointBonus(pointGain.coerceAtLeast(0L), oldReward.currentLevel)
        val safePoints = AppCustomizationPolicy.applyPlusPointBonus(levelBoostedPoints, isPlusActive)
        val newExp = oldExp + safeExp
        val previewReward = LevelCalculator.calculate(newExp, oldPoints, missions)
        val didLevelUp = previewReward.currentLevel > oldReward.currentLevel
        val levelUpBonus = if (didLevelUp) {
            (previewReward.currentLevel - oldReward.currentLevel).coerceAtLeast(1) *
                LevelRewardPolicy.LEVEL_UP_BONUS_POINTS
        } else {
            0L
        }
        val totalPointGain = safePoints + levelUpBonus
        val newPoints = oldPoints + totalPointGain

        p.edit()
            .putLong(KEY_TOTAL_EXP, newExp)
            .putLong(KEY_POINTS, newPoints)
            .apply()

        val newReward = LevelCalculator.calculate(newExp, newPoints, missions)
        _rewardState.value = newReward

        if (didLevelUp) {
            LevelRewardStore.notifyLevelUp(
                context = context,
                oldLevel = oldReward.currentLevel,
                newLevel = newReward.currentLevel
            )
        }

        return RewardGrantResult(
            expGained = safeExp,
            pointsGained = totalPointGain,
            didLevelUp = didLevelUp,
            oldLevel = oldReward.currentLevel,
            newLevel = newReward.currentLevel,
            currentLevelExp = newReward.currentLevelExp,
            nextLevelExpRequired = newReward.nextLevelExpRequired,
            totalExp = newExp,
            currentPoints = newPoints
        )
    }

    /**
     * 스트릭 보호권 구매 등에 포인트를 차감합니다. 보유 포인트가 부족하면 false를 반환합니다.
     */
    @Synchronized
    fun spendPoints(context: Context, cost: Long): Boolean {
        if (cost <= 0L) return true
        val p = prefs(context)
        val currentExp = p.getLong(KEY_TOTAL_EXP, 0L)
        val currentPoints = p.getLong(KEY_POINTS, 0L)
        val missions = p.getInt(KEY_TOTAL_MISSIONS, 0)
        if (currentPoints < cost) return false

        val nextPoints = (currentPoints - cost).coerceAtLeast(0L)
        p.edit()
            .putLong(KEY_POINTS, nextPoints)
            .apply()

        _rewardState.value = LevelCalculator.calculate(currentExp, nextPoints, missions)
        return true
    }

    @Synchronized
    fun restoreState(
        context: Context,
        totalExp: Long,
        points: Long,
        totalMissions: Int,
        mergeWithLocal: Boolean
    ) {
        val p = prefs(context)
        val nextExp = if (mergeWithLocal) maxOf(p.getLong(KEY_TOTAL_EXP, 0L), totalExp) else totalExp
        val nextPoints = if (mergeWithLocal) maxOf(p.getLong(KEY_POINTS, 0L), points) else points
        val nextMissions = if (mergeWithLocal) maxOf(p.getInt(KEY_TOTAL_MISSIONS, 0), totalMissions) else totalMissions
        p.edit()
            .putLong(KEY_TOTAL_EXP, nextExp.coerceAtLeast(0L))
            .putLong(KEY_POINTS, nextPoints.coerceAtLeast(0L))
            .putInt(KEY_TOTAL_MISSIONS, nextMissions.coerceAtLeast(0))
            .commit()
        _rewardState.value = LevelCalculator.calculate(
            nextExp.coerceAtLeast(0L),
            nextPoints.coerceAtLeast(0L),
            nextMissions.coerceAtLeast(0)
        )
    }

    /**
     * 테스트용 초기화
     */
    @Synchronized
    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
        _rewardState.value = LevelCalculator.calculate(0L, 0L, 0)
    }
}
