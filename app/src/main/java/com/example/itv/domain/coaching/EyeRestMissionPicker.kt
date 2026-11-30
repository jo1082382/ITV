package com.example.itv.domain.coaching

import com.example.itv.infrastructure.observation.AmbientSnapshot

/** 눈 깜빡임 감소 개입 전용: 눈 휴식 미션 풀에서만 고른다 (콤보·몸 스트레칭 제외) */
object EyeRestMissionPicker {
    private const val DARK_ONLY_TITLE = "어두운 방 눈 온찜질"

    fun pick(ambient: AmbientSnapshot?): RestRecommendation {
        val dark = ambient != null && (ambient.isBedtimeCandidate || (ambient.lux ?: 100f) < 10f)
        val all = RestMissionCatalog.ALL_RECOMMENDATIONS
            .filter { it.targetBodyPart == "눈" && !it.isFacedownRequired }
        val base = if (dark) all else all.filterNot { it.title == DARK_ONLY_TITLE }
        val pool = base.filterNot { MissionCooldownTracker.isCooldown(it.title) }.ifEmpty { base }
        val chosen = pool.random()
        MissionCooldownTracker.record(chosen.title)
        return chosen
    }
}