package com.example.itv.infrastructure.observation.camera

/** 눈 뜬 확률 스트림에서 깜빡임을 세는 순수 로직 (카메라와 무관해서 단위 테스트 가능). */
class EyeBlinkCounter(
    private val closedBelow: Float = 0.35f,
    private val openAbove: Float = 0.6f,
    private val maxBlinkMs: Long = 800L,
) {
    private var closedSince: Long? = null
    private var lastFaceAt: Long? = null
    private val blinks = ArrayDeque<Long>()
    private val validSegs = ArrayDeque<LongArray>() // 얼굴이 보인 구간 [시작, 끝]
    var totalBlinks = 0
        private set

    /** 얼굴이 없으면 호출하지 말고 onNoFace()를 부를 것 */
    fun onEyes(nowMs: Long, left: Float, right: Float) {
        val prev = lastFaceAt
        if (prev != null && nowMs - prev <= MAX_GAP_MS) validSegs.addLast(longArrayOf(prev, nowMs))
        lastFaceAt = nowMs

        val avg = (left + right) / 2f
        val start = closedSince
        if (start == null) {
            if (avg < closedBelow) closedSince = nowMs
        } else if (avg > openAbove) {
            if (nowMs - start <= maxBlinkMs) {
                blinks.addLast(nowMs)
                totalBlinks++
            }
            closedSince = null
        }
    }

    fun onNoFace() {
        closedSince = null
        lastFaceAt = null
    }

    /** 최근 windowMs 중 얼굴이 보인 시간만으로 계산한 분당 깜빡임. 얼굴이 절반 미만이면 null */
    fun perMinute(nowMs: Long, windowMs: Long = 60_000L): Float? {
        val from = nowMs - windowMs
        while (blinks.isNotEmpty() && blinks.first() < from) blinks.removeFirst()
        while (validSegs.isNotEmpty() && validSegs.first()[1] < from) validSegs.removeFirst()
        var validMs = 0L
        for (seg in validSegs) validMs += seg[1] - maxOf(seg[0], from)
        if (validMs < windowMs / 2) return null
        return blinks.size * 60_000f / validMs
    }

    private companion object {
        const val MAX_GAP_MS = 500L
    }
}