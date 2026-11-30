package com.example.itv.presentation.debug

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.itv.infrastructure.observation.camera.EyeBlinkCounter
import com.example.itv.infrastructure.observation.camera.EyeBlinkService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

class EyeBlinkTestActivity : ComponentActivity() {
    private val counter = EyeBlinkCounter()
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
    )
    private var status by mutableStateOf("권한 필요")
    private var perMin by mutableStateOf<Float?>(null)
    private var total by mutableStateOf(0)
    private var eyes by mutableStateOf("-")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted -> if (granted) startCamera() else status = "권한 거부됨" }
            Column(Modifier.padding(24.dp)) {
                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("카메라 시작") }
                Button(onClick = {
                    ContextCompat.startForegroundService(
                        this@EyeBlinkTestActivity,
                        Intent(this@EyeBlinkTestActivity, EyeBlinkService::class.java)
                    )
                }) { Text("서비스 시작 (인스타 테스트)") }
                Button(onClick = {
                    stopService(Intent(this@EyeBlinkTestActivity, EyeBlinkService::class.java))
                }) { Text("서비스 중지") }
                Button(onClick = {
                    val s = com.example.itv.infrastructure.observation.camera.EyeBlinkState
                    s.forceAlways = !s.forceAlways
                    status = "항상 켜기(시험용): ${s.forceAlways}"
                }) { Text("항상 켜기 토글 (시험용)") }
                Text("상태: $status")
                Text("눈 뜬 확률(좌/우): $eyes")
                Text("총 깜빡임: $total")
                Text("최근 1분 분당 깜빡임: ${perMin?.let { "%.1f".format(it) } ?: "판단 불가(얼굴 부족)"}")
            }
        }
    }

    @OptIn(ExperimentalGetImage::class)
    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(ContextCompat.getMainExecutor(this)) { proxy ->
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                detector.process(img)
                    .addOnSuccessListener { faces ->
                        val now = SystemClock.elapsedRealtime()
                        val f = faces.firstOrNull()
                        val l = f?.leftEyeOpenProbability
                        val r = f?.rightEyeOpenProbability
                        if (l != null && r != null) {
                            counter.onEyes(now, l, r)
                            status = "얼굴 인식 중"
                            eyes = "%.2f / %.2f".format(l, r)
                        } else {
                            counter.onNoFace()
                            status = "얼굴 없음"
                            eyes = "-"
                        }
                        total = counter.totalBlinks
                        perMin = counter.perMinute(now)
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            val provider = future.get()
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            status = "카메라 시작됨"
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        detector.close()
        super.onDestroy()
    }
}