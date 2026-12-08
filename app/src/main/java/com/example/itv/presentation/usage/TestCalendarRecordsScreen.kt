package com.example.itv.presentation.usage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import android.util.LruCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.createBitmap
import com.example.itv.R
import com.example.itv.composition.AuthComposition
import com.example.itv.composition.queryNightReport
import com.example.itv.composition.queryUsageReport
import com.example.itv.domain.records.AppHourUsage
import com.example.itv.domain.records.DailyHealthAssessment
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.records.HealthAxisScore
import com.example.itv.domain.records.NightReport
import com.example.itv.domain.records.Report
import com.example.itv.domain.reward.CalendarDayStreakVisual
import com.example.itv.domain.reward.CalendarStreakPolicy
import com.example.itv.domain.reward.ChestClaimStatus
import com.example.itv.domain.reward.StampInkStyle
import com.example.itv.domain.reward.StampStreakGrantResult
import com.example.itv.domain.reward.StreakBreakPromptState
import com.example.itv.domain.reward.StreakFlameStage
import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.reward.StampInkStyleStore
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.infrastructure.social.FriendStreakRepository
import com.example.itv.infrastructure.storage.AccountDataBoundaryStore
import com.example.itv.infrastructure.storage.CalendarHealthLoader
import com.example.itv.infrastructure.storage.CalendarMonthHealthBundle
import com.example.itv.infrastructure.storage.DayResolvedFacts
import com.example.itv.infrastructure.storage.MonthlyHealthTally
import com.example.itv.infrastructure.storage.MonthlyUsageArchiveStore
import com.example.itv.presentation.components.DogChewIcon
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.PauseSeasonalMotionWhileActive
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvMint
import com.example.itv.presentation.components.ItvSeasonalCalendarBanner
import com.example.itv.presentation.components.ItvSeasonalTitleSignboard
import com.example.itv.presentation.components.ItvDialogInsetSection
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.LocalCalendarPaperTheme
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PuppyFaceMascot
import com.example.itv.presentation.components.SeasonalSurfaceAccent
import com.example.itv.presentation.components.calendarPaperBackdrop
import com.example.itv.presentation.components.itvSeasonalSignboardSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

private val CardInk: Color
    @Composable
    get() = if (LocalDarkTheme.current) Color(0xFFE2EBE4) else Color(0xFF241E19)

private val CardSubInk: Color
    @Composable
    get() = if (LocalDarkTheme.current) Color(0xFFA6B7A9) else Color(0xFF61564B)

private enum class CalendarDetailTab(val label: String) {
    COACHING("🏅 건강 리포트"),
    HOURLY_AND_APPS("📊 시간대별 사용 분포")
}

/**
 * ITV Health Calendar:
 * Evaluates each day across sleep/pre-sleep restraint, shortform escape & swipe speed,
 * phone session health, and day-type rhythm, stamping Gold/Silver/Bronze medals or
 * Yellow/Red warning triangles on the calendar.
 */
@Composable
internal fun TestCalendarRecordsScreen(
    modifier: Modifier = Modifier,
    initialSelectedDate: LocalDate? = null,
    focusRequestVersion: Int = 0,
    stampRefreshVersion: Int = 0,
    calendarReloadVersion: Int = 0,
    daySyncTick: Int = 0,
    activeRitualDate: LocalDate? = null,
    listState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    onCalendarCellBoundsResolverChanged: (((LocalDate) -> Rect?) -> Unit)? = null,
    onLaunchStampRitual: ((StampRitualRequest) -> Unit)? = null
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scope = rememberCoroutineScope()
    val today = remember(daySyncTick) { LocalDate.now() }

    // Single grid-container LayoutCoordinates ref -> eliminates ALL 31 per-cell onPlaced callbacks during scroll!
    val gridCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val gridMonthRef = remember { arrayOfNulls<YearMonth>(1) }
    val localRootCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val rowSpacingPx = remember(density) { with(density) { 4.dp.toPx() } }
    fun LayoutCoordinates?.liveBounds(): Rect? =
        this?.takeIf { it.isAttached }?.boundsInRoot()?.takeUnless { it.isEmpty }

    fun resolveCellBounds(date: LocalDate): Rect? {
        val month = gridMonthRef[0] ?: return null
        if (YearMonth.from(date) != month) return null
        val gridBounds = gridCoordsRef[0].liveBounds() ?: return null
        val firstDow = month.atDay(1).dayOfWeek.value % 7
        val totalSlots = firstDow + month.lengthOfMonth()
        val rowsCount = ((totalSlots + 6) / 7).coerceAtLeast(1)
        val slotIndex = firstDow + (date.dayOfMonth - 1)
        val row = slotIndex / 7
        val col = slotIndex % 7
        val cellW = gridBounds.width / 7f
        val cellH = ((gridBounds.height - rowSpacingPx * (rowsCount - 1)) / rowsCount).coerceAtLeast(1f)
        val left = gridBounds.left + col * cellW
        val top = gridBounds.top + row * (cellH + rowSpacingPx)
        return Rect(left, top, left + cellW, top + cellH)
    }

    DisposableEffect(onCalendarCellBoundsResolverChanged) {
        onCalendarCellBoundsResolverChanged?.invoke(::resolveCellBounds)
        onDispose { }
    }

    var currentMonthStr by rememberSaveable { mutableStateOf(YearMonth.from(initialSelectedDate ?: today).toString()) }
    val viewMonth = remember(currentMonthStr) {
        runCatching { YearMonth.parse(currentMonthStr) }.getOrDefault(YearMonth.from(today))
    }

    var selectedDateStr by rememberSaveable { mutableStateOf((initialSelectedDate ?: today).toString()) }
    val selectedDate = remember(selectedDateStr) {
        runCatching { LocalDate.parse(selectedDateStr) }.getOrDefault(today)
    }

    // Popup dialog date when the user taps a day cell on the calendar
    var detailDialogDate by remember { mutableStateOf<LocalDate?>(null) }

    LaunchedEffect(initialSelectedDate, focusRequestVersion) {
        if (initialSelectedDate != null) {
            currentMonthStr = YearMonth.from(initialSelectedDate).toString()
            selectedDateStr = initialSelectedDate.toString()
            listState.scrollToItem(0)
        }
    }

    var showGradeHelpDialog by remember { mutableStateOf(false) }

    // Track dates where the user has already slammed their morning puppy stamp
    var stampedDates by remember { mutableStateOf(DailyStampPrefs.getStampedDates(context)) }
    var slamKey by remember { mutableIntStateOf(0) }
    var localRitualRequest by remember { mutableStateOf<StampRitualRequest?>(null) }

    // Hoist stamp outline bitmap resolution ONCE above the calendar grid (eliminates 42 redundant produceState coroutines!)
    val selectedStampCharacter = remember(stampRefreshVersion) { DailyStampPrefs.getSelectedCharacter(context) }
    val sharedOutlineBitmap by produceState(
        initialValue = StampCharacterBitmapCache.getCachedMonochromeOutline(selectedStampCharacter.id),
        key1 = context,
        key2 = selectedStampCharacter.id
    ) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                StampCharacterBitmapCache.preload(context, selectedStampCharacter)
                StampCharacterBitmapCache.getMonochromeOutline(context, selectedStampCharacter)
            }
        }
    }

    LaunchedEffect(stampRefreshVersion) {
        stampedDates = DailyStampPrefs.getStampedDates(context)
    }

    fun markDateStamped(date: LocalDate) {
        stampedDates = DailyStampPrefs.markDateStamped(context, date)
        slamKey++
    }

    fun dispatchRitual(request: StampRitualRequest) {
        val enriched = if (request.isTestPreview) {
            request
        } else {
            val assessments = CalendarHealthLoader.getCachedMonth(
                viewMonth = YearMonth.from(request.date),
                today = today,
                stampedDates = stampedDates
            )?.assessments.orEmpty()
            val priorStreak = if (request.priorStreak > 0) {
                request.priorStreak
            } else {
                CalendarRewardStore.evaluatePriorStreakForDate(
                    context = context,
                    date = request.date,
                    extraAssessments = assessments
                )
            }
            val isAlreadyProtected = request.isDateAlreadyProtected ||
                (request.date in CalendarRewardStore.getSnapshot(context).protectedDates)
            val breakPrompt = if (!request.isReplay && request.streakBreakPrompt == null) {
                CalendarRewardStore.evaluateStreakBreakForStamp(
                    context = context,
                    date = request.date,
                    tier = request.tier,
                    extraAssessments = assessments
                )
            } else {
                request.streakBreakPrompt
            }
            request.copy(
                priorStreak = priorStreak,
                streakBreakPrompt = breakPrompt,
                isDateAlreadyProtected = isAlreadyProtected
            )
        }
        if (onLaunchStampRitual != null) {
            onLaunchStampRitual(enriched)
        } else {
            localRitualRequest = enriched
        }
    }

    fun launchRitual(request: StampRitualRequest) {
        val targetDate = request.date
        val existingBounds = request.sourceCellBounds ?: resolveCellBounds(targetDate)
        val root = localRootCoordsRef[0].liveBounds()
        val isOnScreen = existingBounds != null &&
            (root == null || (existingBounds.bottom > root.top + 8f && existingBounds.top < root.bottom - 8f))

        if (isOnScreen) {
            dispatchRitual(request.copy(sourceCellBounds = existingBounds))
        } else {
            scope.launch {
                val targetMonth = YearMonth.from(targetDate)
                if (viewMonth != targetMonth) {
                    currentMonthStr = targetMonth.toString()
                }
                listState.scrollToItem(0)
                var resolved: Rect? = null
                var waited = 0
                while (waited < 450) {
                    val candidate = resolveCellBounds(targetDate)
                    if (candidate != null) {
                        resolved = candidate
                        break
                    }
                    delay(20)
                    waited += 20
                }
                dispatchRitual(request.copy(sourceCellBounds = resolved ?: existingBounds))
            }
        }
    }

    // SnapshotStateMap keyed by YearMonth so preloading an adjacent month ONLY invalidates that
    // single offscreen page (0 recompositions on visible months!).
    val initialCachedBundle = remember(viewMonth, today, stampedDates) {
        CalendarHealthLoader.getCachedMonth(viewMonth, today, stampedDates)
    }
    val monthBundles = remember {
        mutableStateMapOf<YearMonth, CalendarMonthHealthBundle>().apply {
            if (initialCachedBundle != null) put(viewMonth, initialCachedBundle)
            val prevMonth = viewMonth.minusMonths(1)
            CalendarHealthLoader.getCachedMonth(prevMonth, today, stampedDates)?.let { put(prevMonth, it) }
            val prev2Month = viewMonth.minusMonths(2)
            CalendarHealthLoader.getCachedMonth(prev2Month, today, stampedDates)?.let { put(prev2Month, it) }
        }
    }
    val monthBundle = monthBundles[viewMonth] ?: CalendarHealthLoader.getCachedMonth(viewMonth, today, stampedDates)
    var loadingMonth by remember { mutableStateOf(monthBundle == null) }
    val lastHandledReloadVersion = remember { intArrayOf(calendarReloadVersion) }
    var scannedMonthTallies by remember { mutableStateOf<Map<YearMonth, Pair<Int, Int>>>(emptyMap()) }

    // Streak, Shield & Monthly Treasure Chest reward state
    val calendarRewardFlow by CalendarRewardStore.state.collectAsState()
    val rewardSnapshot = calendarRewardFlow ?: remember(context) { CalendarRewardStore.getSnapshot(context) }
    val userRewardFlow by UserRewardStore.rewardState.collectAsState()
    val userReward = userRewardFlow ?: remember(context) { UserRewardStore.getReward(context) }
    var chestOpeningRequest by remember { mutableStateOf<ChestOpeningRequest?>(null) }
    var localRitualStreakGrant by remember { mutableStateOf<StampStreakGrantResult?>(null) }
    var localMilestoneCelebration by remember { mutableStateOf<StampStreakGrantResult?>(null) }

    LaunchedEffect(today, calendarReloadVersion, stampedDates) {
        scannedMonthTallies = CalendarHealthLoader.scanMonthsHappyTallies(
            context = context,
            today = today,
            stampedDates = stampedDates
        )
    }

    val currentYearMonth = remember(today) { YearMonth.from(today) }
    val calendarPagerState = rememberPagerState(
        initialPage = CalendarMonthPagerPolicy.pageForMonth(viewMonth, currentYearMonth),
        pageCount = { CalendarMonthPagerPolicy.TOTAL_MONTH_PAGES }
    )
    val unclaimedByDirection = remember(
        viewMonth,
        currentYearMonth,
        scannedMonthTallies,
        monthBundle,
        rewardSnapshot.recentDayTiers,
        rewardSnapshot.claimedChestKeys
    ) {
        val mergedTallies = linkedMapOf<YearMonth, Pair<Int, Int>>()
        // 1) Immediate baseline from persisted recentDayTiers (~95 days)
        rewardSnapshot.recentDayTiers.entries
            .groupBy { YearMonth.from(it.key) }
            .forEach { (ym, entries) ->
                val gold = entries.count { it.value == DailyHealthTier.GOLD }
                val silver = entries.count { it.value == DailyHealthTier.SILVER }
                mergedTallies[ym] = gold to silver
            }
        // 2) Full 6-month scanned tallies (authoritative for archived months)
        scannedMonthTallies.forEach { (ym, pair) ->
            mergedTallies[ym] = pair
        }
        // 3) Currently loaded month bundle
        monthBundle?.let { bundle ->
            mergedTallies[bundle.viewMonth] = bundle.tally.goldCount to bundle.tally.silverCount
        }

        var prevUnclaimed = 0
        var nextUnclaimed = 0
        mergedTallies.forEach { (ym, pair) ->
            if (ym > currentYearMonth) return@forEach
            val counter = CalendarStreakPolicy.evaluateMonthlyCounter(
                yearMonth = ym,
                goldCount = pair.first,
                silverCount = pair.second,
                claimedTiers = rewardSnapshot.claimedTiersFor(ym)
            )
            val claimable = counter.claimableCount
            if (claimable > 0) {
                when {
                    ym < viewMonth -> prevUnclaimed += claimable
                    ym > viewMonth -> nextUnclaimed += claimable
                }
            }
        }
        prevUnclaimed to nextUnclaimed
    }
    val unclaimedPrevCount = unclaimedByDirection.first
    val unclaimedNextCount = unclaimedByDirection.second

    LaunchedEffect(monthBundle, today, stampedDates) {
        val bundle = monthBundle ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val (_, syncedStreak) = CalendarRewardStore.syncWithAssessments(
                context = context,
                assessments = bundle.assessments,
                today = today
            )
            if (bundle.viewMonth == YearMonth.from(today)) {
                com.example.itv.infrastructure.widget.ItvWidgetUpdater.pushFromCalendarData(
                    context = context,
                    today = today,
                    todayAssessment = bundle.assessments[today],
                    yesterdayAssessment = bundle.assessments[today.minusDays(1)],
                    stampedDates = stampedDates,
                    streakSummary = syncedStreak
                )
            }
        }
    }

    val monthlyCounter = remember(viewMonth, monthBundle, rewardSnapshot) {
        val tally = monthBundle?.tally
        CalendarStreakPolicy.evaluateMonthlyCounter(
            yearMonth = viewMonth,
            goldCount = tally?.goldCount ?: 0,
            silverCount = tally?.silverCount ?: 0,
            claimedTiers = rewardSnapshot.claimedTiersFor(viewMonth)
        )
    }

    val streakSummary = remember(rewardSnapshot, userReward.currentPoints, monthBundle, today) {
        val mergedTiers = rewardSnapshot.recentDayTiers.toMutableMap()
        monthBundle?.assessments?.forEach { (date, assessment) ->
            if (assessment.tier != DailyHealthTier.NO_DATA) {
                mergedTiers[date] = assessment.tier
            }
        }
        CalendarStreakPolicy.evaluateStreak(
            dayTiers = mergedTiers,
            today = today,
            protectedDates = rewardSnapshot.protectedDates,
            availableShields = rewardSnapshot.streakShieldCount,
            availablePoints = userReward.currentPoints,
            persistedBestStreak = rewardSnapshot.bestStreak,
            todayProjectedTier = monthBundle?.assessments?.get(today)?.projectedTier
        )
    }
    var showStreakDetailDialog by remember { mutableStateOf(false) }
    var showInkStyleDialog by remember { mutableStateOf(false) }
    val highestStreakForInk = maxOf(streakSummary.bestStreak, streakSummary.currentStreak, rewardSnapshot.bestStreak)
    val inkStyleFlow by StampInkStyleStore.state.collectAsState()
    val inkStyleState = inkStyleFlow ?: remember(context, highestStreakForInk) {
        StampInkStyleStore.getState(context, highestStreakForInk)
    }
    LaunchedEffect(highestStreakForInk) {
        StampInkStyleStore.syncWithStreak(
            context = context,
            currentStreak = streakSummary.currentStreak,
            bestStreak = highestStreakForInk
        )
    }

    val handleChestClick = remember(viewMonth, monthlyCounter) {
        { item: com.example.itv.domain.reward.MonthlyChestItemState ->
            when (item.status) {
                ChestClaimStatus.UNLOCKED_CLAIMABLE -> {
                    val claimResult = CalendarRewardStore.claimMonthlyChest(
                        context = context,
                        yearMonth = viewMonth,
                        tier = item.tier,
                        happyCount = monthlyCounter.happyCount
                    )
                    if (claimResult != null) {
                        chestOpeningRequest = ChestOpeningRequest(
                            tier = item.tier,
                            isPreview = false,
                            claimResult = claimResult
                        )
                    }
                }
                ChestClaimStatus.CLAIMED -> {
                    chestOpeningRequest = ChestOpeningRequest(
                        tier = item.tier,
                        isPreview = true,
                        claimResult = null
                    )
                }
                ChestClaimStatus.LOCKED -> {
                    com.example.itv.presentation.components.ItvToast.warning(
                        context,
                        "${item.tier.shortTitle}는 해맑음·웃음 스탬프를 ${item.remainingToUnlock}개 더 모으면 열 수 있어요"
                    )
                }
            }
        }
    }

    // Opened-dialog day hourly & app usage report (loaded lazily only when a date popup is opened)
    var dialogDayReport by remember { mutableStateOf<Report?>(null) }
    var loadingDialogDayReport by remember { mutableStateOf(false) }

    LaunchedEffect(viewMonth, today, calendarReloadVersion, stampedDates) {
        val needsForceReload = calendarReloadVersion != lastHandledReloadVersion[0]
        lastHandledReloadVersion[0] = calendarReloadVersion

        val effectiveStamped = DailyStampPrefs.getStampedDates(context)
        if (effectiveStamped != stampedDates) {
            stampedDates = effectiveStamped
        }
        if (needsForceReload) {
            monthBundles.clear()
        }

        val cached = if (needsForceReload) {
            null
        } else {
            CalendarHealthLoader.consumeFreshPreload(viewMonth, today, effectiveStamped)
                ?: CalendarHealthLoader.getCachedMonth(viewMonth, today, effectiveStamped)
        }

        if (cached != null) {
            if (monthBundles[viewMonth] != cached) {
                monthBundles[viewMonth] = cached
            }
            loadingMonth = false
        } else {
            loadingMonth = true
            try {
                val todayRep = withContext(Dispatchers.IO) {
                    if (viewMonth == YearMonth.from(today)) {
                        runCatching { context.queryUsageReport(1, today) }.getOrNull()
                    } else {
                        null
                    }
                }
                val nightRep: NightReport? = withContext(Dispatchers.IO) {
                    runCatching { queryNightReport(context, 45, finalizeActiveWake = true) }.getOrNull()
                }
                val loadedBundle = CalendarHealthLoader.loadMonth(
                    context = context,
                    viewMonth = viewMonth,
                    todayReport = todayRep,
                    existingNightReport = nightRep,
                    stampedDates = effectiveStamped,
                    forceRefresh = needsForceReload
                )
                monthBundles[viewMonth] = loadedBundle
            } catch (_: Exception) {
                // Keep whatever cached pages exist
            } finally {
                loadingMonth = false
            }
        }

        // Silently pre-warm adjacent months (prev 1, prev 2, next 1) off the main thread and only
        // commit to SnapshotStateMap once the pager is idle so swipes never suffer preload composition spikes.
        val adjacentMonths = buildList {
            add(viewMonth.minusMonths(1))
            if (viewMonth < currentYearMonth) add(viewMonth.plusMonths(1))
            add(viewMonth.minusMonths(2))
        }
        adjacentMonths.forEach { adjMonth ->
            val existingAdj = monthBundles[adjMonth]
                ?: CalendarHealthLoader.getCachedMonth(adjMonth, today, effectiveStamped)
            if (existingAdj != null) {
                if (monthBundles[adjMonth] != existingAdj) {
                    snapshotFlow { calendarPagerState.isScrollInProgress }.first { !it }
                    monthBundles[adjMonth] = existingAdj
                }
            } else {
                val preloadedAdj = runCatching {
                    withContext(Dispatchers.IO) {
                        val adjTodayRep = if (adjMonth == currentYearMonth) {
                            runCatching { context.queryUsageReport(1, today) }.getOrNull()
                        } else {
                            null
                        }
                        val adjNightRep = runCatching { queryNightReport(context, 45, finalizeActiveWake = true) }.getOrNull()
                        CalendarHealthLoader.loadMonth(
                            context = context,
                            viewMonth = adjMonth,
                            todayReport = adjTodayRep,
                            existingNightReport = adjNightRep,
                            stampedDates = effectiveStamped,
                            forceRefresh = false
                        )
                    }
                }.getOrNull()
                if (preloadedAdj != null) {
                    snapshotFlow { calendarPagerState.isScrollInProgress }.first { !it }
                    monthBundles[adjMonth] = preloadedAdj
                }
            }
        }
    }

    LaunchedEffect(detailDialogDate, today) {
        val target = detailDialogDate
        if (target == null) {
            dialogDayReport = null
            loadingDialogDayReport = false
            return@LaunchedEffect
        }
        loadingDialogDayReport = true
        dialogDayReport = null
        try {
            dialogDayReport = withContext(Dispatchers.IO) {
                val boundaryDate = AccountDataBoundaryStore.getFreshStartDate(context)
                val archived = MonthlyUsageArchiveStore.buildArchivedDayReport(context, target)
                if (AccountDataBoundaryStore.isDateBeforeBoundary(target, boundaryDate)) {
                    // Never pull pre-deletion Android OS UsageEvents for dates before fresh-start boundary
                    archived
                } else {
                    val live = runCatching { context.queryUsageReport(1, target) }.getOrNull()
                    val archivedTotal = archived?.total ?: 0.0
                    val liveTotal = live?.total ?: 0.0
                    val hasLive = live != null && (liveTotal > 0.0 || live.values.any { it > 0.0 })
                    if (hasLive && (target == today || archived == null || liveTotal + 1.0 >= archivedTotal)) {
                        runCatching { MonthlyUsageArchiveStore.upsertDayHourlyAndApps(context, target, live) }
                        live
                    } else {
                        archived ?: live
                    }
                }
            }
        } catch (_: Exception) {
            dialogDayReport = null
        } finally {
            loadingDialogDayReport = false
        }
    }

    if (showGradeHelpDialog) {
        HealthStampHelpDialog(onDismiss = { showGradeHelpDialog = false })
    }

    detailDialogDate?.let { dialogDate ->
        val dialogYearMonth = YearMonth.from(dialogDate)
        val dialogMonthBundle = monthBundles[dialogYearMonth]
            ?: CalendarHealthLoader.getCachedMonth(dialogYearMonth, today, stampedDates)
            ?: monthBundle
        CalendarDayDetailDialog(
            date = dialogDate,
            today = today,
            assessment = dialogMonthBundle?.assessments?.get(dialogDate),
            facts = dialogMonthBundle?.facts?.get(dialogDate),
            baselineBedtimeMin = dialogMonthBundle?.baselineBedtimeMinute,
            loadingMonth = loadingMonth,
            dayReport = dialogDayReport,
            loadingDayReport = loadingDialogDayReport,
            slamKey = slamKey,
            onReplayStampSlam = { assessment ->
                detailDialogDate = null
                slamKey++
                launchRitual(
                    StampRitualRequest(
                        date = assessment.date,
                        tier = assessment.tier,
                        score = assessment.score,
                        headline = assessment.headline,
                        isMorningAuto = false,
                        isTestPreview = false,
                        isReplay = true,
                        character = DailyStampPrefs.getSelectedCharacter(context),
                        sourceCellBounds = resolveCellBounds(assessment.date)
                    )
                )
            },
            onDismiss = { detailDialogDate = null }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPlaced { localRootCoordsRef[0] = it }
    ) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Seasonal 3D Signboard Header ("테두리" left, illustrated signboard center, "?" right)
        item(key = "header_title", contentType = "header_title") {
            val activeBorderAccent = stampBorderAccentColor(inkStyleState.selectedStyle)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
            ) {
                ItvTactileButton(
                    onClick = { showInkStyleDialog = true },
                    shape = RoundedCornerShape(999.dp),
                    containerColor = if (isDark) Color(0xFF28362B) else Color.White,
                    borderColor = ItvInkBorder,
                    shadowColor = ItvInkShadow,
                    borderWidth = 1.4.dp,
                    shadowOffsetX = 1.dp,
                    shadowOffsetY = 2.dp,
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    Row(
                        modifier = Modifier
                            .itvSeasonalSignboardSurface(
                                accent = SeasonalSurfaceAccent.COMPACT_PILL,
                                cornerRadius = 999.dp
                            )
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(text = inkStyleState.selectedStyle.emoji, fontSize = 11.sp)
                        Text(
                            text = "테두리",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = activeBorderAccent
                        )
                    }
                }
                ItvSeasonalTitleSignboard(
                    title = "건강 사용 캘린더",
                    textSize = 19.5.sp,
                    minWidth = 186.dp,
                    modifier = Modifier.align(Alignment.Center)
                )
                ItvTactileButton(
                    onClick = { showGradeHelpDialog = true },
                    shape = CircleShape,
                    containerColor = if (isDark) Color(0xFF28362B) else Color.White,
                    borderColor = ItvInkBorder,
                    shadowColor = ItvInkShadow,
                    borderWidth = 1.5.dp,
                    shadowOffsetX = 1.dp,
                    shadowOffsetY = 2.dp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(28.dp)
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .itvSeasonalSignboardSurface(
                                accent = SeasonalSurfaceAccent.COMPACT_PILL,
                                cornerRadius = 999.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("?", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ItvGreen)
                    }
                }
            }
        }

        // 2. Streak Bar attached snugly right atop the Calendar Card (roof-top decor moved into the signboard!)
        item(key = "calendar_card", contentType = "calendar_card") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                HealthStampCompactStreakBar(
                    streakSummary = streakSummary,
                    shieldCount = rewardSnapshot.streakShieldCount,
                    onClick = { showStreakDetailDialog = true }
                )
                val isCalendarMotionActive by remember(calendarPagerState, listState) {
                    derivedStateOf { calendarPagerState.isScrollInProgress || listState.isScrollInProgress }
                }
                PauseSeasonalMotionWhileActive(active = isCalendarMotionActive)

                // Commit month state ONLY when the swipe settles so the 420ms glide never triggers
                // mid-animation full-screen recompositions, streak/reward recalculations, or semantics churn.
                LaunchedEffect(calendarPagerState, currentYearMonth) {
                    snapshotFlow { calendarPagerState.settledPage }.collect { page ->
                        val pagedMonth = CalendarMonthPagerPolicy.monthForPage(page, currentYearMonth)
                        if (currentMonthStr != pagedMonth.toString()) {
                            currentMonthStr = pagedMonth.toString()
                            selectedDateStr = if (pagedMonth == currentYearMonth) {
                                today.toString()
                            } else {
                                pagedMonth.atEndOfMonth().toString()
                            }
                        }
                    }
                }

                // Sync programmatic month changes (e.g., external date focus / stamp ritual jump) into pager
                LaunchedEffect(viewMonth, currentYearMonth) {
                    val targetPage = CalendarMonthPagerPolicy.pageForMonth(viewMonth, currentYearMonth)
                    if (calendarPagerState.settledPage != targetPage && !calendarPagerState.isScrollInProgress) {
                        calendarPagerState.scrollToPage(targetPage)
                    }
                }

                val calendarSwipeSpec = remember {
                    tween<Float>(durationMillis = 420, easing = FastOutSlowInEasing)
                }

                ItvTactileCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = ItvCardSurface,
                    contentColor = CardInk,
                    borderColor = ItvInkBorder,
                    shadowColor = ItvInkShadow,
                    borderWidth = 2.dp,
                    shadowOffsetX = 2.dp,
                    shadowOffsetY = 3.5.dp
                ) {
                    // Isolated header banner observes currentPage locally so HorizontalPager & 93 day cells
                    // experience ZERO recomposition while gliding between months.
                    CalendarPagerMonthBanner(
                        pagerState = calendarPagerState,
                        currentYearMonth = currentYearMonth,
                        unclaimedPrevCount = unclaimedPrevCount,
                        unclaimedNextCount = unclaimedNextCount,
                        onPrevClick = {
                            scope.launch {
                                calendarPagerState.animateScrollToPage(
                                    page = (calendarPagerState.currentPage - 1).coerceAtLeast(0),
                                    animationSpec = calendarSwipeSpec
                                )
                            }
                        },
                        onNextClick = {
                            scope.launch {
                                calendarPagerState.animateScrollToPage(
                                    page = (calendarPagerState.currentPage + 1)
                                        .coerceAtMost(CalendarMonthPagerPolicy.LATEST_PAGE_INDEX),
                                    animationSpec = calendarSwipeSpec
                                )
                            }
                        }
                    )

                    // Bottom Tier: Equipped Calendar Paper Theme backdrop + Real 1:1 HorizontalPager Calendar
                    val equippedPaperTheme = LocalCalendarPaperTheme.current
                    // Compute square stamp size once per screen width (eliminates 93 BoxWithConstraints subcompositions!)
                    val screenWidthDp = LocalConfiguration.current.screenWidthDp
                    val calendarStampSize = remember(screenWidthDp) {
                        ((screenWidthDp - 56f) / 7f).coerceIn(28f, 42.5f).dp
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .calendarPaperBackdrop(
                                theme = equippedPaperTheme,
                                isDark = isDark,
                                isCompactPreview = false
                            )
                            .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                    ) {
                        HorizontalPager(
                            state = calendarPagerState,
                            beyondViewportPageCount = 1,
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = calendarPagerState,
                                snapAnimationSpec = calendarSwipeSpec,
                                snapPositionalThreshold = 0.25f
                            ),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            CalendarPagerPageSemanticsGuard(
                                pagerState = calendarPagerState,
                                page = page
                            ) {
                            val pageMonth = CalendarMonthPagerPolicy.monthForPage(page, currentYearMonth)
                            val pageBundle = monthBundles[pageMonth]
                                ?: CalendarHealthLoader.getCachedMonth(pageMonth, today, stampedDates)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (pageBundle == null) {
                                    // Avoid mounting 60fps infinite loader animation on offscreen prefetched pages
                                    if (pageMonth == viewMonth) {
                                        CalendarSleepingPuppyLoader(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(398.dp)
                                        )
                                    } else {
                                        Spacer(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(398.dp)
                                        )
                                    }
                                } else {
                                    val pageCounter = remember(pageMonth, pageBundle, rewardSnapshot) {
                                        val tally = pageBundle.tally
                                        CalendarStreakPolicy.evaluateMonthlyCounter(
                                            yearMonth = pageMonth,
                                            goldCount = tally.goldCount,
                                            silverCount = tally.silverCount,
                                            claimedTiers = rewardSnapshot.claimedTiersFor(pageMonth)
                                        )
                                    }
                                    val pageStreakVisuals = remember(pageMonth, pageBundle, rewardSnapshot, today) {
                                        val mergedTiers = rewardSnapshot.recentDayTiers.toMutableMap()
                                        pageBundle.assessments.forEach { (date, assessment) ->
                                            if (assessment.tier != DailyHealthTier.NO_DATA) {
                                                mergedTiers[date] = assessment.tier
                                            }
                                        }
                                        CalendarStreakPolicy.computeCalendarStreakVisuals(
                                            viewMonth = pageMonth,
                                            dayTiers = mergedTiers,
                                            today = today,
                                            protectedDates = rewardSnapshot.protectedDates
                                        )
                                    }

                                    // Inline Monthly Treasure Chest Progress Bar (replaces 6-tier text legend)
                                    InlineMonthlyTreasureProgressBar(
                                        counter = pageCounter,
                                        preloadedOutlineBitmap = sharedOutlineBitmap,
                                        onChestClick = handleChestClick
                                    )

                                    // Weekdays Row
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .semantics { isTraversalGroup = true },
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { idx, name ->
                                            val color = when (idx) {
                                                0 -> Color(0xFFE53935)
                                                6 -> Color(0xFF1E88E5)
                                                else -> CardSubInk
                                            }
                                            Text(
                                                text = name,
                                                modifier = Modifier.weight(1f),
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = color
                                            )
                                        }
                                    }

                                    // Month Grid (7 columns)
                                    run {
                                        val pageDaysInMonth = pageMonth.lengthOfMonth()
                                        val pageFirstDow = pageMonth.atDay(1).dayOfWeek.value % 7
                                        val totalSlots = pageFirstDow + pageDaysInMonth
                                        val rowsCount = (totalSlots + 6) / 7

                                        // Single stable click handler shared by all 31 day cells so tapping only recomposes affected cells
                                        val onCalendarDayClick = remember(pageMonth, pageBundle, stampedDates, today, selectedStampCharacter) {
                                            { dayNum: Int ->
                                                val date = pageMonth.atDay(dayNum)
                                                val assessment = pageBundle.assessments[date]
                                                val tier = assessment?.tier ?: DailyHealthTier.NO_DATA
                                                val isYesterdayPending = date == today.minusDays(1) &&
                                                    tier != DailyHealthTier.NO_DATA &&
                                                    tier != DailyHealthTier.IN_PROGRESS &&
                                                    date.toString() !in stampedDates
                                                selectedDateStr = date.toString()
                                                if (isYesterdayPending && assessment != null) {
                                                    launchRitual(
                                                        StampRitualRequest(
                                                            date = date,
                                                            tier = assessment.tier,
                                                            score = assessment.score,
                                                            headline = assessment.headline,
                                                            isMorningAuto = false,
                                                            isTestPreview = false,
                                                            character = selectedStampCharacter,
                                                            sourceCellBounds = resolveCellBounds(date)
                                                        )
                                                    )
                                                } else {
                                                    detailDialogDate = date
                                                }
                                            }
                                        }

                                        // Update grid bounds only when this page is the settled page, without reading
                                        // settledPage in Composition so pages never recompose when settling.
                                        Column(
                                            modifier = Modifier.onPlaced { coords ->
                                                if (calendarPagerState.settledPage == page) {
                                                    gridMonthRef[0] = pageMonth
                                                    gridCoordsRef[0] = coords
                                                }
                                            },
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            for (rowIndex in 0 until rowsCount) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .semantics { isTraversalGroup = true },
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    for (colIndex in 0 until 7) {
                                                        val slotIndex = (rowIndex * 7) + colIndex
                                                        val dayNum = slotIndex - pageFirstDow + 1
                                                        if (dayNum in 1..pageDaysInMonth) {
                                                            val date = pageMonth.atDay(dayNum)
                                                            val assessment = pageBundle.assessments[date]
                                                            val tier = assessment?.tier ?: DailyHealthTier.NO_DATA
                                                            val hasData = tier != DailyHealthTier.NO_DATA
                                                            val isYesterdayPendingStamp = date == today.minusDays(1) &&
                                                                hasData &&
                                                                tier != DailyHealthTier.IN_PROGRESS &&
                                                                date.toString() !in stampedDates

                                                            CalendarStampCell(
                                                                day = dayNum,
                                                                dayOfWeek = date.dayOfWeek,
                                                                tier = tier,
                                                                hasData = hasData,
                                                                isToday = date == today,
                                                                isSelected = date == selectedDate,
                                                                isPendingStamp = isYesterdayPendingStamp,
                                                                isShieldProtected = date in rewardSnapshot.protectedDates,
                                                                isLiftedForRitual = activeRitualDate == date || localRitualRequest?.date == date,
                                                                streakVisual = pageStreakVisuals[date],
                                                                preloadedOutlineBitmap = sharedOutlineBitmap,
                                                                stampSize = calendarStampSize,
                                                                onDayClick = onCalendarDayClick,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                        } else {
                                                            Spacer(Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Morning Stamp Prompt if yesterday is finalized and not yet stamped!
                                    val yesterday = today.minusDays(1)
                                    val yesterdayAssessment = pageBundle.assessments[yesterday]
                                    val showYesterdayStampBtn = yesterdayAssessment != null &&
                                        yesterdayAssessment.tier != DailyHealthTier.NO_DATA &&
                                        yesterdayAssessment.tier != DailyHealthTier.IN_PROGRESS &&
                                        yesterday.toString() !in stampedDates

                                    if (showYesterdayStampBtn) {
                                        ItvTactileButton(
                                            onClick = {
                                                selectedDateStr = yesterday.toString()
                                                launchRitual(
                                                    StampRitualRequest(
                                                        date = yesterday,
                                                        tier = yesterdayAssessment.tier,
                                                        score = yesterdayAssessment.score,
                                                        headline = yesterdayAssessment.headline,
                                                        isMorningAuto = false,
                                                        isTestPreview = false,
                                                        character = DailyStampPrefs.getSelectedCharacter(context),
                                                        sourceCellBounds = resolveCellBounds(yesterday)
                                                    )
                                                )
                                            },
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
                                                    .padding(vertical = 11.dp, horizontal = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "🐾 어제(${yesterday.monthValue}/${yesterday.dayOfMonth}) 강아지 도장 쾅! 찍기",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }

                                    // Monthly Stamp Tally Strip
                                    MonthlyStampTallyStrip(
                                        tally = pageBundle.tally,
                                        preloadedOutlineBitmap = sharedOutlineBitmap
                                    )
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
    }

    // Streak & Milestone Detail Dialog (opened from the one-line streak bar above calendar)
    if (showStreakDetailDialog) {
        HealthStampStreakDialog(
            streakSummary = streakSummary,
            shieldCount = rewardSnapshot.streakShieldCount,
            currentPoints = userReward.currentPoints,
            lastAutoProtectedDate = rewardSnapshot.lastAutoProtectedDate,
            lastAutoProtectionSource = rewardSnapshot.lastAutoProtectionSource,
            claimedMilestones = rewardSnapshot.claimedStreakMilestones,
            onDismiss = { showStreakDetailDialog = false }
        )
    }

    // Streak-only Stamp Ink Style Collection & Selection Dialog
    if (showInkStyleDialog) {
        StampInkStyleDialog(
            highestStreak = highestStreakForInk,
            selectedStyle = inkStyleState.selectedStyle,
            unlockedStyleIds = inkStyleState.unlockedStyleIds,
            isTestPreview = false,
            character = selectedStampCharacter,
            preloadedOutlineBitmap = sharedOutlineBitmap,
            onSelectStyle = { style ->
                val applied = StampInkStyleStore.selectStyle(
                    context = context,
                    style = style,
                    highestStreak = highestStreakForInk
                )
                if (applied) {
                    com.example.itv.presentation.components.ItvToast.success(
                        context,
                        com.example.itv.presentation.components.ItvFeedbackCopy.stampStyleEquipped(style.title)
                    )
                }
            },
            onDismiss = { showInkStyleDialog = false }
        )
    }

    // Monthly Treasure Chest Opening Overlay (Puppy brings unique Bronze/Silver/Gold key in mouth!)
    chestOpeningRequest?.let { req ->
        MonthlyChestOpeningOverlay(
            request = req,
            character = selectedStampCharacter,
            onDismiss = { chestOpeningRequest = null }
        )
    }

    // Fallback local ritual overlay if hosted outside ItvMainScreen
    localRitualRequest?.let { req ->
        val friendSyncNotified = remember(req) { mutableStateOf(false) }
        fun commitLocalStampIfNeeded(): StampStreakGrantResult? {
            if (!req.isTestPreview) {
                markDateStamped(req.date)
                if (!req.isReplay) {
                    CalendarRewardStore.recordFinalizedStampTier(
                        context = context,
                        date = req.date,
                        tier = req.tier,
                        today = today
                    )
                    val granted = CalendarRewardStore.grantMorningStampStreakRewards(
                        context = context,
                        date = req.date,
                        tier = req.tier,
                        today = today
                    )
                    if (granted != null) {
                        localRitualStreakGrant = granted
                    }
                    if (!friendSyncNotified.value) {
                        friendSyncNotified.value = true
                        scope.launch {
                            FriendStreakRepository.notifyMorningStamp(
                                context = context,
                                currentUser = AuthComposition.authRepository.currentUser.value,
                                date = req.date,
                                tier = req.tier
                            )
                        }
                    }
                }
            }
            return localRitualStreakGrant
        }

        DailyStampRitualOverlay(
            request = req,
            overlayRootBounds = localRootCoordsRef[0].liveBounds(),
            resolveCellBounds = ::resolveCellBounds,
            streakGrantResult = localRitualStreakGrant,
            onStampCommitted = {
                commitLocalStampIfNeeded()
            },
            onResolveStreakProtection = { prompt, confirmProtect ->
                if (!confirmProtect) {
                    null
                } else {
                    val applied = CalendarRewardStore.applyManualStreakProtection(
                        context = context,
                        date = prompt.date
                    )
                    if (applied != null) {
                        slamKey++
                        val feedback = com.example.itv.presentation.components.ItvFeedbackCopy.streakProtected(
                            source = applied,
                            priorStreak = prompt.priorStreak,
                            pointCost = prompt.pointCost
                        )
                        com.example.itv.presentation.components.ItvToast.success(
                            context,
                            feedback
                        )
                    }
                    applied
                }
            },
            onFinished = {
                val grant = commitLocalStampIfNeeded()
                localRitualRequest = null
                localRitualStreakGrant = null
                if (grant != null && grant.unlockedMilestones.isNotEmpty()) {
                    localMilestoneCelebration = grant
                }
            }
        )
    }

    localMilestoneCelebration?.let { grant ->
        StreakMilestoneCelebrationDialog(
            grant = grant,
            onOpenInkStyles = {
                localMilestoneCelebration = null
                showInkStyleDialog = true
            },
            onDismiss = { localMilestoneCelebration = null }
        )
    }
    }
}

/**
 * Prunes accessibility semantics on offscreen prefetched pager pages and during active month
 * swipes so Compose's `boundsUpdatesEventLoop` & `subtreeSortedByGeometryGrouping` only inspect
 * the settled visible month instead of 300+ offscreen/moving day nodes.
 */
@Composable
private fun CalendarPagerPageSemanticsGuard(
    pagerState: PagerState,
    page: Int,
    content: @Composable () -> Unit
) {
    val suppressSemantics by remember(pagerState, page) {
        derivedStateOf { pagerState.isScrollInProgress || pagerState.settledPage != page }
    }
    Box(
        modifier = if (suppressSemantics) Modifier.clearAndSetSemantics {} else Modifier
    ) {
        content()
    }
}

/**
 * 캘린더 상단 월 제목 및 이전/다음 달 버튼 배너.
 * `pagerState.currentPage` 읽기를 이 스코프로 격리해 월 스와이프 중 본문/캘린더 셀의 재구성을 막습니다.
 */
@Composable
private fun CalendarPagerMonthBanner(
    pagerState: PagerState,
    currentYearMonth: YearMonth,
    unclaimedPrevCount: Int,
    unclaimedNextCount: Int,
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit
) {
    val canGoPrev by remember(pagerState) {
        derivedStateOf { pagerState.currentPage > 0 }
    }
    val canGoNext by remember(pagerState) {
        derivedStateOf { pagerState.currentPage < CalendarMonthPagerPolicy.LATEST_PAGE_INDEX }
    }
    val headerMonth by remember(pagerState, currentYearMonth) {
        derivedStateOf {
            CalendarMonthPagerPolicy.monthForPage(pagerState.currentPage, currentYearMonth)
        }
    }

    ItvSeasonalCalendarBanner {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarMonthNavButton(
                symbol = "‹",
                enabled = canGoPrev,
                unclaimedCount = unclaimedPrevCount,
                onClick = { if (canGoPrev) onPrevClick() }
            )
            Text(
                text = "${headerMonth.year}년 ${headerMonth.monthValue}월",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CardInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            CalendarMonthNavButton(
                symbol = "›",
                enabled = canGoNext,
                unclaimedCount = if (canGoNext) unclaimedNextCount else 0,
                onClick = { if (canGoNext) onNextClick() }
            )
        }
    }
}

/**
 * 캘린더 이전 달(`‹`) / 다음 달(`›`) 이동 버튼.
 * 해당 방향의 달에 아직 열지 않은 월간 보상 상자가 있으면 우편함 버튼과 동일한 빨간 알림 테두리와 배지가 켜집니다.
 */
@Composable
private fun CalendarMonthNavButton(
    symbol: String,
    enabled: Boolean,
    unclaimedCount: Int,
    onClick: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val hasAlert = enabled && unclaimedCount > 0
    val navBtnBg = if (isDark) Color(0xFF2B3B31) else Color.White
    val alertBg = if (isDark) Color(0xFF472524) else Color(0xFFFFF1EE)
    val alertCrimson = Color(0xFFC8433A)
    val alertArrowColor = if (isDark) Color(0xFFFF8A80) else Color(0xFFB7362D)

    Box(modifier = Modifier.size(34.dp)) {
        ItvTactileButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxSize(),
            shape = CircleShape,
            containerColor = when {
                !enabled -> navBtnBg.copy(alpha = 0.45f)
                hasAlert -> alertBg
                else -> navBtnBg
            },
            borderColor = when {
                !enabled -> ItvLine
                hasAlert -> alertCrimson
                else -> ItvInkBorder
            },
            shadowColor = ItvInkShadow,
            borderWidth = if (hasAlert) 1.7.dp else 1.4.dp,
            shadowOffsetX = 1.dp,
            shadowOffsetY = 1.8.dp
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = symbol,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        !enabled -> CardSubInk.copy(alpha = 0.45f)
                        hasAlert -> alertArrowColor
                        else -> CardInk
                    }
                )
            }
        }
        if (hasAlert) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(17.dp)
                    .background(alertCrimson, CircleShape)
                    .border(1.3.dp, ItvInkBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (unclaimedCount > 9) "9+" else unclaimedCount.toString(),
                    fontSize = 9.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 캘린더 월 전환/로딩 중 표시되는 자는 강아지 애니메이션.
 * 우리 캐릭터가 웅크려 자는 동안 숨결에 맞춰 코에서 투명한 공깃방울이 부풀었다 줄어들고
 * 머리 위로 `Zzz`와 `로딩 중....` 표시가 부드럽게 이어집니다.
 */
@Composable
private fun CalendarSleepingPuppyLoader(
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val transition = rememberInfiniteTransition(label = "calendar_sleeping_puppy_loader")
    val breathPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 920, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath_phase"
    )
    val zzzPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "zzz_phase"
    )
    val dotPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 920, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loading_dot_phase"
    )
    val dotCount = (dotPhase.toInt() % 4) + 1
    val dotsText = ".".repeat(dotCount)
    val zColor = if (isDark) Color(0xFFA9D8FF) else Color(0xFF4F82A8)
    val cushionInner = if (isDark) Color(0xFF2F3E35) else Color(0xFFF3ECE0)
    val cushionRim = if (isDark) Color(0xFF44594C) else Color(0xFFE0D2BD)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(188.dp),
            contentAlignment = Alignment.Center
        ) {
            // Soft cozy nap shadow & cushion under the sleeping puppy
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

            // Official ITV sleeping puppy sprite with subtle calm breathing scale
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

            // Nose air bubble (코 공깃방울) + gently drifting Zzz overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // 1) Translucent glossy nose air bubble anchored at sleeping puppy's nose (256/400, 333/400)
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

                // Soft shadow under the bubble
                drawOval(
                    color = Color(0xFF1F2B38).copy(alpha = 0.12f * (0.4f + 0.6f * breathPhase)),
                    topLeft = Offset(bubbleCenter.x - rx * 0.72f, bubbleCenter.y + ry * 0.86f),
                    size = Size(rx * 1.44f, ry * 0.42f)
                )

                // Translucent sky-blue bubble fill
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

                // Crisp storybook outline
                drawOval(
                    color = Color(0xFF427399).copy(alpha = 0.78f),
                    topLeft = Offset(bubbleCenter.x - rx, bubbleCenter.y - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Glossy curved specular highlight + tiny secondary shine dot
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

                // 2) Floating Z / z sleep marks drifting softly above the puppy's head
                val zSpecs = listOf(
                    Triple(0.00f, w * 0.052f, 0.0f),
                    Triple(0.33f, w * 0.068f, 0.04f),
                    Triple(0.66f, w * 0.082f, 0.08f)
                )
                zSpecs.forEach { (phaseOffset, zSize, xShiftRatio) ->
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
                    val zPath = Path().apply {
                        moveTo(zx - half, zy - half)
                        lineTo(zx + half, zy - half)
                        lineTo(zx - half, zy + half)
                        lineTo(zx + half, zy + half)
                    }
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

        Spacer(Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = "로딩 중",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = CardInk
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

@Composable
internal fun StampMotionTestBar(
    preloadedOutlineBitmap: ImageBitmap?,
    inkStyleOverride: StampInkStyle? = null,
    onTestTier: (DailyHealthTier) -> Unit
) {
    val isDark = LocalDarkTheme.current
    val testTiers = remember {
        listOf(
            DailyHealthTier.GOLD,
            DailyHealthTier.SILVER,
            DailyHealthTier.BRONZE,
            DailyHealthTier.WARNING,
            DailyHealthTier.CRITICAL
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine.copy(alpha = if (isDark) 0.55f else 0.75f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (inkStyleOverride != null) {
                        "🐾 도장 표정 미리보기 · ${inkStyleOverride.emoji} ${inkStyleOverride.title}"
                    } else {
                        "🐾 도장 표정 미리보기"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = CardInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "표정을 눌러 쾅! 연출 보기",
                    fontSize = 10.sp,
                    color = CardSubInk
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                testTiers.forEach { tier ->
                    val ink = stampInkColor(tier, inkStyleOverride = inkStyleOverride)
                    Surface(
                        onClick = { onTestTier(tier) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = ink.copy(alpha = if (isDark) 0.16f else 0.09f),
                        border = BorderStroke(1.dp, ink.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            DailyHealthStampBadge(
                                tier = tier,
                                size = 26.dp,
                                preloadedOutlineBitmap = preloadedOutlineBitmap,
                                inkStyleOverride = inkStyleOverride
                            )
                            Text(
                                text = tier.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ink,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}


private val CalendarCellShape = RoundedCornerShape(10.dp)

private object CalendarRibbonBitmapCache {
    private val cache = LruCache<String, ImageBitmap>(24)
    private val drawScope = CanvasDrawScope()

    fun getOrCreate(
        key: String,
        widthPx: Int,
        heightPx: Int,
        density: androidx.compose.ui.unit.Density,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        render: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit
    ): ImageBitmap? {
        if (widthPx !in 1..512 || heightPx !in 1..512) return null
        cache.get(key)?.let { return it }
        return runCatching {
            val bitmap = ImageBitmap(widthPx, heightPx, ImageBitmapConfig.Argb8888)
            drawScope.draw(
                density = density,
                layoutDirection = layoutDirection,
                canvas = ComposeCanvas(bitmap),
                size = Size(widthPx.toFloat(), heightPx.toFloat()),
                block = render
            )
            cache.put(key, bitmap)
            bitmap
        }.getOrNull()
    }
}

@Composable
private fun CalendarStampCell(
    day: Int,
    dayOfWeek: DayOfWeek,
    tier: DailyHealthTier,
    hasData: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    isPendingStamp: Boolean,
    isShieldProtected: Boolean = false,
    isLiftedForRitual: Boolean = false,
    streakVisual: CalendarDayStreakVisual? = null,
    preloadedOutlineBitmap: ImageBitmap? = null,
    stampSize: Dp = 42.dp,
    onDayClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val hasRibbon = streakVisual?.hasRibbon == true

    val ribbonBaseColor = remember(streakVisual?.flameStage, streakVisual?.isShieldBridge, isDark) {
        when {
            streakVisual == null -> Color.Transparent
            streakVisual.isShieldBridge -> Color(0xFF3DA9BF)
            else -> when (streakVisual.flameStage) {
                StreakFlameStage.NONE, StreakFlameStage.SPARK, StreakFlameStage.WARM ->
                    if (isDark) Color(0xFFF5A623) else Color(0xFFF59E0B)
                StreakFlameStage.GOLDEN ->
                    if (isDark) Color(0xFFFF8836) else Color(0xFFEA580C)
                StreakFlameStage.BLUE ->
                    if (isDark) Color(0xFF5CA9FF) else Color(0xFF2563EB)
                StreakFlameStage.CROWN ->
                    if (isDark) Color(0xFFC285FF) else Color(0xFF9E58D6)
            }
        }
    }

    val cellBackground = when {
        isSelected -> ItvGreen
        hasRibbon -> Color.Transparent
        hasData -> if (isDark) Color(0xFF26352C) else Color(0xFFF8F5EF)
        else -> Color.Transparent
    }

    val textColor = when {
        isSelected -> Color.White
        hasData -> when (dayOfWeek) {
            DayOfWeek.SUNDAY -> Color(0xFFE53935)
            DayOfWeek.SATURDAY -> Color(0xFF1E88E5)
            else -> CardInk
        }
        else -> CardSubInk.copy(alpha = 0.34f)
    }

    val borderWidth = when {
        isSelected -> 1.6.dp
        isPendingStamp -> 1.6.dp
        isToday -> 1.5.dp
        hasRibbon -> 0.dp
        isShieldProtected -> 1.2.dp
        hasData -> 0.9.dp
        else -> 0.dp
    }
    val borderColor = when {
        isSelected -> ItvGreen
        isPendingStamp -> Color(0xFFF59E0B)
        isToday -> ItvGreen
        hasRibbon -> Color.Transparent
        isShieldProtected -> Color(0xFFC98A42)
        hasData -> if (isDark) Color(0xFF40594A) else Color(0xFFD6CEC0)
        else -> Color.Transparent
    }

    // Subtle organic rubber-stamp tilt (-5° to +5°) deterministic per day
    val tilt = remember(day) { ((day * 7) % 11 - 5).toFloat() }

    Box(
        modifier = modifier
            .height(58.dp)
            .drawWithCache {
                if (streakVisual == null || !streakVisual.hasRibbon) {
                    return@drawWithCache onDrawBehind {}
                }
                val active = streakVisual.isCurrentActiveRun
                val fillAlpha = when {
                    streakVisual.isShieldBridge -> if (active) (if (isDark) 0.28f else 0.20f) else (if (isDark) 0.14f else 0.10f)
                    active -> if (isDark) 0.28f else 0.21f
                    else -> if (isDark) 0.14f else 0.10f
                }
                val strokeAlpha = if (active) 0.70f else 0.30f
                val leftX = if (streakVisual.connectsLeft) 0f else 1.5.dp.toPx()
                val rightInset = if (streakVisual.connectsRight) 0f else 1.5.dp.toPx()
                val topY = 1.dp.toPx()
                val bottomY = size.height - 1.dp.toPx()
                val rightX = size.width - rightInset
                val r = 10.dp.toPx()
                val leftCorner = if (streakVisual.connectsLeft) CornerRadius.Zero else CornerRadius(r, r)
                val rightCorner = if (streakVisual.connectsRight) CornerRadius.Zero else CornerRadius(r, r)

                val ribbonPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = leftX,
                            top = topY,
                            right = rightX,
                            bottom = bottomY,
                            topLeftCornerRadius = leftCorner,
                            topRightCornerRadius = rightCorner,
                            bottomRightCornerRadius = rightCorner,
                            bottomLeftCornerRadius = leftCorner
                        )
                    )
                }
                val fillColor = ribbonBaseColor.copy(alpha = fillAlpha)
                val strokePx = if (active) 1.25.dp.toPx() else 0.9.dp.toPx()
                val strokeColor = ribbonBaseColor.copy(alpha = strokeAlpha)
                val strokeStyle = Stroke(width = strokePx)
                val topStart = if (streakVisual.connectsLeft) leftX else leftX + r
                val topEnd = if (streakVisual.connectsRight) rightX else rightX - r
                val leftCap = if (!streakVisual.connectsLeft) {
                    Path().apply {
                        moveTo(leftX + r, topY)
                        arcTo(
                            rect = Rect(leftX, topY, leftX + r * 2f, topY + r * 2f),
                            startAngleDegrees = 270f,
                            sweepAngleDegrees = -90f,
                            forceMoveTo = false
                        )
                        lineTo(leftX, bottomY - r)
                        arcTo(
                            rect = Rect(leftX, bottomY - r * 2f, leftX + r * 2f, bottomY),
                            startAngleDegrees = 180f,
                            sweepAngleDegrees = -90f,
                            forceMoveTo = false
                        )
                    }
                } else null
                val rightCap = if (!streakVisual.connectsRight) {
                    Path().apply {
                        moveTo(rightX - r, topY)
                        arcTo(
                            rect = Rect(rightX - r * 2f, topY, rightX, topY + r * 2f),
                            startAngleDegrees = 270f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false
                        )
                        lineTo(rightX, bottomY - r)
                        arcTo(
                            rect = Rect(rightX - r * 2f, bottomY - r * 2f, rightX, bottomY),
                            startAngleDegrees = 0f,
                            sweepAngleDegrees = 90f,
                            forceMoveTo = false
                        )
                    }
                } else null

                val renderRibbon: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                    drawPath(path = ribbonPath, color = fillColor)
                    drawLine(strokeColor, Offset(topStart, topY), Offset(topEnd, topY), strokeWidth = strokePx)
                    drawLine(strokeColor, Offset(topStart, bottomY), Offset(topEnd, bottomY), strokeWidth = strokePx)
                    leftCap?.let { drawPath(it, color = strokeColor, style = strokeStyle) }
                    rightCap?.let { drawPath(it, color = strokeColor, style = strokeStyle) }
                }

                val bw = size.width.roundToInt()
                val bh = size.height.roundToInt()
                val bakedRibbon = CalendarRibbonBitmapCache.getOrCreate(
                    key = "${bw}x${bh}|${streakVisual.connectsLeft}|${streakVisual.connectsRight}|${fillColor.toArgb()}|${strokeColor.toArgb()}|${strokePx.roundToInt()}",
                    widthPx = bw,
                    heightPx = bh,
                    density = this,
                    layoutDirection = layoutDirection,
                    render = renderRibbon
                )
                val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))

                onDrawBehind {
                    if (bakedRibbon != null) {
                        drawImage(image = bakedRibbon, dstSize = dstSize)
                    } else {
                        renderRibbon()
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(1.dp)
                .then(if (isLiftedForRitual) Modifier.graphicsLayer { alpha = 0.16f } else Modifier)
                .then(if (cellBackground != Color.Transparent) Modifier.background(cellBackground, CalendarCellShape) else Modifier)
                .then(if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor, CalendarCellShape) else Modifier)
                .clickable { onDayClick(day) }
                .padding(horizontal = 1.dp)
        ) {
            Text(
                text = day.toString(),
                fontSize = 9.5.sp,
                lineHeight = 10.sp,
                fontWeight = if (hasData || isSelected) FontWeight.Bold else FontWeight.Normal,
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 1.dp)
            )
            if (isShieldProtected) {
                DogChewIcon(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 1.dp, end = 1.dp)
                        .size(12.dp)
                )
            } else if (streakVisual?.showFlameBadge == true) {
                val badgeAlpha = if (streakVisual.isCurrentActiveRun) 1f else 0.62f
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 1.dp, end = 1.dp)
                        .then(
                            if (badgeAlpha < 1f) {
                                Modifier.graphicsLayer {
                                    alpha = badgeAlpha
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                            } else {
                                Modifier
                            }
                        )
                        .then(
                            if (streakVisual.isMilestoneDay) {
                                Modifier
                                    .size(13.dp)
                                    .background(ribbonBaseColor.copy(alpha = 0.24f), CircleShape)
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "🔥",
                        fontSize = if (streakVisual.isCurrentActiveRun) 8.5.sp else 7.5.sp,
                        lineHeight = 9.sp
                    )
                }
            }
            if (isPendingStamp) {
                Text(
                    text = "🐾",
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                )
            } else if (hasData) {
                val stampBottomPad = ((43.dp - stampSize) / 2f).coerceAtLeast(0.5.dp)
                DailyHealthStampBadge(
                    tier = tier,
                    size = stampSize,
                    onSelectedSurface = isSelected,
                    tiltDegrees = tilt,
                    preloadedOutlineBitmap = preloadedOutlineBitmap,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = stampBottomPad)
                )
            }
        }
    }
}

@Composable
private fun MonthlyStampTallyStrip(
    tally: MonthlyHealthTally,
    preloadedOutlineBitmap: ImageBitmap? = null
) {
    val isDark = LocalDarkTheme.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine.copy(alpha = if (isDark) 0.55f else 0.75f))
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tally.yearMonth.monthValue}월 강아지 스탬프 집계",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = CardInk
                )
                if (tally.evaluatedFinalDays > 0) {
                    Text(
                        text = "웃는 날 ${tally.happyRatePercent}% · 평균 ${tally.averageScore}점",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ItvGreen
                    )
                } else {
                    Text(
                        text = "확정된 날이 쌓이면 집계돼요",
                        style = MaterialTheme.typography.labelSmall,
                        color = CardSubInk
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TallyPill(DailyHealthTier.GOLD, tally.goldCount, preloadedOutlineBitmap)
                TallyPill(DailyHealthTier.SILVER, tally.silverCount, preloadedOutlineBitmap)
                TallyPill(DailyHealthTier.BRONZE, tally.bronzeCount, preloadedOutlineBitmap)
                TallyPill(DailyHealthTier.WARNING, tally.warningCount, preloadedOutlineBitmap)
                TallyPill(DailyHealthTier.CRITICAL, tally.criticalCount, preloadedOutlineBitmap)
            }
        }
    }
}

@Composable
private fun TallyPill(
    tier: DailyHealthTier,
    count: Int,
    preloadedOutlineBitmap: ImageBitmap? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        DailyHealthStampBadge(
            tier = tier,
            size = 18.dp,
            preloadedOutlineBitmap = preloadedOutlineBitmap
        )
        Text(
            text = "${count}일",
            fontSize = 11.sp,
            fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
            color = if (count > 0) CardInk else CardSubInk.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun DailyHealthVerdictBanner(
    assessment: DailyHealthAssessment,
    slamKey: Int,
    onReplayStampSlam: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val accentColor = stampInkColor(assessment.tier)

    val bannerBg = when (assessment.tier) {
        DailyHealthTier.GOLD -> if (isDark) Color(0xFF192B20) else Color(0xFFF0FDF4)
        DailyHealthTier.WARNING -> if (isDark) Color(0xFF2B2218) else Color(0xFFFFF7ED)
        DailyHealthTier.CRITICAL -> if (isDark) Color(0xFF2D1B1C) else Color(0xFFFEF2F2)
        else -> if (isDark) Color(0xFF1E2822) else Color.White
    }

    ItvTactileCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        containerColor = bannerBg,
        borderColor = ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = 1.8.dp,
        shadowOffsetX = 1.5.dp,
        shadowOffsetY = 3.5.dp
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Interactive rubber stamp: tap anytime to replay the "쾅!" slam motion!
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = assessment.tier != DailyHealthTier.IN_PROGRESS) {
                            onReplayStampSlam()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    SlammablePuppyStamp(
                        tier = assessment.tier,
                        slamKey = if (assessment.tier == DailyHealthTier.IN_PROGRESS) 0 else slamKey,
                        size = 58.dp,
                        tiltDegrees = -5f
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (assessment.tier == DailyHealthTier.IN_PROGRESS) {
                                "진행 중 · 기상 후 확정"
                            } else {
                                "${assessment.tier.label} 스탬프"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CardInk
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accentColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (assessment.tier == DailyHealthTier.IN_PROGRESS) {
                                    "현재 예상 ${assessment.projectedTier.label} (${assessment.score}점)"
                                } else {
                                    "${assessment.score}점"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (assessment.tier != DailyHealthTier.IN_PROGRESS) {
                        Text(
                            text = "도장을 터치하면 쾅! 찍기 모션을 다시 볼 수 있어요",
                            fontSize = 10.sp,
                            color = CardSubInk.copy(alpha = 0.72f)
                        )
                    }
                }
            }

            // Headline summary in its own bordered box
            if (assessment.headline.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) Color(0xFF151F18) else Color.White.copy(alpha = 0.92f),
                    border = BorderStroke(
                        0.9.dp,
                        accentColor.copy(alpha = if (isDark) 0.32f else 0.24f)
                    )
                ) {
                    Text(
                        text = assessment.headline,
                        style = MaterialTheme.typography.bodySmall,
                        color = CardInk,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            if (assessment.isPartialData) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color(0xFF243028) else Color(0xFFF1F5F9),
                    border = BorderStroke(
                        0.8.dp,
                        if (isDark) ItvLine.copy(alpha = 0.45f) else Color(0xFFCBD5E1)
                    )
                ) {
                    Text(
                        text = "ℹ️ ${assessment.evaluatedAxesCount}/${assessment.totalAxesCount}개 항목 데이터로 가중치를 자동 보정해 판정했어요",
                        fontSize = 11.sp,
                        color = CardSubInk,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            // Praises (Restraint highlights) - boxed section + boxed sentences
            if (assessment.praises.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(13.dp),
                    color = if (isDark) Color(0xFF16271C) else Color(0xFFF2FBF5),
                    border = BorderStroke(
                        1.dp,
                        ItvGreen.copy(alpha = if (isDark) 0.4f else 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = "잘한 점 (절제력)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ItvGreen,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        assessment.praises.forEach { praise ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(9.dp),
                                color = if (isDark) Color(0xFF1D3024) else Color.White,
                                border = BorderStroke(
                                    0.75.dp,
                                    ItvGreen.copy(alpha = if (isDark) 0.28f else 0.2f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text("✓", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ItvGreen)
                                    Text(
                                        text = praise,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CardInk,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Cautions (Overuse / Rhythm risks) - boxed section + boxed sentences
            if (assessment.cautions.isNotEmpty()) {
                val warnColor = if (assessment.tier == DailyHealthTier.CRITICAL) Color(0xFFDC2626) else Color(0xFFD97706)
                val warnSectionBg = when {
                    assessment.tier == DailyHealthTier.CRITICAL ->
                        if (isDark) Color(0xFF2B181A) else Color(0xFFFEF5F5)
                    else ->
                        if (isDark) Color(0xFF292014) else Color(0xFFFFFBF2)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(13.dp),
                    color = warnSectionBg,
                    border = BorderStroke(
                        1.dp,
                        warnColor.copy(alpha = if (isDark) 0.42f else 0.32f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = "아쉬운 점 (과사용·리듬)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = warnColor,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        assessment.cautions.forEach { caution ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(9.dp),
                                color = if (isDark) Color(0xFF241D18) else Color.White,
                                border = BorderStroke(
                                    0.75.dp,
                                    warnColor.copy(alpha = if (isDark) 0.3f else 0.22f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text("!", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = warnColor)
                                    Text(
                                        text = caution,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CardInk,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyThreeFactsRow(
    facts: DayResolvedFacts,
    baselineBedtimeMin: Int?
) {
    val isDark = LocalDarkTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Sleep / Bedtime
        val bedStr = facts.bedtimeMinute?.let { formatMinuteOfDay(it) } ?: "--:--"
        val bedSub = when {
            facts.sleepDurationMinutes != null -> {
                val h = (facts.sleepDurationMinutes / 60).toInt()
                val m = (facts.sleepDurationMinutes % 60).toInt()
                "${h}시간 ${m}분"
            }
            baselineBedtimeMin != null && facts.bedtimeMinute != null -> "평소 ${formatMinuteOfDay(baselineBedtimeMin)}"
            else -> "야간 기록"
        }
        CompactFactCard(
            emoji = "🛏️",
            label = "취침 시각",
            value = bedStr,
            sub = bedSub,
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )

        // 2. Shortform
        val sfVal = if (facts.shortformMs > 0L) formatShortDuration(facts.shortformMs) else "0분"
        val sfSub = when {
            facts.shortformAvgSessionMs != null && facts.shortformAvgSessionMs > 0L ->
                "세션 ${formatShortDuration(facts.shortformAvgSessionMs)}"
            facts.shortformSwipes > 0L -> "${facts.shortformSwipes}회 넘김"
            else -> "클린"
        }
        CompactFactCard(
            emoji = "🎬",
            label = "숏폼",
            value = sfVal,
            sub = sfSub,
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )

        // 3. Total Phone & Session
        val phoneVal = formatShortDuration(facts.totalPhoneMs)
        val phoneSub = facts.phoneAvgSessionMs?.let { "평균 ${formatShortDuration(it)}" } ?: "총 사용"
        CompactFactCard(
            emoji = "⏱️",
            label = "스마트폰",
            value = phoneVal,
            sub = phoneSub,
            isDark = isDark,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CompactFactCard(
    emoji: String,
    label: String,
    value: String,
    sub: String,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color(0xFF1E2822) else Color.White,
        border = BorderStroke(0.9.dp, if (isDark) ItvLine.copy(alpha = 0.4f) else ItvLine)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "$emoji $label",
                fontSize = 11.sp,
                color = CardSubInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = CardInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                fontSize = 10.sp,
                color = CardSubInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FourAxesBreakdownCard(
    axes: List<HealthAxisScore>,
    dismissPenaltyPoints: Int = 0,
    penalizedDismissCount: Int = 0
) {
    val isDark = LocalDarkTheme.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) Color(0xFF1E2822) else Color.White,
        border = BorderStroke(1.dp, if (isDark) ItvLine.copy(alpha = 0.4f) else ItvLine)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "🔍 ITV 종합 맥락 분석",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = CardInk
            )

            axes.forEach { axis ->
                val scoreColor = when {
                    !axis.available -> CardSubInk.copy(alpha = 0.6f)
                    axis.score >= 80 -> ItvGreen
                    axis.score >= 55 -> Color(0xFFD97706)
                    else -> Color(0xFFDC2626)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) Color(0xFF172019) else Color(0xFFF7F4EE),
                    border = BorderStroke(
                        0.9.dp,
                        if (isDark) ItvLine.copy(alpha = 0.4f) else ItvLine.copy(alpha = 0.85f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = axis.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (axis.available) CardInk else CardSubInk.copy(alpha = 0.6f)
                                )
                                if (axis.available) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isDark) Color(0xFF243127) else Color(0xFFEFEAE0)
                                    ) {
                                        Text(
                                            text = "비중 ${axis.weightPercent}%",
                                            fontSize = 10.sp,
                                            color = CardSubInk,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = scoreColor.copy(alpha = if (axis.available) 0.13f else 0.08f)
                            ) {
                                Text(
                                    text = if (axis.available) "${axis.score}점" else "미집계",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scoreColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Progress track
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isDark) Color(0xFF2C392F) else Color(0xFFE2E8F0))
                        ) {
                            if (axis.available) {
                                val barColor = when {
                                    axis.score >= 80 -> ItvGreen
                                    axis.score >= 55 -> Color(0xFFF59E0B)
                                    else -> Color(0xFFEF4444)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction = (axis.score / 100f).coerceIn(0.03f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(barColor)
                                )
                            }
                        }

                        HorizontalDivider(
                            color = if (isDark) ItvLine.copy(alpha = 0.25f) else ItvLine.copy(alpha = 0.55f)
                        )

                        Text(
                            text = axis.summary,
                            fontSize = 11.5.sp,
                            color = CardSubInk,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            if (dismissPenaltyPoints > 0) {
                val penaltyRed = Color(0xFFDC2626)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) Color(0xFF2B1C1D) else Color(0xFFFEF2F2),
                    border = BorderStroke(
                        0.9.dp,
                        penaltyRed.copy(alpha = if (isDark) 0.45f else 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "개입 닫기 초과 감점",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CardInk
                                )
                                if (penalizedDismissCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = penaltyRed.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "초과 ${penalizedDismissCount}회",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = penaltyRed,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = penaltyRed.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "-${dismissPenaltyPoints}점",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = penaltyRed,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "하루 무료 닫기 1회를 초과해 오늘 건강 점수와 스탬프에 감점이 반영됐어요.",
                            fontSize = 11.5.sp,
                            color = CardSubInk,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayDetailDialog(
    date: LocalDate,
    today: LocalDate,
    assessment: DailyHealthAssessment?,
    facts: DayResolvedFacts?,
    baselineBedtimeMin: Int?,
    loadingMonth: Boolean,
    dayReport: Report?,
    loadingDayReport: Boolean,
    slamKey: Int,
    onReplayStampSlam: (DailyHealthAssessment) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    var currentTab by remember(date) { mutableStateOf(CalendarDetailTab.COACHING) }
    var selectedHour by remember(date) { mutableStateOf<Int?>(null) }
    var showAllApps by remember(date) { mutableStateOf(false) }

    val dayOfWeekName = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREA)
    val isDateToday = date == today
    val isRestDay = facts?.isRestDay
        ?: (date.dayOfWeek in listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
    val dayTypeLabel = if (isRestDay) "🌿 쉬는 날" else "💼 일과 날"
    val hasData = assessment != null && assessment.tier != DailyHealthTier.NO_DATA

    val context = LocalContext.current
    val dailyApps = remember(dayReport, date) {
        val fromLive = dayReport?.hourlyApps
            ?.asSequence()
            ?.flatten()
            ?.groupBy { it.packageName }
            ?.map { (pkg, list) ->
                AppHourUsage(pkg, list.first().label, list.sumOf { it.minutes })
            }
            ?.sortedByDescending { it.minutes }
            ?.filter { it.minutes >= 1.0 }
            ?.toList()
            .orEmpty()
        fromLive.ifEmpty {
            MonthlyUsageArchiveStore.getArchivedTopApps(context, date)
        }
    }

    PauseSeasonalMotionWhileActive()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ItvTactileCard(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = if (isDark) Color(0xFF0E1410) else Color(0xFFEAE4DA),
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 2.dp,
            shadowOffsetX = 2.5.dp,
            shadowOffsetY = 5.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Date + Today badge + Day type + Close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${date.monthValue}월 ${date.dayOfMonth}일 ($dayOfWeekName)",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = CardInk
                            )
                            if (isDateToday) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = ItvMint,
                                    contentColor = ItvGreen
                                ) {
                                    Text(
                                        "오늘",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = dayTypeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = ItvGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isDark) Color(0xFF28362B) else Color.White,
                        border = BorderStroke(1.dp, if (isDark) ItvLine.copy(alpha = 0.45f) else ItvLine),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("✕", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CardInk)
                        }
                    }
                }

                // 2-Tab Switcher: 건강 리포트 / 시간대별 사용 분포
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalendarDetailTab.entries.forEach { tab ->
                        val isSelected = currentTab == tab
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { currentTab = tab },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) ItvGreen else (if (isDark) Color(0xFF1E2822) else Color.White),
                            border = BorderStroke(
                                width = if (isSelected) 0.dp else 1.dp,
                                color = if (isDark) ItvLine.copy(alpha = 0.4f) else ItvLine
                            )
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) Color.White else CardSubInk,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }

                // Scrollable Body inside Dialog
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .graphicsLayer()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (currentTab) {
                        CalendarDetailTab.COACHING -> {
                            if (loadingMonth && assessment == null) {
                                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp), color = ItvGreen)
                                }
                            } else if (assessment == null || !hasData) {
                                OutlinedCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.outlinedCardColors(containerColor = RecordContentGreen)
                                ) {
                                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (date.isAfter(today)) {
                                                "아직 오지 않은 날짜예요."
                                            } else {
                                                assessment?.headline?.takeIf { it.isNotBlank() }
                                                    ?: "저장된 스마트폰 및 수면 기록이 없는 날입니다."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CardSubInk
                                        )
                                    }
                                }
                            } else {
                                DailyHealthVerdictBanner(
                                    assessment = assessment,
                                    slamKey = slamKey,
                                    onReplayStampSlam = { onReplayStampSlam(assessment) }
                                )
                                if (facts != null) {
                                    KeyThreeFactsRow(
                                        facts = facts,
                                        baselineBedtimeMin = baselineBedtimeMin
                                    )
                                }
                                if (assessment.axes.isNotEmpty()) {
                                    FourAxesBreakdownCard(
                                        axes = assessment.axes,
                                        dismissPenaltyPoints = assessment.dismissPenaltyPoints,
                                        penalizedDismissCount = assessment.penalizedDismissCount
                                    )
                                }
                            }
                        }

                        CalendarDetailTab.HOURLY_AND_APPS -> {
                            if (loadingDayReport && dayReport == null) {
                                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(24.dp), color = ItvGreen)
                                }
                            } else {
                                // 1. Interactive Hourly Bar Chart (tap any bar to inspect apps used in that hour!)
                                InteractiveHourlyDistributionCard(
                                    dayReport = dayReport,
                                    selectedDate = date,
                                    selectedHour = selectedHour,
                                    onSelectHour = { hour ->
                                        selectedHour = if (selectedHour == hour) null else hour
                                    }
                                )

                                // 2. Used Apps below Hourly Distribution (Top 3 by default + "자세히 보기" toggle)
                                AppUsageListCard(
                                    apps = dailyApps,
                                    selectedDate = date,
                                    showAllApps = showAllApps,
                                    onToggleShowAll = { showAllApps = !showAllApps }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveHourlyDistributionCard(
    dayReport: Report?,
    selectedDate: LocalDate,
    selectedHour: Int?,
    onSelectHour: (Int) -> Unit
) {
    val isDark = LocalDarkTheme.current
    val hourlyValues = dayReport?.values ?: List(24) { 0.0 }
    val axisMax = 60.0
    val gridColor = if (isDark) Color(0xFF33473A) else Color(0xFFD9D0C3)
    val selectionBg = ItvGreen.copy(alpha = if (isDark) 0.24f else 0.14f)

    ItvTactileCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        containerColor = ItvCardSurface,
        borderColor = ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = 1.6.dp,
        shadowOffsetX = 1.5.dp,
        shadowOffsetY = 3.dp
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "📊 ${selectedDate.monthValue}월 ${selectedDate.dayOfMonth}일 시간대별 사용 분포",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = CardInk
            )
            Text(
                text = "좌우로 밀어 24시간을 확인하고, 막대를 터치해 시간대별 앱 사용을 확인하세요.",
                style = MaterialTheme.typography.bodySmall,
                color = CardSubInk
            )

            Row(Modifier.fillMaxWidth()) {
                // Fixed Y-axis (0 ~ 60분) matching Records tab
                Column(Modifier.width(34.dp)) {
                    Box(Modifier.height(152.dp).fillMaxWidth()) {
                        for (tick in 0..4) {
                            Text(
                                text = (axisMax * (4 - tick) / 4).roundToLong().toString(),
                                modifier = Modifier.offset(y = (-6 + tick * 38).dp),
                                fontSize = 10.sp,
                                color = CardSubInk
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }

                LazyRow(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = hourlyValues,
                        key = { hour, _ -> hour },
                        contentType = { _, _ -> "hourly_bar" }
                    ) { hour, mins ->
                        val barHeight = (if (mins >= 1.0) (mins.coerceIn(0.0, axisMax) / axisMax * 152.0) else 0.0).toFloat().dp
                        val isLateNight = hour >= 23 || hour <= 4
                        val isBarSelected = selectedHour == hour
                        val barColor = when {
                            mins < 1.0 -> if (isDark) Color(0xFF333E35) else Color(0xFFE2E8F0)
                            isLateNight && mins >= 15.0 -> Color(0xFFF59E0B)
                            else -> ItvGreen
                        }

                        Column(
                            modifier = Modifier
                                .width(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectHour(hour) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(152.dp)
                                    .fillMaxWidth()
                                    .background(if (isBarSelected) selectionBg else Color.Transparent)
                                    .drawWithCache {
                                        val stepPx = 38.dp.toPx()
                                        val strokePx = 1.dp.toPx()
                                        val w = size.width
                                        onDrawBehind {
                                            for (tick in 0..4) {
                                                val y = tick * stepPx
                                                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokePx)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height(barHeight.coerceAtLeast(if (mins > 0.0) 4.dp else 2.dp))
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                                        .background(barColor)
                                )
                                if (mins >= 1.0) {
                                    Text(
                                        text = "${mins.roundToLong()}분",
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .offset(y = -minOf(barHeight.value + 3f, 134f).dp),
                                        fontSize = 10.sp,
                                        fontWeight = if (isBarSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = CardInk,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                            Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${hour}시",
                                    fontSize = 10.sp,
                                    color = if (isBarSelected) ItvGreen else CardSubInk,
                                    fontWeight = if (isBarSelected || mins >= 10.0) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Expanded Hourly App Breakdown (same interactive behavior as Records tab!)
            if (selectedHour != null && selectedHour in hourlyValues.indices) {
                val hourMins = hourlyValues[selectedHour]
                val hourApps = remember(dayReport, selectedHour) {
                    dayReport?.hourlyApps
                        ?.getOrNull(selectedHour)
                        .orEmpty()
                        .filter { it.minutes >= 1.0 }
                        .sortedByDescending { it.minutes }
                }

                HorizontalDivider(color = if (isDark) ItvLine.copy(alpha = 0.35f) else ItvLine)

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDark) Color(0xFF172019) else Color(0xFFF6F2EA),
                    border = BorderStroke(0.8.dp, ItvGreen.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${selectedHour}:00 ~ ${selectedHour + 1}:00",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = CardInk
                                )
                                Text(
                                    text = "사용시간 ${hourlyDuration(hourMins)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ItvGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            TextButton(
                                onClick = { onSelectHour(selectedHour) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("접기", fontSize = 12.sp, color = ItvGreen, fontWeight = FontWeight.Bold)
                            }
                        }

                        ShortformHourPanel(selectedDate.toString(), selectedHour)

                        Text(
                            text = "이 시간대에 사용한 앱",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = CardInk
                        )

                        if (hourApps.isEmpty()) {
                            Text(
                                text = "이 시간대에 확인된 앱 사용 내역이 없습니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CardSubInk
                            )
                        } else {
                            hourApps.forEach { app ->
                                AppUsageRowItem(app = app)
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "막대를 터치하면 그 시간에 사용한 앱과 사용시간이 아래에 표시됩니다.",
                    fontSize = 11.sp,
                    color = CardSubInk
                )
            }
        }
    }
}

private data class CachedAppUiMeta(
    val name: String,
    val icon: ImageBitmap?
)

private object CalendarAppUiCache {
    private val cache = ConcurrentHashMap<String, CachedAppUiMeta>()

    fun getCached(packageName: String): CachedAppUiMeta? = cache[packageName]

    fun loadOrCache(context: android.content.Context, app: AppHourUsage, iconPx: Int): CachedAppUiMeta {
        cache[app.packageName]?.let { return it }
        val pm = context.applicationContext.packageManager
        val name = try {
            val info = pm.getApplicationInfo(app.packageName, 0)
            pm.getApplicationLabel(info).toString()
                .takeIf { it.isNotBlank() && it != app.packageName }
                ?: formatAppName(app.packageName)
        } catch (_: Exception) {
            if (app.label.isNotBlank() && app.label != app.packageName) app.label
            else formatAppName(app.packageName)
        }
        val icon = try {
            val drawable = pm.getApplicationIcon(app.packageName)
            val px = iconPx.coerceIn(32, 128)
            val bmp = createBitmap(px, px, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, px, px)
            drawable.draw(Canvas(bmp))
            bmp.asImageBitmap()
        } catch (_: Exception) {
            null
        }
        val meta = CachedAppUiMeta(name = name, icon = icon)
        cache[app.packageName] = meta
        return meta
    }
}

@Composable
private fun AppUsageRowItem(
    app: AppHourUsage,
    formatHours: Boolean = false
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val iconPx = remember(density) { (32f * density).roundToInt().coerceIn(32, 128) }

    val meta by produceState(
        initialValue = CalendarAppUiCache.getCached(app.packageName),
        key1 = app.packageName
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                CalendarAppUiCache.loadOrCache(context, app, iconPx)
            }
        }
    }

    val displayName = meta?.name ?: if (app.label.isNotBlank() && app.label != app.packageName) {
        app.label
    } else {
        formatAppName(app.packageName)
    }

    val durationText = if (formatHours) {
        val totalMin = app.minutes.roundToLong()
        val h = totalMin / 60L
        val m = totalMin % 60L
        when {
            h > 0L && m > 0L -> "${h}시간 ${m}분"
            h > 0L -> "${h}시간"
            else -> "${m}분"
        }
    } else {
        hourlyDuration(app.minutes)
    }

    val isDark = LocalDarkTheme.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (isDark) Color(0xFF172019) else Color(0xFFF7F4EE),
        border = BorderStroke(
            0.8.dp,
            if (isDark) ItvLine.copy(alpha = 0.35f) else ItvLine.copy(alpha = 0.75f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                val iconBitmap = meta?.icon
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = ItvMint
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("📱", fontSize = 15.sp)
                        }
                    }
                }
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CardInk,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = durationText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ItvGreen
            )
        }
    }
}

@Composable
private fun AppUsageListCard(
    apps: List<AppHourUsage>,
    selectedDate: LocalDate,
    showAllApps: Boolean,
    onToggleShowAll: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val visibleApps = if (showAllApps) apps else apps.take(3)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isDark) Color(0xFF1E2822) else Color.White,
        border = BorderStroke(1.dp, if (isDark) ItvLine.copy(alpha = 0.4f) else ItvLine)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📱 ${selectedDate.monthValue}월 ${selectedDate.dayOfMonth}일 사용 앱",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CardInk
                )
                if (apps.isNotEmpty()) {
                    Text(
                        text = if (showAllApps || apps.size <= 3) "전체 ${apps.size}개" else "상위 3개 / 총 ${apps.size}개",
                        fontSize = 11.sp,
                        color = CardSubInk,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (apps.isEmpty()) {
                Text(
                    "확인된 앱별 상세 사용 기록이 없습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CardSubInk
                )
            } else {
                visibleApps.forEach { app ->
                    AppUsageRowItem(app = app, formatHours = true)
                }

                if (apps.size > 3) {
                    OutlinedButton(
                        onClick = onToggleShowAll,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ItvGreen.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ItvGreen),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text(
                            text = if (showAllApps) "접기 (상위 3개만 보기)" else "자세히 보기 (전체 ${apps.size}개)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthStampHelpDialog(onDismiss: () -> Unit) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "강아지 표정 스탬프 기준",
        iconContent = { PuppyFaceMascot(Modifier.size(26.dp)) },
        subtitle = "4가지 건강 지표를 종합해 매일 표정이 정해져요",
        maxHeight = 640.dp,
        confirmLabel = "확인"
    ) {
        ItvDialogInsetSection(
            title = "종합 평가 항목",
            verticalSpacing = 7.dp
        ) {
            HelpCriterionRow("40%", "수면·취침 절제", "권장 취침 전 2시간 점증 절제 & 수면 리듬", textInk, subInk)
            HelpCriterionRow("30%", "숏폼 탈출·속도", "짧은 세션 탈출 & 무의식 고속 스와이프 방지", textInk, subInk)
            HelpCriterionRow("20%", "세션 건강도", "멍하니 장시간 연속 사용 방지 & 목적성 활용", textInk, subInk)
            HelpCriterionRow("10%", "생활 리듬 균형", "평일·휴일 패턴에 맞춘 균형 있는 사용", textInk, subInk)
        }

        ItvDialogInsetSection(
            title = "5단계 표정 스탬프",
            verticalSpacing = 7.dp
        ) {
            HelpTierRow(DailyHealthTier.GOLD, "해맑음 (84점+)", "취침 전 절제와 숏폼 통제가 완벽한 날", textInk, subInk)
            HelpTierRow(DailyHealthTier.SILVER, "웃음 (74~83점)", "전반적으로 건강하게 잘 관리한 날", textInk, subInk)
            HelpTierRow(DailyHealthTier.BRONZE, "슬픔 (64~73점)", "무난하지만 살짝 아쉬움이 남는 날", textInk, subInk)
            HelpTierRow(DailyHealthTier.WARNING, "화남 (52~63점)", "야간 수면 지연 또는 숏폼·세션 과사용 주의", textInk, subInk)
            HelpTierRow(DailyHealthTier.CRITICAL, "아픔 (~51점)", "수면 지연과 과몰입이 겹친 심각한 날", textInk, subInk)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (isDark) Color(0xFF1F2B24) else Color(0xFFF3EFE6),
            border = BorderStroke(0.9.dp, ItvLine.copy(alpha = 0.7f))
        ) {
            Text(
                text = "※ 오늘 기록은 내일 아침 기상 후 확정되며, 4~5단계(화남·아픔) 날은 휴식 미션 달성으로 표정을 회복할 수 있어요.",
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
                color = subInk,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun HelpCriterionRow(
    weightLabel: String,
    title: String,
    desc: String,
    textInk: Color,
    subInk: Color
) {
    val isDark = LocalDarkTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(7.dp),
            color = if (isDark) Color(0xFF21382B) else Color(0xFFE3F2E8),
            border = BorderStroke(0.8.dp, ItvGreen.copy(alpha = 0.45f))
        ) {
            Text(
                text = weightLabel,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ItvGreen,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = textInk)
            Text(text = desc, fontSize = 11.sp, lineHeight = 15.sp, color = subInk)
        }
    }
}

@Composable
private fun HelpTierRow(
    tier: DailyHealthTier,
    title: String,
    desc: String,
    textInk: Color,
    subInk: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        DailyHealthStampBadge(tier = tier, size = 24.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(text = title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = textInk)
            Text(text = desc, fontSize = 11.sp, lineHeight = 14.5.sp, color = subInk)
        }
    }
}

private fun formatAppName(pkg: String): String {
    return when {
        pkg.contains("youtube") -> "YouTube"
        pkg.contains("instagram") -> "Instagram"
        pkg.contains("kakao") -> "카카오톡"
        pkg.contains("chrome") -> "Chrome"
        pkg.contains("sec.android.app.sbrowser") -> "삼성 인터넷"
        pkg.contains("netflix") -> "Netflix"
        else -> pkg.substringAfterLast(".").replaceFirstChar { it.uppercase() }
    }
}

private fun formatMinuteOfDay(min: Int): String {
    val norm = ((min % 1440) + 1440) % 1440
    val h = norm / 60
    val m = norm % 60
    return String.format(Locale.KOREA, "%02d:%02d", h, m)
}

private fun formatShortDuration(ms: Long): String {
    if (ms <= 0L) return "0분"
    val totalMin = ms / 60_000L
    val h = totalMin / 60L
    val m = totalMin % 60L
    return when {
        h > 0L && m > 0L -> "${h}시간 ${m}분"
        h > 0L -> "${h}시간"
        else -> "${m}분"
    }
}
