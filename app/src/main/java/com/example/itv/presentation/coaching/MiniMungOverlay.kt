package com.example.itv.presentation.coaching

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.example.itv.R
import com.example.itv.composition.sleepConfirmationService
import com.example.itv.data.local.ItvDatabase
import com.example.itv.domain.coaching.HudMetricTone
import com.example.itv.domain.coaching.HudRiskGaugeTier
import com.example.itv.domain.coaching.HudTodayUsageSnapshot
import com.example.itv.domain.coaching.HudUsageSummaryPolicy
import com.example.itv.domain.jev.JevSettings
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.records.SleepSummaryPolicy
import com.example.itv.domain.records.calculateDailyHourlyBreakdowns
import com.example.itv.infrastructure.coaching.UserCoachingSettingsStore
import com.example.itv.infrastructure.jev.JevObservationHub
import com.example.itv.infrastructure.observation.GeneralAppTracker
import com.example.itv.infrastructure.observation.InferredAppCategory
import com.example.itv.infrastructure.observation.SessionAppCategory
import com.example.itv.infrastructure.observation.SessionCategoryTracker
import com.example.itv.infrastructure.observation.accessibility.WritingGuard
import com.example.itv.infrastructure.records.AndroidRecordSource
import com.example.itv.infrastructure.reward.CalendarRewardStore
import com.example.itv.infrastructure.storage.AccountDataBoundaryStore
import com.example.itv.infrastructure.storage.CalendarHealthLoader
import com.example.itv.infrastructure.storage.MonthlyUsageArchiveStore
import com.example.itv.infrastructure.storage.shortform.ShortformPersonalStatsStore
import com.example.itv.infrastructure.theme.UserThemeStore
import com.example.itv.presentation.components.PuppyMood
import com.example.itv.presentation.usage.DailyStampPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * 사용자용 플로팅 동반자 위젯 **"미니 멍"** (MungMate).
 *
 * - 축소 상태: 외곽 3색 테두리·상태 점 없이, 연속 사용 피로도(A안)에 맞춰
 *   표정과 원형 배경 톤이 통일된 강아지 얼굴 아이콘을 표시합니다.
 * - 드래그 후 손을 떼면 가까운 좌/우 가장자리에 부드럽게 붙습니다 (엣지 스냅).
 * - 펼침 상태: MungMate 라이트/다크 테마와 어우러지는 따뜻한 미니 카드에
 *   강아지 말풍선 · 기준선 비교 3열 요약(오늘 휴대폰 · 오늘 숏폼 · 간밤 수면/권장 취침) ·
 *   사용량·취침 위험도 게이지 · '앱 열기' 작은 버튼을 제공합니다.
 */
@SuppressLint("StaticFieldLeak")
object MiniMungOverlay {

    private const val COLLAPSED_ICON_DP = 52
    private const val EXPANDED_CARD_WIDTH_DP = 312
    private const val EDGE_SNAP_MARGIN_DP = 8
    private const val EDGE_SNAP_DURATION_MS = 220L
    private const val TODAY_REFRESH_INTERVAL_MS = 30_000L

    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var collapsedView: FrameLayout? = null
    private var expandedView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var scope: CoroutineScope? = null
    private var edgeSnapAnimator: ValueAnimator? = null

    private var collapsedIconImageView: ImageView? = null
    private var collapsedIconBgDrawable: GradientDrawable? = null
    private var miniIconImageView: ImageView? = null

    // Theme-reactive drawables & views
    private var expandedCardBgDrawable: GradientDrawable? = null
    private var speechBubbleBgDrawable: GradientDrawable? = null
    private var metricsBoxBgDrawable: GradientDrawable? = null
    private var metricDivider1: View? = null
    private var metricDivider2: View? = null
    private var shrinkBtnBgDrawable: GradientDrawable? = null
    private var shrinkBtnText: TextView? = null
    private var closeBtnText: TextView? = null
    private var openAppBtnBgDrawable: GradientDrawable? = null
    private var openAppBtnText: TextView? = null

    private var headerTitleText: TextView? = null
    private var speechBubbleText: TextView? = null

    private var phoneLabelText: TextView? = null
    private var phoneValueText: TextView? = null
    private var phoneSubText: TextView? = null

    private var shortformLabelText: TextView? = null
    private var shortformValueText: TextView? = null
    private var shortformSubText: TextView? = null

    private var thirdSlotLabelText: TextView? = null
    private var thirdSlotValueText: TextView? = null
    private var thirdSlotSubText: TextView? = null

    private var gaugeTitleText: TextView? = null
    private var sessionCaptionText: TextView? = null
    private var gaugeTrackBgDrawable: GradientDrawable? = null
    private var gaugeFillView: View? = null
    private var gaugeFillBgDrawable: GradientDrawable? = null
    private var gaugeRemainView: View? = null
    private var footerHintText: TextView? = null

    private var lastAppliedIconKey: String? = null
    private var lastAppliedThemeKey: String? = null
    private var lastAppliedGaugeFractionMilli: Int = -1
    private var lastAppliedGaugeFillColor: Int? = null
    private var lastOutsideObserveElapsed: Long = 0L
    private var outsideTouchWatchEnabled: Boolean = true
    @Volatile private var dormantOwnAppRendered: Boolean = false
    private var lastAppContext: Context? = null
    private var cachedPowerManager: PowerManager? = null
    private var cachedKeyguardManager: KeyguardManager? = null

    private var cachedTodaySnapshot: HudTodayUsageSnapshot = HudTodayUsageSnapshot()
    private var cachedTodaySnapshotDate: LocalDate? = null
    private var cachedTodayLoadedAtElapsed: Long = 0L
    private var cachedTodayBaseSessionPhysMs: Long = 0L
    private var cachedTodayBaseSessionSfMs: Long = 0L
    private var todayRefreshInFlight: Boolean = false

    var isShowing: Boolean = false
        private set

    var isExpanded: Boolean = false
        private set

    var isSleeping: Boolean = false
        private set

    var currentMood: PuppyMood = PuppyMood.BRIGHT
        private set

    fun notifyOwnAppExited() {
        dormantOwnAppRendered = false
        val appCtx = lastAppContext ?: return
        if (!isShowing) return
        scope?.launch {
            if (isShowing) {
                renderOverlay(appCtx)
            }
        }
    }

    private fun TextView?.setTextIfChanged(newText: CharSequence) {
        if ((this != null) && (this.text?.toString() != newText.toString())) {
            this.text = newText
        }
    }

    private fun TextView?.setTextColorIfChanged(color: Int) {
        if ((this != null) && (this.currentTextColor != color)) {
            this.setTextColor(color)
        }
    }

    fun isOverlayPermissionGranted(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun isAccessibilityPermissionGranted(context: Context): Boolean =
        LongformDiagnosticHud.isAccessibilityPermissionGranted(context)

    fun hasRequiredPermissions(context: Context): Boolean =
        isOverlayPermissionGranted(context) && isAccessibilityPermissionGranted(context)

    fun hideIfPermissionsRevoked(context: Context): Boolean {
        if (isShowing && !hasRequiredPermissions(context)) {
            hide()
            return true
        }
        return false
    }

    fun setSleepingState(sleeping: Boolean) {
        isSleeping = sleeping
        lastAppliedIconKey = null
        lastAppliedThemeKey = null
        if (sleeping) {
            collapsedIconBgDrawable?.setColor("#EFE9FE".toColorInt())
            collapsedIconImageView?.setImageResource(R.drawable.itv_motion_sleep)
            miniIconImageView?.setImageResource(R.drawable.itv_motion_sleep)
            lastAppliedIconKey = "SLEEP"
        }
        val ctx = rootContainer?.context?.applicationContext
        if ((ctx != null) && isShowing) {
            renderOverlay(ctx)
        }
    }

    private fun cancelEdgeSnap() {
        edgeSnapAnimator?.cancel()
        edgeSnapAnimator = null
    }

    private fun snapCollapsedToNearestEdge(appCtx: Context, animate: Boolean) {
        val wm = windowManager ?: return
        val root = rootContainer ?: return
        val params = layoutParams ?: return
        if (isExpanded) return

        val dp = appCtx.resources.displayMetrics.density
        val metrics = appCtx.resources.displayMetrics
        val iconPx = root.width.takeIf { it > 0 } ?: (COLLAPSED_ICON_DP * dp).toInt()
        val marginPx = (EDGE_SNAP_MARGIN_DP * dp).toInt()
        val maxX = (metrics.widthPixels - iconPx - marginPx).coerceAtLeast(marginPx)
        val centerX = params.x + iconPx / 2
        val targetX = if (centerX <= metrics.widthPixels / 2) marginPx else maxX

        cancelEdgeSnap()
        if (!animate || params.x == targetX) {
            params.x = targetX
            runCatching { wm.updateViewLayout(root, params) }
            return
        }

        edgeSnapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = EDGE_SNAP_DURATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (!isShowing || isExpanded) {
                    anim.cancel()
                    return@addUpdateListener
                }
                val curRoot = rootContainer ?: return@addUpdateListener
                val curParams = layoutParams ?: return@addUpdateListener
                curParams.x = anim.animatedValue as Int
                runCatching { wm.updateViewLayout(curRoot, curParams) }
            }
            start()
        }
    }

    private fun openMainApp(appCtx: Context) {
        setExpanded(appCtx, expand = false)
        if (WritingGuard.inAppForeground) return
        val intent = appCtx.packageManager.getLaunchIntentForPackage(appCtx.packageName)?.apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        } ?: return
        runCatching { appCtx.startActivity(intent) }
    }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    fun show(context: Context): Boolean {
        if (!hasRequiredPermissions(context)) {
            if (isShowing) hide()
            return false
        }
        if (isShowing) return true
        // 테스트용 진단 HUD가 떠 있다면 겹치지 않게 정리
        if (LongformDiagnosticHud.isShowing) {
            LongformDiagnosticHud.hide()
        }

        val appCtx = context.applicationContext
        val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
        windowManager = wm
        cachedPowerManager = appCtx.getSystemService(PowerManager::class.java)
        cachedKeyguardManager = appCtx.getSystemService(KeyguardManager::class.java)
        lastAppliedThemeKey = null
        lastAppliedGaugeFractionMilli = -1
        lastAppliedGaugeFillColor = null
        lastOutsideObserveElapsed = 0L

        val dp = appCtx.resources.displayMetrics.density
        fun Int.dp(): Int = (this * dp).toInt()

        val root = FrameLayout(appCtx).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            background = null
            elevation = 0f
        }

        // =========================================================================
        // 1. 축소 모드: 외곽 3색 테두리·상태 점 없이 강아지 표정(컨디션)과 통일된 원형 아이콘
        // =========================================================================
        val iconCircleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (isSleeping) "#EFE9FE".toColorInt() else "#E6F8ED".toColorInt())
        }
        collapsedIconBgDrawable = iconCircleBg

        val iconBox = FrameLayout(appCtx).apply {
            layoutParams = FrameLayout.LayoutParams(COLLAPSED_ICON_DP.dp(), COLLAPSED_ICON_DP.dp())
            background = iconCircleBg
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            elevation = 5f * dp
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                outlineAmbientShadowColor = Color.argb(65, 22, 34, 28)
                outlineSpotShadowColor = Color.argb(85, 22, 34, 28)
            }
        }

        val initialMood = resolveCurrentFatigueMood()
        currentMood = initialMood
        val iconImage = ImageView(appCtx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER,
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            if (isSleeping) {
                setImageResource(R.drawable.itv_motion_sleep)
                lastAppliedIconKey = "SLEEP"
            } else {
                setImageBitmap(HudPuppyFaceRenderer.getFaceBitmap(appCtx, initialMood))
                lastAppliedIconKey = "MOOD_${initialMood.name}"
            }
        }
        collapsedIconImageView = iconImage
        iconBox.addView(iconImage)
        collapsedView = iconBox

        // =========================================================================
        // 2. 펼침 모드: MungMate 따뜻한 미니 카드 (라이트/다크 테마 자동 연동)
        // =========================================================================
        val cardBg = GradientDrawable().apply {
            setColor("#FAFBF9F4".toColorInt())
            cornerRadius = 20f * dp
            setStroke((1.4f * dp).toInt().coerceAtLeast(1), "#4D2D6A4F".toColorInt())
        }
        expandedCardBgDrawable = cardBg

        val card = LinearLayout(appCtx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                EXPANDED_CARD_WIDTH_DP.dp(),
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
            setPadding(13.dp(), 11.dp(), 13.dp(), 11.dp())
            background = cardBg
            elevation = 10f * dp
            visibility = View.GONE
        }

        // 2-1. 헤더: 미니 강아지 얼굴 + 상태 타이틀 + [작게] + [✕]
        val header = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val miniIcon = ImageView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(24.dp(), 24.dp()).apply {
                rightMargin = 7.dp()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor("#E6F8ED".toColorInt())
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            scaleType = ImageView.ScaleType.CENTER_CROP
            if (isSleeping) {
                setImageResource(R.drawable.itv_motion_sleep)
            } else {
                setImageBitmap(HudPuppyFaceRenderer.getFaceBitmap(appCtx, initialMood))
            }
        }
        miniIconImageView = miniIcon

        headerTitleText = TextView(appCtx).apply {
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor("#1B4332".toColorInt())
            text = "미니 멍 · 아주 여유로워요"
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val shrinkBg = GradientDrawable().apply {
            setColor("#1F2D6A4F".toColorInt())
            cornerRadius = 9f * dp
        }
        shrinkBtnBgDrawable = shrinkBg
        val shrinkBtn = TextView(appCtx).apply {
            text = "작게"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor("#2D6A4F".toColorInt())
            setPadding(8.dp(), 3.dp(), 8.dp(), 3.dp())
            background = shrinkBg
            setOnClickListener { setExpanded(appCtx, expand = false) }
        }
        shrinkBtnText = shrinkBtn

        val closeBtn = TextView(appCtx).apply {
            text = " ✕ "
            textSize = 13f
            setTextColor("#7A7065".toColorInt())
            setPadding(6.dp(), 2.dp(), 2.dp(), 2.dp())
            setOnClickListener { hide() }
        }
        closeBtnText = closeBtn

        header.addView(miniIcon)
        header.addView(headerTitleText)
        header.addView(shrinkBtn)
        header.addView(closeBtn)
        card.addView(header)

        // 2-2. 강아지 말풍선 (회복 힌트 · 따뜻한 한마디)
        val bubbleBg = GradientDrawable().apply {
            setColor("#EAF7EE".toColorInt())
            cornerRadius = 12f * dp
        }
        speechBubbleBgDrawable = bubbleBg

        speechBubbleText = TextView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = 7.dp()
            }
            background = bubbleBg
            setPadding(10.dp(), 7.dp(), 10.dp(), 7.dp())
            textSize = 11.2f
            setLineSpacing(0f, 1.16f)
            setTextColor("#1F3A2B".toColorInt())
            text = "오늘 흐름 정말 좋아요! 이대로 차분하게 이어가 볼까요?"
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        card.addView(speechBubbleText)

        // 2-3. 3열 요약 박스: 오늘 휴대폰 · 오늘 숏폼 · 간밤 수면(밤에는 권장 취침)
        val metricsBg = GradientDrawable().apply {
            setColor("#F2EFE7".toColorInt())
            cornerRadius = 13f * dp
            setStroke(1.dp(), "#E4DDD0".toColorInt())
        }
        metricsBoxBgDrawable = metricsBg

        val metricsRow = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = 8.dp()
            }
            setPadding(4.dp(), 8.dp(), 4.dp(), 8.dp())
            background = metricsBg
        }

        data class MetricViews(
            val container: LinearLayout,
            val label: TextView,
            val value: TextView,
            val sub: TextView,
        )

        fun buildMetricColumn(defaultLabel: String): MetricViews {
            val col = LinearLayout(appCtx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setPadding(3.dp(), 0, 3.dp(), 0)
            }
            val labelView = TextView(appCtx).apply {
                text = defaultLabel
                textSize = 9.5f
                setTextColor("#6F665C".toColorInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val valueView = TextView(appCtx).apply {
                text = "집계 중"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor("#241E19".toColorInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, 2.dp(), 0, 1.dp())
            }
            val subView = TextView(appCtx).apply {
                text = "불러오는 중"
                textSize = 9f
                setTextColor("#6F665C".toColorInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            col.addView(labelView)
            col.addView(valueView)
            col.addView(subView)
            return MetricViews(col, labelView, valueView, subView)
        }

        fun buildMetricDivider(): View = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(1.dp(), 36.dp())
            setBackgroundColor("#DFD8CA".toColorInt())
        }

        val phoneViews = buildMetricColumn("오늘 휴대폰")
        val shortformViews = buildMetricColumn("오늘 숏폼")
        val thirdViews = buildMetricColumn("간밤 수면")
        phoneLabelText = phoneViews.label
        phoneValueText = phoneViews.value
        phoneSubText = phoneViews.sub
        shortformLabelText = shortformViews.label
        shortformValueText = shortformViews.value
        shortformSubText = shortformViews.sub
        thirdSlotLabelText = thirdViews.label
        thirdSlotValueText = thirdViews.value
        thirdSlotSubText = thirdViews.sub

        val div1 = buildMetricDivider()
        val div2 = buildMetricDivider()
        metricDivider1 = div1
        metricDivider2 = div2

        metricsRow.addView(phoneViews.container)
        metricsRow.addView(div1)
        metricsRow.addView(shortformViews.container)
        metricsRow.addView(div2)
        metricsRow.addView(thirdViews.container)
        card.addView(metricsRow)

        // 2-4. 사용량·취침 대비 위험도 게이지 (개입 카운트다운/퍼센트 미노출)
        val gaugeHeaderRow = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = 9.dp()
            }
        }

        gaugeTitleText = TextView(appCtx).apply {
            text = "오늘 위험도 · 낮음"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor("#2D6A4F".toColorInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 6.dp()
            }
        }

        sessionCaptionText = TextView(appCtx).apply {
            text = "쉬어가는 중"
            textSize = 9.8f
            setTextColor("#6F665C".toColorInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        gaugeHeaderRow.addView(gaugeTitleText)
        gaugeHeaderRow.addView(sessionCaptionText)
        card.addView(gaugeHeaderRow)

        val trackBg = GradientDrawable().apply {
            setColor("#E5DFD4".toColorInt())
            cornerRadius = 99f * dp
        }
        gaugeTrackBgDrawable = trackBg

        val gaugeTrack = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                7.dp(),
            ).apply {
                topMargin = 5.dp()
            }
            background = trackBg
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }

        val fillBg = GradientDrawable().apply {
            setColor("#34B368".toColorInt())
            cornerRadius = 99f * dp
        }
        gaugeFillBgDrawable = fillBg

        val fillView = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.15f)
            background = fillBg
        }
        val remainView = View(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.85f)
        }
        gaugeFillView = fillView
        gaugeRemainView = remainView
        gaugeTrack.addView(fillView)
        gaugeTrack.addView(remainView)
        card.addView(gaugeTrack)

        // 2-5. 하단 회복 힌트 + '앱 열기' 작은 버튼
        val footerRow = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = 8.dp()
            }
        }

        footerHintText = TextView(appCtx).apply {
            text = "MungMate에서 오늘의 상세 리포트를 볼 수 있어요"
            textSize = 9.8f
            setTextColor("#7A7065".toColorInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 8.dp()
            }
        }

        val openBtnBg = GradientDrawable().apply {
            setColor("#2D6A4F".toColorInt())
            cornerRadius = 10f * dp
        }
        openAppBtnBgDrawable = openBtnBg

        val openAppBtn = TextView(appCtx).apply {
            text = "앱 열기"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
            background = openBtnBg
            setOnClickListener { openMainApp(appCtx) }
        }
        openAppBtnText = openAppBtn

        footerRow.addView(footerHintText)
        footerRow.addView(openAppBtn)
        card.addView(footerRow)

        expandedView = card

        root.addView(iconBox)
        root.addView(card)

        isExpanded = false
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = EDGE_SNAP_MARGIN_DP.dp()
            y = 128.dp()
        }
        layoutParams = params

        val touchSlopPx = 8.dp()
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        val dragAndTapListener = View.OnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> {
                    val fg = JevObservationHub.foregroundPackage
                    if (fg.isNullOrBlank() || fg == appCtx.packageName) {
                        return@OnTouchListener false
                    }
                    GeneralAppTracker.onUserInteraction()
                    val now = SystemClock.elapsedRealtime()
                    val isGame = GeneralAppTracker.snapshot.value.category == InferredAppCategory.GAME
                    if ((isGame || isExpanded) && (now - lastOutsideObserveElapsed >= 500L)) {
                        lastOutsideObserveElapsed = now
                        GeneralAppTracker.onObserve(appCtx, fg)
                        renderOverlay(appCtx)
                    }
                    false
                }
                MotionEvent.ACTION_DOWN -> {
                    cancelEdgeSnap()
                    GeneralAppTracker.notifyHudInteraction()
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    GeneralAppTracker.notifyHudInteraction()
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > touchSlopPx || abs(dy) > touchSlopPx) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val metrics = appCtx.resources.displayMetrics
                        val viewW = root.width.takeIf { it > 0 } ?: COLLAPSED_ICON_DP.dp()
                        val viewH = root.height.takeIf { it > 0 } ?: COLLAPSED_ICON_DP.dp()
                        val nextX = (initialX + dx).coerceIn(0, (metrics.widthPixels - viewW).coerceAtLeast(0))
                        val nextY = (initialY + dy).coerceIn(24.dp(), (metrics.heightPixels - viewH - 24.dp()).coerceAtLeast(24.dp()))
                        if (nextX != params.x || nextY != params.y) {
                            params.x = nextX
                            params.y = nextY
                            runCatching { wm.updateViewLayout(root, params) }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    GeneralAppTracker.notifyHudInteraction()
                    if (!isDragging) {
                        setExpanded(appCtx, expand = !isExpanded)
                    } else if (!isExpanded) {
                        snapCollapsedToNearestEdge(appCtx, animate = true)
                    }
                    true
                }
                else -> false
            }
        }

        root.setOnTouchListener(dragAndTapListener)
        iconBox.setOnTouchListener(dragAndTapListener)
        card.setOnTouchListener(dragAndTapListener)

        try {
            GeneralAppTracker.notifyHudInteraction()
            wm.addView(root, params)
            rootContainer = root
            isShowing = true
        } catch (_: Exception) {
            return false
        }

        outsideTouchWatchEnabled = true
        dormantOwnAppRendered = false
        lastAppContext = appCtx
        scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        scope?.launch {
            while (isActive) {
                if (!hasRequiredPermissions(appCtx)) {
                    hide()
                    break
                }
                val inOwnApp = WritingGuard.inAppForeground ||
                    (JevObservationHub.foregroundPackage == appCtx.packageName)
                val shouldWatchOutside = !inOwnApp
                if (outsideTouchWatchEnabled != shouldWatchOutside) {
                    outsideTouchWatchEnabled = shouldWatchOutside
                    val curParams = layoutParams
                    val curRoot = rootContainer
                    val curWm = windowManager
                    if (curParams != null && curRoot != null && curWm != null) {
                        curParams.flags = if (shouldWatchOutside) {
                            curParams.flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        } else {
                            curParams.flags and WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH.inv()
                        }
                        runCatching { curWm.updateViewLayout(curRoot, curParams) }
                    }
                }
                if (inOwnApp && !isExpanded) {
                    if (!dormantOwnAppRendered) {
                        renderOverlay(appCtx)
                        dormantOwnAppRendered = true
                    }
                } else {
                    dormantOwnAppRendered = false
                    if (isExpanded) {
                        maybeRefreshTodaySummary(appCtx, force = false)
                    }
                    renderOverlay(appCtx)
                }
                val intervalMs = when {
                    inOwnApp && !isExpanded -> 10_000L
                    inOwnApp && isExpanded -> 1500L
                    isExpanded -> 500L
                    else -> 1000L
                }
                delay(intervalMs)
            }
        }

        return true
    }

    fun setExpanded(context: Context, expand: Boolean) {
        if (!isShowing) return
        cancelEdgeSnap()
        GeneralAppTracker.notifyHudInteraction()
        isExpanded = expand
        val appCtx = context.applicationContext
        val dp = appCtx.resources.displayMetrics.density
        fun Int.dp(): Int = (this * dp).toInt()

        collapsedView?.visibility = if (expand) View.GONE else View.VISIBLE
        expandedView?.visibility = if (expand) View.VISIBLE else View.GONE

        val wm = windowManager
        val root = rootContainer
        val params = layoutParams
        if (wm != null && root != null && params != null) {
            val metrics = appCtx.resources.displayMetrics
            if (expand) {
                val targetWidth = EXPANDED_CARD_WIDTH_DP.dp()
                params.x = params.x.coerceIn(
                    EDGE_SNAP_MARGIN_DP.dp(),
                    (metrics.widthPixels - targetWidth - EDGE_SNAP_MARGIN_DP.dp()).coerceAtLeast(EDGE_SNAP_MARGIN_DP.dp()),
                )
                params.y = params.y.coerceIn(
                    24.dp(),
                    (metrics.heightPixels - 240.dp()).coerceAtLeast(24.dp()),
                )
                runCatching { wm.updateViewLayout(root, params) }
            } else {
                snapCollapsedToNearestEdge(appCtx, animate = false)
            }
        }

        if (expand) {
            dormantOwnAppRendered = false
            seedTodaySummaryFromMemoryCache(appCtx)
            maybeRefreshTodaySummary(appCtx, force = true)
            renderOverlay(appCtx)
        }
    }

    private fun resolveCurrentFatigueMood(): PuppyMood {
        val totalPhysMs = SessionCategoryTracker.getTotalPhysicalMs()
        val activeCats = SessionCategoryTracker.getActiveCategories()
        val nowTime = LocalTime.now()
        val nowMinuteOfDay = nowTime.hour * 60 + nowTime.minute
        val minutesUntilBedtime = cachedTodaySnapshot.recommendedBedtimeMinuteOfDay?.let { bedMin ->
            HudUsageSummaryPolicy.signedMinutesUntilBedtime(nowMinuteOfDay, bedMin)
        }
        return HudUsageSummaryPolicy.resolveFatigueMood(
            sessionPhysicalMs = totalPhysMs,
            activeSessionCategories = activeCats,
            hourOfDay = nowTime.hour,
            minutesUntilBedtime = minutesUntilBedtime,
        )
    }

    private fun seedTodaySummaryFromMemoryCache(appCtx: Context) {
        val today = LocalDate.now()
        if (cachedTodaySnapshotDate == today && cachedTodaySnapshot.hasLoaded) return
        val yesterday = today.minusDays(1)
        val stampedDates = DailyStampPrefs.getStampedDates(appCtx)
        val todayBundle = CalendarHealthLoader.getCachedMonth(
            viewMonth = YearMonth.from(today),
            today = today,
            stampedDates = stampedDates,
            maxAgeMs = 15L * 60L * 1000L,
        )
        val yesterdayBundle = if (YearMonth.from(yesterday) == YearMonth.from(today)) {
            todayBundle
        } else {
            CalendarHealthLoader.getCachedMonth(
                viewMonth = YearMonth.from(yesterday),
                today = today,
                stampedDates = stampedDates,
                maxAgeMs = 15L * 60L * 1000L,
            )
        }
        val todayFacts = todayBundle?.facts?.get(today)
        val yesterdayFacts = yesterdayBundle?.facts?.get(yesterday)
        if (todayFacts != null || yesterdayFacts != null) {
            val yTier = yesterdayBundle?.assessments?.get(yesterday)?.tier
            val yPending = yTier != null &&
                yTier != DailyHealthTier.NO_DATA &&
                yTier != DailyHealthTier.IN_PROGRESS &&
                yesterday.toString() !in stampedDates
            val adaptiveBedMin = todayBundle?.weeklySleepProfile?.let { profile ->
                SleepSummaryPolicy.getAdaptiveBedtimeTarget(
                    weeklyProfile = profile,
                    now = ZonedDateTime.now(),
                ).recommendedStartMinuteOfDay
            }
            cachedTodaySnapshot = HudTodayUsageSnapshot(
                totalPhoneMs = todayFacts?.totalPhoneMs ?: 0L,
                shortformMs = todayFacts?.shortformMs ?: 0L,
                lastNightSleepMinutes = yesterdayFacts?.sleepDurationMinutes,
                recommendedBedtimeMinuteOfDay = adaptiveBedMin,
                hasLoaded = true,
                isYesterdayStampPending = yPending,
            )
            cachedTodaySnapshotDate = today
            cachedTodayBaseSessionPhysMs = SessionCategoryTracker.getTotalPhysicalMs()
            cachedTodayBaseSessionSfMs = currentSessionShortformMs()
        }
    }

    private fun currentSessionShortformMs(): Long =
        SessionCategoryTracker.getCategoryMs(SessionAppCategory.YOUTUBE_SHORTS) +
            SessionCategoryTracker.getCategoryMs(SessionAppCategory.INSTA_REELS)

    private fun maybeRefreshTodaySummary(appCtx: Context, force: Boolean) {
        if (todayRefreshInFlight) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val today = LocalDate.now()
        val needsRefresh = force ||
            cachedTodaySnapshotDate != today ||
            !cachedTodaySnapshot.hasLoaded ||
            (nowElapsed - cachedTodayLoadedAtElapsed) >= TODAY_REFRESH_INTERVAL_MS
        if (!needsRefresh) return

        val activeScope = scope ?: return
        todayRefreshInFlight = true
        activeScope.launch {
            val basePhysAtStart = SessionCategoryTracker.getTotalPhysicalMs()
            val baseSfAtStart = currentSessionShortformMs()
            val loaded = runCatching {
                withContext(Dispatchers.IO) {
                    loadTodayUsageSnapshot(appCtx)
                }
            }.getOrNull()
            todayRefreshInFlight = false
            if (loaded != null) {
                cachedTodaySnapshot = loaded
                cachedTodaySnapshotDate = LocalDate.now()
                cachedTodayLoadedAtElapsed = SystemClock.elapsedRealtime()
                cachedTodayBaseSessionPhysMs = basePhysAtStart
                cachedTodayBaseSessionSfMs = baseSfAtStart
                if (isShowing && isExpanded) {
                    renderOverlay(appCtx)
                }
            }
        }
    }

    private suspend fun loadTodayUsageSnapshot(appCtx: Context): HudTodayUsageSnapshot {
        val zone = ZoneId.systemDefault()
        val nowZdt = ZonedDateTime.now(zone)
        val today = nowZdt.toLocalDate()
        val yesterday = today.minusDays(1)
        val todayKey = today.toString()
        val yesterdayKey = yesterday.toString()
        val nowWallMs = System.currentTimeMillis()
        val stampedDates = DailyStampPrefs.getStampedDates(appCtx)

        val todayBundle = CalendarHealthLoader.getCachedMonth(
            viewMonth = YearMonth.from(today),
            today = today,
            stampedDates = stampedDates,
            maxAgeMs = 15L * 60L * 1000L,
        )
        val yesterdayBundle = if (YearMonth.from(yesterday) == YearMonth.from(today)) {
            todayBundle
        } else {
            CalendarHealthLoader.getCachedMonth(
                viewMonth = YearMonth.from(yesterday),
                today = today,
                stampedDates = stampedDates,
                maxAgeMs = 15L * 60L * 1000L,
            )
        }

        val boundaryMs = AccountDataBoundaryStore.getFreshStartEpochMs(appCtx)
        val startWallMs = AccountDataBoundaryStore.clampStartWallMs(
            today.atStartOfDay(zone).toInstant().toEpochMilli(),
            boundaryMs,
        )

        val events = if (startWallMs < nowWallMs) {
            runCatching { AndroidRecordSource(appCtx).events(startWallMs, nowWallMs) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val sessionsSumMs = ShortformPersonalStatsStore.parsePhoneSessions(events)
            .asSequence()
            .filter { session -> session.date == today }
            .sumOf { session ->
                (minOf(session.endWallMs, nowWallMs) - maxOf(session.startWallMs, startWallMs)).coerceAtLeast(0L)
            }
        val breakdownMs = if (events.isNotEmpty()) {
            val hourly = calculateDailyHourlyBreakdowns(events, zone, startWallMs, nowWallMs)[today]
            ((hourly?.totalMinutes ?: 0.0) * 60_000.0).toLong()
        } else {
            0L
        }

        val db = ItvDatabase.get(appCtx)
        val sfRowsMs = runCatching {
            db.shortformDao().all("demo-guest")
                .asSequence()
                .filter { row -> row.localDate == todayKey }
                .sumOf { row -> row.durationMs }
        }.getOrDefault(0L)
        val sfSessionsMs = ShortformPersonalStatsStore.getStoredSessionsSnapshot(appCtx)
            .asSequence()
            .filter { session -> session.date == todayKey }
            .sumOf { session -> session.durationMs }

        val cachedTodayFacts = todayBundle?.facts?.get(today)
        val shortformMs = maxOf(
            sfRowsMs,
            sfSessionsMs,
            cachedTodayFacts?.shortformMs ?: 0L,
        )
        val totalPhoneMs = maxOf(
            breakdownMs,
            sessionsSumMs,
            cachedTodayFacts?.totalPhoneMs ?: 0L,
            shortformMs,
        )

        // 개인 평소 평균 (3일 이상 아카이브가 쌓이면 나만의 기준선 계산)
        val allRecords = MonthlyUsageArchiveStore.getAllDailyRecords(appCtx)
        val pastRecords = allRecords.values.filter { rec -> rec.date < todayKey }
        val phoneSamples = pastRecords.mapNotNull { rec -> rec.totalPhoneMs.takeIf { it > 0L } }
        val baselinePhoneDailyMs = phoneSamples.takeIf { it.size >= 3 }?.average()?.toLong()
        val sfSamples = pastRecords.mapNotNull { rec -> rec.shortformMs.takeIf { it > 0L } }
        val baselineShortformDailyMs = sfSamples.takeIf { it.size >= 3 }?.average()?.toLong()

        // 간밤 수면 (오늘 기상 기준)
        val sleepFromBundle = yesterdayBundle?.facts?.get(yesterday)?.sleepDurationMinutes
        val sleepFromArchive = if (sleepFromBundle == null) {
            allRecords[todayKey]?.sleepDurationMinutes
        } else {
            null
        }
        val sleepFromConfirm = if (sleepFromBundle == null && sleepFromArchive == null) {
            runCatching {
                val conf = sleepConfirmationService(appCtx).readDates(listOf(todayKey))[todayKey]
                if (conf?.choice == "SLEEP" && conf.startMs != null && conf.endMs != null && conf.endMs > conf.startMs) {
                    (conf.endMs - conf.startMs).toDouble() / 60_000.0
                } else {
                    null
                }
            }.getOrNull()
        } else {
            null
        }
        val lastNightSleepMinutes = sleepFromBundle ?: sleepFromArchive ?: sleepFromConfirm

        // 권장 취침 시각: 오늘 밤 1회 변경 > 기상 알람 자동 연동 > 직접 지정 > 수집된 수면 패턴 > 취침 목표 > 기본값
        val customBedtimeMinute = runCatching {
            val settings = UserCoachingSettingsStore(appCtx).loadSettings()
            if (settings.customBedtimeHour != null && settings.customBedtimeMinute != null) {
                settings.customBedtimeHour * 60 + settings.customBedtimeMinute
            } else {
                null
            }
        }.getOrNull()
        val bedtimeGoalMinute = runCatching {
            val goal = db.dao().goal("demo-guest", "BEDTIME")
            val detail = goal?.goalId?.let { db.dao().bedtimeGoal(it) }
            if (goal?.enabled == true && detail != null) detail.localMinuteOfDay else null
        }.getOrNull()
        val baseResolved = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.resolveBaseBedtimeTarget(
            weeklyProfile = todayBundle?.weeklySleepProfile,
            now = nowZdt,
            customBedtimeMinuteOfDay = customBedtimeMinute,
            bedtimeGoalMinuteOfDay = bedtimeGoalMinute,
        )
        val storedOverride = com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore
            .getActiveOverride(appCtx, nowZdt)
        val autoAlarmOverride = if (storedOverride == null &&
            com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.isAutoSyncAlarmEnabled(appCtx)
        ) {
            val alarmSnap = com.example.itv.infrastructure.sleep.SystemWakeAlarmReader.readAlarmSnapshot(
                context = appCtx,
                now = nowZdt,
                usualExpectedWakeHour = baseResolved.target.expectedWakeHour,
                usualExpectedWakeMinute = baseResolved.target.expectedWakeMinute,
            )
            com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.buildAutoAlarmOverride(
                evaluation = alarmSnap.evaluation,
                now = nowZdt,
                baselineExpectedWakeMinute = baseResolved.target.expectedWakeHour * 60 + baseResolved.target.expectedWakeMinute,
            )
        } else {
            null
        }
        val effectiveTarget = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy.applyOverrideToTarget(
            base = baseResolved.target,
            override = storedOverride ?: autoAlarmOverride,
            now = nowZdt,
        )
        val recommendedBedtimeMinuteOfDay = effectiveTarget.target.recommendedStartMinuteOfDay

        val yesterdayTier = yesterdayBundle?.assessments?.get(yesterday)?.tier
            ?: CalendarRewardStore.getSnapshot(appCtx).recentDayTiers[yesterday]
        val isYesterdayStampPending = yesterdayTier != null &&
            yesterdayTier != DailyHealthTier.NO_DATA &&
            yesterdayTier != DailyHealthTier.IN_PROGRESS &&
            yesterdayKey !in stampedDates

        return HudTodayUsageSnapshot(
            totalPhoneMs = totalPhoneMs,
            shortformMs = shortformMs,
            lastNightSleepMinutes = lastNightSleepMinutes,
            baselinePhoneDailyMs = baselinePhoneDailyMs,
            baselineShortformDailyMs = baselineShortformDailyMs,
            recommendedBedtimeMinuteOfDay = recommendedBedtimeMinuteOfDay,
            hasLoaded = true,
            isYesterdayStampPending = isYesterdayStampPending,
        )
    }

    private fun applyCardTheme(isDark: Boolean, mood: PuppyMood, sleeping: Boolean, density: Float) {
        val themeKey = "${isDark}_${mood.name}_$sleeping"
        if (lastAppliedThemeKey == themeKey) return
        lastAppliedThemeKey = themeKey

        val cardFill = if (isDark) "#F218211C".toColorInt() else "#FAFBF9F4".toColorInt()
        val accentRaw = if (sleeping) "#9B7BF7".toColorInt() else HudPuppyFaceRenderer.accentColorInt(mood)
        val borderColor = Color.argb(
            if (isDark) 135 else 115,
            Color.red(accentRaw),
            Color.green(accentRaw),
            Color.blue(accentRaw),
        )
        expandedCardBgDrawable?.setColor(cardFill)
        expandedCardBgDrawable?.setStroke((1.4f * density).toInt().coerceAtLeast(1), borderColor)

        val headerColor = if (isDark) {
            if (sleeping) "#C7B4FF".toColorInt() else accentRaw
        } else {
            when {
                sleeping -> "#5E3FBF".toColorInt()
                mood == PuppyMood.BRIGHT -> "#1B4332".toColorInt()
                mood == PuppyMood.SMILE -> "#0C5A7A".toColorInt()
                mood == PuppyMood.SAD -> "#4338A6".toColorInt()
                mood == PuppyMood.ANGRY -> "#B45309".toColorInt()
                else -> "#B91C1C".toColorInt()
            }
        }
        headerTitleText.setTextColorIfChanged(headerColor)

        val bubbleFill = if (isDark) {
            when {
                sleeping -> "#2B223C".toColorInt()
                mood == PuppyMood.BRIGHT -> "#1E3026".toColorInt()
                mood == PuppyMood.SMILE -> "#1B2C38".toColorInt()
                mood == PuppyMood.SAD -> "#24253B".toColorInt()
                mood == PuppyMood.ANGRY -> "#35261B".toColorInt()
                else -> "#361E22".toColorInt()
            }
        } else {
            when {
                sleeping -> "#F1ECFE".toColorInt()
                mood == PuppyMood.BRIGHT -> "#EAF7EE".toColorInt()
                mood == PuppyMood.SMILE -> "#E8F4FD".toColorInt()
                mood == PuppyMood.SAD -> "#EEEFFD".toColorInt()
                mood == PuppyMood.ANGRY -> "#FFF2E4".toColorInt()
                else -> "#FDECEB".toColorInt()
            }
        }
        val bubbleTextColor = if (isDark) "#E8F1EC".toColorInt() else "#26201A".toColorInt()
        speechBubbleBgDrawable?.setColor(bubbleFill)
        speechBubbleText.setTextColorIfChanged(bubbleTextColor)

        val insetFill = if (isDark) "#1F2B24".toColorInt() else "#F2EFE7".toColorInt()
        val insetStroke = if (isDark) "#2E3E35".toColorInt() else "#E3DCD0".toColorInt()
        val dividerColor = if (isDark) "#304137".toColorInt() else "#DED7C9".toColorInt()
        metricsBoxBgDrawable?.setColor(insetFill)
        metricsBoxBgDrawable?.setStroke((1f * density).toInt().coerceAtLeast(1), insetStroke)
        metricDivider1?.setBackgroundColor(dividerColor)
        metricDivider2?.setBackgroundColor(dividerColor)

        val labelMuted = if (isDark) "#9DB2A6".toColorInt() else "#6F665C".toColorInt()
        phoneLabelText.setTextColorIfChanged(labelMuted)
        shortformLabelText.setTextColorIfChanged(labelMuted)
        thirdSlotLabelText.setTextColorIfChanged(labelMuted)
        sessionCaptionText.setTextColorIfChanged(labelMuted)
        footerHintText.setTextColorIfChanged(if (isDark) "#8FA69A".toColorInt() else "#7B7166".toColorInt())

        val shrinkFill = if (isDark) "#2A48C774".toColorInt() else "#1F2D6A4F".toColorInt()
        val shrinkColor = if (isDark) "#B9F0CE".toColorInt() else "#2D6A4F".toColorInt()
        shrinkBtnBgDrawable?.setColor(shrinkFill)
        shrinkBtnText.setTextColorIfChanged(shrinkColor)
        closeBtnText.setTextColorIfChanged(if (isDark) "#98ABA0".toColorInt() else "#7B7166".toColorInt())

        gaugeTrackBgDrawable?.setColor(if (isDark) "#293830".toColorInt() else "#E4DDD1".toColorInt())

        openAppBtnBgDrawable?.setColor(if (isDark) "#357A58".toColorInt() else "#2D6A4F".toColorInt())
        openAppBtnText.setTextColorIfChanged(Color.WHITE)
    }

    private fun metricValueColor(tone: HudMetricTone, isDark: Boolean): Int = when (tone) {
        HudMetricTone.POSITIVE -> if (isDark) "#86E5B0".toColorInt() else "#1F5B3D".toColorInt()
        HudMetricTone.CAUTION -> if (isDark) "#FFD166".toColorInt() else "#B45309".toColorInt()
        HudMetricTone.SLEEP -> if (isDark) "#C4B5FD".toColorInt() else "#5B3EB8".toColorInt()
        HudMetricTone.NEUTRAL -> if (isDark) "#F2F8F4".toColorInt() else "#241E19".toColorInt()
    }

    private fun metricSubColor(tone: HudMetricTone, isDark: Boolean): Int = when (tone) {
        HudMetricTone.POSITIVE -> if (isDark) "#7CD6A3".toColorInt() else "#2D6A4F".toColorInt()
        HudMetricTone.CAUTION -> if (isDark) "#FBBF24".toColorInt() else "#B45309".toColorInt()
        HudMetricTone.SLEEP -> if (isDark) "#B8A6FA".toColorInt() else "#6346C4".toColorInt()
        HudMetricTone.NEUTRAL -> if (isDark) "#98ADA1".toColorInt() else "#72685D".toColorInt()
    }

    private fun gaugeColorFor(tier: HudRiskGaugeTier, sleeping: Boolean, isDark: Boolean): Int {
        if (sleeping) return if (isDark) "#B197FC".toColorInt() else "#7C5CE0".toColorInt()
        return when (tier) {
            HudRiskGaugeTier.RELAXED -> if (isDark) "#48C774".toColorInt() else "#2D8A56".toColorInt()
            HudRiskGaugeTier.MODERATE -> if (isDark) "#38BDF8".toColorInt() else "#0284C7".toColorInt()
            HudRiskGaugeTier.CAUTION -> if (isDark) "#FBBF24".toColorInt() else "#D97706".toColorInt()
            HudRiskGaugeTier.HIGH -> if (isDark) "#FB923C".toColorInt() else "#EA580C".toColorInt()
            HudRiskGaugeTier.REST_NEEDED -> if (isDark) "#F87171".toColorInt() else "#DC2626".toColorInt()
        }
    }

    private fun updateRiskGauge(fraction: Float, fillColor: Int) {
        val clamped = fraction.coerceIn(0.06f, 1.0f)
        val milli = (clamped * 1000f).toInt()
        if (lastAppliedGaugeFillColor != fillColor) {
            gaugeFillBgDrawable?.setColor(fillColor)
            lastAppliedGaugeFillColor = fillColor
        }
        if (lastAppliedGaugeFractionMilli != milli) {
            lastAppliedGaugeFractionMilli = milli
            val fillLp = gaugeFillView?.layoutParams as? LinearLayout.LayoutParams
            val remainLp = gaugeRemainView?.layoutParams as? LinearLayout.LayoutParams
            if (fillLp != null && remainLp != null) {
                fillLp.weight = clamped
                remainLp.weight = (1f - clamped).coerceAtLeast(0.001f)
                gaugeFillView?.layoutParams = fillLp
                gaugeRemainView?.layoutParams = remainLp
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun renderOverlay(appCtx: Context) {
        val fgPkg = JevObservationHub.foregroundPackage

        // 연속 사용 시간은 아이콘 접힘 상태에서도 끊김 없이 집계
        val pm = cachedPowerManager ?: appCtx.getSystemService(PowerManager::class.java).also { cachedPowerManager = it }
        val km = cachedKeyguardManager ?: appCtx.getSystemService(KeyguardManager::class.java).also { cachedKeyguardManager = it }
        val isUnlockedNow = (pm?.isInteractive == true) && (km?.isKeyguardLocked != true)
        val isOwnOrSystemPkg = fgPkg != null && (
            fgPkg == appCtx.packageName ||
            fgPkg.startsWith("com.team.itv") ||
            fgPkg.startsWith("com.example.itv") ||
            JevSettings.isLauncherPackage(fgPkg) ||
            JevSettings.isExcludedSystemPackage(fgPkg)
        )
        SessionCategoryTracker.observe(
            nowElapsed = SystemClock.elapsedRealtime(),
            isUnlocked = isUnlockedNow,
            fgPkg = fgPkg,
            paused = isUnlockedNow && isOwnOrSystemPkg,
        )

        // A안: 연속 사용 피로도 기반 5단계 표정 결정 (외곽 3색 테두리 없이 표정과 통일)
        val activeMood = resolveCurrentFatigueMood()
        currentMood = activeMood

        if (isSleeping) {
            if (lastAppliedIconKey != "SLEEP") {
                collapsedIconBgDrawable?.setColor("#EFE9FE".toColorInt())
                collapsedIconImageView?.setImageResource(R.drawable.itv_motion_sleep)
                miniIconImageView?.setImageResource(R.drawable.itv_motion_sleep)
                lastAppliedIconKey = "SLEEP"
            }
        } else {
            val key = "MOOD_${activeMood.name}"
            if (lastAppliedIconKey != key) {
                val faceBitmap = HudPuppyFaceRenderer.getFaceBitmap(appCtx, activeMood)
                collapsedIconImageView?.setImageBitmap(faceBitmap)
                miniIconImageView?.setImageBitmap(faceBitmap)
                lastAppliedIconKey = key
            }
        }

        if (!isExpanded) return

        val totalPhysMs = SessionCategoryTracker.getTotalPhysicalMs()
        val livePhysDelta = (totalPhysMs - cachedTodayBaseSessionPhysMs).coerceAtLeast(0L)
        val liveSfDelta = (currentSessionShortformMs() - cachedTodayBaseSessionSfMs).coerceAtLeast(0L)
        val liveTodaySnapshot = if (cachedTodaySnapshot.hasLoaded) {
            val updatedSf = cachedTodaySnapshot.shortformMs + liveSfDelta
            val updatedTotal = maxOf(cachedTodaySnapshot.totalPhoneMs + livePhysDelta, updatedSf)
            cachedTodaySnapshot.copy(
                totalPhoneMs = updatedTotal,
                shortformMs = updatedSf,
            )
        } else {
            cachedTodaySnapshot
        }

        val nowLocalTime = LocalTime.now()
        val nowMinuteOfDay = nowLocalTime.hour * 60 + nowLocalTime.minute
        val presentation = HudUsageSummaryPolicy.build(
            todayUsage = liveTodaySnapshot,
            activeMood = activeMood,
            isSleeping = isSleeping,
            previewMoodOverride = null,
            sessionPhysicalMs = totalPhysMs,
            activeSessionCategories = SessionCategoryTracker.getActiveCategories(),
            nowMinuteOfDay = nowMinuteOfDay,
        )

        val isDark = UserThemeStore.isDarkMode(appCtx)
        val density = appCtx.resources.displayMetrics.density
        applyCardTheme(isDark = isDark, mood = activeMood, sleeping = isSleeping, density = density)

        headerTitleText.setTextIfChanged(presentation.headerTitle)
        speechBubbleText.setTextIfChanged(presentation.speechBubbleText)

        phoneValueText.setTextIfChanged(presentation.phoneUsageText)
        phoneValueText.setTextColorIfChanged(metricValueColor(presentation.phoneTone, isDark))
        phoneSubText.setTextIfChanged(presentation.phoneSubLabel)
        phoneSubText.setTextColorIfChanged(metricSubColor(presentation.phoneTone, isDark))

        shortformValueText.setTextIfChanged(presentation.shortformUsageText)
        shortformValueText.setTextColorIfChanged(metricValueColor(presentation.shortformTone, isDark))
        shortformSubText.setTextIfChanged(presentation.shortformSubLabel)
        shortformSubText.setTextColorIfChanged(metricSubColor(presentation.shortformTone, isDark))

        thirdSlotLabelText.setTextIfChanged(presentation.thirdSlotLabel)
        thirdSlotValueText.setTextIfChanged(presentation.thirdSlotValue)
        thirdSlotValueText.setTextColorIfChanged(metricValueColor(presentation.thirdSlotTone, isDark))
        thirdSlotSubText.setTextIfChanged(presentation.thirdSlotSubLabel)
        thirdSlotSubText.setTextColorIfChanged(metricSubColor(presentation.thirdSlotTone, isDark))

        val gaugeColor = gaugeColorFor(presentation.riskGaugeTier, isSleeping, isDark)
        gaugeTitleText.setTextIfChanged(presentation.riskGaugeTitle)
        gaugeTitleText.setTextColorIfChanged(gaugeColor)
        sessionCaptionText.setTextIfChanged(presentation.sessionCaption)
        updateRiskGauge(presentation.riskGaugeFraction, gaugeColor)

        footerHintText.setTextIfChanged(presentation.footerHintText)
    }

    fun hide() {
        cancelEdgeSnap()
        scope?.cancel()
        scope = null
        val wm = windowManager
        val v = rootContainer
        if (wm != null && v != null) {
            runCatching { wm.removeView(v) }
        }
        rootContainer = null
        collapsedView = null
        collapsedIconBgDrawable = null
        collapsedIconImageView = null
        miniIconImageView = null
        expandedView = null
        expandedCardBgDrawable = null
        speechBubbleBgDrawable = null
        metricsBoxBgDrawable = null
        metricDivider1 = null
        metricDivider2 = null
        shrinkBtnBgDrawable = null
        shrinkBtnText = null
        closeBtnText = null
        openAppBtnBgDrawable = null
        openAppBtnText = null
        headerTitleText = null
        speechBubbleText = null
        phoneLabelText = null
        phoneValueText = null
        phoneSubText = null
        shortformLabelText = null
        shortformValueText = null
        shortformSubText = null
        thirdSlotLabelText = null
        thirdSlotValueText = null
        thirdSlotSubText = null
        gaugeTitleText = null
        sessionCaptionText = null
        gaugeTrackBgDrawable = null
        gaugeFillView = null
        gaugeFillBgDrawable = null
        gaugeRemainView = null
        footerHintText = null
        lastAppliedIconKey = null
        lastAppliedThemeKey = null
        lastAppliedGaugeFractionMilli = -1
        lastAppliedGaugeFillColor = null
        lastOutsideObserveElapsed = 0L
        outsideTouchWatchEnabled = true
        cachedPowerManager = null
        cachedKeyguardManager = null
        isSleeping = false
        currentMood = PuppyMood.BRIGHT
        layoutParams = null
        windowManager = null
        todayRefreshInFlight = false
        isExpanded = false
        isShowing = false
    }
}
