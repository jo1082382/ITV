package com.example.itv.presentation.goal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.infrastructure.customization.AppCustomizationStore
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.infrastructure.storage.CalendarHealthLoader
import com.example.itv.infrastructure.theme.UserThemeStore
import com.example.itv.presentation.components.*
import com.example.itv.presentation.navigation.ItvMainScreen
import com.example.itv.presentation.usage.DailyStampPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.YearMonth
import kotlin.time.Duration.Companion.milliseconds

private const val OWNER = "demo-guest"

private data class Preset(val label: String, val first: Int, val second: Int = 0)
private val dailyPresets = listOf(Preset("1시간", 1), Preset("2시간", 2), Preset("3시간", 3), Preset("4시간", 4))
private val bedtimePresets = listOf(Preset("22:00", 22), Preset("23:00", 23), Preset("00:00", 0), Preset("01:00", 1))
private val breakPresets = listOf(
    Preset("15분 / 3분 휴식", 15, 3),
    Preset("30분 / 5분 휴식", 30, 5),
    Preset("45분 / 10분 휴식", 45, 10),
    Preset("60분 / 10분 휴식", 60, 10)
)

@Composable
fun GoalSettingsScreen(
    viewModel: GoalSettingsViewModel,
    modifier: Modifier = Modifier,
    skipStartupIntro: Boolean = false
) {
    val context = LocalContext.current
    val repository = viewModel.repository
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var startupIntroDone by rememberSaveable { mutableStateOf(skipStartupIntro) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var home by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf("home") }
    var openedFromMain by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(skipStartupIntro) {
        if (skipStartupIntro) {
            startupIntroDone = true
        }
    }

    var dailyOn by remember { mutableStateOf(false) }
    var dailyChoice by remember { mutableStateOf(2) } // 기본 추천: 3시간
    var hours by remember { mutableStateOf("3") }
    var minutes by remember { mutableStateOf("0") }
    var bedtimeOn by remember { mutableStateOf(false) }
    var bedtimeChoice by remember { mutableStateOf(1) } // 기본 추천: 23:00
    var bedHour by remember { mutableStateOf("23") }
    var bedMinute by remember { mutableStateOf("0") }
    var breakOn by remember { mutableStateOf(false) }
    var breakChoice by remember { mutableStateOf(1) } // 기본 추천: 30분 / 5분 휴식
    var useMinutes by remember { mutableStateOf("30") }
    var restMinutes by remember { mutableStateOf("5") }
    // Preserve any non-default metric/scope from the existing database.
    var breakMetric by remember { mutableStateOf("CONFIRMED_SHORTFORM") }
    var breakPackage by remember { mutableStateOf<String?>("com.instagram.android") }

    LaunchedEffect(viewModel) {
        try {
            // 기상 인트로 동안 테마·꾸미기·리워드 저장소와 이번 달 캘린더 캐시를 함께 워밍업하여
            // 메인 진입 직후 중복 로딩(자는 강아지 두 번 표시)을 제거합니다.
            AppCustomizationStore.initialize(context)
            UserThemeStore.initialize(context)
            UserRewardStore.getReward(context)
            CalendarRewardStore.getSnapshot(context)
            viewModel.initialize()
            repository.snapshot(OWNER).let { snapshot ->
                snapshot.daily?.let { (goal, detail) ->
                    dailyOn = goal.enabled
                    hours = (detail.dailyLimitSeconds / 3600).toString()
                    minutes = ((detail.dailyLimitSeconds % 3600) / 60).toString()
                    dailyChoice = dailyPresets.indexOfFirst { it.first * 3600L == detail.dailyLimitSeconds }.let { if (it < 0) 4 else it }
                    // Keep this screen minute-based; never silently truncate second-level values.
                    require(detail.dailyLimitSeconds % 60L == 0L) { "초 단위 하루 목표는 현재 분 단위 화면에서 편집할 수 없습니다." }
                }
                snapshot.bedtime?.let { (goal, detail) ->
                    bedtimeOn = goal.enabled
                    bedHour = (detail.localMinuteOfDay / 60).toString()
                    bedMinute = (detail.localMinuteOfDay % 60).toString()
                    bedtimeChoice = bedtimePresets.indexOfFirst { it.first * 60 + it.second == detail.localMinuteOfDay }.let { if (it < 0) 4 else it }
                }
                snapshot.usageBreak?.let { (goal, detail) ->
                    breakOn = goal.enabled
                    require(detail.usageThresholdSeconds % 60L == 0L && detail.breakDurationSeconds % 60L == 0L) { "초 단위 휴식 목표는 현재 분 단위 화면에서 편집할 수 없습니다." }
                    require(detail.accumulationPolicy == "CURRENT_SESSION") { "지원하지 않는 사용량 누적 정책입니다." }
                    useMinutes = (detail.usageThresholdSeconds / 60).toString()
                    restMinutes = (detail.breakDurationSeconds / 60).toString()
                    breakMetric = detail.usageMetric
                    breakPackage = detail.scopePackageName
                    breakChoice = breakPresets.indexOfFirst { it.first * 60L == detail.usageThresholdSeconds && it.second * 60L == detail.breakDurationSeconds }.let { if (it < 0) 4 else it }
                }
            }
            val isSetupDone = viewModel.setupCompleted()
            home = isSetupDone
            ready = true

            // 이번 달 캘린더 캐시가 아직 비어 있으면 기상 인트로가 재생되는 동안 미리 워밍업
            val today = LocalDate.now()
            val stampedDates = DailyStampPrefs.getStampedDates(context)
            val alreadyCached = CalendarHealthLoader.getCachedMonth(YearMonth.from(today), today, stampedDates) != null
            if (!alreadyCached) {
                if (isSetupDone && !skipStartupIntro) {
                    withTimeoutOrNull(2_400.milliseconds) {
                        runCatching { CalendarHealthLoader.preloadCurrentMonth(context) }
                    }
                } else {
                    launch(Dispatchers.IO) {
                        runCatching { CalendarHealthLoader.preloadCurrentMonth(context) }
                    }
                }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = "불러오기 실패: ${e.message}" }
        finally { loading = false }
    }

    fun submit(skip: Boolean) {
        scope.launch {
            busy = true
            error = null
            try {
                // Validate all active inputs before beginning any writes.
                val dailySeconds = if (!skip && dailyOn) {
                    if (dailyChoice < 4) dailyPresets[dailyChoice].first * 3600L
                    else {
                        val h = hours.toIntOrNull()
                        val m = minutes.toIntOrNull()
                        require(h != null && h in 0..24 && m != null && m in 0..59 && (h < 24 || m == 0)) { "하루 사용시간은 0~24시간이며 분은 0~59로 입력해 주세요." }
                        h * 3600L + m * 60L
                    }
                } else null
                val bedtimeValue = if (!skip && bedtimeOn) {
                    if (bedtimeChoice < 4) bedtimePresets[bedtimeChoice].let { it.first to it.second }
                    else {
                        val h = bedHour.toIntOrNull()
                        val m = bedMinute.toIntOrNull()
                        require(h != null && h in 0..23 && m != null && m in 0..59) { "취침시간은 시 0~23, 분 0~59로 입력해 주세요." }
                        h to m
                    }
                } else null
                val breakValue = if (!skip && breakOn) {
                    if (breakChoice < 4) breakPresets[breakChoice].let { it.first.toLong() * 60 to it.second.toLong() * 60 }
                    else {
                        val u = useMinutes.toLongOrNull()
                        val r = restMinutes.toLongOrNull()
                        require(u != null && u in 1..1440 && r != null && r in 1..1440) { "사용·휴식시간은 각각 1~1440분으로 입력해 주세요." }
                        u * 60 to r * 60
                    }
                } else null

                // RoomGoalStore preserves the atomic setup transaction.
                // Any error rolls back all three goals and their outbox entries.
                viewModel.saveAndComplete {
                    suspend fun disable(type: String) = repository.disableGoal(OWNER, type)
                    if (dailySeconds != null) repository.saveDailyUsageGoal(OWNER, dailySeconds)
                    else disable("DAILY_PHONE_USAGE")
                    if (bedtimeValue != null) repository.saveBedtimeGoal(OWNER, bedtimeValue.first, bedtimeValue.second)
                    else disable("BEDTIME")
                    if (breakValue != null) repository.saveUsageBreakGoal(OWNER, breakValue.first, breakValue.second, breakMetric, breakPackage)
                    else disable("USAGE_BREAK")
                }
                if (skip) { dailyOn = false; bedtimeOn = false; breakOn = false }
                home = true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "저장 실패" }
            finally { busy = false }
        }
    }

    BackHandler(enabled = !home && openedFromMain) {
        if (!busy) home = true
    }

    // 앱 첫 실행 시: 자는 강아지 로딩 → 깨어나 반갑게 인사하는 짧은 인트로 화면
    if (!startupIntroDone && !openedFromMain) {
        ItvVisualTheme {
            AppStartupWakeIntroScreen(
                isDataLoading = loading,
                onFinished = { startupIntroDone = true },
                modifier = modifier
            )
        }
        return
    }

    if (home && !loading) {
        ItvVisualTheme {
            ItvMainScreen(
                goals = viewModel.homeGoals,
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
                onOpenGoals = { openedFromMain = true; home = false },
                modifier = modifier
            )
        }
        return
    }

    val activeGoalCount = listOf(dailyOn, bedtimeOn, breakOn).count { it }
    val dailySummary = if (!dailyOn) null else if (dailyChoice < 4) dailyPresets[dailyChoice].label else "${hours.ifBlank { "0" }}시간 ${minutes.ifBlank { "0" }}분"
    val bedtimeSummary = if (!bedtimeOn) null else if (bedtimeChoice < 4) bedtimePresets[bedtimeChoice].label else "%02d:%02d".format(bedHour.toIntOrNull() ?: 0, bedMinute.toIntOrNull() ?: 0)
    val breakSummary = if (!breakOn) null else if (breakChoice < 4) breakPresets[breakChoice].label else "${useMinutes.ifBlank { "0" }}분 / ${restMinutes.ifBlank { "0" }}분 휴식"

    ItvVisualTheme {
        Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (loading) {
                // 로그인 직후(skipStartupIntro)의 짧은 Room 조회 동안 자는 강아지 화면을 중복 노출하지 않음
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                ) {
                    // 상단 헤더: 설정에서 들어왔을 땐 뒤로가기 탑바 / 최초 온보딩 시 간결한 시작 준비 + 건너뛰기
                    if (openedFromMain) {
                        ItvSubScreenTopBar(
                            title = "목표 설정",
                            onNavigateBack = { if (!busy) home = true }
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = ItvMint,
                                border = BorderStroke(1.dp, ItvLine)
                            ) {
                                Text(
                                    text = "🐾 시작 준비",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ItvGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            TextButton(
                                onClick = { submit(true) },
                                enabled = !busy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "건너뛰기",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 스크롤 본문: 강아지 환영 헤더 + 3개 목표 카드
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 친근한 인트로 헤더
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ItvMint,
                                border = BorderStroke(1.4.dp, ItvInkBorder),
                                modifier = Modifier.size(50.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    PuppyFaceMascot(modifier = Modifier.size(38.dp))
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "나에게 맞는 목표",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ItvGreen
                                )
                                Text(
                                    text = "원하는 항목만 가볍게 켜보세요. 나중에 설정에서 언제든 바꿀 수 있어요.",
                                    style = MaterialTheme.typography.bodySmall,
                                    lineHeight = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (ready) {
                            GoalCard(
                                emoji = "⏱️",
                                title = "하루 휴대폰 사용시간",
                                description = "하루 동안 휴대폰을 사용하는 전체 시간 목표를 정해둘 수 있어요.",
                                active = dailyOn,
                                summaryBadge = dailySummary,
                                onActive = { dailyOn = it },
                                presets = dailyPresets,
                                selected = dailyChoice,
                                onSelected = { dailyChoice = it },
                                enabled = !busy
                            ) {
                                NumericPairRow(
                                    firstLabel = "시간 (0~24)",
                                    first = hours,
                                    onFirst = { hours = it },
                                    secondLabel = "분 (0~59)",
                                    second = minutes,
                                    onSecond = { minutes = it },
                                    enabled = !busy
                                )
                            }

                            GoalCard(
                                emoji = "🌙",
                                title = "취침 목표 시각",
                                description = "약속한 취침 시각이 가까워지면 화면을 내려놓을 수 있게 챙겨드려요.",
                                active = bedtimeOn,
                                summaryBadge = bedtimeSummary,
                                onActive = { bedtimeOn = it },
                                presets = bedtimePresets,
                                selected = bedtimeChoice,
                                onSelected = { bedtimeChoice = it },
                                enabled = !busy
                            ) {
                                NumericPairRow(
                                    firstLabel = "시 (0~23)",
                                    first = bedHour,
                                    onFirst = { bedHour = it },
                                    secondLabel = "분 (0~59)",
                                    second = bedMinute,
                                    onSecond = { bedMinute = it },
                                    enabled = !busy
                                )
                            }

                            GoalCard(
                                emoji = "☕",
                                title = "연속 시청 후 휴식",
                                description = "숏폼을 일정 시간 이상 이어서 볼 때 잠깐 쉬어갈 수 있도록 알려드려요.",
                                active = breakOn,
                                summaryBadge = breakSummary,
                                onActive = { breakOn = it },
                                presets = breakPresets,
                                selected = breakChoice,
                                onSelected = { breakChoice = it },
                                enabled = !busy
                            ) {
                                NumericPairRow(
                                    firstLabel = "시청 기준 (분)",
                                    first = useMinutes,
                                    onFirst = { useMinutes = it },
                                    secondLabel = "휴식 시간 (분)",
                                    second = restMinutes,
                                    onSecond = { restMinutes = it },
                                    enabled = !busy
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // 하단 고정 저장 영역 (위계 명확화: 주 버튼 강조 + 필요 시 보조 해제 링크)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = ItvCardSurface,
                        border = BorderStroke(1.dp, ItvLine.copy(alpha = 0.65f)),
                        shadowElevation = 6.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            error?.let { errText ->
                                Text(
                                    text = errText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            val primaryLabel = when {
                                busy -> "저장 중..."
                                openedFromMain -> if (activeGoalCount > 0) "목표 저장하기 (${activeGoalCount}개)" else "목표 저장하기"
                                activeGoalCount > 0 -> "목표 저장하고 시작하기 (${activeGoalCount}개)"
                                else -> "목표 없이 바로 시작하기"
                            }

                            ItvTactileActionButton(
                                text = primaryLabel,
                                onClick = { submit(false) },
                                enabled = !busy && ready,
                                primary = true,
                                contentPadding = PaddingValues(vertical = 13.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (openedFromMain && activeGoalCount > 0) {
                                TextButton(
                                    onClick = { submit(true) },
                                    enabled = !busy,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "모든 목표 끄기 (기록은 유지돼요)",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun GoalCard(
    emoji: String,
    title: String,
    description: String,
    active: Boolean,
    summaryBadge: String?,
    onActive: (Boolean) -> Unit,
    presets: List<Preset>,
    selected: Int,
    onSelected: (Int) -> Unit,
    enabled: Boolean,
    custom: @Composable () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val activeChipBg = if (isDark) Color(0xFF233A2C) else Color(0xFFE3F4E8)

    ItvTactileCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        containerColor = ItvCardSurface,
        borderColor = if (active) ItvGreen else ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = if (active) 2.dp else 1.5.dp,
        shadowOffsetX = 1.5.dp,
        shadowOffsetY = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (active) activeChipBg else ItvInsetSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 18.sp)
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (summaryBadge != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = activeChipBg,
                                border = BorderStroke(1.dp, ItvGreen.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = summaryBadge,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ItvGreen,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = active,
                    onCheckedChange = onActive,
                    enabled = enabled
                )
            }

            if (active) {
                HorizontalDivider(color = ItvLine.copy(alpha = 0.55f))

                // 2x2 추천 프리셋 칩 그리드 (세로 5버튼 나열 대체)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    presets.chunked(2).forEachIndexed { rowIdx, rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            rowPresets.forEachIndexed { colIdx, preset ->
                                val idx = rowIdx * 2 + colIdx
                                val isSel = selected == idx
                                GoalOptionChip(
                                    label = preset.label,
                                    selected = isSel,
                                    enabled = enabled,
                                    onClick = { onSelected(idx) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    GoalOptionChip(
                        label = if (selected == 4) "✏️ 직접 입력 중" else "✏️ 직접 입력하기",
                        selected = selected == 4,
                        enabled = enabled,
                        onClick = { onSelected(4) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selected == 4) {
                        Spacer(modifier = Modifier.height(2.dp))
                        custom()
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val bg = when {
        selected -> ItvGreen
        else -> ItvInsetSurface
    }
    val fg = when {
        selected -> if (isDark) Color(0xFF0A1F12) else Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) ItvInkBorder else ItvLine
        )
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = fg,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun NumericPairRow(
    firstLabel: String,
    first: String,
    onFirst: (String) -> Unit,
    secondLabel: String,
    second: String,
    onSecond: (String) -> Unit,
    enabled: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = first,
            onValueChange = { if (it.length <= 6 && it.all { c -> c in '0'..'9' }) onFirst(it) },
            label = { Text(firstLabel, fontSize = 11.5.sp) },
            enabled = enabled,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = second,
            onValueChange = { if (it.length <= 6 && it.all { c -> c in '0'..'9' }) onSecond(it) },
            label = { Text(secondLabel, fontSize = 11.5.sp) },
            enabled = enabled,
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
    }
}
