package com.example.itv.presentation.sleep

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.itv.R
import com.example.itv.presentation.coaching.LongformDiagnosticHud

/**
 * 게임·영상 시청 등 몰입 중 개입 대기(유예) 상태에서 화면과 터치를 전혀 방해하지 않고
 * 최상단에 2.8~3초간 나타났다 사라지는 비침해 배너 알림 컨트롤러.
 *
 * 1. WindowManager FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE 로 게임·영상 터치 100% 관통.
 * 2. 야간 연속 사용 예산 초과 시(switchHudToSleeping = true) HUD 강아지 아이콘을 수면 모드로 전환.
 * 3. 주간/상시 개입 대기 배너(switchHudToSleeping = false)는 HUD의 5단계 표정을 유지한 채 최상단 배너만 표시.
 */
@SuppressLint("StaticFieldLeak")
object NightGentleAlertController {
    private var windowManager: WindowManager? = null
    private var bannerView: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var dismissRunnable: Runnable? = null

    var isBannerShowing: Boolean = false
        private set

    @SuppressLint("SetTextI18n")
    fun showGentleBanner(
        context: Context,
        isTestMode: Boolean,
        customMessage: String? = null,
        switchHudToSleeping: Boolean = true,
        iconBitmap: Bitmap? = null,
        iconResId: Int = R.drawable.itv_motion_sleep,
        borderColorHex: String = "#77B197FC",
        displayDurationMs: Long = 2800L,
        onDismissed: (() -> Unit)? = null
    ): Boolean {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return false

        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null

        val wm = (appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager) ?: return false
        windowManager = wm

        bannerView?.let { old ->
            runCatching { wm.removeView(old) }
            bannerView = null
        }

        // 1. 야간 수면 배너인 경우에만 HUD / 미니 멍 강아지 얼굴을 눈 감은 수면 모드로 전환
        if (switchHudToSleeping && LongformDiagnosticHud.isShowing) {
            LongformDiagnosticHud.setSleepingState(true)
        }
        if (switchHudToSleeping && com.example.itv.presentation.coaching.MiniMungOverlay.isShowing) {
            com.example.itv.presentation.coaching.MiniMungOverlay.setSleepingState(true)
        }

        val dp = appCtx.resources.displayMetrics.density
        fun Int.dp(): Int = (this * dp).toInt()

        // 2. 얇은 최상단 티커/캡슐 배너 뷰 구성 (터치 관통)
        val bannerContainer = FrameLayout(appCtx).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            clipChildren = false
            clipToPadding = false
        }

        val strokeColor = if (borderColorHex == "#77B197FC") {
            com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_PILL_DEFAULT_STROKE
        } else {
            runCatching { Color.parseColor(borderColorHex) }
                .getOrElse { com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_PILL_DEFAULT_STROKE }
        }
        val pillLayout = LinearLayout(appCtx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14.dp(), 9.dp(), 16.dp(), 10.dp())
            background = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.tactilePaperCard(
                context = appCtx,
                cornerRadiusDp = 20f,
                fillColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_PILL_BG,
                strokeColor = strokeColor,
                shadowColor = com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_SHADOW,
                strokeWidthDp = 1.4f,
                shadowOffsetXDp = 1.5f,
                shadowOffsetYDp = 3f,
            )
            elevation = 8f * dp
        }

        // 아이콘: 커스텀 강아지 비트맵 우선, 없으면 기본 리소스(눈 감은 강아지)
        val bannerIcon = ImageView(appCtx).apply {
            layoutParams = LinearLayout.LayoutParams(22.dp(), 22.dp()).apply {
                rightMargin = 8.dp()
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            if (iconBitmap != null) {
                setImageBitmap(iconBitmap)
            } else {
                setImageResource(iconResId)
            }
        }
        pillLayout.addView(bannerIcon)

        // 안내 문구: 커스텀 문구 우선, 없으면 테스트 환경(30초) vs 정규 환경(30분)
        val bannerText = TextView(appCtx).apply {
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(com.example.itv.presentation.coaching.ItvOverlayTactileStyle.NIGHT_TEXT_PRIMARY)
            text = customMessage ?: if (isTestMode) {
                "취침 시간 30초 경과 · 이번 판·영상 끝나면 쉬어볼까요?"
            } else {
                "취침 전 30분 연속 이용 중 · 이번 판·영상 끝나면 쉬어볼까요?"
            }
        }
        pillLayout.addView(bannerText)
        bannerContainer.addView(pillLayout)

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 28.dp() // 상태바 아래 최상단 여백
        }

        return try {
            bannerContainer.alpha = 0f
            bannerContainer.translationY = -35f * dp
            wm.addView(bannerContainer, layoutParams)
            bannerView = bannerContainer
            isBannerShowing = true

            // 등장 애니메이션 (Fade-in + Slide-down)
            bannerContainer.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(280L)
                .setInterpolator(DecelerateInterpolator())
                .start()

            // 지정 시간 표시 후 부드럽게 Fade-out 및 자동 제거
            val runnable = Runnable {
                bannerContainer.animate()
                    .alpha(0f)
                    .translationY(-30f * dp)
                    .setDuration(250L)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            runCatching {
                                if (bannerContainer.isAttachedToWindow) {
                                    wm.removeView(bannerContainer)
                                }
                            }
                            if (bannerView == bannerContainer) {
                                bannerView = null
                                isBannerShowing = false
                            }
                            onDismissed?.invoke()
                        }
                    })
                    .start()
            }
            dismissRunnable = runnable
            mainHandler.postDelayed(runnable, displayDurationMs.coerceAtLeast(1500L))
            true
        } catch (e: Exception) {
            e.printStackTrace()
            isBannerShowing = false
            false
        }
    }

    fun dismiss() {
        dismissRunnable?.let { mainHandler.removeCallbacks(it) }
        dismissRunnable = null
        val view = bannerView ?: return
        val wm = windowManager ?: return
        runCatching {
            if (view.isAttachedToWindow) {
                wm.removeView(view)
            }
        }
        bannerView = null
        isBannerShowing = false
    }
}
