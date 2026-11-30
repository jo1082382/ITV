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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 숏폼(인스타 릴스·유튜브 쇼츠)이 앞에 있을 때만 카메라 분석을 돌리는 서비스 */
class EyeBlinkService : LifecycleService() {
    private var counter = EyeBlinkCounter()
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
    private var lastNotifyAt = 0L
    private var lastError: String? = null
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.KOREA)

    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            val want = EyeBlinkState.forceAlways || isShortform()
            if (want) {
                offSince = 0L
                if (!cameraOn) startCamera()
            } else if (cameraOn) {
                if (offSince == 0L) offSince = now
                else if (now - offSince >= GRACE_MS) stopCamera()
            }
            EyeBlinkState.shortformActive = want
            if (now - lastNotifyAt >= 1000L) {
                lastNotifyAt = now
                notifyText(now)
            }
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val ch = NotificationChannel(CHANNEL, "눈 깜빡임 감지", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        ServiceCompat.startForeground(
            this, NOTI_ID, buildNoti("시작 중"),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA else 0
        )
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

    private fun buildNoti(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("눈 깜빡임 감지")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun notifyText(now: Long) {
        val t = timeFmt.format(Date())
        val body = when {
            lastError != null -> "$t 오류: $lastError"
            cameraOn -> {
                val rate = counter.perMinute(now)?.let { "%.1f".format(it) } ?: "판단 불가"
                "$t 숏폼 ON · 얼굴:${EyeBlinkState.faceVisible} 총:${counter.totalBlinks} 분당:$rate"
            }
            else -> "$t 숏폼 아님 · 카메라 꺼짐"
        }
        getSystemService(NotificationManager::class.java).notify(NOTI_ID, buildNoti(body))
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
    }
}