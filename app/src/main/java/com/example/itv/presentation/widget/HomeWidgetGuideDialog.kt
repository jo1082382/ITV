package com.example.itv.presentation.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.itv.domain.widget.WidgetBoundaryZone
import com.example.itv.infrastructure.customization.AppCustomizationStore
import com.example.itv.infrastructure.widget.ItvWidgetUpdater
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvDialogInsetSection
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PuppyMood

private data class WidgetDemoSample(
    val chipLabel: String,
    val streakText: String,
    val tierLabel: String,
    val mood: PuppyMood,
    val zone: WidgetBoundaryZone,
    val bottomBadge: String
)

private val WIDGET_DEMO_SAMPLES = listOf(
    WidgetDemoSample(
        chipLabel = "여유",
        streakText = "✨ 7일",
        tierLabel = "해맑",
        mood = PuppyMood.BRIGHT,
        zone = WidgetBoundaryZone.RELAXED,
        bottomBadge = "여유 +12"
    ),
    WidgetDemoSample(
        chipLabel = "주의",
        streakText = "🔥 5일",
        tierLabel = "웃음",
        mood = PuppyMood.SMILE,
        zone = WidgetBoundaryZone.CAUTION,
        bottomBadge = "주의 +2"
    ),
    WidgetDemoSample(
        chipLabel = "위험",
        streakText = "🔥 5일",
        tierLabel = "슬픔",
        mood = PuppyMood.SAD,
        zone = WidgetBoundaryZone.DANGER,
        bottomBadge = "위험 -4"
    )
)

/**
 * 설정 메뉴에서 여는 2×2 홈 화면 위젯 안내 및 원탭 추가 다이얼로그.
 * Android `AppWidgetManager.requestPinAppWidget`을 우선 사용하고,
 * 미지원 런처에서는 수동 추가 3단계 가이드를 자동으로 안내합니다.
 */
@Composable
fun HomeWidgetGuideDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val equippedPaperTheme = AppCustomizationStore.rememberEffectiveCalendarTheme()

    var hasActiveWidget by remember { mutableStateOf(ItvWidgetUpdater.hasActiveWidgets(context)) }
    var showManualSteps by remember { mutableStateOf(false) }
    var selectedDemoIdx by remember { mutableIntStateOf(0) }

    // 홈 화면에서 위젯 추가를 완료하고 돌아왔을 때 상태를 즉시 반영
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasActiveWidget = ItvWidgetUpdater.hasActiveWidgets(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pinSupported = remember(context) {
        runCatching {
            AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true
        }.getOrDefault(false)
    }

    val demo = WIDGET_DEMO_SAMPLES[selectedDemoIdx]
    val sceneImage = remember(demo.mood, demo.zone, equippedPaperTheme.id, isDark) {
        WidgetPuppyAvatarRenderer.getSceneBitmap(
            context = context,
            mood = demo.mood,
            zone = demo.zone,
            paperTheme = equippedPaperTheme,
            isDark = isDark
        ).asImageBitmap()
    }

    val (borderColor, badgeBg, badgeText) = when (demo.zone) {
        WidgetBoundaryZone.RELAXED, WidgetBoundaryZone.FRESH_DAY -> Triple(
            if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A),
            if (isDark) Color(0xFF1E3528) else Color(0xFFE6F8ED),
            if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
        )
        WidgetBoundaryZone.CAUTION -> Triple(
            if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
            if (isDark) Color(0xFF3D2E12) else Color(0xFFFFF3D6),
            if (isDark) Color(0xFFFDE68A) else Color(0xFFB45309)
        )
        WidgetBoundaryZone.DANGER -> Triple(
            if (isDark) Color(0xFFF87171) else Color(0xFFDC2626),
            if (isDark) Color(0xFF3E1D21) else Color(0xFFFEE2E2),
            if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
        )
    }
    val cardSurface = Color(if (isDark) equippedPaperTheme.darkCardArgb else equippedPaperTheme.lightCardArgb)
    val streakBg = if (isDark) Color(0xFF3C2518) else Color(0xFFFFEFE3)
    val streakText = if (isDark) Color(0xFFFB923C) else Color(0xFFC2410C)

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "홈 화면 2×2 위젯",
        icon = "🐾",
        subtitle = "바탕화면에서 강아지 표정과 스트릭을 한눈에",
        confirmLabel = null,
        titleBadge = {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (hasActiveWidget) {
                    if (isDark) Color(0xFF1E3528) else Color(0xFFE6F8ED)
                } else {
                    ItvInsetSurface
                },
                border = BorderStroke(
                    1.dp,
                    if (hasActiveWidget) ItvGreen else ItvLine
                )
            ) {
                Text(
                    text = if (hasActiveWidget) "추가됨 ✓" else "미설치",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (hasActiveWidget) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 인터랙티브 2×2 미니 프리뷰 무대
            ItvDialogInsetSection(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 실제 2×2 일러스트 위젯 프리뷰 카드
                    Box(
                        modifier = Modifier
                            .size(164.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardSurface)
                            .border(2.2.dp, borderColor, RoundedCornerShape(22.dp))
                    ) {
                        Image(
                            bitmap = sceneImage,
                            contentDescription = "위젯 미리보기 강아지 일러스트",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )

                        Column(
                            modifier = Modifier
                                .matchParentSize()
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(streakBg.copy(alpha = 0.95f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = demo.streakText,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = streakText
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (isDark) Color(0xE61F2A22) else Color(0xEEFFFFFF)
                                        )
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = demo.tierLabel,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeText
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(badgeBg.copy(alpha = 0.96f))
                                    .padding(horizontal = 10.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = demo.bottomBadge,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeText
                                )
                            }
                        }
                    }

                    // 3가지 상태(여유/주의/위험) 체험 칩
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WIDGET_DEMO_SAMPLES.forEachIndexed { idx, sample ->
                            val selected = idx == selectedDemoIdx
                            Surface(
                                onClick = { selectedDemoIdx = idx },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) ItvGreen else ItvCardSurface,
                                border = BorderStroke(1.2.dp, if (selected) ItvGreen else ItvLine)
                            ) {
                                Text(
                                    text = "${sample.chipLabel} 보기",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 핵심 안내 3줄
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                WidgetGuideBullet(
                    emoji = "🎨",
                    title = "내 캘린더 테마 배경 & 자유로운 크기 조절",
                    body = "적용한 캘린더 테마 일러스트가 위젯 배경에 반영되고, 홈 화면에서 1×1 · 2×1 · 2×2로 크기를 조절할 수 있어요."
                )
                WidgetGuideBullet(
                    emoji = "🚦",
                    title = "5단계 표정 + 74점 경계 3색 알림",
                    body = "해맑~아픔 5단계 표정과 74점 기준 여유 폭을 초록(여유)·주황(주의)·빨강(위험)으로 보여줘요."
                )
                WidgetGuideBullet(
                    emoji = "🔋",
                    title = "배터리 부담 없는 초저전력",
                    body = "화면이 꺼져 있을 땐 쉬고, 30분 주기 및 앱 이용 시에만 가볍게 갱신돼요."
                )
            }

            // 원탭 추가 버튼
            ItvTactileButton(
                onClick = {
                    val manager = AppWidgetManager.getInstance(context)
                    val provider = ComponentName(context, ItvStatusWidgetReceiver::class.java)
                    val requested = if (pinSupported && manager != null) {
                        runCatching {
                            manager.requestPinAppWidget(provider, null, null)
                        }.getOrDefault(false)
                    } else {
                        false
                    }
                    if (requested) {
                        com.example.itv.presentation.components.ItvToast.success(
                            context,
                            "홈 화면 추가 창을 띄웠어요. 확인을 눌러 위젯을 놓아 주세요"
                        )
                    } else {
                        showManualSteps = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                containerColor = ItvGreen,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Text(
                    text = if (hasActiveWidget) "홈 화면에 위젯 하나 더 추가하기" else "홈 화면에 바로 추가하기",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                )
            }

            // 수동 추가 안내 (미지원 런처이거나 사용자가 직접 보고 싶을 때)
            if (showManualSteps || !pinSupported) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(1.dp, ItvLine)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "직접 추가하는 방법",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "1. 휴대폰 홈 화면 빈 공간을 길게 누르기\n2. 하단 [위젯] 메뉴에서 'ITV' 검색\n3. 'ITV 강아지 상태 (2×2)'를 홈 화면으로 끌어다 놓기",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(0.dp))
                Text(
                    text = "팝업이 안 뜨나요? 수동 추가 방법 보기",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showManualSteps = true }
                        .padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun WidgetGuideBullet(
    emoji: String,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(ItvInsetSurface),
            contentAlignment = Alignment.Center
        ) {
            Text(text = emoji, fontSize = 13.sp)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
