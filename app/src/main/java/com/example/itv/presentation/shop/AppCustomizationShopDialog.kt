package com.example.itv.presentation.shop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.customization.AppCustomizationPolicy
import com.example.itv.domain.customization.BubbleDecorPattern
import com.example.itv.domain.customization.CalendarPaperTheme
import com.example.itv.domain.customization.CoachingBubbleStyle
import com.example.itv.domain.customization.CustomizationAccessPolicy
import com.example.itv.domain.customization.SeasonTrialStatus
import com.example.itv.domain.reward.CalendarStreakPolicy
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.reward.StampInkStylePolicy
import com.example.itv.infrastructure.customization.AppCustomizationStore
import com.example.itv.infrastructure.customization.CustomizationPurchaseResult
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.reward.StampInkStyleStore
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.infrastructure.subscription.SubscriptionEntitlementStore
import com.example.itv.infrastructure.theme.SeasonThemeMode
import com.example.itv.infrastructure.theme.UserThemeStore
import com.example.itv.presentation.components.DogChewIcon
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvDialogInsetSection
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvMint
import com.example.itv.presentation.components.ItvSeasonalBackground
import com.example.itv.presentation.components.ItvSeasonalForegroundOverlay
import com.example.itv.presentation.components.ItvSeasonalRoofTopAccent
import com.example.itv.presentation.components.ItvSeasonalTitleSignboard
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.LocalSeasonalAnimationController
import com.example.itv.presentation.components.PauseSeasonalMotionWhileActive
import com.example.itv.presentation.components.PuppyFaceMascot
import com.example.itv.presentation.components.SeasonalAnimationController
import com.example.itv.presentation.components.SeasonalClockDriver
import com.example.itv.presentation.components.calendarPaperBackdrop
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val PlusGoldAccent = Color(0xFFC58A1E)
private val PlusGoldBgLight = Color(0xFFFFF6DE)
private val PlusGoldBgDark = Color(0xFF3A2E14)
private val PlusPurpleAccent = Color(0xFF7B57C9)

private enum class ShopMode {
    SHOP,
    MY_DECOR
}

private enum class ShopTab(val index: Int, val emoji: String, val label: String) {
    BUBBLES(0, "💬", "말풍선"),
    CALENDAR(1, "📒", "캘린더"),
    SEASONS(2, "🌸", "계절 배경"),
    SUPPLIES(3, "🦴", "소모품·친구")
}

/**
 * 하단 '상점' 탭에서 전체 화면으로 렌더링되는 앱 꾸미기 상점 화면.
 */
@Composable
fun AppCustomizationShopScreen(
    initialTab: Int = 0,
    tabRequestVersion: Int = 0,
    modifier: Modifier = Modifier
) {
    AppCustomizationShopContent(
        initialTab = initialTab,
        tabRequestVersion = tabRequestVersion,
        showCloseButton = false,
        onClose = null,
        modifier = modifier
    )
}

/**
 * 테스트 화면 등에서 모달로 띄울 때 사용하는 앱 꾸미기 상점 다이얼로그.
 */
@Composable
fun AppCustomizationShopDialog(
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    PauseSeasonalMotionWhileActive()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .padding(horizontal = 12.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            ItvTactileCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f),
                shape = RoundedCornerShape(26.dp),
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 2.dp,
                shadowOffsetX = 2.dp,
                shadowOffsetY = 4.dp
            ) {
                AppCustomizationShopContent(
                    initialTab = initialTab,
                    tabRequestVersion = 0,
                    showCloseButton = true,
                    onClose = onDismiss,
                    modifier = Modifier.fillMaxSize()
                )
            }
            com.example.itv.presentation.components.ItvToastHost(
            bottomOffset = 88.dp,
            isDialogOverlay = true
        )
        }
    }
}

@Composable
private fun AppCustomizationShopContent(
    initialTab: Int,
    tabRequestVersion: Int,
    showCloseButton: Boolean,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current

    LaunchedEffect(Unit) {
        AppCustomizationStore.initialize(context)
        SubscriptionEntitlementStore.initialize(context)
        UserThemeStore.initialize(context)
        UserRewardStore.getReward(context)
        CalendarRewardStore.getSnapshot(context)
    }

    val customSnap by AppCustomizationStore.snapshot.collectAsState()
    val isPlusActive = SubscriptionEntitlementStore.rememberIsPlusActive()
    val effectiveBubble = AppCustomizationStore.rememberEffectiveBubbleStyle()
    val effectiveCalendar = AppCustomizationStore.rememberEffectiveCalendarTheme()
    val effectiveSeason = AppCustomizationStore.rememberEffectiveSeasonMode()
    val rewardState by UserRewardStore.rewardState.collectAsState()
    val userReward = rewardState ?: remember(context) { UserRewardStore.getReward(context) }
    val calendarState by CalendarRewardStore.state.collectAsState()
    val calendarSnap = calendarState ?: remember(context) { CalendarRewardStore.getSnapshot(context) }
    val stampInkFlowState by StampInkStyleStore.state.collectAsState()
    val stampInkState = stampInkFlowState ?: remember(context, calendarSnap.bestStreak) {
        StampInkStyleStore.getState(context, highestStreak = calendarSnap.bestStreak)
    }

    val trialStatus = remember(customSnap.seasonTrialSeason, customSnap.seasonTrialStartedAtMs) {
        AppCustomizationPolicy.evaluateSeasonTrial(
            trialSeason = customSnap.seasonTrialSeason,
            startedAtMs = customSnap.seasonTrialStartedAtMs
        )
    }

    val usableBubbles = remember(customSnap.ownedItemIds, isPlusActive) {
        CoachingBubbleStyle.entries.filter {
            AppCustomizationPolicy.isBubbleStyleUsable(it, customSnap.ownedItemIds, isPlusActive)
        }
    }
    val usableCalendars = remember(customSnap.ownedItemIds, isPlusActive) {
        CalendarPaperTheme.entries.filter {
            AppCustomizationPolicy.isCalendarThemeUsable(it, customSnap.ownedItemIds, isPlusActive)
        }
    }
    val usableSeasons = remember(customSnap.ownedItemIds, isPlusActive, trialStatus) {
        val ordered = listOf(
            SeasonThemeMode.AUTO,
            SeasonThemeMode.SPRING,
            SeasonThemeMode.SUMMER,
            SeasonThemeMode.AUTUMN,
            SeasonThemeMode.WINTER,
            SeasonThemeMode.OFF
        )
        ordered.filter {
            AppCustomizationPolicy.isSeasonUsable(it, customSnap.ownedItemIds, isPlusActive, trialStatus)
        }
    }
    val usableStampStyles = remember(calendarSnap.bestStreak, stampInkState.unlockedStyleIds) {
        StampInkStylePolicy.unlockedStyles(
            highestStreak = calendarSnap.bestStreak,
            persistedUnlockedIds = stampInkState.unlockedStyleIds
        )
    }
    val usableDecorTotalCount =
        usableBubbles.size + usableCalendars.size + usableSeasons.size + usableStampStyles.size

    var shopMode by remember { mutableStateOf(ShopMode.SHOP) }
    var selectedTabIndex by remember {
        mutableIntStateOf(initialTab.coerceIn(0, ShopTab.entries.lastIndex))
    }
    LaunchedEffect(initialTab, tabRequestVersion) {
        if (tabRequestVersion > 0) {
            shopMode = ShopMode.SHOP
        }
        selectedTabIndex = initialTab.coerceIn(0, ShopTab.entries.lastIndex)
    }
    var previewBubble by remember(effectiveBubble) { mutableStateOf(effectiveBubble) }
    var previewCalendar by remember(effectiveCalendar) { mutableStateOf(effectiveCalendar) }
    var previewSeason by remember(effectiveSeason) { mutableStateOf(effectiveSeason) }
    var showPlusInfoDialog by remember { mutableStateOf(false) }

    val plusBg = if (isDark) PlusGoldBgDark else PlusGoldBgLight
    val plusText = if (isDark) Color(0xFFFFD878) else Color(0xFF8C5A08)

    Column(modifier = modifier.fillMaxSize()) {
                    // 1. 슬림 상단 헤더: 타이틀 + 보유 포인트·Plus 칩 통합 + 모드 전환 + 카테고리
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ItvCardSurface.copy(alpha = if (showCloseButton) 1f else 0.96f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (shopMode == ShopMode.SHOP) "🛍️ 꾸미기 상점" else "🎨 내 꾸미기",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // 보유 포인트 칩 (상점·내 꾸미기 모두 상시 확인)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = ItvMint,
                                    border = BorderStroke(1.2.dp, ItvLine)
                                ) {
                                    Text(
                                        text = "🪙 ${userReward.currentPoints} P",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = ItvGreen,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }

                                // ITV Plus 상태/혜택 칩
                                Surface(
                                    onClick = { showPlusInfoDialog = true },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isPlusActive) plusBg else ItvInsetSurface,
                                    border = BorderStroke(
                                        1.2.dp,
                                        if (isPlusActive) PlusGoldAccent else ItvLine
                                    )
                                ) {
                                    Text(
                                        text = if (isPlusActive) {
                                            "✦ Plus +${AppCustomizationPolicy.PLUS_POINT_BONUS_PERCENT}%"
                                        } else {
                                            "✦ Plus"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isPlusActive) plusText else PlusPurpleAccent,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }

                                if (showCloseButton && onClose != null) {
                                    ItvTactileButton(
                                        onClick = onClose,
                                        shape = RoundedCornerShape(11.dp),
                                        containerColor = ItvInsetSurface,
                                        borderColor = ItvInkBorder,
                                        shadowColor = ItvInkShadow,
                                        borderWidth = 1.4.dp,
                                        shadowOffsetX = 1.dp,
                                        shadowOffsetY = 2.dp
                                    ) {
                                        Text(
                                            text = "닫기",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 상점 / 내 꾸미기 2모드 전환 토글
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(13.dp))
                                .background(ItvInsetSurface)
                                .border(1.2.dp, ItvLine, RoundedCornerShape(13.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val isShopSelected = shopMode == ShopMode.SHOP
                            val isDecorSelected = shopMode == ShopMode.MY_DECOR

                            Surface(
                                onClick = { shopMode = ShopMode.SHOP },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isShopSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                border = if (isShopSelected) BorderStroke(1.4.dp, ItvGreen) else null
                            ) {
                                Text(
                                    text = "🛍️ 상점",
                                    fontSize = 12.2.sp,
                                    fontWeight = if (isShopSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isShopSelected) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                )
                            }

                            Surface(
                                onClick = { shopMode = ShopMode.MY_DECOR },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isDecorSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                border = if (isDecorSelected) BorderStroke(1.4.dp, ItvGreen) else null
                            ) {
                                Text(
                                    text = "🎨 내 꾸미기 ($usableDecorTotalCount)",
                                    fontSize = 12.2.sp,
                                    fontWeight = if (isDecorSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isDecorSelected) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                )
                            }
                        }

                        if (shopMode == ShopMode.SHOP) {
                            // 4개 카테고리 탭
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ShopTab.entries.forEach { tab ->
                                    val selected = selectedTabIndex == tab.index
                                    Surface(
                                        onClick = { selectedTabIndex = tab.index },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(13.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else ItvInsetSurface,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) ItvGreen else ItvLine
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(1.5.dp)
                                        ) {
                                            Text(text = tab.emoji, fontSize = 14.5.sp)
                                            Text(
                                                text = tab.label,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = if (selected) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 1.3.dp, color = ItvInkBorder.copy(alpha = 0.25f))

                    // 2. 모드/탭별 콘텐츠
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        if (shopMode == ShopMode.MY_DECOR) {
                            MyDecorWardrobeContent(
                                usableBubbles = usableBubbles,
                                effectiveBubble = effectiveBubble,
                                usableCalendars = usableCalendars,
                                effectiveCalendar = effectiveCalendar,
                                usableSeasons = usableSeasons,
                                effectiveSeason = effectiveSeason,
                                usableStampStyles = usableStampStyles,
                                selectedStampStyle = stampInkState.selectedStyle,
                                ownedIds = customSnap.ownedItemIds,
                                isPlusActive = isPlusActive,
                                trialStatus = trialStatus,
                                onEquipBubble = { style ->
                                    if (AppCustomizationStore.equipBubbleStyle(context, style)) {
                                        com.example.itv.presentation.components.ItvToast.success(
                                            context,
                                            com.example.itv.presentation.components.ItvFeedbackCopy.bubbleEquipped(style.title)
                                        )
                                    }
                                },
                                onEquipCalendar = { theme ->
                                    if (AppCustomizationStore.equipCalendarTheme(context, theme)) {
                                        com.example.itv.presentation.components.ItvToast.success(
                                            context,
                                            com.example.itv.presentation.components.ItvFeedbackCopy.calendarThemeEquipped(theme.title)
                                        )
                                    }
                                },
                                onEquipSeason = { mode ->
                                    if (AppCustomizationStore.equipSeason(context, mode)) {
                                        com.example.itv.presentation.components.ItvToast.success(
                                            context,
                                            com.example.itv.presentation.components.ItvFeedbackCopy.seasonEquipped(mode)
                                        )
                                    }
                                },
                                onEquipStampStyle = { style ->
                                    if (StampInkStyleStore.selectStyle(context, style, calendarSnap.bestStreak)) {
                                        com.example.itv.presentation.components.ItvToast.success(
                                            context,
                                            com.example.itv.presentation.components.ItvFeedbackCopy.stampStyleEquipped(style.title)
                                        )
                                    }
                                },
                                onOpenShopCategory = { targetTab ->
                                    selectedTabIndex = targetTab.coerceIn(0, ShopTab.entries.lastIndex)
                                    shopMode = ShopMode.SHOP
                                }
                            )
                        } else when (selectedTabIndex) {
                            ShopTab.BUBBLES.index -> BubbleStylesTabContent(
                                previewStyle = previewBubble,
                                effectiveStyle = effectiveBubble,
                                ownedIds = customSnap.ownedItemIds,
                                isPlusActive = isPlusActive,
                                currentPoints = userReward.currentPoints,
                                onSelectPreview = { previewBubble = it },
                                onActionClick = { style ->
                                    val usable = AppCustomizationPolicy.isBubbleStyleUsable(
                                        style,
                                        customSnap.ownedItemIds,
                                        isPlusActive
                                    )
                                    when {
                                        usable -> {
                                            if (AppCustomizationStore.equipBubbleStyle(context, style)) {
                                                com.example.itv.presentation.components.ItvToast.success(
                                                    context,
                                                    com.example.itv.presentation.components.ItvFeedbackCopy.bubbleEquipped(style.title)
                                                )
                                            }
                                        }
                                        style.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY -> {
                                            showPlusInfoDialog = true
                                        }
                                        else -> {
                                            when (AppCustomizationStore.purchaseBubbleStyle(context, style)) {
                                                is CustomizationPurchaseResult.Purchased -> {
                                                    com.example.itv.presentation.components.ItvToast.success(
                                                        context,
                                                        com.example.itv.presentation.components.ItvFeedbackCopy.bubblePurchased(style.title)
                                                    )
                                                }
                                                CustomizationPurchaseResult.InsufficientPoints -> {
                                                    com.example.itv.presentation.components.ItvToast.warning(
                                                        context,
                                                        com.example.itv.presentation.components.ItvFeedbackCopy.insufficientPoints(style.pricePoints)
                                                    )
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }
                                }
                            )

                            ShopTab.CALENDAR.index -> CalendarThemesTabContent(
                                previewTheme = previewCalendar,
                                effectiveTheme = effectiveCalendar,
                                ownedIds = customSnap.ownedItemIds,
                                isPlusActive = isPlusActive,
                                currentPoints = userReward.currentPoints,
                                onSelectPreview = { previewCalendar = it },
                                onActionClick = { theme ->
                                    val usable = AppCustomizationPolicy.isCalendarThemeUsable(
                                        theme,
                                        customSnap.ownedItemIds,
                                        isPlusActive
                                    )
                                    when {
                                        usable -> {
                                            if (AppCustomizationStore.equipCalendarTheme(context, theme)) {
                                                com.example.itv.presentation.components.ItvToast.success(
                                                    context,
                                                    com.example.itv.presentation.components.ItvFeedbackCopy.calendarThemeEquipped(theme.title)
                                                )
                                            }
                                        }
                                        theme.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY -> {
                                            showPlusInfoDialog = true
                                        }
                                        else -> {
                                            when (AppCustomizationStore.purchaseCalendarTheme(context, theme)) {
                                                is CustomizationPurchaseResult.Purchased -> {
                                                    com.example.itv.presentation.components.ItvToast.success(
                                                        context,
                                                        com.example.itv.presentation.components.ItvFeedbackCopy.calendarThemePurchased(theme.title)
                                                    )
                                                }
                                                CustomizationPurchaseResult.InsufficientPoints -> {
                                                    com.example.itv.presentation.components.ItvToast.warning(
                                                        context,
                                                        com.example.itv.presentation.components.ItvFeedbackCopy.insufficientPoints(theme.pricePoints)
                                                    )
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }
                                }
                            )

                            ShopTab.SEASONS.index -> SeasonsTabContent(
                                previewSeason = previewSeason,
                                effectiveSeason = effectiveSeason,
                                ownedIds = customSnap.ownedItemIds,
                                isPlusActive = isPlusActive,
                                trialStatus = trialStatus,
                                currentPoints = userReward.currentPoints,
                                onSelectPreview = { previewSeason = it },
                                onEquipSeason = { mode ->
                                    if (AppCustomizationStore.equipSeason(context, mode)) {
                                        com.example.itv.presentation.components.ItvToast.success(
                                            context,
                                            com.example.itv.presentation.components.ItvFeedbackCopy.seasonEquipped(mode)
                                        )
                                    }
                                },
                                onPurchaseSeason = { mode ->
                                    when (val res = AppCustomizationStore.purchaseSeason(context, mode)) {
                                        is CustomizationPurchaseResult.Purchased -> {
                                            val msg = com.example.itv.presentation.components.ItvFeedbackCopy.seasonPurchased(
                                                mode = mode,
                                                unlockedAutoSeasonBonus = res.unlockedAutoSeasonBonus
                                            )
                                            com.example.itv.presentation.components.ItvToast.success(
                                                context,
                                                msg,
                                                isLong = true
                                            )
                                        }
                                        CustomizationPurchaseResult.InsufficientPoints -> {
                                            com.example.itv.presentation.components.ItvToast.warning(
                                                context,
                                                com.example.itv.presentation.components.ItvFeedbackCopy.insufficientPoints(
                                                    AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS
                                                )
                                            )
                                        }
                                        else -> Unit
                                    }
                                },
                                onOpenPlusInfo = { showPlusInfoDialog = true }
                            )

                            else -> SuppliesAndCompanionsTabContent(
                                currentPoints = userReward.currentPoints,
                                userLevel = userReward.currentLevel,
                                dogChewCount = calendarSnap.streakShieldCount,
                                isPlusActive = isPlusActive,
                                onBuyDogChew = {
                                    when (CalendarRewardStore.purchaseDogChew(context)) {
                                        CalendarRewardStore.DogChewPurchaseResult.PURCHASED -> {
                                            com.example.itv.presentation.components.ItvToast.success(
                                                context,
                                                com.example.itv.presentation.components.ItvFeedbackCopy.dogChewPurchased()
                                            )
                                        }
                                        CalendarRewardStore.DogChewPurchaseResult.ALREADY_AT_MAX -> {
                                            com.example.itv.presentation.components.ItvToast.warning(
                                                context,
                                                com.example.itv.presentation.components.ItvFeedbackCopy.dogChewAlreadyFull()
                                            )
                                        }
                                        CalendarRewardStore.DogChewPurchaseResult.INSUFFICIENT_POINTS -> {
                                            com.example.itv.presentation.components.ItvToast.warning(
                                                context,
                                                com.example.itv.presentation.components.ItvFeedbackCopy.insufficientPoints(
                                                    CalendarStreakPolicy.SHIELD_COST_POINTS
                                                )
                                            )
                                        }
                                    }
                                },
                                onOpenPlusInfo = { showPlusInfoDialog = true }
                            )
                        }
                    }
    }

    if (showPlusInfoDialog) {
        ItvPlusBenefitsDialog(
            isPlusActive = isPlusActive,
            onDismiss = { showPlusInfoDialog = false }
        )
    }
}

@Composable
private fun BubbleStylesTabContent(
    previewStyle: CoachingBubbleStyle,
    effectiveStyle: CoachingBubbleStyle,
    ownedIds: Set<String>,
    isPlusActive: Boolean,
    currentPoints: Long,
    onSelectPreview: (CoachingBubbleStyle) -> Unit,
    onActionClick: (CoachingBubbleStyle) -> Unit
) {
    val previewUsable = AppCustomizationPolicy.isBubbleStyleUsable(previewStyle, ownedIds, isPlusActive)
    val previewEquipped = previewStyle == effectiveStyle
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var scrollJob by remember { mutableStateOf<Job?>(null) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 라이브 말풍선 미리보기 무대
        item(key = "bubble_preview_stage") {
            ItvTactileCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${previewStyle.emoji} ${previewStyle.title}",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        AccessBadgeChip(
                            policy = previewStyle.accessPolicy,
                            pricePoints = previewStyle.pricePoints,
                            isOwned = AppCustomizationPolicy.isBubbleStyleOwned(previewStyle, ownedIds),
                            isPlusActive = isPlusActive,
                            isEquipped = previewEquipped
                        )
                    }

                    // 실제 오버레이와 1:1 매칭되는 말풍선 + 강아지 미리보기
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ItvInsetSurface)
                            .border(1.dp, ItvLine, RoundedCornerShape(16.dp))
                            .padding(vertical = 12.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            CoachingBubblePreviewCanvas(
                                style = previewStyle,
                                headline = "잠깐! 1분만 눈을 쉬어갈까요? 🐾",
                                subline = "지금 쉬면 포인트도 쑥쑥 올라요"
                            )
                            PuppyFaceMascot(modifier = Modifier.size(48.dp))
                        }
                    }

                    Text(
                        text = previewStyle.description,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    ShopPrimaryActionButton(
                        label = when {
                            previewEquipped -> "현재 코칭 말풍선으로 사용 중 ✓"
                            previewUsable -> "이 말풍선 적용하기"
                            previewStyle.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY -> "✦ ITV Plus 전용 혜택 보기"
                            else -> "🪙 ${previewStyle.pricePoints} P로 영구 해금하기"
                        },
                        enabled = !previewEquipped,
                        isPlusCta = !previewUsable && previewStyle.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY,
                        canAfford = previewUsable || previewStyle.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY || currentPoints >= previewStyle.pricePoints,
                        onClick = { onActionClick(previewStyle) }
                    )
                }
            }
        }

        item(key = "bubble_list_header") {
            Text(
                text = "말풍선 스타일 선택 (${CoachingBubbleStyle.entries.size}종)",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }

        items(CoachingBubbleStyle.entries, key = { it.id }) { style ->
            val isSelected = style == previewStyle
            val isEquipped = style == effectiveStyle
            val isOwned = AppCustomizationPolicy.isBubbleStyleOwned(style, ownedIds)
            Surface(
                onClick = {
                    onSelectPreview(style)
                    scrollJob?.cancel()
                    scrollJob = coroutineScope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else ItvCardSurface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.2.dp,
                    color = if (isSelected) ItvGreen else ItvLine
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 미니 말풍선 스와치
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(style.fillColorArgb), Color(style.fillSecondaryColorArgb))
                                )
                            )
                            .border(2.dp, Color(style.strokeColorArgb), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = style.emoji, fontSize = 18.sp)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = style.title,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = style.description,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    AccessBadgeChip(
                        policy = style.accessPolicy,
                        pricePoints = style.pricePoints,
                        isOwned = isOwned,
                        isPlusActive = isPlusActive,
                        isEquipped = isEquipped
                    )
                }
            }
        }
    }
}

@Composable
internal fun CoachingBubblePreviewCanvas(
    style: CoachingBubbleStyle,
    headline: String,
    subline: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .padding(bottom = 2.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Canvas(
            modifier = Modifier
                .matchParentSize()
        ) {
            val density = this.density
            val tailSpace = 14f * density
            val strokeW = when (style.decorPattern) {
                BubbleDecorPattern.GOLD_LETTER_SEAL -> 2.7f * density
                else -> 2.4f * density
            }
            val half = strokeW / 2f
            val bodyLeft = half + 1f
            val bodyTop = half + 1f
            val bodyRight = size.width - half - 1f
            val bodyBottom = (size.height - tailSpace - half - 1f).coerceAtLeast(bodyTop + 20f)
            val cornerR = when (style.decorPattern) {
                BubbleDecorPattern.POSTIT_TAPE -> 13f * density
                BubbleDecorPattern.DOUBLE_CLOUD -> 24f * density
                else -> 20f * density
            }
            val bodySize = Size(bodyRight - bodyLeft, bodyBottom - bodyTop)
            val bodyTopLeft = Offset(bodyLeft, bodyTop)
            val bodyCenterX = (bodyLeft + bodyRight) / 2f
            val bodyCenterY = (bodyTop + bodyBottom) / 2f
            val fillBrush = Brush.verticalGradient(
                colors = listOf(Color(style.fillColorArgb), Color(style.fillSecondaryColorArgb)),
                startY = bodyTop,
                endY = bodyBottom
            )

            drawRoundRect(
                brush = fillBrush,
                topLeft = bodyTopLeft,
                size = bodySize,
                cornerRadius = CornerRadius(cornerR, cornerR)
            )

            val clip = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = bodyLeft,
                        top = bodyTop,
                        right = bodyRight,
                        bottom = bodyBottom,
                        cornerRadius = CornerRadius(cornerR, cornerR)
                    )
                )
            }
            clipPath(clip) {
                val accent = Color(style.accentColorArgb)
                val strokeColor = Color(style.strokeColorArgb)
                when (style.decorPattern) {
                    BubbleDecorPattern.NONE -> Unit

                    BubbleDecorPattern.POSTIT_TAPE -> {
                        // 1. 상단 반투명 마스킹 테이프
                        val tapeW = (bodySize.width * 0.30f).coerceIn(38f * density, 68f * density)
                        drawRoundRect(
                            color = accent.copy(alpha = 0.51f),
                            topLeft = Offset(bodyCenterX - tapeW / 2f, bodyTop),
                            size = Size(tapeW, 9.5f * density),
                            cornerRadius = CornerRadius(3f * density, 3f * density)
                        )
                        // 2. 메모지 가로 줄무늬
                        var y = bodyTop + 19f * density
                        while (y < bodyBottom - 7f * density) {
                            drawLine(
                                color = strokeColor.copy(alpha = 0.16f),
                                start = Offset(bodyLeft + 12f * density, y),
                                end = Offset(bodyRight - 12f * density, y),
                                strokeWidth = 1f * density
                            )
                            y += 17f * density
                        }
                        // 3. 우하단 귀퉁이 접힌 포스트잇 삼각형
                        val fold = 15f * density
                        val foldPath = Path().apply {
                            moveTo(bodyRight - fold, bodyBottom)
                            lineTo(bodyRight, bodyBottom - fold)
                            lineTo(bodyRight - fold, bodyBottom - fold)
                            close()
                        }
                        drawPath(foldPath, color = accent.copy(alpha = 0.53f))
                        drawPath(foldPath, color = strokeColor.copy(alpha = 0.43f), style = Stroke(1.1f * density))
                    }

                    BubbleDecorPattern.MANUSCRIPT_GRID -> {
                        // 1. 원고지 모눈 격자
                        val step = 14f * density
                        var x = bodyLeft + step
                        while (x < bodyRight) {
                            drawLine(accent.copy(alpha = 0.17f), Offset(x, bodyTop), Offset(x, bodyBottom), 0.85f * density)
                            x += step
                        }
                        var y = bodyTop + step
                        while (y < bodyBottom) {
                            drawLine(accent.copy(alpha = 0.17f), Offset(bodyLeft, y), Offset(bodyRight, y), 0.85f * density)
                            y += step
                        }
                        // 2. 원고지 좌측 이중 가이드선
                        drawLine(
                            color = strokeColor.copy(alpha = 0.33f),
                            start = Offset(bodyLeft + 11f * density, bodyTop + 6f * density),
                            end = Offset(bodyLeft + 11f * density, bodyBottom - 6f * density),
                            strokeWidth = 1.2f * density
                        )
                        drawLine(
                            color = strokeColor.copy(alpha = 0.33f),
                            start = Offset(bodyLeft + 13.5f * density, bodyTop + 6f * density),
                            end = Offset(bodyLeft + 13.5f * density, bodyBottom - 6f * density),
                            strokeWidth = 0.8f * density
                        )
                        // 3. 우상단 미니 원고지 번호 프레임
                        drawRect(
                            color = strokeColor.copy(alpha = 0.33f),
                            topLeft = Offset(bodyRight - 22f * density, bodyTop + 6f * density),
                            size = Size(14f * density, 8f * density),
                            style = Stroke(1f * density)
                        )
                    }

                    BubbleDecorPattern.DOUBLE_CLOUD -> {
                        // 1. 좌상단 파스텔 무지개 아치
                        val rainbowColors = listOf(
                            Color(0xFFFFB5C5).copy(alpha = 0.45f),
                            Color(0xFFFFE599).copy(alpha = 0.47f),
                            Color(0xFFA8E6CF).copy(alpha = 0.47f)
                        )
                        rainbowColors.forEachIndexed { idx, col ->
                            val inset = idx * 3.2f * density
                            drawArc(
                                color = col,
                                startAngle = 200f,
                                sweepAngle = 110f,
                                useCenter = false,
                                topLeft = Offset(bodyLeft - 12f * density + inset, bodyTop + 4f * density + inset),
                                size = Size(56f * density - inset * 2f, 56f * density - inset * 2f),
                                style = Stroke(width = 2.6f * density, cap = StrokeCap.Round)
                            )
                        }

                        // 2. 하단 몽글몽글 구름 언덕 실루엣
                        val cloudColor = Color.White.copy(alpha = 0.84f)
                        val baseY = bodyBottom + 3f * density
                        drawCircle(cloudColor, 15f * density, Offset(bodyLeft + 14f * density, baseY - 6f * density))
                        drawCircle(cloudColor, 12f * density, Offset(bodyLeft + 32f * density, baseY - 4f * density))
                        drawCircle(cloudColor, 11f * density, Offset(bodyCenterX, baseY - 2f * density))
                        drawCircle(cloudColor, 12.5f * density, Offset(bodyRight - 34f * density, baseY - 4f * density))
                        drawCircle(cloudColor, 16f * density, Offset(bodyRight - 14f * density, baseY - 7f * density))

                        // 3. 우상단 떠다니는 미니 구름 + 햇살 반짝임 별
                        val miniCloud = Color.White.copy(alpha = 0.76f)
                        val cx = bodyRight - 22f * density
                        val cy = bodyTop + 13f * density
                        drawCircle(miniCloud, 5.2f * density, Offset(cx - 5f * density, cy + 1f * density))
                        drawCircle(miniCloud, 6.2f * density, Offset(cx, cy - 1.5f * density))
                        drawCircle(miniCloud, 4.8f * density, Offset(cx + 5.5f * density, cy + 1f * density))

                        drawBubbleFourPointStar(bodyRight - 38f * density, bodyTop + 12f * density, 3.2f * density, accent.copy(alpha = 0.51f))
                        drawBubbleFourPointStar(bodyLeft + 20f * density, bodyBottom - 18f * density, 2.8f * density, accent.copy(alpha = 0.51f))
                    }

                    BubbleDecorPattern.DASHED_POSTCARD -> {
                        // 1. 상단 & 하단 빈티지 에어메일 사선 스트라이프 밴드
                        val stripeH = 5.5f * density
                        val stripeW = 9f * density
                        val coral = Color(0xFFE07A68).copy(alpha = 0.57f)
                        val mint = accent.copy(alpha = 0.61f)
                        var sx = bodyLeft - stripeW
                        var idx = 0
                        while (sx < bodyRight + stripeW) {
                            val col = if (idx % 2 == 0) mint else coral
                            val topRibbon = Path().apply {
                                moveTo(sx, bodyTop)
                                lineTo(sx + stripeW * 0.65f, bodyTop)
                                lineTo(sx + stripeW * 0.35f, bodyTop + stripeH)
                                lineTo(sx - stripeW * 0.3f, bodyTop + stripeH)
                                close()
                            }
                            drawPath(topRibbon, color = col)
                            val botRibbon = Path().apply {
                                moveTo(sx, bodyBottom - stripeH)
                                lineTo(sx + stripeW * 0.65f, bodyBottom - stripeH)
                                lineTo(sx + stripeW * 0.35f, bodyBottom)
                                lineTo(sx - stripeW * 0.3f, bodyBottom)
                                close()
                            }
                            drawPath(botRibbon, color = col)
                            sx += stripeW
                            idx++
                        }

                        // 2. 우상단 미니 우표 프레임 + 물결 소인선
                        val stampLeft = bodyRight - 22f * density
                        val stampTop = bodyTop + 9f * density
                        val stampW = 14f * density
                        val stampH = 16f * density
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.72f),
                            topLeft = Offset(stampLeft, stampTop),
                            size = Size(stampW, stampH),
                            cornerRadius = CornerRadius(2f * density, 2f * density)
                        )
                        drawRoundRect(
                            color = strokeColor.copy(alpha = 0.51f),
                            topLeft = Offset(stampLeft, stampTop),
                            size = Size(stampW, stampH),
                            cornerRadius = CornerRadius(2f * density, 2f * density),
                            style = Stroke(
                                width = 1.1f * density,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.4f * density, 1.8f * density))
                            )
                        )

                        val stampCy = stampTop + stampH / 2f
                        drawCircle(
                            color = strokeColor.copy(alpha = 0.32f),
                            radius = 5.5f * density,
                            center = Offset(stampLeft - 7f * density, stampCy),
                            style = Stroke(0.95f * density)
                        )
                        for (waveIdx in -1..1) {
                            val wy = stampCy + waveIdx * 2.8f * density
                            drawLine(
                                color = strokeColor.copy(alpha = 0.32f),
                                start = Offset(stampLeft - 24f * density, wy),
                                end = Offset(stampLeft - 13f * density, wy),
                                strokeWidth = 0.95f * density
                            )
                        }

                        // 3. 좌하단 엽서 주소선
                        drawLine(
                            color = accent.copy(alpha = 0.35f),
                            start = Offset(bodyLeft + 12f * density, bodyBottom - 11f * density),
                            end = Offset(bodyLeft + 44f * density, bodyBottom - 11f * density),
                            strokeWidth = 0.95f * density
                        )
                    }

                    BubbleDecorPattern.NIGHT_STARS -> {
                        // 1. 은하수 대각선 성운 빛결
                        val milkyWay = Path().apply {
                            moveTo(bodyLeft - 8f * density, bodyBottom - 6f * density)
                            quadraticTo(bodyCenterX, bodyCenterY - 6f * density, bodyRight + 8f * density, bodyTop + 8f * density)
                        }
                        drawPath(
                            path = milkyWay,
                            color = Color(0xFF536BB0).copy(alpha = 0.24f),
                            style = Stroke(width = 14f * density, cap = StrokeCap.Round)
                        )

                        // 2. 좌상단 황금 초승달
                        val mx = bodyLeft + 18f * density
                        val my = bodyTop + 16f * density
                        val mr = 6.2f * density
                        val moonFull = Path().apply { addOval(Rect(mx - mr, my - mr, mx + mr, my + mr)) }
                        val moonCut = Path().apply {
                            val cx = mx + mr * 0.45f
                            val cy = my - mr * 0.2f
                            val cr = mr * 0.86f
                            addOval(Rect(cx - cr, cy - cr, cx + cr, cy + cr))
                        }
                        val crescent = Path.combine(PathOperation.Difference, moonFull, moonCut)
                        drawPath(crescent, color = accent.copy(alpha = 0.85f))

                        // 3. 우상단 별자리 선 + 4각 반짝임 별들
                        val s1 = Offset(bodyRight - 34f * density, bodyTop + 12f * density)
                        val s2 = Offset(bodyRight - 22f * density, bodyTop + 20f * density)
                        val s3 = Offset(bodyRight - 13f * density, bodyTop + 13f * density)
                        drawLine(accent.copy(alpha = 0.43f), s1, s2, 0.85f * density)
                        drawLine(accent.copy(alpha = 0.43f), s2, s3, 0.85f * density)

                        val starCol = accent.copy(alpha = 0.86f)
                        drawBubbleFourPointStar(s1.x, s1.y, 3.2f * density, starCol)
                        drawBubbleFourPointStar(s2.x, s2.y, 4.4f * density, starCol)
                        drawBubbleFourPointStar(s3.x, s3.y, 3.0f * density, starCol)
                        drawBubbleFourPointStar(bodyLeft + 26f * density, bodyBottom - 13f * density, 3.4f * density, starCol)
                        drawCircle(accent.copy(alpha = 0.55f), 2.0f * density, Offset(bodyRight - 28f * density, bodyBottom - 12f * density))
                        drawCircle(accent.copy(alpha = 0.55f), 1.5f * density, Offset(bodyLeft + 38f * density, bodyTop + 11f * density))
                    }

                    BubbleDecorPattern.GOLD_LETTER_SEAL -> {
                        // 1. 실크 양피지 대각선 금빛 쉬머 광택
                        val shimmerPath = Path().apply {
                            moveTo(bodyLeft + bodySize.width * 0.14f, bodyTop)
                            lineTo(bodyLeft + bodySize.width * 0.34f, bodyTop)
                            lineTo(bodyLeft + bodySize.width * 0.16f, bodyBottom)
                            lineTo(bodyLeft - bodySize.width * 0.04f, bodyBottom)
                            close()
                        }
                        drawPath(shimmerPath, color = Color.White.copy(alpha = 0.49f))

                        // 2. 안쪽 이중 금박 프레임
                        val inset = 5.2f * density
                        drawRoundRect(
                            color = accent.copy(alpha = 0.74f),
                            topLeft = Offset(bodyLeft + inset, bodyTop + inset),
                            size = Size(bodySize.width - inset * 2f, bodySize.height - inset * 2f),
                            cornerRadius = CornerRadius((cornerR - inset).coerceAtLeast(8f), (cornerR - inset).coerceAtLeast(8f)),
                            style = Stroke(width = 1.2f * density)
                        )

                        // 3. 네 귀퉁이 클래식 금박 필리그리 코너 장식
                        val cInset = 8.5f * density
                        val arm = 10f * density
                        val cornerCol = strokeColor.copy(alpha = 0.72f)
                        val cStroke = 1.5f * density
                        // 좌상
                        drawLine(cornerCol, Offset(bodyLeft + cInset, bodyTop + cInset), Offset(bodyLeft + cInset + arm, bodyTop + cInset), cStroke)
                        drawLine(cornerCol, Offset(bodyLeft + cInset, bodyTop + cInset), Offset(bodyLeft + cInset, bodyTop + cInset + arm), cStroke)
                        // 우상
                        drawLine(cornerCol, Offset(bodyRight - cInset, bodyTop + cInset), Offset(bodyRight - cInset - arm, bodyTop + cInset), cStroke)
                        drawLine(cornerCol, Offset(bodyRight - cInset, bodyTop + cInset), Offset(bodyRight - cInset, bodyTop + cInset + arm), cStroke)
                        // 좌하
                        drawLine(cornerCol, Offset(bodyLeft + cInset, bodyBottom - cInset), Offset(bodyLeft + cInset + arm, bodyBottom - cInset), cStroke)
                        drawLine(cornerCol, Offset(bodyLeft + cInset, bodyBottom - cInset), Offset(bodyLeft + cInset, bodyBottom - cInset - arm), cStroke)
                        // 우하
                        drawLine(cornerCol, Offset(bodyRight - cInset, bodyBottom - cInset), Offset(bodyRight - cInset - arm, bodyBottom - cInset), cStroke)
                        drawLine(cornerCol, Offset(bodyRight - cInset, bodyBottom - cInset), Offset(bodyRight - cInset, bodyBottom - cInset - arm), cStroke)

                        // 4. 상단 중앙 금박 크라운/다이아 장식 + 좌우 반짝임 별
                        val crownCol = strokeColor.copy(alpha = 0.88f)
                        drawBubbleFourPointStar(bodyCenterX, bodyTop + inset, 4.6f * density, crownCol)
                        drawBubbleFourPointStar(bodyCenterX - 14f * density, bodyTop + inset + 2f * density, 2.5f * density, crownCol)
                        drawBubbleFourPointStar(bodyCenterX + 14f * density, bodyTop + inset + 2f * density, 2.5f * density, crownCol)

                        // 5. 우하단 미니 왁스 실링 엠블럼
                        val sealCenter = Offset(bodyRight - 15f * density, bodyBottom - 14f * density)
                        drawCircle(Color(0xFFB83A3A).copy(alpha = 0.72f), 5.5f * density, sealCenter)
                        drawCircle(Color(0xFFFFE59E).copy(alpha = 0.82f), 3.6f * density, sealCenter, style = Stroke(1f * density))
                    }
                }
            }

            drawRoundRect(
                color = Color(style.strokeColorArgb),
                topLeft = bodyTopLeft,
                size = bodySize,
                cornerRadius = CornerRadius(cornerR, cornerR),
                style = Stroke(width = strokeW)
            )

            // 꼬리 원 2개 (강아지를 향해 중앙 아래)
            val tailX = size.width * 0.5f
            val bigR = 5.2f * density
            val smallR = 3.0f * density
            val tailFill = Color(style.fillSecondaryColorArgb)
            val tailStroke = Color(style.strokeColorArgb)
            drawCircle(tailFill, bigR, Offset(tailX, bodyBottom + 4.5f * density))
            drawCircle(tailStroke, bigR, Offset(tailX, bodyBottom + 4.5f * density), style = Stroke(strokeW))
            drawCircle(tailFill, smallR, Offset(tailX, size.height - 3.5f * density))
            drawCircle(tailStroke, smallR, Offset(tailX, size.height - 3.5f * density), style = Stroke(strokeW))
        }

        Column(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = headline,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(style.textColorArgb),
                textAlign = TextAlign.Center
            )
            Text(
                text = subline,
                fontSize = 11.sp,
                color = Color(style.subTextColorArgb),
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun DrawScope.drawBubbleFourPointStar(cx: Float, cy: Float, r: Float, color: Color) {
    val inner = r * 0.34f
    val path = Path().apply {
        moveTo(cx, cy - r)
        lineTo(cx + inner, cy - inner)
        lineTo(cx + r, cy)
        lineTo(cx + inner, cy + inner)
        lineTo(cx, cy + r)
        lineTo(cx - inner, cy + inner)
        lineTo(cx - r, cy)
        lineTo(cx - inner, cy - inner)
        close()
    }
    drawPath(path, color = color)
}

@Composable
private fun CalendarThemesTabContent(
    previewTheme: CalendarPaperTheme,
    effectiveTheme: CalendarPaperTheme,
    ownedIds: Set<String>,
    isPlusActive: Boolean,
    currentPoints: Long,
    onSelectPreview: (CalendarPaperTheme) -> Unit,
    onActionClick: (CalendarPaperTheme) -> Unit
) {
    val isDark = LocalDarkTheme.current
    val previewUsable = AppCustomizationPolicy.isCalendarThemeUsable(previewTheme, ownedIds, isPlusActive)
    val previewEquipped = previewTheme == effectiveTheme
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var scrollJob by remember { mutableStateOf<Job?>(null) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "calendar_preview_stage") {
            val bgColor = Color(if (isDark) previewTheme.darkBackgroundArgb else previewTheme.lightBackgroundArgb)
            val cardColor = Color(if (isDark) previewTheme.darkCardArgb else previewTheme.lightCardArgb)
            val primaryColor = Color(if (isDark) previewTheme.darkPrimaryArgb else previewTheme.lightPrimaryArgb)
            val mintColor = Color(if (isDark) previewTheme.darkMintArgb else previewTheme.lightMintArgb)
            val lineColor = Color(if (isDark) previewTheme.darkLineArgb else previewTheme.lightLineArgb)
            val containerColor = Color(if (isDark) previewTheme.darkPrimaryContainerArgb else previewTheme.lightPrimaryContainerArgb)
            val onContainerColor = Color(if (isDark) previewTheme.darkOnPrimaryContainerArgb else previewTheme.lightOnPrimaryContainerArgb)

            ItvTactileCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${previewTheme.emoji} ${previewTheme.title}",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        AccessBadgeChip(
                            policy = previewTheme.accessPolicy,
                            pricePoints = previewTheme.pricePoints,
                            isOwned = AppCustomizationPolicy.isCalendarThemeOwned(previewTheme, ownedIds),
                            isPlusActive = isPlusActive,
                            isEquipped = previewEquipped
                        )
                    }

                    // 미니 캘린더 카드 라이브 프리뷰 (실제 캘린더 일러스트 배경지 1:1 반영)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(bgColor)
                            .border(1.2.dp, lineColor, RoundedCornerShape(16.dp))
                            .padding(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardColor)
                                .calendarPaperBackdrop(
                                    theme = previewTheme,
                                    isDark = isDark,
                                    isCompactPreview = true
                                )
                                .border(1.5.dp, lineColor, RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "건강 사용 캘린더",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = primaryColor
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(containerColor.copy(alpha = 0.88f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isDark) "다크 미리보기" else "라이트 미리보기",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = onContainerColor
                                    )
                                }
                            }
                            // 2주 분량 미니 캘린더 그리드 (배경 일러스트가 은은하게 비치는 반투명 셀)
                            val previewWeeks = listOf(
                                listOf("월" to true, "화" to true, "수" to true, "목" to true, "금" to true, "토" to false, "일" to false),
                                listOf("8" to true, "9" to true, "10" to true, "11" to false, "12" to false, "13" to false, "14" to false)
                            )
                            previewWeeks.forEachIndexed { rowIdx, week ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    week.forEach { (label, stamped) ->
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (stamped) containerColor.copy(alpha = 0.66f)
                                                    else mintColor.copy(alpha = 0.42f)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (stamped) primaryColor.copy(alpha = 0.78f) else lineColor.copy(alpha = 0.6f),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .padding(vertical = if (rowIdx == 0) 5.dp else 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (stamped) onContainerColor else primaryColor.copy(alpha = 0.75f)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (stamped) primaryColor.copy(alpha = 0.9f)
                                                        else lineColor.copy(alpha = 0.45f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = previewTheme.description,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    ShopPrimaryActionButton(
                        label = when {
                            previewEquipped -> "현재 앱 캘린더 테마로 적용 중 ✓"
                            previewUsable -> "이 테마 바로 적용하기"
                            previewTheme.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY -> "✦ ITV Plus 전용 혜택 보기"
                            else -> "🪙 ${previewTheme.pricePoints} P로 영구 해금하기"
                        },
                        enabled = !previewEquipped,
                        isPlusCta = !previewUsable && previewTheme.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY,
                        canAfford = previewUsable || previewTheme.accessPolicy == CustomizationAccessPolicy.PLUS_ONLY || currentPoints >= previewTheme.pricePoints,
                        onClick = { onActionClick(previewTheme) }
                    )
                }
            }
        }

        item(key = "calendar_list_header") {
            Text(
                text = "앱 캘린더 테마 (${CalendarPaperTheme.entries.size}종 · 라이트/다크 모두 지원)",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }

        items(CalendarPaperTheme.entries, key = { it.id }) { theme ->
            val isSelected = theme == previewTheme
            val isEquipped = theme == effectiveTheme
            val isOwned = AppCustomizationPolicy.isCalendarThemeOwned(theme, ownedIds)
            val pColor = Color(if (isDark) theme.darkPrimaryArgb else theme.lightPrimaryArgb)
            val bColor = Color(if (isDark) theme.darkBackgroundArgb else theme.lightBackgroundArgb)
            val cColor = Color(if (isDark) theme.darkCardArgb else theme.lightCardArgb)

            Surface(
                onClick = {
                    onSelectPreview(theme)
                    scrollJob?.cancel()
                    scrollJob = coroutineScope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else ItvCardSurface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.2.dp,
                    color = if (isSelected) ItvGreen else ItvLine
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 일러스트 배경지 미니 썸네일 스와치
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cColor)
                            .calendarPaperBackdrop(
                                theme = theme,
                                isDark = isDark,
                                isCompactPreview = true
                            )
                            .border(1.6.dp, pColor, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(bColor.copy(alpha = 0.78f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = theme.emoji, fontSize = 12.sp)
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${theme.emoji} ${theme.title}",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = theme.description,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    AccessBadgeChip(
                        policy = theme.accessPolicy,
                        pricePoints = theme.pricePoints,
                        isOwned = isOwned,
                        isPlusActive = isPlusActive,
                        isEquipped = isEquipped
                    )
                }
            }
        }
    }
}

private const val SEASON_PREVIEW_DURATION_MS = 3_000

@Composable
private fun SeasonsTabContent(
    previewSeason: SeasonThemeMode,
    effectiveSeason: SeasonThemeMode,
    ownedIds: Set<String>,
    isPlusActive: Boolean,
    trialStatus: SeasonTrialStatus,
    currentPoints: Long,
    onSelectPreview: (SeasonThemeMode) -> Unit,
    onEquipSeason: (SeasonThemeMode) -> Unit,
    onPurchaseSeason: (SeasonThemeMode) -> Unit,
    onOpenPlusInfo: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val ownedCount = AppCustomizationPolicy.ownedSeasonCount(ownedIds)
    val allFourOwned = AppCustomizationPolicy.hasAllFourSeasonsOwned(ownedIds)
    val seasonItems = remember {
        listOf(
            SeasonThemeMode.OFF,
            SeasonThemeMode.SPRING,
            SeasonThemeMode.SUMMER,
            SeasonThemeMode.AUTUMN,
            SeasonThemeMode.WINTER,
            SeasonThemeMode.AUTO
        )
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var scrollJob by remember { mutableStateOf<Job?>(null) }

    // 미보유 계절을 처음 눌렀을 때만 3초 라이브 미리보기를 재생하고 종료 시 잠금 상태로 복귀
    val previewedOnceMap = remember { mutableStateMapOf<SeasonThemeMode, Boolean>() }
    var previewTriggerToken by remember { mutableIntStateOf(0) }
    var activePreviewSeason by remember { mutableStateOf<SeasonThemeMode?>(null) }
    var isThreeSecPreviewActive by remember { mutableStateOf(false) }
    val previewCountdown = remember { Animatable(0f) }

    val previewEquipped = previewSeason == effectiveSeason
    val previewOwned = AppCustomizationPolicy.isSeasonPermanentlyOwned(previewSeason, ownedIds)
    val previewUsable = AppCustomizationPolicy.isSeasonUsable(previewSeason, ownedIds, isPlusActive, trialStatus)
    val previewTrialActive = !previewOwned && !isPlusActive && trialStatus.isActive && trialStatus.trialSeason == previewSeason
    val previewAutoResolved = remember(previewSeason) { UserThemeStore.resolveActiveSeason(previewSeason) }
    val hasPreviewStageMotion = previewAutoResolved != SeasonThemeMode.OFF

    // 3초 미리보기 타이머 (Vsync 동기화 60fps 카운트다운 바)
    LaunchedEffect(previewTriggerToken, activePreviewSeason) {
        if (previewTriggerToken == 0 || activePreviewSeason == null) {
            isThreeSecPreviewActive = false
            previewCountdown.snapTo(0f)
            return@LaunchedEffect
        }
        isThreeSecPreviewActive = true
        previewCountdown.snapTo(1f)
        previewCountdown.animateTo(
            targetValue = 0f,
            animationSpec = tween(
                durationMillis = SEASON_PREVIEW_DURATION_MS,
                easing = LinearEasing
            )
        )
        isThreeSecPreviewActive = false
    }

    val isPreviewRunningForCurrent = isThreeSecPreviewActive && activePreviewSeason == previewSeason
    val showLiveVisuals = previewUsable || isPreviewRunningForCurrent
    val shouldRunPreviewMotion = showLiveVisuals && hasPreviewStageMotion && isPreviewRunningForCurrent
    val previewAnimController = remember { SeasonalAnimationController() }
    SeasonalClockDriver(
        controller = previewAnimController,
        active = shouldRunPreviewMotion,
        frameIntervalMs = 33L,
        idleTimeoutMs = 0L
    )

    val previewSubtitle = when (previewSeason) {
        SeasonThemeMode.OFF -> "깔끔한 기본 다이어리 배경 (항상 무료)"
        SeasonThemeMode.SPRING -> "흩날리는 벚꽃잎과 따뜻한 봄 햇살"
        SeasonThemeMode.SUMMER -> "청량한 여름빛 반짝임과 상쾌한 바람"
        SeasonThemeMode.AUTUMN -> "노을빛 단풍잎이 살랑이는 가을 감성"
        SeasonThemeMode.WINTER -> "포근한 눈송이와 겨울 크리스마스 무드"
        SeasonThemeMode.AUTO -> when {
            isPlusActive -> "현재 달에 맞춰 계절 배경이 자동으로 바뀌어요 (Plus)"
            allFourOwned -> "4계절을 모두 모아 자동 전환이 열렸어요!"
            else -> "4계절을 모두 해금하거나 ITV Plus 구독 시 열려요 ($ownedCount/4)"
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. 상단 계절 배경 라이브 미리보기 무대 (말풍선·캘린더와 동일한 구조 + 3초 미리보기)
        item(key = "season_preview_stage") {
            ItvTactileCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${previewSeason.emoji} ${previewSeason.label}",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        SeasonStatusBadgeChip(
                            mode = previewSeason,
                            isEquipped = previewEquipped,
                            isOwned = previewOwned,
                            isPlusActive = isPlusActive,
                            isTrialActive = previewTrialActive,
                            trialRemainingDays = trialStatus.remainingDays
                        )
                    }

                    // 계절 배경 + 간판 + 지붕 장식 1:1 미니 라이브 프리뷰
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(184.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.2.dp, ItvLine, RoundedCornerShape(16.dp))
                    ) {
                        val renderedSeason = if (showLiveVisuals) previewAutoResolved else SeasonThemeMode.OFF
                        CompositionLocalProvider(LocalSeasonalAnimationController provides previewAnimController) {
                            ItvSeasonalBackground(
                                modifier = Modifier.fillMaxSize(),
                                seasonMode = renderedSeason
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    ItvSeasonalTitleSignboard(
                                        title = if (previewSeason == SeasonThemeMode.AUTO) {
                                            "자동 · ${previewAutoResolved.label}"
                                        } else {
                                            "건강 사용 캘린더"
                                        },
                                        textSize = 13.5.sp,
                                        minWidth = 148.dp,
                                        seasonMode = renderedSeason
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier.fillMaxWidth(0.86f),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            color = ItvCardSurface.copy(alpha = 0.94f),
                                            border = BorderStroke(1.3.dp, ItvInkBorder)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                PuppyFaceMascot(modifier = Modifier.size(28.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "오늘도 건강하게 사용 중 🐾",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (renderedSeason == SeasonThemeMode.OFF) {
                                                            "기본 다이어리 무드"
                                                        } else {
                                                            "${renderedSeason.emoji} ${renderedSeason.label} 테마 적용 화면"
                                                        },
                                                        fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        ItvSeasonalRoofTopAccent(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp),
                                            seasonMode = renderedSeason
                                        )
                                    }
                                }
                            }
                            if (showLiveVisuals && renderedSeason != SeasonThemeMode.OFF) {
                                ItvSeasonalForegroundOverlay(
                                    modifier = Modifier.fillMaxSize(),
                                    seasonMode = renderedSeason
                                )
                            }
                        }

                        // 3초 미리보기 중 상단 뱃지 & 하단 60fps 카운트다운 게이지
                        if (!previewUsable && isPreviewRunningForCurrent) {
                            val previewBarFillColor = ItvGreen
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp),
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                            ) {
                                Text(
                                    text = "✨ 3초 미리보기",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .graphicsLayer()
                                    .drawWithCache {
                                        val trackColor = Color.Black.copy(alpha = 0.25f)
                                        onDrawBehind {
                                            drawRect(color = trackColor)
                                            val frac = previewCountdown.value.coerceIn(0f, 1f)
                                            if (frac > 0.002f) {
                                                drawRect(
                                                    color = previewBarFillColor,
                                                    size = Size(size.width * frac, size.height)
                                                )
                                            }
                                        }
                                    }
                            )
                        } else if (!previewUsable) {
                            // 3초 미리보기 종료 후 잠금 오버레이 (해금 버튼은 하단에서 바로 클릭 가능)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.56f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Text(
                                        text = "🔒 ${previewSeason.emoji} ${previewSeason.label}",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (previewedOnceMap[previewSeason] == true) {
                                            "3초 미리보기가 끝났어요 · 영구 해금하면 홈 화면에 계속 적용돼요"
                                        } else {
                                            "아래 목록에서 계절을 누르면 3초간 미리볼 수 있어요"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White.copy(alpha = 0.90f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = previewSubtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val isAutoLocked = previewSeason == SeasonThemeMode.AUTO && !previewUsable
                    ShopPrimaryActionButton(
                        label = when {
                            previewEquipped -> "현재 계절 배경으로 사용 중 ✓"
                            previewUsable -> "이 계절 배경 적용하기"
                            isAutoLocked -> "✦ ITV Plus 또는 4계절 해금으로 열기"
                            else -> "🪙 ${AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS} P로 영구 해금하기"
                        },
                        enabled = !previewEquipped,
                        isPlusCta = isAutoLocked,
                        canAfford = previewUsable || isAutoLocked || currentPoints >= AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS,
                        onClick = {
                            when {
                                previewUsable -> onEquipSeason(previewSeason)
                                isAutoLocked -> onOpenPlusInfo()
                                else -> onPurchaseSeason(previewSeason)
                            }
                        }
                    )
                }
            }
        }

        // 2. 체험 / Plus 안내 배너
        item(key = "season_status_banner") {
            val bannerBg = when {
                isPlusActive -> if (isDark) PlusGoldBgDark else PlusGoldBgLight
                trialStatus.isActive -> MaterialTheme.colorScheme.primaryContainer
                else -> ItvCardSurface
            }
            val bannerBorder = when {
                isPlusActive -> PlusGoldAccent
                trialStatus.isActive -> ItvGreen
                else -> ItvLine
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = bannerBg,
                border = BorderStroke(1.5.dp, bannerBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val headline = when {
                        isPlusActive -> "✦ ITV Plus로 4계절 + 자동 전환 모두 이용 중!"
                        trialStatus.isActive && trialStatus.trialSeason != null ->
                            "🎁 첫 계절 7일 무료 체험 중 · D-${trialStatus.remainingDays}"
                        else -> "🌸 나만의 4계절 배경을 모아보세요"
                    }
                    val body = when {
                        isPlusActive ->
                            "구독 중에는 봄·여름·가을·겨울과 자동 계절 전환을 제한 없이 자유롭게 바꿀 수 있어요."
                        trialStatus.isActive && trialStatus.trialSeason != null ->
                            "지금 계절인 '${trialStatus.trialSeason.emoji} ${trialStatus.trialSeason.label}' 배경을 ${trialStatus.remainingDays}일간 무료로 써볼 수 있어요. 마음에 들면 ${AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS} P로 영구 소장하거나 ITV Plus로 4계절을 바로 열 수 있어요!"
                        else ->
                            "계절마다 ${AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS} P로 영구 해금할 수 있어요. 4계절을 모두 모으면 '자동 계절 전환'도 무료로 열려요!"
                    }
                    Text(
                        text = headline,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = body,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "영구 소장한 계절: $ownedCount / 4",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ItvGreen
                        )
                        if (!isPlusActive) {
                            Surface(
                                onClick = onOpenPlusInfo,
                                shape = RoundedCornerShape(999.dp),
                                color = if (isDark) PlusGoldBgDark else PlusGoldBgLight,
                                border = BorderStroke(1.dp, PlusGoldAccent)
                            ) {
                                Text(
                                    text = "✦ Plus로 4계절 즉시 해금",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFFFFD878) else Color(0xFF8C5A08),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "season_list_header") {
            Text(
                text = "계절 배경 선택 (선택 시 상단 3초 미리보기)",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }

        items(seasonItems, key = { it.name }) { mode ->
            val isSelected = mode == previewSeason
            val isEquipped = effectiveSeason == mode
            val isOwned = AppCustomizationPolicy.isSeasonPermanentlyOwned(mode, ownedIds)
            val isUsable = AppCustomizationPolicy.isSeasonUsable(mode, ownedIds, isPlusActive, trialStatus)
            val isTrialActiveForThis = !isOwned && !isPlusActive && trialStatus.isActive && trialStatus.trialSeason == mode

            val subtitle = when (mode) {
                SeasonThemeMode.OFF -> "깔끔한 기본 다이어리 배경 (항상 무료)"
                SeasonThemeMode.SPRING -> "흩날리는 벚꽃잎과 따뜻한 봄 햇살"
                SeasonThemeMode.SUMMER -> "청량한 여름빛 반짝임과 상쾌한 바람"
                SeasonThemeMode.AUTUMN -> "노을빛 단풍잎이 살랑이는 가을 감성"
                SeasonThemeMode.WINTER -> "포근한 눈송이와 겨울 크리스마스 무드"
                SeasonThemeMode.AUTO -> when {
                    isPlusActive -> "현재 달에 맞춰 계절 배경이 자동으로 바뀌어요 (Plus)"
                    allFourOwned -> "4계절을 모두 모아 자동 전환이 열렸어요!"
                    else -> "4계절을 모두 해금하거나 ITV Plus 구독 시 열려요 ($ownedCount/4)"
                }
            }

            Surface(
                onClick = {
                    onSelectPreview(mode)
                    if (isUsable) {
                        activePreviewSeason = mode
                        previewTriggerToken++
                    } else if (previewedOnceMap[mode] != true) {
                        previewedOnceMap[mode] = true
                        activePreviewSeason = mode
                        previewTriggerToken++
                    } else if (activePreviewSeason != mode || !isThreeSecPreviewActive) {
                        activePreviewSeason = null
                        isThreeSecPreviewActive = false
                    }
                    scrollJob?.cancel()
                    scrollJob = coroutineScope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else ItvCardSurface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.2.dp,
                    color = if (isSelected) ItvGreen else ItvLine
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ItvInsetSurface)
                            .border(1.2.dp, ItvLine, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = mode.emoji, fontSize = 20.sp)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    SeasonStatusBadgeChip(
                        mode = mode,
                        isEquipped = isEquipped,
                        isOwned = isOwned,
                        isPlusActive = isPlusActive,
                        isTrialActive = isTrialActiveForThis,
                        trialRemainingDays = trialStatus.remainingDays
                    )
                }
            }
        }
    }
}

@Composable
private fun SeasonStatusBadgeChip(
    mode: SeasonThemeMode,
    isEquipped: Boolean,
    isOwned: Boolean,
    isPlusActive: Boolean,
    isTrialActive: Boolean,
    trialRemainingDays: Int
) {
    val isDark = LocalDarkTheme.current
    val (bg, border, textColor, label) = when {
        isEquipped -> Quad(ItvGreen, ItvGreen, Color.White, "사용 중")
        isTrialActive -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            ItvGreen,
            ItvGreen,
            "체험 D-$trialRemainingDays"
        )
        mode == SeasonThemeMode.OFF -> Quad(
            ItvInsetSurface, ItvLine, MaterialTheme.colorScheme.onSurfaceVariant, "기본"
        )
        isOwned -> Quad(
            MaterialTheme.colorScheme.primaryContainer, ItvGreen, ItvGreen, "보유 중"
        )
        isPlusActive -> Quad(
            if (isDark) PlusGoldBgDark else PlusGoldBgLight,
            PlusGoldAccent,
            if (isDark) Color(0xFFFFD878) else Color(0xFF8C5A08),
            "✦ Plus 이용"
        )
        mode == SeasonThemeMode.AUTO -> Quad(
            if (isDark) PlusGoldBgDark else PlusGoldBgLight,
            PlusGoldAccent,
            if (isDark) Color(0xFFFFD878) else Color(0xFF8C5A08),
            "✦ Plus"
        )
        else -> Quad(
            ItvMint, ItvLine, ItvGreen, "${AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS} P"
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SuppliesAndCompanionsTabContent(
    currentPoints: Long,
    userLevel: Int,
    dogChewCount: Int,
    isPlusActive: Boolean,
    onBuyDogChew: () -> Unit,
    onOpenPlusInfo: () -> Unit
) {
    val maxChews = LevelRewardPolicy.maxDogChewsForLevel(userLevel)
    val isFull = dogChewCount >= maxChews
    val canAffordChew = currentPoints >= CalendarStreakPolicy.SHIELD_COST_POINTS

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 스트릭 보호 개껌 상시 구매 카드
        item(key = "dog_chew_card") {
            ItvTactileCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(ItvInsetSurface)
                                .border(1.4.dp, ItvLine, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            DogChewIcon(modifier = Modifier.size(38.dp))
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "스트릭 보호 개껌",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "보유 중 $dogChewCount / ${maxChews}개 (Lv.$userLevel 최대 한도)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ItvGreen
                            )
                        }
                    }

                    // 보유 슬롯 시각화
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ItvInsetSurface)
                            .border(1.dp, ItvLine, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(maxChews) { idx ->
                            val filled = idx < dogChewCount
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                    .border(
                                        1.2.dp,
                                        if (filled) ItvGreen else ItvLine,
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                DogChewIcon(
                                    modifier = Modifier.size(20.dp),
                                    alpha = if (filled) 1f else 0.24f
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${CalendarStreakPolicy.SHIELD_COST_POINTS} P / 개",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = "아쉬운 날 스트릭이 끊기기 전에 개껌을 건네면 연속 기록을 지켜줘요. 레벨이 오르면 개껌 보관함도 더 커져요!",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    ShopPrimaryActionButton(
                        label = when {
                            isFull -> "간식함이 가득 찼어요 ($dogChewCount / $maxChews)"
                            else -> "🦴 ${CalendarStreakPolicy.SHIELD_COST_POINTS} P로 개껌 1개 구매하기"
                        },
                        enabled = !isFull,
                        isPlusCta = false,
                        canAfford = canAffordChew,
                        onClick = onBuyDogChew
                    )
                }
            }
        }

        // 2. 동반자 캐릭터 (B안: 점차 확장 예정)
        item(key = "companions_section") {
            ItvTactileCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🐾 코칭 동반자 친구",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "ITV Plus 확장 예정",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PlusPurpleAccent
                        )
                    }

                    // 기본 강아지 장착 카드
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                            .border(1.5.dp, ItvGreen, RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PuppyFaceMascot(modifier = Modifier.size(44.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "다정한 강아지 (기본 파트너)",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "오늘도 함께 건강한 하루를 지키고 있어요",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ItvGreen
                        ) {
                            Text(
                                text = "함께하는 중",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 향후 신규 동반자 캐릭터 준비 중 안내 (종류 비공개)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ItvInsetSurface)
                            .border(1.dp, ItvLine, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(text = "✨", fontSize = 15.sp)
                                Text(
                                    text = "새로운 동반자 캐릭터",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = ItvCardSurface,
                                border = BorderStroke(1.dp, ItvLine)
                            ) {
                                Text(
                                    text = "준비 중",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isPlusActive) {
                                "✦ ITV Plus 구독자님! 새로운 동반자 친구가 준비되는 대로 바로 만나보실 수 있어요."
                            } else {
                                "새로운 동반자 캐릭터는 현재 준비 중이에요. 추후 업데이트로 찾아올 예정이에요!"
                            },
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isPlusActive) {
                            Text(
                                text = "✦ ITV Plus 혜택 자세히 보기 ▸",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = PlusPurpleAccent,
                                modifier = Modifier.clickable { onOpenPlusInfo() }
                            )
                        }
                    }
                }
            }
        }

        // 3. 노력 전용 명예 보상 안내
        item(key = "effort_only_note") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = ItvInsetSurface,
                border = BorderStroke(1.dp, ItvLine)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(text = "🏆", fontSize = 18.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "노력으로만 얻을 수 있는 특별한 훈장",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "도장 테두리, 레벨 프로필 프레임, 산책 엽서는 상점에서 판매하지 않아요. 꾸준한 스트릭과 성장으로만 얻을 수 있는 나만의 기록이에요!",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessBadgeChip(
    policy: CustomizationAccessPolicy,
    pricePoints: Long,
    isOwned: Boolean,
    isPlusActive: Boolean,
    isEquipped: Boolean
) {
    val isDark = LocalDarkTheme.current
    val (bg, border, textColor, label) = when {
        isEquipped -> Quad(ItvGreen, ItvGreen, Color.White, "사용 중")
        policy == CustomizationAccessPolicy.PLUS_ONLY -> Quad(
            if (isDark) PlusGoldBgDark else PlusGoldBgLight,
            PlusGoldAccent,
            if (isDark) Color(0xFFFFD878) else Color(0xFF8C5A08),
            if (isPlusActive) "✦ Plus 이용" else "✦ Plus 전용"
        )
        isOwned && policy == CustomizationAccessPolicy.FREE -> Quad(
            ItvInsetSurface, ItvLine, MaterialTheme.colorScheme.onSurfaceVariant, "기본"
        )
        isOwned -> Quad(
            MaterialTheme.colorScheme.primaryContainer, ItvGreen, ItvGreen, "보유 중"
        )
        else -> Quad(
            ItvMint, ItvLine, ItvGreen, "$pricePoints P"
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = textColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun ShopPrimaryActionButton(
    label: String,
    enabled: Boolean,
    isPlusCta: Boolean,
    canAfford: Boolean,
    onClick: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val containerColor = when {
        !enabled -> ItvInsetSurface
        isPlusCta -> if (isDark) PlusGoldBgDark else PlusGoldBgLight
        !canAfford -> ItvInsetSurface
        else -> ItvGreen
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isPlusCta -> if (isDark) Color(0xFFFFD878) else Color(0xFF8C5A08)
        !canAfford -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> Color.White
    }
    val borderColor = when {
        !enabled -> ItvLine
        isPlusCta -> PlusGoldAccent
        else -> ItvInkBorder
    }

    ItvTactileButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        containerColor = containerColor,
        contentColor = contentColor,
        borderColor = borderColor,
        shadowColor = if (enabled) ItvInkShadow else Color.Transparent,
        borderWidth = 1.6.dp,
        shadowOffsetX = 1.5.dp,
        shadowOffsetY = 2.5.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp, horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = contentColor
            )
        }
    }
}

@Composable
fun ItvPlusBenefitsDialog(
    isPlusActive: Boolean,
    onDismiss: () -> Unit
) {
    ItvTactileDialog(
        onDismiss = onDismiss,
        title = if (isPlusActive) "ITV Plus 이용 중" else "ITV Plus 멤버십 안내",
        icon = "✦",
        subtitle = "앱 꾸미기 + 4계절 + 포인트 부스트",
        confirmLabel = "확인했어요",
        onConfirm = onDismiss
    ) {
        ItvDialogInsetSection {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlusBenefitRow("🌸", "4계절 배경 + 자동 계절 전환 즉시 모두 해금")
                PlusBenefitRow("✦", "Plus 전용 프리미엄 캘린더 테마(오로라 드림) & 로열 골드 말풍선")
                PlusBenefitRow("🪙", "모든 미션·보상 포인트 +${AppCustomizationPolicy.PLUS_POINT_BONUS_PERCENT}% 추가 적립")
                PlusBenefitRow("🐾", "앞으로 추가될 신규 동반자 캐릭터 우선 제공")
            }
        }

        Text(
            text = "포인트로 해금한 테마·말풍선·계절은 구독 여부와 상관없이 영구 소장돼요. 정식 결제 기능은 출시 준비 중이며, 현재는 테스트 메뉴에서 ITV Plus 혜택을 미리 체험해볼 수 있어요!",
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PlusBenefitRow(emoji: String, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(text = emoji, fontSize = 14.sp)
        Text(
            text = text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
