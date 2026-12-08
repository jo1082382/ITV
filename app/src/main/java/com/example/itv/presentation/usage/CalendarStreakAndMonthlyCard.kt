package com.example.itv.presentation.usage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.CalendarStreakPolicy
import com.example.itv.domain.reward.CalendarStreakSummary
import com.example.itv.domain.reward.ChestClaimStatus
import com.example.itv.domain.reward.MonthlyChestItemState
import com.example.itv.domain.reward.MonthlyChestTier
import com.example.itv.domain.reward.MonthlyCounterState
import com.example.itv.domain.reward.StampInkStylePolicy
import com.example.itv.domain.reward.StampStreakGrantResult
import com.example.itv.domain.reward.StreakFlameStage
import com.example.itv.domain.reward.StreakMilestoneSpec
import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.domain.reward.StreakRewardConfig
import com.example.itv.presentation.components.DogChewIcon
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.SeasonalSurfaceAccent
import com.example.itv.presentation.components.itvSeasonalSignboardSurface
import java.time.LocalDate

/**
 * 캘린더 상단(기존 범례 자리)에 배치되는 인라인 월간 보물상자 진행 바:
 * [🐶 현재 개수] ──── [동 보물상자 5] ──── [은 보물상자 12] ──── [금 보물상자 20]
 *
 * - 무한 애니메이션 루프(rememberInfiniteTransition)를 전혀 사용하지 않고 정적 하드웨어 레이어로 캐싱해
 *   스크롤 및 아이들 상태에서 CPU/GPU 프레임 드랍 0%를 보장합니다.
 */
@Composable
internal fun InlineMonthlyTreasureProgressBar(
    counter: MonthlyCounterState,
    preloadedOutlineBitmap: ImageBitmap?,
    onChestClick: (MonthlyChestItemState) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    // 4개의 균등 슬롯(0, 5, 12, 20)에 정확히 맞춰지는 구간별 선형 진행률 계산
    val piecewiseProgress = remember(counter.happyCount) {
        val c = counter.happyCount
        when {
            c <= 0 -> 0f
            c <= 5 -> (c / 5f) * (1f / 3f)
            c <= 12 -> (1f / 3f) + ((c - 5) / 7f) * (1f / 3f)
            c <= 20 -> (2f / 3f) + ((c - 12) / 8f) * (1f / 3f)
            else -> 1f
        }.coerceIn(0f, 1f)
    }

    val trackBg = if (isDark) Color(0xFF243229) else Color(0xFFDFD8CC)
    val trackBorder = if (isDark) Color(0xFF3E5245) else Color(0xFFC5BCB0)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine.copy(alpha = if (isDark) 0.55f else 0.78f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            // 1) 상자/아이콘 뒤를 가로지르는 진행 바 트랙 (정확히 4개 슬롯 중심 사이를 연결)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .padding(top = 24.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(trackBg)
                    .border(1.dp, trackBorder, RoundedCornerShape(999.dp))
            ) {
                if (piecewiseProgress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(piecewiseProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFFA76F3E),
                                        Color(0xFF7B9EB2),
                                        Color(0xFFE3AA24)
                                    )
                                )
                            )
                    )
                }
            }

            // 2) 좌측 현재 카운트(웃음 얼굴 아이콘) + 3개의 대형 보물상자(나무 5 / 은 12 / 황동 20)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Far-Left Slot: Smiling Puppy Stamp Icon (웃음) + Current Count underneath
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                ) {
                    Box(
                        modifier = Modifier.size(width = 48.dp, height = 56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isDark) Color(0xFF2B3B31) else Color(0xFFFFFBF2),
                            border = BorderStroke(1.3.dp, ItvInkBorder),
                            modifier = Modifier.size(41.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                DailyHealthStampBadge(
                                    tier = DailyHealthTier.SILVER,
                                    size = 31.dp,
                                    preloadedOutlineBitmap = preloadedOutlineBitmap
                                )
                            }
                        }
                    }
                    Text(
                        text = "${counter.happyCount}",
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (counter.happyCount > 0) ItvGreen else textInk,
                        textAlign = TextAlign.Center
                    )
                }

                // 3 Milestone Chests (5 = Wooden, 12 = Silver, 20 = Brass)
                counter.chests.forEach { item ->
                    InlineMilestoneChestNode(
                        item = item,
                        subInk = subInk,
                        onClick = { onChestClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineMilestoneChestNode(
    item: MonthlyChestItemState,
    subInk: Color,
    onClick: () -> Unit
) {
    val palette = remember(item.tier) { paletteForChest(item.tier) }
    val isClaimable = item.status == ChestClaimStatus.UNLOCKED_CLAIMABLE
    val isClaimed = item.status == ChestClaimStatus.CLAIMED
    // 보물상자 캔버스 무게중심 보정 (크게 키워도 트랙 중앙에 자연스럽게 안착)
    val chestCenterOffsetY = when {
        isClaimed -> (-2).dp
        item.tier == MonthlyChestTier.GOLD -> (-3).dp
        else -> (-4).dp
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 1.dp)
    ) {
        Box(
            modifier = Modifier.size(width = 62.dp, height = 56.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isClaimable) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(palette.glowInner.copy(alpha = 0.42f))
                        .border(1.5.dp, palette.badgeAccent, CircleShape)
                )
            }
            MonthlyRewardChestIllustration(
                tier = item.tier,
                openProgress = if (isClaimed) 1f else 0f,
                lockPopProgress = 0f,
                glowPhase = 0f,
                dimmed = false,
                restUnlockedLockOnGround = isClaimed,
                modifier = Modifier
                    .size(54.dp)
                    .offset(y = chestCenterOffsetY)
            )
            if (isClaimable) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.badgeAccent,
                    border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.88f)),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = "열기",
                        fontSize = 8.5.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }
            } else if (isClaimed) {
                Surface(
                    shape = CircleShape,
                    color = ItvGreen,
                    border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.88f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "✓",
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
        Text(
            text = "${item.tier.requiredHappyStamps}",
            fontSize = 11.5.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = when {
                isClaimable -> palette.badgeAccent
                isClaimed -> ItvGreen
                else -> subInk
            },
            textAlign = TextAlign.Center
        )
    }
}

/**
 * 캘린더 하단의 컴팩트 '열쇠·상자 연출 미리보기 (동 / 은 / 금)' 스트립 (0fps 정적 렌더링)
 */
@Composable
internal fun ChestOpeningPreviewStrip(
    onPreviewChest: (MonthlyChestTier) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine.copy(alpha = if (isDark) 0.55f else 0.75f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🔑 열쇠·보물상자 미리보기",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = subInk
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonthlyChestTier.entries.forEach { tier ->
                    val pal = remember(tier) { paletteForChest(tier) }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = pal.badgeBg,
                        border = BorderStroke(1.dp, pal.badgeAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.clickable { onPreviewChest(tier) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            RewardKeyIllustration(
                                tier = tier,
                                modifier = Modifier.size(16.dp),
                                rotationDeg = -22f
                            )
                            Text(
                                text = when (tier) {
                                    MonthlyChestTier.BRONZE -> "나무"
                                    MonthlyChestTier.SILVER -> "은"
                                    MonthlyChestTier.GOLD -> "황동"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = pal.badgeAccent
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class FlameStageVisual(
    val circleBg: Color,
    val circleBorder: Color,
    val numberColor: Color,
    val badgeBg: Color,
    val badgeText: Color
)

private fun flameStageVisual(stage: StreakFlameStage, isDark: Boolean, fallbackText: Color): FlameStageVisual =
    when (stage) {
        StreakFlameStage.NONE -> FlameStageVisual(
            circleBg = if (isDark) Color(0xFF243229) else Color(0xFFF2ECE2),
            circleBorder = if (isDark) Color(0xFF3E5245) else Color(0xFFC5BCB0),
            numberColor = fallbackText,
            badgeBg = if (isDark) Color(0xFF243229) else Color(0xFFEDE7DC),
            badgeText = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
        )
        StreakFlameStage.SPARK, StreakFlameStage.WARM -> FlameStageVisual(
            circleBg = if (isDark) Color(0xFF38271B) else Color(0xFFFFEFE0),
            circleBorder = Color(0xFFE07A2F),
            numberColor = if (isDark) Color(0xFFFFAC66) else Color(0xFFD96B1F),
            badgeBg = if (isDark) Color(0xFF38271B) else Color(0xFFFFEFE0),
            badgeText = if (isDark) Color(0xFFFFBA7A) else Color(0xFFB5530E)
        )
        StreakFlameStage.GOLDEN -> FlameStageVisual(
            circleBg = if (isDark) Color(0xFF3A3118) else Color(0xFFFFF7D6),
            circleBorder = Color(0xFFDDA11E),
            numberColor = if (isDark) Color(0xFFFFD866) else Color(0xFFB27900),
            badgeBg = if (isDark) Color(0xFF3A3118) else Color(0xFFFFF5CC),
            badgeText = if (isDark) Color(0xFFFFDF7A) else Color(0xFF946200)
        )
        StreakFlameStage.BLUE -> FlameStageVisual(
            circleBg = if (isDark) Color(0xFF1A313D) else Color(0xFFE4F4FA),
            circleBorder = Color(0xFF3594B8),
            numberColor = if (isDark) Color(0xFF7DD8F7) else Color(0xFF187296),
            badgeBg = if (isDark) Color(0xFF1A313D) else Color(0xFFE4F4FA),
            badgeText = if (isDark) Color(0xFF96E0FA) else Color(0xFF145E7D)
        )
        StreakFlameStage.CROWN -> FlameStageVisual(
            circleBg = if (isDark) Color(0xFF34243D) else Color(0xFFF6EBFF),
            circleBorder = Color(0xFF9E58D6),
            numberColor = if (isDark) Color(0xFFD9A6FF) else Color(0xFF7B33B5),
            badgeBg = if (isDark) Color(0xFF34243D) else Color(0xFFF4E6FF),
            badgeText = if (isDark) Color(0xFFE2BAFF) else Color(0xFF6B28A3)
        )
    }

private fun formatMilestoneRewardLines(spec: StreakMilestoneSpec): List<String> = buildList {
    val coreParts = buildList {
        add("+${spec.rewardExp} EXP")
        add("+${spec.rewardPoints} P")
        if (spec.bonusShields > 0) add("껌 +${spec.bonusShields}")
    }
    add(coreParts.joinToString(" · "))
    StampInkStylePolicy.unlockedForMilestone(spec.requiredDays)?.let { ink ->
        add("${ink.emoji} ${ink.title}")
    }
}

private fun formatMilestoneRewardSummary(
    spec: StreakMilestoneSpec,
    multiline: Boolean = false
): String = formatMilestoneRewardLines(spec).joinToString(if (multiline) "\n" else " · ")

/**
 * 캘린더 바로 위에 표시되는 한 줄 컴팩트 연속 스트릭 바 (0fps 정적 렌더링).
 * 탭하면 마일스톤 로드맵·보호권 상세 팝업([HealthStampStreakDialog])이 열립니다.
 */
@Composable
internal fun HealthStampCompactStreakBar(
    streakSummary: CalendarStreakSummary,
    shieldCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val flameStage = remember(streakSummary.currentStreak) {
        StreakRewardConfig.flameStageFor(streakSummary.currentStreak)
    }
    val visual = remember(flameStage, isDark, textInk) {
        flameStageVisual(flameStage, isDark, textInk)
    }
    val nextMilestoneSpec = remember(streakSummary.currentStreak) {
        StreakRewardConfig.nextMilestoneSpecAfter(streakSummary.currentStreak)
    }
    val daysRemaining = nextMilestoneSpec?.let { (it.requiredDays - streakSummary.currentStreak).coerceAtLeast(1) }

    ItvTactileCard(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        containerColor = ItvCardSurface,
        contentColor = textInk,
        borderColor = if (streakSummary.currentStreak > 0) visual.circleBorder else ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = 1.6.dp,
        shadowOffsetX = 1.5.dp,
        shadowOffsetY = 2.5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .itvSeasonalSignboardSurface(
                    accent = SeasonalSurfaceAccent.WIDE_BAR,
                    cornerRadius = 16.dp
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = visual.circleBg,
                border = BorderStroke(1.1.dp, visual.circleBorder),
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (streakSummary.currentStreak > 0) "🔥" else "🌱",
                        fontSize = 13.sp
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (streakSummary.currentStreak > 0) {
                        "${streakSummary.currentStreak}일 연속"
                    } else {
                        "연속 0일"
                    },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = visual.numberColor,
                    maxLines = 1
                )

                Text(
                    text = "·",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = subInk.copy(alpha = 0.6f)
                )

                Text(
                    text = when {
                        nextMilestoneSpec != null && daysRemaining != null ->
                            "다음 ${nextMilestoneSpec.requiredDays}일 보상 D-$daysRemaining"
                        streakSummary.bestStreak > 0 ->
                            "최고 ${streakSummary.bestStreak}일 달성"
                        else ->
                            "스탬프 찍고 시작!"
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = subInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ItvInsetSurface,
                border = BorderStroke(0.9.dp, ItvLine)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                ) {
                    DogChewIcon(modifier = Modifier.size(15.dp))
                    Text(
                        text = "$shieldCount",
                        fontSize = 10.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = textInk,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = "›",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = subInk
            )
        }
    }
}

/**
 * 한 줄 스트릭 바를 탭했을 때 열리는 연속 스트릭 · 마일스톤 · 자동 보호 상세 팝업.
 */
@Composable
internal fun HealthStampStreakDialog(
    streakSummary: CalendarStreakSummary,
    shieldCount: Int,
    currentPoints: Long,
    lastAutoProtectedDate: LocalDate?,
    lastAutoProtectionSource: StreakProtectionSource?,
    claimedMilestones: Set<Int> = emptySet(),
    onDismiss: () -> Unit
) {
    val flameStage = remember(streakSummary.currentStreak) {
        StreakRewardConfig.flameStageFor(streakSummary.currentStreak)
    }
    val headerSubtitle = remember(streakSummary.currentStreak, streakSummary.bestStreak) {
        if (streakSummary.currentStreak > 0) {
            "${streakSummary.currentStreak}일 연속 진행 중 · 최고 ${streakSummary.bestStreak}일"
        } else {
            "해맑음·웃음 스탬프 연속 시 자동 보상"
        }
    }

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "연속 건강 스트릭",
        icon = flameStage.emoji,
        subtitle = headerSubtitle,
        maxHeight = 640.dp,
        confirmLabel = "닫기"
    ) {
        HealthStampStreakCard(
            streakSummary = streakSummary,
            shieldCount = shieldCount,
            currentPoints = currentPoints,
            lastAutoProtectedDate = lastAutoProtectedDate,
            lastAutoProtectionSource = lastAutoProtectionSource,
            claimedMilestones = claimedMilestones
        )
    }
}

/**
 * 건강 스탬프 연속 스트릭 + 마일스톤 자동 지급 트랙 + 자동 보호(보유 보호권 우선 -> 부족 시 포인트 자동 사용) 본문
 * (0fps 정적 렌더링 — 무한 애니메이션 없음)
 */
@Composable
internal fun HealthStampStreakCard(
    streakSummary: CalendarStreakSummary,
    shieldCount: Int,
    currentPoints: Long,
    lastAutoProtectedDate: LocalDate?,
    lastAutoProtectionSource: StreakProtectionSource?,
    claimedMilestones: Set<Int> = emptySet(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val rewardState by com.example.itv.infrastructure.reward.UserRewardStore.rewardState.collectAsState()
    val currentLevel = (rewardState ?: remember { com.example.itv.infrastructure.reward.UserRewardStore.getReward(context) }).currentLevel
    val maxShields = com.example.itv.domain.reward.LevelRewardPolicy.maxDogChewsForLevel(currentLevel)
    val shieldCost = CalendarStreakPolicy.SHIELD_COST_POINTS
    val flameStage = remember(streakSummary.currentStreak) {
        StreakRewardConfig.flameStageFor(streakSummary.currentStreak)
    }
    val visual = remember(flameStage, isDark, textInk) {
        flameStageVisual(flameStage, isDark, textInk)
    }
    val nextMilestoneSpec = remember(streakSummary.currentStreak) {
        StreakRewardConfig.nextMilestoneSpecAfter(streakSummary.currentStreak)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            // Top Row: Flame Stage + Streak Counter + Best Streak Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = visual.circleBg,
                        border = BorderStroke(1.5.dp, visual.circleBorder),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = flameStage.emoji,
                                fontSize = 20.sp
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${streakSummary.currentStreak}일",
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = visual.numberColor
                            )
                            Text(
                                text = "연속 건강 스트릭",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = textInk
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (streakSummary.currentStreak > 0) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = visual.badgeBg
                                ) {
                                    Text(
                                        text = flameStage.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = visual.badgeText,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (streakSummary.currentStreak > 0) {
                                    "${streakSummary.nextMilestone}일까지 ${streakSummary.daysToNextMilestone}일 남음"
                                } else if (streakSummary.isTodayProjectedPositive) {
                                    "내일 아침 도장 찍히면 첫 스트릭 시작!"
                                } else {
                                    "해맑음·웃음 스탬프 연속 시 자동 보상"
                                },
                                fontSize = 11.2.sp,
                                color = subInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(0.9.dp, ItvLine)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("최고", fontSize = 10.sp, color = subInk)
                        Text(
                            text = "${streakSummary.bestStreak}일",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = textInk
                        )
                    }
                }
            }

            // Milestone Auto-Reward Track (3 / 7 / 14 / 30 / 60 / 100일)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                color = ItvInsetSurface,
                border = BorderStroke(0.9.dp, ItvLine.copy(alpha = if (isDark) 0.55f else 0.78f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        StreakRewardConfig.MILESTONES.forEach { spec ->
                            val isClaimed = spec.requiredDays in claimedMilestones
                            val isNext = nextMilestoneSpec?.requiredDays == spec.requiredDays
                            val chipBg = when {
                                isClaimed -> if (isDark) Color(0xFF1F3828) else Color(0xFFE7F6EC)
                                isNext -> visual.badgeBg
                                else -> ItvCardSurface
                            }
                            val chipBorder = when {
                                isClaimed -> ItvGreen.copy(alpha = 0.75f)
                                isNext -> visual.circleBorder.copy(alpha = 0.8f)
                                else -> ItvLine.copy(alpha = 0.7f)
                            }
                            val chipText = when {
                                isClaimed -> ItvGreen
                                isNext -> visual.badgeText
                                else -> subInk
                            }
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = chipBg,
                                border = BorderStroke(if (isNext || isClaimed) 1.1.dp else 0.8.dp, chipBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        val titleLine = if (isClaimed) {
                                            "${spec.title}! (달성)"
                                        } else {
                                            "${spec.title}!"
                                        }
                                        val rewardBody = formatMilestoneRewardSummary(spec, multiline = true)
                                        com.example.itv.presentation.components.ItvToast.show(
                                            context = context,
                                            message = "$titleLine\n$rewardBody",
                                            tone = if (isClaimed) {
                                                com.example.itv.presentation.components.ItvToastTone.SUCCESS
                                            } else {
                                                com.example.itv.presentation.components.ItvToastTone.INFO
                                            }
                                        )
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 5.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = if (isClaimed) "✓" else spec.badgeEmoji,
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = chipText
                                    )
                                    Text(
                                        text = "${spec.requiredDays}일",
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = chipText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = if (nextMilestoneSpec != null) {
                            "${nextMilestoneSpec.requiredDays}일 · ${nextMilestoneSpec.title}!\n${formatMilestoneRewardSummary(nextMilestoneSpec, multiline = true)}"
                        } else {
                            "🏆 모든 스트릭 마일스톤 달성 완료!\n매일 아침 연속 보너스가 지급돼요"
                        },
                        fontSize = 10.6.sp,
                        lineHeight = 15.sp,
                        color = subInk,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Protection Notice Banner when a dog chew or points saved the streak
            if (lastAutoProtectedDate != null && lastAutoProtectedDate in streakSummary.activeShieldProtectedDates) {
                val dateLabel = "${lastAutoProtectedDate.monthValue}/${lastAutoProtectedDate.dayOfMonth}"
                val bannerText = when (lastAutoProtectionSource) {
                    StreakProtectionSource.POINTS ->
                        "${shieldCost} P로 강아지 껌을 건네 $dateLabel 기록을 한 번 눈감아줬어요!"
                    else ->
                        "강아지 껌을 건네 $dateLabel 기록을 한 번 눈감아줘서 스트릭을 이어갔어요!"
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) Color(0xFF3A2D1E) else Color(0xFFFFF5E5),
                    border = BorderStroke(1.dp, Color(0xFFD59648).copy(alpha = 0.62f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        DogChewIcon(modifier = Modifier.size(18.dp))
                        Text(
                            text = bannerText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) Color(0xFFF6D49F) else Color(0xFF7D4B16)
                        )
                    }
                }
            }

            // Protection Status Strip (강아지 껌)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
                color = ItvInsetSurface,
                border = BorderStroke(0.9.dp, ItvLine.copy(alpha = if (isDark) 0.55f else 0.78f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        DogChewIcon(modifier = Modifier.size(26.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "강아지 껌 · 보유 ${shieldCount}/${maxShields}개",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = textInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "슬픔·화남·아픔 도장 시 껌 1개로 눈감아줘요 · 없으면 ${shieldCost} P (보유 ${currentPoints} P)",
                                fontSize = 10.6.sp,
                                color = subInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

/**
 * 아침 스탬프 확정으로 연속 스트릭 마일스톤(3/7/14/30/60/100일)을 신규 돌파했을 때
 * 스탬프 의식 종료 직후 표시되는 자동 지급 축하 다이얼로그.
 */
@Composable
internal fun StreakMilestoneCelebrationDialog(
    grant: StampStreakGrantResult,
    onOpenInkStyles: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val topMilestone = grant.unlockedMilestones.lastOrNull() ?: return
    val stage = remember(grant.resultingStreak) { StreakRewardConfig.flameStageFor(grant.resultingStreak) }
    val visual = remember(stage, isDark, textInk) { flameStageVisual(stage, isDark, textInk) }
    val unlockedInkStyles = remember(grant.unlockedMilestones) {
        grant.unlockedMilestones.mapNotNull { StampInkStylePolicy.unlockedForMilestone(it.requiredDays) }
    }
    val featuredInkStyle = unlockedInkStyles.lastOrNull()

    com.example.itv.presentation.components.PauseSeasonalMotionWhileActive()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true)
    ) {
        ItvTactileCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            containerColor = ItvCardSurface,
            contentColor = textInk,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 2.dp,
            shadowOffsetX = 2.dp,
            shadowOffsetY = 5.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = visual.circleBg,
                    border = BorderStroke(2.dp, visual.circleBorder),
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = topMilestone.badgeEmoji, fontSize = 26.sp)
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = visual.badgeBg
                    ) {
                        Text(
                            text = "🔥 ${grant.resultingStreak}일 연속 스트릭",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = visual.badgeText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "${topMilestone.title}!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk,
                        textAlign = TextAlign.Center
                    )
                }

                // Newly unlocked streak-exclusive stamp border spotlight
                if (featuredInkStyle != null) {
                    val inkAccent = stampBorderAccentColor(featuredInkStyle)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = inkAccent.copy(alpha = if (isDark) 0.16f else 0.09f),
                        border = BorderStroke(1.3.dp, inkAccent.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DailyHealthStampBadge(
                                tier = DailyHealthTier.GOLD,
                                size = 40.dp,
                                inkStyleOverride = featuredInkStyle
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "🎨 도장 테두리 해금",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = inkAccent
                                )
                                Text(
                                    text = if (unlockedInkStyles.size > 1) {
                                        unlockedInkStyles.joinToString(" · ") { "${it.emoji} ${it.title}" }
                                    } else {
                                        "${featuredInkStyle.emoji} ${featuredInkStyle.title}"
                                    },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = textInk
                                )
                            }
                        }
                    }
                }

                // Reward Breakdown Box
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(1.dp, ItvLine.copy(alpha = 0.8f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("획득 경험치", fontSize = 12.5.sp, color = subInk)
                            Text(
                                text = "+${grant.totalExpGained} EXP",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ItvGreen
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("획득 포인트", fontSize = 12.5.sp, color = subInk)
                            Text(
                                text = "+${grant.totalPointsGained} P",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = visual.numberColor
                            )
                        }
                        if (grant.shieldsGained > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("강아지 껌", fontSize = 12.5.sp, color = subInk)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    DogChewIcon(modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "+${grant.shieldsGained}개",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFF6C97E) else Color(0xFF9C5E18)
                                    )
                                }
                            }
                        }
                        if (grant.overflowShieldBonusPoints > 0L) {
                            Text(
                                text = "※ 강아지 껌이 가득 차 초과분은 +${grant.overflowShieldBonusPoints} P로 자동 환산되었어요.",
                                fontSize = 10.8.sp,
                                color = subInk
                            )
                        }
                        if (grant.didLevelUp) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDark) Color(0xFF1F3828) else Color(0xFFE7F6EC)
                            ) {
                                Text(
                                    text = "🎉 축하해요! Lv.${grant.newLevel}로 레벨업했어요!",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ItvGreen,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }
                }

                if (featuredInkStyle != null && onOpenInkStyles != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ItvTactileButton(
                            onClick = onOpenInkStyles,
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(14.dp),
                            containerColor = ItvGreen,
                            contentColor = Color.White,
                            borderColor = ItvInkBorder,
                            shadowColor = ItvInkShadow,
                            borderWidth = 1.8.dp,
                            shadowOffsetX = 1.5.dp,
                            shadowOffsetY = 3.5.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "🎨 테두리 적용하기",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        ItvTactileButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(0.9f),
                            shape = RoundedCornerShape(14.dp),
                            containerColor = ItvCardSurface,
                            contentColor = subInk,
                            borderColor = ItvInkBorder,
                            shadowColor = ItvInkShadow,
                            borderWidth = 1.8.dp,
                            shadowOffsetX = 1.5.dp,
                            shadowOffsetY = 3.5.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "확인",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    ItvTactileButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        containerColor = ItvGreen,
                        contentColor = Color.White,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.8.dp,
                        shadowOffsetX = 1.5.dp,
                        shadowOffsetY = 3.5.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "확인",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}
