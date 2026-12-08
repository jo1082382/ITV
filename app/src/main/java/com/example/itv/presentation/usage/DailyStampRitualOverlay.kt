package com.example.itv.presentation.usage

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.CalendarStreakPolicy
import com.example.itv.domain.reward.StampStreakGrantResult
import com.example.itv.domain.reward.StreakBreakPromptState
import com.example.itv.domain.reward.DailyStampCyclePolicy
import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.presentation.components.DogChewIcon
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.drawDogChew
import com.example.itv.presentation.components.drawDogChewStamp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class StampRitualRequest(
    val date: LocalDate,
    val tier: DailyHealthTier,
    val score: Int,
    val headline: String,
    val isMorningAuto: Boolean = false,
    val isTestPreview: Boolean = false,
    val isReplay: Boolean = false,
    val character: StampCharacterSpec = StampCharacterRegistry.default,
    val sourceCellBounds: Rect? = null,
    val inkStyleOverride: com.example.itv.domain.reward.StampInkStyle? = null,
    val priorStreak: Int = 0,
    val streakBreakPrompt: StreakBreakPromptState? = null,
    val isDateAlreadyProtected: Boolean = false
)

private data class DogChewForgiveCaption(
    val dialogue: String,
    val narration: String
)

private val DogChewForgiveCaptions: List<DogChewForgiveCaption> = listOf(
    DogChewForgiveCaption(
        dialogue = "이번 한 번만 눈 감아줄게요!",
        narration = "(강아지 껌에 마음이 사르르 풀린 듯하다)"
    ),
    DogChewForgiveCaption(
        dialogue = "음... 딱 이번 한 번만 봐주는 거예요!",
        narration = "(강아지 껌 냄새에 화가 스르르 녹아내렸다)"
    ),
    DogChewForgiveCaption(
        dialogue = "내일은 꼭 일찍 쉬기로 약속해요, 멍!",
        narration = "(개껌을 보자마자 꼬리가 슬쩍 흔들리고 있다)"
    ),
    DogChewForgiveCaption(
        dialogue = "어쩔 수 없네요... 이번만 눈 감아줄게요!",
        narration = "(맛있는 개껌 앞에서 엄격함을 잃은 듯하다)"
    ),
    DogChewForgiveCaption(
        dialogue = "치, 개껌 때문에 봐주는 거 아니에요...!",
        narration = "(말은 그렇게 해도 표정이 한결 부드러워졌다)"
    ),
    DogChewForgiveCaption(
        dialogue = "좋아요, 오늘 불꽃은 지켜드릴게요!",
        narration = "(강아지 껌을 소중히 챙기며 배시시 웃고 있다)"
    ),
    DogChewForgiveCaption(
        dialogue = "다음엔 진짜 안 봐줄 거예요... 아마도요!",
        narration = "(개껌 한 입에 서운함이 눈 녹듯 사라졌다)"
    )
)

private data class CellHeroTransform(
    val tx: Float,
    val ty: Float,
    val scaleX: Float,
    val scaleY: Float,
    val hasCellOrigin: Boolean
)

private val RITUAL_CARD_HEIGHT_DP = 516.dp

private fun computeCellHeroTransform(
    cellBounds: Rect?,
    rootBounds: Rect?,
    density: Density
): CellHeroTransform {
    if (cellBounds != null && !cellBounds.isEmpty &&
        rootBounds != null && rootBounds.width > 1f && rootBounds.height > 1f
    ) {
        val restW = (rootBounds.width * 0.90f).coerceAtLeast(1f)
        val restH = with(density) { RITUAL_CARD_HEIGHT_DP.toPx() }.coerceAtLeast(1f)
        val tx = cellBounds.center.x - rootBounds.center.x
        val ty = cellBounds.center.y - rootBounds.center.y
        val sx = (cellBounds.width / restW).coerceIn(0.08f, 0.45f)
        val sy = (cellBounds.height / restH).coerceIn(0.08f, 0.45f)
        return CellHeroTransform(tx = tx, ty = ty, scaleX = sx, scaleY = sy, hasCellOrigin = true)
    }
    return CellHeroTransform(
        tx = 0f,
        ty = with(density) { 120.dp.toPx() },
        scaleX = 0.16f,
        scaleY = 0.16f,
        hasCellOrigin = false
    )
}

/**
 * Persists stamped calendar dates and once-per-day morning auto-ritual display tracking.
 */
internal object DailyStampPrefs {
    private const val PREF_NAME = "itv_puppy_stamps_v1"
    private const val KEY_STAMPED_DATES = "stamped_dates"
    private const val KEY_LAST_AUTO_RITUAL_DATE = "last_auto_ritual_date"
    private const val KEY_SELECTED_CHARACTER_ID = "selected_character_id"

    private val _cycleKeyState = MutableStateFlow<String?>(null)
    val cycleKeyState: StateFlow<String?> = _cycleKeyState.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getStampedDates(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_STAMPED_DATES, emptySet())?.toSet() ?: emptySet()

    /**
     * 현재 도장 주기 키("스탬프를 찍은 후부터 다음 스탬프를 찍기 전까지").
     * 캐릭터 쓰다듬기 보상·화해, 추후 일일 광고·일일 미션 한도의 공통 초기화 기준으로 사용됩니다.
     */
    fun getCurrentCycleKey(context: Context): String {
        val cycleKey = DailyStampCyclePolicy.resolveCycleKey(getStampedDates(context))
        if (_cycleKeyState.value != cycleKey) {
            _cycleKeyState.value = cycleKey
        }
        return cycleKey
    }

    fun isDateStamped(context: Context, date: LocalDate): Boolean =
        date.toString() in getStampedDates(context)

    fun markDateStamped(context: Context, date: LocalDate): Set<String> {
        val next = getStampedDates(context) + date.toString()
        prefs(context).edit().putStringSet(KEY_STAMPED_DATES, next).apply()
        _cycleKeyState.value = DailyStampCyclePolicy.resolveCycleKey(next)
        return next
    }

    fun hasAutoRitualShownForToday(context: Context, today: LocalDate): Boolean =
        prefs(context).getString(KEY_LAST_AUTO_RITUAL_DATE, null) == today.toString()

    fun markAutoRitualShownForToday(context: Context, today: LocalDate) {
        prefs(context).edit().putString(KEY_LAST_AUTO_RITUAL_DATE, today.toString()).apply()
    }

    fun getSelectedCharacter(context: Context): StampCharacterSpec =
        StampCharacterRegistry.findById(prefs(context).getString(KEY_SELECTED_CHARACTER_ID, null))

    fun setSelectedCharacter(context: Context, characterId: String) {
        prefs(context).edit().putString(KEY_SELECTED_CHARACTER_ID, characterId).apply()
    }

    fun restoreFromCloud(
        context: Context,
        stampedDates: Set<String>,
        selectedCharacterId: String?,
        mergeWithLocal: Boolean
    ) {
        val mergedDates = if (mergeWithLocal) getStampedDates(context) + stampedDates else stampedDates
        val editor = prefs(context).edit().putStringSet(KEY_STAMPED_DATES, mergedDates)
        if (!selectedCharacterId.isNullOrBlank()) {
            editor.putString(KEY_SELECTED_CHARACTER_ID, selectedCharacterId)
        }
        editor.commit()
        _cycleKeyState.value = DailyStampCyclePolicy.resolveCycleKey(mergedDates)
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().commit()
        _cycleKeyState.value = DailyStampCyclePolicy.INITIAL_PRE_STAMP_CYCLE_KEY
    }
}

/**
 * Full-screen cinematic "도장 쾅!" ritual overlay:
 * 1. Zoom-In: The target calendar date cell zooms out toward the viewer until it fills nearly the screen.
 * 2. Giant Stamp Slam: A giant wooden rubber stamp hovers over the date card, slams down ("쾅!")
 *    with haptic thud, micro-shake, and ink shockwave, then lifts away revealing the stamped outline puppy.
 * 3. Tier Reaction Motion: The stamped puppy performs its tier-specific reaction
 *    (happy bounce & sparkles/hearts, trickling tears, barking sound-waves, or shivering fever steam).
 * 4. Zoom-Out: The stamped date card smoothly zooms back down into the calendar.
 */
@Composable
internal fun DailyStampRitualOverlay(
    request: StampRitualRequest,
    overlayRootBounds: Rect? = null,
    resolveCellBounds: ((LocalDate) -> Rect?)? = null,
    streakGrantResult: StampStreakGrantResult? = null,
    onStampCommitted: (() -> Unit)? = null,
    onResolveStreakProtection: ((StreakBreakPromptState, Boolean) -> StreakProtectionSource?)? = null,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = LocalDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val inkColor = stampInkColor(request.tier, inkStyleOverride = request.inkStyleOverride)
    val latestStreakGrant by rememberUpdatedState(streakGrantResult)
    val latestResolveProtection by rememberUpdatedState(onResolveStreakProtection)

    var measuredOverlayBounds by remember { mutableStateOf(overlayRootBounds) }
    val effectiveRootBounds = overlayRootBounds ?: measuredOverlayBounds

    // Compute exact calendar-cell origin transform on frame 0 so the card lifts straight out of the date cell!
    val initialHero = remember(request) {
        val originCell = request.sourceCellBounds ?: resolveCellBounds?.invoke(request.date)
        computeCellHeroTransform(originCell, effectiveRootBounds, density)
    }

    // Phase state & animatables
    val backdropAlpha = remember(request) { Animatable(0f) }
    val cardScaleX = remember(request) { Animatable(initialHero.scaleX) }
    val cardScaleY = remember(request) { Animatable(initialHero.scaleY) }
    val cardAlpha = remember(request) { Animatable(if (initialHero.hasCellOrigin) 0.95f else 0f) }
    val cardTranslationX = remember(request) { Animatable(initialHero.tx) }
    val cardTranslationY = remember(request) { Animatable(initialHero.ty) }

    // Continuous choreography state:
    // 1. Independent Wooden Stamp:
    //    Starts resting centered on the X-axis slightly ABOVE the target dotted circle (`tx = 0, ty = -112dp`),
    //    puppy runs straight down center behind it, hoists & slams 1:1 flush onto (0, 0),
    //    then turns around beside it and knocks it over with a tier-specific emotional TAIL WHACK!
    val stampAlpha = remember(request) { Animatable(0f) }
    val stampTxDp = remember(request) { Animatable(0f) }
    val stampTyDp = remember(request) { Animatable(-112f) }
    val stampScale = remember(request) { Animatable(0.64f) }
    val stampPitch = remember(request) { Animatable(0f) } // 0f = upright 3D oblique, 1f = flush 1:1 on paper
    val stampTipProgress = remember(request) { Animatable(0f) } // 0f = upright, 1f = knocked over on side
    val stampRollRad = remember(request) { Animatable(0f) } // rolls along curved base
    val stampRollTiltDeg = remember(request) { Animatable(0f) } // wobble while rolling
    val pressSquish = remember(request) { Animatable(0f) }

    // 2. Quadrupedal Puppy (anchored at its planted paw ground plane `(cx, cy)`):
    //    Gallops straight down center using clean blank-face intervention gallop sprites + 5-tier live
    //    expressions, braces its hind legs BEHIND the stamp while lifting/slamming with front paws,
    //    lowers onto all 4 paws beside the upright stamp, flips 180°, whacks the stamp over with its
    //    5-tier tail, and trots away!
    val gait = remember(request.tier) { tierWalkGait(request.tier) }
    val puppyAlpha = remember(request) { Animatable(0f) }
    val puppyTxDp = remember(request) { Animatable(0f) }
    val puppyTyDp = remember(request) { Animatable(-248f) }
    val puppyScale = remember(request) { Animatable(0.44f) }
    val puppyGallopProgress = remember(request) { Animatable(0f) } // 0..1 across intervention-style run-in
    val puppyWalkCycle = remember(request) { Animatable(0f) }
    val puppyWalkActive = remember(request) { Animatable(0f) }
    val puppyHoistProgress = remember(request) { Animatable(0f) } // 0 = on 4 paws, 1 = front paws holding stamp
    val tailStrikeProgress = remember(request) { Animatable(0f) } // -1 = wind-up, +1 = tail swing into stamp
    val tailStrikeFlash = remember(request) { Animatable(0f) } // comic impact sparkle/burst on stamp hit
    val hindKickProgress = remember(request) { Animatable(0f) } // 0..1 BRONZE stamp-side (right) hind-leg kick
    val staggerTiltDeg = remember(request) { Animatable(0f) } // CRITICAL dizzy swaying tilt after stamping
    val turnFlipScaleX = remember(request) { Animatable(1f) }
    val puppyMomentum = remember(request) { Animatable(gait.headNodBias) }

    // Impact & shockwave & reaction animatables
    val shakeX = remember(request) { Animatable(0f) }
    val shakeY = remember(request) { Animatable(0f) }
    val shockwave = remember(request) { Animatable(0f) }
    val kwanFlashAlpha = remember(request) { Animatable(0f) }
    val stampRevealedScale = remember(request) { Animatable(0.92f) }
    val reactionPhase = remember(request) { Animatable(0f) }
    val infoAlpha = remember(request) { Animatable(0f) }
    val dismissHintAlpha = remember(request) { Animatable(0f) }

    var isGallopPhase by remember(request) { mutableStateOf(true) }
    var isFacingBack by remember(request) { mutableStateOf(false) }
    var isStamped by remember(request) { mutableStateOf(false) }
    var canSkip by remember(request) { mutableStateOf(false) }
    var exiting by remember(request) { mutableStateOf(false) }

    // Top streak flame state machine (burning -> blazing up / dying -> protection dialog -> shield-block re-ignite or extinguish)
    val isPositiveTier = remember(request.tier) { CalendarStreakPolicy.isPositiveStamp(request.tier) }
    val effectivePriorStreak = remember(request) {
        maxOf(request.priorStreak, request.streakBreakPrompt?.priorStreak ?: 0).coerceAtLeast(0)
    }
    val hasPendingBreakPrompt = remember(request, isPositiveTier, effectivePriorStreak) {
        request.streakBreakPrompt != null && !isPositiveTier && effectivePriorStreak > 0
    }
    val showStreakFlameSlot = effectivePriorStreak > 0 || isPositiveTier

    var flamePhase by remember(request) {
        mutableStateOf(
            when {
                effectivePriorStreak > 0 && request.isDateAlreadyProtected && !isPositiveTier ->
                    RitualFlamePhase.SHIELD_SAVED
                effectivePriorStreak > 0 ->
                    RitualFlamePhase.BURNING
                else ->
                    RitualFlamePhase.HIDDEN
            }
        )
    }
    var displayedStreakDays by remember(request) { mutableIntStateOf(effectivePriorStreak) }
    var appliedProtectionSource by remember(request) { mutableStateOf<StreakProtectionSource?>(null) }
    var activeBreakPrompt by remember(request) { mutableStateOf<StreakBreakPromptState?>(null) }
    var breakDecisionDeferred by remember(request) {
        mutableStateOf<CompletableDeferred<StreakProtectionSource?>?>(null)
    }

    val flameBadgeAlpha = remember(request) { Animatable(if (effectivePriorStreak > 0) 1f else 0f) }
    val flameHealth = remember(request) { Animatable(if (effectivePriorStreak > 0) 1f else 0f) }
    val flameBurstProgress = remember(request) { Animatable(0f) }
    val flameCountScale = remember(request) { Animatable(1f) }
    val shieldBlockProgress = remember(request) {
        Animatable(if (effectivePriorStreak > 0 && request.isDateAlreadyProtected && !isPositiveTier) 1f else 0f)
    }
    val extinguishSmokeProgress = remember(request) { Animatable(0f) }
    val plusOneFloatProgress = remember(request) { Animatable(0f) }

    // Dog-chew gentle stamp immersion & puppy expression-softening animation state
    val initiallyProtected = request.isDateAlreadyProtected && !isPositiveTier
    val chewDropProgress = remember(request) { Animatable(if (initiallyProtected) 1f else 0f) }
    val chewSinkProgress = remember(request) { Animatable(if (initiallyProtected) 1f else 0f) }
    val chewLookProgress = remember(request) { Animatable(if (initiallyProtected) 1f else 0f) }
    val chewForgiveProgress = remember(request) { Animatable(if (initiallyProtected) 1f else 0f) }

    suspend fun playZoomOutAndFinish() {
        if (exiting) return
        exiting = true
        val latestRoot = overlayRootBounds ?: measuredOverlayBounds
        val targetCell = resolveCellBounds?.invoke(request.date) ?: request.sourceCellBounds
        val endHero = computeCellHeroTransform(targetCell, latestRoot, density)
        val flyBackMs = 580
        val flyEasing = CubicBezierEasing(0.30f, 0.0f, 0.18f, 1.0f)

        coroutineScope {
            launch { dismissHintAlpha.animateTo(0f, tween(140)) }
            launch { infoAlpha.animateTo(0f, tween(160)) }
            launch { stampAlpha.animateTo(0f, tween(140)) }
            launch { puppyAlpha.animateTo(0f, tween(140)) }
            launch { backdropAlpha.animateTo(0f, tween(520, easing = FastOutSlowInEasing)) }
            launch { cardTranslationX.animateTo(endHero.tx, tween(flyBackMs, easing = flyEasing)) }
            launch { cardTranslationY.animateTo(endHero.ty, tween(flyBackMs, easing = flyEasing)) }
            launch { cardScaleX.animateTo(endHero.scaleX, tween(flyBackMs, easing = flyEasing)) }
            launch {
                if (endHero.hasCellOrigin) {
                    cardAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = 140,
                            delayMillis = flyBackMs - 140,
                            easing = FastOutLinearInEasing
                        )
                    )
                } else {
                    cardAlpha.animateTo(0f, tween(360, easing = FastOutLinearInEasing))
                }
            }
            cardScaleY.animateTo(endHero.scaleY, tween(flyBackMs, easing = flyEasing))
        }
        onFinished()
    }

    LaunchedEffect(request) {
        // Ensure character bitmaps are warm off the main thread before frame 1 (0ms if already preloaded!)
        withContext(Dispatchers.Default) {
            StampCharacterBitmapCache.preload(context, request.character)
        }
        // Phase 1: Target calendar date cell lifts smoothly out of the calendar
        val zoomInMs = 700
        val zoomInEasing = CubicBezierEasing(0.28f, 0.0f, 0.16f, 1.0f)
        coroutineScope {
            launch { backdropAlpha.animateTo(0.76f, tween(640, easing = FastOutSlowInEasing)) }
            launch { cardAlpha.animateTo(1f, tween(if (initialHero.hasCellOrigin) 110 else 260)) }
            launch { cardTranslationX.animateTo(0f, tween(zoomInMs, easing = zoomInEasing)) }
            launch { cardTranslationY.animateTo(0f, tween(zoomInMs, easing = zoomInEasing)) }
            launch { cardScaleX.animateTo(1f, tween(zoomInMs, easing = zoomInEasing)) }
            cardScaleY.animateTo(1f, tween(zoomInMs, easing = zoomInEasing))
        }

        // Wooden stamp is ALREADY resting beside the enlarged calendar date circle!
        launch { stampAlpha.animateTo(1f, tween(240)) }

        // Hold briefly at full card size so the date number is crystal clear before the puppy runs in
        delay(360)

        // Phase 2a: Authentic intervention-style straight-down-center gallop right up behind the resting stamp!
        // Uses clean blank-face gallop sprites (`itv_gallop_front_01..06` + `00`) with the live 5-tier expression!
        launch { puppyAlpha.animateTo(1f, tween(130)) }
        puppyMomentum.snapTo(gait.headNodBias)
        puppyGallopProgress.snapTo(0f)

        val runInMs = gait.walkInMs
        coroutineScope {
            launch {
                puppyGallopProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(runInMs, easing = LinearEasing)
                )
            }
            launch {
                puppyWalkCycle.animateTo(
                    targetValue = gait.stepCount,
                    animationSpec = tween(runInMs, easing = LinearEasing)
                )
            }
            launch { puppyTyDp.animateTo(-108f, tween(runInMs, easing = LinearEasing)) }
            launch { puppyScale.animateTo(0.86f, tween(runInMs, easing = LinearEasing)) }
        }

        // Phase 2b: Clean 1-frame handoff into the 3-layer stamping rig (100% matching head ratio!),
        // planting short chubby hind legs firmly BEHIND the stamp while lifting the wooden knob over center!
        delay(30)
        isGallopPhase = false
        val hoistMs = 300
        coroutineScope {
            launch { puppyHoistProgress.animateTo(1f, tween(hoistMs, easing = FastOutSlowInEasing)) }
            launch { puppyTyDp.animateTo(-92f, tween(hoistMs, easing = FastOutSlowInEasing)) }
            launch { puppyScale.animateTo(0.92f, tween(hoistMs, easing = FastOutSlowInEasing)) }
            launch { stampTyDp.animateTo(-30f, tween(hoistMs, easing = FastOutSlowInEasing)) }
            launch { stampScale.animateTo(1.0f, tween(hoistMs, easing = FastOutSlowInEasing)) }
            launch { stampPitch.animateTo(0.42f, tween(hoistMs, easing = FastOutSlowInEasing)) }
            launch {
                puppyMomentum.animateTo(
                    targetValue = -0.58f * gait.heaveLift + gait.headNodBias * 0.35f,
                    animationSpec = tween(hoistMs, easing = FastOutSlowInEasing)
                )
            }
        }

        // Phase 2c: Slam down flush 1:1 onto the 208.dp dotted circle ("쾅!")
        // Puppy's compact body follows the slam cleanly (`puppyTyDp = -20dp`) so neither front paws
        // nor braced hind legs ever over-stretch!
        val slamMs = gait.slamMs
        val strikeEasing = CubicBezierEasing(0.32f, 0.0f, 0.88f, 0.22f)
        coroutineScope {
            launch { puppyMomentum.animateTo(0.52f, tween(slamMs, easing = strikeEasing)) }
            launch { puppyTyDp.animateTo(-20f, tween(slamMs, easing = strikeEasing)) }
            launch { stampTyDp.animateTo(0f, tween(slamMs, easing = strikeEasing)) }
            launch { stampPitch.animateTo(1.0f, tween(slamMs, easing = strikeEasing)) }
        }

        // IMPACT MOMENT! (Base lands 1:1 flush on the 208.dp dotted target circle — 0px alignment!)
        isStamped = true
        onStampCommitted?.invoke()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)

        var flameDyingJob: Job? = null
        if (isPositiveTier) {
            // Positive stamp continues or ignites the streak -> sustained fire-catch & bigger blaze-up motion!
            launch {
                delay(130)
                flamePhase = RitualFlamePhase.BLAZING_UP
                val nextStreak = latestStreakGrant?.resultingStreak?.takeIf { it > 0 }
                    ?: (effectivePriorStreak + 1)
                displayedStreakDays = nextStreak
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                coroutineScope {
                    launch { flameBadgeAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
                    launch {
                        // Multi-wave sustained blaze-up so extra fire visibly catches and grows bigger!
                        flameHealth.animateTo(1.82f, tween(360, easing = FastOutSlowInEasing))
                        flameHealth.animateTo(1.52f, tween(290, easing = FastOutSlowInEasing))
                        flameHealth.animateTo(1.74f, tween(290, easing = FastOutSlowInEasing))
                        flameHealth.animateTo(1.48f, tween(280, easing = FastOutSlowInEasing))
                        flameHealth.animateTo(
                            targetValue = 1.24f,
                            animationSpec = spring(
                                dampingRatio = 0.56f,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                    }
                    launch {
                        flameBurstProgress.snapTo(0f)
                        flameBurstProgress.animateTo(1f, tween(1550, easing = FastOutSlowInEasing))
                    }
                    launch {
                        plusOneFloatProgress.snapTo(0f)
                        plusOneFloatProgress.animateTo(1f, tween(1600, easing = FastOutSlowInEasing))
                    }
                    launch {
                        flameCountScale.animateTo(1.38f, tween(240, easing = FastOutSlowInEasing))
                        flameCountScale.animateTo(1.22f, tween(420, easing = FastOutSlowInEasing))
                        flameCountScale.animateTo(
                            targetValue = 1.06f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                }
            }
        } else if (effectivePriorStreak > 0 && !request.isDateAlreadyProtected) {
            // Negative stamp breaks active streak -> flame sputters & dies down to a trembling ember!
            flameDyingJob = launch {
                delay(110)
                flamePhase = RitualFlamePhase.DYING
                flameHealth.animateTo(0.62f, tween(220, easing = FastOutSlowInEasing))
                flameHealth.animateTo(0.74f, tween(105, easing = LinearEasing))
                flameHealth.animateTo(0.32f, tween(250, easing = FastOutSlowInEasing))
                flameHealth.animateTo(0.41f, tween(105, easing = LinearEasing))
                flameHealth.animateTo(0.16f, tween(240, easing = FastOutSlowInEasing))
            }
        }

        // Impact follow-through: body bounce & micro-shake & shockwave
        launch {
            val overshoot = (1.12f * gait.shakeStrength).coerceIn(0.92f, 1.32f)
            puppyMomentum.animateTo(overshoot, tween(68, easing = FastOutSlowInEasing))
            puppyMomentum.animateTo(
                targetValue = 0.28f + gait.headNodBias * 0.3f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        launch {
            pressSquish.animateTo(1f, tween(55, easing = FastOutSlowInEasing))
            pressSquish.animateTo(0f, tween(135, easing = FastOutSlowInEasing))
        }
        launch {
            kwanFlashAlpha.snapTo(1f)
            kwanFlashAlpha.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
        }
        launch {
            shockwave.snapTo(0.02f)
            shockwave.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
        }
        launch {
            val s = gait.shakeStrength
            val shakes = listOf(14f to 9f, -12f to -7f, 8f to 5f, -4f to -3f, 0f to 0f)
            shakes.forEach { (sx, sy) ->
                launch { shakeX.animateTo(sx * s, tween(40)) }
                shakeY.animateTo(sy * s, tween(40))
            }
        }
        launch {
            stampRevealedScale.snapTo(0.95f)
            stampRevealedScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }

        // Phase 2d–2e: 5-TIER DISTINCT POST-STAMP REACTION & EXIT CHOREOGRAPHY!
        // - GOLD / SILVER: Turns naturally & starts trotting happily -> joyful wagging tail accidentally bonks stamp!
        // - BRONZE: Turns sadly with drooping tail -> kicks stamp with the STAMP-SIDE (right) hind leg!
        // - WARNING: Deliberate angry puffed-tail wind-up & fierce slam ("팍!!") with starburst & shake!
        // - CRITICAL: Staggers left/right after stamping, fails to set stamp upright, staggers away as stamp flops over!
        val tailStrike = tierTailStrikeSpec(request.tier)
        val tipForce = tailStrike.tipForce
        val rollTargetTx = tailStrike.rollTargetTxDp
        val rollTargetTy = tailStrike.rollTargetTyDp
        val tipMs = tailStrike.tipMs
        val rollMs = tailStrike.rollMs

        fun launchStampTipAndRoll(fromTipProgress: Float = 0f) {
            launch {
                coroutineScope {
                    launch {
                        stampPitch.animateTo(0f, tween((tipMs * 0.60f).roundToInt(), easing = FastOutSlowInEasing))
                    }
                    launch {
                        if (fromTipProgress > 0f) stampTipProgress.snapTo(fromTipProgress)
                        stampTipProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(tipMs, easing = CubicBezierEasing(0.32f, 0.0f, 0.64f, 1.0f))
                        )
                    }
                    launch {
                        stampScale.animateTo(0.62f, tween(rollMs, easing = FastOutSlowInEasing))
                    }
                    launch {
                        stampTxDp.animateTo(rollTargetTx, tween(rollMs, easing = CubicBezierEasing(0.18f, 0.0f, 0.24f, 1.0f)))
                    }
                    launch {
                        stampTyDp.animateTo(rollTargetTy, tween(rollMs, easing = CubicBezierEasing(0.20f, 0.0f, 0.24f, 1.0f)))
                    }
                    launch {
                        stampRollRad.animateTo(
                            targetValue = 2.6f * tipForce,
                            animationSpec = tween(rollMs, easing = CubicBezierEasing(0.16f, 0.0f, 0.22f, 1.0f))
                        )
                    }
                    launch {
                        stampRollTiltDeg.animateTo(7.5f * tipForce, tween((rollMs * 0.36f).roundToInt(), easing = FastOutSlowInEasing))
                        stampRollTiltDeg.animateTo(-4.4f * tipForce, tween((rollMs * 0.30f).roundToInt(), easing = FastOutSlowInEasing))
                        stampRollTiltDeg.animateTo(1.9f * tipForce, tween((rollMs * 0.18f).roundToInt(), easing = FastOutSlowInEasing))
                        stampRollTiltDeg.animateTo(0f, tween((rollMs * 0.16f).roundToInt(), easing = FastOutSlowInEasing))
                    }
                }
            }
            launch {
                delay(140)
                infoAlpha.animateTo(1f, tween(320))
            }
        }

        fun launchBackViewExit() {
            launch {
                puppyWalkActive.animateTo(1f, tween(80))
                val startStep = puppyWalkCycle.value
                coroutineScope {
                    launch {
                        puppyWalkCycle.animateTo(startStep + gait.exitSteps, tween(gait.exitMs, easing = LinearEasing))
                    }
                    launch {
                        puppyTxDp.animateTo(-185f, tween(gait.exitMs, easing = CubicBezierEasing(0.25f, 0.0f, 0.65f, 1.0f)))
                    }
                    launch {
                        puppyTyDp.animateTo(-165f, tween(gait.exitMs, easing = CubicBezierEasing(0.25f, 0.0f, 0.65f, 1.0f)))
                    }
                    launch {
                        puppyScale.animateTo(0.34f, tween(gait.exitMs, easing = CubicBezierEasing(0.25f, 0.0f, 0.65f, 1.0f)))
                    }
                    launch {
                        puppyAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = (gait.exitMs * 0.30f).roundToInt(),
                                delayMillis = (gait.exitMs * 0.70f).roundToInt()
                            )
                        )
                    }
                }
            }
        }

        when (request.tier) {
            DailyHealthTier.WARNING -> {
                // 4단계 화남: 일부러 뒤돌아 빵빵한 꼬리를 젖혔다가 팍!! 강하게 쳐서 날려버림!
                delay(160)
                coroutineScope {
                    launch { puppyHoistProgress.animateTo(0f, tween(175, easing = FastOutSlowInEasing)) }
                    launch { puppyTxDp.animateTo(-52f, tween(175, easing = FastOutSlowInEasing)) }
                    launch { puppyTyDp.animateTo(-26f, tween(175, easing = FastOutSlowInEasing)) }
                    launch { puppyScale.animateTo(0.86f, tween(175, easing = FastOutSlowInEasing)) }
                    launch { puppyMomentum.animateTo(gait.headNodBias, tween(175, easing = FastOutSlowInEasing)) }
                    launch { stampPitch.animateTo(0.08f, tween(175, easing = FastOutSlowInEasing)) }
                }
                turnFlipScaleX.animateTo(0.08f, tween(68, easing = FastOutLinearInEasing))
                isFacingBack = true
                turnFlipScaleX.animateTo(1f, tween(76, easing = FastOutSlowInEasing))

                // Deliberate angry wind-up -> fierce tail slam!
                tailStrikeProgress.animateTo(
                    targetValue = tailStrike.windUpTarget,
                    animationSpec = tween(tailStrike.windUpMs, easing = FastOutSlowInEasing)
                )
                tailStrikeProgress.animateTo(
                    targetValue = tailStrike.strikeTarget,
                    animationSpec = tween(tailStrike.strikeMs, easing = CubicBezierEasing(0.18f, 0.0f, 0.25f, 1.0f))
                )
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                launch {
                    listOf(8f to 4f, -6f to -3f, 0f to 0f).forEach { (sx, sy) ->
                        launch { shakeX.animateTo(sx, tween(34)) }
                        shakeY.animateTo(sy, tween(34))
                    }
                }
                launch {
                    tailStrikeFlash.snapTo(1f)
                    tailStrikeFlash.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                }
                launch {
                    tailStrikeProgress.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
                }
                launchStampTipAndRoll()
                launchBackViewExit()
            }

            DailyHealthTier.BRONZE -> {
                // 3단계 슬픔: 시무룩하게 뒤돌아 도장 쪽(오른쪽) 뒷다리로 힘없이 툭 차고 터벅터벅 퇴장!
                delay(180)
                coroutineScope {
                    launch { puppyHoistProgress.animateTo(0f, tween(210, easing = FastOutSlowInEasing)) }
                    launch { puppyTxDp.animateTo(-44f, tween(210, easing = FastOutSlowInEasing)) }
                    launch { puppyTyDp.animateTo(-26f, tween(210, easing = FastOutSlowInEasing)) }
                    launch { puppyScale.animateTo(0.86f, tween(210, easing = FastOutSlowInEasing)) }
                    launch { puppyMomentum.animateTo(gait.headNodBias, tween(210, easing = FastOutSlowInEasing)) }
                    launch { stampPitch.animateTo(0.08f, tween(210, easing = FastOutSlowInEasing)) }
                }
                turnFlipScaleX.animateTo(0.08f, tween(85, easing = FastOutLinearInEasing))
                isFacingBack = true
                turnFlipScaleX.animateTo(1f, tween(95, easing = FastOutSlowInEasing))

                delay(70)
                // Right (stamp-side!) hind leg extends slowly rightward to nudge the stamp over
                hindKickProgress.animateTo(1f, tween(185, easing = FastOutSlowInEasing))
                launch {
                    tailStrikeFlash.snapTo(1f)
                    tailStrikeFlash.animateTo(0f, tween(340, easing = FastOutSlowInEasing))
                }
                launchStampTipAndRoll()
                hindKickProgress.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                launchBackViewExit()
            }

            DailyHealthTier.CRITICAL -> {
                // 5단계 아픔: 도장을 찍은 뒤 비틀거리며 도장을 제대로 세워두지 못해 도장이 같이 흔들리다 쓰러짐!
                delay(130)
                // Stagger 1: leans left weakly while still holding stamp
                coroutineScope {
                    launch { staggerTiltDeg.animateTo(-11f, tween(185, easing = FastOutSlowInEasing)) }
                    launch { puppyTxDp.animateTo(-16f, tween(185, easing = FastOutSlowInEasing)) }
                    launch { puppyHoistProgress.animateTo(0.62f, tween(185, easing = FastOutSlowInEasing)) }
                    launch { stampPitch.animateTo(0.45f, tween(185, easing = FastOutSlowInEasing)) }
                    launch { stampRollTiltDeg.animateTo(-7.5f, tween(185, easing = FastOutSlowInEasing)) }
                }
                // Stagger 2: sways right trying to steady the stamp, stamp tilts off-balance!
                coroutineScope {
                    launch { staggerTiltDeg.animateTo(12.5f, tween(195, easing = FastOutSlowInEasing)) }
                    launch { puppyTxDp.animateTo(8f, tween(195, easing = FastOutSlowInEasing)) }
                    launch { puppyHoistProgress.animateTo(0.30f, tween(195, easing = FastOutSlowInEasing)) }
                    launch { stampPitch.animateTo(0.16f, tween(195, easing = FastOutSlowInEasing)) }
                    launch { stampRollTiltDeg.animateTo(12.0f, tween(195, easing = FastOutSlowInEasing)) }
                    launch { stampTipProgress.animateTo(0.18f, tween(195, easing = FastOutSlowInEasing)) }
                }
                // Stagger 3: loses grip and stumbles left onto all 4 paws -> stamp loses balance on its own!
                coroutineScope {
                    launch { staggerTiltDeg.animateTo(-9.5f, tween(190, easing = FastOutSlowInEasing)) }
                    launch { puppyTxDp.animateTo(-40f, tween(190, easing = FastOutSlowInEasing)) }
                    launch { puppyTyDp.animateTo(-26f, tween(190, easing = FastOutSlowInEasing)) }
                    launch { puppyScale.animateTo(0.86f, tween(190, easing = FastOutSlowInEasing)) }
                    launch { puppyHoistProgress.animateTo(0f, tween(190, easing = FastOutSlowInEasing)) }
                    launch { puppyMomentum.animateTo(gait.headNodBias, tween(190, easing = FastOutSlowInEasing)) }
                    launch { stampPitch.animateTo(0.06f, tween(190, easing = FastOutSlowInEasing)) }
                }
                // Unbalanced stamp flops over slowly on its own right as the dizzy puppy turns away!
                launch {
                    tailStrikeFlash.snapTo(1f)
                    tailStrikeFlash.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
                }
                launchStampTipAndRoll(fromTipProgress = 0.18f)

                turnFlipScaleX.animateTo(0.08f, tween(95, easing = FastOutLinearInEasing))
                isFacingBack = true
                launch { staggerTiltDeg.animateTo(0f, tween(140, easing = FastOutSlowInEasing)) }
                turnFlipScaleX.animateTo(1f, tween(105, easing = FastOutSlowInEasing))
                launchBackViewExit()
            }

            else -> {
                // 1단계 해맑음(GOLD) & 2단계 웃음(SILVER):
                // 일부러 겨냥하지 않고 기분 좋게 뒤돌아 꼬리를 흔들며 떠나다 자연스럽게 실수로 톡! 치고 감!
                delay(150)
                coroutineScope {
                    launch { puppyHoistProgress.animateTo(0f, tween(165, easing = FastOutSlowInEasing)) }
                    launch { puppyTxDp.animateTo(-40f, tween(165, easing = FastOutSlowInEasing)) }
                    launch { puppyTyDp.animateTo(-28f, tween(165, easing = FastOutSlowInEasing)) }
                    launch { puppyScale.animateTo(0.86f, tween(165, easing = FastOutSlowInEasing)) }
                    launch { puppyMomentum.animateTo(gait.headNodBias, tween(165, easing = FastOutSlowInEasing)) }
                    launch { stampPitch.animateTo(0.08f, tween(165, easing = FastOutSlowInEasing)) }
                }
                // Natural seamless turn-around straight into joyful walking + wagging!
                turnFlipScaleX.animateTo(0.08f, tween(65, easing = FastOutLinearInEasing))
                isFacingBack = true
                // Start trotting away immediately while the wagging tail naturally sweeps across the stamp!
                launchBackViewExit()
                coroutineScope {
                    launch { turnFlipScaleX.animateTo(1f, tween(78, easing = FastOutSlowInEasing)) }
                    // Natural joyful tail swing right across the stamp mid-turn (ZERO deliberate wind-up!)
                    launch {
                        tailStrikeProgress.animateTo(
                            targetValue = tailStrike.strikeTarget,
                            animationSpec = tween(tailStrike.strikeMs, easing = FastOutSlowInEasing)
                        )
                    }
                }
                // Accidental happy tail-bonk contact ("어머 톡!") as puppy happily trots on!
                launch {
                    tailStrikeFlash.snapTo(1f)
                    tailStrikeFlash.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
                }
                launch {
                    tailStrikeProgress.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                }
                launchStampTipAndRoll()
            }
        }

        // Let the stamp finish tipping/rolling before starting the post-stamp facial reaction!
        delay((tipMs * 0.85f).roundToInt().toLong().coerceAtLeast(240L))

        if (hasPendingBreakPrompt) {
            // Wait until the top flame sputters right down to its trembling ember before asking the user!
            flameDyingJob?.join()
            delay(260)

            val prompt = request.streakBreakPrompt
            val decision = CompletableDeferred<StreakProtectionSource?>()
            breakDecisionDeferred = decision
            activeBreakPrompt = prompt

            val resolvedSource = decision.await()
            activeBreakPrompt = null
            breakDecisionDeferred = null
            delay(130)

            if (resolvedSource != null) {
                // User gave a dog chew -> chew drifts gently down to a clear spot beside the puppy,
                // melts into monochrome stamp ink from the point of contact upward like a water droplet,
                // while the puppy watches the chew and softens its expression into a relieved smile!
                appliedProtectionSource = resolvedSource
                flamePhase = RitualFlamePhase.SHIELD_SAVED
                coroutineScope {
                    // 1) Chew gently floats down into the open lower-left pocket beside the puppy stamp
                    launch {
                        chewDropProgress.snapTo(0f)
                        chewDropProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 560,
                                easing = CubicBezierEasing(0.24f, 0.08f, 0.24f, 1.0f)
                            )
                        )
                    }
                    // 2) Puppy immediately glances toward the descending dog chew and tracks it down!
                    launch {
                        delay(80)
                        chewLookProgress.snapTo(0f)
                        chewLookProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                        )
                    }
                    // 3) As the chew kisses the paper, soft ink-water ripples expand & stamp-ification sweeps upward
                    launch {
                        delay(500)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        chewSinkProgress.snapTo(0f)
                        chewSinkProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = 780,
                                easing = CubicBezierEasing(0.32f, 0.0f, 0.22f, 1.0f)
                            )
                        )
                    }
                    // 4) Puppy's sad/angry/sick expression melts warmly into a relieved smile looking at the chew!
                    launch {
                        delay(600)
                        chewForgiveProgress.snapTo(0f)
                        chewForgiveProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 880, easing = FastOutSlowInEasing)
                        )
                    }
                    // 5) Once the puppy softens its face, the top streak ember gently blooms back to life!
                    launch {
                        delay(920)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        displayedStreakDays = effectivePriorStreak
                        launch {
                            shieldBlockProgress.snapTo(0f)
                            shieldBlockProgress.animateTo(1f, tween(640, easing = FastOutSlowInEasing))
                        }
                        launch {
                            flameBurstProgress.snapTo(0f)
                            flameBurstProgress.animateTo(1f, tween(1380, easing = FastOutSlowInEasing))
                        }
                        launch {
                            flameCountScale.animateTo(1.28f, tween(240, easing = FastOutSlowInEasing))
                            flameCountScale.animateTo(1.12f, tween(340, easing = FastOutSlowInEasing))
                            flameCountScale.animateTo(
                                targetValue = 1.04f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                        flameHealth.animateTo(1.68f, tween(380, easing = FastOutSlowInEasing))
                        flameHealth.animateTo(1.42f, tween(280, easing = FastOutSlowInEasing))
                        flameHealth.animateTo(
                            targetValue = 1.22f,
                            animationSpec = spring(
                                dampingRatio = 0.58f,
                                stiffness = Spring.StiffnessLow
                            )
                        )
                    }
                }
                reactionPhase.animateTo(1f, tween(durationMillis = 1550, easing = LinearEasing))
            } else {
                // User declined (or lacks both shield & points) -> final ember extinguishes into grey smoke!
                flamePhase = RitualFlamePhase.EXTINGUISHED
                coroutineScope {
                    launch {
                        flameHealth.animateTo(0f, tween(340, easing = FastOutLinearInEasing))
                    }
                    launch {
                        extinguishSmokeProgress.snapTo(0f)
                        extinguishSmokeProgress.animateTo(1f, tween(880, easing = FastOutSlowInEasing))
                    }
                    launch {
                        delay(180)
                        displayedStreakDays = 0
                        flameCountScale.animateTo(0.86f, tween(120))
                        flameCountScale.animateTo(1.0f, tween(180, easing = FastOutSlowInEasing))
                    }
                }
                reactionPhase.animateTo(1f, tween(durationMillis = 1250, easing = LinearEasing))
            }
        } else {
            val extinguishJob: Job? = if (!isPositiveTier && effectivePriorStreak > 0 && !request.isDateAlreadyProtected) {
                launch {
                    flameDyingJob?.join()
                    delay(180)
                    flamePhase = RitualFlamePhase.EXTINGUISHED
                    coroutineScope {
                        launch { flameHealth.animateTo(0f, tween(300, easing = FastOutLinearInEasing)) }
                        launch {
                            extinguishSmokeProgress.snapTo(0f)
                            extinguishSmokeProgress.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
                        }
                        launch {
                            delay(160)
                            displayedStreakDays = 0
                        }
                    }
                }
            } else {
                null
            }
            // Phase 3: Tier-specific expression reaction motion runs smoothly while positive flame blazes up!
            val reactionMs = if (isPositiveTier) 2350 else 1950
            reactionPhase.animateTo(1f, tween(durationMillis = reactionMs, easing = LinearEasing))
            extinguishJob?.join()
        }

        // Phase 4: 모든 스탬프·개껌·표정 연출이 끝난 뒤 자동 줌아웃하지 않고 화면 터치를 기다립니다.
        if (!exiting) {
            canSkip = true
            dismissHintAlpha.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
        }
    }

    val dayOfWeekName = request.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREA)
    val dayNumberColor = when (request.date.dayOfWeek) {
        DayOfWeek.SUNDAY -> Color(0xFFE53935)
        DayOfWeek.SATURDAY -> Color(0xFF1E88E5)
        else -> if (isDark) Color(0xFFE8F1EA) else Color(0xFF1E2433)
    }

    // 스탬프 찍기·개껌 연출 또는 스트릭 보호 선택 팝업이 끝날 때까지 뒤로가기로 조기 종료/확정되지 않도록 보호
    BackHandler(enabled = true) {
        if (canSkip && !exiting && activeBreakPrompt == null) {
            scope.launch { playZoomOutAndFinish() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { measuredOverlayBounds = it.boundsInRoot() }
            .drawBehind {
                drawRect(Color.Black.copy(alpha = backdropAlpha.value))
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (canSkip && !exiting) {
                    scope.launch { playZoomOutAndFinish() }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Giant Calendar Date Cell Card (zooming from exact calendar cell to near full-screen)
        var cardOuterCoords by remember(request) { mutableStateOf<LayoutCoordinates?>(null) }
        var targetOffsetFromCardCenter by remember(request) { mutableStateOf(Offset.Zero) }

        Box(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .onGloballyPositioned { cardOuterCoords = it }
                .graphicsLayer {
                    scaleX = cardScaleX.value
                    scaleY = cardScaleY.value
                    alpha = cardAlpha.value
                    translationX = cardTranslationX.value + shakeX.value
                    translationY = cardTranslationY.value + shakeY.value
                },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(RITUAL_CARD_HEIGHT_DP),
                shape = RoundedCornerShape(30.dp),
                color = if (isDark) Color(0xFF1E2A22) else Color(0xFFFCFDFB),
                border = BorderStroke(
                    width = 2.dp,
                    color = if (isStamped) inkColor.copy(alpha = 0.55f) else ItvLine
                ),
                shadowElevation = 18.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top of giant calendar cell: date header mimicking an enlarged calendar tile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text(
                                text = "${request.date.year}년 ${request.date.monthValue}월",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDark) Color(0xFFA6B7A9) else Color(0xFF64748B)
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${request.date.dayOfMonth}",
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = dayNumberColor,
                                    lineHeight = 46.sp
                                )
                                Text(
                                    text = "${dayOfWeekName}요일",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = dayNumberColor.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(bottom = 7.dp)
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (request.isMorningAuto) ItvGreen.copy(alpha = 0.14f) else inkColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = when {
                                        request.isMorningAuto -> "☀️ 어제의 도장"
                                        request.isTestPreview -> "🐾 도장 미리보기"
                                        else -> "🐾 건강 도장"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (request.isMorningAuto) ItvGreen else inkColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            if (showStreakFlameSlot) {
                                RitualStreakFlameBadge(
                                    phase = flamePhase,
                                    displayedDays = displayedStreakDays,
                                    protectionSource = appliedProtectionSource,
                                    isDark = isDark,
                                    badgeAlphaProvider = { flameBadgeAlpha.value },
                                    flameHealthProvider = { flameHealth.value },
                                    burstProgressProvider = { flameBurstProgress.value },
                                    countScaleProvider = { flameCountScale.value },
                                    shieldBlockProgressProvider = { shieldBlockProgress.value },
                                    extinguishSmokeProvider = { extinguishSmokeProgress.value },
                                    plusOneProgressProvider = { plusOneFloatProgress.value }
                                )
                            }
                        }
                    }

                    // Center stage: Stamp target area + shockwave + animated monochrome puppy outline
                    // Measures exact unscaled center inside cardOuterCoords so the stamp bottom lands 0px dead-center!
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .onGloballyPositioned { stageCoords ->
                                val outer = cardOuterCoords ?: return@onGloballyPositioned
                                val stageCenterInOuter = outer.localPositionOf(
                                    stageCoords,
                                    Offset(stageCoords.size.width * 0.5f, stageCoords.size.height * 0.5f)
                                )
                                val outerCenter = Offset(outer.size.width * 0.5f, outer.size.height * 0.5f)
                                targetOffsetFromCardCenter = stageCenterInOuter - outerCenter
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        // Dotted circular stamp guide matching the wooden stamp bottom 1:1 (208.dp diameter)
                        if (!isStamped) {
                            Canvas(modifier = Modifier.size(208.dp)) {
                                drawCircle(
                                    color = inkColor.copy(alpha = 0.22f),
                                    radius = size.minDimension * 0.50f,
                                    style = Stroke(
                                        width = 2.dp.toPx(),
                                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                            floatArrayOf(12f, 10f), 0f
                                        )
                                    )
                                )
                            }
                        }

                        // Ground shadow for the independent wooden stamp (resting beside or landing on center)
                        Canvas(modifier = Modifier.size(260.dp)) {
                            val sAlpha = stampAlpha.value
                            if (sAlpha <= 0.01f) return@Canvas
                            val tipP = stampTipProgress.value
                            val pitch = stampPitch.value
                            val rollDeg = stampRollTiltDeg.value

                            // Shadow shifts along with the stamp's tx/ty
                            val sdx = stampTxDp.value.dp.toPx()
                            val sdy = stampTyDp.value.dp.toPx()
                            val sScale = stampScale.value

                            // When tipped over on side (tipP: 0 -> 1), shadow elongates into a wider grounded ellipse
                            val baseRx = 104.dp.toPx() * sScale * lerpFloat(1.0f, 1.25f, tipP)
                            val baseRy = baseRx * lerpFloat(0.55f + 0.42f * pitch, 0.38f, tipP)
                            val shadowAlpha = (0.28f * (1f - tipP * 0.15f) * sAlpha).coerceIn(0f, 0.4f)
                            val sc = Offset(center.x + sdx, center.y + sdy + lerpFloat(0f, 32.dp.toPx() * sScale, tipP))

                            withTransform({
                                if (tipP > 0.01f) {
                                    rotate(degrees = lerpFloat(0f, 65f + rollDeg, tipP), pivot = sc)
                                }
                            }) {
                                drawOval(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = shadowAlpha),
                                            Color.Black.copy(alpha = shadowAlpha * 0.48f),
                                            Color.Transparent
                                        ),
                                        center = sc,
                                        radius = baseRx * 1.05f
                                    ),
                                    topLeft = Offset(sc.x - baseRx, sc.y - baseRy),
                                    size = Size(baseRx * 2f, baseRy * 2f)
                                )
                            }
                        }

                        // Ground shadow for the quadrupedal running/trotting puppy (aligned directly at puppy's ground plane!)
                        Canvas(modifier = Modifier.size(260.dp)) {
                            val pAlpha = puppyAlpha.value
                            if (pAlpha <= 0.01f) return@Canvas
                            val wActive = puppyWalkActive.value
                            val hoistP = puppyHoistProgress.value
                            val stepPhase = puppyWalkCycle.value * PI
                            val stepArch = abs(sin(stepPhase)).toFloat().toDouble().pow(gait.bounceSharpness.toDouble()).toFloat()
                            val bounceShrink = 1f - stepArch * 0.16f * wActive

                            val pdx = puppyTxDp.value.dp.toPx()
                            val pdy = puppyTyDp.value.dp.toPx()
                            val pScale = puppyScale.value
                            val rx = 74.dp.toPx() * pScale * bounceShrink
                            val ry = rx * 0.36f
                            val shadowAlpha = (0.24f * (1f - hoistP * 0.45f) * pAlpha).coerceIn(0f, 0.32f)
                            val sc = Offset(center.x + pdx, center.y + pdy + 6.dp.toPx() * pScale)

                            drawOval(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = shadowAlpha),
                                        Color.Black.copy(alpha = shadowAlpha * 0.42f),
                                        Color.Transparent
                                    ),
                                    center = sc,
                                    radius = rx * 1.08f
                                ),
                                topLeft = Offset(sc.x - rx, sc.y - ry),
                                size = Size(rx * 2f, ry * 2f)
                            )
                        }

                        // Ink impact shockwave ring + comic impact rays (read inside Canvas draw phase!)
                        Canvas(modifier = Modifier.size(290.dp)) {
                            val p = shockwave.value
                            if (p !in 0.01f..0.99f) return@Canvas
                            val ringR = (size.minDimension * 0.30f) * (1f + p * 0.65f)
                            drawCircle(
                                color = inkColor.copy(alpha = (1f - p) * 0.65f),
                                radius = ringR,
                                style = Stroke(width = (8.dp.toPx() * (1f - p * 0.7f)).coerceAtLeast(1.5f))
                            )
                            // 8 crisp comic impact burst lines
                            val burstCount = 8
                            for (i in 0 until burstCount) {
                                val angle = (i * (360f / burstCount) + 18f) * (PI / 180.0)
                                val innerR = ringR * 0.88f
                                val outerR = ringR * 1.14f
                                drawLine(
                                    color = inkColor.copy(alpha = (1f - p) * 0.75f),
                                    start = Offset(
                                        center.x + (cos(angle) * innerR).toFloat(),
                                        center.y + (sin(angle) * innerR).toFloat()
                                    ),
                                    end = Offset(
                                        center.x + (cos(angle) * outerR).toFloat(),
                                        center.y + (sin(angle) * outerR).toFloat()
                                    ),
                                    strokeWidth = 3.dp.toPx() * (1f - p * 0.5f),
                                    cap = StrokeCap.Round
                                )
                            }
                        }

                        // The freshly stamped character outline + tier-specific animated reaction
                        // (tracks descending dog chew & melts into a warm relieved smile when protected!)
                        if (isStamped) {
                            val dropP = chewDropProgress.value
                            val sinkP = chewSinkProgress.value
                            val lookP = chewLookProgress.value
                            val forgiveP = chewForgiveProgress.value
                            val gazeYBias = lerpFloat(-0.65f, 1.0f, (dropP * 0.85f + sinkP * 0.15f).coerceIn(0f, 1f))

                            DailyHealthStampBadge(
                                tier = request.tier,
                                size = 225.dp,
                                tiltDegrees = -4f,
                                reactionPhase = reactionPhase.value,
                                chewLookProgress = lookP,
                                chewGazeYBias = gazeYBias,
                                chewForgiveProgress = forgiveP,
                                character = request.character,
                                inkStyleOverride = request.inkStyleOverride,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = stampRevealedScale.value
                                    scaleY = stampRevealedScale.value
                                }
                            )

                            // Dog-chew gentle descent & water-droplet ink immersion in open lower-left pocket
                            // (zero overlap with puppy ears, chin, thermometer, or decorative stamp frames!)
                            if (dropP > 0.005f || sinkP > 0.005f) {
                                Canvas(modifier = Modifier.size(264.dp)) {
                                    val cDrop = chewDropProgress.value.coerceIn(0f, 1f)
                                    val cSink = chewSinkProgress.value.coerceIn(0f, 1f)
                                    if (cDrop <= 0.005f && cSink <= 0.005f) return@Canvas

                                    val landingCenter = Offset(
                                        x = center.x - 84.dp.toPx(),
                                        y = center.y + 82.dp.toPx()
                                    )
                                    val hoverCenter = Offset(
                                        x = landingCenter.x,
                                        y = landingCenter.y - 7.dp.toPx()
                                    )
                                    val startCenter = Offset(
                                        x = landingCenter.x - 10.dp.toPx(),
                                        y = landingCenter.y - 86.dp.toPx()
                                    )

                                    val currentCenter = if (cSink > 0.001f) {
                                        Offset(
                                            x = landingCenter.x,
                                            y = lerpFloat(hoverCenter.y, landingCenter.y, cSink)
                                        )
                                    } else {
                                        Offset(
                                            x = lerpFloat(startCenter.x, hoverCenter.x, cDrop),
                                            y = lerpFloat(startCenter.y, hoverCenter.y, cDrop)
                                        )
                                    }

                                    val baseChewSize = 54.dp.toPx()
                                    val currentScale = lerpFloat(
                                        lerpFloat(1.12f, 1.04f, cDrop),
                                        1.00f,
                                        cSink
                                    )
                                    val currentSize = baseChewSize * currentScale
                                    val currentRot = lerpFloat(
                                        lerpFloat(-34f, -22f, cDrop),
                                        -20f,
                                        cSink
                                    )
                                    val entryAlpha = (cDrop / 0.22f).coerceIn(0f, 1f)

                                    // 1) Soft landing shadow while floating above paper (dissolves as chew sinks in)
                                    val shadowVis = entryAlpha * (1f - cSink).coerceIn(0f, 1f)
                                    if (shadowVis > 0.01f) {
                                        val shadowRx = baseChewSize * (0.28f + 0.16f * cDrop)
                                        val shadowRy = shadowRx * 0.36f
                                        val shadowCenter = Offset(landingCenter.x, landingCenter.y + 8.dp.toPx())
                                        drawOval(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color.Black.copy(alpha = 0.20f * shadowVis * (0.35f + 0.65f * cDrop)),
                                                    Color.Transparent
                                                ),
                                                center = shadowCenter,
                                                radius = shadowRx
                                            ),
                                            topLeft = Offset(shadowCenter.x - shadowRx, shadowCenter.y - shadowRy),
                                            size = Size(shadowRx * 2f, shadowRy * 2f)
                                        )
                                    }

                                    // 2) Delicate concentric ink-water ripples expanding softly from contact point
                                    if (cSink in 0.01f..0.99f) {
                                        val rippleOrigin = Offset(landingCenter.x, landingCenter.y + 4.dp.toPx())
                                        val rippleDelays = listOf(0.0f, 0.18f, 0.38f)
                                        rippleDelays.forEachIndexed { idx, delayFrac ->
                                            val rt = ((cSink - delayFrac) / (1f - delayFrac)).coerceIn(0f, 1f)
                                            if (rt in 0.01f..0.99f) {
                                                val rAlpha = sin(rt * PI).toFloat().coerceIn(0f, 1f) * (0.52f - idx * 0.11f)
                                                val rx = (10.dp.toPx() + rt * (34.dp.toPx() + idx * 7.dp.toPx()))
                                                val ry = rx * 0.48f
                                                drawOval(
                                                    color = inkColor.copy(alpha = rAlpha),
                                                    topLeft = Offset(rippleOrigin.x - rx, rippleOrigin.y - ry),
                                                    size = Size(rx * 2f, ry * 2f),
                                                    style = Stroke(width = (2.1.dp.toPx() * (1f - rt * 0.55f)).coerceAtLeast(0.8f))
                                                )
                                            }
                                        }
                                    }

                                    // 3) Progressive bottom-to-top stamp-ification across the rising water-droplet meniscus!
                                    if (cSink <= 0.004f) {
                                        drawDogChew(
                                            center = currentCenter,
                                            sizePx = currentSize,
                                            rotationDeg = currentRot,
                                            alpha = entryAlpha
                                        )
                                    } else if (cSink >= 0.996f) {
                                        drawDogChewStamp(
                                            center = currentCenter,
                                            sizePx = currentSize,
                                            inkColor = inkColor,
                                            rotationDeg = currentRot,
                                            alpha = 1f
                                        )
                                    } else {
                                        val halfSpanY = currentSize * 0.44f
                                        val waterlineY = lerpFloat(
                                            currentCenter.y + halfSpanY,
                                            currentCenter.y - halfSpanY,
                                            cSink
                                        )

                                        // Below waterline: already absorbed into monochrome ink stamp!
                                        clipRect(
                                            left = 0f,
                                            top = waterlineY,
                                            right = size.width,
                                            bottom = size.height
                                        ) {
                                            drawDogChewStamp(
                                                center = currentCenter,
                                                sizePx = currentSize,
                                                inkColor = inkColor,
                                                rotationDeg = currentRot,
                                                alpha = 1f
                                            )
                                        }

                                        // Above waterline: still full-color 3D storybook dog chew descending into ink!
                                        clipRect(
                                            left = 0f,
                                            top = 0f,
                                            right = size.width,
                                            bottom = waterlineY
                                        ) {
                                            drawDogChew(
                                                center = currentCenter,
                                                sizePx = currentSize,
                                                rotationDeg = currentRot,
                                                alpha = entryAlpha
                                            )
                                        }

                                        // Subtle liquid meniscus shimmer right where color turns into stamp ink
                                        val meniscusProfile = sin(cSink * PI).toFloat().coerceIn(0f, 1f)
                                        val meniscusHalfW = currentSize * (0.20f + 0.30f * meniscusProfile)
                                        val meniscusH = 4.5.dp.toPx() * (0.5f + 0.5f * meniscusProfile)
                                        drawOval(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    inkColor.copy(alpha = 0.46f * meniscusProfile),
                                                    Color.White.copy(alpha = 0.35f * meniscusProfile),
                                                    Color.Transparent
                                                ),
                                                center = Offset(currentCenter.x, waterlineY),
                                                radius = meniscusHalfW.coerceAtLeast(1f)
                                            ),
                                            topLeft = Offset(currentCenter.x - meniscusHalfW, waterlineY - meniscusH),
                                            size = Size(meniscusHalfW * 2f, meniscusH * 2f)
                                        )
                                        drawLine(
                                            color = inkColor.copy(alpha = 0.72f * meniscusProfile),
                                            start = Offset(currentCenter.x - meniscusHalfW * 0.85f, waterlineY),
                                            end = Offset(currentCenter.x + meniscusHalfW * 0.85f, waterlineY),
                                            strokeWidth = 1.6.dp.toPx(),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                        }

                        // Brief "쾅!" comic impact stamp flash (animated strictly in graphicsLayer!)
                        Text(
                            text = "쾅!",
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Black,
                            color = inkColor,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 6.dp)
                                .graphicsLayer {
                                    val fa = kwanFlashAlpha.value
                                    alpha = fa
                                    rotationZ = 14f
                                    val pop = 0.85f + 0.35f * fa
                                    scaleX = pop
                                    scaleY = pop
                                }
                        )
                    }

                    // Bottom tier verdict reveal inside the giant calendar card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = infoAlpha.value },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = inkColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${request.tier.label} 스탬프 · ${request.score}점",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = inkColor,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                        if (request.headline.isNotBlank()) {
                            Text(
                                text = request.headline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isDark) Color(0xFFD1DDD4) else Color(0xFF475569),
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                        if (streakGrantResult != null &&
                            (streakGrantResult.totalExpGained > 0L || streakGrantResult.totalPointsGained > 0L)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isDark) Color(0xFF33261B) else Color(0xFFFFF2E2),
                                border = BorderStroke(1.dp, Color(0xFFE07A2F).copy(alpha = 0.65f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "🔥 ${streakGrantResult.resultingStreak}일 연속 · +${streakGrantResult.totalExpGained} EXP · +${streakGrantResult.totalPointsGained} P",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFFFC07A) else Color(0xFFB8540D)
                                    )
                                    if (streakGrantResult.shieldsGained > 0) {
                                        Text(
                                            text = "·",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isDark) Color(0xFFFFC07A) else Color(0xFFB8540D)
                                        )
                                        DogChewIcon(modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "+${streakGrantResult.shieldsGained}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isDark) Color(0xFFFFC07A) else Color(0xFFB8540D)
                                        )
                                    }
                                }
                            }
                            if (streakGrantResult.autonomousWalksGranted > 0) {
                                val spareSuffix = if (streakGrantResult.spareRestBonusPercent > 0) {
                                    " · 여유 휴식 +${streakGrantResult.spareRestBonusPercent}%"
                                } else {
                                    ""
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isDark) Color(0xFF1A3327) else Color(0xFFEAF8F0),
                                    border = BorderStroke(1.dp, Color(0xFF2F9E66).copy(alpha = 0.65f))
                                ) {
                                    Text(
                                        text = "🌿 자율 조절 산책 +${streakGrantResult.autonomousWalksGranted}회$spareSuffix",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFF8BE2B2) else Color(0xFF1F7A4D),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.5.dp)
                                    )
                                }
                            }
                            val topMilestone = streakGrantResult.unlockedMilestones.lastOrNull()
                            if (topMilestone != null) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isDark) Color(0xFF352F16) else Color(0xFFFFF8DB),
                                    border = BorderStroke(1.dp, Color(0xFFE0A826).copy(alpha = 0.78f))
                                ) {
                                    Text(
                                        text = "${topMilestone.badgeEmoji} ${topMilestone.requiredDays}일 마일스톤 달성 · ${topMilestone.title}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isDark) Color(0xFFFFDF7A) else Color(0xFF966300),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.5.dp)
                                    )
                                }
                            }
                        } else if (appliedProtectionSource != null || initiallyProtected) {
                            val forgiveCaption = remember(request) { DogChewForgiveCaptions.random() }
                            Spacer(Modifier.height(2.dp))
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "“${forgiveCaption.dialogue}”",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = inkColor,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = forgiveCaption.narration,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isDark) Color(0xFFB5C7BA) else Color(0xFF64748B),
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tierReactionCaption(request.tier),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = inkColor.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // TRUE 3-LAYER DEPTH STACK (so hind legs naturally brace BEHIND the stamp!)
            //   Layer 1 (BEHIND): Intervention gallop run-in + Braced Hind Legs/Torso + Back-View Exit
            //   Layer 2 (MIDDLE): Independent 3D Wooden Stamp (in front of hind legs & lower torso!)
            //   Layer 3 (FRONT):  Connected Front Legs/Paws gripping the wooden knob + Head/Expression
            // =========================================================================

            // Layer 1 (BEHIND Wooden Stamp):
            StampPuppyBehindLayer(
                tier = request.tier,
                character = request.character,
                gait = gait,
                isGallopPhase = isGallopPhase,
                isFacingBack = isFacingBack,
                puppyAlphaProvider = { puppyAlpha.value },
                puppyTxDpProvider = { puppyTxDp.value },
                puppyTyDpProvider = { puppyTyDp.value },
                puppyScaleProvider = { puppyScale.value },
                turnFlipScaleXProvider = { turnFlipScaleX.value },
                staggerTiltProvider = { staggerTiltDeg.value },
                gallopProgressProvider = { puppyGallopProgress.value },
                hoistProgressProvider = { puppyHoistProgress.value.coerceIn(0f, 1f) },
                pressSquishProvider = { pressSquish.value },
                puppyMomentumProvider = { puppyMomentum.value },
                walkCycleProvider = { puppyWalkCycle.value },
                stampTxDpProvider = { stampTxDp.value },
                stampTyDpProvider = { stampTyDp.value },
                stampScaleProvider = { stampScale.value },
                stampPitchProvider = { stampPitch.value.coerceIn(0f, 1f) },
                stampTipProgressProvider = { stampTipProgress.value.coerceIn(0f, 1f) },
                modifier = Modifier
                    .requiredSize(width = 640.dp, height = 820.dp)
                    .graphicsLayer {
                        alpha = puppyAlpha.value
                        translationX = targetOffsetFromCardCenter.x
                        translationY = targetOffsetFromCardCenter.y
                    }
            )

            // Layer 2 (MIDDLE): Independent 3D Wooden Stamp
            // Rests centered above the dotted circle (`0, -112dp`), sits IN FRONT OF the puppy's lower
            // torso & braced hind legs during hoist/slam, then tumbles & rolls aside!
            IndependentWoodenStamp(
                inkColor = inkColor,
                visibleProvider = { stampAlpha.value > 0.01f },
                pitchProvider = { stampPitch.value.coerceIn(0f, 1f) },
                pressSquishProvider = { pressSquish.value },
                tipProgressProvider = { stampTipProgress.value.coerceIn(0f, 1f) },
                rollRadProvider = { stampRollRad.value },
                modifier = Modifier
                    .requiredSize(width = 640.dp, height = 820.dp)
                    .graphicsLayer {
                        val sa = stampAlpha.value
                        alpha = sa
                        if (sa <= 0.01f) return@graphicsLayer
                        val scale = stampScale.value
                        val squish = pressSquish.value
                        scaleX = scale
                        scaleY = scale * (1f - squish * 0.024f)
                        translationX = targetOffsetFromCardCenter.x + stampTxDp.value.dp.toPx()
                        translationY = targetOffsetFromCardCenter.y + stampTyDp.value.dp.toPx() + squish * 3f
                        rotationZ = stampRollTiltDeg.value
                    }
            )

            // Layer 3 (FRONT — IN FRONT OF Wooden Stamp):
            // Connected front legs gripping the wooden knob + unobstructed head & 5 expressions,
            // AND the 100% unobstructed back-view puppy + 5-tier emotional exit!
            StampPuppyFrontLayer(
                tier = request.tier,
                character = request.character,
                gait = gait,
                isGallopPhase = isGallopPhase,
                isFacingBack = isFacingBack,
                puppyAlphaProvider = { puppyAlpha.value },
                puppyTxDpProvider = { puppyTxDp.value },
                puppyTyDpProvider = { puppyTyDp.value },
                puppyScaleProvider = { puppyScale.value },
                turnFlipScaleXProvider = { turnFlipScaleX.value },
                staggerTiltProvider = { staggerTiltDeg.value },
                hoistProgressProvider = { puppyHoistProgress.value.coerceIn(0f, 1f) },
                pressSquishProvider = { pressSquish.value },
                puppyMomentumProvider = { puppyMomentum.value },
                walkCycleProvider = { puppyWalkCycle.value },
                walkActiveProvider = { puppyWalkActive.value },
                tailStrikeProvider = { tailStrikeProgress.value },
                hindKickProvider = { hindKickProgress.value },
                tailStrikeFlashProvider = { tailStrikeFlash.value },
                stampTxDpProvider = { stampTxDp.value },
                stampTyDpProvider = { stampTyDp.value },
                stampScaleProvider = { stampScale.value },
                stampPitchProvider = { stampPitch.value.coerceIn(0f, 1f) },
                stampTipProgressProvider = { stampTipProgress.value.coerceIn(0f, 1f) },
                modifier = Modifier
                    .requiredSize(width = 640.dp, height = 820.dp)
                    .graphicsLayer {
                        alpha = puppyAlpha.value
                        translationX = targetOffsetFromCardCenter.x
                        translationY = targetOffsetFromCardCenter.y
                    }
            )
        }

        // Clear touch-to-return prompt shown once all stamping / dog-chew motions finish
        if (canSkip && activeBreakPrompt == null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.50f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 72.dp, start = 20.dp, end = 20.dp)
                    .graphicsLayer { alpha = dismissHintAlpha.value }
            ) {
                Text(
                    text = "화면을 터치하면 캘린더로 돌아가요",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                )
            }
        }

        // Streak Protection Dialog triggered right before the dying flame extinguishes!
        activeBreakPrompt?.let { prompt ->
            StreakProtectionConfirmDialog(
                state = prompt,
                character = request.character,
                onConfirmProtect = { source ->
                    val applied = if (latestResolveProtection != null) {
                        latestResolveProtection!!.invoke(prompt, true)
                    } else {
                        source
                    }
                    activeBreakPrompt = null
                    breakDecisionDeferred?.complete(applied)
                },
                onDeclineBreak = {
                    latestResolveProtection?.invoke(prompt, false)
                    activeBreakPrompt = null
                    breakDecisionDeferred?.complete(null)
                }
            )
        }
    }
}
