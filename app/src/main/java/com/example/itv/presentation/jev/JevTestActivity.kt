package com.example.itv.presentation.jev

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.itv.MainActivity
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.coaching.UserPosture
import com.example.itv.domain.jev.*
import com.example.itv.infrastructure.jev.*
import com.example.itv.infrastructure.observation.LightAndBrightnessTracker
import com.example.itv.infrastructure.observation.SwipeDynamicsTracker
import com.example.itv.infrastructure.observation.instagram.ReelsProbe
import com.example.itv.infrastructure.observation.youtube.YoutubeProbe
import com.example.itv.infrastructure.storage.shortform.ShortformDailyStore
import com.example.itv.infrastructure.storage.shortform.ReelsUsageStore
import com.example.itv.infrastructure.coaching.InterventionJournal
import com.example.itv.infrastructure.coaching.MissionStats
import com.example.itv.domain.auth.UserProfile
import com.example.itv.domain.coaching.MailboxNotice
import com.example.itv.domain.coaching.PersonalMailboxSubTab
import com.example.itv.domain.coaching.WalkPostcardEntry
import com.example.itv.domain.coaching.WeeklyCoachLetter
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.LevelProfileFrame
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.reward.LevelUpCelebrationEvent
import com.example.itv.domain.reward.StampInkStyle
import com.example.itv.domain.reward.StampInkStylePolicy
import com.example.itv.domain.reward.StampStreakGrantResult
import com.example.itv.domain.reward.StreakBreakPromptState
import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.domain.reward.StreakRewardConfig
import com.example.itv.domain.reward.UserReward
import com.example.itv.domain.social.FriendSocialState
import com.example.itv.infrastructure.coaching.WalkPostcardStore
import com.example.itv.infrastructure.coaching.WeeklyMailboxNotificationCoordinator
import com.example.itv.infrastructure.coaching.WeeklyMailboxStore
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.reward.LevelRewardStore
import com.example.itv.infrastructure.reward.StampInkStyleStore
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.presentation.character.CompanionPreviewActivity
import com.example.itv.presentation.coaching.CoachingMonitorService
import com.example.itv.presentation.components.*
import com.example.itv.presentation.mailbox.WeeklyMailboxDialog
import com.example.itv.presentation.mailbox.WoodenMailboxArt
import com.example.itv.presentation.reward.LevelProfileAvatar
import com.example.itv.presentation.reward.LevelRewardsDialog
import com.example.itv.presentation.reward.LevelTitleChip
import com.example.itv.presentation.reward.LevelUpCelebrationOverlay
import com.example.itv.presentation.social.FriendTogetherDialog
import com.example.itv.presentation.social.FriendTogetherPreviewFixtures
import com.example.itv.presentation.social.FriendsHeaderIcon
import com.example.itv.presentation.usage.ChestOpeningPreviewStrip
import com.example.itv.presentation.usage.ChestOpeningRequest
import com.example.itv.presentation.usage.DailyHealthStampBadge
import com.example.itv.presentation.usage.DailyStampPrefs
import com.example.itv.presentation.usage.DailyStampRitualOverlay
import com.example.itv.presentation.usage.MonthlyChestOpeningOverlay
import com.example.itv.presentation.usage.StampCharacterBitmapCache
import com.example.itv.presentation.usage.StampInkStyleDialog
import com.example.itv.presentation.usage.StampMotionTestBar
import com.example.itv.presentation.usage.StampRitualRequest
import com.example.itv.presentation.usage.StreakMilestoneCelebrationDialog
import com.example.itv.presentation.usage.StreakProtectionConfirmDialog
import com.example.itv.presentation.usage.stampBorderAccentColor
import com.example.itv.ui.theme.ITVTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

class JevTestActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(!JevFeature.available()) { finish();return }
        enableEdgeToEdge()
        val vm=ViewModelProvider(this)[JevTestViewModel::class.java]
        setContent {
            ITVTheme { ItvVisualTheme {
                Scaffold { padding -> JevTestScreen(vm,{finish()},Modifier.padding(padding)) }
            } }
        }
    }
}
@Composable
private fun JevTestScreen(vm: JevTestViewModel,onBack: ()->Unit,modifier: Modifier) {
    val context = LocalContext.current
    val s by vm.store.settings.collectAsState()
    val initialized by vm.store.initialized.collectAsState()
    val busy by vm.busy.collectAsState()
    val message by vm.message.collectAsState()
    val notice by vm.store.notice.collectAsState()
    var page by rememberSaveable { mutableIntStateOf(0) }
    val holder=rememberSaveableStateHolder()
    var previewStampRitual by remember { mutableStateOf<StampRitualRequest?>(null) }
    var previewChestRequest by remember { mutableStateOf<ChestOpeningRequest?>(null) }
    var previewMailboxLetters by remember { mutableStateOf<List<WeeklyCoachLetter>?>(null) }
    var previewMailboxPostcards by remember { mutableStateOf<List<WalkPostcardEntry>>(emptyList()) }
    var previewMailboxNotices by remember { mutableStateOf<List<MailboxNotice>>(emptyList()) }
    var previewMailboxInitialSubTab by remember { mutableStateOf(PersonalMailboxSubTab.COACH_LETTER) }
    var previewMailboxWalkCount by remember { mutableIntStateOf(100) }
    var previewMailboxRestSeconds by remember { mutableStateOf(15L * 3600L + 40L * 60L) }
    var previewFriendsSession by remember { mutableStateOf<PreviewFriendsSession?>(null) }
    var previewInkStyleSession by remember { mutableStateOf<PreviewInkStyleSession?>(null) }
    var previewSimulatedStreak by rememberSaveable { mutableIntStateOf(7) }
    var previewSimulatedInkStyleId by rememberSaveable { mutableStateOf(StampInkStyle.DEFAULT.id) }
    var previewMilestoneGrant by remember { mutableStateOf<StampStreakGrantResult?>(null) }
    var previewStreakBreakPrompt by remember { mutableStateOf<StreakBreakPromptState?>(null) }
    var previewLevelUpEvent by remember { mutableStateOf<LevelUpCelebrationEvent?>(null) }
    var previewLevelRewardsSession by remember { mutableStateOf<PreviewLevelRewardsSession?>(null) }
    var previewSimulatedLevel by rememberSaveable { mutableIntStateOf(5) }
    var previewSimulatedTitleLevel by rememberSaveable { mutableIntStateOf(5) }
    var previewSimulatedFrameId by rememberSaveable { mutableStateOf(LevelProfileFrame.WARM_SUNLIGHT.id) }
    val selectedStampCharacter = remember { DailyStampPrefs.getSelectedCharacter(context) }

    val realCalendarReward by CalendarRewardStore.state.collectAsState()
    val realBestStreak = remember(realCalendarReward, context) {
        (realCalendarReward ?: CalendarRewardStore.getSnapshot(context)).bestStreak
    }
    val realInkFlow by StampInkStyleStore.state.collectAsState()
    val realInkState = realInkFlow ?: remember(context, realBestStreak) {
        StampInkStyleStore.getState(context, realBestStreak)
    }
    val resolvedSimulatedInkStyle = remember(previewSimulatedInkStyleId, previewSimulatedStreak) {
        StampInkStylePolicy.resolveSelectedStyle(
            requestedStyleId = previewSimulatedInkStyleId,
            highestStreak = previewSimulatedStreak
        )
    }

    BackHandler(
        enabled = previewStampRitual != null ||
            previewChestRequest != null ||
            previewMailboxLetters != null ||
            previewFriendsSession != null ||
            previewInkStyleSession != null ||
            previewMilestoneGrant != null ||
            previewStreakBreakPrompt != null ||
            previewLevelUpEvent != null ||
            previewLevelRewardsSession != null
    ) {
        when {
            previewLevelUpEvent != null -> previewLevelUpEvent = null
            previewLevelRewardsSession != null -> previewLevelRewardsSession = null
            previewStreakBreakPrompt != null -> previewStreakBreakPrompt = null
            previewMilestoneGrant != null -> previewMilestoneGrant = null
            previewInkStyleSession != null -> previewInkStyleSession = null
            previewFriendsSession != null -> previewFriendsSession = null
            previewMailboxLetters != null -> previewMailboxLetters = null
            previewStampRitual != null -> previewStampRitual = null
            previewChestRequest != null -> previewChestRequest = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        com.example.itv.presentation.components.ItvToastHost(bottomOffset = 88.dp)
        Column(modifier.fillMaxSize()) {
            TextButton(onClick=onBack) { Text("‹ 설정으로 돌아가기") }
            Text("Jev 공동 테스트",Modifier.padding(horizontal=20.dp),style=MaterialTheme.typography.headlineSmall,
                fontWeight=FontWeight.Bold,color=ItvGreen)
            PrimaryScrollableTabRow(selectedTabIndex=page,edgePadding=12.dp) {
                listOf("연결","판단 설정","개입 기록","진단 HUD","실시간 측정 테스트","확률 조정 표","카테고리 확률 테스트","개입 맥락·말풍선 테스트","도장·상자·편지·친구 미리보기").forEachIndexed { i,title ->
                    Tab(selected=page==i,onClick={page=i},text={Text(title)})
                }
            }
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(!initialized) { CircularProgressIndicator(Modifier.padding(24.dp));return@Column }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement=Arrangement.spacedBy(16.dp)) {
                message?.let { Text(it,style=MaterialTheme.typography.bodyMedium) }
                notice?.let { Text(it,color=MaterialTheme.colorScheme.error) }
                holder.SaveableStateProvider(page) {
                    when(page) {
                        0 -> ConnectionPage(vm,s,busy)
                        1 -> SettingsPage(vm,s,busy)
                        2 -> InterventionHistoryPage()
                        3 -> LongformObservationPage()
                        4 -> ObservationTestPage(vm,busy)
                        5 -> ProbabilityAdjustmentTablePage()
                        6 -> CategoryProbabilityTestPage(vm,s,busy)
                        7 -> InterventionContextBubbleTestPage(vm,s,busy)
                        else -> CalendarRewardPreviewTestPage(
                            simulatedStreak = previewSimulatedStreak,
                            onChangeSimulatedStreak = { previewSimulatedStreak = it },
                            simulatedSelectedInkStyle = resolvedSimulatedInkStyle,
                            realBestStreak = realBestStreak,
                            realSelectedInkStyle = realInkState.selectedStyle,
                            onOpenSimulatedInkDialog = { streak ->
                                previewInkStyleSession = PreviewInkStyleSession(
                                    simulatedStreak = streak,
                                    isRealPersisted = false
                                )
                            },
                            onOpenRealInkDialog = {
                                previewInkStyleSession = PreviewInkStyleSession(
                                    simulatedStreak = realBestStreak,
                                    isRealPersisted = true
                                )
                            },
                            onPreviewMilestoneUnlock = { milestoneDays ->
                                val spec = StreakRewardConfig.MILESTONES.firstOrNull { it.requiredDays == milestoneDays }
                                if (spec != null) {
                                    previewSimulatedStreak = maxOf(previewSimulatedStreak, milestoneDays)
                                    previewMilestoneGrant = StampStreakGrantResult(
                                        date = LocalDate.now(),
                                        tier = DailyHealthTier.GOLD,
                                        resultingStreak = milestoneDays,
                                        dailyBonusExp = 15L,
                                        dailyBonusPoints = 10L,
                                        unlockedMilestones = listOf(spec),
                                        totalExpGained = 15L + spec.rewardExp,
                                        totalPointsGained = 10L + spec.rewardPoints,
                                        shieldsGained = spec.bonusShields,
                                        overflowShieldBonusPoints = 0L,
                                        didLevelUp = milestoneDays >= 7,
                                        newLevel = when {
                                            milestoneDays >= 30 -> 8
                                            milestoneDays >= 14 -> 5
                                            milestoneDays >= 7 -> 3
                                            else -> 2
                                        }
                                    )
                                }
                            },
                            onLaunchStampPreview = {
                                previewStampRitual = it
                            },
                            onLaunchStreakBreakPreview = { prompt ->
                                previewStreakBreakPrompt = prompt
                            },
                            onLaunchMorningStampWithStreakBreak = { ritual, prompt ->
                                previewStampRitual = ritual.copy(
                                    priorStreak = maxOf(ritual.priorStreak, prompt.priorStreak),
                                    streakBreakPrompt = prompt
                                )
                            },
                            onLaunchChestPreview = { previewChestRequest = it },
                            onLaunchWeeklyMailboxPreview = { letters, postcards, notices, initialSubTab, walkCount ->
                                previewMailboxPostcards = postcards
                                previewMailboxNotices = notices
                                previewMailboxInitialSubTab = initialSubTab
                                previewMailboxWalkCount = walkCount
                                val maxFromPostcards = postcards.maxOfOrNull { it.cumulativeTotalRestSeconds } ?: 0L
                    previewMailboxRestSeconds = if (postcards.none { it.isPreview }) {
                        maxOf(maxFromPostcards, WalkPostcardStore.totalRestSeconds.value)
                    } else {
                        maxFromPostcards
                    }
                                previewMailboxLetters = letters
                            },
                            onLaunchFriendsPreview = { previewFriendsSession = it },
                            simulatedLevel = previewSimulatedLevel,
                            onChangeSimulatedLevel = { lvl ->
                                previewSimulatedLevel = lvl
                                val p = LevelRewardPolicy.buildPerks(lvl)
                                previewSimulatedTitleLevel = p.equippedTitleMilestone.requiredLevel
                                previewSimulatedFrameId = p.equippedFrame.id
                            },
                            onLaunchLevelUpPreview = { event ->
                                previewLevelUpEvent = event
                            },
                            onOpenSimulatedLevelRewards = { lvl ->
                                previewSimulatedLevel = lvl
                                val p = LevelRewardPolicy.buildPerks(lvl)
                                previewSimulatedTitleLevel = p.equippedTitleMilestone.requiredLevel
                                previewSimulatedFrameId = p.equippedFrame.id
                                previewLevelRewardsSession = PreviewLevelRewardsSession(
                                    simulatedLevel = lvl,
                                    isRealPersisted = false
                                )
                            },
                            onOpenRealLevelRewards = {
                                previewLevelRewardsSession = PreviewLevelRewardsSession(
                                    simulatedLevel = UserRewardStore.getReward(context).currentLevel,
                                    isRealPersisted = true
                                )
                            }
                        )
                    }
                }
            }
        }

        previewChestRequest?.let { req ->
            MonthlyChestOpeningOverlay(
                request = req,
                character = selectedStampCharacter,
                onDismiss = { previewChestRequest = null }
            )
        }

        previewStampRitual?.let { req ->
            DailyStampRitualOverlay(
                request = req,
                onResolveStreakProtection = { prompt, confirmProtect ->
                    if (confirmProtect && prompt.canProtect) {
                        val source = prompt.preferredSource
                        val msg = when (source) {
                            StreakProtectionSource.SHIELD ->
                                "[미리보기] ${com.example.itv.presentation.components.ItvFeedbackCopy.streakProtected(StreakProtectionSource.SHIELD, prompt.priorStreak, prompt.pointCost)} (실제 데이터 미변경)"
                            StreakProtectionSource.POINTS ->
                                "[미리보기] ${com.example.itv.presentation.components.ItvFeedbackCopy.streakProtected(StreakProtectionSource.POINTS, prompt.priorStreak, prompt.pointCost)} (실제 데이터 미변경)"
                            null -> null
                        }
                        if (msg != null) {
                            com.example.itv.presentation.components.ItvToast.success(context, msg)
                        }
                        source
                    } else {
                        val msg = if (prompt.canProtect) {
                            "[미리보기] 강아지 껌을 주지 않아 불꽃이 꺼졌어요 (실제 데이터 미변경)"
                        } else {
                            "[미리보기] 강아지 껌·포인트가 모자라 불꽃이 꺼졌어요 (실제 데이터 미변경)"
                        }
                        com.example.itv.presentation.components.ItvToast.warning(context, msg)
                        null
                    }
                },
                onFinished = {
                    previewStampRitual = null
                }
            )
        }

        previewStreakBreakPrompt?.let { prompt ->
            StreakProtectionConfirmDialog(
                state = prompt,
                character = selectedStampCharacter,
                onConfirmProtect = { source ->
                    previewStreakBreakPrompt = null
                    val msg = "[미리보기] ${com.example.itv.presentation.components.ItvFeedbackCopy.streakProtected(source, prompt.priorStreak, prompt.pointCost)} (실제 데이터 미변경)"
                    com.example.itv.presentation.components.ItvToast.success(context, msg)
                },
                onDeclineBreak = {
                    previewStreakBreakPrompt = null
                    val msg = if (prompt.canProtect) {
                        "[미리보기] 강아지 껌을 주지 않고 스트릭을 초기화했어요 (실제 데이터 미변경)"
                    } else {
                        "[미리보기] 강아지 껌·포인트 부족 안내를 확인했어요"
                    }
                    com.example.itv.presentation.components.ItvToast.info(context, msg)
                }
            )
        }

        previewMailboxLetters?.let { letters ->
            WeeklyMailboxDialog(
                letters = letters,
                notices = previewMailboxNotices,
                walkPostcards = previewMailboxPostcards,
                totalWalkCount = previewMailboxWalkCount,
                totalRestSecondsForWalk = previewMailboxRestSeconds,
                initialPersonalSubTab = previewMailboxInitialSubTab,
                onMarkAsRead = { letterId ->
                    previewMailboxLetters = previewMailboxLetters?.map { item ->
                        if (item.id == letterId) item.copy(isRead = true) else item
                    }
                },
                onMarkPostcardAsRead = { postcardId ->
                    previewMailboxPostcards = previewMailboxPostcards.map { item ->
                        if (item.id == postcardId) item.copy(isRead = true) else item
                    }
                },
                onMarkNoticeAsRead = { noticeId ->
                    previewMailboxNotices = previewMailboxNotices.map { item ->
                        if (item.id == noticeId) item.copy(isRead = true) else item
                    }
                },
                onDismiss = { previewMailboxLetters = null }
            )
        }

        previewFriendsSession?.let { session ->
            val previewActions = remember {
                FriendTogetherPreviewFixtures.buildInteractivePreviewActions(
                    getState = { previewFriendsSession?.socialState ?: FriendSocialState() },
                    setState = { updated ->
                        previewFriendsSession = previewFriendsSession?.copy(socialState = updated)
                    }
                )
            }
            FriendTogetherDialog(
                socialState = session.socialState,
                currentUser = session.currentUser,
                initialTab = session.initialTab,
                onOpenAccountSettings = {
                    com.example.itv.presentation.components.ItvToast.info(
                        context,
                        "실제 화면에서는 '설정 → 계정'으로 이동해 소셜 로그인을 진행해요"
                    )
                },
                onRefresh = {
                    com.example.itv.presentation.components.ItvToast.info(
                        context,
                        "미리보기 모드에서는 예시 데이터를 그대로 유지해요"
                    )
                },
                onDismiss = { previewFriendsSession = null },
                actions = previewActions,
                autoRefreshOnOpen = false
            )
        }

        previewInkStyleSession?.let { session ->
            if (session.isRealPersisted) {
                StampInkStyleDialog(
                    highestStreak = realBestStreak,
                    selectedStyle = realInkState.selectedStyle,
                    unlockedStyleIds = realInkState.unlockedStyleIds,
                    isTestPreview = false,
                    character = selectedStampCharacter,
                    onSelectStyle = { style ->
                        val applied = StampInkStyleStore.selectStyle(context, style, realBestStreak)
                        if (applied) {
                            com.example.itv.presentation.components.ItvToast.success(
                                context,
                                com.example.itv.presentation.components.ItvFeedbackCopy.stampStyleEquipped(style.title)
                            )
                        }
                    },
                    onPreviewRitual = { tier, style ->
                        previewInkStyleSession = null
                        previewStampRitual = StampRitualRequest(
                            date = LocalDate.now(),
                            tier = tier,
                            score = 92,
                            headline = "${style.emoji} ${style.title} 도장이 힘차게 찍혔어요!",
                            isMorningAuto = false,
                            isTestPreview = true,
                            character = selectedStampCharacter,
                            sourceCellBounds = null,
                            inkStyleOverride = style
                        )
                    },
                    onDismiss = { previewInkStyleSession = null }
                )
            } else {
                val simUnlockedIds = remember(session.simulatedStreak) {
                    StampInkStylePolicy.unlockedStyles(session.simulatedStreak).map { it.id }.toSet()
                }
                val simSelected = remember(previewSimulatedInkStyleId, session.simulatedStreak) {
                    StampInkStylePolicy.resolveSelectedStyle(
                        requestedStyleId = previewSimulatedInkStyleId,
                        highestStreak = session.simulatedStreak
                    )
                }
                StampInkStyleDialog(
                    highestStreak = session.simulatedStreak,
                    selectedStyle = simSelected,
                    unlockedStyleIds = simUnlockedIds,
                    isTestPreview = true,
                    character = selectedStampCharacter,
                    onSelectStyle = { style ->
                        if (StampInkStylePolicy.isUnlocked(style, session.simulatedStreak, simUnlockedIds)) {
                            previewSimulatedInkStyleId = style.id
                            com.example.itv.presentation.components.ItvToast.success(
                                context,
                                "[미리보기] ${com.example.itv.presentation.components.ItvFeedbackCopy.stampStyleEquipped(style.title)} (실제 저장 미변경)"
                            )
                        }
                    },
                    onPreviewRitual = { tier, style ->
                        previewInkStyleSession = null
                        previewStampRitual = StampRitualRequest(
                            date = LocalDate.now(),
                            tier = tier,
                            score = 92,
                            headline = "${style.emoji} ${style.title} 도장이 힘차게 찍혔어요!",
                            isMorningAuto = false,
                            isTestPreview = true,
                            character = selectedStampCharacter,
                            sourceCellBounds = null,
                            inkStyleOverride = style
                        )
                    },
                    onDismiss = { previewInkStyleSession = null }
                )
            }
        }

        previewMilestoneGrant?.let { grant ->
            StreakMilestoneCelebrationDialog(
                grant = grant,
                onOpenInkStyles = {
                    val streak = grant.resultingStreak
                    previewMilestoneGrant = null
                    previewInkStyleSession = PreviewInkStyleSession(
                        simulatedStreak = streak,
                        isRealPersisted = false
                    )
                },
                onDismiss = { previewMilestoneGrant = null }
            )
        }

        previewLevelRewardsSession?.let { session ->
            if (session.isRealPersisted) {
                val realRewardFlow by UserRewardStore.rewardState.collectAsState()
                val realReward = realRewardFlow ?: remember(context) { UserRewardStore.getReward(context) }
                val realCustomFlow by LevelRewardStore.customization.collectAsState()
                val realCustom = realCustomFlow ?: remember(context) { LevelRewardStore.getCustomization(context) }
                val realPerks = remember(realReward.currentLevel, realCustom) {
                    LevelRewardPolicy.buildPerks(
                        level = realReward.currentLevel,
                        selectedTitleLevel = realCustom.selectedTitleLevel,
                        selectedFrameId = realCustom.selectedFrameId
                    )
                }
                LevelRewardsDialog(
                    userReward = realReward,
                    equippedTitleLevel = realPerks.equippedTitleMilestone.requiredLevel,
                    equippedFrame = realPerks.equippedFrame,
                    isTestPreview = false,
                    onSelectTitle = { reqLevel ->
                        if (LevelRewardStore.selectTitle(context, reqLevel, realReward.currentLevel)) {
                            val m = LevelRewardPolicy.MILESTONES.firstOrNull { it.requiredLevel == reqLevel }
                            com.example.itv.presentation.components.ItvToast.success(
                                context,
                                com.example.itv.presentation.components.ItvFeedbackCopy.titleEquipped(m?.title.orEmpty())
                            )
                        }
                    },
                    onSelectFrame = { frame ->
                        if (LevelRewardStore.selectProfileFrame(context, frame, realReward.currentLevel)) {
                            com.example.itv.presentation.components.ItvToast.success(
                                context,
                                com.example.itv.presentation.components.ItvFeedbackCopy.profileFrameEquipped(frame.title)
                            )
                        }
                    },
                    onDismiss = { previewLevelRewardsSession = null }
                )
            } else {
                val simPerks = remember(session.simulatedLevel, previewSimulatedTitleLevel, previewSimulatedFrameId) {
                    LevelRewardPolicy.buildPerks(
                        level = session.simulatedLevel,
                        selectedTitleLevel = previewSimulatedTitleLevel,
                        selectedFrameId = previewSimulatedFrameId
                    )
                }
                val simReward = remember(session.simulatedLevel) {
                    UserReward(
                        totalExp = ((session.simulatedLevel - 1) * 100L + 60L).coerceAtLeast(0L),
                        currentLevel = session.simulatedLevel,
                        currentLevelExp = 60L,
                        nextLevelExpRequired = 100L,
                        currentPoints = 850L
                    )
                }
                LevelRewardsDialog(
                    userReward = simReward,
                    equippedTitleLevel = simPerks.equippedTitleMilestone.requiredLevel,
                    equippedFrame = simPerks.equippedFrame,
                    isTestPreview = true,
                    onSelectTitle = { reqLevel ->
                        previewSimulatedTitleLevel = reqLevel
                        val m = LevelRewardPolicy.MILESTONES.firstOrNull { it.requiredLevel == reqLevel }
                        com.example.itv.presentation.components.ItvToast.success(
                            context,
                            "[미리보기] ${com.example.itv.presentation.components.ItvFeedbackCopy.titleEquipped(m?.title.orEmpty())} (실제 저장 미변경)"
                        )
                    },
                    onSelectFrame = { frame ->
                        previewSimulatedFrameId = frame.id
                        com.example.itv.presentation.components.ItvToast.success(
                            context,
                            "[미리보기] ${com.example.itv.presentation.components.ItvFeedbackCopy.profileFrameEquipped(frame.title)} (실제 저장 미변경)"
                        )
                    },
                    onDismiss = { previewLevelRewardsSession = null }
                )
            }
        }

        previewLevelUpEvent?.let { event ->
            LevelUpCelebrationOverlay(
                event = event,
                onOpenRewardsCatalog = {
                    val targetLevel = event.newLevel
                    previewLevelUpEvent = null
                    previewSimulatedLevel = targetLevel
                    val p = LevelRewardPolicy.buildPerks(targetLevel)
                    previewSimulatedTitleLevel = p.equippedTitleMilestone.requiredLevel
                    previewSimulatedFrameId = p.equippedFrame.id
                    previewLevelRewardsSession = PreviewLevelRewardsSession(
                        simulatedLevel = targetLevel,
                        isRealPersisted = false
                    )
                },
                onDismiss = { previewLevelUpEvent = null }
            )
        }
    }
}

private data class PreviewFriendsSession(
    val socialState: FriendSocialState,
    val currentUser: UserProfile?,
    val initialTab: Int = 0
)

private data class PreviewInkStyleSession(
    val simulatedStreak: Int,
    val isRealPersisted: Boolean
)

private data class PreviewLevelRewardsSession(
    val simulatedLevel: Int,
    val isRealPersisted: Boolean
)
@Composable
internal fun TestSection(title: String,content: @Composable ColumnScope.()->Unit) {
    Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(20.dp),border=BorderStroke(1.dp,ItvLine),
        colors=CardDefaults.cardColors(containerColor=ItvMint)) {
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            content()
        }
    }
}
@Composable
internal fun CompactCheckGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = ItvGreen)
            content()
        }
    }
}
@Composable
internal fun CompactCheckRow(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) ItvGreen else MaterialTheme.colorScheme.onSurface
        )
    }
}
@Composable
private fun Toggle(label: String,value: Boolean,onChange: (Boolean)->Unit,enabled: Boolean=true) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f))
        Switch(checked=value,onCheckedChange=onChange,enabled=enabled)
    }
}
@Composable
private fun Numeric(label: String,value: String,onChange: (String)->Unit,enabled: Boolean=true,decimal: Boolean=false) {
    OutlinedTextField(value=value,onValueChange={ if(it.length<=10 && it.all { c-> c.isDigit() || (decimal && c=='.') })onChange(it) },
        label={Text(label)},enabled=enabled,singleLine=true,
        keyboardOptions=KeyboardOptions(keyboardType=if(decimal)KeyboardType.Decimal else KeyboardType.Number),
        modifier=Modifier.fillMaxWidth())
}
@Composable
private fun ConnectionPage(vm: JevTestViewModel,s: JevSettings,busy: Boolean) {
    val configured by vm.store.tokenConfigured.collectAsState()
    var tester by rememberSaveable(s.revision) { mutableStateOf(s.testerId) }
    var consent by rememberSaveable(s.revision) { mutableStateOf(s.collectionConsent) }
    var token by remember { mutableStateOf("") } // never put a secret into savedInstanceState
    TestSection("참가자와 데이터 전송 동의") {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { n -> val id="T0$n";FilterChip(selected=tester==id,onClick={tester=id},label={Text(id)},enabled=!busy) }
        }
        Text("T01은 본인, T02~T07은 팀원입니다. 참가자 ID는 인증 수단이 아닙니다.",style=MaterialTheme.typography.bodySmall)
        Text("이 시험은 참가자 ID, 대상 앱 식별 정보, 시청·재진입·취침 목표 요약, 당시 설정, Jev 판단과 모델·토큰 수, 실제 개입·반응·0~10점 평가를 Cloudflare와 TypeSafe에 전송합니다. 화면 이미지·메시지·영상 원문은 보내지 않습니다.",style=MaterialTheme.typography.bodySmall)
        Text("보관기간은 아직 확정되지 않았으며 자동 삭제는 적용하지 않았습니다. 팀이 참가자에게 보관·삭제 정책을 공지하고 확인받기 전에는 실제 개인정보 수집 시험에 참여하지 마세요. 삭제 요청은 테스트 담당자에게 참가자 ID와 기록 ID로 전달합니다. 동의 철회는 새 수집·전송을 중단하며 기존 서버 기록의 즉시 삭제와는 구분됩니다.",style=MaterialTheme.typography.bodySmall)
        Toggle("안내를 확인하고 테스트 데이터 전송에 동의",consent,{consent=it},!busy)
        Button(onClick={vm.save(s.copy(testerId=tester,collectionConsent=consent))},enabled=!busy,modifier=Modifier.fillMaxWidth()) { Text("참가자·동의 저장") }
    }
    TestSection("테스트 토큰") {
        Text(if(configured)"토큰 저장됨 · 원문은 표시하지 않습니다." else "저장된 토큰 없음")
        OutlinedTextField(value=token,onValueChange={token=it},label={Text("ITV_TEST_TOKEN 입력")},
            visualTransformation=PasswordVisualTransformation(),singleLine=true,enabled=!busy,
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),modifier=Modifier.fillMaxWidth())
        Button(onClick={vm.saveToken(token){token=""}},enabled=!busy && token.isNotBlank(),modifier=Modifier.fillMaxWidth()) { Text("토큰 저장·교체") }
        OutlinedButton(onClick={vm.deleteToken()},enabled=!busy && configured,modifier=Modifier.fillMaxWidth()) { Text("저장 토큰 삭제") }
        Text("JEV_API_KEY는 앱에 입력하지 않습니다. 공통 테스트 토큰은 개발 테스트 전용입니다.",style=MaterialTheme.typography.bodySmall)
    }
    TestSection("Worker 연결") {
        Text(JevRepository.BASE,style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={vm.checkConnection()},enabled=!busy && configured && s.collectionConsent,modifier=Modifier.fillMaxWidth()) { Text("인증·D1 연결 확인 (Jev 호출 없음)") }
    }
}
@Composable
private fun SettingsPage(vm: JevTestViewModel,s: JevSettings,busy: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var testMode by remember { mutableStateOf(com.example.itv.presentation.coaching.CoachingAutoStart.testModeEnabled(context)) }
    var enabled by rememberSaveable(s.revision){mutableStateOf(s.enabled)}
    var actual by rememberSaveable(s.revision){mutableStateOf(s.actualIntervention)}
    var ig by rememberSaveable(s.revision){mutableStateOf(s.instagram)}
    var yt by rememberSaveable(s.revision){mutableStateOf(s.youtube)}
    var continuousOn by rememberSaveable(s.revision){mutableStateOf(s.continuousEnabled)}
    var continuous by rememberSaveable(s.revision){mutableStateOf(s.continuousSeconds.toString())}
    var returnsOn by rememberSaveable(s.revision){mutableStateOf(s.returnsEnabled)}
    var returns by rememberSaveable(s.revision){mutableStateOf(s.returnsThreshold.toString())}
    var bedtimeOn by rememberSaveable(s.revision){mutableStateOf(s.bedtimeEnabled)}
    var bedtimeDelay by rememberSaveable(s.revision){mutableStateOf(s.bedtimeDelayMinutes.toString())}
    var bedtimeWindow by rememberSaveable(s.revision){mutableStateOf(s.bedtimeWindowMinutes.toString())}
    var probability by rememberSaveable(s.revision){mutableStateOf((s.probabilityThreshold*100).toString())}
    var personalizedOn by rememberSaveable(s.revision){mutableStateOf(s.personalizedEnabled)}
    var ttl by rememberSaveable(s.revision){mutableStateOf(s.resultTtlSeconds.toString())}
    var error by remember {mutableStateOf<String?>(null)}
    TestSection("실행 모드") {
        Toggle("테스트 모드 (30초 시청 개입 · 10초 무응답 · 30초 재판단 · 10초 내 15초 휴식)",testMode,{
            testMode=it
            com.example.itv.presentation.coaching.CoachingAutoStart.setEnabled(context,it)
        },!busy)
        Toggle("Jev 자동 관측·판단 사용",enabled,{enabled=it},!busy)
        Toggle("확률 통과 시 실제 개입 (끄면 판단만 기록)",actual,{actual=it},!busy)
        Text("테스트 모드를 켜면 빠른 확인용 고정값으로 개입합니다. 테스트 모드를 끄고 Jev 개입을 켜면 Jev 기준(무응답 45초 · 나중에 5분 · 10초 내 30초 휴식)으로 동작합니다.",style=MaterialTheme.typography.bodySmall)
        Toggle("Instagram",ig,{ig=it},!busy);Toggle("YouTube",yt,{yt=it},!busy)
    }
    TestSection("1단계 · Jev 호출 후보") {
        Text("켜 둔 조건 중 하나 이상 충족하면 후보입니다. 기준은 ‘이상(≥)’이며 모든 조건을 끄면 자동 요청하지 않습니다.",style=MaterialTheme.typography.bodySmall)
        Toggle("연속 숏폼 시청 조건",continuousOn,{continuousOn=it},!busy)
        Numeric("연속 시청 기준 (초)",continuous,{continuous=it},!busy)
        Toggle("최근 10분 대상 앱 재진입 조건",returnsOn,{returnsOn=it},!busy)
        Numeric("재진입 기준 (회)",returns,{returns=it},!busy)
        Toggle("취침 목표 이후 시청 조건",bedtimeOn,{bedtimeOn=it},!busy)
        Numeric("취침 목표 후 지연 (분)",bedtimeDelay,{bedtimeDelay=it},!busy)
        Numeric("취침 기준 적용 시간 (분)",bedtimeWindow,{bedtimeWindow=it},!busy)
        Text("취침 목표 시각은 기존 목표 설정을 사용합니다. 적용 시간 안에서만 비교하여 자정 전후를 연결하며, 목표가 없으면 이 조건을 제외합니다.",style=MaterialTheme.typography.bodySmall)
    }
    TestSection("2단계 · 실제 개입 및 개인화·스와이프 보정") {
        Numeric("기본 개입 확률 기준 (0~100%)",probability,{probability=it},!busy,true)
        Toggle("개인화 비율 및 스와이프 과열 동적 보정 사용",personalizedOn,{personalizedOn=it},!busy)
        Text("켜 두면 개인 평균 세션 대비 과몰입 비율(±10%p), 전체 폰 사용 중 숏폼 비중(+5~-10%p), 연속 고속 스와이프 과열도(최대 -10%p)를 선형 증감 곡선으로 개입 확률 기준선에 정밀 자동 반영합니다.",style=MaterialTheme.typography.bodySmall)
        Numeric("응답 유효시간 (초, 최대 300)",ttl,{ttl=it},!busy)
        Text("확률 기준을 통과해도 작성·잠금·보류·미션·상황 변경 시에는 표시하지 않습니다. 숏폼의 다음 전환 시점에 다시 확인합니다.",style=MaterialTheme.typography.bodySmall)
    }
    TestSection("재평가·호출 제한 (동적 자동 조절)") {
        val liveState by vm.runtime.state.collectAsState()
        val dynInterval = liveState.dynamicIntervalSeconds ?: 300
        val lastGap = liveState.lastProbabilityGap
        val nextInSec = liveState.nextEvaluationInSeconds ?: 0L
        val addSec = liveState.additionalViewingNeededSeconds ?: 0L

        Card(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "실시간 재평가 간격 & 추가 시청: ${dynInterval}초 (${"%.1f".format(dynInterval / 60.0)}분)",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (lastGap != null) {
                        "직전 평가 확률 격차: -${"%.1f".format(lastGap * 100)}%p → 동적 보간(${dynInterval}초) 적용 중"
                    } else {
                        "첫 평가 전 기본 간격: 300초 (첫 확률 평가 후 30~360초 동적 보간으로 자동 조정)"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (liveState.probability != null) {
                    Text(
                        text = "대기 경과: ${maxOf(0L, dynInterval - nextInSec)}초 / ${dynInterval}초 · 추가 시청: ${maxOf(0L, dynInterval - addSec)}초 / ${dynInterval}초",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "• 격차 ≤ 15%p (기준치 근접/초과): 30초 ~ 90초 (빠른 재평가)\n" +
                           "• 격차 15%p ~ 30%p (중간 격차): 90초 ~ 210초 (1.5 ~ 3.5분)\n" +
                           "• 격차 30%p ~ 50%p+ (큰 격차): 210초 ~ 360초 (3.5 ~ 6.0분)\n" +
                           "• '나중에'·무응답 시: 5분(300초) 쿨다운 대기 후 재개\n" +
                           "• 기기 일일 호출 한도: 무제한 (비용 최적화 자동 관리)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
        }
    }
    error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
    Button(enabled=!busy,onClick={
        try {
            fun int(text:String,label:String)=text.toIntOrNull() ?: error("$label 값을 확인해 주세요.")
            val p=probability.toDoubleOrNull() ?: error("확률을 확인해 주세요.")
            val next=s.copy(enabled=enabled,actualIntervention=actual,instagram=ig,youtube=yt,
                continuousEnabled=continuousOn,continuousSeconds=int(continuous,"시청 기준"),
                returnsEnabled=returnsOn,returnsThreshold=int(returns,"재진입"),
                bedtimeEnabled=bedtimeOn,bedtimeDelayMinutes=int(bedtimeDelay,"취침 지연"),bedtimeWindowMinutes=int(bedtimeWindow,"취침 적용 시간"),
                probabilityThreshold=p/100.0,personalizedEnabled=personalizedOn,reevaluateSeconds=300,
                additionalViewingSeconds=300,resultTtlSeconds=int(ttl,"응답 유효시간"),
                laterSeconds=s.laterSeconds,dailyLimit=999999).validated()
            error=null;vm.save(next)
        } catch(e:Exception) {error=e.message}
    },modifier=Modifier.fillMaxWidth()) {Text("판단 설정 저장")}
    OutlinedButton(enabled=!busy,onClick={vm.save(JevSettings(testerId=s.testerId,collectionConsent=s.collectionConsent))},modifier=Modifier.fillMaxWidth()) {Text("초기 시험 설정으로 복원")}
}

/** Frozen measurement used for the probability check; changes only when the user presses refresh. */
private data class ProbabilitySnapshot(
    val sessionId: String,
    val totalMs: Long,
    val continuousMs: Long,
    val continuousLive: Boolean,
    val swipes: Int,
    val returns: Int,
    val bedtime: Int?,
    val takenAt: Long,
    val enrichedContext: JevContext,
    val liveProbability: Double?,
    val latestTrialProbability: Double?,
    val latestTrialSource: String?,
    val latestLiveProbability: Double?,
    val latestLiveCreatedAt: Long?,
    val latestLiveTrial: JevTrial?,
    val displayBlockingReason: String?,
    val ambientSnapshot: com.example.itv.infrastructure.observation.AmbientSnapshot,
    val bedtimeCareEnabled: Boolean,
    val appSuppression: JevAppSuppressionInfo,
    val additionalViewingNeededSeconds: Long,
    val tokenConfigured: Boolean,
    val isTestModeOn: Boolean,
    val canDrawOverlays: Boolean
) {
    fun context() = enrichedContext
}

private fun takeProbabilitySnapshot(
    context: android.content.Context,
    vm: JevTestViewModel,
    trials: List<JevTrial>
): ProbabilitySnapshot {
    val allSession = vm.runtime.sessionState("ALL")
    val ytSession = vm.runtime.sessionState(JevSettings.YOUTUBE)
    val igSession = vm.runtime.sessionState(JevSettings.INSTAGRAM)
    val devStatus = com.example.itv.domain.coaching.DeveloperStatus.value

    val allC = allSession?.continuousMs ?: 0L
    val sumC = (ytSession?.continuousMs ?: 0L) + (igSession?.continuousMs ?: 0L)
    val continuousNow = maxOf(allC, maxOf(devStatus.usedMs, sumC))

    val latestTrial = trials.firstOrNull { it.probability != null }
    val latestLiveTrial = trials.firstOrNull { it.source == "LIVE" && it.probability != null }

    val takenAt = System.currentTimeMillis()
    // HUD와 100% 동일한 단일 기준 평가 컨텍스트 사용 (세션·스와이프 과열·누적 스와이프·롱폼 전환·실시간 조도/취침 모두 일치)
    val enriched = vm.runtime.currentEvaluationContext(nowWall = takenAt)
    val runtimeState = vm.runtime.state.value
    val suppression = vm.runtime.latestSuppressionInfo()
    val ambient = LightAndBrightnessTracker.getInstance(context).snapshot.value
    val bedtimeCare = com.example.itv.infrastructure.coaching.UserCoachingSettingsStore.getInstance(context).loadSettings().bedtimeCareEnabled
    return ProbabilitySnapshot(
        sessionId = enriched.sessionId,
        totalMs = enriched.sessionMs,
        continuousMs = enriched.continuousMs,
        continuousLive = continuousNow > 0L,
        swipes = enriched.shortformSwipeCount,
        returns = enriched.returns10m,
        bedtime = enriched.bedtimePassedMinutes,
        takenAt = takenAt,
        enrichedContext = enriched,
        liveProbability = runtimeState.probability,
        latestTrialProbability = latestTrial?.probability,
        latestTrialSource = latestTrial?.source,
        latestLiveProbability = runtimeState.probability,
        latestLiveCreatedAt = if (runtimeState.probability != null) latestLiveTrial?.createdAt else null,
        latestLiveTrial = if (runtimeState.probability != null) latestLiveTrial else null,
        displayBlockingReason = vm.runtime.displayBlockingReason(),
        ambientSnapshot = ambient,
        bedtimeCareEnabled = bedtimeCare,
        appSuppression = suppression,
        additionalViewingNeededSeconds = runtimeState.additionalViewingNeededSeconds ?: 0L,
        tokenConfigured = vm.store.tokenConfigured.value,
        isTestModeOn = com.example.itv.presentation.coaching.CoachingAutoStart.testModeEnabled(context),
        canDrawOverlays = android.provider.Settings.canDrawOverlays(context)
    )
}

private fun resolveNotShownReason(
    trial: JevTrial?,
    isActualIntervention: Boolean,
    isTestMode: Boolean,
    isJevEnabled: Boolean,
    canDrawOverlays: Boolean
): String {
    if (isTestMode) {
        return "테스트 모드가 켜져 있어 Jev 대신 고정값 규칙으로 개입함 (설정에서 테스트 모드 끄기 필요)"
    }
    if (!isActualIntervention) {
        return "‘확률 통과 시 실제 개입’ 설정이 꺼져 있어 판단만 기록됨 (설정에서 켜기 필요)"
    }
    if (!isJevEnabled) {
        return "Jev 자동 관측·판단 설정이 꺼져 있음"
    }
    if (!canDrawOverlays) {
        return "‘다른 앱 위에 표시’ 권한이 허용되지 않음"
    }
    val state = trial?.state
    if (state != null && state.startsWith("SUPPRESSED:")) {
        val code = state.removePrefix("SUPPRESSED:")
        return when (code) {
            "OBSERVE_ONLY" -> "‘확률 통과 시 실제 개입’ 설정이 꺼져 있어 개입이 보류됨 (설정에서 켜기 필요)"
            "STALE_CONTEXT_OR_SETTINGS" -> "설정 변경 또는 앱 전환으로 이전 확률이 만료됨"
            "BELOW_PROBABILITY_THRESHOLD" -> "개입 기준 확률 미달"
            "MONITOR_STOPPED" -> "모니터링 서비스 중지로 취소됨"
            "SETTINGS_CHANGED" -> "설정 변경으로 취소됨"
            "STALE_CONTEXT_OR_RESULT" -> "상황 변화로 결과 만료됨"
            "DISPLAY_FAILED" -> "화면 표시 실패"
            else -> "보류됨 ($code)"
        }
    }
    return "숏폼/롱폼 전환 대기 중 (시청 중 개입 금지 원칙에 따라 다음 숏폼 스와이프 또는 롱폼 종료·전환 시 표시)"
}

@Composable
private fun LiveContinuousUsageCard(
    vm: JevTestViewModel,
    targetSeconds: Int,
    continuousEnabled: Boolean,
    fallbackMs: Long,
    snapshotTotalMs: Long,
    snapshotReturns: Int,
    rawShortformMs: Long,
    rawGeneralMs: Long
) {
    var liveContinuousMs by remember(fallbackMs) { mutableLongStateOf(fallbackMs) }

    LaunchedEffect(vm, fallbackMs) {
        while (true) {
            val allC = vm.runtime.sessionState("ALL")?.continuousMs ?: 0L
            val devMs = com.example.itv.domain.coaching.DeveloperStatus.value.usedMs
            val current = maxOf(allC, devMs)
            liveContinuousMs = if (current > 0L) current else fallbackMs
            kotlinx.coroutines.delay(1.seconds)
        }
    }

    val liveSec = liveContinuousMs / 1000.0
    val progress = if (continuousEnabled && targetSeconds > 0) {
        (liveSec / targetSeconds.toDouble()).toFloat().coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "실시간 연속 사용 (전체 통합)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = ItvGreen
                )
                Text(
                    text = "${"%.1f".format(liveSec)}초 / ${if (continuousEnabled) "${targetSeconds}초" else "꺼짐"}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (continuousEnabled && liveSec >= targetSeconds) ItvGreen else MaterialTheme.colorScheme.onSurface
                )
            }
            if (continuousEnabled) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = ItvGreen,
                    trackColor = ItvLine
                )
            }
            Text(
                text = "숏폼 1:1 · 피드/SNS·게임 1:2 · 롱폼/일반 1:3 · ITV 앱 일시정지",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "갱신 시점: 숏폼 ${"%.1f".format(rawShortformMs / 1000.0)}초 + 일반 ${"%.1f".format(rawGeneralMs / 1000.0)}초 · 누적 ${"%.1f".format(snapshotTotalMs / 1000.0)}초 · 재진입 ${snapshotReturns}회",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ProbabilityGaugeBar(
    probabilityPct: Double?,
    baseThresholdPct: Double,
    effectiveThresholdPct: Double,
    passed: Boolean
) {
    val probFrac = ((probabilityPct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    val baseFrac = (baseThresholdPct / 100.0).toFloat().coerceIn(0f, 1f)
    val effFrac = (effectiveThresholdPct / 100.0).toFloat().coerceIn(0f, 1f)
    val fillColor = when {
        probabilityPct == null -> MaterialTheme.colorScheme.outlineVariant
        passed -> ItvGreen
        else -> Color(0xFFD97706)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val w = maxWidth
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(ItvLine)
            )
            if (probabilityPct != null && probFrac > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(probFrac)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(fillColor)
                )
            }
            // Base threshold marker (muted)
            if (kotlin.math.abs(baseThresholdPct - effectiveThresholdPct) >= 0.5) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (w * baseFrac - 1.dp).coerceIn(0.dp, w - 2.dp))
                        .width(2.dp)
                        .height(16.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                )
            }
            // Effective threshold marker (bold)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (w * effFrac - 1.5.dp).coerceIn(0.dp, w - 3.dp))
                    .width(3.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(MaterialTheme.colorScheme.onSurface)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val baseTenths = JevPercentFormat.pctToTenths(baseThresholdPct)
            val effTenths = JevPercentFormat.pctToTenths(effectiveThresholdPct)
            val baseLabel = if (baseTenths != effTenths) {
                "기본 ${JevPercentFormat.formatTenths(baseTenths)}% → 적용 기준 ${JevPercentFormat.formatTenths(effTenths)}%"
            } else {
                "적용 기준 ${JevPercentFormat.formatTenths(effTenths)}%"
            }
            Text(baseLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("100%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DeltaFactorRow(
    title: String,
    rangeHint: String,
    detail: String,
    deltaPct: Double,
    excluded: Boolean = false
) {
    val deltaTenths = JevPercentFormat.pctToTenths(deltaPct)
    val isNeg = deltaTenths < 0
    val isPos = deltaTenths > 0
    val chipBg = when {
        excluded -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        isNeg -> Color(0xFFFEE2E2)
        isPos -> Color(0xFFDBEAFE)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    }
    val chipFg = when {
        excluded -> MaterialTheme.colorScheme.onSurfaceVariant
        isNeg -> Color(0xFFB91C1C)
        isPos -> Color(0xFF1D4ED8)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val deltaText = if (excluded) "제외" else JevPercentFormat.formatSignedDeltaTenths(deltaTenths)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(rangeHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = chipBg
        ) {
            Text(
                text = deltaText,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = chipFg
            )
        }
    }
}

@Composable
private fun DynamicTierRow(
    tierLabel: String,
    gapRange: String,
    intervalText: String,
    active: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (active) ItvGreen.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) ItvGreen else ItvLine)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tierLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) ItvGreen else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = gapRange,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = intervalText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (active) ItvGreen else MaterialTheme.colorScheme.onSurface
                )
                if (active) {
                    Surface(shape = RoundedCornerShape(6.dp), color = ItvGreen) {
                        Text(
                            text = "현재",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ObservationTestPage(vm: JevTestViewModel, busy: Boolean) {
    val s by vm.store.settings.collectAsState()
    val liveState by vm.runtime.state.collectAsState()
    val answer by vm.manualAnswer.collectAsState()
    val trials by vm.store.dao.trials().collectAsState(initial = emptyList())
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var snapshot by remember { mutableStateOf<ProbabilitySnapshot?>(null) }
    var showDetails by rememberSaveable { mutableStateOf(false) }

    // 최초 진입·실시간 확률 변동·설정 변경 시 HUD와 동일한 최신 스냅샷으로 동기화
    LaunchedEffect(s.revision, liveState.probability, trials.size) {
        snapshot = takeProbabilitySnapshot(context, vm, trials)
    }

    // 다른 앱(유튜브·인스타 등)에서 돌아왔을 때도 HUD와 즉시 일치하도록 ON_RESUME마다 스냅샷 갱신
    DisposableEffect(lifecycleOwner, trials) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                snapshot = takeProbabilitySnapshot(context, vm, trials)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    TestSection("실시간 측정 테스트 (전체 통합)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = ItvGreen.copy(alpha = 0.14f)) {
                Text(
                    text = "전체 통합 기준",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ItvGreen
                )
            }
            snapshot?.let {
                val takenAt = Instant.ofEpochMilli(it.takenAt).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                Text(
                    text = "마지막 갱신 $takenAt",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedButton(
            onClick = { snapshot = takeProbabilitySnapshot(context, vm, trials) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("측정값 갱신 (토큰 사용 없음)")
        }

        val snap = snapshot
        if (snap == null) {
            Text("갱신 버튼을 눌러 측정값을 불러오세요.")
        } else {
            val ctx = snap.context()
            val adj = JevCandidatePolicy.computeThresholdAdjustment(s, ctx)
            val baseThresholdPct = s.probabilityThreshold * 100.0
            val effThresholdPct = adj.effectiveThreshold * 100.0
            val matchedReasons = JevCandidatePolicy.reasons(ctx, s)
            val reasonKor = matchedReasons.map { r ->
                when (r) {
                    "CONTINUOUS" -> "연속시청"
                    "REPEATED_RETURNS" -> "반복재진입"
                    "BEDTIME" -> "취침시간"
                    "PERSONAL_SESSION_EXCEEDED" -> "평균세션초과"
                    "RAPID_SWIPE_OVERHEAT" -> "스와이프과열"
                    "PRE_BEDTIME_DARK_USAGE" -> "취침전암실사용"
                    "CONTINUOUS_FATIGUE" -> "연속피로누적"
                    "LONGFORM_BINGE_CHAIN" -> "롱폼영상연속전환"
                    "SHORTFORM_SWIPE_COUNT" -> "숏폼누적스와이프"
                    else -> r
                }
            }

            val callBlocker = when {
                !s.enabled -> "Jev 테스트 꺼짐 (판단 설정 탭에서 켜기 필요)"
                snap.isTestModeOn -> "30초 테스트 모드 켜짐 (끄면 Jev 자동 호출)"
                !s.collectionConsent -> "외부 전송 미동의 (연결 탭에서 동의 필요)"
                !snap.tokenConfigured -> "테스트 토큰 미등록 (연결 탭에서 저장 필요)"
                else -> null
            }
            if (callBlocker != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "호출 차단: $callBlocker",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // 연속 사용 초만 실시간으로 증가 표시 (나머지 지표는 갱신 버튼 기준 고정)
            LiveContinuousUsageCard(
                vm = vm,
                targetSeconds = s.continuousSeconds,
                continuousEnabled = s.continuousEnabled,
                fallbackMs = snap.continuousMs,
                snapshotTotalMs = snap.totalMs,
                snapshotReturns = snap.returns,
                rawShortformMs = ctx.rawShortformMs,
                rawGeneralMs = ctx.rawGeneralMs
            )

            // 1. 개입 판단 확률 (한눈에 보는 판정 카드 - HUD와 동일한 0.1% 단위 기준)
            val activeManualAnswer = answer?.takeIf { it.trial.createdAt >= snap.takenAt }
            val evalProb = activeManualAnswer?.probability ?: snap.liveProbability
            val evalProbPct = evalProb?.times(100.0)
            val evalProbTenths = evalProb?.let { JevPercentFormat.toTenthsPct(it) }
            val baseThrTenths = JevPercentFormat.toTenthsPct(s.probabilityThreshold)
            val effThrTenths = JevPercentFormat.toTenthsPct(adj.effectiveThreshold)
            val totalDeltaTenths = effThrTenths - baseThrTenths
            val diffTenths = evalProbTenths?.minus(effThrTenths)

            val probSourceLabel = when {
                activeManualAnswer != null -> "방금 수동 요청 (${activeManualAnswer.trial.latencyMs}ms)"
                snap.liveProbability != null -> {
                    val t = snap.latestLiveCreatedAt?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                    }
                    if (t != null) "LIVE · $t" else "LIVE 최신"
                }
                snap.latestTrialProbability != null ->
                    "현재 세션 측정 전 (이전 ${JevPercentFormat.formatRatioPct(snap.latestTrialProbability)}%)"
                else -> "첫 Jev 확률 측정 전"
            }
            val passed = evalProb != null && JevCandidatePolicy.passes(evalProb, s, ctx)

            CompactCheckGroup("1. 개입 판단 확률") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Jev 판단 확률", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = evalProbTenths?.let { "${JevPercentFormat.formatTenths(it)}%" } ?: "--%",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = when {
                                    evalProbTenths == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                    passed -> ItvGreen
                                    else -> Color(0xFFD97706)
                                }
                            )
                            Text(
                                text = probSourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("적용 개입 기준", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${JevPercentFormat.formatTenths(effThrTenths)}%",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val deltaCaption = if (!s.personalizedEnabled) {
                                "보정 꺼짐"
                            } else if (totalDeltaTenths != 0) {
                                "기본 ${JevPercentFormat.formatTenths(baseThrTenths)}% (${JevPercentFormat.formatSignedDeltaTenths(totalDeltaTenths)})"
                            } else {
                                "기본 ${JevPercentFormat.formatTenths(baseThrTenths)}% (변동 없음)"
                            }
                            Text(
                                text = deltaCaption,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // 판정 요약 배너
                val verdictBg = when {
                    diffTenths == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    passed -> ItvGreen.copy(alpha = 0.16f)
                    else -> Color(0xFFFEF3C7)
                }
                val verdictFg = when {
                    diffTenths == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    passed -> ItvGreen
                    else -> Color(0xFFB45309)
                }
                val verdictText = when {
                    diffTenths == null -> "확률 산출 대기 · 호출 조건 ${if (reasonKor.isNotEmpty()) "충족 (${reasonKor.joinToString(", ")})" else "미충족"}"
                    passed -> "개입 기준 통과 (${JevPercentFormat.formatSignedDeltaTenths(diffTenths)} 초과) · 개입 대상"
                    else -> "개입 기준 미달 (${JevPercentFormat.formatSignedDeltaTenths(diffTenths)} 부족) · 미개입"
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = verdictBg
                ) {
                    Text(
                        text = verdictText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = verdictFg,
                        textAlign = TextAlign.Center
                    )
                }

                ProbabilityGaugeBar(
                    probabilityPct = evalProbPct,
                    baseThresholdPct = baseThresholdPct,
                    effectiveThresholdPct = effThresholdPct,
                    passed = passed
                )

                CompactCheckRow(
                    label = "호출 조건",
                    value = if (reasonKor.isNotEmpty()) "충족 (${reasonKor.joinToString(", ")})" else "미충족",
                    highlight = reasonKor.isNotEmpty()
                )

                val displayTrial = activeManualAnswer?.trial ?: snap.latestLiveTrial
                if (passed && displayTrial != null) {
                    val displayedAt = displayTrial.displayedAt
                    val isDisplayed = displayedAt != null
                    val displayText = if (isDisplayed) {
                        val dispTime = Instant.ofEpochMilli(displayedAt)
                            .atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                        "표시 완료 ($dispTime)"
                    } else {
                        val reason = snap.displayBlockingReason ?: resolveNotShownReason(
                            trial = displayTrial,
                            isActualIntervention = s.actualIntervention,
                            isTestMode = snap.isTestModeOn,
                            isJevEnabled = s.enabled,
                            canDrawOverlays = snap.canDrawOverlays
                        )
                        "미표시 · $reason"
                    }
                    CompactCheckRow(
                        label = "개입 표시 상태",
                        value = displayText,
                        highlight = !isDisplayed
                    )
                }
            }

            // 2. 개입 기준 확률 변동 (보정 내역 한눈에 보기)
            CompactCheckGroup("2. 개입 기준 확률 변동") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (s.personalizedEnabled) {
                                "기본 ${JevPercentFormat.formatTenths(baseThrTenths)}%  ${JevPercentFormat.formatSignedDeltaTenths(totalDeltaTenths)}  →  적용 ${JevPercentFormat.formatTenths(effThrTenths)}%"
                            } else {
                                "기본 ${JevPercentFormat.formatTenths(baseThrTenths)}% 고정 (개인화 동적 보정 꺼짐)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (totalDeltaTenths < 0) Color(0xFFB91C1C) else if (totalDeltaTenths > 0) Color(0xFF1D4ED8) else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "마이너스(-%p)일수록 개입이 더 빨라지고, 플러스(+%p)일수록 기준이 완화됩니다. (총 보정 -40~+25%p)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val sessionRatioStr = ctx.sessionVsAvgRatio?.let { "평균 대비 ${(it * 100).roundToInt()}%" } ?: "집계 중"
                val avgSessionStr = ctx.personalAvgSessionMinutes?.let {
                    val totalSec = (it * 60).roundToInt()
                    val m = totalSec / 60
                    val sec = totalSec % 60
                    if (sec > 0) "기준 ${m}분 ${sec}초" else "기준 ${m}분"
                } ?: "기준 수집 중"
                DeltaFactorRow(
                    title = "세션 과몰입",
                    rangeHint = "±10%p",
                    detail = "$sessionRatioStr ($avgSessionStr)",
                    deltaPct = adj.sessionDelta * 100.0
                )

                HorizontalDivider(color = ItvLine.copy(alpha = 0.6f))
                val swipeHeatDetail = if (JevCandidatePolicy.isShortformContext(ctx)) {
                    val spmVal = ctx.effectiveSpm1m ?: 0.0
                    val streakVal = ctx.fastSwipeStreak
                    if (spmVal > 0.0 || streakVal > 0) {
                        "${"%.1f".format(spmVal)} SPM · 연속고속 ${streakVal}회 (5 SPM 초과 시 적용)"
                    } else {
                        "숏폼 탐색 안정 (5 SPM 초과 시 적용)"
                    }
                } else {
                    "비숏폼 화면 (0%p)"
                }
                DeltaFactorRow(
                    title = "스와이프 과열",
                    rangeHint = "0~-10%p",
                    detail = swipeHeatDetail,
                    deltaPct = adj.swipeDelta * 100.0
                )

                HorizontalDivider(color = ItvLine.copy(alpha = 0.6f))
                val ambForLight = snap.ambientSnapshot
                val bedtimeDetail = when {
                    ctx.isNearOrOccluded -> "센서 가림 감지 (0cm 근접 · 보정 제외)"
                    adj.bedtimeDelta < 0 -> {
                        val recDist = ctx.recommendedBedtimeDistanceMinutes
                        val rangeWidth = ctx.recommendedBedtimeRangeMinutes.coerceIn(30, 120)
                        val distStr = when {
                            recDist != null && recDist < 0 -> "권장 취침 ${-recDist}분 전"
                            recDist != null && recDist < rangeWidth -> "권장 구간 중 (마감 ${rangeWidth - recDist}분 전)"
                            recDist != null -> "권장 마감 +${recDist - rangeWidth}분"
                            ctx.bedtimeDistanceMinutes != null -> if (ctx.bedtimeDistanceMinutes < 0) "취침 ${-ctx.bedtimeDistanceMinutes}분 전" else "취침 ${ctx.bedtimeDistanceMinutes}분 경과"
                            else -> "취침 임박"
                        }
                        val lightPrefix = when {
                            ambForLight.effectiveDarkRoom -> "암실 시청 · "
                            ambForLight.isLikelyShadowInLitRoom -> "그늘 차단(비암실) · "
                            else -> ""
                        }
                        "$lightPrefix$distStr (${ctx.ambientLux?.toInt() ?: 0}lx · 밝기 ${ctx.screenBrightness ?: 0})"
                    }
                    adj.bedtimeDelta > 0 -> "주간/밝은 환경 (${ctx.ambientLux?.toInt() ?: 0}lx · 밝기 ${ctx.screenBrightness ?: 0})"
                    ambForLight.isLikelyShadowInLitRoom -> "그림자/그늘 제외 · 비암실 (${ctx.ambientLux?.toInt() ?: 0}lx · 밝기 ${ctx.screenBrightness ?: 0})"
                    else -> "일반 실내 조명 (${ctx.ambientLux?.toInt() ?: 0}lx · 밝기 ${ctx.screenBrightness ?: 0})"
                }
                DeltaFactorRow(
                    title = "취침환경 · 조도",
                    rangeHint = "-30~+15%p",
                    detail = bedtimeDetail,
                    deltaPct = adj.bedtimeDelta * 100.0
                )

                HorizontalDivider(color = ItvLine.copy(alpha = 0.6f))
                val fatigueMin = ctx.continuousMs / 60000.0
                val fatigueDetail = when {
                    fatigueMin >= 30.0 -> "고위험 (${"%.1f".format(fatigueMin)}분 연속)"
                    fatigueMin >= 15.0 -> "주의 (${"%.1f".format(fatigueMin)}분 연속)"
                    else -> "정상 (${"%.1f".format(fatigueMin)}분 연속 · 15분 미만 0%p)"
                }
                DeltaFactorRow(
                    title = "연속 시청 피로",
                    rangeHint = "0~-4%p",
                    detail = fatigueDetail,
                    deltaPct = adj.fatigueDelta * 100.0
                )

                HorizontalDivider(color = ItvLine.copy(alpha = 0.6f))
                val lfSwitchStr = if (adj.longformSwitchDelta < 0.0) {
                    "전환 ${ctx.consecutiveLongformChainCount}회 (${JevPercentFormat.formatSignedDeltaTenths(JevPercentFormat.toTenthsPct(adj.longformSwitchDelta))})"
                } else {
                    "전환 ${ctx.consecutiveLongformChainCount}회 (2회+ 적용)"
                }
                val sfSwipeStr = if (adj.shortformSwipeCountDelta < 0.0) {
                    "스와이프 ${ctx.shortformSwipeCount}회 (${JevPercentFormat.formatSignedDeltaTenths(JevPercentFormat.toTenthsPct(adj.shortformSwipeCountDelta))})"
                } else {
                    "스와이프 ${ctx.shortformSwipeCount}회 (11회+ 적용)"
                }
                DeltaFactorRow(
                    title = "롱폼 전환 · 숏폼 스와이프",
                    rangeHint = "0~-10%p",
                    detail = "유튜브 롱폼 $lfSwitchStr · 숏폼 $sfSwipeStr",
                    deltaPct = adj.contentSwitchDelta * 100.0
                )
            }

            // 3. 동적 재평가 확률 변동 (격차에 따른 재평가 간격 변화 한눈에 보기)
            val appSuppression = snap.appSuppression
            val isLongformOrAll = ctx.rawGeneralMs >= ctx.rawShortformMs
            val activeGap = when {
                evalProb != null -> ((effThresholdPct / 100.0) - evalProb).coerceAtLeast(0.0)
                appSuppression.isAsked && appSuppression.lastProbabilityGap != null -> appSuppression.lastProbabilityGap
                else -> null
            }
            val effectiveIntervalSec = when {
                activeManualAnswer != null -> JevCandidatePolicy.calculateDynamicInterval(effThresholdPct / 100.0, activeManualAnswer.probability, isLongformOrAll)
                appSuppression.isAsked -> appSuppression.dynamicIntervalSeconds
                evalProb != null -> JevCandidatePolicy.calculateDynamicInterval(effThresholdPct / 100.0, evalProb, isLongformOrAll)
                else -> appSuppression.dynamicIntervalSeconds
            }
            val nextInSec = appSuppression.nextEvaluationInSeconds ?: 0L
            val addSec = snap.additionalViewingNeededSeconds

            CompactCheckGroup("3. 동적 재평가 확률 변동") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "재평가 간격 ${effectiveIntervalSec}초",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = ItvGreen
                            )
                            Text(
                                text = if (isLongformOrAll) "일반 환산 약 ${"%.1f".format(effectiveIntervalSec * 3.0 / 60.0)}분" else "숏폼 약 ${"%.1f".format(effectiveIntervalSec / 60.0)}분",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val gapSummary = when {
                            activeGap != null && evalProb != null && evalProb >= adj.effectiveThreshold ->
                                "기준 통과 상태 (격차 0%p) → 최소 간격 ${effectiveIntervalSec}초 적용"
                            activeGap != null -> {
                                val gapTenths = if (evalProbTenths != null) {
                                    (effThrTenths - evalProbTenths).coerceAtLeast(0)
                                } else {
                                    JevPercentFormat.toTenthsPct(activeGap)
                                }
                                "기준과 격차 -${JevPercentFormat.formatTenths(gapTenths)}%p → 선형 보간 ${effectiveIntervalSec}초 적용"
                            }
                            else ->
                                "첫 실시간 평가 전 기본값 ${effectiveIntervalSec}초 (평가 후 격차에 따라 자동 변동)"
                        }
                        Text(
                            text = gapSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, ItvLine)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("다음 재평가 대기", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (nextInSec > 0) "${nextInSec}초 남음" else "대기 충족",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (nextInSec > 0) MaterialTheme.colorScheme.onSurface else ItvGreen
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, ItvLine)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("필요 추가 시청", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (addSec > 0) "${addSec}초 남음" else "시청량 충족",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (addSec > 0) MaterialTheme.colorScheme.onSurface else ItvGreen
                            )
                        }
                    }
                }

                val activeTier = activeGap?.let { g ->
                    when {
                        g <= 0.0 -> 0
                        g <= 0.15 -> 1
                        g <= 0.30 -> 2
                        else -> 3
                    }
                } ?: -1

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = if (isLongformOrAll) "확률 격차별 재평가 변동표 (일반/통합 기준)" else "확률 격차별 재평가 변동표 (숏폼 1:1 기준)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DynamicTierRow(
                        tierLabel = "통과/초과",
                        gapRange = "격차 0%p",
                        intervalText = if (isLongformOrAll) "60초 (실사용 3분)" else "30초 (0.5분)",
                        active = activeTier == 0
                    )
                    DynamicTierRow(
                        tierLabel = "근접",
                        gapRange = "0 ~ 15%p",
                        intervalText = if (isLongformOrAll) "60~120초 (3~6분)" else "30~90초 (0.5~1.5분)",
                        active = activeTier == 1
                    )
                    DynamicTierRow(
                        tierLabel = "중간",
                        gapRange = "15 ~ 30%p",
                        intervalText = if (isLongformOrAll) "120~240초 (6~12분)" else "90~210초 (1.5~3.5분)",
                        active = activeTier == 2
                    )
                    DynamicTierRow(
                        tierLabel = "원거리",
                        gapRange = "30%p 이상",
                        intervalText = if (isLongformOrAll) "240~360초 (12~18분)" else "210~360초 (3.5~6분)",
                        active = activeTier == 3
                    )
                }
            }

            // 4. 취침 3분기 케어 판정 퍼센트 (상시 표시)
            val ambCard = snap.ambientSnapshot
            val bedtimePct = ambCard.bedtimeScore.coerceIn(0, 100)
            val inBedtimeTimeWindow = ambCard.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.APPROACHING ||
                ambCard.bedtimePhase == com.example.itv.infrastructure.observation.BedtimePhase.PAST_BEDTIME
            val effectiveDarkGate = !ambCard.isOccluded && !ambCard.isLikelyShadowInLitRoom &&
                com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isEffectiveDarkRoom(
                    ambientLux = ambCard.lux,
                    isOccluded = ambCard.isOccluded,
                    isLikelyShadow = ambCard.isLikelyShadowInLitRoom,
                    isBedtimeWindow = inBedtimeTimeWindow,
                    isLyingDown = ambCard.posture == UserPosture.LYING_DOWN,
                    isTestMode = false,
                    isEveningOrNight = com.example.itv.domain.coaching.ContextualPreInterventionPolicy.isEveningOrNightHour(
                        java.time.LocalTime.now().hour
                    )
                )
            CompactCheckGroup("4. 취침 3분기 케어 판정 (커트라인 60%)") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = if (ambCard.isBedtimeCandidate) Color(0xFFFEE2E2).copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "취침 판정 점수  ${bedtimePct}% / 100%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (ambCard.isBedtimeCandidate) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (ambCard.isBedtimeCandidate) "3분기 대상 (60%+)" else "미충족",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (ambCard.isBedtimeCandidate) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LinearProgressIndicator(
                            progress = { bedtimePct / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (ambCard.isBedtimeCandidate) Color(0xFFDC2626) else ItvGreen,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                        )
                        CompactCheckRow(
                            label = "점수 내역",
                            value = ambCard.bedtimeScoreBreakdown
                        )
                        val shadowStatusStr = if (ambCard.isLikelyShadowInLitRoom) {
                            val peak = ambCard.recentPeakLux?.toInt()?.let { "${it}lx" } ?: "밝은 실내"
                            "그늘 차단 (최근 피크 $peak)"
                        } else {
                            "통과"
                        }
                        CompactCheckRow(
                            label = "필수 게이트 (AND)",
                            value = "시간대 ${if (inBedtimeTimeWindow) "✓" else "✕"} · 실질암실 ${if (effectiveDarkGate) "✓" else "✕"} · 그림자가드 $shadowStatusStr · 60%+ ${if (bedtimePct >= 60) "✓" else "✕"}",
                            highlight = ambCard.isBedtimeCandidate
                        )
                        CompactCheckRow(
                            label = "취침 3분기 설정",
                            value = if (snap.bedtimeCareEnabled) "ON (자세·조도·시간대 충족 시 작동)" else "OFF (설정에서 비활성화됨)"
                        )
                    }
                }
            }

            // 5. 세부 관측 맥락 (접기/펼치기 - 갱신 시점 고정)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, ItvLine)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDetails = !showDetails },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "세부 관측 맥락 (물리 시간 · 롱폼 · 취침 점수 · 각도)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ItvGreen
                        )
                        Text(
                            text = if (showDetails) "접기 ▴" else "펼치기 ▾",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showDetails) {
                        val rawPhysicalMs = ctx.rawShortformMs + ctx.rawGeneralMs
                        val rawLowMs = (ctx.rawGeneralMs - ctx.rawMidWeightMs).coerceAtLeast(0L)
                        val sfRatio = if (rawPhysicalMs > 0L) (ctx.rawShortformMs.toDouble() / rawPhysicalMs.toDouble()) * 100.0 else 0.0
                        val weightedMs = ctx.rawShortformMs + (ctx.rawMidWeightMs / 2L) + (rawLowMs / 3L)
                        CompactCheckRow(
                            label = "물리 사용 시간",
                            value = "${"%.1f".format(rawPhysicalMs / 1000.0)}초 (숏폼 ${"%.1f".format(ctx.rawShortformMs / 1000.0)}초 + 피드·게임 ${"%.1f".format(ctx.rawMidWeightMs / 1000.0)}초 + 롱폼·일반 ${"%.1f".format(rawLowMs / 1000.0)}초)"
                        )
                        CompactCheckRow(
                            label = "숏폼 비중 / 환산",
                            value = "${"%.1f".format(sfRatio)}% · 환산 ${"%.1f".format(weightedMs / 1000.0)}초 (1:1 / 1:2 / 1:3)"
                        )
                        CompactCheckRow(
                            label = "롱폼 시청 분석",
                            value = "롱폼 ${"%.0f".format(ctx.longformWatchMs / 1000.0)}초 · 현재영상 ${"%.0f".format(ctx.currentVideoWatchMs / 1000.0)}초 · 완료 ${ctx.completedLongformCount}편 (${ctx.youtubeWatchMode ?: "대기"})"
                        )
                        val amb = snap.ambientSnapshot
                        CompactCheckRow(
                            label = "취침 점수 (60점+)",
                            value = "${amb.bedtimeScore}점 / 100점 · ${if (amb.isBedtimeCandidate) "취침 케어 대상" else "일상 활동"} (${if (snap.bedtimeCareEnabled) "설정 ON" else "설정 OFF"})",
                            highlight = amb.isBedtimeCandidate
                        )
                        CompactCheckRow(
                            label = "취침 점수 내역",
                            value = amb.bedtimeScoreBreakdown
                        )
                        val postureStr = when (amb.posture) {
                            UserPosture.LYING_DOWN -> "수평/하향 (${amb.pitchDegrees?.toInt() ?: 0}° · 경추 고하중)"
                            UserPosture.SITTING_OR_STANDING -> "정면 파지 (${amb.pitchDegrees?.toInt() ?: 0}° · 어깨/허리)"
                            UserPosture.TABLE_OR_DESK -> "테이블 거치 (${amb.pitchDegrees?.toInt() ?: 0}° · 고개 숙임)"
                            UserPosture.FACEDOWN -> "엎어둠 (완전 차단)"
                            else -> "각도 측정 중 (${amb.pitchDegrees?.toInt() ?: 0}°)"
                        }
                        CompactCheckRow(label = "파지 각도", value = postureStr)
                    }
                }
            }
        }

        Button(
            enabled = !busy && s.collectionConsent && snap != null,
            onClick = { snap?.let { vm.manual(it.context()) } },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("현재 전체 측정값으로 Jev 확률 요청 (토큰 1회)")
        }
    }

    FlexibleBedtimePhase1TestSection(
        onRefreshSnapshot = { snapshot = takeProbabilitySnapshot(context, vm, trials) }
    )
}

@Composable
private fun FlexibleBedtimePhase1TestSection(
    onRefreshSnapshot: () -> Unit
) {
    val context = LocalContext.current
    val overrideRev by com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.revision.collectAsState()
    val alarmRev by com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.revision.collectAsState()
    val ambient by com.example.itv.infrastructure.observation.LightAndBrightnessTracker.getInstance(context).snapshot.collectAsState()
    var localRefreshTick by remember { mutableLongStateOf(0L) }

    val nowZdt = remember(overrideRev, alarmRev, localRefreshTick) {
        java.time.ZonedDateTime.now(ZoneId.systemDefault())
    }
    val nightDateIso = remember(nowZdt) {
        com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.resolveNightDate(nowZdt).toString()
    }
    val usualWakeH = remember(ambient) {
        ambient.recommendedBedtimeStartHour?.let { rh ->
            val rm = ambient.recommendedBedtimeStartMinute ?: 0
            (((rh * 60 + rm + 8 * 60) % 1440) + 1440) % 1440 / 60
        } ?: 7
    }
    val usualWakeM = remember(ambient) {
        ambient.recommendedBedtimeStartHour?.let { rh ->
            val rm = ambient.recommendedBedtimeStartMinute ?: 0
            (((rh * 60 + rm + 8 * 60) % 1440) + 1440) % 1440 % 60
        } ?: 30
    }

    val activeOverride = remember(overrideRev, nowZdt) {
        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.getActiveOverride(context, nowZdt)
    }
    val autoSyncAlarm = remember(overrideRev) {
        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.isAutoSyncAlarmEnabled(context)
    }
    val debugIrregular = remember(overrideRev) {
        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.getDebugForceIrregular(context)
    }
    val alarmSnap = remember(alarmRev, overrideRev, localRefreshTick, usualWakeH, usualWakeM) {
        com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.readAlarmSnapshot(
            context = context,
            now = nowZdt,
            usualExpectedWakeHour = usualWakeH,
            usualExpectedWakeMinute = usualWakeM
        )
    }

    val rawOsText = remember(alarmSnap) {
        val ms = alarmSnap.rawOsAlarm.triggerTimeWallMs
        if (ms == null) {
            "없음 (AlarmManager.nextAlarmClock = null)"
        } else {
            val zdt = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
            val pkg = alarmSnap.rawOsAlarm.creatorPackage ?: "패키지 비공개"
            "%s %02d:%02d (%s)".format(zdt.toLocalDate(), zdt.hour, zdt.minute, pkg)
        }
    }

    // A안 사후 악용 검증 실시간 비교 시뮬레이션 (02:00 취침, 평소 23:30 기준)
    val honoredSim = remember {
        com.example.itv.domain.records.DailyHealthEvaluator.evaluate(
            com.example.itv.domain.records.DailyHealthContext(
                date = LocalDate.now().minusDays(1),
                isToday = false,
                isFinalized = true,
                bedtimeMinute = 2 * 60,
                wakeupMinute = 9 * 60,
                sleepDurationMinutes = 420.0,
                baselineBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeEndMinute = 0 * 60 + 30,
                tonightOverrideSource = com.example.itv.domain.sleep.TonightOverrideSource.INTERVENTION_PROMISE,
                tonightOverrideKind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                tonightOverrideShiftMinutes = 120
            )
        )
    }
    val abusedSim = remember {
        com.example.itv.domain.records.DailyHealthEvaluator.evaluate(
            com.example.itv.domain.records.DailyHealthContext(
                date = LocalDate.now().minusDays(1),
                isToday = false,
                isFinalized = true,
                bedtimeMinute = 2 * 60,
                wakeupMinute = 6 * 60 + 30,
                sleepDurationMinutes = 270.0,
                baselineBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeMinute = 23 * 60 + 30,
                recommendedBedtimeEndMinute = 0 * 60 + 30,
                tonightOverrideSource = com.example.itv.domain.sleep.TonightOverrideSource.INTERVENTION_PROMISE,
                tonightOverrideKind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                tonightOverrideShiftMinutes = 120
            )
        )
    }

    TestSection("🌙 취침 일정 유연화 · 알람 연동 테스트 (A/B/C/D)") {
        // 1. C안: OS 알람 조회 & Mock 알람 주입 테스트
        Text(
            "1. C안 · 시스템 기상 알람 연동 (AlarmManager.getNextAlarmClock)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ItvGreen
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("실제 기기 OS 알람: $rawOsText", style = MaterialTheme.typography.bodySmall)
                Text(
                    "현재 평가 대상: " + if (alarmSnap.mockAlarm != null) {
                        "Mock %02d:%02d (${alarmSnap.mockAlarm.packageName})".format(
                            alarmSnap.mockAlarm.hour, alarmSnap.mockAlarm.minute
                        )
                    } else {
                        "실제 OS 알람 사용 중"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "필터·판정: ${alarmSnap.evaluation.filterReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (alarmSnap.evaluation.shouldSuggestSync) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
                alarmSnap.evaluation.suggestionText?.let {
                    Text("제안 문구: $it", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.setMockAlarm(context, 9, 30)
                localRefreshTick++
                onRefreshSnapshot()
            }) { Text("Mock 09:30") }
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.setMockAlarm(context, 10, 30)
                localRefreshTick++
                onRefreshSnapshot()
            }) { Text("Mock 10:30") }
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.setMockAlarm(context, 6, 0)
                localRefreshTick++
                onRefreshSnapshot()
            }) { Text("Mock 06:00") }
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.setMockAlarm(context, 15, 0)
                localRefreshTick++
                onRefreshSnapshot()
            }) { Text("Mock 15:00(제외)") }
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.clearMockAlarm(context)
                localRefreshTick++
                onRefreshSnapshot()
            }) { Text("Mock 해제") }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                        .setAutoSyncAlarmEnabled(context, !autoSyncAlarm)
                    localRefreshTick++
                    onRefreshSnapshot()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (autoSyncAlarm) "자동 연동: ON" else "자동 연동: OFF")
            }
            Button(
                enabled = alarmSnap.evaluation.isValidWakeAlarm && alarmSnap.evaluation.alarmHour != null,
                onClick = {
                    val ev = alarmSnap.evaluation
                    if (ev.alarmHour != null && ev.alarmMinute != null) {
                        com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                            context = context,
                            override = com.example.itv.domain.sleep.TonightBedtimeOverride(
                                nightDateIso = nightDateIso,
                                kind = com.example.itv.domain.sleep.TonightOverrideKind.CUSTOM_WAKE_TIME,
                                source = com.example.itv.domain.sleep.TonightOverrideSource.SYSTEM_ALARM,
                                customWakeHour = ev.alarmHour,
                                customWakeMinute = ev.alarmMinute,
                                baselineExpectedWakeMinute = usualWakeH * 60 + usualWakeM,
                                createdAtWallMs = System.currentTimeMillis()
                            )
                        )
                        localRefreshTick++
                        onRefreshSnapshot()
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("감지 알람 적용")
            }
        }

        HorizontalDivider()

        // 2. B안 & A안: 1회 변경 + 취침 케어 4분기 팝업 직접 테스트
        Text(
            "2. B안/A안 · 오늘 밤 1회 변경 & 취침 케어 4분기",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ItvGreen
        )
        Text(
            text = "현재 적용 상태: " + (activeOverride?.let {
                "${it.shortLabel()} (출처: ${it.source.name}, 주기: ${it.nightDateIso})"
            } ?: "없음 (평소 패턴)") +
                "\n실시간 센서 반영: ${ambient.tonightOverrideLabel ?: "없음"} · 취침케어 쉬기=${ambient.isBedtimeCareSkippedTonight}",
            style = MaterialTheme.typography.bodySmall
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                    context,
                    com.example.itv.domain.sleep.TonightBedtimeOverride(
                        nightDateIso = nightDateIso,
                        kind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                        source = com.example.itv.domain.sleep.TonightOverrideSource.SLEEP_TAB,
                        shiftMinutes = 60,
                        baselineExpectedWakeMinute = usualWakeH * 60 + usualWakeM,
                        createdAtWallMs = System.currentTimeMillis()
                    )
                )
                onRefreshSnapshot()
            }) { Text("B: +1시간") }
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                    context,
                    com.example.itv.domain.sleep.TonightBedtimeOverride(
                        nightDateIso = nightDateIso,
                        kind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                        source = com.example.itv.domain.sleep.TonightOverrideSource.INTERVENTION_PROMISE,
                        shiftMinutes = 120,
                        baselineExpectedWakeMinute = usualWakeH * 60 + usualWakeM,
                        createdAtWallMs = System.currentTimeMillis()
                    )
                )
                onRefreshSnapshot()
            }) { Text("A: 늦잠약속 +2h") }
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                    context,
                    com.example.itv.domain.sleep.TonightBedtimeOverride(
                        nightDateIso = nightDateIso,
                        kind = com.example.itv.domain.sleep.TonightOverrideKind.SKIP_TONIGHT,
                        source = com.example.itv.domain.sleep.TonightOverrideSource.INTERVENTION_PROMISE,
                        baselineExpectedWakeMinute = usualWakeH * 60 + usualWakeM,
                        createdAtWallMs = System.currentTimeMillis()
                    )
                )
                onRefreshSnapshot()
            }) { Text("A: 오늘 쉬기") }
            OutlinedButton(onClick = {
                com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.clearActiveOverride(context, nowZdt)
                onRefreshSnapshot()
            }) { Text("초기화") }
        }
        Button(
            onClick = {
                com.example.itv.presentation.sleep.BedtimeCareController.getInstance(context)
                    .showBedtimeCareDialog(
                        containerHost = null,
                        bedtimePassedMinutes = 25,
                        continuousMinutes = 18.0,
                        jevProbabilityDiff = 0.08,
                        startExpanded = true,
                        onOutcome = { outcome ->
                            com.example.itv.presentation.components.ItvToast.info(
                                context,
                                "취침 케어 선택 결과: ${outcome.name}"
                            )
                            onRefreshSnapshot()
                        }
                    )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("취침 케어 4분기 팝업 직접 테스트 (4번: 내일 늦게 일어나요)")
        }

        HorizontalDivider()

        // 3. D안: 불규칙 수면 패턴 시뮬레이션
        Text(
            "3. D안 · 불규칙 패턴 환경·자세 중심 모드",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ItvGreen
        )
        Text(
            "실시간 적용: isIrregular=${ambient.isIrregularBedtimePattern} · 편차=${ambient.bedtimeSpreadMinutes?.let { "±${it}분" } ?: "수집중"} · 점수=${ambient.bedtimeScore} (${ambient.bedtimeScoreBreakdown})",
            style = MaterialTheme.typography.bodySmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            @Composable
            fun IrregularBtn(label: String, target: Boolean?) {
                val active = debugIrregular == target
                if (active) {
                    Button(
                        onClick = {
                            com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                .setDebugForceIrregular(context, target)
                            onRefreshSnapshot()
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) { Text(label, maxLines = 1) }
                } else {
                    OutlinedButton(
                        onClick = {
                            com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
                                .setDebugForceIrregular(context, target)
                            onRefreshSnapshot()
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) { Text(label, maxLines = 1) }
                }
            }
            IrregularBtn("실제 기록", null)
            IrregularBtn("불규칙 강제", true)
            IrregularBtn("규칙 강제", false)
        }

        HorizontalDivider()

        // 4. A안 사후 악용 검증 점수 시뮬레이션 비교
        Text(
            "4. A안 사후 악용 검증 점수 비교 (평소 23:30 → 02:00 취침 시뮬)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = ItvGreen
        )
        val honoredSleepScore = honoredSim.axes.firstOrNull { it.id == "sleep" }
        val abusedSleepScore = abusedSim.axes.firstOrNull { it.id == "sleep" }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "✅ 약속 이행 (02:00~09:00 · 7.0h): 수면축 ${honoredSleepScore?.score ?: 0}점 (${honoredSleepScore?.summary ?: ""})",
                    style = MaterialTheme.typography.bodySmall,
                    color = ItvGreen,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "⚠️ 약속 악용 (02:00~06:30 · 4.5h): 수면축 ${abusedSleepScore?.score ?: 0}점 (${abusedSleepScore?.summary ?: ""})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
                abusedSim.cautions.firstOrNull { it.contains("미뤘지만") }?.let {
                    Text("→ $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun InterventionHistoryPage() {
    val context = LocalContext.current
    var refreshTick by remember { mutableLongStateOf(0L) }
    var showJournalDelete by remember { mutableStateOf(false) }

    val missionCounts = remember(refreshTick) { MissionStats.counts(context) }
    val userReward = remember(refreshTick) { com.example.itv.infrastructure.reward.UserRewardStore.getReward(context) }
    val journalRows = remember(refreshTick) { InterventionJournal.rows(context) }

    if (showJournalDelete) {
        AlertDialog(
            onDismissRequest = { showJournalDelete = false },
            title = { Text("개입 결과 기록을 삭제할까요?") },
            text = { Text("최근 개입 이벤트만 삭제합니다. 미션 누적 통계·사용량 통계·진행 중인 미션은 유지됩니다.") },
            confirmButton = {
                TextButton(onClick = {
                    InterventionJournal.clear(context)
                    showJournalDelete = false
                    refreshTick = android.os.SystemClock.elapsedRealtime()
                }) { Text("삭제", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showJournalDelete = false }) { Text("취소") }
            }
        )
    }

    TestSection("캐릭터 상호작용 미리보기") {
        Text(
            "강아지 캐릭터의 다양한 표정(환영, 피곤, 응원, 휴식 제안, 축하 등)과 대화 상호작용 오버레이 동작을 직접 테스트하고 확인합니다.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(
            onClick = {
                context.startActivity(Intent(context, CompanionPreviewActivity::class.java))
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("캐릭터 상호작용 미리보기 열기", fontWeight = FontWeight.Bold)
        }
    }

    TestSection("캐릭터 성장 및 보상 시스템 (레벨·EXP·포인트)") {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("현재 캐릭터 레벨: Lv.${userReward.currentLevel}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ItvGreen)
            Surface(shape = RoundedCornerShape(6.dp), color = ItvMint) {
                Text(
                    "${userReward.currentPoints} P 보유",
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text("• 경험치: ${userReward.currentLevelExp} / ${userReward.nextLevelExpRequired} EXP (${(userReward.progressPercent * 100).toInt()}%) · 누적 ${userReward.totalExp} EXP")
        Text("• 누적 미션 성공: ${userReward.totalCompletedMissions}회")
        LinearProgressIndicator(
            progress = { userReward.progressPercent },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = ItvGreen,
            trackColor = ItvMint
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val res = com.example.itv.infrastructure.reward.UserRewardStore.grantMissionReward(context, isStrong = false)
                    com.example.itv.presentation.components.ItvToast.success(context, "+${res.expGained} EXP, +${res.pointsGained} P를 챙겼어요 (Lv.${res.newLevel})")
                    refreshTick = android.os.SystemClock.elapsedRealtime()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("+30 EXP (일반)", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(
                onClick = {
                    val res = com.example.itv.infrastructure.reward.UserRewardStore.grantMissionReward(context, isStrong = true)
                    com.example.itv.presentation.components.ItvToast.success(context, "+${res.expGained} EXP, +${res.pointsGained} P를 챙겼어요 (Lv.${res.newLevel})")
                    refreshTick = android.os.SystemClock.elapsedRealtime()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("+50 EXP (강함)", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(
                onClick = {
                    com.example.itv.infrastructure.reward.UserRewardStore.reset(context)
                    refreshTick = android.os.SystemClock.elapsedRealtime()
                }
            ) {
                Text("초기화", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    TestSection("휴식 미션 성공률 · 누적 통계") {
        val rate = if (missionCounts.assigned == 0L) "—" else
            String.format(java.util.Locale.KOREA, "%.1f%%", missionCounts.success * 100.0 / missionCounts.assigned)
        Text("성공률: $rate", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ItvGreen)
        Text("• 미션 부여: ${missionCounts.assigned}회")
        Text("• 미션 성공: ${missionCounts.success}회")
        Text("• 미션 실패: ${missionCounts.failed}회 · 관측 중단: ${missionCounts.interrupted}회")
        val pending = (missionCounts.assigned - missionCounts.success - missionCounts.failed - missionCounts.interrupted).coerceAtLeast(0L)
        Text("• 진행 중/미확정: ${pending}회")
        Text(
            "※ 성공률 = 성공 ÷ 전체 부여 × 100. 진행 중·관측 중단도 부여 횟수에 포함됩니다.\n" +
            "• 테스트 모드: 10초 내 화면 끄기 시작, 15초 꺼짐 시 완료\n" +
            "• Jev 개입 모드: 10초 내 화면 끄기 시작, 30초 꺼짐 시 완료",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    TestSection("개입 결과 로그 (최근 200건)") {
        Text("표시 성공·선택·무응답·휴식 미션을 시간순으로 확인합니다. 같은 제안 ID로 연결됩니다.", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { refreshTick = android.os.SystemClock.elapsedRealtime() },
                modifier = Modifier.weight(1f)
            ) {
                Text("기록 새로고침")
            }
            TextButton(
                onClick = { showJournalDelete = true },
                modifier = Modifier.weight(1f)
            ) {
                Text("개입 기록 삭제", color = MaterialTheme.colorScheme.error)
            }
        }
        if (journalRows.isEmpty()) {
            Text("아직 개입 기록이 없습니다.")
        } else {
            journalRows.forEachIndexed { index, rowText ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ItvLine),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "결과 #${journalRows.size - index}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            color = ItvGreen
                        )
                        Text(rowText, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun LongformObservationPage() {
    val context = LocalContext.current
    val snapshot by com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.snapshot.collectAsState()
    val history by com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.history.collectAsState()
    val igSnapshot by com.example.itv.infrastructure.observation.instagram.InstagramTracker.snapshot.collectAsState()
    val igHistory by com.example.itv.infrastructure.observation.instagram.InstagramTracker.history.collectAsState()
    val genHistory by com.example.itv.infrastructure.observation.GeneralAppTracker.history.collectAsState()
    var refreshTick by remember { mutableLongStateOf(0L) }
    val lastSession = com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.lastWatchedSession
    val lastIgSession = com.example.itv.infrastructure.observation.instagram.InstagramTracker.lastSessionEvent
    val lastGenSession = com.example.itv.infrastructure.observation.GeneralAppTracker.lastExternalAppSession
    var hasHudPermissions by remember {
        mutableStateOf(com.example.itv.presentation.coaching.LongformDiagnosticHud.hasRequiredPermissions(context))
    }
    var hudShowing by remember {
        mutableStateOf(com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing && hasHudPermissions)
    }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            refreshTick = android.os.SystemClock.elapsedRealtime()
            com.example.itv.presentation.coaching.LongformDiagnosticHud.hideIfPermissionsRevoked(context)
            hasHudPermissions = com.example.itv.presentation.coaching.LongformDiagnosticHud.hasRequiredPermissions(context)
            hudShowing = com.example.itv.presentation.coaching.LongformDiagnosticHud.isShowing
        }
    }

    TestSection("통합 실시간 플로팅 HUD (유튜브 · 인스타 · 모든 앱 활동 & 개입 판정)") {
        Text(
            "기본적으로 화면을 가리지 않도록 우리 앱(ITV) 아이콘 모양의 작은 플로팅 버튼(개입 가능/대기/불가 상태 색상 테두리 표시)으로 떠 있으며, 터치하면 상세 분석 HUD(유튜브·인스타·모든 앱의 4계층 카테고리 확정 근거, 게임/영상/음성 오디오 파이프라인, 앱 내 화면, 개입 판정)로 자유롭게 크게/작게 전환할 수 있습니다.",
            style = MaterialTheme.typography.bodySmall
        )

        Button(
            onClick = {
                if (!hasHudPermissions) return@Button
                if (hudShowing) {
                    com.example.itv.presentation.coaching.LongformDiagnosticHud.hide()
                    hudShowing = false
                } else {
                    val success = com.example.itv.presentation.coaching.LongformDiagnosticHud.show(context)
                    if (success) {
                        hudShowing = true
                        com.example.itv.presentation.components.ItvToast.success(context, "실시간 플로팅 HUD를 켰어요. 다른 앱을 실행해 보세요")
                    } else {
                        hasHudPermissions = com.example.itv.presentation.coaching.LongformDiagnosticHud.hasRequiredPermissions(context)
                    }
                }
            },
            enabled = hasHudPermissions,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (hudShowing) MaterialTheme.colorScheme.error else ItvGreen,
                disabledContainerColor = androidx.compose.ui.graphics.Color(0xFF4B5563),
                disabledContentColor = androidx.compose.ui.graphics.Color(0xFF9CA3AF)
            )
        ) {
            Text(
                when {
                    !hasHudPermissions -> "플로팅 HUD 사용 불가 (권한 필요)"
                    hudShowing -> "실시간 플로팅 HUD 끄기"
                    else -> "통합 실시간 플로팅 HUD 켜기"
                },
                fontWeight = FontWeight.Bold
            )
        }

        if (!hasHudPermissions) {
            Text(
                text = com.example.itv.presentation.coaching.LongformDiagnosticHud.missingPermissionSummary(context),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    com.example.itv.presentation.sleep.NightGentleAlertController.showGentleBanner(context, isTestMode = true)
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color(0xFF4F46E5))
            ) {
                Text("🌙 비침해 배너(30초)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    if (!hasHudPermissions) return@Button
                    val hud = com.example.itv.presentation.coaching.LongformDiagnosticHud
                    if (!hud.isShowing) {
                        hud.show(context)
                        hudShowing = hud.isShowing
                    }
                    if (hud.isShowing) {
                        hud.setSleepingState(!hud.isSleeping)
                    }
                },
                enabled = hasHudPermissions,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color(0xFF7C3AED),
                    disabledContainerColor = androidx.compose.ui.graphics.Color(0xFF4B5563),
                    disabledContentColor = androidx.compose.ui.graphics.Color(0xFF9CA3AF)
                )
            ) {
                Text("💤 HUD 수면 토글", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Jev 확률 vs 앱 기준 확률 차이 5단계 HUD 표정 미리보기
        var previewMood by remember { mutableStateOf<com.example.itv.presentation.components.PuppyMood?>(null) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "🐾 HUD 5단계 표정 미리보기 (실제 실행 중에는 Jev 확률과 기준 확률 차이에 따라 자동 변경)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val moodItems = listOf<Pair<String, com.example.itv.presentation.components.PuppyMood?>>(
                "자동" to null,
                "해맑" to com.example.itv.presentation.components.PuppyMood.BRIGHT,
                "웃음" to com.example.itv.presentation.components.PuppyMood.SMILE,
                "슬픔" to com.example.itv.presentation.components.PuppyMood.SAD,
                "화남" to com.example.itv.presentation.components.PuppyMood.ANGRY,
                "아픔" to com.example.itv.presentation.components.PuppyMood.SICK
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                moodItems.forEach { (label, mood) ->
                    val selected = previewMood == mood
                    OutlinedButton(
                        onClick = {
                            if (!hasHudPermissions) return@OutlinedButton
                            val hud = com.example.itv.presentation.coaching.LongformDiagnosticHud
                            if (!hud.isShowing) {
                                hud.show(context)
                                hudShowing = hud.isShowing
                            }
                            if (hud.isShowing) {
                                if (mood != null && hud.isSleeping) {
                                    hud.setSleepingState(false)
                                }
                                previewMood = mood
                                hud.setPreviewMoodOverride(context, mood)
                            }
                        },
                        enabled = hasHudPermissions,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent
                        )
                    ) {
                        Text(
                            label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("💡 유튜브·인스타그램·타 앱과 함께 감지 결과를 보는 3가지 방법", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                Text("1. [플로팅 HUD]: 위 버튼을 켜면 화면 위에 미니 창이 떠서 모든 앱 사용 중 실시간 갱신됩니다.", style = MaterialTheme.typography.bodySmall)
                Text("2. [삼성 팝업 화면]: 최근 실행 앱 목록에서 ITV 앱 아이콘을 길게 누른 뒤 '팝업 화면으로 열기'를 선택하면 창 크기를 조절하여 띄워둘 수 있습니다.", style = MaterialTheme.typography.bodySmall)
                Text("3. [화면 분할]: 최근 실행 앱 목록에서 '분할 화면으로 열기'를 선택하여 위에는 대상 앱, 아래는 ITV를 띄웁니다.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    TestSection("최근 앱 복귀 시청/활동 기록 (유튜브 · 인스타그램 · 일반 앱)") {
        Text(
            "유튜브, 인스타그램 또는 다른 앱을 사용하다가 최근 실행 앱(작업전환) 키를 눌러 ITV 앱으로 복귀했을 때, 직전까지 보던 화면과 개입 가능 여부가 자동으로 기록됩니다.",
            style = MaterialTheme.typography.bodySmall
        )
        if (lastSession != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, ItvGreen),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = RoundedCornerShape(6.dp), color = ItvMint) {
                            Text(
                                "YouTube 직전 시청 기록",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ItvGreen
                            )
                        }
                        Text(
                            "복귀: ${lastSession.formattedTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        lastSession.previousTitle ?: "제목 감지되지 않음",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val watchedSec = lastSession.watchedDurationMs / 1000L
                    val watchedStr = if (watchedSec >= 60) "${watchedSec / 60}분 ${watchedSec % 60}초" else "${watchedSec}초"
                    CompactCheckRow(label = "시청 모드", value = lastSession.fromMode.label)
                    CompactCheckRow(label = "시청 지속 시간", value = watchedStr)
                    CompactCheckRow(label = "전환 감지 내용", value = lastSession.description)
                }
            }
        }
        if (lastIgSession != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)) {
                            Text(
                                "Instagram 직전 화면 기록",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            "복귀: ${lastIgSession.formattedTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        lastIgSession.fromMode.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val reelsSec = lastIgSession.reelsWatchDurationMs / 1000L
                    val reelsStr = if (reelsSec >= 60) "${reelsSec / 60}분 ${reelsSec % 60}초" else "${reelsSec}초"
                    CompactCheckRow(label = "누적 릴스 시청", value = "$reelsStr (스와이프 ${lastIgSession.reelsSwipeCount}회)")
                    CompactCheckRow(label = "전환 감지 내용", value = lastIgSession.description)
                }
            }
        }
        if (lastGenSession != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f)) {
                            Text(
                                "기타 앱 직전 활동 기록",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            "기록: ${lastGenSession.formattedTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "${lastGenSession.category.badge} · ${lastGenSession.appName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    CompactCheckRow(label = "확정/추론된 활동", value = lastGenSession.inferredActivity)
                    CompactCheckRow(label = "감지된 앱 내 화면", value = lastGenSession.inferredScreen)
                    if (lastGenSession.classificationBasis.isNotBlank()) {
                        CompactCheckRow(label = "판별 근거", value = lastGenSession.classificationBasis)
                    }
                    CompactCheckRow(
                        label = "개입 환경 판정",
                        value = "${lastGenSession.eligibility.badge} (${lastGenSession.eligibilityReason})",
                        highlight = lastGenSession.eligibility == com.example.itv.infrastructure.observation.InterventionEligibility.ELIGIBLE
                    )
                }
            }
        }
        if (lastSession == null && lastIgSession == null && lastGenSession == null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Text(
                    "아직 앱 사용 복귀 기록이 없습니다.\n유튜브·인스타·다른 앱을 사용하다가 최근 실행 앱 키를 눌러 ITV로 돌아오면 여기에 즉시 기록됩니다.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (genHistory.isNotEmpty()) {
        TestSection("기타 앱 활동 추론 & 개입 가능 환경 로그 (최근 20건)") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        com.example.itv.infrastructure.observation.GeneralAppTracker.clearHistory()
                        refreshTick = android.os.SystemClock.elapsedRealtime()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("기타 앱 기록 비우기", color = MaterialTheme.colorScheme.error)
                }
            }
            genHistory.take(20).forEach { event ->
                val isEligible = event.eligibility == com.example.itv.infrastructure.observation.InterventionEligibility.ELIGIBLE
                val tagColor = if (isEligible) ItvGreen else MaterialTheme.colorScheme.error
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ItvLine),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(4.dp), color = tagColor.copy(alpha = 0.15f)) {
                                Text(
                                    "${event.category.badge} · ${event.eligibility.badge}",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tagColor
                                )
                            }
                            Text(event.formattedTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${event.appName}: ${event.inferredActivity}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("• 판정 사유: ${event.eligibilityReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    TestSection("실시간 인스타그램 관측 상태 (홈/피드 · 릴스 · 스토리 · DM · 댓글)") {
        CompactCheckGroup("현재 인스타그램 화면 상태") {
            CompactCheckRow(
                label = "현재 인스타 화면 모드",
                value = igSnapshot.mode.label,
                highlight = igSnapshot.isInInstagram
            )
            CompactCheckRow(
                label = "릴스(Reels) 활성 여부",
                value = if (igSnapshot.isReelsActive) "🎬 릴스 재생 중 (스와이프 ${igSnapshot.reelsSwipeCount}회)" else "비활성",
                highlight = igSnapshot.isReelsActive
            )
            CompactCheckRow(
                label = "DM / 작성 보호 상태",
                value = if (igSnapshot.isDmProtected) "🛡 DM 또는 키보드 활성 (개입 자동 차단)" else "보호 조건 없음",
                highlight = igSnapshot.isDmProtected
            )
            val reelsSec = igSnapshot.reelsWatchDurationMs / 1000L
            val reelsStr = if (reelsSec >= 60) "${reelsSec / 60}분 ${reelsSec % 60}초" else "${reelsSec}초"
            CompactCheckRow(
                label = "누적 릴스 시청 시간",
                value = "$reelsStr (스와이프 전환 ${igSnapshot.reelsSwipeCount}회)"
            )
            val modeSec = igSnapshot.currentModeDurationMs / 1000L
            val modeStr = if (modeSec >= 60) "${modeSec / 60}분 ${modeSec % 60}초" else "${modeSec}초"
            CompactCheckRow(
                label = "현재 화면 체류 시간",
                value = if (igSnapshot.isInInstagram) modeStr else "0초 (외부 화면)"
            )
            CompactCheckRow(
                label = "절전 스캔 모드",
                value = if (igSnapshot.isPowerSaveScanMode) "🔋 절전 스캔 동작 중 (1.5초 주기)" else "일반 반응형 스캔 (0.1초)"
            )
            CompactCheckRow(
                label = "상세 상태",
                value = igSnapshot.detail
            )
        }
    }

    TestSection("실시간 유튜브 관측 상태") {
        CompactCheckGroup("현재 화면 상태 및 영상 정보") {
            val isWatching = snapshot.mode == com.example.itv.infrastructure.observation.youtube.YoutubeWatchMode.LANDSCAPE_FULLSCREEN ||
                snapshot.mode == com.example.itv.infrastructure.observation.youtube.YoutubeWatchMode.PORTRAIT_WATCH
            CompactCheckRow(
                label = "현재 화면 모드",
                value = snapshot.mode.label,
                highlight = isWatching
            )
            CompactCheckRow(
                label = "인식된 영상 제목",
                value = snapshot.currentTitle?.take(35)?.let { if (it.length >= 35) "$it…" else it } ?: "제목 미감지 (대기 중)"
            )
            CompactCheckRow(
                label = "실제 재생 상태",
                value = when {
                    snapshot.isEndscreenDetected -> "🏁 영상 종료 (엔드스크린)"
                    isWatching && snapshot.isPlaying -> "▶ 재생 중 (시청 시간 카운트 중)"
                    isWatching && !snapshot.isPlaying -> "⏸ 일시정지됨 (시청 시간 멈춤)"
                    else -> "⏹ 시청 중 아님 (타이머 정지)"
                },
                highlight = isWatching && snapshot.isPlaying
            )
            val watchSec = snapshot.currentVideoWatchDurationMs / 1000L
            val watchStr = if (watchSec >= 60) "${watchSec / 60}분 ${watchSec % 60}초" else "${watchSec}초"
            CompactCheckRow(
                label = "실제 재생 시청 시간",
                value = if (isWatching || watchSec > 0L) "$watchStr (일시정지·타앱 제외)" else "0초"
            )
            CompactCheckRow(
                label = "유튜브 재생바 위치",
                value = snapshot.playbackPositionText ?: "재생바 숨김 (화면 터치 시 표시)"
            )
            CompactCheckRow(
                label = "화면 방향",
                value = if (snapshot.isLandscape) "가로 모드 (Landscape)" else "세로 모드 (Portrait)"
            )
            CompactCheckRow(
                label = "상세 상태",
                value = snapshot.detail
            )
        }
    }

    TestSection("인스타그램 화면 전환 이벤트 로그 (최근 100건)") {
        Text(
            "인스타 홈/피드, 릴스, 댓글, 스토리, DM, 탐색, 프로필 전환 및 우리 앱↔인스타 복귀 시나리오가 시간순으로 기록됩니다.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { refreshTick = android.os.SystemClock.elapsedRealtime() },
                modifier = Modifier.weight(1f)
            ) {
                Text("기록 새로고침")
            }
            TextButton(
                onClick = {
                    com.example.itv.infrastructure.observation.instagram.InstagramTracker.clearHistory()
                    refreshTick = android.os.SystemClock.elapsedRealtime()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("인스타 기록 비우기", color = MaterialTheme.colorScheme.error)
            }
        }
        if (igHistory.isEmpty()) {
            Text("아직 기록된 인스타그램 전환 이벤트가 없습니다.\n인스타그램을 실행하고 피드·릴스·스토리·DM 등을 이동해보세요.", style = MaterialTheme.typography.bodySmall)
        } else {
            igHistory.forEach { event ->
                val tagColor = when (event.eventType) {
                    "IG_REELS", "IG_REELS_SWIPE" -> MaterialTheme.colorScheme.error
                    "IG_DM" -> ItvGreen
                    "IG_STORY" -> MaterialTheme.colorScheme.primary
                    "IG_COMMENTS" -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val tagLabel = when (event.eventType) {
                    "IG_REELS" -> "인스타 릴스 진입"
                    "IG_REELS_SWIPE" -> "릴스 스와이프 전환"
                    "IG_COMMENTS" -> "인스타 댓글 열람"
                    "IG_STORY" -> "인스타 스토리 시청"
                    "IG_DM" -> "인스타 DM (보호)"
                    "IG_HOME_FEED" -> "인스타 홈/피드"
                    "IG_EXPLORE" -> "인스타 검색/탐색"
                    "IG_PROFILE" -> "인스타 프로필"
                    "IG_TO_ITV" -> "인스타 → 우리 앱 복귀"
                    "ITV_TO_IG" -> "우리 앱 → 인스타 복귀"
                    "IG_EXITED_TO_HOME" -> "홈 화면 복귀 (이탈)"
                    "ENTERED_IG" -> "홈 → 인스타 진입"
                    else -> event.eventType
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ItvLine),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(4.dp), color = tagColor.copy(alpha = 0.15f)) {
                                Text(
                                    tagLabel,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tagColor
                                )
                            }
                            Text(event.formattedTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(event.description, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    TestSection("유튜브 롱폼 전환 & 시청 이벤트 로그 (최근 100건)") {
        Text(
            "우리 앱↔유튜브 복귀, 휴대폰 홈 화면 복귀, 세로 시청, 가로 시청, 유튜브 홈 이동, 영상 종료(한 영상 끝), 다음 영상 전환 시나리오가 상태 변화 시점마다 1회씩 기록됩니다.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { refreshTick = android.os.SystemClock.elapsedRealtime() },
                modifier = Modifier.weight(1f)
            ) {
                Text("기록 새로고침")
            }
            TextButton(
                onClick = {
                    com.example.itv.infrastructure.observation.youtube.YoutubeLongformTracker.clearHistory()
                    refreshTick = android.os.SystemClock.elapsedRealtime()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("유튜브 기록 비우기", color = MaterialTheme.colorScheme.error)
            }
        }
        if (history.isEmpty()) {
            Text("아직 기록된 롱폼 전환 이벤트가 없습니다.\n유튜브를 실행하고 영상을 보거나 화면을 전환해보세요.", style = MaterialTheme.typography.bodySmall)
        } else {
            history.forEachIndexed { _, event ->
                val tagColor = when (event.eventType) {
                    "TITLE_CHANGED" -> ItvGreen
                    "VIDEO_ENDED", "ENDSCREEN" -> MaterialTheme.colorScheme.error
                    "YOUTUBE_TO_ITV", "SWITCHED_TO_ITV" -> ItvGreen
                    "ITV_TO_YOUTUBE", "ENTERED_YOUTUBE" -> MaterialTheme.colorScheme.primary
                    "PORTRAIT_WATCH", "LANDSCAPE_WATCH" -> ItvGreen
                    "MOVED_TO_YT_HOME", "EXITED_TO_FEED", "EXITED_TO_HOME" -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val tagLabel = when (event.eventType) {
                    "TITLE_CHANGED" -> "다음 영상 전환"
                    "VIDEO_ENDED", "ENDSCREEN" -> "유튜브 영상 종료"
                    "YOUTUBE_TO_ITV", "SWITCHED_TO_ITV" -> "유튜브 → 우리 앱 복귀"
                    "ITV_TO_YOUTUBE" -> "우리 앱 → 유튜브 복귀"
                    "EXITED_TO_HOME" -> "홈 화면 복귀 (이탈)"
                    "ENTERED_YOUTUBE" -> "홈 → 유튜브 진입"
                    "PORTRAIT_WATCH" -> "세로 영상 시청"
                    "LANDSCAPE_WATCH" -> "가로 전체화면 시청"
                    "MOVED_TO_YT_HOME", "EXITED_TO_FEED" -> "유튜브 홈 이동"
                    "SHORTS_WATCH" -> "쇼츠 시청 진입"
                    "SHORTS_COMMENTS" -> "숏폼 댓글 열람"
                    else -> event.eventType
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ItvLine),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(4.dp), color = tagColor.copy(alpha = 0.15f)) {
                                Text(
                                    tagLabel,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = tagColor
                                )
                            }
                            Text(event.formattedTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(event.description, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        if (event.watchedDurationMs > 0L) {
                            val sec = event.watchedDurationMs / 1000L
                            Text("• 누적 실제 시청: ${if (sec >= 60) "${sec / 60}분 ${sec % 60}초" else "${sec}초"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarRewardPreviewTestPage(
    simulatedStreak: Int,
    onChangeSimulatedStreak: (Int) -> Unit,
    simulatedSelectedInkStyle: StampInkStyle,
    realBestStreak: Int,
    realSelectedInkStyle: StampInkStyle,
    onOpenSimulatedInkDialog: (Int) -> Unit,
    onOpenRealInkDialog: () -> Unit,
    onPreviewMilestoneUnlock: (Int) -> Unit,
    onLaunchStampPreview: (StampRitualRequest) -> Unit,
    onLaunchStreakBreakPreview: (StreakBreakPromptState) -> Unit,
    onLaunchMorningStampWithStreakBreak: (StampRitualRequest, StreakBreakPromptState) -> Unit,
    onLaunchChestPreview: (ChestOpeningRequest) -> Unit,
    onLaunchWeeklyMailboxPreview: (
        List<WeeklyCoachLetter>,
        List<WalkPostcardEntry>,
        List<MailboxNotice>,
        PersonalMailboxSubTab,
        Int
    ) -> Unit,
    onLaunchFriendsPreview: (PreviewFriendsSession) -> Unit,
    simulatedLevel: Int,
    onChangeSimulatedLevel: (Int) -> Unit,
    onLaunchLevelUpPreview: (LevelUpCelebrationEvent) -> Unit,
    onOpenSimulatedLevelRewards: (Int) -> Unit,
    onOpenRealLevelRewards: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selectedStampCharacter = remember { DailyStampPrefs.getSelectedCharacter(context) }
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

    TestSection("🎉 레벨업 축하 팝업 · 레벨별 보상 미리보기") {
        val levelTransitions = remember {
            listOf(
                Triple(1, 2, "Lv.1→2 (일반 +50P)"),
                Triple(2, 3, "Lv.2→3 (🌱 새싹 +5%)"),
                Triple(4, 5, "Lv.4→5 (☀️ 햇살+개껌3)"),
                Triple(7, 8, "Lv.7→8 (🌙 별빛 +10%)"),
                Triple(9, 10, "Lv.9→10 (🎀 은빛 리본)"),
                Triple(14, 15, "Lv.14→15 (🌿 월계수+개껌4)"),
                Triple(19, 20, "Lv.19→20 (👑 왕관+개껌5)"),
                Triple(29, 30, "Lv.29→30 (✨ 오로라 마스터)")
            )
        }
        var selectedTransitionIdx by rememberSaveable { mutableIntStateOf(2) }
        val activeTransition = levelTransitions.getOrElse(selectedTransitionIdx) { levelTransitions.first() }
        val previewPerks = remember(simulatedLevel) { LevelRewardPolicy.buildPerks(simulatedLevel) }

        Text(
            text = "강한 개입처럼 캐릭터가 정면으로 달려오다 앞발을 들고 점프하는 순간 폭죽·위쪽 화살표·'레벨 업!' 문구가 함께 터지는 레벨업 축하 팝업과, 레벨별 칭호·프로필 테두리·개껌 보유 한도 보상 창을 그대로 미리볼 수 있어요. (실제 저장 데이터는 바뀌지 않아요)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 선택된 가상 레벨 프로필·칭호 실시간 미리보기 카드
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, ItvLine)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LevelProfileAvatar(
                    frame = previewPerks.equippedFrame,
                    size = 54.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ItvGreen
                        ) {
                            Text(
                                text = "Lv.$simulatedLevel",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        LevelTitleChip(
                            emoji = previewPerks.equippedTitleMilestone.titleEmoji,
                            title = previewPerks.equippedTitleMilestone.title,
                            frame = previewPerks.equippedFrame,
                            compact = true
                        )
                    }
                    Text(
                        text = "${previewPerks.equippedFrame.emoji} ${previewPerks.equippedFrame.title} · 🦴 개껌 한도 ${previewPerks.maxDogChews}개 · 포인트 +${previewPerks.pointBonusPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 레벨업 시나리오 선택 칩
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            levelTransitions.forEachIndexed { idx, (_, newLv, label) ->
                FilterChip(
                    selected = selectedTransitionIdx == idx,
                    onClick = {
                        selectedTransitionIdx = idx
                        onChangeSimulatedLevel(newLv)
                    },
                    label = { Text(label, fontSize = 11.sp, maxLines = 1) }
                )
            }
        }

        Button(
            onClick = {
                val (oldLv, newLv, _) = activeTransition
                onChangeSimulatedLevel(newLv)
                onLaunchLevelUpPreview(
                    LevelRewardPolicy.buildLevelUpEvent(
                        oldLevel = oldLv,
                        newLevel = newLv,
                        isTestPreview = true
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = ItvGreen)
        ) {
            Text(
                text = "🎉 레벨업 축하 팝업 보기 (Lv.${activeTransition.first} → Lv.${activeTransition.second})",
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onOpenSimulatedLevelRewards(simulatedLevel) },
                modifier = Modifier.weight(1f)
            ) {
                Text("🏆 보상 창 (Lv.$simulatedLevel)", maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenRealLevelRewards,
                modifier = Modifier.weight(1f)
            ) {
                Text("내 실제 보상 창", maxLines = 1)
            }
        }
    }

    TestSection("친구와 함께 스트릭 창 미리보기") {
        Text(
            text = "실제 홈 상단 '친구' 버튼과 완전히 동일한 화면(FriendTogetherDialog)을 그대로 엽니다. 앞으로 실제 친구 창을 수정하면 미리보기에도 똑같이 반영되며, 응원 보내기·요청 수락/거절·코드 입력·친구 해제까지 모두 눌러볼 수 있어요. (실제 서버 데이터는 바뀌지 않아요)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onLaunchFriendsPreview(
                            PreviewFriendsSession(
                                socialState = FriendTogetherPreviewFixtures.buildEmptySocialState(),
                                currentUser = FriendTogetherPreviewFixtures.sampleSocialUser(),
                                initialTab = 0
                            )
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ItvCardSurface,
                    border = BorderStroke(1.5.dp, ItvInkBorder),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FriendsHeaderIcon(
                            tint = ItvGreen,
                            hasAlert = false,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "기본 (친구 없음)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onLaunchFriendsPreview(
                            PreviewFriendsSession(
                                socialState = FriendTogetherPreviewFixtures.buildRichSampleState(),
                                currentUser = FriendTogetherPreviewFixtures.sampleSocialUser(),
                                initialTab = 0
                            )
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ItvCardSurface,
                    border = BorderStroke(1.5.dp, ItvInkBorder),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FriendsHeaderIcon(
                            tint = ItvGreen,
                            hasAlert = true,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "친구 4명 + 스탬프 프로필 예시",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ItvGreen
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    onLaunchFriendsPreview(
                        PreviewFriendsSession(
                            socialState = FriendTogetherPreviewFixtures.buildRichSampleState(),
                            currentUser = FriendTogetherPreviewFixtures.sampleSocialUser(),
                            initialTab = 0
                        )
                    )
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ItvGreen)
            ) {
                Text("친구 있을 때 예시", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    onLaunchFriendsPreview(
                        PreviewFriendsSession(
                            socialState = FriendTogetherPreviewFixtures.buildRichSampleState(),
                            currentUser = FriendTogetherPreviewFixtures.sampleSocialUser(),
                            initialTab = 2
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("요청 탭 (수락·취소)", maxLines = 1)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    onLaunchFriendsPreview(
                        PreviewFriendsSession(
                            socialState = FriendTogetherPreviewFixtures.buildRichSampleState(),
                            currentUser = FriendTogetherPreviewFixtures.sampleSocialUser(),
                            initialTab = 1
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("친구 추가 탭", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    onLaunchFriendsPreview(
                        PreviewFriendsSession(
                            socialState = FriendTogetherPreviewFixtures.buildRichSampleState(),
                            currentUser = FriendTogetherPreviewFixtures.sampleSocialUser(),
                            initialTab = 3
                        )
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("설정 탭 (공유)", maxLines = 1)
            }
        }
        OutlinedButton(
            onClick = {
                onLaunchFriendsPreview(
                    PreviewFriendsSession(
                        socialState = FriendTogetherPreviewFixtures.buildGuestState(),
                        currentUser = null,
                        initialTab = 0
                    )
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("게스트(비로그인)", maxLines = 1)
        }
        Button(
            onClick = {
                com.example.itv.presentation.coaching.CoachingMonitorService.triggerTestFriendKnock(
                    context = context,
                    senderName = "지은"
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("👋 친구 '똑똑' 사전 개입 팝업 미리보기", maxLines = 1)
        }
    }

    TestSection("주간 편지 · 산책 일지/엽서(우편함) 미리보기") {
        Text(
            text = "실제 홈 우편함과 완전히 동일한 화면(WeeklyMailboxDialog)을 열어 개인(코치 편지 / 산책 일지·엽서)·공지 탭, 5개 산책 코스 테마 일러스트와 위로 편지, 실링 개봉·펼치기 연출까지 그대로 확인할 수 있습니다. (실제 저장 데이터는 바뀌지 않아요)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onLaunchWeeklyMailboxPreview(
                            emptyList(),
                            emptyList(),
                            emptyList(),
                            PersonalMailboxSubTab.COACH_LETTER,
                            0
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                WoodenMailboxArt(hasUnread = false, modifier = Modifier.size(76.dp))
                Text("기본 (빈 우편함)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        scope.launch {
                            val letters = WeeklyMailboxStore.buildPreviewMailboxForTestTab(
                                context = context,
                                preferRealData = false
                            )
                            val postcards = WalkPostcardStore.buildPreviewPostcardsForTestTab(
                                context = context,
                                preferRealData = false
                            )
                            val notices = WeeklyMailboxStore.buildSampleNoticesForTestTab()
                            onLaunchWeeklyMailboxPreview(
                                letters,
                                postcards,
                                notices,
                                PersonalMailboxSubTab.WALK_POSTCARD,
                                100
                            )
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                WoodenMailboxArt(hasUnread = true, modifier = Modifier.size(76.dp))
                Text("새 우편 · 엽서 (열기)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFFC8433A))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        val letters = WeeklyMailboxStore.buildPreviewMailboxForTestTab(
                            context = context,
                            preferRealData = false
                        )
                        val postcards = WalkPostcardStore.buildPreviewPostcardsForTestTab(
                            context = context,
                            preferRealData = false
                        )
                        val notices = WeeklyMailboxStore.buildSampleNoticesForTestTab()
                        onLaunchWeeklyMailboxPreview(
                            letters,
                            postcards,
                            notices,
                            PersonalMailboxSubTab.WALK_POSTCARD,
                            100
                        )
                    }
                },
                modifier = Modifier.weight(1.1f),
                colors = ButtonDefaults.buttonColors(containerColor = ItvGreen)
            ) {
                Text("🐾 산책 일지·엽서 보기", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val letters = WeeklyMailboxStore.buildPreviewMailboxForTestTab(
                            context = context,
                            preferRealData = false
                        )
                        val postcards = WalkPostcardStore.buildPreviewPostcardsForTestTab(
                            context = context,
                            preferRealData = false
                        )
                        val notices = WeeklyMailboxStore.buildSampleNoticesForTestTab()
                        onLaunchWeeklyMailboxPreview(
                            letters,
                            postcards,
                            notices,
                            PersonalMailboxSubTab.COACH_LETTER,
                            100
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("✉️ 코치 편지 보기", maxLines = 1)
            }
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    val letters = WeeklyMailboxStore.buildPreviewMailboxForTestTab(
                        context = context,
                        preferRealData = true
                    )
                    WalkPostcardStore.loadIfNeeded(context)
                    val realPostcards = WalkPostcardStore.postcards.value
                    val realWalkCount = WalkPostcardStore.totalWalkCount.value
                    val notices = WeeklyMailboxStore.buildSampleNoticesForTestTab()
                    onLaunchWeeklyMailboxPreview(
                        letters,
                        realPostcards,
                        notices,
                        PersonalMailboxSubTab.WALK_POSTCARD,
                        realWalkCount
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("내 실제 기록 우편함 열기", maxLines = 1)
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    val sample = WeeklyMailboxStore.buildPreviewLetterForTestTab(
                        context = context,
                        preferRealData = false
                    )
                    val posted = WeeklyMailboxNotificationCoordinator.sendTestNotification(context, sample)
                    ItvToast.show(
                        context = context,
                        message = if (posted) {
                            "주간 편지 테스트 알림을 보냈어요. 알림을 눌러 우편함 이동을 확인해 보세요."
                        } else {
                            "알림 권한 또는 '주간 코치 편지' 채널이 꺼져 있어 발송하지 못했어요."
                        },
                        tone = if (posted) ItvToastTone.SUCCESS else ItvToastTone.WARNING
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📬 주간 편지 알림 테스트 (탭하면 홈 우편함으로 이동)", maxLines = 1)
        }
    }

    TestSection("🎨 도장 테두리 · 스트릭 해금/적용 미리보기") {
        val unlockedCount = remember(simulatedStreak) {
            StampInkStylePolicy.unlockedStyles(simulatedStreak).size
        }
        val activeBorderColor = stampBorderAccentColor(simulatedSelectedInkStyle)

        Text(
            text = "실제 캘린더 상단 '테두리' 버튼과 완전히 동일한 화면(StampInkStyleDialog)을 엽니다. 기존 스탬프 색은 유지하고 스트릭(3/7/14/30일)으로만 해금되는 벚꽃·별빛·무궁화·황금 왕관 테두리를 테스트할 수 있어요. (시뮬레이션은 실제 데이터를 바꾸지 않아요)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Current simulated preview status strip
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ItvCardSurface,
            border = BorderStroke(1.2.dp, activeBorderColor.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DailyHealthStampBadge(
                    tier = DailyHealthTier.GOLD,
                    size = 44.dp,
                    character = selectedStampCharacter,
                    preloadedOutlineBitmap = sharedOutlineBitmap,
                    inkStyleOverride = simulatedSelectedInkStyle
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "시뮬레이션 적용: ${simulatedSelectedInkStyle.emoji} ${simulatedSelectedInkStyle.title}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = activeBorderColor
                    )
                    Text(
                        text = "가상 스트릭 ${simulatedStreak}일 · 해금 ${unlockedCount}/${StampInkStyle.entries.size}개 (실제 적용: ${realSelectedInkStyle.emoji} ${realSelectedInkStyle.title})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Streak day simulator chips
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "가상 스트릭 일수 선택 (해금 조건 테스트)",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0, 3, 7, 14, 30).forEach { days ->
                    val selected = simulatedStreak == days
                    FilterChip(
                        selected = selected,
                        onClick = { onChangeSimulatedStreak(days) },
                        label = {
                            Text(
                                text = if (days == 0) "0일 (기본)" else "${days}일",
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onOpenSimulatedInkDialog(simulatedStreak) },
                modifier = Modifier.weight(1.15f),
                colors = ButtonDefaults.buttonColors(containerColor = ItvGreen)
            ) {
                Text("🎨 해금·적용 UI (${simulatedStreak}일)", maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenRealInkDialog,
                modifier = Modifier.weight(1f)
            ) {
                Text("내 실제 설정 (${realBestStreak}일)", maxLines = 1)
            }
        }

        // Milestone celebration preview row
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "🎉 마일스톤 달성 시 테두리 해금 축하 팝업 미리보기",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    3 to "🌸 3일",
                    7 to "🌙 7일",
                    14 to "🌺 14일",
                    30 to "👑 30일"
                ).forEach { (days, label) ->
                    OutlinedButton(
                        onClick = { onPreviewMilestoneUnlock(days) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text(label, fontSize = 11.5.sp, maxLines = 1)
                    }
                }
            }
        }
    }

    TestSection("🛡️ 아침 스탬프 · 스트릭 불꽃 / 보호권 연출 미리보기") {
        var previewBreakTier by rememberSaveable { mutableStateOf(DailyHealthTier.BRONZE.name) }
        val selectedBreakTier = remember(previewBreakTier) {
            runCatching { DailyHealthTier.valueOf(previewBreakTier) }.getOrDefault(DailyHealthTier.BRONZE)
        }
        val effectivePriorStreak = simulatedStreak.coerceAtLeast(1)

        Text(
            text = "아침 도장 상단의 스트릭 불꽃 연출을 테스트합니다. 연속 성공 시 불꽃이 활활 타오르며 일수가 올라가고, 부정 등급(슬픔/화남/아픔)으로 스트릭이 끊길 때는 불꽃이 꺼지기 직전 보호권/150P 팝업이 뜹니다. 보호 시 방패 막기 + 재점화 모션이, 미보호 시 불꽃이 꺼지는 모션이 재생됩니다. (실제 데이터 미변경)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "가상 기존 연속 스트릭 & 부정 스탬프 등급 선택",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1, 3, 7, 14, 30).forEach { days ->
                    val selected = effectivePriorStreak == days
                    FilterChip(
                        selected = selected,
                        onClick = { onChangeSimulatedStreak(days) },
                        label = {
                            Text(
                                text = "🔥 ${days}일",
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    DailyHealthTier.BRONZE to "😢 슬픔",
                    DailyHealthTier.WARNING to "😠 화남",
                    DailyHealthTier.CRITICAL to "🤒 아픔"
                ).forEach { (tier, label) ->
                    val selected = selectedBreakTier == tier
                    FilterChip(
                        selected = selected,
                        onClick = { previewBreakTier = tier.name },
                        label = {
                            Text(
                                text = label,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }

        fun buildBreakPrompt(shields: Int, points: Long) = StreakBreakPromptState(
            date = LocalDate.now().minusDays(1),
            tier = selectedBreakTier,
            priorStreak = effectivePriorStreak,
            availableShields = shields,
            availablePoints = points,
            isTestPreview = true
        )

        fun buildBreakRitual(headline: String) = StampRitualRequest(
            date = LocalDate.now().minusDays(1),
            tier = selectedBreakTier,
            score = when (selectedBreakTier) {
                DailyHealthTier.BRONZE -> 68
                DailyHealthTier.WARNING -> 56
                else -> 42
            },
            headline = headline,
            isMorningAuto = true,
            isTestPreview = true,
            character = selectedStampCharacter,
            sourceCellBounds = null,
            inkStyleOverride = simulatedSelectedInkStyle,
            priorStreak = effectivePriorStreak
        )

        Button(
            onClick = {
                onLaunchStampPreview(
                    StampRitualRequest(
                        date = LocalDate.now().minusDays(1),
                        tier = DailyHealthTier.GOLD,
                        score = 92,
                        headline = "연속 스트릭 불꽃이 활활 타올라 ${effectivePriorStreak + 1}일째가 되었어요!",
                        isMorningAuto = true,
                        isTestPreview = true,
                        character = selectedStampCharacter,
                        sourceCellBounds = null,
                        inkStyleOverride = simulatedSelectedInkStyle,
                        priorStreak = effectivePriorStreak
                    )
                )
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = ItvGreen)
        ) {
            Text("🔥 도장 쾅! → 연속 불꽃 타오르기 (${effectivePriorStreak}일 → ${effectivePriorStreak + 1}일)", maxLines = 1, fontSize = 12.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val prompt = buildBreakPrompt(shields = 1, points = 240L)
                    onLaunchMorningStampWithStreakBreak(
                        buildBreakRitual(""),
                        prompt
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("🦴 도장 → 강아지 껌", maxLines = 1, fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = {
                    val prompt = buildBreakPrompt(shields = 0, points = 300L)
                    onLaunchMorningStampWithStreakBreak(
                        buildBreakRitual(""),
                        prompt
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("🪙 도장 → 150P 개껌", maxLines = 1, fontSize = 11.5.sp)
            }
        }

        OutlinedButton(
            onClick = {
                val prompt = buildBreakPrompt(shields = 0, points = 80L)
                onLaunchMorningStampWithStreakBreak(
                    buildBreakRitual(""),
                    prompt
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("💨 도장 쾅! → 개껌·포인트 부족 (80P, 불꽃 꺼짐)", maxLines = 1, fontSize = 12.sp)
        }

        Text(
            text = "확인 팝업만 바로 열어보기",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = { onLaunchStreakBreakPreview(buildBreakPrompt(shields = 1, points = 240L)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("🦴 강아지 껌", maxLines = 1, fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = { onLaunchStreakBreakPreview(buildBreakPrompt(shields = 0, points = 300L)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("🪙 150P", maxLines = 1, fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = { onLaunchStreakBreakPreview(buildBreakPrompt(shields = 0, points = 80L)) },
                modifier = Modifier.weight(1f)
            ) {
                Text("💔 부족", maxLines = 1, fontSize = 11.5.sp)
            }
        }
    }

    TestSection("홈 캘린더 도장·보물상자 연출 미리보기") {
        Text(
            text = "위에서 선택한 시뮬레이션 도장 테두리(${simulatedSelectedInkStyle.emoji} ${simulatedSelectedInkStyle.title})와 가상 스트릭(${simulatedStreak}일)이 아래 5단계 도장 '쾅!' 연출에 그대로 적용됩니다. 실제 기록이나 포인트·상자 수령 상태는 변경되지 않습니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        StampMotionTestBar(
            preloadedOutlineBitmap = sharedOutlineBitmap,
            inkStyleOverride = simulatedSelectedInkStyle,
            onTestTier = { testTier ->
                val (sampleScore, sampleHeadline) = when (testTier) {
                    DailyHealthTier.GOLD -> 90 to "취침 전 스마트폰 절제와 숏폼 탈출이 모두 완벽한 날이었어요!"
                    DailyHealthTier.SILVER -> 78 to "전반적으로 건강한 디지털 리듬을 잘 유지했어요."
                    DailyHealthTier.BRONZE -> 68 to "조금 아쉽지만 괜찮아요. 내일은 취침 전 조금만 일찍 내려놔요."
                    DailyHealthTier.WARNING -> 56 to "숏폼 연속 시청과 늦은 사용이 겹쳤어요. 잠시 쉬어갈 타이밍이에요!"
                    else -> 42 to "야간 과사용과 숏폼 몰입이 심했어요. 오늘 밤은 꼭 푹 쉬어주세요!"
                }
                val isPositive = testTier == DailyHealthTier.GOLD || testTier == DailyHealthTier.SILVER
                val sampleBreakPrompt = if (!isPositive && simulatedStreak > 0) {
                    StreakBreakPromptState(
                        date = LocalDate.now().minusDays(1),
                        tier = testTier,
                        priorStreak = simulatedStreak,
                        availableShields = 1,
                        availablePoints = 300L,
                        isTestPreview = true
                    )
                } else {
                    null
                }
                onLaunchStampPreview(
                    StampRitualRequest(
                        date = LocalDate.now(),
                        tier = testTier,
                        score = sampleScore,
                        headline = sampleHeadline,
                        isMorningAuto = false,
                        isTestPreview = true,
                        character = selectedStampCharacter,
                        sourceCellBounds = null,
                        inkStyleOverride = simulatedSelectedInkStyle,
                        priorStreak = simulatedStreak,
                        streakBreakPrompt = sampleBreakPrompt
                    )
                )
            }
        )
        ChestOpeningPreviewStrip(
            onPreviewChest = { tier ->
                onLaunchChestPreview(
                    ChestOpeningRequest(
                        tier = tier,
                        isPreview = true,
                        claimResult = null
                    )
                )
            }
        )
    }

    TestSection("🎨 앱 꾸미기 상점 · ITV Plus 구독 시뮬레이션") {
        val ctx = LocalContext.current
        LaunchedEffect(Unit) {
            com.example.itv.infrastructure.customization.AppCustomizationStore.initialize(ctx)
            com.example.itv.infrastructure.subscription.SubscriptionEntitlementStore.initialize(ctx)
            com.example.itv.infrastructure.reward.UserRewardStore.getReward(ctx)
        }
        val isPlusActive = com.example.itv.infrastructure.subscription.SubscriptionEntitlementStore.rememberIsPlusActive()
        val effectiveBubble = com.example.itv.infrastructure.customization.AppCustomizationStore.rememberEffectiveBubbleStyle()
        val effectiveCalendar = com.example.itv.infrastructure.customization.AppCustomizationStore.rememberEffectiveCalendarTheme()
        val effectiveSeason = com.example.itv.infrastructure.customization.AppCustomizationStore.rememberEffectiveSeasonMode()
        val customSnap by com.example.itv.infrastructure.customization.AppCustomizationStore.snapshot.collectAsState()
        val rewardSnap by com.example.itv.infrastructure.reward.UserRewardStore.rewardState.collectAsState()
        val currentPoints = rewardSnap?.currentPoints ?: 0L
        val trialStatus = remember(customSnap.seasonTrialSeason, customSnap.seasonTrialStartedAtMs) {
            com.example.itv.domain.customization.AppCustomizationPolicy.evaluateSeasonTrial(
                trialSeason = customSnap.seasonTrialSeason,
                startedAtMs = customSnap.seasonTrialStartedAtMs
            )
        }
        var showTestShopDialog by remember { mutableStateOf(false) }

        Text(
            text = "ITV Plus(A형 구분형) 구독 시뮬레이션과 첫 계절 7일 무료 체험 만료/초기화, 앱 꾸미기 상점(코칭 말풍선·캘린더 테마·4계절·개껌)을 바로 테스트할 수 있어요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ItvCardSurface,
            border = BorderStroke(1.2.dp, ItvLine)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPlusActive) "✦ ITV Plus 구독 활성 (시뮬레이션)" else "일반 무료 회원 상태",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPlusActive) ItvGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "4계절+자동 전환 즉시 해금 · Plus 전용 테마/말풍선 · 포인트 +20%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isPlusActive,
                        onCheckedChange = { checked ->
                            com.example.itv.infrastructure.subscription.SubscriptionEntitlementStore
                                .setDevPreviewPlusActive(ctx, checked)
                            com.example.itv.presentation.components.ItvToast.info(
                                ctx,
                                if (checked) "ITV Plus 시뮬레이션을 켰어요" else "일반 무료 회원 상태로 전환했어요 (미보유 Plus 아이템 자동 폴백)"
                            )
                        }
                    )
                }

                HorizontalDivider(color = ItvLine.copy(alpha = 0.5f))

                Text(
                    text = "보유 포인트: ${currentPoints} P · 말풍선: ${effectiveBubble.emoji} ${effectiveBubble.title}\n" +
                        "캘린더: ${effectiveCalendar.emoji} ${effectiveCalendar.title} · 계절: ${effectiveSeason.emoji} ${effectiveSeason.label}\n" +
                        if (trialStatus.isActive && trialStatus.trialSeason != null) {
                            "첫 계절 7일 체험: ${trialStatus.trialSeason.emoji} ${trialStatus.trialSeason.label} (남은 ${trialStatus.remainingDays}일)"
                        } else {
                            "첫 계절 7일 체험: 만료됨"
                        },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { showTestShopDialog = true },
                modifier = Modifier.weight(1f)
            ) {
                Text("🎨 꾸미기 상점 열기", maxLines = 1, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = {
                    val res = com.example.itv.infrastructure.reward.UserRewardStore.grantBonusReward(
                        context = ctx,
                        expGain = 0L,
                        pointGain = 1000L
                    )
                    com.example.itv.presentation.components.ItvToast.success(
                        ctx,
                        "+${res.pointsGained} P를 챙겼어요 (현재 ${res.currentPoints} P)"
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("🪙 +1,000 P 지급", maxLines = 1, fontSize = 12.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    com.example.itv.infrastructure.customization.AppCustomizationStore.resetSeasonTrialForTesting(ctx)
                    com.example.itv.presentation.components.ItvToast.success(ctx, "이번 달 계절 7일 무료 체험을 다시 시작했어요")
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("🎁 7일 체험 시작", maxLines = 1, fontSize = 11.5.sp)
            }
            OutlinedButton(
                onClick = {
                    com.example.itv.infrastructure.customization.AppCustomizationStore.expireSeasonTrialForTesting(ctx)
                    com.example.itv.presentation.components.ItvToast.info(ctx, "첫 계절 7일 체험을 만료했어요 (미보유 시 기본 배경 복귀)")
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("⌛ 7일 체험 만료", maxLines = 1, fontSize = 11.5.sp)
            }
        }

        if (showTestShopDialog) {
            com.example.itv.presentation.shop.AppCustomizationShopDialog(
                initialTab = 0,
                onDismiss = { showTestShopDialog = false }
            )
        }
    }
}




