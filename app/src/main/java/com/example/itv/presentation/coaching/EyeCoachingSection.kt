package com.example.itv.presentation.coaching

import android.content.Intent
import com.example.itv.presentation.debug.EyeBlinkTestActivity
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.itv.composition.CoachingAccess
import com.example.itv.infrastructure.observation.camera.EyeBlinkAutoStart
import com.example.itv.infrastructure.observation.camera.EyeBlinkSettings
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvLine

@Composable
fun EyeCoachingSection() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun hasCamera() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    var enabled by remember { mutableStateOf(EyeBlinkSettings.enabled(context)) }
    var camGranted by remember { mutableStateOf(hasCamera()) }
    var coachingReady by remember { mutableStateOf(CoachingAccess.ready(context)) }
    var showConsent by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                camGranted = hasCamera()
                coachingReady = CoachingAccess.ready(context)
                enabled = EyeBlinkSettings.enabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun turnOn() {
        EyeBlinkSettings.setEnabled(context, true)
        enabled = true
        EyeBlinkAutoStart.sync(context)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val camLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        camGranted = granted
        if (granted) turnOn()
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("눈 깜빡임 측정 안내", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "• 인스타그램 릴스·유튜브 쇼츠를 볼 때만 전면 카메라를 켭니다.\n" +
                            "• 얼굴 영상은 기기 안에서 깜빡임 횟수를 세는 데만 쓰고, 사진·영상을 저장하거나 서버로 보내지 않습니다.\n" +
                            "• 분당 깜빡임이 크게 줄면 캐릭터가 눈 휴식을 제안합니다. 의학적 진단이 아닙니다.\n" +
                            "• 카메라 사용 중에는 알림이 표시되고, 배터리를 더 쓸 수 있습니다.\n" +
                            "• 언제든 이 스위치를 꺼서 중지할 수 있습니다."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConsent = false
                        if (hasCamera()) turnOn()
                        else camLauncher.launch(Manifest.permission.CAMERA)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ItvGreen)
                ) { Text("동의하고 켜기") }
            },
            dismissButton = { TextButton(onClick = { showConsent = false }) { Text("취소") } }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "👁 눈 깜빡임 코칭",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ItvGreen
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        if (on) {
                            showConsent = true
                        } else {
                            EyeBlinkSettings.setEnabled(context, false)
                            enabled = false
                            EyeBlinkAutoStart.stop(context)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ItvGreen
                    )
                )
            }
            Text(
                "숏폼을 볼 때 전면 카메라로 눈 깜빡임을 세고, 눈을 깜빡이는 횟수가 크게 줄면 눈 휴식을 제안해요.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (enabled) {
                Text(
                    if (camGranted) "✓ 카메라 권한 허용됨" else "! 카메라 권한이 필요해요",
                    fontSize = 12.sp
                )
                Text(
                    if (coachingReady) "✓ 코칭 기본 설정(동의·권한) 완료"
                    else "! 코칭 기본 설정(동의·권한)을 먼저 완료해 주세요",
                    fontSize = 12.sp
                )
                Text(
                    "※ 숏폼 감지를 위해 접근성 서비스가 켜져 있어야 해요.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { context.startActivity(Intent(context, EyeBlinkTestActivity::class.java)) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("카메라 인식 확인하기") }
            }
        }
    }
}