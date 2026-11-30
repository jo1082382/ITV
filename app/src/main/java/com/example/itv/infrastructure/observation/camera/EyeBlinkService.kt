package com.example.itv.infrastructure.observation.camera

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.example.itv.infrastructure.observation.instagram.InstagramScreenMode
import com.example.itv.infrastructure.observation.instagram.InstagramTracker
import com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker
import com.example.itv.infrastructure.observation.youtube.YoutubeWatchMode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/** 숏폼(인스타 릴스·유튜브 쇼츠)이 앞에 있을 때만 카메라 분석을 돌리고, 깜빡임 감소 시 개입을 예약하는 서비스 */
class EyeBlinkService : LifecycleService() {
    private var counter = EyeBlinkCounter()
    private val fatigue = EyeFatigueDetector()
    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .build()
        )
    }
    private val handler = Handler(Looper.getMainLooper())
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var cameraOn = false
    private var offSince = 0L
    private var lastError: String? = null
    private var lastNotiText: String? = null

    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            val sf = isShortform()
            val want = EyeBlinkState.forceAlways || sf
            if (want) {
                offSince = 0L
                if (!cameraOn) startCamera()
            } else if (cameraOn) {
                if (offSince == 0L) offSince = now
                else if (now - offSince >= GRACE_MS) stopCamera()
            }
            EyeBlinkState.shortformActive = sf

            if (cameraOn) {
                applyFatigueParams()
                if (fatigue.onSample(now, counter.perMinute(now))) onFatigue(now)
            }

            updateNotification()
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel(CHANNEL, "눈 깜빡임 감지", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        ServiceCompat.startForeground(
            this, NOTI_ID, buildNoti(TEXT_IDLE),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
        )
        lastNotiText = TEXT_IDLE
        EyeBlinkState.running = true
        handler.post(tick)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    private fun isShortform(): Boolean {
        val reels = InstagramTracker.snapshot.value.mode == InstagramScreenMode.REELS
        val shorts = YoutubeLongformTracker.snapshot.value.mode == YoutubeWatchMode.SHORTS
        return reels || shorts
    }

    private fun applyFatigueParams() {
        if (EyeBlinkState.fastTest) {
            fatigue.lowRatePerMin = EyeFatigueDetector.FAST_LOW_RATE
            fatigue.cooldownMs = EyeFatigueDetector.FAST_COOLDOWN_MS
        } else {
            fatigue.lowRatePerMin = EyeFatigueDetector.DEFAULT_LOW_RATE
            fatigue.cooldownMs = EyeFatigueDetector.DEFAULT_COOLDOWN_MS
        }
    }

    private fun onFatigue(now: Long) {
        EyeBlinkState.fatigueCount = EyeBlinkState.fatigueCount + 1
        EyeBlinkState.fatiguePending = true
        EyeBlinkState.fatiguePendingAt = now
    }

    private fun buildNoti(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("눈 깜빡임 감지")
            .setContentText(text.substringBefore('\n'))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    /** 문구가 바뀔 때만 알림을 갱신한다. (카메라 상태 + 판정 기준 + 개입 예약) */
    private fun updateNotification() {
        val status = when {
            lastError != null -> TEXT_ERROR
            cameraOn -> TEXT_ACTIVE
            else -> TEXT_IDLE
        }
        val mode = if (EyeBlinkState.fastTest) "빠른 시험" else "기본"
        val pend = if (EyeBlinkState.fatiguePending) "Y" else "N"
        val text = "$status\n판정 기준: $mode\n눈 피로 개입 예약: $pend"
        if (text == lastNotiText) return
        lastNotiText = text
        getSystemService(NotificationManager::class.java).notify(NOTI_ID, buildNoti(text))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun startCamera() {
        cameraOn = true
        lastError = null
        counter = EyeBlinkCounter()
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!cameraOn) return@addListener
            try {
                val a = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                a.setAnalyzer(ContextCompat.getMainExecutor(this)) { proxy ->
                    val media = proxy.image
                    if (media == null || !cameraOn) { proxy.close(); return@setAnalyzer }
                    val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                    detector.process(img)
                        .addOnSuccessListener { faces ->
                            if (!cameraOn) return@addOnSuccessListener
                            val now = SystemClock.elapsedRealtime()
                            val f = faces.firstOrNull()
                            val l = f?.leftEyeOpenProbability
                            val r = f?.rightEyeOpenProbability
                            if (l != null && r != null) counter.onEyes(now, l, r) else counter.onNoFace()
                            EyeBlinkState.faceVisible = l != null && r != null
                            EyeBlinkState.leftOpen = l
                            EyeBlinkState.rightOpen = r
                            if (counter.totalBlinks > EyeBlinkState.total) EyeBlinkState.lastBlinkAt = now
                            EyeBlinkState.total = counter.totalBlinks
                            EyeBlinkState.perMinute = counter.perMinute(now)
                            EyeBlinkState.updatedAt = now
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                val p = future.get()
                p.unbindAll()
                p.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, a)
                provider = p
                analysis = a
            } catch (e: Exception) {
                cameraOn = false
                lastError = e.javaClass.simpleName + " " + (e.message ?: "")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun stopCamera() {
        cameraOn = false
        offSince = 0L
        try { analysis?.clearAnalyzer() } catch (_: Exception) {}
        try { provider?.unbindAll() } catch (_: Exception) {}
        analysis = null
        EyeBlinkState.faceVisible = false
        EyeBlinkState.leftOpen = null
        EyeBlinkState.rightOpen = null
        EyeBlinkState.perMinute = null
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopCamera()
        detector.close()
        EyeBlinkState.running = false
        EyeBlinkState.shortformActive = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "eye_blink"
        private const val NOTI_ID = 4201
        private const val GRACE_MS = 3000L
        private const val TEXT_ACTIVE = "카메라로 눈 깜빡임을 확인하고 있어요"
        private const val TEXT_IDLE = "숏폼을 볼 때 카메라가 켜져요"
        private const val TEXT_ERROR = "카메라를 사용할 수 없어요"
    }
}