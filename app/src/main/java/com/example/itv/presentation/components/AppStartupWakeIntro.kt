package com.example.itv.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private val STARTUP_SLEEP_WHISPER_LINES = listOf(
    "쉿! 강아지가 꿈나라 여행 중이에요 🤫",
    "조용히... 강아지가 푹 자고 있어요 💤",
    "발소리 살살! 깨지 않게 천천히 들어갈게요 🐾",
    "쿨쿨... 맛있는 개껌 꿈을 꾸고 있나 봐요 🦴",
    "쉿, 코 방울이 터지지 않게 조용히 기다려요 🫧",
    "살금살금... 조용히 오늘 화면을 준비 중이에요 🌙",
    "강아지 잠이 깰까 봐 살며시 불러오고 있어요 🤫",
    "조용조용... 강아지 몰래 오늘 하루를 열어볼게요 🐾",
    "코오... 눈도 마음도 잠깐 쉬어가는 시간이에요 🌿",
    "쉿! 방해하지 않게 조심조심 들어갈게요 💤"
)

/**
 * 앱 첫 실행 시 초기 로딩을 겸해 보여주는 잠자는 강아지 로딩 화면.
 *
 * - 자는 강아지(`itv_motion_sleep`) + 코 공깃방울 + `Z z z` 애니메이션을 유지하면서
 *   로딩마다 "자는 중이니 조용히!" 느낌의 대사를 랜덤으로 보여줍니다.
 * - 앱 이름은 `R.string.app_name`을 직접 참조하므로 추후 앱 이름을 바꾸면 자동으로 반영됩니다.
 */
@Composable
fun AppStartupWakeIntroScreen(
    isDataLoading: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val appName = stringResource(id = R.string.app_name)
    val whisperLine = remember { STARTUP_SLEEP_WHISPER_LINES.random() }

    var minDisplayDone by remember { mutableStateOf(false) }
    var finishedSent by remember { mutableStateOf(false) }
    val screenAlpha = remember { Animatable(1f) }

    // 랜덤 대사와 자는 모션을 짧고 편안하게 볼 수 있도록 최소 0.95초 확보
    LaunchedEffect(Unit) {
        delay(950L)
        minDisplayDone = true
    }

    LaunchedEffect(isDataLoading, minDisplayDone) {
        if (!isDataLoading && minDisplayDone && !finishedSent) {
            finishedSent = true
            screenAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
            onFinished()
        }
    }

    val transition = rememberInfiniteTransition(label = "startup_sleeping_intro")
    val breathPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 920, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "startup_breath"
    )
    val zzzPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "startup_zzz"
    )
    val dotPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 920, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "startup_dots"
    )

    val dotsText = ".".repeat((dotPhase.toInt() % 4) + 1)
    val zColor = if (isDark) Color(0xFFA9D8FF) else Color(0xFF4F82A8)
    val cushionInner = if (isDark) Color(0xFF2F3E35) else Color(0xFFF3ECE0)
    val cushionRim = if (isDark) Color(0xFF44594C) else Color(0xFFE0D2BD)
    val whisperBubbleBg = if (isDark) Color(0xFF1F2B24) else Color(0xFFFFFBF2)
    val whisperBubbleBorder = if (isDark) Color(0xFF4B6456) else Color(0xFFD4C5B0)
    val glowColor = zColor.copy(alpha = if (isDark) 0.16f else 0.12f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = screenAlpha.value }
            .background(MaterialTheme.colorScheme.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !isDataLoading
            ) {
                // 로딩 완료 후 화면을 탭하면 바로 메인으로 진입
                if (!finishedSent) {
                    finishedSent = true
                    onFinished()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // 부드러운 수면 후광
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.50f),
                    radius = size.minDimension * 0.50f
                ),
                radius = size.minDimension * 0.50f,
                center = Offset(size.width * 0.5f, size.height * 0.50f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 1. 상단 앱 이름 영역 (추후 strings.xml의 app_name 변경 시 자동 반영)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ItvMint,
                border = BorderStroke(1.2.dp, ItvLine)
            ) {
                Text(
                    text = "🐾 오늘도 건강한 화면 습관",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ItvGreen,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = appName,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(26.dp))

            // 2. 조용한 속삭임 대사 카드 (로딩마다 랜덤 문구)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = whisperBubbleBg,
                border = BorderStroke(1.4.dp, whisperBubbleBorder)
            ) {
                Text(
                    text = whisperLine,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. 중앙 자는 강아지 모션 (코 공깃방울 + Zzz)
            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center
            ) {
                // 바닥 포근한 낮잠 쿠션
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cushionW = size.width * 0.78f
                    val cushionH = size.height * 0.16f
                    val cushionLeft = (size.width - cushionW) * 0.5f
                    val cushionTop = size.height * 0.80f
                    drawOval(
                        color = cushionInner,
                        topLeft = Offset(cushionLeft, cushionTop),
                        size = Size(cushionW, cushionH)
                    )
                    drawOval(
                        color = cushionRim,
                        topLeft = Offset(cushionLeft, cushionTop),
                        size = Size(cushionW, cushionH),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }

                // 웅크려 자는 강아지 + 잔잔한 숨결 스케일
                Image(
                    painter = painterResource(id = R.drawable.itv_motion_sleep),
                    contentDescription = "자는 강아지 로딩 중",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleY = 1f + 0.032f * (1f - breathPhase)
                            scaleX = 1f + 0.014f * breathPhase
                            transformOrigin = TransformOrigin(0.5f, 0.88f)
                        }
                )

                // 코 공깃방울 + 떠다니는 Zzz
                val zSpecs = remember {
                    listOf(
                        Triple(0.00f, 0.052f, 0.0f),
                        Triple(0.33f, 0.068f, 0.04f),
                        Triple(0.66f, 0.082f, 0.08f)
                    )
                }
                val zPath = remember { Path() }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    val noseX = w * 0.640f
                    val noseY = h * 0.832f
                    val minR = w * 0.032f
                    val maxR = w * 0.118f
                    val r = minR + (maxR - minR) * breathPhase
                    val wobble = sin(zzzPhase * 2f * PI.toFloat()) * 0.045f
                    val rx = r * (1f + wobble)
                    val ry = r * (1f - wobble * 0.8f)
                    val bubbleCenter = Offset(
                        x = noseX + r * 0.76f,
                        y = noseY + r * 0.28f
                    )

                    drawOval(
                        color = Color(0xFF1F2B38).copy(alpha = 0.12f * (0.4f + 0.6f * breathPhase)),
                        topLeft = Offset(bubbleCenter.x - rx * 0.72f, bubbleCenter.y + ry * 0.86f),
                        size = Size(rx * 1.44f, ry * 0.42f)
                    )
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xF2FFFFFF),
                                Color(0xC4C9ECFF),
                                Color(0xDE7DC8F8)
                            ),
                            center = Offset(bubbleCenter.x - rx * 0.28f, bubbleCenter.y - ry * 0.28f),
                            radius = maxOf(rx, ry) * 1.35f
                        ),
                        topLeft = Offset(bubbleCenter.x - rx, bubbleCenter.y - ry),
                        size = Size(rx * 2f, ry * 2f)
                    )
                    drawOval(
                        color = Color(0xFF427399).copy(alpha = 0.78f),
                        topLeft = Offset(bubbleCenter.x - rx, bubbleCenter.y - ry),
                        size = Size(rx * 2f, ry * 2f),
                        style = Stroke(width = 1.5.dp.toPx())
                    )

                    val shineR = r * 0.44f
                    if (shineR > 2f) {
                        drawArc(
                            color = Color.White.copy(alpha = 0.92f),
                            startAngle = 205f,
                            sweepAngle = 72f,
                            useCenter = false,
                            topLeft = Offset(bubbleCenter.x - rx * 0.66f, bubbleCenter.y - ry * 0.66f),
                            size = Size(rx * 1.32f, ry * 1.32f),
                            style = Stroke(width = (r * 0.17f).coerceIn(1.2f, 3.2f), cap = StrokeCap.Round)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = (r * 0.11f).coerceIn(1.0f, 2.5f),
                            center = Offset(bubbleCenter.x + rx * 0.34f, bubbleCenter.y + ry * 0.34f)
                        )
                    }

                    zSpecs.forEach { (phaseOffset, zSizeRatio, xShiftRatio) ->
                        val zSize = w * zSizeRatio
                        val t = (zzzPhase + phaseOffset) % 1f
                        val alpha = when {
                            t < 0.22f -> t / 0.22f
                            t > 0.72f -> ((1f - t) / 0.28f).coerceIn(0f, 1f)
                            else -> 1f
                        } * 0.85f
                        val sway = sin(t * 2f * PI.toFloat()) * w * 0.028f
                        val zx = w * (0.69f + xShiftRatio) + t * w * 0.09f + sway
                        val zy = h * 0.50f - t * h * 0.32f
                        val half = zSize * 0.5f * (0.80f + 0.28f * t)
                        zPath.rewind()
                        zPath.moveTo(zx - half, zy - half)
                        zPath.lineTo(zx + half, zy - half)
                        zPath.lineTo(zx - half, zy + half)
                        zPath.lineTo(zx + half, zy + half)
                        drawPath(
                            path = zPath,
                            color = zColor.copy(alpha = alpha),
                            style = Stroke(
                                width = (zSize * 0.22f).coerceIn(1.6f, 3.2f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 4. 하단 로딩 표시
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "로딩 중",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = dotsText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = ItvGreen,
                    modifier = Modifier.width(28.dp),
                    textAlign = TextAlign.Start
                )
            }
        }
    }
}
