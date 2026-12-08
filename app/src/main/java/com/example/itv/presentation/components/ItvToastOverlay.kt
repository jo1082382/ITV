package com.example.itv.presentation.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * ITV 전용 안내 팝업(토스트)의 의미별 톤.
 */
enum class ItvToastTone {
    /** 꾸미기 적용·구매·스트릭 보호·저장 완료 등 긍정 피드백 (강아지 발바닥 도장) */
    SUCCESS,

    /** 복사·모드 전환·일반 안내 (체크 도장) */
    INFO,

    /** 포인트 부족·권한 필요·이미 완료된 상태 등 주의 안내 (느낌표 도장) */
    WARNING,

    /** 네트워크·인증·처리 실패 등 오류 안내 (경고 X 도장) */
    ERROR
}

internal data class ItvToastRequest(
    val id: Long,
    val message: String,
    val tone: ItvToastTone,
    val durationMs: Long
)

internal data class ItvToastHostEntry(
    val id: Long,
    val priority: Int
)

/**
 * 앱 전역에서 ITV 커스텀 안내 팝업을 띄우는 중앙 매니저.
 *
 * - 앱 내 포그라운드 Compose 화면(다이얼로그 포함)에 [ItvToastHost]가 마운트되어 있으면
 *   ITV 전용 스탬프 메모 팝업을 즉시 교체(immediate) 방식으로 표시합니다.
 * - 백그라운드 서비스·브로드캐스트 리시버·다른 앱 위 오버레이처럼 활성 호스트가 없는 경우에는
 *   시스템 Toast로 안전하게 폴백합니다.
 */
object ItvToast {
    private const val DEFAULT_DURATION_MS = 2500L
    private const val LONG_DURATION_MS = 3500L

    private val idGenerator = AtomicLong(1L)
    private val hostIdGenerator = AtomicLong(1L)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val _currentToast = MutableStateFlow<ItvToastRequest?>(null)
    internal val currentToast: StateFlow<ItvToastRequest?> = _currentToast.asStateFlow()

    private val _activeHosts = MutableStateFlow<List<ItvToastHostEntry>>(emptyList())
    internal val activeHosts: StateFlow<List<ItvToastHostEntry>> = _activeHosts.asStateFlow()

    internal fun registerHost(priority: Int = 0): Long {
        val id = hostIdGenerator.getAndIncrement()
        _activeHosts.update { it + ItvToastHostEntry(id = id, priority = priority) }
        return id
    }

    internal fun unregisterHost(hostId: Long) {
        var isEmptyAfter = false
        _activeHosts.update { list ->
            val updated = list.filterNot { it.id == hostId }
            isEmptyAfter = updated.isEmpty()
            updated
        }
        if (isEmptyAfter) {
            _currentToast.value = null
        }
    }

    internal fun resolveTopHostId(hosts: List<ItvToastHostEntry>): Long? =
        hosts.maxWithOrNull(compareBy<ItvToastHostEntry> { it.priority }.thenBy { it.id })?.id

    internal fun showInApp(
        message: String,
        tone: ItvToastTone = ItvToastTone.INFO,
        isLong: Boolean = false
    ): Boolean {
        if (message.isBlank() || _activeHosts.value.isEmpty()) return false
        val durationMs = if (isLong) LONG_DURATION_MS else DEFAULT_DURATION_MS
        _currentToast.value = ItvToastRequest(
            id = idGenerator.getAndIncrement(),
            message = message,
            tone = tone,
            durationMs = durationMs
        )
        return true
    }

    fun show(
        context: Context,
        message: String,
        tone: ItvToastTone = ItvToastTone.INFO,
        isLong: Boolean = false
    ) {
        if (message.isBlank()) return
        if (showInApp(message = message, tone = tone, isLong = isLong)) return

        val appContext = context.applicationContext
        val length = if (isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(appContext, message, length).show()
        } else {
            mainHandler.post {
                Toast.makeText(appContext, message, length).show()
            }
        }
    }

    fun success(context: Context, message: String, isLong: Boolean = false) =
        show(context, message, ItvToastTone.SUCCESS, isLong)

    fun info(context: Context, message: String, isLong: Boolean = false) =
        show(context, message, ItvToastTone.INFO, isLong)

    fun warning(context: Context, message: String, isLong: Boolean = false) =
        show(context, message, ItvToastTone.WARNING, isLong)

    fun error(context: Context, message: String, isLong: Boolean = false) =
        show(context, message, ItvToastTone.ERROR, isLong)

    fun dismiss(toastId: Long? = null) {
        _currentToast.update { current ->
            if (toastId == null || current?.id == toastId) null else current
        }
    }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

internal fun computeToastBottomMarginPx(
    measuredSystemBottomPx: Int,
    fallbackSystemBottomPx: Int,
    bottomOffsetPx: Int
): Int {
    val safeSystemBottom = if (measuredSystemBottomPx > 0) {
        measuredSystemBottomPx
    } else {
        fallbackSystemBottomPx
    }
    return safeSystemBottom + bottomOffsetPx
}

private class BottomCenterWindowPositionProvider(
    private val bottomMarginPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val x = ((windowSize.width - popupContentSize.width) / 2).coerceAtLeast(0)
        val y = (windowSize.height - popupContentSize.height - bottomMarginPx).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}

/**
 * 현재 윈도우(메인 액티비티 또는 최상단 다이얼로그) 위에 ITV 커스텀 안내 팝업을 띄우는 호스트.
 *
 * 여러 호스트가 중첩 마운트되더라도 포그라운드(STARTED 이상) 상태의 최상단 호스트 1개만 렌더링하므로
 * 중복 노출 없이 다이얼로그 위에서도 항상 선명하게 표시되며, 앱이 백그라운드로 내려가면
 * 자동으로 시스템 Toast 폴백으로 전환됩니다.
 */
@Composable
fun ItvToastHost(
    bottomOffset: Dp = 88.dp,
    isDialogOverlay: Boolean = false
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val priority = if (isDialogOverlay) 1 else 0
    var hostId by remember { mutableStateOf<Long?>(null) }

    DisposableEffect(lifecycleOwner, priority) {
        var registeredId: Long? = null
        fun syncRegistration() {
            val isActive = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (isActive && registeredId == null) {
                val id = ItvToast.registerHost(priority = priority)
                registeredId = id
                hostId = id
            } else if (!isActive && registeredId != null) {
                ItvToast.unregisterHost(registeredId!!)
                registeredId = null
                hostId = null
            }
        }
        syncRegistration()
        val observer = LifecycleEventObserver { _, _ -> syncRegistration() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            registeredId?.let { ItvToast.unregisterHost(it) }
            hostId = null
        }
    }

    val activeHosts by ItvToast.activeHosts.collectAsState()
    val currentToast by ItvToast.currentToast.collectAsState()
    val isTopHost = hostId != null && ItvToast.resolveTopHostId(activeHosts) == hostId

    var renderedToast by remember { mutableStateOf<ItvToastRequest?>(null) }
    val visibilityProgress = remember { Animatable(0f) }

    LaunchedEffect(currentToast?.id, isTopHost) {
        if (!isTopHost) {
            renderedToast = null
            visibilityProgress.snapTo(0f)
            return@LaunchedEffect
        }
        val incoming = currentToast
        if (incoming != null) {
            val isImmediateReplace = renderedToast != null && renderedToast?.id != incoming.id
            renderedToast = incoming
            if (isImmediateReplace) {
                visibilityProgress.snapTo(0.84f)
            } else {
                visibilityProgress.snapTo(0f)
            }
            visibilityProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else if (renderedToast != null) {
            visibilityProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 130)
            )
            renderedToast = null
        }
    }

    val toast = renderedToast
    if (!isTopHost || toast == null) return

    val density = LocalDensity.current
    val view = LocalView.current
    val composeNavBottomPx = WindowInsets.navigationBars.getBottom(density)
    val composeImeBottomPx = WindowInsets.ime.getBottom(density)
    val rootInsets = ViewCompat.getRootWindowInsets(view)
        ?: view.context.findHostActivity()?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
    val rootNavBottomPx = rootInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
    val rootImeBottomPx = rootInsets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
    val measuredSystemBottomPx = maxOf(
        composeNavBottomPx,
        composeImeBottomPx,
        rootNavBottomPx,
        rootImeBottomPx
    )
    val bottomMarginPx = computeToastBottomMarginPx(
        measuredSystemBottomPx = measuredSystemBottomPx,
        fallbackSystemBottomPx = with(density) { 48.dp.roundToPx() },
        bottomOffsetPx = with(density) { bottomOffset.roundToPx() }
    )
    val positionProvider = remember(bottomMarginPx) {
        BottomCenterWindowPositionProvider(bottomMarginPx)
    }

    Popup(
        popupPositionProvider = positionProvider,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            clippingEnabled = true
        )
    ) {
        val interactionSource = remember(toast.id) { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        var dragOffsetPx by remember(toast.id) { mutableFloatStateOf(0f) }
        val remainingProgress = remember(toast.id) { Animatable(1f) }
        val isActiveToast = currentToast?.id == toast.id

        // Vsync 동기화 60fps 선형 카운트다운 + 누르고 있는 동안 즉시 일시정지 (WCAG / SEED 원칙)
        LaunchedEffect(toast.id, isPressed, isActiveToast) {
            if (!isActiveToast || isPressed) return@LaunchedEffect
            val totalMs = toast.durationMs.coerceAtLeast(1000L)
            val remainingMs = (remainingProgress.value.coerceIn(0f, 1f) * totalMs).roundToInt()
            if (remainingMs > 0) {
                remainingProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = remainingMs,
                        easing = LinearEasing
                    )
                )
            }
            ItvToast.dismiss(toast.id)
        }

        val maxSlideOffsetPx = with(density) { 18.dp.toPx() }
        val dismissThresholdPx = with(density) { 28.dp.toPx() }
        val progressProvider = remember(toast.id, remainingProgress) {
            { remainingProgress.value }
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .graphicsLayer {
                    val p = visibilityProgress.value.coerceIn(0f, 1.15f)
                    val scale = 0.88f + 0.12f * p
                    scaleX = scale
                    scaleY = scale
                    translationY = maxSlideOffsetPx * (1f - p.coerceAtMost(1f)) + dragOffsetPx
                    alpha = p.coerceIn(0f, 1f)
                }
                .pointerInput(toast.id) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetPx > dismissThresholdPx) {
                                ItvToast.dismiss(toast.id)
                            } else {
                                dragOffsetPx = 0f
                            }
                        },
                        onDragCancel = { dragOffsetPx = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                        }
                    )
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { ItvToast.dismiss(toast.id) }
                )
        ) {
            ItvToastPillCard(
                message = toast.message,
                tone = toast.tone,
                progressProvider = progressProvider
            )
        }
    }
}

/**
 * ITV 시그니처 '스탬프 메모 필' 팝업 카드.
 *
 * - 라이트 모드: 따뜻한 에스프레소 잉크 바탕(#2D241E) + 파스텔 톤 외곽 테두리 + 섬세한 내측 프레임 + 3D 잉크 그림자
 * - 다크 모드: 어두운 배경 위에서 또렷하게 뜨는 포레스트 세이지 바탕(#25352B) + 밝은 톤 외곽 테두리
 * - 좌측: 이모지 대신 직접 벡터로 그린 강아지 발바닥/체크/주의 도장 엠블럼
 * - 하단: 남은 노출 시간을 은은하게 보여주는 슬림 진행 리본
 */
@Composable
internal fun ItvToastPillCard(
    message: String,
    tone: ItvToastTone,
    progressFraction: Float,
    modifier: Modifier = Modifier
) {
    ItvToastPillCard(
        message = message,
        tone = tone,
        progressProvider = { progressFraction },
        modifier = modifier
    )
}

@Composable
internal fun ItvToastPillCard(
    message: String,
    tone: ItvToastTone,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val pillShape = RoundedCornerShape(22.dp)

    val surfaceColor = if (isDark) Color(0xFF25352B) else Color(0xFF2D241E)
    val shadowColor = if (isDark) Color(0xFF060B08) else Color(0xFF17110D)
    val textColor = if (isDark) Color(0xFFF3FAF5) else Color(0xFFFFFDF7)
    val innerFrameColor = if (isDark) {
        Color.White.copy(alpha = 0.11f)
    } else {
        Color(0xFFFFF4E3).copy(alpha = 0.14f)
    }

    val (borderColor, badgeFill, progressColor) = when (tone) {
        ItvToastTone.SUCCESS -> Triple(
            if (isDark) Color(0xFF7BE3A5) else Color(0xFF7AD7A0),
            if (isDark) Color(0xFF3EB971) else Color(0xFF34A062),
            if (isDark) Color(0xFF7BE3A5) else Color(0xFF6DD496)
        )
        ItvToastTone.INFO -> Triple(
            if (isDark) Color(0xFF9CB8A6) else Color(0xFFDCCCB6),
            if (isDark) Color(0xFF5D8F71) else Color(0xFFC4985B),
            if (isDark) Color(0xFFA7C6B3) else Color(0xFFE3C89C)
        )
        ItvToastTone.WARNING -> Triple(
            if (isDark) Color(0xFFF7CB5E) else Color(0xFFF3BE4B),
            if (isDark) Color(0xFFD99526) else Color(0xFFDD9220),
            if (isDark) Color(0xFFF7CB5E) else Color(0xFFF5C454)
        )
        ItvToastTone.ERROR -> Triple(
            if (isDark) Color(0xFFF59E9E) else Color(0xFFF09595),
            if (isDark) Color(0xFFD65A5A) else Color(0xFFD95757),
            if (isDark) Color(0xFFF59E9E) else Color(0xFFF29A9A)
        )
    }

    val shadowX = 2.dp
    val shadowY = 3.5.dp

    Surface(
        modifier = modifier
            .widthIn(min = 180.dp, max = 360.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(end = shadowX, bottom = shadowY)
            .drawWithCache {
                val sx = shadowX.toPx()
                val sy = shadowY.toPx()
                val outline = pillShape.createOutline(size, layoutDirection, this)
                onDrawBehind {
                    translate(left = sx, top = sy) {
                        drawOutline(outline = outline, color = shadowColor)
                    }
                }
            },
        shape = pillShape,
        color = surfaceColor,
        contentColor = textColor,
        border = BorderStroke(1.6.dp, borderColor),
        shadowElevation = 6.dp
    ) {
        Box(
            modifier = Modifier
                .clip(pillShape)
                .drawWithCache {
                    val inset = 3.5.dp.toPx()
                    val radius = 18.5.dp.toPx()
                    val stroke = Stroke(width = 0.9.dp.toPx())
                    onDrawWithContent {
                        drawContent()
                        drawRoundRect(
                            color = innerFrameColor,
                            topLeft = Offset(inset, inset),
                            size = Size(
                                (size.width - inset * 2f).coerceAtLeast(0f),
                                (size.height - inset * 2f).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(radius, radius),
                            style = stroke
                        )
                    }
                }
        ) {
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                Row(
                    modifier = Modifier
                        .padding(start = 12.dp, end = 16.dp, top = 11.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ItvToastStampBadge(
                        tone = tone,
                        badgeFill = badgeFill,
                        rimColor = surfaceColor
                    )

                    Text(
                        text = message,
                        color = textColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 18.5.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 288.dp)
                    )
                }

                // 하단 슬림 진행 리본 (남은 표시 시간 — Draw 단계에서만 읽어 60fps 0-recomposition)
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(2.2.dp)
                        .graphicsLayer()
                        .drawWithCache {
                            val barRadius = CornerRadius(size.height / 2f, size.height / 2f)
                            val trackColor = Color.White.copy(alpha = 0.09f)
                            val fillColor = progressColor.copy(alpha = 0.85f)
                            onDrawBehind {
                                drawRoundRect(
                                    color = trackColor,
                                    cornerRadius = barRadius
                                )
                                val clamped = progressProvider().coerceIn(0f, 1f)
                                if (clamped > 0.002f) {
                                    drawRoundRect(
                                        color = fillColor,
                                        size = Size(size.width * clamped, size.height),
                                        cornerRadius = barRadius
                                    )
                                }
                            }
                        }
                )
                Spacer(modifier = Modifier.height(5.dp))
            }
        }
    }
}

/**
 * 이모지 없이 순수 벡터 Canvas로 그린 ITV 전용 미니 도장 엠블럼.
 */
@Composable
private fun ItvToastStampBadge(
    tone: ItvToastTone,
    badgeFill: Color,
    rimColor: Color
) {
    Surface(
        shape = CircleShape,
        color = badgeFill,
        border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.28f)),
        modifier = Modifier.size(28.dp)
    ) {
        Canvas(modifier = Modifier.size(28.dp)) {
            val w = size.width
            val h = size.height
            val iconColor = Color(0xFFFFFDF8)

            when (tone) {
                ItvToastTone.SUCCESS -> {
                    // ITV 시그니처 강아지 발바닥 도장 (메인 패드 + 발가락 4개)
                    drawOval(
                        color = iconColor,
                        topLeft = Offset(w * 0.28f, h * 0.47f),
                        size = Size(w * 0.44f, h * 0.32f)
                    )
                    drawOval(
                        color = iconColor,
                        topLeft = Offset(w * 0.17f, h * 0.34f),
                        size = Size(w * 0.16f, h * 0.20f)
                    )
                    drawOval(
                        color = iconColor,
                        topLeft = Offset(w * 0.33f, h * 0.21f),
                        size = Size(w * 0.16f, h * 0.21f)
                    )
                    drawOval(
                        color = iconColor,
                        topLeft = Offset(w * 0.51f, h * 0.21f),
                        size = Size(w * 0.16f, h * 0.21f)
                    )
                    drawOval(
                        color = iconColor,
                        topLeft = Offset(w * 0.67f, h * 0.34f),
                        size = Size(w * 0.16f, h * 0.20f)
                    )
                }

                ItvToastTone.INFO -> {
                    // 깔끔한 체크 마크
                    val checkPath = Path().apply {
                        moveTo(w * 0.27f, h * 0.52f)
                        lineTo(w * 0.44f, h * 0.68f)
                        lineTo(w * 0.74f, h * 0.34f)
                    }
                    drawPath(
                        path = checkPath,
                        color = iconColor,
                        style = Stroke(
                            width = w * 0.11f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                ItvToastTone.WARNING -> {
                    // 깔끔한 느낌표 마크
                    drawLine(
                        color = iconColor,
                        start = Offset(w * 0.50f, h * 0.27f),
                        end = Offset(w * 0.50f, h * 0.56f),
                        strokeWidth = w * 0.11f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = iconColor,
                        radius = w * 0.062f,
                        center = Offset(w * 0.50f, h * 0.72f)
                    )
                }

                ItvToastTone.ERROR -> {
                    // 깔끔한 X 마크
                    val strokeW = w * 0.105f
                    drawLine(
                        color = iconColor,
                        start = Offset(w * 0.33f, h * 0.33f),
                        end = Offset(w * 0.67f, h * 0.67f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = iconColor,
                        start = Offset(w * 0.67f, h * 0.33f),
                        end = Offset(w * 0.33f, h * 0.67f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
            }
            // 미묘한 도장 내부 테두리 깊이감
            drawCircle(
                color = rimColor.copy(alpha = 0.12f),
                radius = w * 0.48f,
                style = Stroke(width = w * 0.03f)
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFFAF6EE)
@Composable
private fun ItvToastPillCardLightPreview() {
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkTheme provides false) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItvToastPillCard(
                message = "'봄빛 벚꽃' 도장 테두리로 바꿨어요",
                tone = ItvToastTone.SUCCESS,
                progressFraction = 0.72f
            )
            ItvToastPillCard(
                message = "친구 코드(ABC234)를 복사했어요",
                tone = ItvToastTone.INFO,
                progressFraction = 0.55f
            )
            ItvToastPillCard(
                message = "포인트가 조금 모자라요 (200 P 필요)",
                tone = ItvToastTone.WARNING,
                progressFraction = 0.40f
            )
            ItvToastPillCard(
                message = "구글 로그인을 완료하지 못했어요",
                tone = ItvToastTone.ERROR,
                progressFraction = 0.85f
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF141C17)
@Composable
private fun ItvToastPillCardDarkPreview() {
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkTheme provides true) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItvToastPillCard(
                message = "'봄 · 벚꽃' 배경으로 물들였어요",
                tone = ItvToastTone.SUCCESS,
                progressFraction = 0.72f
            )
            ItvToastPillCard(
                message = "포인트가 조금 모자라요 (200 P 필요)",
                tone = ItvToastTone.WARNING,
                progressFraction = 0.45f
            )
        }
    }
}
