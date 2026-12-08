package com.example.itv.presentation.usage

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.itv.composition.queryNightReport
import com.example.itv.domain.records.*
import com.example.itv.infrastructure.sleep.BedtimeMemo
import com.example.itv.infrastructure.sleep.BedtimeMemoStore
import com.example.itv.infrastructure.storage.MonthlyUsageArchiveStore
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvSeasonalCalendarBanner
import com.example.itv.presentation.components.ItvSeasonalTitleSignboard
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.ItvToast
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PauseSeasonalMotionWhileActive
import com.example.itv.presentation.components.PuppyFaceMascot
import com.example.itv.presentation.components.SeasonalSurfaceAccent
import com.example.itv.presentation.components.itvSeasonalSignboardSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.time.*
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds

private val SLEEP_DAYS_OF_WEEK = listOf(
    DayOfWeek.MONDAY to "월",
    DayOfWeek.TUESDAY to "화",
    DayOfWeek.WEDNESDAY to "수",
    DayOfWeek.THURSDAY to "목",
    DayOfWeek.FRIDAY to "금",
    DayOfWeek.SATURDAY to "토",
    DayOfWeek.SUNDAY to "일"
)

private fun Context.findHostActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Lightweight in-memory snapshot cache for the Sleep tab so switching tabs renders instantaneously
 * without blocking on UsageStatsManager/Room IO or re-measuring from empty state.
 */
private object SleepTabMemoryCache {
    @Volatile var nightReport: NightReport? = null
    @Volatile var archivedRecords: List<ArchivedSleepRecord> = emptyList()
    @Volatile var confirmations: Map<String, SleepConfirmation> = emptyMap()
    @Volatile var customBedtimeMinuteOfDay: Int? = null
    @Volatile var bedtimeGoalMinuteOfDay: Int? = null
    @Volatile var loadedAtElapsedMs: Long = 0L

    fun isFresh(nowElapsed: Long = SystemClock.elapsedRealtime()): Boolean =
        nightReport != null && (nowElapsed - loadedAtElapsedMs) in 0L..30_000L

    fun invalidate() {
        loadedAtElapsedMs = 0L
    }
}

private data class QuadrupleSleepLoad(
    val archived: List<ArchivedSleepRecord>,
    val confirmations: Map<String, SleepConfirmation>,
    val customBedtimeMinute: Int?,
    val bedtimeGoalMinute: Int?
)

internal fun invalidateSleepTabMemoryCache() {
    SleepTabMemoryCache.invalidate()
}

private fun applyPlausibilityRanking(
    merged: MergedSleepData,
    weeklyProfile: SleepSummaryPolicy.WeeklySleepProfile?,
    zone: ZoneId
): MergedSleepData {
    if (merged.segments.isEmpty()) return merged
    val candidatesByDate = merged.candidates.groupBy { it.wakeDate }
    val reRankedSegments = merged.segments.map { seg ->
        val dayCands = candidatesByDate[seg.wakeDate].orEmpty()
        if (dayCands.size <= 1) {
            seg
        } else {
            val ref = SleepPlausibilityPolicy.referenceForWakeDate(seg.wakeDate, weeklyProfile)
            SleepPlausibilityPolicy.selectMainSegment(dayCands, zone, ref) ?: seg
        }
    }
    return merged.copy(segments = reRankedSegments)
}

/**
 * Summary payload for an unconfirmed night whose sleep candidates could not be auto-selected.
 */
internal data class AmbiguousSleepPromptData(
    val nightDate: LocalDate,
    val wakeDate: LocalDate,
    val zone: ZoneId,
    val rankedCandidates: List<ScoredSleepCandidate>,
    val hasPersonalProfile: Boolean
)

/**
 * Dedicated Sleep tab ("취침") organized onto a single non-scrollable screen:
 * 1. Today's bedtime guide (추정 취침, 기상 기준 권장 취침, 예상 기상 시각, 평소 평균)
 * 2. Compact 7-day weekly wake & sleep rhythm (월~일, zero horizontal scroll)
 * 3. Contextual ambiguous-sleep banner when auto-selection could not decide
 * 4. On-demand "수면 기록 보기" entry card opening the full monthly chart & 24h clock modal
 */
@Composable
internal fun SleepEstimationTabContent(
    modifier: Modifier = Modifier,
    isTabActive: Boolean = true,
    refreshTrigger: Int = 0,
    onOpenAmbiguousSleep: (AmbiguousSleepPromptData) -> Unit = {},
    onSleepDataChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current
    val inkColor = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val cardContentColor = if (isDark) Color(0xFFE6EFE8) else Color(0xFF241E19)
    val titleGreen = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332)
    val accentGreen = if (isDark) Color(0xFF5ED38C) else Color(0xFF2D6A4F)
    val mutedText = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)

    var nights by remember { mutableStateOf(SleepTabMemoryCache.nightReport) }
    var archivedRecords by remember { mutableStateOf(SleepTabMemoryCache.archivedRecords) }
    var confirmations by remember { mutableStateOf(SleepTabMemoryCache.confirmations) }
    var customBedtimeMinuteOfDay by remember { mutableStateOf(SleepTabMemoryCache.customBedtimeMinuteOfDay) }
    var bedtimeGoalMinuteOfDay by remember { mutableStateOf(SleepTabMemoryCache.bedtimeGoalMinuteOfDay) }
    var nightError by remember { mutableStateOf<String?>(null) }
    var summaryError by remember { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var forceReloadTick by remember { mutableIntStateOf(0) }
    var memoRevision by remember { mutableIntStateOf(0) }
    var showOverviewHelp by remember { mutableStateOf(false) }
    var showRhythmHelp by remember { mutableStateOf(false) }
    var showRecordsModal by rememberSaveable { mutableStateOf(false) }
    var showBedtimeMemoDialog by rememberSaveable { mutableStateOf(false) }

    val memoStore = remember(context) { BedtimeMemoStore.getInstance(context) }
    val pendingBedtimeMemo: BedtimeMemo? = remember(isTabActive, revision, memoRevision) {
        memoStore.getPendingMemo()
    }

    val today = remember(revision) { LocalDate.now() }
    val currentMonth = remember(today) { YearMonth.from(today) }
    var selectedMonthStr by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    val viewMonth = remember(selectedMonthStr, currentMonth) {
        runCatching { YearMonth.parse(selectedMonthStr) }.getOrDefault(currentMonth)
    }

    val confirmationService = remember(context) { com.example.itv.composition.sleepConfirmationService(context) }

    val owner = context.findHostActivity()
    LaunchedEffect(owner, isTabActive) {
        if (!isTabActive) return@LaunchedEffect
        val host = owner ?: return@LaunchedEffect
        host.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!SleepTabMemoryCache.isFresh()) {
                revision++
            }
            while (isActive) {
                delay(60.seconds)
                revision++
            }
        }
    }

    LaunchedEffect(revision, forceReloadTick, refreshTrigger, viewMonth) {
        val mustFetchNights = nights == null || forceReloadTick > 0 || refreshTrigger > 0 || !SleepTabMemoryCache.isFresh()
        var currentNights = nights
        if (mustFetchNights) {
            nightError = null
            try {
                val loadedNights = withContext(Dispatchers.IO) {
                    val raw = queryNightReport(context, 0, finalizeActiveWake = true)
                    val boundaryMs = com.example.itv.infrastructure.storage.AccountDataBoundaryStore.getFreshStartEpochMs(context)
                    com.example.itv.infrastructure.storage.AccountDataBoundaryStore.filterNightReport(raw, boundaryMs)
                }
                currentNights = loadedNights
                nights = loadedNights
                SleepTabMemoryCache.nightReport = loadedNights
                SleepTabMemoryCache.loadedAtElapsedMs = SystemClock.elapsedRealtime()
                withContext(Dispatchers.IO) {
                    runCatching {
                        MonthlyUsageArchiveStore.syncDailySnapshot(
                            context = context,
                            todayUsageReport = null,
                            periodUsageReport = null,
                            nightReport = loadedNights,
                            minIntervalMs = 60_000L
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                nightError = "화면 기록을 조회하지 못했습니다."
            }
        }

        try {
            val zone = currentNights?.zone ?: ZoneId.systemDefault()
            val summaryToday = Instant.ofEpochMilli(currentNights?.now ?: System.currentTimeMillis())
                .atZone(zone).toLocalDate()
            val days = viewMonth.lengthOfMonth()
            val loaded = withContext(Dispatchers.IO) {
                val allArchived = MonthlyUsageArchiveStore.getAllDailyRecords(context)
                val parsedArchived = allArchived.values.mapNotNull { rec ->
                    val bed = rec.bedtimeMinute ?: return@mapNotNull null
                    val wake = rec.wakeupMinute ?: return@mapNotNull null
                    val d = runCatching { LocalDate.parse(rec.date) }.getOrNull() ?: return@mapNotNull null
                    ArchivedSleepRecord(wakeDate = d, bedtimeMinute = bed, wakeupMinute = wake)
                }
                val monthDates = (1..viewMonth.lengthOfMonth()).map { viewMonth.atDay(it).toString() }
                val dates = (
                    (0L..maxOf(30L, days.toLong())).map { summaryToday.minusDays(it).toString() } +
                        monthDates +
                        currentNights?.segments.orEmpty().map { it.wakeDate.toString() } +
                        allArchived.keys
                    ).distinct()
                val confs = confirmationService.readDates(dates)
                val coachingSettings = runCatching {
                    com.example.itv.infrastructure.coaching.UserCoachingSettingsStore(context).loadSettings()
                }.getOrNull()
                val loadedCustomMin = if (
                    coachingSettings?.customBedtimeHour != null && coachingSettings.customBedtimeMinute != null
                ) {
                    coachingSettings.customBedtimeHour * 60 + coachingSettings.customBedtimeMinute
                } else {
                    null
                }
                val loadedGoalMin = runCatching {
                    val db = com.example.itv.data.local.ItvDatabase.get(context)
                    val goal = db.dao().goal("demo-guest", "BEDTIME")
                    val detail = goal?.goalId?.let { db.dao().bedtimeGoal(it) }
                    if (goal?.enabled == true && detail != null) detail.localMinuteOfDay else null
                }.getOrNull()
                QuadrupleSleepLoad(parsedArchived, confs, loadedCustomMin, loadedGoalMin)
            }
            archivedRecords = loaded.archived
            confirmations = loaded.confirmations
            customBedtimeMinuteOfDay = loaded.customBedtimeMinute
            bedtimeGoalMinuteOfDay = loaded.bedtimeGoalMinute
            SleepTabMemoryCache.archivedRecords = loaded.archived
            SleepTabMemoryCache.confirmations = loaded.confirmations
            SleepTabMemoryCache.customBedtimeMinuteOfDay = loaded.customBedtimeMinute
            SleepTabMemoryCache.bedtimeGoalMinuteOfDay = loaded.bedtimeGoalMinute
            summaryError = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            summaryError = "수면 확인 기록 조회 실패 · 아래 값은 갱신되지 않았을 수 있습니다"
        }
    }

    val zone = nights?.zone ?: ZoneId.systemDefault()
    val summaryToday = remember(nights?.now, zone) {
        Instant.ofEpochMilli(nights?.now ?: System.currentTimeMillis()).atZone(zone).toLocalDate()
    }
    val nowZdt = remember(nights?.now, zone) {
        Instant.ofEpochMilli(nights?.now ?: System.currentTimeMillis()).atZone(zone)
    }
    val mergedSleep = remember(nights, archivedRecords, confirmations, zone) {
        CalendarDayCyclePolicy.mergeArchivedSleepData(
            liveSegments = nights?.segments.orEmpty(),
            liveCandidates = nights?.candidates.orEmpty(),
            archivedRecords = archivedRecords,
            confirmations = confirmations,
            zone = zone
        )
    }
    val bedtimeEstimate = remember(confirmations, mergedSleep.candidates, zone) {
        SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = confirmations,
            candidates = mergedSleep.candidates,
            zone = zone
        )
    }
    val weeklySleepProfile = remember(confirmations, mergedSleep.candidates, zone) {
        SleepSummaryPolicy.estimateWeeklySleepProfile(
            confirmations = confirmations,
            candidates = mergedSleep.candidates,
            zone = zone
        )
    }
    val rankedMergedSleep = remember(mergedSleep, weeklySleepProfile, zone) {
        applyPlausibilityRanking(mergedSleep, weeklySleepProfile, zone)
    }
    val baseBedtimeResolved = remember(
        weeklySleepProfile, nowZdt, customBedtimeMinuteOfDay, bedtimeGoalMinuteOfDay
    ) {
        com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.resolveBaseBedtimeTarget(
            weeklyProfile = weeklySleepProfile,
            now = nowZdt,
            customBedtimeMinuteOfDay = customBedtimeMinuteOfDay,
            bedtimeGoalMinuteOfDay = bedtimeGoalMinuteOfDay
        )
    }
    val adaptiveTarget = baseBedtimeResolved.target

    // Recent unconfirmed nights where 2+ competing >=3h segments prevented confident auto-selection
    val pendingAmbiguousDays = remember(nights, confirmations, weeklySleepProfile, summaryToday, zone) {
        val liveReport = nights ?: return@remember emptyList<AmbiguousSleepPromptData>()
        val nowLocalTime = Instant.ofEpochMilli(liveReport.now).atZone(zone).toLocalTime()
        val candidatesByDate = liveReport.candidates.filter { it.end != null }.groupBy { it.wakeDate }
        (0L..6L).mapNotNull { offset ->
            val wakeDate = summaryToday.minusDays(offset)
            if (confirmations[wakeDate.toString()] != null) return@mapNotNull null
            val dayCands = candidatesByDate[wakeDate].orEmpty()
            if (dayCands.size < 2) return@mapNotNull null
            val ref = SleepPlausibilityPolicy.referenceForWakeDate(wakeDate, weeklySleepProfile)
            val check = SleepPlausibilityPolicy.evaluateAmbiguity(dayCands, zone, ref)
            if (!check.isAmbiguous) return@mapNotNull null
            val rec = check.recommended
            if (wakeDate == summaryToday && rec != null &&
                SleepPlausibilityPolicy.isPrematureAutoWakeup(rec, zone, nowLocalTime, ref)
            ) {
                return@mapNotNull null
            }
            AmbiguousSleepPromptData(
                nightDate = wakeDate.minusDays(1),
                wakeDate = wakeDate,
                zone = zone,
                rankedCandidates = check.rankedCandidates,
                hasPersonalProfile = ref != null
            )
        }
    }

    // Current-month compact summary shown on the on-demand "수면 기록 보기" card
    val currentMonthSummary = remember(currentMonth, summaryToday, rankedMergedSleep, confirmations) {
        val segmentsByDate = buildMap<LocalDate, NightSegment> {
            for (seg in rankedMergedSleep.segments) {
                if (seg.end != null && !containsKey(seg.wakeDate)) put(seg.wakeDate, seg)
            }
        }
        val monthDates = (1..summaryToday.dayOfMonth).map { currentMonth.atDay(it) }
        val mins = monthDates.map { d -> SleepSummaryPolicy.minutes(d, segmentsByDate[d]?.minutes, confirmations) }
        SleepSummaryPolicy.average(mins)?.roundToLong() to mins.count { it != null }
    }

    if (showOverviewHelp) {
        SleepRulesHelpDialog(
            title = "취침 · 수면 분석 안내",
            onDismiss = { showOverviewHelp = false }
        )
    }

    if (showRhythmHelp) {
        SleepRhythmHelpDialog(
            isDark = isDark,
            onDismiss = { showRhythmHelp = false }
        )
    }

    if (showRecordsModal) {
        SleepRecordsModalDialog(
            viewMonth = viewMonth,
            currentMonth = currentMonth,
            onChangeMonth = { selectedMonthStr = it.toString() },
            report = nights,
            error = nightError,
            summaryError = summaryError,
            summaryToday = summaryToday,
            zone = zone,
            mergedSleep = rankedMergedSleep,
            confirmations = confirmations,
            isDark = isDark,
            inkColor = inkColor,
            cardContentColor = cardContentColor,
            onSaved = {
                forceReloadTick++
                onSleepDataChanged()
            },
            onDismiss = { showRecordsModal = false }
        )
    }

    if (showBedtimeMemoDialog) {
        BedtimeMemoEditorDialog(
            initialText = pendingBedtimeMemo?.content.orEmpty(),
            hasExistingMemo = pendingBedtimeMemo != null,
            isDark = isDark,
            titleGreen = titleGreen,
            mutedText = mutedText,
            onSave = { content ->
                memoStore.saveMemo(content)
                memoRevision++
                showBedtimeMemoDialog = false
                ItvToast.show(context, "내일 아침 브리핑 메모를 저장했어요 📝")
            },
            onClear = {
                memoStore.dismissBriefing()
                memoRevision++
                showBedtimeMemoDialog = false
                ItvToast.show(context, "자기 전 메모를 비웠어요")
            },
            onDismiss = { showBedtimeMemoDialog = false }
        )
    }

    val overrideRevision by com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.revision.collectAsState()
    val alarmRevision by com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.revision.collectAsState()
    var showCustomWakeDialog by remember { mutableStateOf(false) }

    val countdownNowZdt = remember(revision, overrideRevision, alarmRevision, nights?.now, zone) {
        ZonedDateTime.now(zone)
    }
    val autoSyncAlarmEnabled = remember(overrideRevision) {
        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.isAutoSyncAlarmEnabled(context)
    }
    val alarmSnapshot = remember(adaptiveTarget, countdownNowZdt, alarmRevision, overrideRevision) {
        com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.readAlarmSnapshot(
            context = context,
            now = countdownNowZdt,
            usualExpectedWakeHour = adaptiveTarget.expectedWakeHour,
            usualExpectedWakeMinute = adaptiveTarget.expectedWakeMinute
        )
    }
    val storedTonightOverride = remember(overrideRevision, countdownNowZdt) {
        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.getActiveOverride(context, countdownNowZdt)
    }
    val effectiveTonightOverride = remember(storedTonightOverride, autoSyncAlarmEnabled, alarmSnapshot, countdownNowZdt, adaptiveTarget) {
        if (storedTonightOverride != null) {
            storedTonightOverride
        } else if (autoSyncAlarmEnabled) {
            com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.buildAutoAlarmOverride(
                evaluation = alarmSnapshot.evaluation,
                now = countdownNowZdt,
                baselineExpectedWakeMinute = adaptiveTarget.expectedWakeHour * 60 + adaptiveTarget.expectedWakeMinute
            )
        } else null
    }
    val effectiveTargetResult = remember(adaptiveTarget, effectiveTonightOverride, countdownNowZdt) {
        com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.applyOverrideToTarget(
            base = adaptiveTarget,
            override = effectiveTonightOverride,
            now = countdownNowZdt
        )
    }
    val displayTarget = effectiveTargetResult.target

    val tomorrowDowLabel = remember(displayTarget.targetWakeDayOfWeek) {
        SLEEP_DAYS_OF_WEEK.firstOrNull { it.first == displayTarget.targetWakeDayOfWeek }?.second ?: ""
    }
    val countdownState = remember(displayTarget, countdownNowZdt) {
        SleepSummaryPolicy.evaluateBedtimeCountdown(
            target = displayTarget,
            now = countdownNowZdt
        )
    }
    val weeklyRhythmSummary = remember(summaryToday, rankedMergedSleep, confirmations, zone) {
        SleepSummaryPolicy.computeWeeklySleepRhythmSummary(
            today = summaryToday,
            segments = rankedMergedSleep.segments,
            confirmations = confirmations,
            zone = zone
        )
    }
    val regularityAssessment = remember(weeklyRhythmSummary, overrideRevision) {
        com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.assessRegularity(
            recordedDays = weeklyRhythmSummary.recordedDays,
            bedtimeSpreadMinutes = weeklyRhythmSummary.bedtimeSpreadMinutes,
            debugForceIrregular = com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                .getDebugForceIrregular(context)
        )
    }

    if (showCustomWakeDialog) {
        TonightCustomWakeTimeDialog(
            initialHour = displayTarget.expectedWakeHour,
            initialMinute = displayTarget.expectedWakeMinute,
            isDark = isDark,
            titleGreen = titleGreen,
            mutedText = mutedText,
            onConfirm = { wakeH, wakeM ->
                val nightDateIso = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy
                    .resolveNightDate(countdownNowZdt).toString()
                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                    context = context,
                    override = com.example.itv.domain.sleep.TonightBedtimeOverride(
                        nightDateIso = nightDateIso,
                        kind = com.example.itv.domain.sleep.TonightOverrideKind.CUSTOM_WAKE_TIME,
                        source = com.example.itv.domain.sleep.TonightOverrideSource.SLEEP_TAB,
                        customWakeHour = wakeH,
                        customWakeMinute = wakeM,
                        baselineExpectedWakeMinute = adaptiveTarget.expectedWakeHour * 60 + adaptiveTarget.expectedWakeMinute,
                        createdAtWallMs = System.currentTimeMillis()
                    )
                )
                showCustomWakeDialog = false
                ItvToast.show(context, "내일 기상 %02d:%02d 기준으로 오늘 밤만 조정했어요".format(wakeH, wakeM))
            },
            onDismiss = { showCustomWakeDialog = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // 1. Seasonal 3D Signboard Header (한 화면 구성을 위해 상단 여백 최소화)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            ItvSeasonalTitleSignboard(
                title = "취침",
                textSize = 21.sp,
                minWidth = 164.dp,
                modifier = Modifier.align(Alignment.Center)
            )
            ItvTactileButton(
                onClick = { showOverviewHelp = true },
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
                    Text(
                        text = "?",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ItvGreen
                    )
                }
            }
        }

        // 2. Hero Card: 오늘 밤 추정 취침 + 기상 기준 권장 취침 + 평소 평균
        ItvTactileCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            containerColor = ItvCardSurface,
            contentColor = cardContentColor,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 2.dp,
            shadowOffsetX = 2.dp,
            shadowOffsetY = 4.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "오늘 밤 취침 가이드",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = titleGreen
                    )
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (effectiveTargetResult.isOverridden) {
                            if (isDark) Color(0xFF332D1E) else Color(0xFFFFF4DC)
                        } else {
                            if (isDark) Color(0xFF23382C) else Color(0xFFE3F4E8)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (effectiveTargetResult.isOverridden) {
                                if (isDark) Color(0xFF8C7142) else Color(0xFFE3B86A)
                            } else {
                                if (isDark) Color(0xFF3E644E) else Color(0xFF9ACFA9)
                            }
                        )
                    ) {
                        Text(
                            text = if (effectiveTargetResult.isBedtimeCareSkipped) {
                                "🌙 오늘 취침 케어 쉬기"
                            } else {
                                "☀️ 예상 기상 %02d:%02d".format(
                                    displayTarget.expectedWakeHour,
                                    displayTarget.expectedWakeMinute
                                )
                            },
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (effectiveTargetResult.isOverridden) {
                                if (isDark) Color(0xFFFFDE9E) else Color(0xFF8C5A08)
                            } else {
                                titleGreen
                            }
                        )
                    }
                }

                // 2-column highlight metrics: 추천/추정 취침 | 권장 취침
                val isAlarmDriven = effectiveTargetResult.activeOverride?.source ==
                    com.example.itv.domain.sleep.TonightOverrideSource.SYSTEM_ALARM &&
                    !effectiveTargetResult.isBedtimeCareSkipped
                val leftCardTitle = when {
                    isAlarmDriven -> "⏰ 알람 추천 취침"
                    effectiveTargetResult.isOverridden && !effectiveTargetResult.isBedtimeCareSkipped -> "🌙 오늘 조정 취침"
                    baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.COLLECTED_SLEEP -> "🌙 평소 추정 취침"
                    baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.CUSTOM_BEDTIME ||
                        baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.BEDTIME_GOAL -> "🎯 목표 추천 취침"
                    else -> "🌙 기본 추천 취침"
                }
                val leftCardSubtitle = when {
                    isAlarmDriven -> "내일 %02d:%02d 알람 · 7.5시간 수면".format(
                        displayTarget.expectedWakeHour,
                        displayTarget.expectedWakeMinute
                    )
                    effectiveTargetResult.badgeText != null -> effectiveTargetResult.badgeText
                    baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.COLLECTED_SLEEP ->
                        if (tomorrowDowLabel.isNotEmpty()) "내일(${tomorrowDowLabel}) 기상 패턴" else "내일 기상 패턴"
                    baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.CUSTOM_BEDTIME ->
                        "직접 지정한 취침 시각"
                    baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.BEDTIME_GOAL ->
                        "설정한 취침 목표 기준"
                    else -> "수면 기록 수집 전 기본값"
                }
                val rightCardTitle = when {
                    isAlarmDriven -> "✨ 알람 권장 취침"
                    !effectiveTargetResult.isOverridden &&
                        (baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.CUSTOM_BEDTIME ||
                            baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.BEDTIME_GOAL) ->
                        "✨ 목표 권장 취침"
                    else -> "✨ 기상 기준 권장 취침"
                }
                val rightCardSubtitle = when {
                    isAlarmDriven -> "알람 - 8~7시간 수면 기준"
                    !effectiveTargetResult.isOverridden &&
                        baseBedtimeResolved.baseSource == com.example.itv.domain.sleep.BedtimeBaseSource.BEDTIME_GOAL ->
                        "설정한 취침 목표 기준"
                    else -> "7~8시간 수면 기준"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isDark) Color(0xFF22362B) else Color(0xFFE4F4E9),
                        border = BorderStroke(1.2.dp, if (isDark) Color(0xFF4A735A) else Color(0xFF95CCA6))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = leftCardTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = titleGreen,
                                maxLines = 1
                            )
                            Text(
                                text = if (effectiveTargetResult.isBedtimeCareSkipped) {
                                    "쉬는 날"
                                } else {
                                    "%02d:%02d".format(displayTarget.targetHour, displayTarget.targetMinute)
                                },
                                fontSize = 23.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentGreen,
                                maxLines = 1
                            )
                            Text(
                                text = leftCardSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = ItvInsetSurface,
                        border = BorderStroke(1.dp, ItvLine)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = rightCardTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = titleGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = displayTarget.formatRecommendedRange(),
                                fontSize = 18.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = titleGreen,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = rightCardSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = mutedText,
                                maxLines = 1
                            )
                        }
                    }
                }

                // B안: 오늘 밤 1회성 일정 조정 스트립 (다음 날 자동 초기화)
                val activeOverride = effectiveTargetResult.activeOverride
                val nightDateIso = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy
                    .resolveNightDate(countdownNowZdt).toString()
                val baseWakeMin = adaptiveTarget.expectedWakeHour * 60 + adaptiveTarget.expectedWakeMinute

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "내일 일정이 다른가요? (오늘만 1회 변경)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = mutedText
                        )
                        if (storedTonightOverride != null) {
                            Text(
                                text = "평소대로 복원",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentGreen,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                            .clearActiveOverride(context, countdownNowZdt)
                                        ItvToast.info(context, "평소 취침 패턴으로 복원했어요")
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        @Composable
                        fun ScheduleChip(
                            label: String,
                            selected: Boolean,
                            onClick: () -> Unit
                        ) {
                            Surface(
                                onClick = onClick,
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) {
                                    if (isDark) Color(0xFF284836) else Color(0xFFD8F0DF)
                                } else {
                                    ItvInsetSurface
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.3.dp else 1.dp,
                                    color = if (selected) accentGreen else ItvLine
                                )
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) titleGreen else mutedText,
                                    maxLines = 1
                                )
                            }
                        }

                        ScheduleChip(
                            label = "평소대로",
                            selected = activeOverride == null,
                            onClick = {
                                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                    .clearActiveOverride(context, countdownNowZdt)
                                if (autoSyncAlarmEnabled) {
                                    com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                        .setAutoSyncAlarmEnabled(context, false)
                                }
                                ItvToast.info(context, "오늘 밤은 평소 취침 기준으로 안내할게요")
                            }
                        )
                        ScheduleChip(
                            label = "+1시간",
                            selected = activeOverride?.kind == com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES &&
                                activeOverride.shiftMinutes == 60,
                            onClick = {
                                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                                    context = context,
                                    override = com.example.itv.domain.sleep.TonightBedtimeOverride(
                                        nightDateIso = nightDateIso,
                                        kind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                                        source = com.example.itv.domain.sleep.TonightOverrideSource.SLEEP_TAB,
                                        shiftMinutes = 60,
                                        baselineExpectedWakeMinute = baseWakeMin,
                                        createdAtWallMs = System.currentTimeMillis()
                                    )
                                )
                                ItvToast.show(context, "오늘 밤만 취침 가이드를 +1시간 늦췄어요")
                            }
                        )
                        ScheduleChip(
                            label = "+2시간",
                            selected = activeOverride?.kind == com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES &&
                                activeOverride.shiftMinutes == 120,
                            onClick = {
                                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                                    context = context,
                                    override = com.example.itv.domain.sleep.TonightBedtimeOverride(
                                        nightDateIso = nightDateIso,
                                        kind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                                        source = com.example.itv.domain.sleep.TonightOverrideSource.SLEEP_TAB,
                                        shiftMinutes = 120,
                                        baselineExpectedWakeMinute = baseWakeMin,
                                        createdAtWallMs = System.currentTimeMillis()
                                    )
                                )
                                ItvToast.show(context, "오늘 밤만 취침 가이드를 +2시간 늦췄어요")
                            }
                        )
                        ScheduleChip(
                            label = if (activeOverride?.kind == com.example.itv.domain.sleep.TonightOverrideKind.CUSTOM_WAKE_TIME &&
                                activeOverride.source != com.example.itv.domain.sleep.TonightOverrideSource.SYSTEM_ALARM
                            ) {
                                "기상 %02d:%02d".format(activeOverride.customWakeHour ?: 8, activeOverride.customWakeMinute ?: 0)
                            } else {
                                "기상 시각 지정"
                            },
                            selected = activeOverride?.kind == com.example.itv.domain.sleep.TonightOverrideKind.CUSTOM_WAKE_TIME &&
                                activeOverride.source != com.example.itv.domain.sleep.TonightOverrideSource.SYSTEM_ALARM,
                            onClick = { showCustomWakeDialog = true }
                        )
                        ScheduleChip(
                            label = "오늘 쉬기",
                            selected = effectiveTargetResult.isBedtimeCareSkipped,
                            onClick = {
                                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                                    context = context,
                                    override = com.example.itv.domain.sleep.TonightBedtimeOverride(
                                        nightDateIso = nightDateIso,
                                        kind = com.example.itv.domain.sleep.TonightOverrideKind.SKIP_TONIGHT,
                                        source = com.example.itv.domain.sleep.TonightOverrideSource.SLEEP_TAB,
                                        baselineExpectedWakeMinute = baseWakeMin,
                                        createdAtWallMs = System.currentTimeMillis()
                                    )
                                )
                                ItvToast.info(context, "오늘 밤 취침 개입만 쉬어갈게요 (일반 코칭 유지)")
                            }
                        )
                    }
                }

                // C안: OS 기상 알람 감지 시 1탭 연동 제안 배너 (04:00~13:00 기상 알람 + 평소와 45분+ 차이)
                val alarmEval = alarmSnapshot.evaluation
                if (alarmEval.isValidWakeAlarm) {
                    val isAppliedFromAlarm = activeOverride?.source == com.example.itv.domain.sleep.TonightOverrideSource.SYSTEM_ALARM &&
                        activeOverride.customWakeHour == alarmEval.alarmHour &&
                        activeOverride.customWakeMinute == alarmEval.alarmMinute
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isDark) Color(0xFF1F2D3A) else Color(0xFFEAF3FC),
                        border = BorderStroke(1.dp, if (isDark) Color(0xFF3E5E7A) else Color(0xFF9AC0E6)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = if (isAppliedFromAlarm) {
                                        "⏰ 내일 ${alarmEval.formattedAlarmTime()} 알람 기준으로 자동 맞춤"
                                    } else {
                                        "⏰ ${alarmEval.suggestionText ?: "내일 ${alarmEval.formattedAlarmTime()} 기상 알람 감지"}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFFBFDFFF) else Color(0xFF1D4E89),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isAppliedFromAlarm) {
                                        "알람 시각에서 7~8시간을 역산해 추천·권장 취침을 자동 계산했어요"
                                    } else {
                                        "감지된 알람 기준으로 오늘 밤 추천·권장 취침을 자동 계산할 수 있어요"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                onClick = {
                                    if (isAppliedFromAlarm) {
                                        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                            .clearActiveOverride(context, countdownNowZdt)
                                        if (autoSyncAlarmEnabled) {
                                            com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                                .setAutoSyncAlarmEnabled(context, false)
                                        }
                                        ItvToast.info(context, "알람 기준 연동을 끄고 평소·목표 기준으로 돌아왔어요")
                                    } else if (alarmEval.alarmHour != null && alarmEval.alarmMinute != null) {
                                        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                            .clearActiveOverride(context, countdownNowZdt, refreshObservers = false)
                                        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                            .setAutoSyncAlarmEnabled(context, true)
                                        ItvToast.show(context, "내일 ${alarmEval.formattedAlarmTime()} 알람 기준으로 맞췄어요 ⏰")
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isAppliedFromAlarm) ItvInsetSurface else ItvGreen
                            ) {
                                Text(
                                    text = if (isAppliedFromAlarm) "해제" else "알람 기준",
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isAppliedFromAlarm) mutedText else Color.White
                                )
                            }
                        }
                    }
                }

                // D안: 불규칙 수면 패턴일 때 환경·자세 중심 적응형 케어 안내 뱃지
                if (regularityAssessment.isIrregularPattern && !effectiveTargetResult.isOverridden) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isDark) Color(0xFF282638) else Color(0xFFF2EEFC),
                        border = BorderStroke(1.dp, if (isDark) Color(0xFF4F4970) else Color(0xFFCBBDF0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "🌙 불규칙 수면 패턴(±${regularityAssessment.bedtimeSpreadMinutes}분) 감지 · 시각보다 어두운 방·누운 자세 중심으로 부드럽게 케어해요",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.5.sp,
                            color = if (isDark) Color(0xFFD7CCF7) else Color(0xFF4D3B82),
                            lineHeight = 14.sp
                        )
                    }
                }

                // Compact baseline average + source strip
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(1.dp, ItvLine),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (bedtimeEstimate != null) {
                            Text(
                                text = "평소 평균 취침 %02d:%02d · 기상 %02d:%02d (%d시간 %d분 · %d일)".format(
                                    bedtimeEstimate.avgStartHour,
                                    bedtimeEstimate.avgStartMinute,
                                    bedtimeEstimate.avgEndHour,
                                    bedtimeEstimate.avgEndMinute,
                                    bedtimeEstimate.avgDurationMinutes / 60L,
                                    bedtimeEstimate.avgDurationMinutes % 60L,
                                    bedtimeEstimate.validCount
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accentGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = displayTarget.sourceDescription,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.5.sp,
                            color = mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. Compact 7-day Weekly Rhythm Card (fits 월~일 in a single row, zero horizontal scroll)
        ItvTactileCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            containerColor = ItvCardSurface,
            contentColor = cardContentColor,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 1.8.dp,
            shadowOffsetX = 2.dp,
            shadowOffsetY = 3.5.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "요일별 기상 · 수면 리듬",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = titleGreen
                    )
                    Spacer(Modifier.weight(1f))
                    HelpBadgeButton(isDark = isDark, compact = true) { showRhythmHelp = true }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SLEEP_DAYS_OF_WEEK.forEach { (dow, dowName) ->
                        val profile = weeklySleepProfile?.dayProfiles?.get(dow)
                        val isTargetTomorrow = dow == adaptiveTarget.targetWakeDayOfWeek
                        val chipBg = when {
                            isTargetTomorrow -> if (isDark) Color(0xFF2D4B3A) else Color(0xFFCBEBD5)
                            profile != null -> if (isDark) Color(0xFF24332A) else Color.White
                            else -> if (isDark) Color(0xFF1B241F) else Color(0xFFF1ECE3)
                        }
                        val chipBorder = when {
                            isTargetTomorrow -> if (isDark) Color(0xFF5ED38C) else Color(0xFF237A4B)
                            profile != null -> if (isDark) Color(0xFF40594A) else Color(0xFFCFC5B6)
                            else -> if (isDark) Color(0xFF2C3B32) else Color(0xFFDAD1C3)
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = chipBg,
                            border = BorderStroke(if (isTargetTomorrow) 1.5.dp else 1.dp, chipBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isTargetTomorrow) "${dowName}·내일" else dowName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isTargetTomorrow) 9.sp else 11.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = when {
                                        isTargetTomorrow -> if (isDark) Color(0xFF5ED38C) else Color(0xFF1B5E20)
                                        dow == DayOfWeek.SUNDAY -> Color(0xFFE53935)
                                        dow == DayOfWeek.SATURDAY -> Color(0xFF1E88E5)
                                        else -> cardContentColor
                                    }
                                )
                                if (profile != null) {
                                    Text(
                                        text = "%02d:%02d".format(profile.avgWakeHour, profile.avgWakeMinute),
                                        fontSize = 10.5.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = titleGreen
                                    )
                                    Text(
                                        text = "${profile.avgDurationMinutes / 60}h",
                                        fontSize = 9.5.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = mutedText
                                    )
                                } else {
                                    Text(
                                        text = "-",
                                        fontSize = 10.5.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) Color(0xFF6B7E72) else Color(0xFF9E9E9E)
                                    )
                                    Text(
                                        text = "미기록",
                                        fontSize = 8.5.sp,
                                        lineHeight = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        color = if (isDark) Color(0xFF6B7E72) else Color(0xFF9E9E9E)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Contextual Ambiguous-Sleep Action Banner (only when auto-selection couldn't decide)
        val latestAmbiguous = pendingAmbiguousDays.firstOrNull()
        if (latestAmbiguous != null) {
            val bannerBg = if (isDark) Color(0xFF3A301D) else Color(0xFFFFF4DC)
            val bannerBorder = if (isDark) Color(0xFFE0B25A) else Color(0xFFD68F25)
            val bannerTitleColor = if (isDark) Color(0xFFFFDE97) else Color(0xFF7A4800)
            val bannerSubColor = if (isDark) Color(0xFFE5CC95) else Color(0xFF8C5B10)

            ItvTactileButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onOpenAmbiguousSleep(latestAmbiguous) },
                shape = RoundedCornerShape(18.dp),
                containerColor = bannerBg,
                borderColor = bannerBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.8.dp,
                shadowOffsetX = 2.dp,
                shadowOffsetY = 3.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "🔔 수면 시간 선택이 필요해요",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = bannerTitleColor,
                                maxLines = 1
                            )
                            if (pendingAmbiguousDays.size > 1) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = bannerBorder.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = "${pendingAmbiguousDays.size}건",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = bannerTitleColor
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${latestAmbiguous.nightDate.monthValue}월 ${latestAmbiguous.nightDate.dayOfMonth}일 밤 후보 ${latestAmbiguous.rankedCandidates.size}개 · 자동 선택 보류",
                            style = MaterialTheme.typography.labelSmall,
                            color = bannerSubColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = bannerBorder
                    ) {
                        Text(
                            text = "선택하기 ›",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color(0xFF2B1F0A) else Color.White
                        )
                    }
                }
            }
        }

        // 5. Main Card (C): 오늘 밤 취침 카운트다운 & 최근 7일 수면 리듬 미니 체크 + 선택적(B) 자기 전 메모
        BedtimeCountdownAndRhythmCard(
            countdown = countdownState,
            rhythmSummary = weeklyRhythmSummary,
            pendingMemo = pendingBedtimeMemo,
            isDark = isDark,
            cardContentColor = cardContentColor,
            titleGreen = titleGreen,
            accentGreen = accentGreen,
            mutedText = mutedText,
            onClickMemo = { showBedtimeMemoDialog = true }
        )

        // 6. On-Demand Sleep Records Entry Card (opens full monthly chart & 24h clock modal)
        val (monthAvgRounded, monthRecordedCount) = currentMonthSummary
        ItvTactileButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = { showRecordsModal = true },
            shape = RoundedCornerShape(20.dp),
            containerColor = ItvCardSurface,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 1.8.dp,
            shadowOffsetX = 2.dp,
            shadowOffsetY = 3.5.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .itvSeasonalSignboardSurface(
                        accent = SeasonalSurfaceAccent.WIDE_BAR,
                        cornerRadius = 20.dp
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "📊 수면 기록 보기",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = titleGreen
                    )
                    Text(
                        text = when {
                            nightError != null -> "사용 정보 권한을 확인해 주세요"
                            monthAvgRounded != null ->
                                "${currentMonth.monthValue}월 평균 ${monthAvgRounded / 60}시간 ${monthAvgRounded % 60}분 · ${monthRecordedCount}일 기록"
                            else -> "월별 그래프 · 24시간 시계 · 직접 수정"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isDark) Color(0xFF23382C) else Color(0xFFE3F4E8),
                    border = BorderStroke(1.dp, if (isDark) Color(0xFF477259) else Color(0xFF8CC59F))
                ) {
                    Text(
                        text = "열기 ›",
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = titleGreen
                    )
                }
            }
        }
    }
}

@Composable
private fun BedtimeCountdownAndRhythmCard(
    countdown: SleepSummaryPolicy.BedtimeCountdownState,
    rhythmSummary: SleepSummaryPolicy.WeeklySleepRhythmSummary,
    pendingMemo: BedtimeMemo?,
    isDark: Boolean,
    cardContentColor: Color,
    titleGreen: Color,
    accentGreen: Color,
    mutedText: Color,
    onClickMemo: () -> Unit
) {
    val phaseAccent = when (countdown.phase) {
        SleepSummaryPolicy.BedtimeCountdownPhase.DAYTIME -> accentGreen
        SleepSummaryPolicy.BedtimeCountdownPhase.PRE_BEDTIME ->
            if (isDark) Color(0xFFF2B64E) else Color(0xFFC97A10)
        SleepSummaryPolicy.BedtimeCountdownPhase.IN_WINDOW ->
            if (isDark) Color(0xFF6FE09B) else Color(0xFF1F7A4D)
        SleepSummaryPolicy.BedtimeCountdownPhase.PAST_DEADLINE ->
            if (isDark) Color(0xFFF07C6E) else Color(0xFFC94A3D)
    }
    val phaseIcon = when (countdown.phase) {
        SleepSummaryPolicy.BedtimeCountdownPhase.DAYTIME -> "⏳"
        SleepSummaryPolicy.BedtimeCountdownPhase.PRE_BEDTIME -> "🌇"
        SleepSummaryPolicy.BedtimeCountdownPhase.IN_WINDOW -> "🌙"
        SleepSummaryPolicy.BedtimeCountdownPhase.PAST_DEADLINE -> "⏰"
    }
    val trackColor = if (isDark) Color(0xFF1B2720) else Color(0xFFE7E0D3)

    ItvTactileCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        containerColor = ItvCardSurface,
        contentColor = cardContentColor,
        borderColor = ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = 1.8.dp,
        shadowOffsetX = 2.dp,
        shadowOffsetY = 3.5.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // 상단: 카운트다운 헤드라인 + 우측 선택적 자기 전 메모 칩
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "$phaseIcon ${countdown.headline}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = phaseAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = countdown.subLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.5.sp,
                        color = mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 선택적 B 기능 진입 칩 (기본은 방해 없이 작게, 저장 시 완료 표시)
                val hasMemo = pendingMemo != null
                Surface(
                    onClick = onClickMemo,
                    shape = RoundedCornerShape(999.dp),
                    color = if (hasMemo) {
                        if (isDark) Color(0xFF23382C) else Color(0xFFE3F4E8)
                    } else {
                        ItvInsetSurface
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (hasMemo) accentGreen else ItvLine
                    )
                ) {
                    Text(
                        text = if (hasMemo) "📝 메모 저장됨 ✓" else "📝 자기 전 메모",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hasMemo) titleGreen else mutedText,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // 권장 취침까지 진행 게이지 바
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(trackColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(countdown.progress.coerceIn(0.04f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(phaseAccent)
                )
            }

            // 강아지 한 줄 취침 코멘트
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                PuppyFaceMascot(modifier = Modifier.size(20.dp))
                Text(
                    text = countdown.coachMessage,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    color = cardContentColor.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            // 최근 7일 수면 리듬 미니 체크 (꿀잠 일수 + 취침 규칙성)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(1.dp, ItvLine)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "💤 최근 7일 꿀잠",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = mutedText,
                            maxLines = 1
                        )
                        Text(
                            text = if (rhythmSummary.recordedDays > 0) {
                                "${rhythmSummary.healthySleepDays} / ${rhythmSummary.recordedDays}일"
                            } else {
                                "기록 대기"
                            },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = titleGreen,
                            maxLines = 1
                        )
                        Text(
                            text = "7시간 이상 수면 기준",
                            fontSize = 9.5.sp,
                            color = mutedText.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(1.dp, ItvLine)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "🎯 취침 규칙성",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = mutedText,
                            maxLines = 1
                        )
                        Text(
                            text = rhythmSummary.stabilityLabel,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = titleGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "최근 7일 취침 편차",
                            fontSize = 9.5.sp,
                            color = mutedText.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 선택적 B: 사용자가 메모를 저장해 둔 경우에만 하단에 깔끔한 1줄 미리보기 표시
            if (pendingMemo != null) {
                Surface(
                    onClick = onClickMemo,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(11.dp),
                    color = if (isDark) Color(0xFF1F3026) else Color(0xFFEDF7F0),
                    border = BorderStroke(1.dp, if (isDark) Color(0xFF3E644E) else Color(0xFFAAD3B6))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "📝",
                            fontSize = 12.sp
                        )
                        Text(
                            text = pendingMemo.content,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = titleGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "수정 ›",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BedtimeMemoEditorDialog(
    initialText: String,
    hasExistingMemo: Boolean,
    isDark: Boolean,
    titleGreen: Color,
    mutedText: Color,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var memoText by remember(initialText) { mutableStateOf(initialText) }
    val trimmed = memoText.trim()
    val quickTemplates = remember {
        listOf(
            "내일 아침 우산 챙기기",
            "아침에 물 한 잔 마시기",
            "내일 알람 시간 한 번 더 확인"
        )
    }

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "자기 전 한 줄 메모",
        icon = "📝",
        subtitle = "떠오른 생각을 적어두면 내일 아침 기상 후 브리핑으로 알려드려요",
        confirmLabel = null,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasExistingMemo) {
                    ItvTactileButton(
                        onClick = onClear,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        containerColor = ItvInsetSurface,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.5.dp,
                        shadowOffsetX = 1.dp,
                        shadowOffsetY = 2.5.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "메모 비우기",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                ItvTactileButton(
                    onClick = { if (trimmed.isNotEmpty()) onSave(trimmed) },
                    enabled = trimmed.isNotEmpty(),
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = if (trimmed.isNotEmpty()) ItvGreen else ItvInsetSurface,
                    borderColor = ItvInkBorder,
                    shadowColor = ItvInkShadow,
                    borderWidth = 1.6.dp,
                    shadowOffsetX = 1.5.dp,
                    shadowOffsetY = 2.5.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (hasExistingMemo) "메모 수정 저장" else "내일 아침에 알려줘",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (trimmed.isNotEmpty()) Color.White else mutedText
                        )
                    }
                }
            }
        }
    ) {
        OutlinedTextField(
            value = memoText,
            onValueChange = { if (it.length <= 120) memoText = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp),
            placeholder = {
                Text(
                    text = "예: 내일 9시 자료 챙기기 · 이제 편히 자자!",
                    fontSize = 12.5.sp,
                    color = mutedText.copy(alpha = 0.75f)
                )
            },
            supportingText = {
                Text(
                    text = "${memoText.length} / 120자",
                    fontSize = 10.5.sp,
                    color = mutedText
                )
            }
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "빠른 추천 문구",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = mutedText
            )
            quickTemplates.forEach { sample ->
                Surface(
                    onClick = { memoText = sample },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isDark) Color(0xFF213127) else Color(0xFFF3EFE6),
                    border = BorderStroke(1.dp, ItvLine)
                ) {
                    Text(
                        text = "• $sample",
                        fontSize = 11.5.sp,
                        color = titleGreen,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SleepRecordsModalDialog(
    viewMonth: YearMonth,
    currentMonth: YearMonth,
    onChangeMonth: (YearMonth) -> Unit,
    report: NightReport?,
    error: String?,
    summaryError: String?,
    summaryToday: LocalDate,
    zone: ZoneId,
    mergedSleep: MergedSleepData,
    confirmations: Map<String, SleepConfirmation>,
    isDark: Boolean,
    inkColor: Color,
    cardContentColor: Color,
    onSaved: () -> Unit,
    onDismiss: () -> Unit
) {
    val navBtnBg = if (isDark) Color(0xFF2B3B31) else Color.White
    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "수면 기록",
        icon = "📊",
        subtitle = "${viewMonth.year}년 ${viewMonth.monthValue}월 · 월별 그래프 & 24시간 시계",
        widthFraction = 0.94f,
        fillMaxHeightFraction = 0.88f,
        bodyVerticalArrangement = Arrangement.spacedBy(14.dp),
        confirmLabel = "닫기"
    ) {
        // Month navigator inside modal
        ItvTactileCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            containerColor = ItvInsetSurface,
            contentColor = inkColor,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 1.5.dp,
            shadowOffsetX = 1.5.dp,
            shadowOffsetY = 2.5.dp
        ) {
            ItvSeasonalCalendarBanner {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ItvTactileButton(
                        onClick = { onChangeMonth(viewMonth.minusMonths(1)) },
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        containerColor = navBtnBg,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.4.dp,
                        shadowOffsetX = 1.dp,
                        shadowOffsetY = 1.5.dp
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("‹", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = inkColor)
                        }
                    }

                    Text(
                        text = "${viewMonth.year}년 ${viewMonth.monthValue}월",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = inkColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )

                    val canGoNext = viewMonth < currentMonth
                    ItvTactileButton(
                        onClick = { if (canGoNext) onChangeMonth(viewMonth.plusMonths(1)) },
                        enabled = canGoNext,
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        containerColor = if (canGoNext) navBtnBg else navBtnBg.copy(alpha = 0.45f),
                        borderColor = if (canGoNext) ItvInkBorder else ItvLine,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.4.dp,
                        shadowOffsetX = 1.dp,
                        shadowOffsetY = 1.5.dp
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "›",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (canGoNext) inkColor else inkColor.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }

        SleepRecordsAndClockSection(
            report = report,
            error = error,
            summaryError = summaryError,
            days = viewMonth.lengthOfMonth(),
            selectedMonth = viewMonth,
            summaryToday = summaryToday,
            zone = zone,
            mergedSleep = mergedSleep,
            confirmations = confirmations,
            isDark = isDark,
            cardContentColor = cardContentColor,
            onSaved = onSaved
        )
    }
}

@Composable
private fun SleepRhythmHelpDialog(
    isDark: Boolean,
    onDismiss: () -> Unit
) {
    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "수면 리듬 예측 안내",
        icon = "✨",
        subtitle = "내일 요일의 평소 패턴을 바탕으로 계산해요",
        bodyVerticalArrangement = Arrangement.spacedBy(8.dp),
        confirmLabel = "확인"
    ) {
        SleepHelpItemBox(
            title = "오늘 밤 추정 취침",
            body = "내일 요일의 평소 취침 패턴을 바탕으로 계산한 시각이에요.",
            isDark = isDark
        )
        SleepHelpItemBox(
            title = "기상 기준 권장 취침",
            body = "내일 예상 기상 시각에서 7~8시간을 역산한 권장 시간대예요.",
            isDark = isDark
        )
        SleepHelpItemBox(
            title = "취침 전 점수 반영",
            body = "권장 취침 2시간 전부터 가중치가 커져 캘린더 점수에 반영돼요.",
            isDark = isDark
        )
        SleepHelpItemBox(
            title = "자동 선택 보류 알림",
            body = "후보가 여러 개 겹치면 알림을 눌러 실제 수면 구간을 고를 수 있어요.",
            isDark = isDark
        )
    }
}

@Composable
internal fun NightSummary(
    report: NightReport?,
    error: String?,
    days: Int,
    selectedMonth: YearMonth? = null,
    onSleepDataChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val confirmationService = remember(context) { com.example.itv.composition.sleepConfirmationService(context) }
    var revision by remember { mutableStateOf(0) }
    var confirmations by remember { mutableStateOf<Map<String, SleepConfirmation>>(emptyMap()) }
    var archivedRecords by remember { mutableStateOf<List<ArchivedSleepRecord>>(emptyList()) }
    var summaryError by remember { mutableStateOf<String?>(null) }
    val zone = report?.zone ?: ZoneId.systemDefault()
    val summaryToday = Instant.ofEpochMilli(report?.now ?: System.currentTimeMillis())
        .atZone(zone).toLocalDate()

    LaunchedEffect(report, revision, summaryToday, days, selectedMonth) {
        try {
            val loaded = withContext(Dispatchers.IO) {
                val allArchived = MonthlyUsageArchiveStore.getAllDailyRecords(context)
                val parsedArchived = allArchived.values.mapNotNull { rec ->
                    val bed = rec.bedtimeMinute ?: return@mapNotNull null
                    val wake = rec.wakeupMinute ?: return@mapNotNull null
                    val d = runCatching { LocalDate.parse(rec.date) }.getOrNull() ?: return@mapNotNull null
                    ArchivedSleepRecord(wakeDate = d, bedtimeMinute = bed, wakeupMinute = wake)
                }
                val monthDates = selectedMonth?.let { ym ->
                    (1..ym.lengthOfMonth()).map { ym.atDay(it).toString() }
                }.orEmpty()
                val dates = (
                    (0L..maxOf(30L, days.toLong())).map { summaryToday.minusDays(it).toString() } +
                        monthDates +
                        report?.segments.orEmpty().map { it.wakeDate.toString() } +
                        allArchived.keys
                    ).distinct()
                val confs = confirmationService.readDates(dates)
                parsedArchived to confs
            }
            archivedRecords = loaded.first
            confirmations = loaded.second
            summaryError = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            summaryError = "수면 확인 기록 조회 실패 · 아래 값은 갱신되지 않았을 수 있습니다"
        }
    }

    val mergedSleep = remember(report, archivedRecords, confirmations, zone) {
        CalendarDayCyclePolicy.mergeArchivedSleepData(
            liveSegments = report?.segments.orEmpty(),
            liveCandidates = report?.candidates.orEmpty(),
            archivedRecords = archivedRecords,
            confirmations = confirmations,
            zone = zone
        )
    }

    val isDark = LocalDarkTheme.current
    val cardContentColor = if (isDark) Color(0xFFE6EFE8) else Color(0xFF241E19)
    val nowZdt = remember(report?.now, zone) {
        Instant.ofEpochMilli(report?.now ?: System.currentTimeMillis()).atZone(zone)
    }
    val bedtimeEstimate = remember(confirmations, mergedSleep.candidates, zone) {
        SleepSummaryPolicy.estimateBedtimeWindow(
            confirmations = confirmations,
            candidates = mergedSleep.candidates,
            zone = zone
        )
    }
    val weeklySleepProfile = remember(confirmations, mergedSleep.candidates, zone) {
        SleepSummaryPolicy.estimateWeeklySleepProfile(
            confirmations = confirmations,
            candidates = mergedSleep.candidates,
            zone = zone
        )
    }
    val rankedMergedSleep = remember(mergedSleep, weeklySleepProfile, zone) {
        applyPlausibilityRanking(mergedSleep, weeklySleepProfile, zone)
    }
    val adaptiveTarget = remember(weeklySleepProfile, nowZdt) {
        SleepSummaryPolicy.getAdaptiveBedtimeTarget(
            weeklyProfile = weeklySleepProfile,
            now = nowZdt
        )
    }

    ItvTactileCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        containerColor = ItvCardSurface,
        contentColor = cardContentColor,
        borderColor = ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = 2.dp,
        shadowOffsetX = 2.dp,
        shadowOffsetY = 4.dp
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SleepWeeklyRhythmSection(
                adaptiveTarget = adaptiveTarget,
                weeklySleepProfile = weeklySleepProfile,
                isDark = isDark,
                cardContentColor = cardContentColor
            )
            if (bedtimeEstimate != null) {
                SleepAverageBedtimeSection(
                    bedtimeEstimate = bedtimeEstimate,
                    isDark = isDark
                )
            }
            SleepRecordsAndClockSection(
                report = report,
                error = error,
                summaryError = summaryError,
                days = days,
                selectedMonth = selectedMonth,
                summaryToday = summaryToday,
                zone = zone,
                mergedSleep = rankedMergedSleep,
                confirmations = confirmations,
                isDark = isDark,
                cardContentColor = cardContentColor,
                onSaved = {
                    revision++
                    onSleepDataChanged()
                }
            )
        }
    }
}

@Composable
private fun SleepWeeklyRhythmSection(
    adaptiveTarget: SleepSummaryPolicy.AdaptiveBedtimeTarget,
    weeklySleepProfile: SleepSummaryPolicy.WeeklySleepProfile?,
    isDark: Boolean,
    cardContentColor: Color
) {
    var showSleepRhythmHelp by remember { mutableStateOf(false) }

            // 1. 요일별 수면 리듬 & 내일 취침 예측 카드
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ItvInsetSurface,
                border = BorderStroke(1.dp, ItvLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "내 요일별 수면 리듬 & 취침 예측",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332)
                        )
                        Spacer(Modifier.weight(1f))
                        HelpBadgeButton(isDark = isDark) { showSleepRhythmHelp = true }
                    }

                    // Adaptive Target Highlight Banner (오늘 밤 추정 취침 & 기상 기준 권장 취침)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isDark) Color(0xFF22362B) else Color(0xFFE1F3E6),
                        border = BorderStroke(1.dp, if (isDark) Color(0xFF4A735A) else Color(0xFF97CDA8)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "🌙 오늘 밤 추정 취침:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFFE2EBE4) else Color(0xFF1B4332)
                                )
                                Text(
                                    "%02d:%02d".format(adaptiveTarget.targetHour, adaptiveTarget.targetMinute),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (isDark) Color(0xFF5ED38C) else Color(0xFF2D6A4F)
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "예상 기상 %02d:%02d".format(
                                        adaptiveTarget.expectedWakeHour,
                                        adaptiveTarget.expectedWakeMinute
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "✨ 기상 기준 권장 취침:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDark) Color(0xFFCDE6D6) else Color(0xFF2D5A44)
                                )
                                Text(
                                    adaptiveTarget.formatRecommendedRange(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332)
                                )
                                Text(
                                    "(7~8시간 수면 기준)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                                )
                            }
                            Text(
                                "• ${adaptiveTarget.sourceDescription}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                            )
                        }
                    }

                    // 7-day Monday ~ Sunday Horizontal Chips
                    Text(
                        "요일별 기상 시각 & 수면 패턴",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isDark) Color(0xFFE2EBE4) else Color(0xFF243025)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SLEEP_DAYS_OF_WEEK.forEach { (dow, dowName) ->
                            val profile = weeklySleepProfile?.dayProfiles?.get(dow)
                            val isTargetTomorrow = dow == adaptiveTarget.targetWakeDayOfWeek
                            val chipBg = when {
                                isTargetTomorrow -> if (isDark) Color(0xFF2D4B3A) else Color(0xFFCBEBD5)
                                profile != null -> if (isDark) Color(0xFF24332A) else Color.White
                                else -> if (isDark) Color(0xFF1B241F) else Color(0xFFF1ECE3)
                            }
                            val chipBorder = when {
                                isTargetTomorrow -> if (isDark) Color(0xFF5ED38C) else Color(0xFF237A4B)
                                profile != null -> if (isDark) Color(0xFF40594A) else Color(0xFFCFC5B6)
                                else -> if (isDark) Color(0xFF2C3B32) else Color(0xFFDAD1C3)
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = chipBg,
                                border = BorderStroke(if (isTargetTomorrow) 1.5.dp else 1.dp, chipBorder),
                                modifier = Modifier.width(68.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            dowName,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when (dow) {
                                                DayOfWeek.SUNDAY -> Color(0xFFE53935)
                                                DayOfWeek.SATURDAY -> Color(0xFF1E88E5)
                                                else -> cardContentColor
                                            }
                                        )
                                        if (isTargetTomorrow) {
                                            Text(
                                                "내일",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDark) Color(0xFF5ED38C) else Color(0xFF2E7D32)
                                            )
                                        }
                                    }
                                    if (profile != null) {
                                        Text(
                                            "%02d:%02d".format(profile.avgWakeHour, profile.avgWakeMinute),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332)
                                        )
                                        Text(
                                            "기상",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                                        )
                                        Text(
                                            "${profile.avgDurationMinutes / 60}h (${profile.validCount}일)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                                        )
                                    } else {
                                        Text(
                                            "-",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) Color(0xFF6B7E72) else Color(0xFF9E9E9E)
                                        )
                                        Text(
                                            "미기록",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            color = if (isDark) Color(0xFF6B7E72) else Color(0xFF9E9E9E)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showSleepRhythmHelp) {
                SleepRhythmHelpDialog(
                    isDark = isDark,
                    onDismiss = { showSleepRhythmHelp = false }
                )
            }

}

@Composable
private fun SleepAverageBedtimeSection(
    bedtimeEstimate: SleepSummaryPolicy.EstimatedBedtimeWindow,
    isDark: Boolean
) {
    var showBedtimeEstimateHelp by remember { mutableStateOf(false) }

            // 2. 평소 추정 취침 시각 (전체 평균)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ItvInsetSurface,
                border = BorderStroke(1.dp, ItvLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "평소 추정 취침 시각 (전체 평균)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332)
                        )
                        Spacer(Modifier.width(6.dp))
                        HelpBadgeButton(isDark = isDark, compact = true) { showBedtimeEstimateHelp = true }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${bedtimeEstimate.validCount}일 반영",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                        )
                    }
                    Text(
                        text = "평균 취침 %02d:%02d ~ 기상 %02d:%02d (평균 %d시간 %d분)".format(
                            bedtimeEstimate.avgStartHour, bedtimeEstimate.avgStartMinute,
                            bedtimeEstimate.avgEndHour, bedtimeEstimate.avgEndMinute,
                            bedtimeEstimate.avgDurationMinutes / 60L, bedtimeEstimate.avgDurationMinutes % 60L
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) Color(0xFF5ED38C) else Color(0xFF2D6A4F)
                    )
                }
            }

            if (showBedtimeEstimateHelp) {
                PauseSeasonalMotionWhileActive()
                com.example.itv.presentation.components.ItvTactileConfirmDialog(
                    onDismiss = { showBedtimeEstimateHelp = false },
                    title = "평소 취침 시각 안내",
                    icon = "?",
                    confirmLabel = "확인했어요",
                    dismissLabel = null,
                    onConfirm = { showBedtimeEstimateHelp = false }
                ) {
                    SleepHelpItemBox(
                        title = "평균 계산 기준",
                        body = "직접 확인한 기록과 자동 감지·보관 기록을 합쳐 계산해요.",
                        isDark = isDark
                    )
                    SleepHelpItemBox(
                        title = "활용 방식",
                        body = "야간 취침 개입과 캘린더 점수 기준으로 사용해요.",
                        isDark = isDark
                    )
                }
            }
}

@Composable
private fun SleepRecordsAndClockSection(
    report: NightReport?,
    error: String?,
    summaryError: String?,
    days: Int,
    selectedMonth: YearMonth?,
    summaryToday: LocalDate,
    zone: ZoneId,
    mergedSleep: MergedSleepData,
    confirmations: Map<String, SleepConfirmation>,
    isDark: Boolean,
    cardContentColor: Color,
    onSaved: () -> Unit
) {
    var showSleepClockHelp by remember { mutableStateOf(false) }

            // 3. 수면 기록 & 비사용 시계 섹션 (사용자 확인 우선·평균 규칙 등은 ? 아이콘 안에 정리)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        selectedMonth != null -> "${selectedMonth.year}년 ${selectedMonth.monthValue}월 수면 기록"
                        days == 1 -> "오늘의 수면 기록"
                        else -> "최근 ${days}일 수면 기록"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332)
                )
                Spacer(Modifier.weight(1f))
                HelpBadgeButton(isDark = isDark) { showSleepClockHelp = true }
            }

            val segmentsByDate = remember(mergedSleep) {
                buildMap<LocalDate, NightSegment> {
                    for (seg in mergedSleep.segments) {
                        if (seg.end != null && !containsKey(seg.wakeDate)) {
                            put(seg.wakeDate, seg)
                        }
                    }
                }
            }
            val candidatesByDate = remember(mergedSleep) {
                mergedSleep.candidates.filter { it.end != null }.groupBy { it.wakeDate }
            }

            if (selectedMonth != null) {
                val monthStats = remember(selectedMonth, summaryToday, segmentsByDate, confirmations) {
                    val todayMonth = YearMonth.from(summaryToday)
                    val monthDates = when {
                        selectedMonth.isAfter(todayMonth) -> emptyList()
                        selectedMonth == todayMonth -> (1..summaryToday.dayOfMonth).map { selectedMonth.atDay(it) }
                        else -> (1..selectedMonth.lengthOfMonth()).map { selectedMonth.atDay(it) }
                    }
                    val monthMinutes = monthDates.map { date ->
                        SleepSummaryPolicy.minutes(date, segmentsByDate[date]?.minutes, confirmations)
                    }
                    Triple(
                        SleepSummaryPolicy.average(monthMinutes)?.roundToLong(),
                        monthMinutes.count { it != null },
                        monthDates.size
                    )
                }
                val (averageRounded, recordedCount, totalMonthDays) = monthStats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (averageRounded == null) {
                            "${selectedMonth.monthValue}월 평균 수면: 기록 없음"
                        } else {
                            "${selectedMonth.monthValue}월 평균 수면 ${averageRounded / 60}시간 ${averageRounded % 60}분"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${recordedCount}/${totalMonthDays}일",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                    )
                }
            } else if (days != 1) {
                val averageDays = if (days == 30) 30 else 7
                val recentStats = remember(averageDays, summaryToday, segmentsByDate, confirmations) {
                    val recentMinutes = (1L..averageDays.toLong()).map { offset ->
                        val date = summaryToday.minusDays(offset)
                        SleepSummaryPolicy.minutes(date, segmentsByDate[date]?.minutes, confirmations)
                    }
                    SleepSummaryPolicy.average(recentMinutes)?.roundToLong() to recentMinutes.count { it != null }
                }
                val (averageRounded, recordedCount) = recentStats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (averageRounded == null) {
                            "평균 수면: 기록 없음"
                        } else {
                            "평균 수면 ${averageRounded / 60}시간 ${averageRounded % 60}분"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${recordedCount}/${averageDays}일",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) Color(0xFFA5C4B5) else Color(0xFF52796F)
                    )
                }
            }

            summaryError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            val today = summaryToday
            val rows = remember(mergedSleep, selectedMonth, days, today) {
                mergedSleep.segments.filter {
                    it.end != null && when {
                        selectedMonth != null ->
                            YearMonth.from(it.wakeDate) == selectedMonth && !it.wakeDate.isAfter(today)
                        days == 1 -> it.wakeDate == today
                        else -> it.wakeDate >= today.minusDays(days.toLong()) && it.wakeDate < today
                    }
                }.sortedByDescending { it.wakeDate }
            }

            val showBarChart = selectedMonth != null || days != 1
            var selectedDateKey by rememberSaveable(days, selectedMonth?.toString()) { mutableStateOf<String?>(null) }
            var clockCollapsed by rememberSaveable(days, selectedMonth?.toString()) { mutableStateOf(false) }
            val selectedDate = selectedDateKey?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val selected = when {
                selectedMonth != null -> if (clockCollapsed) null else (rows.firstOrNull { it.wakeDate == selectedDate } ?: rows.firstOrNull())
                days == 1 -> rows.firstOrNull()
                else -> rows.firstOrNull { it.wakeDate == selectedDate }
            }

            when {
                error != null -> Text("기록 조회 불가 · 사용 정보 권한을 확인해 주세요.")
                report == null && rows.isEmpty() -> Text("기록 조회 중…")
                rows.isEmpty() -> Text(
                    if (selectedMonth != null) {
                        "${selectedMonth.year}년 ${selectedMonth.monthValue}월에는 표시할 완료된 수면 기록이 아직 없습니다."
                    } else {
                        "표시할 완료된 수면 기록이 아직 없습니다."
                    }
                )
                else -> {
                    if (showBarChart) {
                        val legendDirectColor = if (isDark) Color(0xFF5C7CFA) else Color(0xFF3B5BDB)
                        val legendAutoColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
                        val legendUnselectedColor = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8)
                        val chartBoxBg = ItvInsetSurface
                        val gridColor = if (isDark) Color(0xFF314539) else Color(0xFFD9D0C3)
                        val boxBorderColor = if (isDark) Color(0xFF2E4035) else Color(0xFFD6CEC0)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(Modifier.size(10.dp).background(legendDirectColor, RoundedCornerShape(2.dp)))
                                Text("직접 선택", style = MaterialTheme.typography.labelSmall)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(Modifier.size(10.dp).background(legendAutoColor, RoundedCornerShape(2.dp)))
                                Text("자동 반영", style = MaterialTheme.typography.labelSmall)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(Modifier.size(10.dp).background(legendUnselectedColor, RoundedCornerShape(2.dp)))
                                Text("미선택", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.width(40.dp)) {
                                Box(Modifier.height(200.dp)) {
                                    for (tick in 0..5) Text(
                                        "${10 - tick * 2}",
                                        modifier = Modifier.offset(y = (tick * 40 - 8).dp),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Text("시간", style = MaterialTheme.typography.labelSmall)
                            }
                            LazyRow(
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    items = rows,
                                    key = { it.wakeDate.toString() },
                                    contentType = { "sleep_bar" }
                                ) { row ->
                                    val shownMinutes = SleepSummaryPolicy.minutes(row.wakeDate, row.minutes, confirmations) ?: row.minutes
                                    val conf = confirmations[row.wakeDate.toString()]
                                    val dayCandidateCount = candidatesByDate[row.wakeDate]?.size ?: 0
                                    val barColor = when {
                                        conf?.choice == "SLEEP" -> legendDirectColor
                                        conf == null && dayCandidateCount == 1 -> legendAutoColor
                                        else -> legendUnselectedColor
                                    }
                                    val isBarSelected = selected?.wakeDate == row.wakeDate
                                    Column(
                                        Modifier.clickable {
                                            selectedDateKey = row.wakeDate.toString()
                                            clockCollapsed = false
                                        },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            Modifier
                                                .width(54.dp)
                                                .height(200.dp)
                                                .background(chartBoxBg, RoundedCornerShape(8.dp))
                                                .border(
                                                    width = if (isBarSelected) 2.dp else 1.dp,
                                                    color = if (isBarSelected) ItvGreen else boxBorderColor,
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .drawWithCache {
                                                    val w = size.width
                                                    val h = size.height
                                                    onDrawBehind {
                                                        for (tick in 0..5) {
                                                            val y = h * tick / 5f
                                                            drawLine(gridColor, Offset(0f, y), Offset(w, y))
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.BottomCenter
                                        ) {
                                            Box(
                                                Modifier
                                                    .width(22.dp)
                                                    .height((shownMinutes / 60.0).coerceIn(0.0, 10.0).toFloat().times(20).dp)
                                                    .background(barColor, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                            )
                                        }
                                        val roundedMins = shownMinutes.roundToLong()
                                        Text(
                                            "${roundedMins / 60}시간 ${roundedMins % 60}분",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isBarSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                        Text(
                                            "${row.wakeDate.monthValue}.${row.wakeDate.dayOfMonth}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isBarSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isBarSelected) ItvGreen else cardContentColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showBarChart && selected != null) {
                        TextButton(onClick = {
                            if (selectedMonth != null) clockCollapsed = true else selectedDateKey = null
                        }) { Text("비사용 시계 상세 접기") }
                    }

                    selected?.let { row ->
                        val minutes = (SleepSummaryPolicy.minutes(row.wakeDate, row.minutes, confirmations) ?: row.minutes).roundToLong()
                        Text(
                            "${row.wakeDate.monthValue}.${row.wakeDate.dayOfMonth} · 수면 ${minutes / 60}시간 ${minutes % 60}분",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val otherCandidates = remember(candidatesByDate, row) {
                            candidatesByDate[row.wakeDate].orEmpty()
                                .filter { !(it.start == row.start && it.end == row.end) }
                                .sortedBy { it.start }
                        }
                        val confirmation = confirmations[row.wakeDate.toString()]
                        val displayRow = if (confirmation?.choice == "SLEEP" && confirmation.startMs != null && confirmation.endMs != null) {
                            row.copy(
                                start = confirmation.startMs,
                                end = confirmation.endMs,
                                minutes = (confirmation.endMs - confirmation.startMs) / 60000.0,
                                briefWakeCount = (listOf(row) + otherCandidates).firstOrNull {
                                    it.start == confirmation.startMs && it.end == confirmation.endMs
                                }?.briefWakeCount ?: 0
                            )
                        } else {
                            row
                        }
                        SleepClock(
                            displayRow,
                            zone,
                            if (confirmation == null) otherCandidates else emptyList(),
                            showMain = confirmation?.choice != "NOT_SLEEP",
                            confirmed = confirmation != null
                        )
                        SleepConfirmationPanel(
                            row.wakeDate,
                            zone,
                            listOf(row) + otherCandidates,
                            onSaved = onSaved
                        )
                    }
                }
            }

            if (showSleepClockHelp) {
                SleepRulesHelpDialog(
                    title = "수면 기록 및 비사용 시계 안내",
                    onDismiss = { showSleepClockHelp = false }
                )
            }
}

@Composable
private fun HelpBadgeButton(
    isDark: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
        color = if (isDark) Color(0xFF3E5445) else Color(0xFFD8EED2),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = "?",
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = 2.dp
            ),
            fontWeight = FontWeight.Bold,
            color = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332),
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun SleepHelpItemBox(
    title: String,
    body: String,
    isDark: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ItvInsetSurface,
        border = BorderStroke(1.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (isDark) Color(0xFF85E3B3) else Color(0xFF1B4332)
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 17.sp,
                color = if (isDark) Color(0xFFD5E3DA) else Color(0xFF334237)
            )
        }
    }
}

@Composable
private fun SleepRulesHelpDialog(
    title: String,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    ItvTactileDialog(
        onDismiss = onDismiss,
        title = title,
        icon = "🌙",
        subtitle = "자동 감지·직접 선택이 이렇게 반영돼요",
        bodyVerticalArrangement = Arrangement.spacedBy(8.dp),
        confirmLabel = "확인"
    ) {
        SleepHelpItemBox(
            title = "사용자 확인 우선",
            body = "직접 선택·입력하거나 '수면 없음'으로 표시한 기록을 가장 먼저 반영해요.",
            isDark = isDark
        )
        SleepHelpItemBox(
            title = "자동 수면 감지",
            body = "밤사이 3시간 이상 화면을 끈 구간을 수면 후보로 찾아요.",
            isDark = isDark
        )
        SleepHelpItemBox(
            title = "애매한 날 알림",
            body = "후보가 여러 개 겹쳐 자동 선택이 어려우면 알림으로 선택을 안내해요.",
            isDark = isDark
        )
        SleepHelpItemBox(
            title = "막대 색상 구분",
            body = "파랑은 직접 선택, 초록은 자동 반영, 회색은 선택 대기 상태예요.",
            isDark = isDark
        )
        SleepHelpItemBox(
            title = "평균 계산 & 보관",
            body = "미기록 날은 평균에서 빼고, 앱이 최대 6개월 기록을 함께 보관해요.",
            isDark = isDark
        )
    }
}

@Composable
internal fun SleepClock(
    row: NightSegment,
    zone: ZoneId,
    others: List<NightSegment>,
    showMain: Boolean = true,
    confirmed: Boolean = false,
    showHeading: Boolean = true,
    onPick: ((NightSegment) -> Unit)? = null
) {
    var bubbleText by remember(row.start, row.end, others) { mutableStateOf<String?>(null) }
    var bubbleColor by remember { mutableStateOf(Color(0xFF35443B)) }
    val start = Instant.ofEpochMilli(row.start).atZone(zone)
    val end = Instant.ofEpochMilli(row.end!!).atZone(zone)
    val isDark = LocalDarkTheme.current
    val startMinute = start.hour * 60 + start.minute + start.second / 60f
    val sweep = (row.minutes / 1440.0 * 360).coerceIn(0.0, 360.0).toFloat()
    val startAngle = startMinute / 1440f * 360 - 90
    val midpoint = Math.toRadians((startAngle + sweep / 2).toDouble())
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showHeading) Text("24시간 비사용 시계", style = MaterialTheme.typography.titleMedium)
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            bubbleText?.let { message ->
                Popup(
                    alignment = Alignment.TopCenter,
                    offset = IntOffset(0, -24),
                    onDismissRequest = { bubbleText = null },
                    properties = PopupProperties(
                        focusable = false,
                        dismissOnBackPress = true,
                        dismissOnClickOutside = true
                    )
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = bubbleColor,
                        shadowElevation = 6.dp,
                        border = BorderStroke(2.dp, bubbleColor)
                    ) {
                        Text(
                            text = message,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            val clockBorderColor = if (isDark) Color(0xFF3B5344) else Color(0xFF2A3B31)
            val otherArcSpecs = remember(others, zone) {
                others.map { candidate ->
                    val candidateStart = Instant.ofEpochMilli(candidate.start).atZone(zone)
                    val minute = candidateStart.hour * 60 + candidateStart.minute + candidateStart.second / 60f
                    val candidateStartAngle = minute / 1440f * 360f - 90f
                    val candidateSweep = (candidate.minutes / 1440.0 * 360.0).coerceIn(0.0, 360.0).toFloat()
                    candidateStartAngle to candidateSweep
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer()
                    .drawWithCache {
                        val diameter = size.minDimension * 0.78f
                        val radius = diameter / 2f
                        val borderRadius = radius + 8.dp.toPx()
                        val arcTopLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        val arcSize = Size(diameter, diameter)
                        val centerPt = Offset(size.width / 2f, size.height / 2f)
                        val tickStrokePx = 2.dp.toPx()
                        val outerR = radius - 5.dp.toPx()
                        val majorInnerR = outerR - 10.dp.toPx()
                        val minorInnerR = outerR - 4.dp.toPx()
                        val tickLines = List(24) { hour ->
                            val angle = Math.toRadians(hour * 15.0 - 90.0)
                            val c = cos(angle).toFloat()
                            val s = sin(angle).toFloat()
                            val innerR = if (hour % 6 == 0) majorInnerR else minorInnerR
                            Offset(centerPt.x + c * innerR, centerPt.y + s * innerR) to
                                Offset(centerPt.x + c * outerR, centerPt.y + s * outerR)
                        }
                        onDrawBehind {
                            drawCircle(clockBorderColor, radius = borderRadius, center = centerPt)
                            drawCircle(Color(0xFF66B978), radius = radius, center = centerPt)
                            // All candidates share the end date; draw alternatives first, main last.
                            for (i in otherArcSpecs.indices) {
                                val (cStart, cSweep) = otherArcSpecs[i]
                                drawArc(
                                    Color(0xFFF39A38),
                                    cStart,
                                    cSweep,
                                    true,
                                    topLeft = arcTopLeft,
                                    size = arcSize
                                )
                            }
                            if (showMain) {
                                drawArc(
                                    Color(0xFFE35D62),
                                    startAngle,
                                    sweep,
                                    true,
                                    topLeft = arcTopLeft,
                                    size = arcSize
                                )
                            }
                            for (i in tickLines.indices) {
                                val (p0, p1) = tickLines[i]
                                drawLine(Color.White, p0, p1, tickStrokePx)
                            }
                        }
                    }
                    .pointerInput(row.start, row.end, zone, others, showMain, confirmed, onPick) {
                        detectTapGestures { point ->
                            val dx = point.x - size.width / 2f
                            val dy = point.y - size.height / 2f
                            val radius = minOf(size.width, size.height) * 0.78f / 2f
                            val angle = ((Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0)
                            fun contains(segment: NightSegment): Boolean {
                                val local = Instant.ofEpochMilli(segment.start).atZone(zone)
                                val minute = local.hour * 60 + local.minute + local.second / 60f
                                val beginning = minute / 1440.0 * 360.0 - 90.0
                                val extent = (segment.minutes / 1440.0 * 360.0).coerceIn(0.0, 360.0)
                                return (angle - beginning + 720.0) % 360.0 <= extent
                            }
                            if (dx * dx + dy * dy <= radius * radius) {
                                val picked = if (showMain && contains(row)) row
                                else others.lastOrNull { contains(it) }
                                if (onPick != null) {
                                    picked?.let { onPick(it) }
                                    return@detectTapGestures
                                }
                                when {
                                    showMain && contains(row) -> {
                                        bubbleText = if (confirmed) "내가 선택한 주 수면" else "가장 긴 자동 수면 후보"
                                        bubbleColor = Color(0xFFE35D62)
                                    }
                                    others.any { contains(it) } -> {
                                        bubbleText = "같은 날짜의 다른 수면 후보"
                                        bubbleColor = Color(0xFFF39A38)
                                    }
                                    else -> {
                                        bubbleText = if (confirmed) "주 수면 외 시간 · 사용시간 아님" else "수면 후보 밖 시간 · 사용시간 아님"
                                        bubbleColor = Color(0xFF66B978)
                                    }
                                }
                            } else {
                                bubbleText = null
                            }
                        }
                    }
            )
            Text("00", Modifier.align(Alignment.TopCenter), style = MaterialTheme.typography.labelMedium)
            Text("06", Modifier.align(Alignment.CenterEnd), style = MaterialTheme.typography.labelMedium)
            Text("12", Modifier.align(Alignment.BottomCenter), style = MaterialTheme.typography.labelMedium)
            Text("18", Modifier.align(Alignment.CenterStart), style = MaterialTheme.typography.labelMedium)
            if (showMain) {
                Column(
                    Modifier.offset(
                        x = (cos(midpoint) * 60).toFloat().dp,
                        y = (sin(midpoint) * 60).toFloat().dp
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Zzz",
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${row.briefWakeCount}회",
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
        if (showMain) {
            Text(
                "${start.monthValue}월 ${start.dayOfMonth}일 %02d:%02d ~ ${end.monthValue}월 ${end.dayOfMonth}일 %02d:%02d".format(
                    start.hour, start.minute, end.hour, end.minute
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TonightCustomWakeTimeDialog(
    initialHour: Int,
    initialMinute: Int,
    isDark: Boolean,
    titleGreen: Color,
    mutedText: Color,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedHour by remember { mutableIntStateOf(initialHour.coerceIn(4, 13)) }
    var selectedMinute by remember { mutableIntStateOf((initialMinute / 10) * 10) }

    val previewRange = remember(selectedHour, selectedMinute) {
        SleepSummaryPolicy.computeRecommendedBedtimeRange(selectedHour, selectedMinute)
    }

    ItvTactileDialog(
        title = "☀️ 내일 기상 시각 1회 지정",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "내일만 평소와 다르게 일어나는 날이라면 기상 시각을 알려주세요. 오늘 밤 권장 취침 구간만 자동으로 맞춰지고 내일 초기화돼요.",
                style = MaterialTheme.typography.bodySmall,
                color = mutedText,
                lineHeight = 18.sp
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ItvInsetSurface,
                border = BorderStroke(1.dp, ItvLine),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("시", style = MaterialTheme.typography.labelSmall, color = mutedText)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { selectedHour = if (selectedHour <= 4) 13 else selectedHour - 1 },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.defaultMinSize(minWidth = 38.dp, minHeight = 34.dp)
                                ) { Text("−") }
                                Text(
                                    text = "%02d".format(selectedHour),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = titleGreen
                                )
                                OutlinedButton(
                                    onClick = { selectedHour = if (selectedHour >= 13) 4 else selectedHour + 1 },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.defaultMinSize(minWidth = 38.dp, minHeight = 34.dp)
                                ) { Text("+") }
                            }
                        }

                        Text(
                            text = ":",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = mutedText,
                            modifier = Modifier.padding(top = 14.dp)
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("분", style = MaterialTheme.typography.labelSmall, color = mutedText)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { selectedMinute = (selectedMinute + 50) % 60 },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.defaultMinSize(minWidth = 38.dp, minHeight = 34.dp)
                                ) { Text("−") }
                                Text(
                                    text = "%02d".format(selectedMinute),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = titleGreen
                                )
                                OutlinedButton(
                                    onClick = { selectedMinute = (selectedMinute + 10) % 60 },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.defaultMinSize(minWidth = 38.dp, minHeight = 34.dp)
                                ) { Text("+") }
                            }
                        }
                    }

                    Text(
                        text = "추천 취침 구간: %02d:%02d ~ %02d:%02d (7~8시간 수면)".format(
                            previewRange.startHour,
                            previewRange.startMinute,
                            previewRange.endHour,
                            previewRange.endMinute
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) Color(0xFF9EE6B6) else ItvGreen
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ItvTactileButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    containerColor = ItvInsetSurface,
                    contentColor = mutedText
                ) {
                    Text("취소", fontWeight = FontWeight.Bold)
                }
                ItvTactileButton(
                    onClick = { onConfirm(selectedHour, selectedMinute) },
                    modifier = Modifier.weight(1f),
                    containerColor = ItvGreen,
                    contentColor = Color.White
                ) {
                    Text("오늘만 적용", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
