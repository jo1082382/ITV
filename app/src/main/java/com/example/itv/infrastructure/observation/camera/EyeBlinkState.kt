package com.example.itv.infrastructure.observation.camera

/** 서비스가 계산한 눈 깜빡임 값을 다른 곳에서 읽도록 공유하는 객체 */
object EyeBlinkState {
    @Volatile var running = false
    /** 지금 실제로 숏폼(릴스·쇼츠)이 앞에 있는지 */
    @Volatile var shortformActive = false
    @Volatile var faceVisible = false
    @Volatile var total = 0
    @Volatile var perMinute: Float? = null
    @Volatile var updatedAt = 0L

    /** 좌우 눈 뜬 확률 (얼굴이 없으면 null) */
    @Volatile var leftOpen: Float? = null
    @Volatile var rightOpen: Float? = null
    /** 마지막으로 깜빡임이 감지된 시각 (elapsedRealtime, 없으면 0) */
    @Volatile var lastBlinkAt = 0L

    /** 눈 피로 개입 예약 (숏폼을 벗어나면 CoachingMonitorService가 개입을 띄운다) */
    @Volatile var fatiguePending = false
    @Volatile var fatiguePendingAt = 0L
    @Volatile var fatigueCount = 0

    /** 테스트 화면이 열려 있는 동안 true: 숏폼 여부와 상관없이 카메라를 켠다 */
    @Volatile var forceAlways = false

    /** 시험용: true면 느슨한 기준으로 빨리 판정되게 한다 */
    @Volatile var fastTest = false
}