package com.example.itv.infrastructure.observation.camera

/** 서비스가 계산한 눈 깜빡임 값을 HUD 등 다른 곳에서 읽도록 공유하는 객체 */
object EyeBlinkState {
    @Volatile var running = false
    @Volatile var shortformActive = false
    @Volatile var faceVisible = false
    @Volatile var total = 0
    @Volatile var perMinute: Float? = null
    @Volatile var updatedAt = 0L

    /** 시험용: true면 숏폼 여부와 상관없이 카메라를 항상 켠다 */
    @Volatile var forceAlways = false
}