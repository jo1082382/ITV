package com.example.itv.presentation.guide

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.R
import com.example.itv.domain.reward.DailyRestRewardPolicy
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.LocalDarkTheme
import kotlinx.coroutines.launch

private const val GUIDE_PAGE_COUNT = 4

/**
 * 첫 사용 시 1회 자동 노출되고, 이후에는 설정 › 이용 가이드 등에서 언제든 다시 볼 수 있는
 * 4장 슬라이드형 친근한 앱 이용 가이드 튜토리얼 다이얼로그.
 */
@Composable
fun AppGuideTutorialDialog(
    initialPage: Int = 0,
    isReplay: Boolean = false,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE6EFE8) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFAEC0B3) else Color(0xFF5D5247)
    val accentGreen = ItvGreen
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, GUIDE_PAGE_COUNT - 1),
        pageCount = { GUIDE_PAGE_COUNT }
    )
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        ItvTactileCard(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(26.dp),
            containerColor = ItvCardSurface,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 2.dp,
            shadowOffsetX = 2.dp,
            shadowOffsetY = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 상단 헤더: 이용 가이드 배지 + 건너뛰기/닫기
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentGreen.copy(alpha = if (isDark) 0.20f else 0.12f),
                        border = BorderStroke(1.dp, accentGreen.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "🐾 이용 가이드 · ${pagerState.currentPage + 1}/$GUIDE_PAGE_COUNT",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accentGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.5.dp)
                        )
                    }

                    Surface(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        color = ItvInsetSurface,
                        border = BorderStroke(1.1.dp, ItvLine)
                    ) {
                        Text(
                            text = if (isReplay || pagerState.currentPage == GUIDE_PAGE_COUNT - 1) "닫기" else "건너뛰기",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = subInk,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.5.dp)
                        )
                    }
                }

                // 4장 스와이프 본문
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalAlignment = Alignment.Top
                ) { page ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (page) {
                            0 -> GuidePageWelcome(isDark = isDark, textInk = textInk, subInk = subInk)
                            1 -> GuidePageRestMissions(isDark = isDark, textInk = textInk, subInk = subInk)
                            2 -> GuidePageAutonomousReward(isDark = isDark, textInk = textInk, subInk = subInk)
                            else -> GuidePageGrowthAndDecor(isDark = isDark, textInk = textInk, subInk = subInk)
                        }
                    }
                }

                // 하단 인디케이터 점
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(GUIDE_PAGE_COUNT) { idx ->
                        val selected = pagerState.currentPage == idx
                        val dotWidth by animateDpAsState(
                            targetValue = if (selected) 22.dp else 7.dp,
                            animationSpec = tween(220),
                            label = "guideDotWidth"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (selected) accentGreen else ItvInkBorder.copy(alpha = 0.40f),
                            animationSpec = tween(220),
                            label = "guideDotColor"
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(7.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                // 하단 이전 / 다음·시작하기 택타일 버튼
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pagerState.currentPage > 0) {
                        ItvTactileButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                                }
                            },
                            modifier = Modifier
                                .weight(0.36f)
                                .height(48.dp),
                            shape = RoundedCornerShape(15.dp),
                            containerColor = ItvInsetSurface,
                            contentColor = textInk,
                            borderColor = ItvInkBorder,
                            shadowColor = ItvInkShadow,
                            borderWidth = 1.5.dp,
                            shadowOffsetX = 1.dp,
                            shadowOffsetY = 2.5.dp
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "이전",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = textInk
                                )
                            }
                        }
                    }

                    val isLast = pagerState.currentPage == GUIDE_PAGE_COUNT - 1
                    val primaryContentColor = if (isDark) Color(0xFF0A1F12) else Color.White
                    ItvTactileButton(
                        onClick = {
                            if (isLast) {
                                onDismiss()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(GUIDE_PAGE_COUNT - 1))
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(if (pagerState.currentPage > 0) 0.64f else 1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(15.dp),
                        containerColor = accentGreen,
                        contentColor = primaryContentColor,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.6.dp,
                        shadowOffsetX = 1.5.dp,
                        shadowOffsetY = 3.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    !isLast -> "다음"
                                    isReplay -> "확인했어요 🐾"
                                    else -> "좋아, 시작해볼게! 🐾"
                                },
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = primaryContentColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideHeroStage(
    drawableRes: Int,
    speechBubble: String,
    accentBgLight: Color,
    accentBgDark: Color,
    isDark: Boolean
) {
    val stageBg = if (isDark) accentBgDark else accentBgLight
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = ItvInsetSurface,
            border = BorderStroke(1.2.dp, ItvInkBorder.copy(alpha = 0.55f))
        ) {
            Text(
                text = speechBubble,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) Color(0xFFE2ECE4) else Color(0xFF3A3128),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(stageBg, stageBg.copy(alpha = 0.25f))
                    )
                )
                .border(1.5.dp, ItvInkBorder.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(drawableRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(96.dp)
                    .padding(4.dp)
            )
        }
    }
}

@Composable
private fun GuidePageWelcome(
    isDark: Boolean,
    textInk: Color,
    subInk: Color
) {
    val highlight = ItvGreen
    GuideHeroStage(
        drawableRes = R.drawable.itv_motion_wave,
        speechBubble = "안녕! 나는 너의 휴식 메이트야 🐾",
        accentBgLight = Color(0xFFE3F3E8),
        accentBgDark = Color(0xFF1D3528),
        isDark = isDark
    )

    Text(
        text = "반가워요!\n건강한 휴식을 함께할게요",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        color = textInk,
        textAlign = TextAlign.Center,
        lineHeight = 28.sp
    )

    Text(
        text = buildAnnotatedString {
            append("폰을 ")
            boldSpan(textInk) { append("오래 보거나 밤늦게 쇼츠에 빠졌을 때") }
            append(", 내가 슬쩍 찾아가서 ")
            boldSpan(highlight) { append("“잠깐 같이 쉬자!”") }
            append(" 하고 다정하게 말을 걸어줄게요.\n\n")
            append("메시지나 댓글을 입력하는 중에는 ")
            boldSpan(textInk) { append("방해하지 않고 조용히 기다리니") }
            append(" 편하게 써도 괜찮아요.")
        },
        fontSize = 13.5.sp,
        lineHeight = 20.5.sp,
        color = subInk,
        textAlign = TextAlign.Center
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GuideMiniPill(
            text = "📱 장시간·숏폼 감지",
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )
        GuideMiniPill(
            text = "⌨️ 입력 중 방해 금지",
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GuidePageRestMissions(
    isDark: Boolean,
    textInk: Color,
    subInk: Color
) {
    val highlight = ItvGreen
    val warmGold = if (isDark) Color(0xFFFFCA6B) else Color(0xFFB8670A)

    GuideHeroStage(
        drawableRes = R.drawable.itv_motion_bone,
        speechBubble = "잠깐 쉬고 오면 선물을 줄게! 🎁",
        accentBgLight = Color(0xFFFFF1DB),
        accentBgDark = Color(0xFF362A19),
        isDark = isDark
    )

    Text(
        text = "휴식 미션을 완료하면\nEXP와 포인트를 드려요",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        color = textInk,
        textAlign = TextAlign.Center,
        lineHeight = 28.sp
    )

    Text(
        text = buildAnnotatedString {
            append("내가 찾아갔을 때 잠깐 폰을 내려놓고 ")
            boldSpan(textInk) { append("휴식 미션") }
            append("을 마치면 ")
            boldSpan(highlight) { append("경험치(EXP)") }
            append("와 ")
            boldSpan(warmGold) { append("포인트(P)") }
            append("가 쌓여요.\n\n")
            append("미션 보너스는 ")
            boldSpan(textInk) { append("하루 최대 ${DailyRestRewardPolicy.DAILY_REWARD_CAP}회") }
            append("까지 챙길 수 있고, 휴식이 차곡차곡 모이면 나와 함께한 ")
            boldSpan(textInk) { append("산책 엽서") }
            append("도 우편함에 도착해요!")
        },
        fontSize = 13.5.sp,
        lineHeight = 20.5.sp,
        color = subInk,
        textAlign = TextAlign.Center
    )

    // 3회 상한 시각화 카드
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = ItvInsetSurface,
        border = BorderStroke(1.2.dp, ItvInkBorder.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "오늘의 휴식 미션 보너스 (하루 최대 ${DailyRestRewardPolicy.DAILY_REWARD_CAP}회)",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = textInk
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("🐾 1회", "🐾 2회", "🐾 3회").forEach { slot ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDark) Color(0xFF203428) else Color(0xFFE7F5EC),
                        border = BorderStroke(1.dp, highlight.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = slot,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = highlight
                            )
                            Text(
                                text = "EXP · P",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = subInk
                            )
                        }
                    }
                }
            }
            Text(
                text = buildAnnotatedString {
                    append("💡 처음 말을 걸었을 때 ")
                    boldSpan(textInk) { append("바로 수락해서 쉬면 보너스가 더 커요!") }
                },
                fontSize = 11.5.sp,
                color = subInk,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun GuidePageAutonomousReward(
    isDark: Boolean,
    textInk: Color,
    subInk: Color
) {
    val highlight = ItvGreen

    GuideHeroStage(
        drawableRes = R.drawable.itv_motion_front,
        speechBubble = "내가 안 찾아가도 걱정 마! 🌿",
        accentBgLight = Color(0xFFDFF4E8),
        accentBgDark = Color(0xFF173626),
        isDark = isDark
    )

    Text(
        text = "개입이 없다면?\n오히려 더 큰 선물을 드려요!",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        color = textInk,
        textAlign = TextAlign.Center,
        lineHeight = 28.sp
    )

    Text(
        text = buildAnnotatedString {
            boldSpan(textInk) { append("“미션을 받으려고 일부러 폰을 오래 봐야 하나?” ") }
            append("전혀 아니에요!\n\n")
            append("개입 없이 ")
            boldSpan(highlight) { append("스스로 건강하게 하루를 보내면") }
            append(", 다음 날 아침 ")
            boldSpan(textInk) { append("해맑음·웃음 도장") }
            append("을 찍을 때 ")
            boldSpan(highlight) { append("더 높은 경험치·포인트") }
            append("와 ")
            boldSpan(textInk) { append("자율 산책 횟수") }
            append("를 한꺼번에 챙겨드려요.")
        },
        fontSize = 13.5.sp,
        lineHeight = 20.5.sp,
        color = subInk,
        textAlign = TextAlign.Center
    )

    // 직관적 2줄 비교 카드
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ItvInsetSurface,
            border = BorderStroke(1.dp, ItvInkBorder.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = "🐾", fontSize = 18.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "개입 휴식 미션 완료",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk
                    )
                    Text(
                        text = "하루 최대 ${DailyRestRewardPolicy.DAILY_REWARD_CAP}회 · EXP + 포인트 + 산책 적립",
                        fontSize = 11.5.sp,
                        color = subInk
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = if (isDark) Color(0xFF193527) else Color(0xFFE7F7EE),
            border = BorderStroke(1.5.dp, highlight.copy(alpha = 0.72f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = "🌿", fontSize = 18.sp)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "개입 없이 스스로 조절",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = highlight
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = highlight
                        ) {
                            Text(
                                text = "더 큰 보상",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDark) Color(0xFF0A1F12) else Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                            )
                        }
                    }
                    Text(
                        text = buildAnnotatedString {
                            append("아침 도장으로 ")
                            boldSpan(textInk) { append("더 높은 EXP·포인트") }
                            append(" + 자율 산책(해맑음 ${DailyRestRewardPolicy.GOLD_TARGET_DAILY_WALKS}회 · 웃음 ${DailyRestRewardPolicy.SILVER_TARGET_DAILY_WALKS}회) 자동 적립! 목표보다 여유 있게 쉬면 ")
                            boldSpan(highlight) { append("여유 휴식 보너스(최대 +${DailyRestRewardPolicy.MAX_SPARE_REST_BONUS_PERCENT}%)") }
                            append("까지 ✨")
                        },
                        fontSize = 11.5.sp,
                        lineHeight = 16.5.sp,
                        color = subInk
                    )
                }
            }
        }
    }
}

@Composable
private fun GuidePageGrowthAndDecor(
    isDark: Boolean,
    textInk: Color,
    subInk: Color
) {
    val highlight = ItvGreen
    val warmGold = if (isDark) Color(0xFFFFCA6B) else Color(0xFFB8670A)

    GuideHeroStage(
        drawableRes = R.drawable.itv_motion_front_run_a,
        speechBubble = "함께 성장하고 앱도 꾸며보자! ✨",
        accentBgLight = Color(0xFFFFF3DC),
        accentBgDark = Color(0xFF332A18),
        isDark = isDark
    )

    Text(
        text = "레벨업 혜택과 함께\n나만의 앱으로 꾸며보세요",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
        color = textInk,
        textAlign = TextAlign.Center,
        lineHeight = 28.sp
    )

    Text(
        text = buildAnnotatedString {
            append("경험치가 쌓여 ")
            boldSpan(highlight) { append("레벨이 오르면") }
            append(" 멋진 ")
            boldSpan(textInk) { append("칭호·프로필 테두리·포인트 보너스") }
            append("가 열려요.\n\n")
            append("모은 ")
            boldSpan(warmGold) { append("포인트") }
            append("로는 다양한 아이템과 스타일로 ")
            boldSpan(textInk) { append("앱을 나만의 분위기로 꾸밀 수 있어요!") }
            append("\n\n")
            append("이 안내는 언제든 ")
            boldSpan(textInk) { append("설정 › 이용 가이드") }
            append("에서 다시 볼 수 있어요.")
        },
        fontSize = 13.5.sp,
        lineHeight = 20.5.sp,
        color = subInk,
        textAlign = TextAlign.Center
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GuideMiniPill(
            text = "🏆 칭호·테두리",
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )
        GuideMiniPill(
            text = "🎨 앱 꾸미기",
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )
        GuideMiniPill(
            text = "✉️ 산책 엽서",
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GuideMiniPill(
    text: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = ItvInsetSurface,
        border = BorderStroke(1.dp, ItvInkBorder.copy(alpha = 0.40f))
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isDark) Color(0xFFDDE8E0) else Color(0xFF3E352B),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
        )
    }
}

private inline fun AnnotatedString.Builder.boldSpan(
    color: Color,
    block: AnnotatedString.Builder.() -> Unit
) {
    withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = color)) {
        block()
    }
}
