package com.example.itv.presentation.debug

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.itv.infrastructure.observation.camera.EyeBlinkAutoStart
import com.example.itv.infrastructure.observation.camera.EyeBlinkService
import com.example.itv.infrastructure.observation.camera.EyeBlinkSettings
import com.example.itv.infrastructure.observation.camera.EyeBlinkState
import com.example.itv.infrastructure.observation.camera.EyeFatigueDetector
import com.example.itv.presentation.components.ItvGreen
import kotlinx.coroutines.delay

/** 카메라가 얼굴과 눈을 잘 인식하는지 확인하는 화면 */
class EyeBlinkTestActivity : ComponentActivity() {
    private var prevForce = false
    private var startedHere = false
    private var permissionGranted by mutableStateOf(false)

    private fun hasCamera() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    private fun ensureService() {
        if (!hasCamera() || EyeBlinkState.running) return
        try {
            ContextCompat.startForegroundService(this, Intent(this, EyeBlinkService::class.java))
            startedHere = true
        } catch (_: Exception) {
        }
    }

    override fun onResume() {
        super.onResume()
        permissionGranted = hasCamera()
        prevForce = EyeBlinkState.forceAlways
        EyeBlinkState.forceAlways = true
        ensureService()
    }

    override fun onPause() {
        EyeBlinkState.forceAlways = prevForce
        if (startedHere && !EyeBlinkSettings.enabled(this)) EyeBlinkAutoStart.stop(this)
        startedHere = false
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val development = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        setContent {
            MaterialTheme {
                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    permissionGranted = granted
                    if (granted) ensureService()
                }
                var tick by remember { mutableStateOf(0) }
                LaunchedEffect(Unit) {
                    while (true) {
                        tick++
                        delay(200)
                    }
                }
                tick // 200ms마다 다시 그리기

                val now = SystemClock.elapsedRealtime()
                val live = EyeBlinkState.running && EyeBlinkState.updatedAt > 0L &&
                        now - EyeBlinkState.updatedAt < 2000L
                val face = live && EyeBlinkState.faceVisible
                val ago = EyeBlinkState.lastBlinkAt.takeIf { it > 0L }?.let { (now - it) / 1000L }

                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("카메라 인식 확인", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ItvGreen)
                    Text(
                        "폰을 얼굴 정면에 두고 눈을 깜빡여 보세요. 숫자가 바뀌면 잘 인식되고 있는 거예요.",
                        fontSize = 13.sp
                    )

                    if (!permissionGranted) {
                        Text("카메라 권한이 필요해요.")
                        Button(
                            onClick = { launcher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = ItvGreen)
                        ) { Text("카메라 권한 허용") }
                    } else {
                        Text(
                            when {
                                !live -> "카메라를 준비하고 있어요…"
                                !face -> "얼굴이 인식되지 않아요. 폰을 얼굴 정면으로 들어 주세요."
                                else -> "얼굴이 잘 인식되고 있어요 ✓"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        EyeBar("오른쪽 눈 뜰 확률", if (face) EyeBlinkState.leftOpen else null)
                        EyeBar("왼쪽 눈 뜰 확률", if (face) EyeBlinkState.rightOpen else null)
                        Text("지금 숏폼 화면: ${if (EyeBlinkState.shortformActive) "ON" else "OFF"}")
                        Text("마지막 깜빡임: ${ago?.let { "${it}초 전" } ?: "아직 감지 없음"}")
                    }

                    if (development) {
                        HorizontalDivider()
                        Text("개발용", fontWeight = FontWeight.Bold)
                        Text("분당: ${EyeBlinkState.perMinute?.let { "%.1f".format(it) } ?: "판단 불가"} · 총: ${EyeBlinkState.total}")
                        Text("판정 ${EyeBlinkState.fatigueCount}회 · 예약: ${if (EyeBlinkState.fatiguePending) "Y" else "N"} · ${if (EyeBlinkState.fastTest) "빠른시험" else "기본"}")

                        val fast = EyeBlinkState.fastTest
                        val lowRate = if (fast) EyeFatigueDetector.FAST_LOW_RATE else EyeFatigueDetector.DEFAULT_LOW_RATE
                        val cooldownMs = if (fast) EyeFatigueDetector.FAST_COOLDOWN_MS else EyeFatigueDetector.DEFAULT_COOLDOWN_MS
                        val cooldownText = if (cooldownMs >= 60_000L) "${cooldownMs / 60_000L}분" else "${cooldownMs / 1000L}초"

                        HorizontalDivider()
                        Text(
                            "지금 적용 중인 판정 기준: ${if (fast) "빠른 시험" else "기본"}\n" +
                                    "분당 깜빡임 ${lowRate.toInt()}회 미만이면 판정 · 판정 후 ${cooldownText} 동안 재판정 없음",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(onClick = { EyeBlinkState.fastTest = !EyeBlinkState.fastTest }) {
                            Text("빠른 시험 토글 (쉬운 기준)")
                        }
                        Text(
                            "켜면 판정 기준이 쉬워져서 릴스를 조금만 봐도 \"눈 깜빡임 감소\"로 바로 판정돼요.\n" +
                                    "• 기본: 분당 ${EyeFatigueDetector.DEFAULT_LOW_RATE.toInt()}회 미만 · 재판정 대기 ${EyeFatigueDetector.DEFAULT_COOLDOWN_MS / 60_000L}분\n" +
                                    "• 빠른 시험: 분당 ${EyeFatigueDetector.FAST_LOW_RATE.toInt()}회 미만 · 재판정 대기 ${EyeFatigueDetector.FAST_COOLDOWN_MS / 1000L}초\n" +
                                    "측정은 그대로 하고, 판정하는 기준만 느슨해져요. 시험이 끝나면 꺼 주세요.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider()
                        Button(onClick = {
                            EyeBlinkState.fatiguePending = true
                            EyeBlinkState.fatiguePendingAt = SystemClock.elapsedRealtime()
                        }) { Text("눈 피로 개입 예약 (시험)") }
                        Text(
                            "카메라로 측정하지 않고, \"눈 피로 판정이 났다\"고 강제로 예약을 걸어 주는 버튼이에요.\n" +
                                    "누른 뒤 숏폼 화면을 벗어나거나 다음 릴스·쇼츠로 넘기면 캐릭터 개입이 떠야 해요. " +
                                    "개입 연결이 잘 되는지만 빠르게 확인할 때 써요. (예약은 10분 뒤 자동으로 사라져요)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EyeBar(label: String, value: Float?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(if (value == null) "$label: -" else "$label: ${(value * 100).toInt()}%")
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0x22000000))
        ) {
            Box(
                Modifier
                    .fillMaxWidth((value ?: 0f).coerceIn(0f, 1f))
                    .height(10.dp)
                    .background(ItvGreen)
            )
        }
    }
}