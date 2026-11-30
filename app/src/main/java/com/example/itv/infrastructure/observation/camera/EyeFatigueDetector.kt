package com.example.itv.infrastructure.observation.camera

/** 분당 깜빡임이 기준보다 낮으면 "깜빡임 감소"로 판정. 값이 없으면(null) 판정하지 않는다. */
class EyeFatigueDetector {
    var lowRatePerMin = DEFAULT_LOW_RATE
    var cooldownMs = DEFAULT_COOLDOWN_MS
    private var lastFiredAt: Long? = null

    /** 새로 판정이 발생하면 true */
    fun onSample(nowMs: Long, perMinute: Float?): Boolean {
        if (perMinute == null || perMinute >= lowRatePerMin) return false
        val last = lastFiredAt
        if (last != null && nowMs - last < cooldownMs) return false
        lastFiredAt = nowMs
        return true
    }

    companion object {
        // 시작값(추정치): 실측 후 조정할 것
        const val DEFAULT_LOW_RATE = 6f
        const val DEFAULT_COOLDOWN_MS = 600_000L
        // 빠른 시험용
        const val FAST_LOW_RATE = 30f
        const val FAST_COOLDOWN_MS = 30_000L
    }
}