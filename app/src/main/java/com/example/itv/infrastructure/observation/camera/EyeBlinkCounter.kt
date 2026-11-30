package com.example.itv.infrastructure.observation.camera

/** 눈 뜬 확률 스트림에서 깜빡임을 세는 순수 로직 (카메라와 무관해서 단위 테스트 가능). */
class EyeBlinkCounter(
    private val closedBelow: Float = 0.35f,
    private val openAbove: Float = 0.6f,
    private val maxBlinkMs: Long = 800L,
) {
    private var closedSince: Long? = null
    private val blinks = ArrayDeque<Long>()
    var totalBlinks = 0
        private set

    /** 얼굴이 없으면 호출하지 말고 onNoFace()를 부를 것 */
    fun onEyes(nowMs: Long, left: Float, right: Float) {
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

    fun onNoFace() { closedSince = null }

    /** 최근 windowMs 동안의 분당 깜빡임 수 */
    fun perMinute(nowMs: Long, windowMs: Long = 60_000L): Float {
        while (blinks.isNotEmpty() && nowMs - blinks.first() > windowMs) blinks.removeFirst()
        return blinks.size * (60_000f / windowMs)
    }
}
