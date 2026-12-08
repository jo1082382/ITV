package com.example.itv.presentation.sleep

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.itv.R
import com.example.itv.domain.coaching.KoreanTextWrapUtils
import com.example.itv.domain.sleep.BedtimeChoiceOutcome
import com.example.itv.domain.sleep.BedtimeFinalCheckInChoice
import com.example.itv.domain.sleep.BedtimeFollowUpReason
import com.example.itv.infrastructure.observation.LightAndBrightnessTracker
import com.example.itv.infrastructure.observation.accessibility.WritingGuardService
import com.example.itv.infrastructure.sleep.AsmrAudioPlayer
import com.example.itv.infrastructure.sleep.AsmrSleepTimer
import com.example.itv.infrastructure.sleep.AsmrType
import com.example.itv.infrastructure.sleep.BedtimeMemoStore
import com.example.itv.infrastructure.sleep.GrayscaleOverlayController
import com.example.itv.presentation.coaching.EquippedDogView

private val frontGallopFrames = intArrayOf(
    R.drawable.itv_gallop_front_01,
    R.drawable.itv_gallop_front_02,
    R.drawable.itv_gallop_front_03,
    R.drawable.itv_gallop_front_04,
    R.drawable.itv_gallop_front_05,
    R.drawable.itv_gallop_front_06
)

/**
 * 큰 말풍선 전용 커스텀 드로어블:
 * 둥근 사각형 본체와 하단 중앙에 강아지를 가리키는 뾰족한 말풍선 포인터(Tail)를 함께 렌더링합니다.
 */
private class BedtimeSpeechBubbleDrawable(
    private val bgColor: Int,
    private val strokeColor: Int,
    private val cornerRadius: Float,
    private val strokeWidth: Float,
    private val pointerWidth: Float,
    private val pointerHeight: Float
) : Drawable() {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = bgColor
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = strokeColor
        this.strokeWidth = this@BedtimeSpeechBubbleDrawable.strokeWidth
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val bodyBottom = h - pointerHeight - strokeWidth / 2f
        val rectTop = strokeWidth / 2f
        val rectLeft = strokeWidth / 2f
        val rectRight = w - strokeWidth / 2f

        val path = Path().apply {
            val r = cornerRadius
            moveTo(rectLeft + r, rectTop)
            lineTo(rectRight - r, rectTop)
            quadTo(rectRight, rectTop, rectRight, rectTop + r)
            lineTo(rectRight, bodyBottom - r)
            quadTo(rectRight, bodyBottom, rectRight - r, bodyBottom)

            val centerX = w / 2f
            val halfPtr = pointerWidth / 2f
            lineTo(centerX + halfPtr, bodyBottom)
            lineTo(centerX, h - strokeWidth / 2f)
            lineTo(centerX - halfPtr, bodyBottom)

            lineTo(rectLeft + r, bodyBottom)
            quadTo(rectLeft, bodyBottom, rectLeft, bodyBottom - r)
            lineTo(rectLeft, rectTop + r)
            quadTo(rectLeft, rectTop, rectLeft + r, rectTop)
            close()
        }

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        strokePaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        strokePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Bedtime Care Interventions:
 * 1. Choice triage dialog (3 options)
 * 2. Cognitive offloading notepad + screen off
 * 3. Grayscale mode with ambient light recovery
 * 4. Sound-only ASMR player
 * 5. Morning wake-up to-do briefing card
 */
class BedtimeCareController private constructor(private val context: Context) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val memoStore = BedtimeMemoStore.getInstance(context)
    private val grayscaleController = GrayscaleOverlayController.getInstance(context)
    private val asmrPlayer = AsmrAudioPlayer.getInstance(context)
    private val lightTracker = LightAndBrightnessTracker.getInstance(context)

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recoveryRunnable: Runnable? = null
    private var isObservingLightForRecovery = false

    private var currentDialogView: View? = null
    private var morningBriefingView: View? = null
    private var areYouAsleepView: View? = null
    private var areYouAsleepCountdown: Runnable? = null
    private var currentAnimator: ValueAnimator? = null

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun roundedDrawable(bgColor: Int, cornerRadiusDp: Int, strokeColor: Int = Color.TRANSPARENT, strokeWidthDp: Int = 0): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(cornerRadiusDp).toFloat()
            setColor(bgColor)
            if (strokeWidthDp > 0) {
                setStroke(dp(strokeWidthDp), strokeColor)
            }
        }
    }

    private fun overlayParams(focusable: Boolean = true, adjustResize: Boolean = false): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_DIM_BEHIND
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (focusable) {
                dimAmount = 0.72f
            }
            if (adjustResize) {
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
        }
    }

    fun dismissCurrentDialog() {
        currentAnimator?.cancel()
        currentAnimator = null
        com.example.itv.infrastructure.media.MediaPauseController.release(context)
        currentDialogView?.let { v ->
            val parent = v.parent
            if (parent is ViewGroup) {
                parent.removeView(v)
            } else {
                try { wm.removeView(v) } catch (_: Exception) {}
            }
            currentDialogView = null
        }
    }

    fun dismissMorningBriefing() {
        morningBriefingView?.let { v ->
            val parent = v.parent
            if (parent is ViewGroup) {
                parent.removeView(v)
            } else {
                try { wm.removeView(v) } catch (_: Exception) {}
            }
            morningBriefingView = null
        }
    }

    fun dismissAreYouAsleepPrompt() {
        areYouAsleepCountdown?.let { mainHandler.removeCallbacks(it) }
        areYouAsleepCountdown = null
        areYouAsleepView?.let { v ->
            val parent = v.parent
            if (parent is ViewGroup) {
                parent.removeView(v)
            } else {
                try { wm.removeView(v) } catch (_: Exception) {}
            }
            areYouAsleepView = null
        }
    }

    fun isAreYouAsleepShowing(): Boolean = areYouAsleepView != null

    fun hasCurrentDialog(): Boolean = currentDialogView != null

    fun isDialogShowing(): Boolean =
        currentDialogView != null || morningBriefingView != null || areYouAsleepView != null

    /**
     * Quiet, non-intrusive floating pill shown during nighttime prolonged stillness (e.g. long-form
     * playback with zero touches + stationary phone). Does NOT pause media, does NOT dim screen,
     * and cancels immediately on any touch. If untouched for [countdownMs], triggers auto-lock.
     */
    fun showAreYouAsleepPrompt(
        countdownMs: Long,
        onUserAwake: () -> Unit,
        onAutoLock: () -> Unit,
        onManualSleepNow: () -> Unit,
    ) {
        dismissAreYouAsleepPrompt()
        if (currentDialogView != null || morningBriefingView != null) return

        val dm = context.resources.displayMetrics
        val isLandscape = dm.widthPixels > dm.heightPixels
        val cardWidth = minOf(dp(320), (dm.widthPixels - dp(28)).coerceAtLeast(dp(240)))

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileNightCard(
                context = context,
                cornerRadiusDp = 18f,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_STROKE,
            )
            setPadding(dp(16), dp(14), dp(18), dp(14))
            isClickable = true
            isFocusable = false
        }

        val titleView = TextView(context).apply {
            text = "혹시 주무시나요?"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
        }
        card.addView(titleView)

        val totalSec = ((countdownMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        val bodyView = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap("${totalSec}초 뒤 화면을 자동으로 꺼드릴게요 · 시청 중이면 터치하세요")
            textSize = 12f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setPadding(0, dp(4), 0, dp(10))
        }
        card.addView(bodyView)

        var handled = false
        fun handleAwake() {
            if (handled) return
            handled = true
            dismissAreYouAsleepPrompt()
            onUserAwake()
        }

        fun handleManualSleep() {
            if (handled) return
            handled = true
            dismissAreYouAsleepPrompt()
            onManualSleepNow()
        }

        card.setOnClickListener { handleAwake() }

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val awakeBtn = TextView(context).apply {
            text = "아직 보고 있어요"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_MINT_INK)
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                context = context,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_MINT_FILL,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_STROKE,
                shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                cornerRadiusDp = 11f,
            )
            setPadding(dp(12), dp(9), dp(12), dp(10))
            isClickable = true
            setOnClickListener { handleAwake() }
        }
        btnRow.addView(
            awakeBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                marginEnd = dp(8)
            }
        )

        val sleepBtn = TextView(context).apply {
            text = "지금 끄기"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                context = context,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SECONDARY_BTN_BG,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SECONDARY_BTN_STROKE,
                shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                cornerRadiusDp = 11f,
            )
            setPadding(dp(10), dp(9), dp(10), dp(10))
            isClickable = true
            setOnClickListener { handleManualSleep() }
        }
        btnRow.addView(
            sleepBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        )
        card.addView(btnRow)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            cardWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = if (isLandscape) dp(20) else dp(52)
        }

        try {
            wm.addView(card, params)
            areYouAsleepView = card
        } catch (_: Exception) {
            onUserAwake()
            return
        }

        val endElapsed = android.os.SystemClock.elapsedRealtime() + countdownMs
        val ticker = object : Runnable {
            override fun run() {
                if (handled || areYouAsleepView !== card) return
                val remMs = (endElapsed - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                if (remMs <= 0L) {
                    handled = true
                    dismissAreYouAsleepPrompt()
                    onAutoLock()
                    return
                }
                val sec = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                bodyView.text = KoreanTextWrapUtils.preventAwkwardWrap("${sec}초 뒤 화면을 자동으로 꺼드릴게요 · 시청 중이면 터치하세요")
                mainHandler.postDelayed(this, 1000L)
            }
        }
        areYouAsleepCountdown = ticker
        mainHandler.postDelayed(ticker, 1000L)
    }

    /**
     * Shows the 3-choice Bedtime Care Dialog.
     * 야간 3분기: 강아지가 평소보다 천천히 조심스럽게 다가와 바닥에 눕고,
     * 주변 배경이 서서히 어두워지며 강아지가 강조됩니다.
     * 강아지를 터치하면 서서히 눈을 뜨며 큰 말풍선 안에 선택지 창이 나타납니다.
     */
    fun showBedtimeCareDialog(
        containerHost: FrameLayout? = null,
        bedtimePassedMinutes: Int? = null,
        continuousMinutes: Double? = null,
        jevProbabilityDiff: Double? = null,
        startExpanded: Boolean = false,
        onOutcome: ((BedtimeChoiceOutcome) -> Unit)? = null,
        onChoiceDone: (() -> Unit)? = null
    ) {
        dismissCurrentDialog()
        com.example.itv.infrastructure.media.MediaPauseController.pause(context)

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            isFocusable = true
        }

        // 1. 점진적으로 어두워지는 밤하늘 딤 뷰 (주변 배경 서서히 암전)
        val dimView = View(context).apply {
            setBackgroundColor(Color.parseColor("#090D16"))
            alpha = 0f
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(dimView)

        // 2. 바닥에 누운 강아지를 은은하게 비추는 원형 달빛 스포트라이트
        val spotlightView = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = dp(110).toFloat()
                colors = intArrayOf(Color.parseColor("#4D38BDF8"), Color.TRANSPARENT)
            }
            alpha = 0f
        }
        root.addView(spotlightView, FrameLayout.LayoutParams(dp(1), dp(1)))

        // 3. 조심스럽게 다가올 강아지 뷰 (EquippedDogView: 코디 아이템 및 프레임 지원)
        // 첫 프레임에 MATCH_PARENT로 전체 화면을 덮는 깜빡임을 방지하기 위해 초기 크기·축소·숨김을 미리 지정
        val initDm = context.resources.displayMetrics
        val initIsLandscape = initDm.widthPixels > initDm.heightPixels
        val initialDogSize = if (initIsLandscape) minOf(dp(104), (initDm.heightPixels * 0.34f).toInt()) else dp(120)
        val dogView = EquippedDogView(context).apply {
            setImageResource(frontGallopFrames[0])
            scaleX = 0.5f
            scaleY = 0.5f
            alpha = 0f
            visibility = View.INVISIBLE
            isClickable = false
            isFocusable = true
        }
        root.addView(dogView, FrameLayout.LayoutParams(initialDogSize, initialDogSize))

        // 4. 자고 있는 강아지 위 안내 힌트 텍스트 칩
        val dogHint = TextView(context).apply {
            text = "토닥토닥 터치해 보세요"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            background = roundedDrawable(
                com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_PILL_BG,
                14,
                com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_BORDER,
                1
            )
            setPadding(dp(14), dp(6), dp(14), dp(6))
            gravity = Gravity.CENTER
            alpha = 0f
            visibility = View.GONE
        }
        root.addView(dogHint)

        // 5. 터치 시 나타날 큰 말풍선 창 (Large Speech Bubble)
        val bubbleCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = BedtimeSpeechBubbleDrawable(
                bgColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_BG,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_BORDER,
                cornerRadius = dp(22).toFloat(),
                strokeWidth = dp(2).toFloat(),
                pointerWidth = dp(24).toFloat(),
                pointerHeight = dp(14).toFloat()
            )
            visibility = View.GONE
            alpha = 0f
        }

        // 말풍선 내부 스크롤 뷰 (내용이 말풍선 경계 밖으로 벗어나지 않도록 완벽 보장)
        val scrollView = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }

        val bubbleContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18) + dp(14)) // 포인터 높이만큼 바닥 여백 확보
        }

        // 헤더: 타이틀 (우상단 ✕ 버튼 없이 중앙/상단 안내)
        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleText = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap("오늘 밤, 잠들기 어려운 이유가 무엇인가요?")
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        titleRow.addView(titleText)
        bubbleContent.addView(titleRow)

        val desc = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap("지금 겪고 계신 상태에 맞춰 편안한 밤을 도와드릴게요.")
            textSize = 12f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setPadding(0, dp(8), 0, dp(10))
        }
        bubbleContent.addView(desc)

        // 완전한 암실 회피 + 방 불/무드등 권장 배너
        val lightTipCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A3B2D18"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#80E6B87A"))
            }
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }
        lightTipCard.addView(TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap("💡 아직 안 주무신다면 방 불이나 무드등을 켜고 보세요!")
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#FFE0A8"))
        })
        lightTipCard.addView(TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap("완전한 암실만 피해도 눈 피로와 수면 리듬 부담이 크게 줄어요. 무드등만 켜셔도 충분해요!")
            textSize = 11f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setLineSpacing(0f, 1.25f)
            setPadding(0, dp(3), 0, 0)
        })
        bubbleContent.addView(lightTipCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(12)
        })

        // 정돈된 선택지 버튼 생성 헬퍼
        fun createChoiceButton(mainTitle: String, subTitle: String, onClick: () -> Unit): View {
            val btnLayout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                    context = context,
                    fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BG,
                    strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_BORDER,
                    shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                    cornerRadiusDp = 14f,
                )
                setPadding(dp(16), dp(12), dp(18), dp(14))
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
            val mainView = TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(mainTitle)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            }
            val subView = TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(subTitle)
                textSize = 11.5f
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED)
                setPadding(0, dp(3), 0, 0)
            }
            btnLayout.addView(mainView)
            btnLayout.addView(subView)
            return btnLayout
        }

        fun reopenBedtimeChoices() {
            showBedtimeCareDialog(
                containerHost = containerHost,
                bedtimePassedMinutes = bedtimePassedMinutes,
                continuousMinutes = continuousMinutes,
                jevProbabilityDiff = jevProbabilityDiff,
                startExpanded = true,
                onOutcome = onOutcome,
                onChoiceDone = onChoiceDone
            )
        }

        // 선택지 1: 불안과 잡념 때문에
        val choice1 = createChoiceButton("1. 불안과 잡념 때문에", "내일 할 일 2~3가지를 가볍게 적고 머릿속을 비워요") {
            dismissCurrentDialog()
            showCognitiveOffloadingNotepad(
                containerHost = containerHost,
                onBack = { reopenBedtimeChoices() }
            ) {
                onOutcome?.invoke(BedtimeChoiceOutcome.NOTEPAD_COMPLETED)
                onChoiceDone?.invoke()
            }
        }
        bubbleContent.addView(choice1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // 선택지 2: 너무 적적하고 조용해서
        val choice2 = createChoiceButton("2. 너무 적적하고 조용해서", "시각 자극을 끄고 편안한 빗소리·모닥불 ASMR을 들어요") {
            dismissCurrentDialog()
            showAsmrSelectorDialog(
                containerHost = containerHost,
                onBack = { reopenBedtimeChoices() }
            ) {
                onOutcome?.invoke(BedtimeChoiceOutcome.ASMR_SELECTED)
                onChoiceDone?.invoke()
            }
        }
        bubbleContent.addView(choice2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // 선택지 3: 10분 미루기 (화면 보호 켜기 + 자기 약속 기반 1회 체크인)
        // 사용자의 취침 목표 초과 여부, 연속 사용 시간, Jev 확률 초과폭을 종합하여 흑백 vs 블루라이트 차단 결정
        val jevDiffPct = (jevProbabilityDiff ?: 0.0) * 100.0
        val isDeepBedtime = (bedtimePassedMinutes ?: 0) >= 15
        val isHighFatigue = (continuousMinutes ?: 0.0) >= 30.0 || jevDiffPct >= 10.0
        val useGrayscale = isDeepBedtime || isHighFatigue

        val choice3Sub = if (useGrayscale) {
            "흑백 모드로 눈을 보호하며 10분만 더 써요 · 무드등·방 불 켜면 자동 해제"
        } else {
            "블루라이트 차단으로 10분만 더 써요 · 무드등·방 불 켜면 자동 해제"
        }

        val choice3 = createChoiceButton("3. 조금만 더 볼게요 (10분 미루기)", choice3Sub) {
            dismissCurrentDialog()
            val started = if (useGrayscale) {
                startGrayscaleMode(
                    containerHost = containerHost,
                    forceManual = false,
                    snoozeNote = "취침 10분 미루기 중 · 무드등·방 불 켜기 또는 알림창 버튼으로 복원"
                )
            } else {
                startWarmFilterMode(
                    snoozeNote = "취침 10분 미루기 중 · 무드등·방 불 켜면 자동 해제",
                    autoRecoverOnLight = true
                )
            }
            val outcome = when {
                !started -> BedtimeChoiceOutcome.DISMISSED
                useGrayscale -> BedtimeChoiceOutcome.SNOOZE_GRAYSCALE
                else -> BedtimeChoiceOutcome.SNOOZE_WARM_FILTER
            }
            onOutcome?.invoke(outcome)
            onChoiceDone?.invoke()
        }
        bubbleContent.addView(choice3, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // 선택지 4 (A안): 내일 늦게 일어나도 돼요 -> 오늘 밤 취침 개입만 미루기/쉬기 (익일 실제 수면량 사후 정산)
        val choice4 = createChoiceButton(
            "4. 내일 늦게 일어나도 돼요",
            "불·무드등을 켜고 보거나 오늘 밤 취침 개입만 미뤄요 · 푹 자면 점수 유지"
        ) {
            dismissCurrentDialog()
            val currentlyDark = lightTracker.snapshot.value.isEffectiveDarkRoom != false
            showLateWakeDeferDialog(
                containerHost = containerHost,
                isDarkRoom = currentlyDark,
                onBack = { reopenBedtimeChoices() },
                onConfirmed = {
                    onOutcome?.invoke(BedtimeChoiceOutcome.LATE_WAKE_TOMORROW_DEFER)
                    onChoiceDone?.invoke()
                }
            )
        }
        bubbleContent.addView(choice4, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        scrollView.addView(bubbleContent)
        bubbleCard.addView(scrollView)
        root.addView(bubbleCard)

        if (containerHost != null) {
            containerHost.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            currentDialogView = root
        } else {
            try {
                wm.addView(root, overlayParams(true).apply { dimAmount = 0f })
                currentDialogView = root
            } catch (_: Exception) {}
        }

        root.post {
            if (root.parent == null) return@post
            val w = root.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
            val h = root.height.takeIf { it > 0 } ?: context.resources.displayMetrics.heightPixels
            val isLandscape = w > h

            val targetDogSize = if (isLandscape) minOf(dp(104), (h * 0.34f).toInt()) else dp(120)
            val startY = if (isLandscape) dp(18) else dp(40)
            val endY = if (isLandscape) {
                (h - targetDogSize - dp(24)).coerceAtLeast(dp(24))
            } else {
                h - targetDogSize - dp(45)
            }
            val dogEndX = if (isLandscape) {
                (w - targetDogSize - dp(36)).coerceAtLeast((w * 0.68f).toInt())
            } else {
                (w - targetDogSize) / 2
            }

            if (dogView.layoutParams?.width != targetDogSize || dogView.layoutParams?.height != targetDogSize) {
                dogView.layoutParams = FrameLayout.LayoutParams(targetDogSize, targetDogSize)
            }
            dogView.translationX = dogEndX.toFloat()
            dogView.translationY = startY.toFloat()
            dogView.scaleX = 0.5f
            dogView.scaleY = 0.5f
            dogView.alpha = 0f
            dogView.visibility = View.VISIBLE

            val spotW = if (isLandscape) dp(170) else dp(220)
            val spotH = if (isLandscape) dp(105) else dp(130)
            spotlightView.layoutParams = FrameLayout.LayoutParams(spotW, spotH)
            spotlightView.translationX = (dogEndX + targetDogSize / 2 - spotW / 2).toFloat()
            spotlightView.translationY = (endY - dp(5)).toFloat()

            dogHint.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val hintW = dogHint.measuredWidth
            dogHint.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            dogHint.translationX = (dogEndX + targetDogSize / 2 - hintW / 2)
                .coerceIn(dp(12), (w - hintW - dp(12)).coerceAtLeast(dp(12))).toFloat()
            dogHint.translationY = (endY - dp(32)).coerceAtLeast(dp(12)).toFloat()

            if (isLandscape) {
                val bubbleW = minOf(dp(400), (dogEndX - dp(28)).coerceAtLeast(dp(240)))
                val bubbleMaxH = (h - dp(24)).coerceAtLeast(dp(180))
                bubbleCard.layoutParams = FrameLayout.LayoutParams(bubbleW, bubbleMaxH).apply {
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    marginStart = dp(16)
                }
            } else {
                val bubbleW = minOf(dp(330), w - dp(32))
                bubbleCard.layoutParams = FrameLayout.LayoutParams(bubbleW, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    bottomMargin = (h - endY) + dp(4)
                }
            }

            if (startExpanded) {
                dimView.alpha = 0.88f
                dogView.translationY = endY.toFloat()
                dogView.scaleX = 1f
                dogView.scaleY = 1f
                dogView.alpha = 1f
                dogView.setImageResource(R.drawable.itv_motion_sleep)
                spotlightView.alpha = 0.35f
                dogHint.visibility = View.GONE
                dogView.isClickable = false

                bubbleCard.visibility = View.VISIBLE
                bubbleCard.alpha = 0f
                bubbleCard.scaleX = 0.94f
                bubbleCard.scaleY = 0.94f
                bubbleCard.translationY = dp(10).toFloat()
                bubbleCard.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setDuration(220)
                    .start()
                return@post
            }

            var arrived = false

            // 평소보다 더 천천히, 조심스럽게 다가오는 애니메이션 (3200ms)
            currentAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 3200L
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener { anim ->
                    if (root.parent == null) { anim.cancel(); return@addUpdateListener }
                    val f = anim.animatedValue as Float

                    // 주변 배경이 서서히 어두워짐
                    dimView.alpha = f * 0.88f

                    // 첫 프레임부터 작은 크기(0.5x)로 자연스럽게 페이드인하며 바닥으로 다가옴
                    dogView.alpha = (f / 0.08f).coerceIn(0f, 1f)
                    dogView.scaleX = 0.5f + 0.5f * f
                    dogView.scaleY = 0.5f + 0.5f * f
                    dogView.translationY = startY + (endY - startY) * f

                    if (f < 0.96f) {
                        val frame = frontGallopFrames[((anim.currentPlayTime / 130L) % frontGallopFrames.size).toInt()]
                        dogView.setImageResource(frame)
                    } else if (!arrived) {
                        arrived = true
                        dogView.scaleX = 1f
                        dogView.scaleY = 1f
                        // 바닥에 조용히 눕기
                        dogView.setImageResource(R.drawable.itv_motion_sleep)
                        spotlightView.animate().alpha(0.35f).setDuration(600).start()
                        dogHint.visibility = View.VISIBLE
                        dogHint.animate().alpha(1f).setDuration(600).start()
                        dogView.isClickable = true
                    }
                }
                start()
            }

            // 바닥에 누운 강아지 터치 이벤트
            dogView.setOnClickListener {
                if (!arrived) return@setOnClickListener
                dogView.isClickable = false
                dogHint.animate().alpha(0f).setDuration(200).withEndAction { dogHint.visibility = View.GONE }.start()

                // 캐릭터는 계속 평화롭게 수면 상태 유지 (itv_motion_sleep)
                // 터치 시 편안하게 숨을 고르는 부드러운 반응만 연출
                dogView.setImageResource(R.drawable.itv_motion_sleep)
                dogView.animate().scaleX(1.04f).scaleY(1.04f).setDuration(300).withEndAction {
                    dogView.animate().scaleX(1f).scaleY(1f).setDuration(300).start()
                }.start()

                // 큰 말풍선 창 팝업 등장 (말풍선 밖으로 벗어나지 않도록 완벽 패딩)
                bubbleCard.visibility = View.VISIBLE
                bubbleCard.alpha = 0f
                bubbleCard.scaleX = 0.85f
                bubbleCard.scaleY = 0.85f
                bubbleCard.translationY = dp(20).toFloat()
                bubbleCard.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setDuration(400)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.05f))
                    .start()
            }
        }
    }

    /**
     * 1. Cognitive Offloading Notepad:
     * User jots down tomorrow's tasks or thoughts.
     * On clicking "Done", writes to store, shows warm puppy message, and locks/turns off the screen.
     */
    fun showCognitiveOffloadingNotepad(
        containerHost: FrameLayout? = null,
        onBack: (() -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ) {
        dismissCurrentDialog()

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#CC0B0F17"))
            isClickable = true
            isFocusable = true
        }

        val dm = context.resources.displayMetrics
        val cardWidth = minOf(dp(336), (dm.widthPixels - dp(28)).coerceAtLeast(dp(260)))

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileNightCard(
                context = context,
                cornerRadiusDp = 20f,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_STROKE,
            )
            setPadding(dp(20), dp(20), dp(22), dp(22))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val headerText = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap("내일 할 일 & 머릿속 생각 털어내기")
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
        }
        val guideText = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap("머릿속에서 맴도는 할 일 2~3가지를 가볍게 적어보세요.\n적어둔 내용은 강아지가 안전하게 보관했다가,\n내일 아침 기상 시 첫 화면으로 알려드릴게요.")
            textSize = 12f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setPadding(0, dp(8), 0, dp(12))
        }
        card.addView(headerText)
        card.addView(guideText)

        val editText = EditText(context).apply {
            hint = "예: 1. 내일 아침 보고서 확인\n2. 퇴근길 세탁물 찾기\n3. 친구에게 답장 보내기"
            setHintTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED)
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            textSize = 13.5f
            minLines = 4
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileInsetBox(
                context = context,
                cornerRadiusDp = 12f,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BG,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BORDER,
            )
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        card.addView(editText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(16)
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val backBtn = Button(context).apply {
            text = if (onBack != null) "‹ 뒤로" else "닫기"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                context = context,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SECONDARY_BTN_BG,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SECONDARY_BTN_STROKE,
                shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                cornerRadiusDp = 11f,
            )
            setOnClickListener {
                dismissCurrentDialog()
                if (onBack != null) {
                    onBack()
                } else {
                    onComplete?.invoke()
                }
            }
        }
        btnRow.addView(backBtn, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
            marginEnd = dp(8)
        })

        val submitBtn = Button(context).apply {
            text = "정리 완료 & 화면 끄기"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_MINT_INK)
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                context = context,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_MINT_FILL,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_STROKE,
                shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                cornerRadiusDp = 11f,
            )
            setOnClickListener {
                val content = editText.text.toString().trim()
                if (content.isEmpty()) {
                    com.example.itv.presentation.components.ItvToast.warning(context, "마음속 이야기를 한 줄 이상 적어 주세요")
                    return@setOnClickListener
                }
                memoStore.saveMemo(content)
                dismissCurrentDialog()
                showComfortAndLockScreen(containerHost, onComplete)
            }
        }
        btnRow.addView(submitBtn, LinearLayout.LayoutParams(0, dp(46), 1.9f))
        card.addView(btnRow)

        val scrollView = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            layoutParams = FrameLayout.LayoutParams(cardWidth, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
                topMargin = dp(16)
                bottomMargin = dp(16)
            }
            addView(
                card,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        root.addView(scrollView)

        if (containerHost != null) {
            containerHost.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            currentDialogView = root
        } else {
            try {
                wm.addView(root, overlayParams(focusable = true, adjustResize = true))
                currentDialogView = root
            } catch (_: Exception) {}
        }
    }

    private fun showComfortAndLockScreen(containerHost: FrameLayout? = null, onComplete: (() -> Unit)? = null) {
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#F0000000"))
            isClickable = true
            isFocusable = true
        }

        val comfortCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
            layoutParams = lp
        }

        val puppyIcon = ImageView(context).apply {
            setImageResource(R.drawable.itv_gallop_bone_00)
            layoutParams = LinearLayout.LayoutParams(dp(80), dp(80)).apply {
                bottomMargin = dp(16)
            }
        }
        val comfortText = TextView(context).apply {
            text = "오늘 하루도 정말 고생 많았어요.\n적어둔 생각은 밤새 안전하게 보관해 둘게요.\n이제 푹 쉬고, 내일 아침에 만나요."
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.3f)
        }
        comfortCard.addView(puppyIcon)
        comfortCard.addView(comfortText)
        root.addView(comfortCard)

        val attachToHost = containerHost != null
        if (attachToHost) {
            containerHost!!.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            currentDialogView = root
        } else {
            try {
                wm.addView(root, overlayParams(false))
                currentDialogView = root
            } catch (_: Exception) {}
        }

        // Wait 2.2s for user to read comfort message, then lock screen
        root.postDelayed({
            dismissCurrentDialog()
            onComplete?.invoke()
            val locked = WritingGuardService.lockScreen()
            if (!locked) {
                com.example.itv.presentation.components.ItvToast.info(context, "화면을 끄고 편안히 쉬어가요")
            }
        }, 2200L)
    }

    /**
     * 2. Grayscale Mode:
     * Strips all colors from the screen to reduce stimulation.
     * When forceManual = false, listens to ambient light; when light returns (lux > 40), recovers color.
     * When forceManual = true, stays grayscale until manually canceled.
     */
    fun startGrayscaleMode(
        containerHost: FrameLayout? = null,
        forceManual: Boolean = false,
        snoozeNote: String? = null,
        silentToast: Boolean = false,
    ): Boolean {
        val success = grayscaleController.enableGrayscale(
            forceManual = forceManual,
            snoozeNote = snoozeNote,
        )
        if (success) {
            if (forceManual) {
                stopLightObserverForRecovery()
                if (!silentToast) {
                    com.example.itv.presentation.components.ItvToast.info(context, "흑백 모드를 켰어요. 알림창에서 언제든 끌 수 있어요")
                }
            } else {
                if (!silentToast) {
                    com.example.itv.presentation.components.ItvToast.info(context, "눈의 피로를 줄이려 흑백 모드를 켰어요. 알림창에서 언제든 끌 수 있어요")
                }
                startLightObserverForRecovery()
            }
        }
        return success
    }

    fun startWarmFilterMode(
        snoozeNote: String? = null,
        silentToast: Boolean = false,
        autoRecoverOnLight: Boolean = true,
    ): Boolean {
        val success = grayscaleController.enableWarmFilter(
            snoozeNote = snoozeNote,
            forceManual = !autoRecoverOnLight
        )
        if (success) {
            if (autoRecoverOnLight) {
                startLightObserverForRecovery()
            } else {
                stopLightObserverForRecovery()
            }
            if (!silentToast) {
                val msg = if (autoRecoverOnLight) {
                    "야간 블루라이트 차단을 켰어요. 무드등·방 불을 켜면 자동으로 꺼져요"
                } else {
                    "야간 블루라이트 차단을 켰어요. 알림창에서 언제든 끌 수 있어요"
                }
                com.example.itv.presentation.components.ItvToast.info(context, msg)
            }
        }
        return success
    }

    /**
     * Disables grayscale and restores color.
     */
    fun stopGrayscaleMode(manualByUser: Boolean = false) {
        stopLightObserverForRecovery()
        grayscaleController.disableGrayscale(manualByUser = manualByUser)
        com.example.itv.presentation.components.ItvToast.success(context, com.example.itv.presentation.components.ItvFeedbackCopy.SCREEN_COLOR_RESTORED)
    }

    /**
     * Silently restores normal display color when the user wakes up after a completed sleep cycle,
     * stopping any lingering ambient-light recovery observer to avoid idle handler overhead.
     */
    fun autoRestoreScreenFilterAfterSleep(): Boolean {
        val restored = grayscaleController.autoRestoreAfterSleepIfOwned()
        if (restored) {
            stopLightObserverForRecovery()
        }
        return restored
    }

    /**
     * Fallback morning cleanup when the app process restarted overnight while an ITV screen filter
     * was active. O(1) no-op when no filter is active.
     */
    fun autoRestoreStaleScreenFilterIfNeeded(nowWallMs: Long = System.currentTimeMillis()): Boolean {
        val restored = grayscaleController.autoRestoreIfStaleMorning(nowWallMs)
        if (restored) {
            stopLightObserverForRecovery()
        }
        return restored
    }

    /**
     * Final (2nd & last) check-in modal shown once per night session either when the user
     * manually turned off the bedtime screen filter early or when the 10-minute snooze expired.
     */
    fun showFinalBedtimeCheckInDialog(
        reason: BedtimeFollowUpReason,
        containerHost: FrameLayout? = null,
        onAction: (BedtimeFinalCheckInChoice) -> Unit,
    ) {
        dismissCurrentDialog()
        com.example.itv.infrastructure.media.MediaPauseController.pause(context)

        val isEarlyRelease = reason == BedtimeFollowUpReason.EARLY_FILTER_RELEASE

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#CC090D16"))
            isClickable = true
            isFocusable = true
        }

        val scrollContainer = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileNightCard(
                context = context,
                cornerRadiusDp = 22f,
            )
            setPadding(dp(20), dp(20), dp(22), dp(18))
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dogIcon = EquippedDogView(context).apply {
            setImageResource(R.drawable.itv_motion_sleep)
        }
        headerRow.addView(dogIcon, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
            marginEnd = dp(10)
        })

        val titleView = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap(
                if (isEarlyRelease) "방금 화면 보호를 끄셨네요" else "약속한 10분이 지났어요"
            )
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
        }
        headerRow.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(headerRow)

        val bodyView = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap(
                if (isEarlyRelease) {
                    "지금 시간엔 밝은 화면이 수면을 크게 방해해요.\n눈을 보호하거나 이제 잠자리에 들어볼까요?"
                } else {
                    "늦은 시간까지 눈이 많이 지쳤을 거예요.\n오늘 밤은 여기까지 하고 편히 쉬어볼까요?"
                }
            )
            textSize = 13f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(10), 0, dp(16))
        }
        card.addView(bodyView)

        fun createFinalActionButton(
            label: String,
            subLabel: String,
            bgColor: Int,
            strokeColor: Int,
            textColor: Int = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY,
            onClick: () -> Unit,
        ): View {
            val btn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                    context = context,
                    fillColor = bgColor,
                    strokeColor = strokeColor,
                    shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                    cornerRadiusDp = 14f,
                )
                setPadding(dp(16), dp(12), dp(18), dp(14))
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
            btn.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(label)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(textColor)
            })
            btn.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(subLabel)
                textSize = 11.5f
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
                setPadding(0, dp(3), 0, 0)
            })
            return btn
        }

        if (isEarlyRelease) {
            val reEnableBtn = createFinalActionButton(
                label = "흑백 모드 다시 켜기",
                subLabel = "눈 자극을 줄이고 오늘 밤 추가 알림은 멈출게요",
                bgColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SECONDARY_BTN_BG,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_BORDER,
            ) {
                dismissCurrentDialog()
                startGrayscaleMode(
                    containerHost = containerHost,
                    forceManual = false,
                    snoozeNote = "수면 흑백 모드 켜짐 · 아래 [원래 색상으로 복원] 버튼으로 해제"
                )
                onAction(BedtimeFinalCheckInChoice.RE_ENABLE_GRAYSCALE)
            }
            card.addView(reEnableBtn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }

        val sleepNowBtn = createFinalActionButton(
            label = "지금 화면 끄고 잠들기",
            subLabel = "따뜻한 인사와 함께 화면을 잠그고 휴식을 시작해요",
            bgColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_FILL,
            strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_STROKE,
        ) {
            dismissCurrentDialog()
            showComfortAndLockScreen(containerHost) {
                onAction(BedtimeFinalCheckInChoice.SLEEP_NOW)
            }
        }
        card.addView(sleepNowBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        val escapeBtn = Button(context).apply {
            text = if (isEarlyRelease) "오늘은 그냥 볼게요 (오늘 밤 알림 끄기)" else "오늘은 여기까지 (오늘 밤 알림 끄기)"
            textSize = 12.5f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED)
            background = roundedDrawable(Color.TRANSPARENT, 10)
            isAllCaps = false
            setOnClickListener {
                dismissCurrentDialog()
                onAction(BedtimeFinalCheckInChoice.DISMISS_TONIGHT)
            }
        }
        card.addView(escapeBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(42)
        ))

        scrollContainer.addView(card)
        val wrapperParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).apply {
            marginStart = dp(22)
            marginEnd = dp(22)
            topMargin = dp(28)
            bottomMargin = dp(28)
        }
        root.addView(scrollContainer, wrapperParams)

        if (containerHost != null) {
            containerHost.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            currentDialogView = root
        } else {
            try {
                wm.addView(root, overlayParams(true))
                currentDialogView = root
            } catch (_: Exception) {
                com.example.itv.infrastructure.media.MediaPauseController.release(context)
                onAction(BedtimeFinalCheckInChoice.DISMISS_TONIGHT)
            }
        }
    }

    private fun startLightObserverForRecovery() {
        if (isObservingLightForRecovery) return
        isObservingLightForRecovery = true

        // Keep light tracking active continuously
        lightTracker.startContinuousPostureListening()

        recoveryRunnable = object : Runnable {
            override fun run() {
                if (!grayscaleController.isActive() || grayscaleController.isManual()) {
                    stopLightObserverForRecovery()
                    return
                }
                val snap = lightTracker.snapshot.value
                val lux = snap.lux
                // 무드등·간접조명 이상(15 lx+)으로 완전한 암실을 벗어나면 화면 보호를 자동 해제
                if (lux != null && lux >= MOOD_LAMP_SAFE_LUX) {
                    com.example.itv.presentation.components.ItvToast.info(
                        context,
                        "무드등·조명이 감지되어 화면 보호를 껐어요 (${lux.toInt()} lx)"
                    )
                    stopGrayscaleMode(manualByUser = false)
                    grayscaleController.notifyAmbientRecovered()
                    return
                }
                // Continue observing every 1.5 seconds on mainHandler
                mainHandler.postDelayed(this, 1500L)
            }
        }.also {
            mainHandler.postDelayed(it, 1500L)
        }
    }

    private fun stopLightObserverForRecovery() {
        recoveryRunnable?.let { mainHandler.removeCallbacks(it) }
        recoveryRunnable = null
        if (isObservingLightForRecovery) {
            isObservingLightForRecovery = false
            lightTracker.stopContinuousPostureListening()
        }
    }

    /**
     * 3. ASMR Sound Selection Dialog:
     * Lets users preview genuine natural recordings live, pick an auto-stop sleep timer,
     * and turn off the screen to fall asleep while audio continues smoothly.
     */
    fun showAsmrSelectorDialog(
        containerHost: FrameLayout? = null,
        onBack: (() -> Unit)? = null,
        onChoiceDone: (() -> Unit)? = null
    ) {
        dismissCurrentDialog()

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#B30F172A"))
            isClickable = true
            isFocusable = true
        }

        val dm = context.resources.displayMetrics
        val cardWidth = minOf(dp(336), (dm.widthPixels - dp(28)).coerceAtLeast(dp(260)))

        val outerScroll = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            layoutParams = FrameLayout.LayoutParams(cardWidth, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
                topMargin = dp(16)
                bottomMargin = dp(16)
            }
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileNightCard(
                context = context,
                cornerRadiusDp = 20f,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_STROKE,
            )
            setPadding(dp(20), dp(18), dp(22), dp(20))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.itv_gallop_front_01)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                marginEnd = dp(8)
            }
        }
        val titleText = TextView(context).apply {
            text = "수면 유도 사운드"
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtnTop = TextView(context).apply {
            text = "✕"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setPadding(dp(8), dp(4), dp(4), dp(4))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                dismissCurrentDialog()
                onChoiceDone?.invoke()
            }
        }
        titleRow.addView(icon)
        titleRow.addView(titleText)
        titleRow.addView(closeBtnTop)
        card.addView(titleRow)

        val desc = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap(
                "자연 소리를 먼저 눌러 들어보고, 타이머를 고른 뒤 화면을 끄고 주무세요. 재생 중에는 알림창 [소리 끄기]로 언제든 종료할 수 있어요."
            )
            textSize = 11.5f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setPadding(0, dp(8), 0, dp(12))
        }
        card.addView(desc)

        var selectedTimer = asmrPlayer.currentSleepTimer
        val trackRows = mutableMapOf<AsmrType, Pair<LinearLayout, TextView>>()
        val timerChips = mutableMapOf<AsmrSleepTimer, TextView>()
        lateinit var sleepNowBtn: Button
        lateinit var stopBtn: Button

        fun refreshDialogUi() {
            val playingType = asmrPlayer.currentPlayingType
            val isPlaying = asmrPlayer.isPlaying()

            trackRows.forEach { (type, pair) ->
                val (rowLayout, rowTitle) = pair
                val active = isPlaying && playingType == type
                rowLayout.background = roundedDrawable(
                    if (active) com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_CHIP_ACTIVE_BG
                    else com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BG,
                    12,
                    if (active) com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_CHIP_ACTIVE_STROKE
                    else com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BORDER,
                    1
                )
                rowTitle.text = if (active) "재생 중 · ${type.title}" else type.title
                rowTitle.setTextColor(
                    if (active) com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_MINT_FILL
                    else com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY
                )
            }

            timerChips.forEach { (timer, chip) ->
                val selected = timer == selectedTimer
                chip.background = roundedDrawable(
                    if (selected) com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_CHIP_ACTIVE_BG
                    else com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BG,
                    10,
                    if (selected) com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_CHIP_ACTIVE_STROKE
                    else com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BORDER,
                    1
                )
                chip.setTextColor(
                    if (selected) com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY
                    else com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED
                )
            }

            sleepNowBtn.text = if (isPlaying && playingType != null) {
                "이 소리로 화면 끄고 잠들기 (${selectedTimer.label})"
            } else {
                "빗소리로 화면 끄고 잠들기 (${selectedTimer.label})"
            }
            stopBtn.visibility = if (isPlaying) View.VISIBLE else View.GONE
        }

        AsmrType.values().forEach { type ->
            val itemLayout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                isClickable = true
                isFocusable = true
            }
            val titleView = TextView(context).apply {
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
            }
            val descView = TextView(context).apply {
                text = type.description
                textSize = 11.5f
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
                setPadding(0, dp(2), 0, 0)
            }
            itemLayout.addView(titleView)
            itemLayout.addView(descView)

            itemLayout.setOnClickListener {
                if (asmrPlayer.isPlaying() && asmrPlayer.currentPlayingType == type) {
                    asmrPlayer.stop()
                } else {
                    asmrPlayer.play(type, selectedTimer)
                }
                refreshDialogUi()
            }

            trackRows[type] = itemLayout to titleView
            card.addView(itemLayout, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
        }

        // Sleep timer selector header + 4 preset chips
        val timerLabel = TextView(context).apply {
            text = "자동 종료 타이머 (종료 15초 전 서서히 페이드아웃)"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            setPadding(0, dp(4), 0, dp(6))
        }
        card.addView(timerLabel)

        val timerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        AsmrSleepTimer.values().forEachIndexed { idx, timer ->
            val chip = TextView(context).apply {
                text = timer.label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedTimer = timer
                    if (asmrPlayer.isPlaying()) {
                        asmrPlayer.updateSleepTimer(timer)
                    }
                    refreshDialogUi()
                }
            }
            timerChips[timer] = chip
            timerRow.addView(
                chip,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < AsmrSleepTimer.values().lastIndex) marginEnd = dp(6)
                }
            )
        }
        card.addView(timerRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // Primary CTA: lock screen while keeping selected ASMR running
        sleepNowBtn = Button(context).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_MINT_INK)
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                context = context,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_MINT_FILL,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_GREEN_STROKE,
                shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                cornerRadiusDp = 12f,
            )
            setPadding(dp(12), dp(10), dp(12), dp(11))
            isAllCaps = false
            setOnClickListener {
                val chosenType = asmrPlayer.currentPlayingType ?: AsmrType.RAIN
                if (!asmrPlayer.isPlaying()) {
                    asmrPlayer.play(chosenType, selectedTimer)
                } else {
                    asmrPlayer.updateSleepTimer(selectedTimer)
                }
                dismissCurrentDialog()
                onChoiceDone?.invoke()
                val locked = WritingGuardService.lockScreen()
                if (!locked) {
                    com.example.itv.presentation.components.ItvToast.success(
                        context,
                        "'${chosenType.title}' 사운드를 틀어뒀어요. 화면을 끄고 편히 쉬어가요"
                    )
                }
            }
        }
        card.addView(sleepNowBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(2), 0, 0)
        }
        stopBtn = Button(context).apply {
            text = "재생 중지"
            textSize = 12f
            isAllCaps = false
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_STOP_RED)
            background = roundedDrawable(Color.TRANSPARENT, 8)
            setOnClickListener {
                asmrPlayer.stop()
                com.example.itv.presentation.components.ItvToast.info(
                    context,
                    com.example.itv.presentation.components.ItvFeedbackCopy.SLEEP_SOUND_STOPPED
                )
                refreshDialogUi()
            }
        }
        btnRow.addView(stopBtn)

        val closeBtn = Button(context).apply {
            text = if (onBack != null) "‹ 뒤로" else "닫기"
            textSize = 12f
            isAllCaps = false
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
            background = roundedDrawable(Color.TRANSPARENT, 8)
            setOnClickListener {
                dismissCurrentDialog()
                if (onBack != null) {
                    onBack()
                } else {
                    onChoiceDone?.invoke()
                }
            }
        }
        btnRow.addView(closeBtn)
        card.addView(btnRow)

        refreshDialogUi()
        asmrPlayer.onPlaybackStateChanged = {
            mainHandler.post {
                if (root.parent != null) {
                    refreshDialogUi()
                }
            }
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                asmrPlayer.onPlaybackStateChanged = null
            }
        })
        outerScroll.addView(card)
        root.addView(outerScroll)

        if (containerHost != null) {
            containerHost.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            currentDialogView = root
        } else {
            try {
                wm.addView(root, overlayParams(true))
                currentDialogView = root
            } catch (_: Exception) {}
        }
    }

    /**
     * 4. Morning Wake-Up Briefing:
     * Shows yesterday's saved to-do list. Excludes messaging screens.
     * Has a close button that dismisses and marks briefing as completed.
     * Enforces a minimum post-save sleep/morning gate so checking an alarm right after saving
     * at night never fires "좋은 아침이에요!" prematurely.
     */
    fun showMorningBriefingIfNeeded(
        currentPkg: String? = null,
        containerHost: FrameLayout? = null,
        nowWallMs: Long = System.currentTimeMillis(),
        hasCompletedSleepSinceMemo: Boolean = false,
        ignoreTimingGate: Boolean = false
    ) {
        val messengerPackages = setOf(
            "com.kakao.talk", "com.discord",
            "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.android.mms", "org.telegram.messenger", "jp.naver.line.android"
        )
        if (currentPkg != null && currentPkg in messengerPackages) {
            return // Skip messaging apps as requested
        }

        val pendingMemo = memoStore.getPendingMemo() ?: return
        if (!ignoreTimingGate && containerHost == null) {
            val ready = BedtimeMemoStore.isReadyForMorningBriefing(
                memo = pendingMemo,
                nowWallMs = nowWallMs,
                hasCompletedSleepSinceMemo = hasCompletedSleepSinceMemo
            )
            if (!ready) return
        }
        if (morningBriefingView != null) return

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#80000000"))
            isClickable = true
            isFocusable = true
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactilePaperCard(
                context = context,
                cornerRadiusDp = 22f,
            )
            setPadding(dp(22), dp(22), dp(24), dp(24))
            val lp = FrameLayout.LayoutParams(dp(320), FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER
            }
            layoutParams = lp
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val sunIcon = ImageView(context).apply {
            setImageResource(R.drawable.itv_gallop_bone_00)
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                marginEnd = dp(10)
            }
        }
        val titleText = TextView(context).apply {
            text = "좋은 아침이에요!"
            textSize = 16.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtnTop = TextView(context).apply {
            text = "✕"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.TEXT_MUTED)
            setPadding(dp(8), dp(4), dp(4), dp(4))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                dismissMorningBriefing()
            }
        }
        headerRow.addView(sunIcon)
        headerRow.addView(titleText)
        headerRow.addView(closeBtnTop)
        card.addView(headerRow)

        val subText = TextView(context).apply {
            text = "어젯밤 강아지에게 맡겨두었던 오늘의 할 일 목록이에요."
            textSize = 12.5f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.TEXT_MUTED)
            setPadding(0, dp(8), 0, dp(12))
        }
        card.addView(subText)

        val scrollBox = ScrollView(context).apply {
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileInsetBox(
                context = context,
                cornerRadiusDp = 14f,
            )
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(140)).apply {
                bottomMargin = dp(16)
            }
        }
        val memoText = TextView(context).apply {
            text = pendingMemo.content
            textSize = 14f
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.TEXT_PRIMARY)
            setLineSpacing(0f, 1.25f)
        }
        scrollBox.addView(memoText)
        card.addView(scrollBox)

        val closeBtn = Button(context).apply {
            text = "확인 완료 · 닫기"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                context = context,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.ITV_GREEN,
                strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.ITV_GREEN_DARK,
                cornerRadiusDp = 13f,
            )
            setOnClickListener {
                memoStore.dismissBriefing()
                dismissMorningBriefing()
            }
        }
        card.addView(closeBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))

        root.addView(card)

        if (containerHost != null) {
            containerHost.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            morningBriefingView = root
        } else {
            try {
                wm.addView(root, overlayParams(true))
                morningBriefingView = root
            } catch (_: Exception) {}
        }
    }

    /**
     * A안: "내일 늦게 일어나도 돼요" 하위 선택 창 (취침 케어 + 밝은 방 일반 개입/사전 개입/알림 코칭 공용).
     * 오늘 밤 취침 개입만 미루거나 쉬며, 일반 숏폼 과몰입 코칭과 암실 눈 보호는 그대로 유지됩니다.
     * 선택 기록은 INTERVENTION_PROMISE 출처로 저장되어 다음 날 실제 수면 시간으로 정산됩니다.
     */
    fun showLateWakeDeferDialog(
        containerHost: FrameLayout? = null,
        isDarkRoom: Boolean = true,
        onBack: (() -> Unit)? = null,
        onDismissed: (() -> Unit)? = null,
        onConfirmed: () -> Unit = {}
    ) {
        dismissCurrentDialog()

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#E6000000"))
            isClickable = true
            isFocusable = true
            if (onBack == null) {
                setOnClickListener {
                    dismissCurrentDialog()
                    onDismissed?.invoke()
                }
            }
        }

        val scrollWrapper = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            layoutParams = FrameLayout.LayoutParams(
                (context.resources.displayMetrics.widthPixels * 0.90f).toInt().coerceAtMost(dp(420)),
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER
                topMargin = dp(24)
                bottomMargin = dp(24)
            }
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileNightCard(
                context = context,
                cornerRadiusDp = 22f
            )
            setPadding(dp(20), dp(20), dp(20), dp(18))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        val titleView = TextView(context).apply {
            text = "🌙 내일 늦게 일어나도 돼요"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val actionBtn = TextView(context).apply {
            text = if (onBack != null) "‹ 돌아가기" else "닫기"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED)
            setPadding(dp(10), dp(6), dp(4), dp(6))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                dismissCurrentDialog()
                if (onBack != null) onBack.invoke() else onDismissed?.invoke()
            }
        }
        headerRow.addView(titleView)
        headerRow.addView(actionBtn)
        card.addView(headerRow)

        val canUseWarmFilter = isDarkRoom && GrayscaleOverlayController.hasPermission(context)
        var enableBlueLightGuard = canUseWarmFilter

        if (isDarkRoom) {
            // 암실일 때는 방 불/무드등 켜기를 최우선으로 권장
            val lightsOnCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#33443114"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor("#99E6B87A"))
                }
                setPadding(dp(14), dp(11), dp(14), dp(11))
            }
            lightsOnCard.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap("💡 아직 안 주무신다면 방 불이나 무드등을 켜고 보세요!")
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#FFE2A8"))
            })
            lightsOnCard.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(
                    "완전한 암실만 피해도 눈 피로와 수면 리듬 부담이 크게 줄어요. 침대 옆 무드등만 켜셔도 괜찮아요!"
                )
                textSize = 11.5f
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
                setLineSpacing(0f, 1.3f)
                setPadding(0, dp(4), 0, 0)
            })
            card.addView(lightsOnCard, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            })

            if (canUseWarmFilter) {
                val toggleCard = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                val checkBadge = TextView(context).apply {
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                        marginEnd = dp(10)
                    }
                }
                val toggleTextCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val toggleTitle = TextView(context).apply {
                    text = KoreanTextWrapUtils.preventAwkwardWrap("불 켜기 어려우면 블루라이트 차단 함께 켜기")
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
                }
                val toggleSub = TextView(context).apply {
                    text = KoreanTextWrapUtils.preventAwkwardWrap("무드등·방 불을 켜면 화면 보호가 자동으로 꺼져요")
                    textSize = 11f
                    setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED)
                    setPadding(0, dp(2), 0, 0)
                }
                toggleTextCol.addView(toggleTitle)
                toggleTextCol.addView(toggleSub)
                toggleCard.addView(checkBadge)
                toggleCard.addView(toggleTextCol)

                fun refreshToggleVisual() {
                    toggleCard.background = GradientDrawable().apply {
                        setColor(if (enableBlueLightGuard) Color.parseColor("#2A4A7C59") else Color.parseColor("#1AFFFFFF"))
                        cornerRadius = dp(12).toFloat()
                        setStroke(dp(1), if (enableBlueLightGuard) Color.parseColor("#807DD39E") else Color.parseColor("#33FFFFFF"))
                    }
                    checkBadge.text = if (enableBlueLightGuard) "✓" else ""
                    checkBadge.setTextColor(Color.WHITE)
                    checkBadge.background = GradientDrawable().apply {
                        setColor(if (enableBlueLightGuard) Color.parseColor("#4CAF50") else Color.TRANSPARENT)
                        cornerRadius = dp(6).toFloat()
                        setStroke(dp(1), if (enableBlueLightGuard) Color.parseColor("#81C784") else Color.parseColor("#8899AA"))
                    }
                }
                refreshToggleVisual()
                toggleCard.setOnClickListener {
                    enableBlueLightGuard = !enableBlueLightGuard
                    refreshToggleVisual()
                }
                card.addView(toggleCard, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(12)
                })
            } else {
                val dimHint = TextView(context).apply {
                    text = KoreanTextWrapUtils.preventAwkwardWrap("※ 불·무드등을 켜기 어렵다면 화면 밝기를 꼭 낮춰서 봐주세요.")
                    textSize = 11.5f
                    setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED)
                    setPadding(dp(2), 0, dp(2), dp(12))
                }
                card.addView(dimHint)
            }
        } else {
            val litRoomCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#224CAF50"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), Color.parseColor("#6681C784"))
                }
                setPadding(dp(14), dp(11), dp(14), dp(11))
            }
            litRoomCard.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap("☀️ 밝은 곳에서 보고 계시네요!")
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#B9F6CA"))
            })
            litRoomCard.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(
                    "오늘 밤 취침 개입 기준만 1회 미뤄둘게요. 내일 평소보다 늦게 일어나 푹 자면 취침 점수도 그대로 지켜드려요!"
                )
                textSize = 11.5f
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_SUB)
                setLineSpacing(0f, 1.3f)
                setPadding(0, dp(4), 0, 0)
            })
            card.addView(litRoomCard, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(12)
            })
        }

        fun applyPromise(
            kind: com.example.itv.domain.sleep.TonightOverrideKind,
            shiftMinutes: Int = 0,
            toastMessage: String
        ) {
            val nowZdt = java.time.ZonedDateTime.now(java.time.ZoneId.systemDefault())
            val nightDateIso = com.example.itv.domain.sleep.TonightBedtimeSchedulePolicy
                .resolveNightDate(nowZdt)
                .toString()
            val trackerSnap = com.example.itv.infrastructure.observation.LightAndBrightnessTracker
                .getInstance(context).snapshot.value
            val baselineWakeMin = trackerSnap.recommendedBedtimeStartHour?.let { rh ->
                val rm = trackerSnap.recommendedBedtimeStartMinute ?: 0
                ((rh * 60 + rm + 8 * 60) % 1440 + 1440) % 1440
            }
            com.example.itv.infrastructure.sleep.TonightBedtimeOverrideStore.setOverride(
                context = context,
                override = com.example.itv.domain.sleep.TonightBedtimeOverride(
                    nightDateIso = nightDateIso,
                    kind = kind,
                    source = com.example.itv.domain.sleep.TonightOverrideSource.INTERVENTION_PROMISE,
                    shiftMinutes = shiftMinutes,
                    baselineExpectedWakeMinute = baselineWakeMin,
                    createdAtWallMs = System.currentTimeMillis()
                )
            )
            dismissCurrentDialog()
            if (isDarkRoom && enableBlueLightGuard && GrayscaleOverlayController.hasPermission(context)) {
                startWarmFilterMode(
                    snoozeNote = "암실 눈 보호 중 · 무드등·방 불을 켜면 자동 해제",
                    silentToast = true,
                    autoRecoverOnLight = true
                )
                com.example.itv.presentation.components.ItvToast.show(
                    context,
                    "$toastMessage · 블루라이트 차단 ON (불 켜면 자동 해제)"
                )
            } else {
                com.example.itv.presentation.components.ItvToast.show(context, toastMessage)
            }
            onConfirmed()
        }

        fun addDeferOption(title: String, sub: String, onClick: () -> Unit) {
            val btn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactileButtonBackground(
                    context = context,
                    fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_INSET_BG,
                    strokeColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_BORDER,
                    shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                    cornerRadiusDp = 14f
                )
                setPadding(dp(16), dp(12), dp(16), dp(13))
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
            btn.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(title)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            })
            btn.addView(TextView(context).apply {
                text = KoreanTextWrapUtils.preventAwkwardWrap(sub)
                textSize = 11.5f
                setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_MUTED)
                setPadding(0, dp(3), 0, 0)
            })
            card.addView(btn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            })
        }

        addDeferOption(
            title = "+1시간 미루기",
            sub = "오늘 밤 취침 기준을 1시간 뒤로 옮겨요 (내일 자동 초기화)"
        ) {
            applyPromise(
                kind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                shiftMinutes = 60,
                toastMessage = "오늘 밤 취침 기준을 1시간 미뤘어요 🌙"
            )
        }

        addDeferOption(
            title = "+2시간 미루기",
            sub = "오늘 밤 취침 기준을 2시간 뒤로 옮겨요 (내일 자동 초기화)"
        ) {
            applyPromise(
                kind = com.example.itv.domain.sleep.TonightOverrideKind.SHIFT_MINUTES,
                shiftMinutes = 120,
                toastMessage = "오늘 밤 취침 기준을 2시간 미뤘어요 🌙"
            )
        }

        addDeferOption(
            title = "오늘 밤 취침 개입 쉬기",
            sub = "취침 케어만 쉬고, 일반 숏폼 과몰입 코칭은 유지돼요"
        ) {
            applyPromise(
                kind = com.example.itv.domain.sleep.TonightOverrideKind.SKIP_TONIGHT,
                shiftMinutes = 0,
                toastMessage = "오늘 밤 취침 개입을 쉬어갈게요"
            )
        }

        val noteView = TextView(context).apply {
            text = KoreanTextWrapUtils.preventAwkwardWrap(
                "※ 내일 6시간 미만으로 너무 적게 자면 약속 미이행으로 점수가 차감될 수 있어요."
            )
            textSize = 11f
            setTextColor(Color.parseColor("#E6B87A"))
            setLineSpacing(0f, 1.25f)
            setPadding(dp(4), dp(2), dp(4), 0)
        }
        card.addView(noteView)

        scrollWrapper.addView(card)
        root.addView(scrollWrapper)

        if (containerHost != null) {
            containerHost.addView(root, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            currentDialogView = root
        } else {
            try {
                wm.addView(root, overlayParams(true))
                currentDialogView = root
            } catch (_: Exception) {}
        }
    }

    companion object {
        /** 무드등·간접조명 수준(15 lx 이상)이면 완전한 암실을 벗어난 것으로 인정해 화면 보호를 자동 해제 */
        private const val MOOD_LAMP_SAFE_LUX = 15f

        @Volatile
        private var instance: BedtimeCareController? = null

        fun getInstance(context: Context): BedtimeCareController {
            return instance ?: synchronized(this) {
                instance ?: BedtimeCareController(context.applicationContext).also { instance = it }
            }
        }
    }
}
