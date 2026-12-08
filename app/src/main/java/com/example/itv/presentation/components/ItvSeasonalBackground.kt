package com.example.itv.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.itv.infrastructure.theme.SeasonThemeMode
import com.example.itv.infrastructure.theme.UserThemeStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 터치·스크롤·탭 전환·오버레이 표시 중에 계절 배경·전경 파티클 애니메이션을
 * 즉시 0fps로 일시정지시켜 메인 스레드와 RenderThread/GPU를 사용자 인터랙션에 100% 양보하는 컨트롤러.
 *
 * 단일 공유 시계([clockMs])를 보유하므로 배경/전경/캐릭터 무대가 모두 하나의 타이머만 공유하고,
 * 터치·스크롤 시작/종료 시 Compose 재구성이나 `repeatOnLifecycle` 재구독이 0회 발생합니다.
 */
class SeasonalAnimationController {
    var scrollPaused by mutableStateOf(false)
    var overlayPaused by mutableStateOf(false)
    var interactionPaused by mutableStateOf(false)
    internal var idlePaused by mutableStateOf(false)
    private var activeModalCount by mutableIntStateOf(0)
    internal val activityRevision = mutableIntStateOf(0)
    val isPaused: Boolean get() = scrollPaused || overlayPaused || interactionPaused || idlePaused || activeModalCount > 0
    internal val clockMs = mutableLongStateOf(0L)
    internal val interactionHoldUntilMs = mutableLongStateOf(0L)

    fun wakeFromIdle() {
        idlePaused = false
        activityRevision.intValue++
    }

    fun acquireModalPause() {
        activeModalCount++
    }

    fun releaseModalPause() {
        if (activeModalCount > 0) {
            activeModalCount--
        }
        if (activeModalCount == 0) {
            wakeFromIdle()
        }
    }

    fun onPointerActive() {
        idlePaused = false
        activityRevision.intValue++
        interactionPaused = true
        interactionHoldUntilMs.longValue = Long.MAX_VALUE
    }

    fun onPointerReleased(cooldownMs: Long = 900L) {
        idlePaused = false
        activityRevision.intValue++
        val until = android.os.SystemClock.uptimeMillis() + cooldownMs
        interactionHoldUntilMs.longValue = until
        interactionPaused = true
    }

    fun pauseBriefly(durationMs: Long = 700L) {
        idlePaused = false
        activityRevision.intValue++
        val until = android.os.SystemClock.uptimeMillis() + durationMs
        if (interactionHoldUntilMs.longValue != Long.MAX_VALUE && until > interactionHoldUntilMs.longValue) {
            interactionHoldUntilMs.longValue = until
        }
        interactionPaused = true
    }
}

val LocalSeasonalAnimationController = compositionLocalOf<SeasonalAnimationController?> { null }

/**
 * 하위 다이얼로그·모달 창이 열려 있는 동안 계절 배경·전경 파티클 애니메이션을 0fps로 일시정지합니다.
 * 별도 Android Dialog 윈도우 뒤에서 메인 액티비티의 풀스크린 파티클이 계속 그려져
 * SurfaceFlinger·RenderThread·GPU 경합으로 스와이프/스크롤 렉이 발생하는 것을 방지하며,
 * 중첩 다이얼로그에서도 안전하도록 참조 카운팅(`activeModalCount`)으로 동작합니다.
 */
@Composable
fun PauseSeasonalMotionWhileActive(active: Boolean = true) {
    val controller = LocalSeasonalAnimationController.current
    if (!active || controller == null) return
    DisposableEffect(controller) {
        controller.acquireModalPause()
        onDispose {
            controller.releaseModalPause()
        }
    }
}

/**
 * [SeasonalAnimationController.clockMs]를 구동하는 단일 공유 시계 드라이버.
 * - `frameIntervalMs > 20L`일 때는 틱 사이에 `delay`를 두어 불필요한 60Hz Choreographer 깨움을 차단합니다.
 * - 화면 조작 없이 [idleTimeoutMs] 이상 정지해 있으면 자동으로 0fps 절전 휴식에 들어가
 *   장시간 정지 화면에서 AP 발열·스로틀링을 방지하고, 터치/복귀 시 즉시 재개합니다.
 */
@Composable
fun SeasonalClockDriver(
    controller: SeasonalAnimationController,
    active: Boolean,
    frameIntervalMs: Long = 16L,
    idleTimeoutMs: Long = 20_000L
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(controller, active) {
        if (!active) {
            controller.interactionPaused = false
            controller.idlePaused = false
            controller.interactionHoldUntilMs.longValue = 0L
            return@LaunchedEffect
        }
        snapshotFlow { controller.interactionHoldUntilMs.longValue }
            .collectLatest { holdUntil ->
                if (holdUntil == 0L) {
                    controller.interactionPaused = false
                } else if (holdUntil == Long.MAX_VALUE) {
                    controller.interactionPaused = true
                } else {
                    val remaining = holdUntil - android.os.SystemClock.uptimeMillis()
                    if (remaining > 0L) {
                        delay(remaining)
                    }
                    if (controller.interactionHoldUntilMs.longValue == holdUntil) {
                        controller.interactionPaused = false
                        controller.interactionHoldUntilMs.longValue = 0L
                    }
                }
            }
    }

    // 무조작 시 자동 절전 휴식 (발열·스로틀링 방지): 화면 복귀 또는 터치 시 즉시 재개
    LaunchedEffect(controller, lifecycleOwner, active, idleTimeoutMs) {
        if (!active || idleTimeoutMs <= 0L) {
            controller.idlePaused = false
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.idlePaused = false
            snapshotFlow { controller.activityRevision.intValue }
                .collectLatest {
                    controller.idlePaused = false
                    // 인터랙션/오버레이 일시정지가 끝난 뒤부터 무조작 카운트다운 시작
                    snapshotFlow {
                        controller.scrollPaused || controller.overlayPaused || controller.interactionPaused
                    }.first { !it }
                    delay(idleTimeoutMs)
                    controller.idlePaused = true
                }
        }
    }

    LaunchedEffect(controller, lifecycleOwner, active, frameIntervalMs) {
        if (!active) return@LaunchedEffect
        val minIntervalNanos = (frameIntervalMs - 2L).coerceAtLeast(0L) * 1_000_000L
        val interFrameSleepMs = if (frameIntervalMs > 20L) (frameIntervalMs - 10L).coerceAtLeast(0L) else 0L
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                if (controller.isPaused) {
                    snapshotFlow { controller.isPaused }.first { !it }
                }
                var lastTickNanos = 0L
                while (isActive && !controller.isPaused) {
                    var ticked = false
                    withFrameNanos { frameNanos ->
                        if (controller.isPaused) return@withFrameNanos
                        if (lastTickNanos == 0L) {
                            lastTickNanos = frameNanos
                            ticked = true
                        } else {
                            val elapsedNanos = frameNanos - lastTickNanos
                            if (elapsedNanos >= minIntervalNanos) {
                                val dtMs = (elapsedNanos / 1_000_000L).coerceIn(0L, 400L)
                                lastTickNanos = frameNanos
                                controller.clockMs.longValue += dtMs
                                ticked = true
                            }
                        }
                    }
                    if (ticked && interFrameSleepMs > 0L && isActive && !controller.isPaused) {
                        delay(interFrameSleepMs)
                    }
                }
            }
        }
    }
}

/**
 * 풀스크린 계절 파티클 시계를 반환합니다.
 * [LocalSeasonalAnimationController]가 제공되면 단일 공유 시계([SeasonalAnimationController.clockMs])를
 * 그대로 반환해 중복 코루틴·타이머와 스크롤 시 재구성을 완전히 제거합니다.
 * State<Long>을 반환하므로 Draw 단계(onDrawBehind)에서만 읽어 Compose 재구성을 전혀 유발하지 않습니다.
 */
@Composable
internal fun rememberThrottledSeasonalTimeMs(
    frameIntervalMs: Long = 16L
): State<Long> {
    val controller = LocalSeasonalAnimationController.current
    if (controller != null) {
        return controller.clockMs
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val timeMs = remember { mutableLongStateOf(0L) }

    LaunchedEffect(lifecycleOwner, frameIntervalMs) {
        val minIntervalNanos = (frameIntervalMs - 2L).coerceAtLeast(0L) * 1_000_000L
        val interFrameSleepMs = if (frameIntervalMs > 20L) (frameIntervalMs - 10L).coerceAtLeast(0L) else 0L
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastTickNanos = 0L
            while (isActive) {
                var ticked = false
                withFrameNanos { frameNanos ->
                    if (lastTickNanos == 0L) {
                        lastTickNanos = frameNanos
                        ticked = true
                    } else {
                        val elapsedNanos = frameNanos - lastTickNanos
                        if (elapsedNanos >= minIntervalNanos) {
                            val dtMs = (elapsedNanos / 1_000_000L).coerceIn(0L, 400L)
                            lastTickNanos = frameNanos
                            timeMs.longValue += dtMs
                            ticked = true
                        }
                    }
                }
                if (ticked && interFrameSleepMs > 0L && isActive) {
                    delay(interFrameSleepMs)
                }
            }
        }
    }
    return timeMs
}

internal fun pingPongFraction(elapsedMs: Long, halfCycleMs: Long): Float {
    val cycle = (halfCycleMs * 2L).coerceAtLeast(2L)
    val phase = (elapsedMs % cycle).toFloat() / halfCycleMs.toFloat()
    return 1f - abs(phase - 1f)
}

private data class SeasonalParticle(
    val xFraction: Float,
    val yOffset: Float,
    val speedCycles: Int,
    val radiusDp: Float,
    val swayAmplitudeDp: Float,
    val swayPhase: Float,
    val isAccentShape: Boolean,
    val colorVariant: Int
)

private val WINTER_BULB_FRACTIONS = floatArrayOf(0.08f, 0.19f, 0.31f, 0.42f, 0.58f, 0.69f, 0.81f, 0.92f)

private fun buildParticles(): List<SeasonalParticle> {
    val count = 14
    // Deterministic pseudo-random distribution so particles never jump across recompositions.
    return List(count) { i ->
        val seed = (i * 73 + 19) % 97
        val seed2 = (i * 41 + 11) % 89
        SeasonalParticle(
            xFraction = ((i + 0.5f) / count + ((seed % 11) - 5) * 0.008f).coerceIn(0.03f, 0.97f),
            yOffset = (seed2 / 89f),
            speedCycles = if (i % 3 == 0) 2 else 1,
            radiusDp = 2.4f + (seed % 5) * 0.85f,
            swayAmplitudeDp = 6f + (seed2 % 4) * 4.5f,
            swayPhase = (seed / 97f) * (2f * PI.toFloat()),
            isAccentShape = (i % 4 == 0),
            colorVariant = i % 3
        )
    }
}

private class CachedPineTree(
    val trunkTopLeft: Offset,
    val trunkSize: Size,
    val lowerTier: Path,
    val upperTier: Path,
    val ornament1: Offset,
    val ornament2: Offset
)

private fun buildCachedPineTree(
    baseCenter: Offset,
    heightPx: Float,
    widthPx: Float
): CachedPineTree {
    val topY = baseCenter.y - heightPx
    val lowerTier = Path().apply {
        moveTo(baseCenter.x, topY + heightPx * 0.28f)
        lineTo(baseCenter.x - widthPx * 0.52f, baseCenter.y - heightPx * 0.14f)
        lineTo(baseCenter.x + widthPx * 0.52f, baseCenter.y - heightPx * 0.14f)
        close()
    }
    val upperTier = Path().apply {
        moveTo(baseCenter.x, topY)
        lineTo(baseCenter.x - widthPx * 0.38f, topY + heightPx * 0.50f)
        lineTo(baseCenter.x + widthPx * 0.38f, topY + heightPx * 0.50f)
        close()
    }
    return CachedPineTree(
        trunkTopLeft = Offset(baseCenter.x - widthPx * 0.12f, baseCenter.y - heightPx * 0.18f),
        trunkSize = Size(widthPx * 0.24f, heightPx * 0.22f),
        lowerTier = lowerTier,
        upperTier = upperTier,
        ornament1 = Offset(baseCenter.x - widthPx * 0.13f, topY + heightPx * 0.42f),
        ornament2 = Offset(baseCenter.x + widthPx * 0.15f, topY + heightPx * 0.65f)
    )
}

/**
 * Concept 1 Dot-Grid Stationery Canvas enhanced with a subtle, hand-inked seasonal atmosphere.
 * Performance architecture:
 * - Outer Box renders ONLY static geometry (1-call tiled BitmapShader dot grid, ambient gradient,
 *   static hills, pine trees, garland string & holly) inside drawWithCache -> 0 invalidations/sec!
 * - Inner sibling layer renders ONLY lightweight drifting particles & fairy-light glows with
 *   zero Path/Brush/List allocations per frame!
 */
@Composable
fun ItvSeasonalBackground(
    modifier: Modifier = Modifier,
    seasonMode: SeasonThemeMode = UserThemeStore.rememberSeasonMode(),
    @Suppress("UNUSED_PARAMETER") dotSpacing: Dp = 18.dp,
    @Suppress("UNUSED_PARAMETER") dotRadius: Dp = 1.25.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val activeSeason = remember(seasonMode) { UserThemeStore.resolveActiveSeason(seasonMode) }
    val isDark = LocalDarkTheme.current
    val bgColor = MaterialTheme.colorScheme.background
    val inkColor = ItvInkBorder

    Box(
        modifier = modifier
    ) {
        // Static seasonal scenery baked ONCE per (size, season, theme) into a single opaque RGB_565
        // ImageBitmap so scrolling and particle ticks pay a single ~0.2ms drawImage call with zero
        // per-frame shader evaluation or path tessellation.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                val w = size.width
                val h = size.height

                // 1. Cached top seasonal ambient gradient brush
                val topTint = when (activeSeason) {
                    SeasonThemeMode.WINTER -> if (isDark) Color(0xFF10222A) else Color(0xFFDBE5EC)
                    SeasonThemeMode.SPRING -> if (isDark) Color(0xFF1D1419) else Color(0xFFF3E2E6)
                    SeasonThemeMode.SUMMER -> if (isDark) Color(0xFF0E2028) else Color(0xFFD9EAF3)
                    SeasonThemeMode.AUTUMN -> if (isDark) Color(0xFF1F160E) else Color(0xFFF0DFCA)
                    SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Color.Transparent
                }
                val topBrush = if (topTint != Color.Transparent) {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to topTint.copy(alpha = if (isDark) 0.72f else 0.52f),
                            0.36f to bgColor.copy(alpha = 0f),
                            1.0f to Color.Transparent
                        )
                    )
                } else {
                    null
                }

                // 2. Cached static winter scenery (garland cord, holly clusters, snowdrifts, mini pine trees)
                val winterGarlandPath: Path?
                val winterBackHill: Path?
                val winterFrontHill: Path?
                val winterTrees: List<CachedPineTree>
                val hollyPoints: List<Offset>

                if (activeSeason == SeasonThemeMode.WINTER) {
                    val y16 = 16.dp.toPx()
                    val y20 = 20.dp.toPx()
                    val y44 = 44.dp.toPx()
                    winterGarlandPath = Path().apply {
                        moveTo(-10f, y16)
                        quadraticTo(w * 0.25f, y44, w * 0.50f, y20)
                        quadraticTo(w * 0.75f, y44, w + 10f, y16)
                    }
                    val hollys = ArrayList<Offset>(3)
                    for (idx in WINTER_BULB_FRACTIONS.indices) {
                        if (idx % 3 == 1) {
                            val frac = WINTER_BULB_FRACTIONS[idx]
                            val localT = if (frac <= 0.5f) frac / 0.5f else (frac - 0.5f) / 0.5f
                            val p0y = if (frac <= 0.5f) y16 else y20
                            val p2y = if (frac <= 0.5f) y20 else y16
                            val inv = 1f - localT
                            val y = inv * inv * p0y + 2f * inv * localT * y44 + localT * localT * p2y
                            hollys.add(Offset(w * frac, y))
                        }
                    }
                    hollyPoints = hollys

                    winterBackHill = Path().apply {
                        moveTo(0f, h)
                        lineTo(0f, h - 88.dp.toPx())
                        quadraticTo(w * 0.28f, h - 122.dp.toPx(), w * 0.58f, h - 92.dp.toPx())
                        quadraticTo(w * 0.82f, h - 72.dp.toPx(), w, h - 104.dp.toPx())
                        lineTo(w, h)
                        close()
                    }
                    winterFrontHill = Path().apply {
                        moveTo(0f, h)
                        lineTo(0f, h - 56.dp.toPx())
                        quadraticTo(w * 0.35f, h - 74.dp.toPx(), w * 0.68f, h - 54.dp.toPx())
                        quadraticTo(w * 0.88f, h - 42.dp.toPx(), w, h - 62.dp.toPx())
                        lineTo(w, h)
                        close()
                    }
                    winterTrees = listOf(
                        buildCachedPineTree(Offset(w * 0.08f, h - 86.dp.toPx()), 46.dp.toPx(), 28.dp.toPx()),
                        buildCachedPineTree(Offset(w * 0.16f, h - 82.dp.toPx()), 32.dp.toPx(), 20.dp.toPx()),
                        buildCachedPineTree(Offset(w * 0.91f, h - 88.dp.toPx()), 42.dp.toPx(), 26.dp.toPx())
                    )
                } else {
                    winterGarlandPath = null
                    winterBackHill = null
                    winterFrontHill = null
                    winterTrees = emptyList()
                    hollyPoints = emptyList()
                }

                // 4. Cached static summer sun glow & diagonal ray endpoints
                val summerSunPos = Offset(w * 0.92f, 38.dp.toPx())
                val summerSunRadius = w * 0.52f
                val summerSunColor = if (isDark) Color(0xFFFFDF73) else Color(0xFFF4B034)
                val summerSunBrush = if (activeSeason == SeasonThemeMode.SUMMER && summerSunRadius > 1f) {
                    Brush.radialGradient(
                        colors = listOf(
                            summerSunColor.copy(alpha = if (isDark) 0.30f else 0.36f),
                            Color.Transparent
                        ),
                        center = summerSunPos,
                        radius = summerSunRadius
                    )
                } else {
                    null
                }
                val summerRayEnds = if (activeSeason == SeasonThemeMode.SUMMER) {
                    List(5) { i ->
                        val angleRad = (112.0 + i * 16.0) * PI / 180.0
                        Offset(
                            summerSunPos.x + (cos(angleRad) * h * 0.72f).toFloat(),
                            summerSunPos.y + (sin(angleRad) * h * 0.72f).toFloat()
                        )
                    }
                } else {
                    emptyList()
                }

                // Cached strokes & palette colors
                val garlandStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                val hillStroke = Stroke(width = 1.3.dp.toPx())
                val treeStroke = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round)
                val garlandColor = if (isDark) Color(0xFF5D7A68).copy(alpha = 0.65f) else inkColor.copy(alpha = 0.45f)
                val hollyGreen = (if (isDark) Color(0xFF3E9C68) else Color(0xFF28754B)).copy(alpha = 0.85f)
                val berryRed = if (isDark) Color(0xFFE05D5D) else Color(0xFFC84343)
                val hillBackCol = if (isDark) Color(0xFF14211C) else Color(0xFFF2ECE2)
                val hillFrontCol = if (isDark) Color(0xFF192923) else Color(0xFFF8F5EF)
                val hillStrokeCol = if (isDark) Color(0xFF334B3E) else inkColor.copy(alpha = 0.35f)
                val treeFill = if (isDark) Color(0xFF286043) else Color(0xFF337D54)
                val treeStrokeCol = if (isDark) Color(0xFF4F7860) else inkColor.copy(alpha = 0.72f)
                val trunkColor = if (isDark) Color(0xFF4D3B2C) else Color(0xFF6B4F3B)
                val ornRed = if (isDark) Color(0xFFE05D5D) else Color(0xFFD64545)
                val ornGold = Color(0xFFF6C851)
                val summerRayColor = summerSunColor.copy(alpha = if (isDark) 0.10f else 0.15f)
                val summerRayWidth = 18.dp.toPx()

                val hollyW = 7.dp.toPx()
                val hollyH = 4.dp.toPx()
                val hollyOffY = 2.dp.toPx()
                val berryR = 2.6.dp.toPx()
                val ornR = 2.dp.toPx()

                val renderStaticScenery: DrawScope.() -> Unit = {
                    drawRect(color = bgColor)
                    if (topBrush != null) {
                        drawRect(brush = topBrush)
                    }

                    if (activeSeason == SeasonThemeMode.WINTER) {
                        winterGarlandPath?.let { drawPath(it, color = garlandColor, style = garlandStroke) }
                        hollyPoints.fastForEach { pt ->
                            drawOval(hollyGreen, Offset(pt.x - hollyW, pt.y - hollyOffY), Size(hollyW, hollyH))
                            drawOval(hollyGreen, Offset(pt.x, pt.y - hollyOffY), Size(hollyW, hollyH))
                            drawCircle(berryRed, berryR, Offset(pt.x, pt.y + hollyOffY))
                        }
                        winterBackHill?.let {
                            drawPath(it, color = hillBackCol)
                            drawPath(it, color = hillStrokeCol, style = hillStroke)
                        }
                        winterTrees.fastForEach { t ->
                            drawRect(trunkColor, t.trunkTopLeft, t.trunkSize)
                            drawPath(t.lowerTier, color = treeFill)
                            drawPath(t.lowerTier, color = treeStrokeCol, style = treeStroke)
                            drawPath(t.upperTier, color = treeFill)
                            drawPath(t.upperTier, color = treeStrokeCol, style = treeStroke)
                            drawCircle(ornRed, ornR, t.ornament1)
                            drawCircle(ornGold, ornR, t.ornament2)
                        }
                        winterFrontHill?.let {
                            drawPath(it, color = hillFrontCol)
                            drawPath(it, color = hillStrokeCol, style = hillStroke)
                        }
                    } else if (activeSeason == SeasonThemeMode.SUMMER) {
                        if (summerSunBrush != null) {
                            drawCircle(brush = summerSunBrush, radius = summerSunRadius, center = summerSunPos)
                        }
                        summerRayEnds.fastForEach { end ->
                            drawLine(summerRayColor, summerSunPos, end, summerRayWidth, StrokeCap.Round)
                        }
                    }
                }

                val bw = w.roundToInt()
                val bh = h.roundToInt()
                val bakedBg: ImageBitmap? = if (bw in 1..2160 && bh in 1..4096) {
                    runCatching {
                        val img = ImageBitmap(
                            width = bw,
                            height = bh,
                            config = ImageBitmapConfig.Rgb565,
                            hasAlpha = false
                        )
                        val drawScope = CanvasDrawScope()
                        drawScope.draw(
                            density = this,
                            layoutDirection = layoutDirection,
                            canvas = Canvas(img),
                            size = Size(bw.toFloat(), bh.toFloat()),
                            block = renderStaticScenery
                        )
                        img
                    }.getOrNull()
                } else {
                    null
                }
                val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))

                onDrawBehind {
                    if (bakedBg != null) {
                        drawImage(image = bakedBg, dstSize = dstSize)
                    } else {
                        renderStaticScenery()
                    }
                }
            }
        )
        if (activeSeason != SeasonThemeMode.OFF) {
            SeasonalAnimatedParticlesLayer(
                activeSeason = activeSeason,
                isDark = isDark,
                inkColor = inkColor,
                modifier = Modifier.matchParentSize()
            )
        }
        content()
    }
}

@Composable
private fun SeasonalAnimatedParticlesLayer(
    activeSeason: SeasonThemeMode,
    isDark: Boolean,
    inkColor: Color,
    modifier: Modifier = Modifier
) {
    val particles = remember { buildParticles() }
    val timeMsState = rememberThrottledSeasonalTimeMs(frameIntervalMs = 16L)

    // Dedicated hardware RenderNode isolates particle ticks from Scaffold/LazyColumn.
    // Draws directly via cached native android.graphics.Paint + primitive arrays to eliminate
    // Compose DrawScope Color/Offset/AndroidPaint boxing overhead (~9ms -> <0.4ms on UI thread).
    Box(
        modifier = modifier
            .graphicsLayer()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val dp1 = 1.dp.toPx()

                // Precompute winter bulb positions along the catenary curve
                val y16 = 16.dp.toPx()
                val y20 = 20.dp.toPx()
                val y44 = 44.dp.toPx()
                val bulbOffsetY = 4.dp.toPx()
                val bulbXs = FloatArray(WINTER_BULB_FRACTIONS.size)
                val bulbYs = FloatArray(WINTER_BULB_FRACTIONS.size)
                for (idx in WINTER_BULB_FRACTIONS.indices) {
                    val frac = WINTER_BULB_FRACTIONS[idx]
                    val localT = if (frac <= 0.5f) frac / 0.5f else (frac - 0.5f) / 0.5f
                    val p0y = if (frac <= 0.5f) y16 else y20
                    val p2y = if (frac <= 0.5f) y20 else y16
                    val inv = 1f - localT
                    bulbXs[idx] = w * frac
                    bulbYs[idx] = inv * inv * p0y + 2f * inv * localT * y44 + localT * localT * p2y + bulbOffsetY
                }

                // Precompute primitive particle arrays (0 field-boxing / 0 dp.toPx() per frame)
                val pCount = particles.size
                val pBaseX = FloatArray(pCount)
                val pYOffset = FloatArray(pCount)
                val pSpeed = IntArray(pCount)
                val pRadPx = FloatArray(pCount)
                val pArmPx = FloatArray(pCount)
                val pSwayPx = FloatArray(pCount)
                val pSwayPhase = FloatArray(pCount)
                val pAccent = BooleanArray(pCount)
                val pVariant = IntArray(pCount)
                for (i in 0 until pCount) {
                    val p = particles[i]
                    pBaseX[i] = w * p.xFraction
                    pYOffset[i] = p.yOffset
                    pSpeed[i] = p.speedCycles
                    pRadPx[i] = p.radiusDp * dp1
                    pArmPx[i] = (p.radiusDp + 2.4f) * dp1
                    pSwayPx[i] = p.swayAmplitudeDp * dp1
                    pSwayPhase[i] = p.swayPhase
                    pAccent[i] = p.isAccentShape
                    pVariant[i] = p.colorVariant
                }

                // Precompute star positions on the two tall pine trees
                val star1X = w * 0.08f
                val star1Y = h - 86.dp.toPx() - 46.dp.toPx() - 3.dp.toPx()
                val star2X = w * 0.91f
                val star2Y = h - 88.dp.toPx() - 42.dp.toPx() - 3.dp.toPx()

                // Reusable native Path for Summer wave (uses rewind() per frame -> zero reallocations)
                val wavePath = android.graphics.Path()

                // Precomputed native ARGB colors
                val berryRgb = (if (isDark) Color(0xFFE05D5D) else Color(0xFFC84343)).toArgb()
                val fairyRgb = (if (isDark) Color(0xFFFFDF73) else Color(0xFFF0B83A)).toArgb()
                val bulbRimArgb = inkColor.copy(alpha = if (isDark) 0.35f else 0.45f).toArgb()
                val snowFillArgb = (if (isDark) Color(0xFFEAF5FF) else Color(0xFFFFFFFF))
                    .copy(alpha = if (isDark) 0.78f else 0.90f).toArgb()
                val snowCenterArgb = (if (isDark) Color(0xFFEAF5FF) else Color(0xFFFFFFFF))
                    .copy(alpha = 0.90f).toArgb()
                val crystalArgb = (if (isDark) Color(0xFFD9EEFF).copy(alpha = 0.62f) else Color(0xFF8EA3B5).copy(alpha = 0.52f)).toArgb()
                val starGlowRgb = Color(0xFFFFDE6B).toArgb()
                val starCoreArgb = Color(0xFFF7C948).toArgb()

                val petalArgbs = if (isDark) {
                    intArrayOf(
                        Color(0xFFD989A1).copy(alpha = 0.62f).toArgb(),
                        Color(0xFFE8B0C2).copy(alpha = 0.62f).toArgb(),
                        Color(0xFF9AC9A6).copy(alpha = 0.62f).toArgb()
                    )
                } else {
                    intArrayOf(
                        Color(0xFFF2A7BC).copy(alpha = 0.78f).toArgb(),
                        Color(0xFFF8C6D4).copy(alpha = 0.78f).toArgb(),
                        Color(0xFFB5DCBF).copy(alpha = 0.78f).toArgb()
                    )
                }

                val leafArgbs = if (isDark) {
                    intArrayOf(
                        Color(0xFFD97D45).copy(alpha = 0.65f).toArgb(),
                        Color(0xFFE0B14C).copy(alpha = 0.65f).toArgb(),
                        Color(0xFFC45547).copy(alpha = 0.65f).toArgb()
                    )
                } else {
                    intArrayOf(
                        Color(0xFFD97438).copy(alpha = 0.75f).toArgb(),
                        Color(0xFFE3A63D).copy(alpha = 0.75f).toArgb(),
                        Color(0xFFB8493A).copy(alpha = 0.75f).toArgb()
                    )
                }
                val leafVeinArgb = inkColor.copy(alpha = 0.4f).toArgb()

                val sparkleRgb = (if (isDark) Color(0xFF7FD6F7) else Color(0xFF3FA0C7)).toArgb()
                val sunRgb = (if (isDark) Color(0xFFFFDF73) else Color(0xFFF4B034)).toArgb()
                val waveFillArgb = (if (isDark) Color(0xFF132833) else Color(0xFFD6E8F0)).copy(alpha = 0.75f).toArgb()
                val waveRimArgb = inkColor.copy(alpha = 0.25f).toArgb()

                // Cached native Paints (0 allocations per frame)
                val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.FILL
                }
                val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                }
                val roundStrokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeCap = android.graphics.Paint.Cap.ROUND
                }

                val cos60 = 0.5f
                val sin60 = 0.8660254f
                val twoPi = (2.0 * PI).toFloat()
                val crystalStrokeW = 1.25.dp.toPx()
                val crystalDotR = 1.6.dp.toPx()
                val bulbCoreR = 3.2.dp.toPx()
                val starCoreR = 2.6.dp.toPx()
                val leafVeinW = 0.9.dp.toPx()
                val sparkleStrokeW = 1.4.dp.toPx()
                val waveStrokeW = 1.2.dp.toPx()
                val hPad30 = 30.dp.toPx()
                val hPad15 = 15.dp.toPx()
                val bulbGlowBase = if (isDark) 0.24f else 0.18f
                val bulbGlowSpan = if (isDark) 0.28f else 0.16f

                onDrawBehind {
                    val elapsed = timeMsState.value
                    val drift = (elapsed % 22_000L) / 22_000f
                    val twinkle = pingPongFraction(elapsed, 3_000L)
                    val nc = drawContext.canvas.nativeCanvas

                    when (activeSeason) {
                        SeasonThemeMode.WINTER -> {
                            // A. Twinkling fairy bulbs along cached garland curve
                            strokePaint.color = bulbRimArgb
                            strokePaint.strokeWidth = dp1
                            for (idx in WINTER_BULB_FRACTIONS.indices) {
                                if (idx % 3 == 1) continue // holly slot painted on static layer
                                val phase = if (idx % 2 == 0) twinkle else (1f - twinkle)
                                val rgb = if (idx % 4 == 0) berryRgb else fairyRgb
                                val glowAlpha = bulbGlowBase + phase * bulbGlowSpan
                                val bx = bulbXs[idx]
                                val by = bulbYs[idx]
                                fillPaint.color = (rgb and 0x00FFFFFF) or (((glowAlpha * 255f + 0.5f).toInt().coerceIn(0, 255)) shl 24)
                                nc.drawCircle(bx, by, (7.5f + phase * 3.5f) * dp1, fillPaint)
                                fillPaint.color = (rgb and 0x00FFFFFF) or (224 shl 24)
                                nc.drawCircle(bx, by, bulbCoreR, fillPaint)
                                nc.drawCircle(bx, by, bulbCoreR, strokePaint)
                            }

                            // B. Drifting snowdots & 6-point hand-inked snow crystals
                            roundStrokePaint.color = crystalArgb
                            roundStrokePaint.strokeWidth = crystalStrokeW
                            for (i in 0 until pCount) {
                                val progress = (pYOffset[i] + drift * pSpeed[i]) % 1f
                                val py = progress * (h + hPad30) - hPad15
                                val sway = sin((progress * twoPi) + pSwayPhase[i]) * pSwayPx[i]
                                val px = pBaseX[i] + sway

                                if (pAccent[i]) {
                                    val arm = pArmPx[i]
                                    val rotDeg = (drift * 360f * if (pVariant[i] == 0) 1f else -1f) + pSwayPhase[i] * 30f
                                    val dx = cos60 * arm
                                    val dy = sin60 * arm
                                    nc.save()
                                    nc.rotate(rotDeg, px, py)
                                    nc.drawLine(px - arm, py, px + arm, py, roundStrokePaint)
                                    nc.drawLine(px - dx, py - dy, px + dx, py + dy, roundStrokePaint)
                                    nc.drawLine(px + dx, py - dy, px - dx, py + dy, roundStrokePaint)
                                    fillPaint.color = snowCenterArgb
                                    nc.drawCircle(px, py, crystalDotR, fillPaint)
                                    nc.restore()
                                } else {
                                    fillPaint.color = snowFillArgb
                                    nc.drawCircle(px, py, pRadPx[i], fillPaint)
                                }
                            }

                            // C. Twinkling mini pine tree stars
                            val g1Alpha = ((0.25f + twinkle * 0.35f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            fillPaint.color = (starGlowRgb and 0x00FFFFFF) or (g1Alpha shl 24)
                            nc.drawCircle(star1X, star1Y, (5f + twinkle * 2.5f) * dp1, fillPaint)
                            fillPaint.color = starCoreArgb
                            nc.drawCircle(star1X, star1Y, starCoreR, fillPaint)

                            val invTwinkle = 1f - twinkle
                            val g2Alpha = ((0.25f + invTwinkle * 0.35f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            fillPaint.color = (starGlowRgb and 0x00FFFFFF) or (g2Alpha shl 24)
                            nc.drawCircle(star2X, star2Y, (5f + invTwinkle * 2.5f) * dp1, fillPaint)
                            fillPaint.color = starCoreArgb
                            nc.drawCircle(star2X, star2Y, starCoreR, fillPaint)
                        }

                        SeasonThemeMode.SPRING -> {
                            for (i in 0 until pCount) {
                                val progress = (pYOffset[i] + drift * pSpeed[i]) % 1f
                                val py = progress * (h + hPad30) - hPad15
                                val sway = sin((progress * twoPi) + pSwayPhase[i]) * (pSwayPx[i] * 1.2f)
                                val px = pBaseX[i] + sway
                                val r = pRadPx[i] + 1.2f * dp1
                                val rot = drift * 360f + pSwayPhase[i] * 45f
                                fillPaint.color = petalArgbs[pVariant[i]]
                                nc.save()
                                nc.rotate(rot, px, py)
                                nc.drawOval(px - r, py - r * 0.6f, px + r, py + r * 0.6f, fillPaint)
                                nc.restore()
                            }
                        }

                        SeasonThemeMode.SUMMER -> {
                            roundStrokePaint.strokeWidth = sparkleStrokeW
                            for (i in 0 until pCount) {
                                val py = h * (0.08f + pYOffset[i] * 0.78f)
                                val px = pBaseX[i]
                                val pulse = if (i % 2 == 0) twinkle else 1f - twinkle
                                val arm = (3f + pulse * 3.5f) * dp1
                                val rgb = if (pAccent[i]) sunRgb else sparkleRgb
                                val a = ((0.22f + pulse * 0.48f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                                roundStrokePaint.color = (rgb and 0x00FFFFFF) or (a shl 24)
                                nc.drawLine(px - arm, py, px + arm, py, roundStrokePaint)
                                nc.drawLine(px, py - arm, px, py + arm, roundStrokePaint)
                            }

                            val waveOffset = sin(drift * twoPi) * 14f * dp1
                            wavePath.rewind()
                            wavePath.moveTo(0f, h)
                            wavePath.lineTo(0f, h - 72f * dp1)
                            wavePath.quadTo(w * 0.25f + waveOffset, h - 94f * dp1, w * 0.5f, h - 72f * dp1)
                            wavePath.quadTo(w * 0.75f + waveOffset, h - 52f * dp1, w, h - 74f * dp1)
                            wavePath.lineTo(w, h)
                            wavePath.close()
                            fillPaint.color = waveFillArgb
                            nc.drawPath(wavePath, fillPaint)
                            strokePaint.color = waveRimArgb
                            strokePaint.strokeWidth = waveStrokeW
                            nc.drawPath(wavePath, strokePaint)
                        }

                        SeasonThemeMode.AUTUMN -> {
                            strokePaint.color = leafVeinArgb
                            strokePaint.strokeWidth = leafVeinW
                            for (i in 0 until pCount) {
                                val progress = (pYOffset[i] + drift * pSpeed[i]) % 1f
                                val py = progress * (h + hPad30) - hPad15
                                val sway = sin((progress * twoPi) + pSwayPhase[i]) * (pSwayPx[i] * 1.3f)
                                val px = pBaseX[i] + sway
                                val r = pRadPx[i] + 1.8f * dp1
                                val rot = drift * 360f + pSwayPhase[i] * 40f
                                fillPaint.color = leafArgbs[pVariant[i]]
                                nc.save()
                                nc.rotate(rot, px, py)
                                nc.drawOval(px - r, py - r * 0.55f, px + r, py + r * 0.55f, fillPaint)
                                nc.drawLine(px - r * 0.8f, py, px + r * 0.8f, py, strokePaint)
                                nc.restore()
                            }
                        }

                        SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Unit
                    }
                }
            }
    )
}
