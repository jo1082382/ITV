package com.example.itv.presentation.components

import android.util.LruCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import com.example.itv.infrastructure.theme.SeasonThemeMode
import com.example.itv.infrastructure.theme.UserThemeStore
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared LRU cache of pre-rasterized static seasonal decorations (signboard surfaces, title plaques,
 * calendar banners, rooftop accents) so dashed borders and curved Bezier snow/blossom/wave paths
 * never generate per-frame Skia SW Path Masks on RenderThread.
 */
private object SeasonalDecorBitmapCache {
    private val cache = LruCache<String, ImageBitmap>(48)
    private val drawScope = CanvasDrawScope()

    fun getOrCreate(
        key: String,
        widthPx: Int,
        heightPx: Int,
        density: Density,
        layoutDirection: LayoutDirection,
        render: DrawScope.() -> Unit
    ): ImageBitmap? {
        if (widthPx !in 1..1600 || heightPx !in 1..800) return null
        cache.get(key)?.let { return it }
        return runCatching {
            val bitmap = ImageBitmap(widthPx, heightPx, ImageBitmapConfig.Argb8888)
            drawScope.draw(
                density = density,
                layoutDirection = layoutDirection,
                canvas = Canvas(bitmap),
                size = Size(widthPx.toFloat(), heightPx.toFloat()),
                block = render
            )
            cache.put(key, bitmap)
            bitmap
        }.getOrNull()
    }
}

// Flat primitive arrays for foreground drifting specks (zero Triple/List boxing!)
private val FG_X_FRACTIONS = floatArrayOf(0.06f, 0.93f, 0.11f, 0.89f, 0.24f, 0.76f)
private val FG_Y_OFFSETS = floatArrayOf(0.08f, 0.22f, 0.48f, 0.61f, 0.78f, 0.35f)
private val FG_SPEEDS = intArrayOf(1, 2, 1, 1, 2, 1)

private class CachedRoofTree(
    val lower: Path,
    val upper: Path,
    val orn1: Offset,
    val orn2: Offset,
    val topAccent: Offset,
    val isChristmas: Boolean
)

private fun buildRoofTree(base: Offset, height: Float, width: Float, dp1: Float, isChristmas: Boolean): CachedRoofTree {
    val topY = base.y - height
    val lower = Path().apply {
        moveTo(base.x, topY + height * 0.25f)
        lineTo(base.x - width * 0.52f, base.y)
        lineTo(base.x + width * 0.52f, base.y)
        close()
    }
    val upper = Path().apply {
        moveTo(base.x, topY)
        lineTo(base.x - width * 0.38f, topY + height * 0.55f)
        lineTo(base.x + width * 0.38f, topY + height * 0.55f)
        close()
    }
    return CachedRoofTree(
        lower = lower,
        upper = upper,
        orn1 = Offset(base.x - width * 0.14f, topY + height * 0.45f),
        orn2 = Offset(base.x + width * 0.15f, topY + height * 0.72f),
        topAccent = if (isChristmas) Offset(base.x, topY - 2f * dp1) else Offset(base.x, topY + 2f * dp1),
        isChristmas = isChristmas
    )
}

/**
 * Piece 2: Cute Roof-Top seasonal decoration perched directly atop a tactile card's upper border.
 * All Paths and Strokes are cached inside drawWithCache so scrolling never reallocates geometry.
 */
@Composable
fun ItvSeasonalRoofTopAccent(
    modifier: Modifier = Modifier,
    seasonMode: SeasonThemeMode = UserThemeStore.rememberSeasonMode()
) {
    val activeSeason = remember(seasonMode) { UserThemeStore.resolveActiveSeason(seasonMode) }
    if (activeSeason == SeasonThemeMode.OFF) return

    val isDark = LocalDarkTheme.current
    val inkColor = ItvInkBorder

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val dp1 = 1.dp.toPx()
                val stroke = Stroke(width = 1.6f * dp1, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val treeStroke = Stroke(width = 1.4f * dp1, join = StrokeJoin.Round)
                val twigStroke = Stroke(width = 2.2f * dp1, cap = StrokeCap.Round)
                val sunRimStroke = Stroke(width = 1.5f * dp1)
                val cloudStroke = Stroke(width = 1.4f * dp1, cap = StrokeCap.Round)

                val snowPath = if (activeSeason == SeasonThemeMode.WINTER) {
                    Path().apply {
                        moveTo(w * 0.08f, h)
                        quadraticTo(w * 0.19f, h - 9f * dp1, w * 0.30f, h)
                        moveTo(w * 0.42f, h)
                        quadraticTo(w * 0.54f, h - 7f * dp1, w * 0.66f, h)
                        moveTo(w * 0.74f, h)
                        quadraticTo(w * 0.84f, h - 8f * dp1, w * 0.93f, h)
                    }
                } else null

                val roofTrees = if (activeSeason == SeasonThemeMode.WINTER) {
                    listOf(
                        buildRoofTree(Offset(w * 0.14f, h), 24f * dp1, 17f * dp1, dp1, isChristmas = true),
                        buildRoofTree(Offset(w * 0.87f, h), 20f * dp1, 14f * dp1, dp1, isChristmas = false)
                    )
                } else emptyList()

                val springTwig = if (activeSeason == SeasonThemeMode.SPRING) {
                    Path().apply {
                        moveTo(w * 0.08f, h)
                        quadraticTo(w * 0.15f, h - 14f * dp1, w * 0.28f, h - 10f * dp1)
                    }
                } else null

                val summerCloudArc = if (activeSeason == SeasonThemeMode.SUMMER) {
                    Path().apply {
                        moveTo(w * 0.08f, h)
                        quadraticTo(w * 0.14f, h - 13f * dp1, w * 0.20f, h - 15f * dp1)
                        quadraticTo(w * 0.27f, h - 13f * dp1, w * 0.31f, h)
                    }
                } else null

                val snowColor = if (isDark) Color(0xFFDDEBF5) else Color(0xFFFFFFFF)
                val treeFill = if (isDark) Color(0xFF2B6947) else Color(0xFF2F7D52)
                val branchColor = if (isDark) Color(0xFF9C7B63) else Color(0xFF6B4F3B)
                val sunColor = if (isDark) Color(0xFFFFD85E) else Color(0xFFF6B73C)
                val cloudColor = if (isDark) Color(0xFFD6E8F2) else Color.White

                val renderRoofTop: DrawScope.() -> Unit = {
                    when (activeSeason) {
                        SeasonThemeMode.WINTER -> {
                            snowPath?.let {
                                drawPath(it, color = snowColor)
                                drawPath(it, color = inkColor, style = stroke)
                            }
                            roofTrees.fastForEach { t ->
                                drawPath(t.lower, treeFill)
                                drawPath(t.lower, inkColor, style = treeStroke)
                                drawPath(t.upper, treeFill)
                                drawPath(t.upper, inkColor, style = treeStroke)
                                if (t.isChristmas) {
                                    drawCircle(Color(0xFFD94A4A), 1.9f * dp1, t.orn1)
                                    drawCircle(Color(0xFFF6C851), 1.9f * dp1, t.orn2)
                                    drawCircle(Color(0xFFF7C948), 2.5f * dp1, t.topAccent)
                                } else {
                                    drawCircle(Color.White, 2.2f * dp1, t.topAccent)
                                }
                            }
                        }
                        SeasonThemeMode.SPRING -> {
                            springTwig?.let { drawPath(it, color = branchColor, style = twigStroke) }
                            drawBlossomCluster(Offset(w * 0.15f, h - 12f * dp1), 6.5f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(w * 0.25f, h - 10f * dp1), 5.5f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(w * 0.86f, h - 7f * dp1), 6f * dp1, isDark, inkColor)
                        }
                        SeasonThemeMode.SUMMER -> {
                            val sunCenter = Offset(w * 0.86f, h - 2f * dp1)
                            val r1 = 13f * dp1
                            val r2 = 20f * dp1
                            for (i in 0..6) {
                                val rad = (195.0 + i * 25.0) * PI / 180.0
                                val c = cos(rad).toFloat()
                                val s = sin(rad).toFloat()
                                drawLine(
                                    color = sunColor,
                                    start = Offset(sunCenter.x + c * r1, sunCenter.y + s * r1),
                                    end = Offset(sunCenter.x + c * r2, sunCenter.y + s * r2),
                                    strokeWidth = 2f * dp1,
                                    cap = StrokeCap.Round
                                )
                            }
                            drawCircle(color = sunColor, radius = 10f * dp1, center = sunCenter)
                            drawCircle(color = inkColor, radius = 10f * dp1, center = sunCenter, style = sunRimStroke)

                            drawCircle(cloudColor, 8f * dp1, Offset(w * 0.14f, h - 3f * dp1))
                            drawCircle(cloudColor, 10f * dp1, Offset(w * 0.20f, h - 6f * dp1))
                            drawCircle(cloudColor, 7.5f * dp1, Offset(w * 0.26f, h - 3f * dp1))
                            summerCloudArc?.let { drawPath(it, color = inkColor, style = cloudStroke) }
                        }
                        SeasonThemeMode.AUTUMN -> {
                            drawAutumnLeafMotif(Offset(w * 0.15f, h - 8f * dp1), 8f * dp1, -22f, Color(0xFFD96432), inkColor)
                            drawAutumnLeafMotif(Offset(w * 0.24f, h - 6f * dp1), 7f * dp1, 18f, Color(0xFFE6A835), inkColor)
                            drawAutumnLeafMotif(Offset(w * 0.85f, h - 8f * dp1), 8f * dp1, 24f, Color(0xFFC44536), inkColor)
                        }
                        SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Unit
                    }
                }

                val bw = w.roundToInt()
                val bh = h.roundToInt()
                val baked = SeasonalDecorBitmapCache.getOrCreate(
                    key = "roof|${activeSeason.name}|$isDark|${inkColor.toArgb()}|${bw}x${bh}",
                    widthPx = bw,
                    heightPx = bh,
                    density = this,
                    layoutDirection = layoutDirection,
                    render = renderRoofTop
                )
                val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))

                onDrawBehind {
                    if (baked != null) {
                        drawImage(image = baked, dstSize = dstSize)
                    } else {
                        renderRoofTop()
                    }
                }
            }
    )
}

/**
 * Piece 1: Two-Tier Postcard Calendar Top Banner.
 * Decorates ONLY the top month-header strip with seasonal scenery while keeping the calendar
 * grid below 100% pure crisp white for maximum contrast.
 * Uses drawWithCache with zero infinite animations inside the LazyColumn for 0fps idle cost!
 */
@Composable
fun ItvSeasonalCalendarBanner(
    modifier: Modifier = Modifier,
    seasonMode: SeasonThemeMode = UserThemeStore.rememberSeasonMode(),
    content: @Composable BoxScope.() -> Unit
) {
    val activeSeason = remember(seasonMode) { UserThemeStore.resolveActiveSeason(seasonMode) }
    val isDark = LocalDarkTheme.current
    val inkColor = ItvInkBorder
    val cardBg = ItvCardSurface

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawWithCache {
                if (activeSeason == SeasonThemeMode.OFF) {
                    return@drawWithCache onDrawBehind {}
                }
                val w = size.width
                val h = size.height
                val dp1 = 1.dp.toPx()

                val (topColor, bottomColor) = when (activeSeason) {
                    SeasonThemeMode.WINTER -> if (isDark) {
                        Color(0xFF142833) to Color(0xFF1A2F2B)
                    } else {
                        Color(0xFFDCE8F2) to Color(0xFFEDF3F7)
                    }
                    SeasonThemeMode.SPRING -> if (isDark) {
                        Color(0xFF2B1C24) to Color(0xFF221E20)
                    } else {
                        Color(0xFFFCE8EE) to Color(0xFFFFF5F8)
                    }
                    SeasonThemeMode.SUMMER -> if (isDark) {
                        Color(0xFF112836) to Color(0xFF172C2B)
                    } else {
                        Color(0xFFD6EEFA) to Color(0xFFECF7FC)
                    }
                    SeasonThemeMode.AUTUMN -> if (isDark) {
                        Color(0xFF2B1E14) to Color(0xFF231D17)
                    } else {
                        Color(0xFFF8E7D2) to Color(0xFFFDF4E8)
                    }
                    SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Color.Transparent to Color.Transparent
                }
                val skyBrush = Brush.verticalGradient(listOf(topColor, bottomColor))

                val garlandPath = if (activeSeason == SeasonThemeMode.WINTER) {
                    Path().apply {
                        moveTo(0f, 6f * dp1)
                        quadraticTo(w * 0.25f, 18f * dp1, w * 0.5f, 8f * dp1)
                        quadraticTo(w * 0.75f, 18f * dp1, w, 6f * dp1)
                    }
                } else null

                val waveTopY = h - 7f * dp1
                val snowEdgePath = if (activeSeason == SeasonThemeMode.WINTER) {
                    Path().apply {
                        moveTo(0f, h)
                        lineTo(0f, waveTopY)
                        quadraticTo(w * 0.16f, h - 12f * dp1, w * 0.34f, waveTopY)
                        quadraticTo(w * 0.52f, h - 2f * dp1, w * 0.70f, waveTopY)
                        quadraticTo(w * 0.86f, h - 12f * dp1, w, waveTopY)
                        lineTo(w, h)
                        close()
                    }
                } else null

                val waveStrokePath = if (activeSeason == SeasonThemeMode.WINTER) {
                    Path().apply {
                        moveTo(0f, waveTopY)
                        quadraticTo(w * 0.16f, h - 12f * dp1, w * 0.34f, waveTopY)
                        quadraticTo(w * 0.52f, h - 2f * dp1, w * 0.70f, waveTopY)
                        quadraticTo(w * 0.86f, h - 12f * dp1, w, waveTopY)
                    }
                } else null

                val garlandStroke = Stroke(1.2f * dp1)
                val waveStroke = Stroke(1.3f * dp1)
                val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                val rayColor = (if (isDark) Color(0xFFFFE07D) else Color(0xFFF6B73C))
                    .copy(alpha = if (isDark) 0.13f else 0.19f)

                val renderBanner: DrawScope.() -> Unit = {
                    drawRect(brush = skyBrush)

                    when (activeSeason) {
                        SeasonThemeMode.WINTER -> {
                            garlandPath?.let { drawPath(it, color = inkColor.copy(alpha = 0.4f), style = garlandStroke) }
                            val bulbY = 13f * dp1
                            val gold = Color(0xFFF6C64C)
                            val red = Color(0xFFD94A4A)
                            // Warm glowing static fairy lights
                            drawCircle(gold.copy(alpha = 0.34f), 6.5f * dp1, Offset(w * 0.16f, bulbY))
                            drawCircle(gold, 2.5f * dp1, Offset(w * 0.16f, bulbY))
                            drawCircle(red.copy(alpha = 0.32f), 6.2f * dp1, Offset(w * 0.34f, bulbY))
                            drawCircle(red, 2.5f * dp1, Offset(w * 0.34f, bulbY))
                            drawCircle(gold.copy(alpha = 0.34f), 6.5f * dp1, Offset(w * 0.66f, bulbY))
                            drawCircle(gold, 2.5f * dp1, Offset(w * 0.66f, bulbY))
                            drawCircle(red.copy(alpha = 0.32f), 6.2f * dp1, Offset(w * 0.84f, bulbY))
                            drawCircle(red, 2.5f * dp1, Offset(w * 0.84f, bulbY))

                            val dotCol = Color.White.copy(alpha = if (isDark) 0.55f else 0.9f)
                            val dotR = 2f * dp1
                            drawCircle(dotCol, dotR, Offset(w * 0.22f, h * 0.52f))
                            drawCircle(dotCol, dotR, Offset(w * 0.78f, h * 0.45f))
                            drawCircle(dotCol, dotR, Offset(w * 0.28f, h * 0.30f))
                            drawCircle(dotCol, dotR, Offset(w * 0.72f, h * 0.68f))

                            snowEdgePath?.let { drawPath(it, color = cardBg) }
                            waveStrokePath?.let { drawPath(it, color = inkColor.copy(alpha = 0.35f), style = waveStroke) }
                        }
                        SeasonThemeMode.SPRING -> {
                            drawBlossomCluster(Offset(w * 0.05f, h * 0.25f), 8f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(w * 0.14f, h * 0.18f), 5.5f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(w * 0.94f, h * 0.26f), 7.5f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(w * 0.85f, h * 0.18f), 5f * dp1, isDark, inkColor)
                            drawLine(inkColor.copy(alpha = 0.32f), Offset(12f * dp1, h - dp1), Offset(w - 12f * dp1, h - dp1), 1.2f * dp1, pathEffect = dashedEffect)
                        }
                        SeasonThemeMode.SUMMER -> {
                            for (i in 0..3) {
                                val startX = w * (0.76f + i * 0.07f)
                                drawLine(rayColor, Offset(startX, 0f), Offset(startX - 42f * dp1, h), 10f * dp1)
                            }
                            drawLine(inkColor.copy(alpha = 0.32f), Offset(12f * dp1, h - dp1), Offset(w - 12f * dp1, h - dp1), 1.2f * dp1, pathEffect = dashedEffect)
                        }
                        SeasonThemeMode.AUTUMN -> {
                            drawAutumnLeafMotif(Offset(w * 0.08f, h * 0.25f), 7f * dp1, -30f, Color(0xFFD96432), inkColor)
                            drawAutumnLeafMotif(Offset(w * 0.18f, h * 0.22f), 5.5f * dp1, 20f, Color(0xFFE6A835), inkColor)
                            drawAutumnLeafMotif(Offset(w * 0.92f, h * 0.26f), 7f * dp1, 28f, Color(0xFFC44536), inkColor)
                            drawAutumnLeafMotif(Offset(w * 0.82f, h * 0.20f), 5.5f * dp1, -18f, Color(0xFFE6A835), inkColor)
                            drawLine(inkColor.copy(alpha = 0.32f), Offset(12f * dp1, h - dp1), Offset(w - 12f * dp1, h - dp1), 1.2f * dp1, pathEffect = dashedEffect)
                        }
                        SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Unit
                    }
                }

                val bw = w.roundToInt()
                val bh = h.roundToInt()
                val baked = SeasonalDecorBitmapCache.getOrCreate(
                    key = "banner|${activeSeason.name}|$isDark|${inkColor.toArgb()}|${cardBg.toArgb()}|${bw}x${bh}",
                    widthPx = bw,
                    heightPx = bh,
                    density = this,
                    layoutDirection = layoutDirection,
                    render = renderBanner
                )
                val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))

                onDrawBehind {
                    if (baked != null) {
                        drawImage(image = baked, dstSize = dstSize)
                    } else {
                        renderBanner()
                    }
                }
            }
            .padding(
                start = 14.dp,
                end = 14.dp,
                top = 8.dp,
                bottom = if (activeSeason == SeasonThemeMode.WINTER) 10.dp else 8.dp
            ),
        content = content
    )
}

/**
 * Piece 3: Touch-passthrough subtle foreground seasonal layer.
 * Draws via cached native android.graphics.Paint on nativeCanvas for near-zero UI thread draw cost.
 */
@Composable
fun ItvSeasonalForegroundOverlay(
    modifier: Modifier = Modifier,
    seasonMode: SeasonThemeMode = UserThemeStore.rememberSeasonMode()
) {
    val activeSeason = remember(seasonMode) { UserThemeStore.resolveActiveSeason(seasonMode) }
    if (activeSeason == SeasonThemeMode.OFF) return

    val isDark = LocalDarkTheme.current
    val timeMsState = rememberThrottledSeasonalTimeMs(frameIntervalMs = 16L)

    // Dedicated hardware RenderNode isolates foreground specks from content below
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val dp1 = 1.dp.toPx()
                val twoPi = (2.0 * PI).toFloat()

                val snowArgb = (if (isDark) Color(0xFFEAF6FF) else Color(0xFFFFFFFF)).copy(alpha = 0.62f).toArgb()
                val pinkArgb = (if (isDark) Color(0xFFE8A4BA) else Color(0xFFF39CB7)).copy(alpha = 0.48f).toArgb()
                val leafArgbs = intArrayOf(
                    Color(0xFFD96432).copy(alpha = 0.44f).toArgb(),
                    Color(0xFFE6A835).copy(alpha = 0.44f).toArgb(),
                    Color(0xFFC44536).copy(alpha = 0.44f).toArgb()
                )
                val sunGlow = if (isDark) Color(0xFFFFDF73) else Color(0xFFF6B73C)
                val sunRgb = sunGlow.toArgb()
                val sunCenterX = w * 0.96f
                val sunCenterY = 24f * dp1
                val sunRadius = w * 0.48f
                val sunGlowPaint = if (activeSeason == SeasonThemeMode.SUMMER && sunRadius > 1f) {
                    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        style = android.graphics.Paint.Style.FILL
                        shader = android.graphics.RadialGradient(
                            sunCenterX,
                            sunCenterY,
                            sunRadius,
                            sunGlow.copy(alpha = if (isDark) 0.20f else 0.24f).toArgb(),
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Shader.TileMode.CLAMP
                        )
                    }
                } else null

                val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.FILL
                }
                val sparklePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 1.3f * dp1
                    strokeCap = android.graphics.Paint.Cap.ROUND
                }

                val fgBaseX = FloatArray(FG_X_FRACTIONS.size) { w * FG_X_FRACTIONS[it] }
                val hSpan = h + 24f * dp1
                val hOffset = 12f * dp1

                onDrawBehind {
                    val elapsed = timeMsState.value
                    val drift = (elapsed % 19_000L) / 19_000f
                    val pulse = pingPongFraction(elapsed, 3_600L)
                    val nc = drawContext.canvas.nativeCanvas

                    when (activeSeason) {
                        SeasonThemeMode.WINTER -> {
                            fillPaint.color = snowArgb
                            for (i in FG_X_FRACTIONS.indices) {
                                val prog = (FG_Y_OFFSETS[i] + drift * FG_SPEEDS[i]) % 1f
                                val px = fgBaseX[i] + sin(prog * twoPi + i) * 10f * dp1
                                val py = prog * hSpan - hOffset
                                val r = (2.6f + (i % 3) * 0.9f) * dp1
                                nc.drawCircle(px, py, r, fillPaint)
                            }
                        }
                        SeasonThemeMode.SPRING -> {
                            fillPaint.color = pinkArgb
                            for (i in FG_X_FRACTIONS.indices) {
                                val prog = (FG_Y_OFFSETS[i] + drift * FG_SPEEDS[i]) % 1f
                                val px = fgBaseX[i] + sin(prog * twoPi + i * 1.3f) * 13f * dp1
                                val py = prog * hSpan - hOffset
                                val r = (3.4f + (i % 2) * 1.1f) * dp1
                                nc.save()
                                nc.rotate(drift * 360f + i * 50f, px, py)
                                nc.drawOval(px - r, py - r * 0.55f, px + r, py + r * 0.55f, fillPaint)
                                nc.restore()
                            }
                        }
                        SeasonThemeMode.SUMMER -> {
                            if (sunGlowPaint != null) {
                                sunGlowPaint.alpha = ((0.72f + pulse * 0.28f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                                nc.drawCircle(sunCenterX, sunCenterY, sunRadius, sunGlowPaint)
                            }
                            for (i in 0 until 6) {
                                val px = fgBaseX[i]
                                val py = h * (0.06f + FG_Y_OFFSETS[i] * 0.80f)
                                val p = if (i % 2 == 0) pulse else 1f - pulse
                                val arm = (2.8f + p * 2.8f) * dp1
                                val a = ((0.18f + p * 0.34f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                                sparklePaint.color = (sunRgb and 0x00FFFFFF) or (a shl 24)
                                nc.drawLine(px - arm, py, px + arm, py, sparklePaint)
                                nc.drawLine(px, py - arm, px, py + arm, sparklePaint)
                            }
                        }
                        SeasonThemeMode.AUTUMN -> {
                            for (i in FG_X_FRACTIONS.indices) {
                                val prog = (FG_Y_OFFSETS[i] + drift * FG_SPEEDS[i]) % 1f
                                val px = fgBaseX[i] + sin(prog * twoPi + i * 1.4f) * 14f * dp1
                                val py = prog * hSpan - hOffset
                                val r = (3.8f + (i % 2) * 1.1f) * dp1
                                fillPaint.color = leafArgbs[i % 3]
                                nc.save()
                                nc.rotate(drift * 360f + i * 65f, px, py)
                                nc.drawOval(px - r, py - r * 0.52f, px + r, py + r * 0.52f, fillPaint)
                                nc.restore()
                            }
                        }
                        SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Unit
                    }
                }
            }
    )
}

/**
 * Piece 4: Full Illustrated Seasonal Tree Backdrop for the open Character Stage.
 * Bakes all static trees, hills, trunks, and strokes ONCE per (size, season, isDark) into a
 * cached ImageBitmap so animated ticks only blit 1 texture + draw lightweight ornament/sun halos.
 */
@Composable
fun ItvCharacterSeasonalStageBackdrop(
    modifier: Modifier = Modifier,
    seasonMode: SeasonThemeMode = UserThemeStore.rememberSeasonMode(),
    active: Boolean = true
) {
    val activeSeason = remember(seasonMode) { UserThemeStore.resolveActiveSeason(seasonMode) }
    if (activeSeason == SeasonThemeMode.OFF) return

    val isDark = LocalDarkTheme.current
    val inkColor = ItvInkBorder

    val hasStageMotion = active && (activeSeason == SeasonThemeMode.WINTER || activeSeason == SeasonThemeMode.SUMMER)
    val stageTimeMsState: State<Long>? = if (hasStageMotion) {
        rememberThrottledSeasonalTimeMs(frameIntervalMs = 16L)
    } else {
        null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer()
            .drawWithCache {
                val w = size.width
                val h = size.height
                val dp1 = 1.dp.toPx()
                val groundY = h * 0.87f

                val hillFill = when (activeSeason) {
                    SeasonThemeMode.WINTER -> if (isDark) Color(0xFF1A2A27) else Color(0xFFF8F6F1)
                    SeasonThemeMode.SPRING -> if (isDark) Color(0xFF1A291F) else Color(0xFFE3EFE0)
                    SeasonThemeMode.SUMMER -> if (isDark) Color(0xFF172B22) else Color(0xFFD9EED6)
                    SeasonThemeMode.AUTUMN -> if (isDark) Color(0xFF282018) else Color(0xFFF2E2CC)
                    SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Color.Transparent
                }
                val hillPath = Path().apply {
                    moveTo(w * 0.08f, h)
                    quadraticTo(w * 0.50f, groundY - 24f * dp1, w * 0.92f, h)
                    close()
                }
                val hillArcPath = Path().apply {
                    moveTo(w * 0.08f, h)
                    quadraticTo(w * 0.50f, groundY - 24f * dp1, w * 0.92f, h)
                }
                val hillStroke = Stroke(1.6f * dp1, cap = StrokeCap.Round)

                // Pre-build Christmas Tree & Pine Tree paths for Winter
                val xmasBase = Offset(w * 0.26f, groundY - 2f * dp1)
                val xmasH = (h * 0.52f).coerceIn(88f * dp1, 145f * dp1)
                val xmasW = 66f * dp1
                val xmasTopY = xmasBase.y - xmasH
                val xmasTiers = if (activeSeason == SeasonThemeMode.WINTER) {
                    listOf(
                        Path().apply {
                            moveTo(xmasBase.x, xmasTopY + xmasH * 0.42f)
                            lineTo(xmasBase.x - xmasW * 0.54f, xmasBase.y - xmasH * 0.13f)
                            lineTo(xmasBase.x + xmasW * 0.54f, xmasBase.y - xmasH * 0.13f)
                            close()
                        },
                        Path().apply {
                            moveTo(xmasBase.x, xmasTopY + xmasH * 0.20f)
                            lineTo(xmasBase.x - xmasW * 0.44f, xmasTopY + xmasH * 0.66f)
                            lineTo(xmasBase.x + xmasW * 0.44f, xmasTopY + xmasH * 0.66f)
                            close()
                        },
                        Path().apply {
                            moveTo(xmasBase.x, xmasTopY)
                            lineTo(xmasBase.x - xmasW * 0.32f, xmasTopY + xmasH * 0.40f)
                            lineTo(xmasBase.x + xmasW * 0.32f, xmasTopY + xmasH * 0.40f)
                            close()
                        }
                    )
                } else emptyList()

                // Secondary Pine Tree (Winter right side / Summer left side)
                val pineBase = if (activeSeason == SeasonThemeMode.WINTER) {
                    Offset(w * 0.77f, groundY - 2f * dp1)
                } else {
                    Offset(w * 0.25f, groundY - 2f * dp1)
                }
                val pineH = if (activeSeason == SeasonThemeMode.WINTER) {
                    (h * 0.36f).coerceIn(64f * dp1, 102f * dp1)
                } else {
                    (h * 0.48f).coerceIn(82f * dp1, 134f * dp1)
                }
                val pineW = if (activeSeason == SeasonThemeMode.WINTER) 48f * dp1 else 58f * dp1
                val pineTopY = pineBase.y - pineH
                val pineLower = if (activeSeason == SeasonThemeMode.WINTER || activeSeason == SeasonThemeMode.SUMMER) {
                    Path().apply {
                        moveTo(pineBase.x, pineTopY + pineH * 0.28f)
                        lineTo(pineBase.x - pineW * 0.50f, pineBase.y - pineH * 0.14f)
                        lineTo(pineBase.x + pineW * 0.50f, pineBase.y - pineH * 0.14f)
                        close()
                    }
                } else null
                val pineUpper = if (activeSeason == SeasonThemeMode.WINTER || activeSeason == SeasonThemeMode.SUMMER) {
                    Path().apply {
                        moveTo(pineBase.x, pineTopY)
                        lineTo(pineBase.x - pineW * 0.38f, pineTopY + pineH * 0.50f)
                        lineTo(pineBase.x + pineW * 0.38f, pineTopY + pineH * 0.50f)
                        close()
                    }
                } else null
                val pineSnowCap = if (activeSeason == SeasonThemeMode.WINTER) {
                    Path().apply {
                        moveTo(pineBase.x, pineTopY)
                        lineTo(pineBase.x - pineW * 0.15f, pineTopY + pineH * 0.19f)
                        quadraticTo(pineBase.x, pineTopY + pineH * 0.14f, pineBase.x + pineW * 0.15f, pineTopY + pineH * 0.19f)
                        close()
                    }
                } else null

                val xmasStroke = Stroke(1.7f * dp1, join = StrokeJoin.Round)
                val pineStroke = Stroke(1.6f * dp1, join = StrokeJoin.Round)
                val trunkStroke = Stroke(1.3f * dp1)
                val starRimStroke = Stroke(1.2f * dp1)
                val sunRimStroke = Stroke(1.5f * dp1)

                val xmasFill = if (isDark) Color(0xFF286646) else Color(0xFF2D7A4F)
                val pineFill = if (isDark) Color(0xFF285F43) else Color(0xFF338155)
                val trunkFill = if (isDark) Color(0xFF5A4230) else Color(0xFF6E4F38)
                val snowCapCol = if (isDark) Color(0xFFDDEBF5) else Color.White

                val ornRed = Color(0xFFD94A4A)
                val ornGold = Color(0xFFF7C948)
                val ornXs = floatArrayOf(
                    xmasBase.x - xmasW * 0.12f,
                    xmasBase.x + xmasW * 0.14f,
                    xmasBase.x - xmasW * 0.20f,
                    xmasBase.x + xmasW * 0.22f,
                    xmasBase.x - xmasW * 0.06f
                )
                val ornYs = floatArrayOf(
                    xmasTopY + xmasH * 0.28f,
                    xmasTopY + xmasH * 0.48f,
                    xmasTopY + xmasH * 0.60f,
                    xmasTopY + xmasH * 0.74f,
                    xmasTopY + xmasH * 0.76f
                )
                val ornRgbs = intArrayOf(
                    ornRed.toArgb(),
                    ornGold.toArgb(),
                    ornGold.toArgb(),
                    ornRed.toArgb(),
                    Color.White.toArgb()
                )
                val starX = xmasBase.x
                val starY = xmasTopY - 4f * dp1
                val ornGoldRgb = ornGold.toArgb()

                val sunCenterX = w * 0.76f
                val sunCenterY = h * 0.24f
                val sunCenter = Offset(sunCenterX, sunCenterY)
                val sunCol = if (isDark) Color(0xFFFFD85E) else Color(0xFFF5B53B)
                val sunRgb = sunCol.toArgb()

                val renderStaticStage: DrawScope.() -> Unit = {
                    drawPath(hillPath, color = hillFill)
                    drawPath(hillArcPath, color = inkColor.copy(alpha = 0.42f), style = hillStroke)

                    when (activeSeason) {
                        SeasonThemeMode.WINTER -> {
                            val trunkRectTop = Offset(xmasBase.x - xmasW * 0.11f, xmasBase.y - xmasH * 0.16f)
                            val trunkRectSize = Size(xmasW * 0.22f, xmasH * 0.18f)
                            drawRect(trunkFill, trunkRectTop, trunkRectSize)
                            drawRect(inkColor.copy(alpha = 0.7f), trunkRectTop, trunkRectSize, style = trunkStroke)
                            xmasTiers.fastForEach { p ->
                                drawPath(p, xmasFill)
                                drawPath(p, inkColor.copy(alpha = 0.75f), style = xmasStroke)
                            }
                            for (i in ornXs.indices) {
                                drawCircle(Color(ornRgbs[i]), 3f * dp1, Offset(ornXs[i], ornYs[i]))
                            }
                            val starPos = Offset(starX, starY)
                            drawCircle(ornGold, 4.5f * dp1, starPos)
                            drawCircle(inkColor.copy(alpha = 0.65f), 4.5f * dp1, starPos, style = starRimStroke)

                            drawRect(trunkFill, Offset(pineBase.x - pineW * 0.12f, pineBase.y - pineH * 0.18f), Size(pineW * 0.24f, pineH * 0.20f))
                            pineLower?.let { drawPath(it, pineFill); drawPath(it, inkColor.copy(alpha = 0.7f), style = pineStroke) }
                            pineUpper?.let { drawPath(it, pineFill); drawPath(it, inkColor.copy(alpha = 0.7f), style = pineStroke) }
                            pineSnowCap?.let { drawPath(it, color = snowCapCol) }
                        }
                        SeasonThemeMode.SPRING -> {
                            drawStageCanopyTree(
                                base = Offset(w * 0.25f, groundY - 2f * dp1),
                                height = (h * 0.52f).coerceIn(88f * dp1, 142f * dp1),
                                c0 = if (isDark) Color(0xFFD98AA4) else Color(0xFFF2A1BA),
                                c1 = if (isDark) Color(0xFFE7AEC1) else Color(0xFFF7BED0),
                                c2 = if (isDark) Color(0xFFF3CDD9) else Color(0xFFFCD9E4),
                                inkColor = inkColor
                            )
                            drawStageCanopyTree(
                                base = Offset(w * 0.77f, groundY - 2f * dp1),
                                height = (h * 0.34f).coerceIn(62f * dp1, 98f * dp1),
                                c0 = if (isDark) Color(0xFFC87D96) else Color(0xFFEDA0B8),
                                c1 = if (isDark) Color(0xFFE0A4B8) else Color(0xFFF6C2D3),
                                c2 = if (isDark) Color(0xFFF0C6D4) else Color(0xFFFCE0E9),
                                inkColor = inkColor
                            )
                        }
                        SeasonThemeMode.SUMMER -> {
                            for (i in 0 until 8) {
                                val rad = (i * 45.0) * PI / 180.0
                                val c = cos(rad).toFloat()
                                val s = sin(rad).toFloat()
                                drawLine(
                                    color = sunCol,
                                    start = Offset(sunCenterX + c * 17f * dp1, sunCenterY + s * 17f * dp1),
                                    end = Offset(sunCenterX + c * 25f * dp1, sunCenterY + s * 25f * dp1),
                                    strokeWidth = 2.2f * dp1,
                                    cap = StrokeCap.Round
                                )
                            }
                            drawCircle(sunCol, 13f * dp1, sunCenter)
                            drawCircle(inkColor.copy(alpha = 0.65f), 13f * dp1, sunCenter, style = sunRimStroke)

                            drawRect(trunkFill, Offset(pineBase.x - pineW * 0.12f, pineBase.y - pineH * 0.18f), Size(pineW * 0.24f, pineH * 0.20f))
                            pineLower?.let { drawPath(it, pineFill); drawPath(it, inkColor.copy(alpha = 0.7f), style = pineStroke) }
                            pineUpper?.let { drawPath(it, pineFill); drawPath(it, inkColor.copy(alpha = 0.7f), style = pineStroke) }
                        }
                        SeasonThemeMode.AUTUMN -> {
                            drawStageCanopyTree(
                                base = Offset(w * 0.25f, groundY - 2f * dp1),
                                height = (h * 0.52f).coerceIn(88f * dp1, 142f * dp1),
                                c0 = if (isDark) Color(0xFFC4553E) else Color(0xFFC94B38),
                                c1 = if (isDark) Color(0xFFD97D3E) else Color(0xFFDF7436),
                                c2 = if (isDark) Color(0xFFE0AE46) else Color(0xFFEBB141),
                                inkColor = inkColor
                            )
                            drawStageCanopyTree(
                                base = Offset(w * 0.77f, groundY - 2f * dp1),
                                height = (h * 0.35f).coerceIn(64f * dp1, 100f * dp1),
                                c0 = if (isDark) Color(0xFFD49A37) else Color(0xFFE2A232),
                                c1 = if (isDark) Color(0xFFE3B44E) else Color(0xFFF0C24B),
                                c2 = if (isDark) Color(0xFFC96A36) else Color(0xFFDB7836),
                                inkColor = inkColor
                            )
                        }
                        SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> Unit
                    }
                }

                val bw = w.roundToInt()
                val bh = h.roundToInt()
                val bakedStage: ImageBitmap? = if (bw in 1..2160 && bh in 1..2160) {
                    runCatching {
                        val img = ImageBitmap(
                            width = bw,
                            height = bh,
                            config = ImageBitmapConfig.Argb8888,
                            hasAlpha = true
                        )
                        val drawScope = CanvasDrawScope()
                        drawScope.draw(
                            density = this,
                            layoutDirection = layoutDirection,
                            canvas = Canvas(img),
                            size = Size(bw.toFloat(), bh.toFloat()),
                            block = renderStaticStage
                        )
                        img
                    }.getOrNull()
                } else {
                    null
                }
                val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))
                val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.FILL
                }

                onDrawBehind {
                    // 1. Static baked trees & hills (single GPU texture blit)
                    if (bakedStage != null) {
                        drawImage(image = bakedStage, dstSize = dstSize)
                    } else {
                        renderStaticStage()
                    }

                    // 2. Lightweight twinkling halos only (0fps for Spring/Autumn or inactive tab)
                    val timeState = stageTimeMsState ?: return@onDrawBehind
                    val twinkle = pingPongFraction(timeState.value, 2_600L)
                    val nc = drawContext.canvas.nativeCanvas

                    if (activeSeason == SeasonThemeMode.WINTER) {
                        for (i in ornXs.indices) {
                            val p = if (i % 2 == 0) twinkle else 1f - twinkle
                            val a = ((0.22f + p * 0.28f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                            glowPaint.color = (ornRgbs[i] and 0x00FFFFFF) or (a shl 24)
                            nc.drawCircle(ornXs[i], ornYs[i], (4.5f + p * 2f) * dp1, glowPaint)
                        }
                        val sa = ((0.26f + twinkle * 0.32f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                        glowPaint.color = (ornGoldRgb and 0x00FFFFFF) or (sa shl 24)
                        nc.drawCircle(starX, starY, (8f + twinkle * 3f) * dp1, glowPaint)
                    } else {
                        val sa = ((0.22f + twinkle * 0.14f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                        glowPaint.color = (sunRgb and 0x00FFFFFF) or (sa shl 24)
                        nc.drawCircle(sunCenterX, sunCenterY, (26f + twinkle * 5f) * dp1, glowPaint)
                    }
                }
            }
    )
}

private fun DrawScope.drawBlossomCluster(center: Offset, radius: Float, isDark: Boolean, inkColor: Color) {
    val petal = if (isDark) Color(0xFFE39BB3) else Color(0xFFF4A8C0)
    val core = if (isDark) Color(0xFFFFDF7D) else Color(0xFFF5C242)
    val stroke = Stroke(0.9.dp.toPx())
    val rimColor = inkColor.copy(alpha = 0.45f)
    for (i in 0 until 5) {
        val rad = (i * 72.0 - 90.0) * PI / 180.0
        val pt = Offset(
            center.x + (cos(rad) * radius * 0.52f).toFloat(),
            center.y + (sin(rad) * radius * 0.52f).toFloat()
        )
        drawCircle(petal, radius * 0.46f, pt)
        drawCircle(rimColor, radius * 0.46f, pt, style = stroke)
    }
    drawCircle(core, radius * 0.25f, center)
}

private fun DrawScope.drawAutumnLeafMotif(
    center: Offset,
    radius: Float,
    angleDeg: Float,
    color: Color,
    inkColor: Color
) {
    val stroke = Stroke(1.1.dp.toPx())
    val veinW = 0.9.dp.toPx()
    rotate(angleDeg, pivot = center) {
        val tl = Offset(center.x - radius, center.y - radius * 0.55f)
        val sz = Size(radius * 2f, radius * 1.1f)
        drawOval(color = color, topLeft = tl, size = sz)
        drawOval(color = inkColor.copy(alpha = 0.65f), topLeft = tl, size = sz, style = stroke)
        drawLine(inkColor.copy(alpha = 0.55f), Offset(center.x - radius * 0.8f, center.y), Offset(center.x + radius * 0.8f, center.y), veinW)
    }
}

private fun DrawScope.drawStageCanopyTree(
    base: Offset,
    height: Float,
    c0: Color,
    c1: Color,
    c2: Color,
    inkColor: Color
) {
    val trunkFill = Color(0xFF6E4F38)
    val topY = base.y - height
    val trunkW = height * 0.11f
    val trunkStroke = Stroke(1.4.dp.toPx())
    val puffStroke = Stroke(1.5.dp.toPx())
    val puffRim = inkColor.copy(alpha = 0.55f)

    val trunkTl = Offset(base.x - trunkW * 0.5f, base.y - height * 0.45f)
    val trunkSz = Size(trunkW, height * 0.47f)
    drawRect(trunkFill, trunkTl, trunkSz)
    drawRect(inkColor.copy(alpha = 0.7f), trunkTl, trunkSz, style = trunkStroke)

    val p0 = Offset(base.x - height * 0.18f, topY + height * 0.34f)
    val r0 = height * 0.22f
    drawCircle(c0, r0, p0); drawCircle(puffRim, r0, p0, style = puffStroke)

    val p1 = Offset(base.x + height * 0.18f, topY + height * 0.36f)
    val r1 = height * 0.21f
    drawCircle(c0, r1, p1); drawCircle(puffRim, r1, p1, style = puffStroke)

    val p2 = Offset(base.x, topY + height * 0.24f)
    val r2 = height * 0.26f
    drawCircle(c1, r2, p2); drawCircle(puffRim, r2, p2, style = puffStroke)

    val p3 = Offset(base.x - height * 0.08f, topY + height * 0.16f)
    val r3 = height * 0.16f
    drawCircle(c2, r3, p3); drawCircle(puffRim, r3, p3, style = puffStroke)
}

private data class SeasonalSignboardPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val rimTint: Color
)

private fun seasonalSignboardPalette(
    activeSeason: SeasonThemeMode,
    isDark: Boolean
): SeasonalSignboardPalette = when (activeSeason) {
    SeasonThemeMode.WINTER -> if (isDark) {
        SeasonalSignboardPalette(Color(0xFF2E2A26), Color(0xFF22201D), Color(0xFFD8C6A8))
    } else {
        SeasonalSignboardPalette(Color(0xFFFFFCF5), Color(0xFFF3E4CA), Color(0xFFC29C6A))
    }
    SeasonThemeMode.SPRING -> if (isDark) {
        SeasonalSignboardPalette(Color(0xFF33232C), Color(0xFF271B22), Color(0xFFE8A4BA))
    } else {
        SeasonalSignboardPalette(Color(0xFFFFFBFD), Color(0xFFFCE4EE), Color(0xFFE295B0))
    }
    SeasonThemeMode.SUMMER -> if (isDark) {
        SeasonalSignboardPalette(Color(0xFF19303B), Color(0xFF13252E), Color(0xFF6CC4E0))
    } else {
        SeasonalSignboardPalette(Color(0xFFF7FDFF), Color(0xFFDEF3FC), Color(0xFF62B5D6))
    }
    SeasonThemeMode.AUTUMN -> if (isDark) {
        SeasonalSignboardPalette(Color(0xFF34261B), Color(0xFF271D15), Color(0xFFD9965B))
    } else {
        SeasonalSignboardPalette(Color(0xFFFFFAF0), Color(0xFFF6DFC0), Color(0xFFC88346))
    }
    SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> if (isDark) {
        SeasonalSignboardPalette(Color(0xFF27342C), Color(0xFF1E2922), Color(0xFF6F9E80))
    } else {
        SeasonalSignboardPalette(Color(0xFFFFFDF7), Color(0xFFF3ECE0), Color(0xFFBBA88C))
    }
}

/**
 * Density preset for [itvSeasonalSignboardSurface] so every button/bar across tabs shares the
 * exact same seasonal signboard material while keeping icons and text 100% unobstructed.
 */
enum class SeasonalSurfaceAccent {
    /** 56–60dp square tiles (우편함, HUD, 친구, 설정, 캐릭터 장착 슬롯). */
    SUBTLE_TILE,
    /** Small pill/circle buttons (테두리, ?, 표정 칩) — smooth gradient + delicate inner rim only. */
    COMPACT_PILL,
    /** Wide horizontal bars (연속 스트릭, 하단 내비게이션, 수면 기록 보기, 경험치 바). */
    WIDE_BAR
}

/**
 * Applies a cohesive, restrained seasonal signboard surface (vertical gradient + delicate inner
 * trim + tiny outer-edge seasonal accents) behind the content of an [ItvTactileButton] or
 * [ItvTactileCard]. Uses drawWithCache (0fps static cost) and never overlaps center text or icons.
 */
@Composable
fun Modifier.itvSeasonalSignboardSurface(
    accent: SeasonalSurfaceAccent = SeasonalSurfaceAccent.SUBTLE_TILE,
    cornerRadius: Dp = 16.dp,
    seasonMode: SeasonThemeMode = UserThemeStore.rememberSeasonMode()
): Modifier {
    val activeSeason = remember(seasonMode) { UserThemeStore.resolveActiveSeason(seasonMode) }
    val isDark = LocalDarkTheme.current
    val inkColor = ItvInkBorder

    return this.drawWithCache {
        val w = size.width
        val h = size.height
        val dp1 = 1.dp.toPx()
        val palette = seasonalSignboardPalette(activeSeason, isDark)
        val clampedRadius = minOf(cornerRadius.toPx(), minOf(w, h) * 0.5f)
        val bgBrush = Brush.verticalGradient(
            colors = listOf(palette.bgTop, palette.bgBottom),
            startY = 0f,
            endY = h
        )

        val inset = if (accent == SeasonalSurfaceAccent.COMPACT_PILL) 2.2f * dp1 else 3.2f * dp1
        val innerR = (clampedRadius - inset).coerceAtLeast(2f * dp1)
        val innerCorner = CornerRadius(innerR, innerR)
        val innerW = (w - inset * 2f).coerceAtLeast(0f)
        val innerH = (h - inset * 2f).coerceAtLeast(0f)

        val trimColor = palette.rimTint.copy(
            alpha = when (accent) {
                SeasonalSurfaceAccent.COMPACT_PILL -> if (isDark) 0.30f else 0.40f
                else -> if (isDark) 0.34f else 0.45f
            }
        )
        val trimStroke = if (accent == SeasonalSurfaceAccent.COMPACT_PILL) {
            Stroke(width = 0.85f * dp1)
        } else {
            Stroke(
                width = 0.95f * dp1,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.2f * dp1, 3.2f * dp1), 0f)
            )
        }

        val snowFill = if (isDark) Color(0xFFE3F0FA).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.92f)
        val winterSnowRim = if (activeSeason == SeasonThemeMode.WINTER && accent != SeasonalSurfaceAccent.COMPACT_PILL) {
            Path().apply {
                if (accent == SeasonalSurfaceAccent.SUBTLE_TILE) {
                    moveTo(6f * dp1, 0f)
                    lineTo(w - 6f * dp1, 0f)
                    quadraticTo(w * 0.75f, 4.2f * dp1, w * 0.50f, 2.2f * dp1)
                    quadraticTo(w * 0.25f, 4.4f * dp1, 6f * dp1, 0f)
                    close()
                } else {
                    // Wide bar: soft snow wisps tucked near top-left & top-right corners only
                    val span = (w * 0.16f).coerceAtMost(48f * dp1)
                    moveTo(8f * dp1, 0f)
                    lineTo(8f * dp1 + span, 0f)
                    quadraticTo(8f * dp1 + span * 0.52f, 4.2f * dp1, 8f * dp1, 1.2f * dp1)
                    close()
                    moveTo(w - 8f * dp1 - span, 0f)
                    lineTo(w - 8f * dp1, 0f)
                    lineTo(w - 8f * dp1, 1.2f * dp1)
                    quadraticTo(w - 8f * dp1 - span * 0.52f, 4.2f * dp1, w - 8f * dp1 - span, 0f)
                    close()
                }
            }
        } else null

        val summerWavePath = if (activeSeason == SeasonThemeMode.SUMMER && accent != SeasonalSurfaceAccent.COMPACT_PILL) {
            Path().apply {
                val wy = h - 3.6f * dp1
                val sx = 9f * dp1
                val ex = (w - 9f * dp1).coerceAtLeast(sx + 6f * dp1)
                val mid = (sx + ex) * 0.5f
                moveTo(sx, wy)
                quadraticTo((sx + mid) * 0.5f, wy - 1.8f * dp1, mid, wy)
                quadraticTo((mid + ex) * 0.5f, wy + 1.8f * dp1, ex, wy)
            }
        } else null

        val waveStroke = Stroke(width = 1.2f * dp1, cap = StrokeCap.Round)
        val sunGold = Color(0xFFF6B73C)
        val rivetCol = if (isDark) Color(0xFFD4B57E).copy(alpha = 0.65f) else Color(0xFFC69755).copy(alpha = 0.65f)

        val renderSurface: DrawScope.() -> Unit = {
            // 1. Seasonal vertical gradient matching the main signboard
            drawRect(brush = bgBrush, topLeft = Offset.Zero, size = size)

            // 2. Subtle inner decorative trim (never interferes with center icons/text)
            if (innerW > 4f * dp1 && innerH > 4f * dp1) {
                drawRoundRect(
                    color = trimColor,
                    topLeft = Offset(inset, inset),
                    size = Size(innerW, innerH),
                    cornerRadius = innerCorner,
                    style = trimStroke
                )
            }

            if (accent != SeasonalSurfaceAccent.COMPACT_PILL) {
                // 3. Minimal edge-only seasonal micro-accents tucked strictly along outer corners
                when (activeSeason) {
                    SeasonThemeMode.WINTER -> {
                        winterSnowRim?.let { drawPath(it, color = snowFill) }
                        if (accent == SeasonalSurfaceAccent.SUBTLE_TILE) {
                            val bx = 7.2f * dp1
                            val by = 6.8f * dp1
                            drawCircle(Color(0xFF2E7D4F).copy(alpha = 0.85f), 2.0f * dp1, Offset(bx + 2.4f * dp1, by - 0.5f * dp1))
                            drawCircle(Color(0xFFDC3E3E).copy(alpha = 0.90f), 1.85f * dp1, Offset(bx, by))
                        } else {
                            // Wide bar: tiny holly berry accent tucked at top-right corner
                            val rx = w - 8.5f * dp1
                            val ry = 6.5f * dp1
                            drawCircle(Color(0xFF2E7D4F).copy(alpha = 0.80f), 2.1f * dp1, Offset(rx - 2.6f * dp1, ry + 0.6f * dp1))
                            drawCircle(Color(0xFFDC3E3E).copy(alpha = 0.88f), 1.8f * dp1, Offset(rx, ry))
                            drawCircle(Color(0xFFDC3E3E).copy(alpha = 0.82f), 1.5f * dp1, Offset(rx - 2.2f * dp1, ry - 1.6f * dp1))
                        }
                    }

                    SeasonThemeMode.SPRING -> {
                        // Single tiny sakura blossom tucked at outer top-left corner + petal dot at bottom-right
                        drawBlossomCluster(
                            center = Offset(7.2f * dp1, 7.0f * dp1),
                            radius = 3.4f * dp1,
                            isDark = isDark,
                            inkColor = inkColor.copy(alpha = 0.55f)
                        )
                        if (accent == SeasonalSurfaceAccent.WIDE_BAR) {
                            drawBlossomCluster(
                                center = Offset(w - 7.6f * dp1, h - 7.0f * dp1),
                                radius = 3.0f * dp1,
                                isDark = isDark,
                                inkColor = inkColor.copy(alpha = 0.50f)
                            )
                        } else {
                            drawCircle(
                                color = if (isDark) Color(0xFFF6A8C4).copy(alpha = 0.72f) else Color(0xFFF48FB1).copy(alpha = 0.75f),
                                radius = 1.9f * dp1,
                                center = Offset(w - 7.0f * dp1, h - 6.8f * dp1)
                            )
                        }
                    }

                    SeasonThemeMode.SUMMER -> {
                        summerWavePath?.let {
                            drawPath(it, color = Color(0xFF47B5D8).copy(alpha = 0.40f), style = waveStroke)
                        }
                        // Tiny golden 4-point sun sparkle tucked at top-right corner
                        val sp = Offset(w - 7.8f * dp1, 7.2f * dp1)
                        val arm = 2.6f * dp1
                        drawLine(sunGold, Offset(sp.x - arm, sp.y), Offset(sp.x + arm, sp.y), 1.15f * dp1, StrokeCap.Round)
                        drawLine(sunGold, Offset(sp.x, sp.y - arm), Offset(sp.x, sp.y + arm), 1.15f * dp1, StrokeCap.Round)
                    }

                    SeasonThemeMode.AUTUMN -> {
                        drawAutumnLeafMotif(
                            center = Offset(7.4f * dp1, 7.2f * dp1),
                            radius = 3.6f * dp1,
                            angleDeg = -32f,
                            color = Color(0xFFC84630).copy(alpha = 0.88f),
                            inkColor = inkColor.copy(alpha = 0.55f)
                        )
                        drawAutumnLeafMotif(
                            center = Offset(w - 7.6f * dp1, h - 7.2f * dp1),
                            radius = if (accent == SeasonalSurfaceAccent.WIDE_BAR) 3.4f * dp1 else 2.8f * dp1,
                            angleDeg = 28f,
                            color = Color(0xFFE6A835).copy(alpha = 0.88f),
                            inkColor = inkColor.copy(alpha = 0.50f)
                        )
                    }

                    SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> {
                        val r = 1.55f * dp1
                        if (accent == SeasonalSurfaceAccent.WIDE_BAR) {
                            drawCircle(rivetCol, r, Offset(6.5f * dp1, h * 0.5f))
                            drawCircle(rivetCol, r, Offset(w - 6.5f * dp1, h * 0.5f))
                        } else {
                            drawCircle(rivetCol, r, Offset(6.6f * dp1, 6.6f * dp1))
                            drawCircle(rivetCol, r, Offset(w - 6.6f * dp1, 6.6f * dp1))
                        }
                    }
                }
            }
        }

        val bw = w.roundToInt()
        val bh = h.roundToInt()
        val crPx = clampedRadius.roundToInt()
        val baked = SeasonalDecorBitmapCache.getOrCreate(
            key = "surf|${activeSeason.name}|${accent.name}|$isDark|${inkColor.toArgb()}|${bw}x${bh}|$crPx",
            widthPx = bw,
            heightPx = bh,
            density = this,
            layoutDirection = layoutDirection,
            render = renderSurface
        )
        val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))

        onDrawBehind {
            if (baked != null) {
                drawImage(image = baked, dstSize = dstSize)
            } else {
                renderSurface()
            }
        }
    }
}

/**
 * Illustrated 3D seasonal wooden/storybook signboard plaque for major tab titles
 * (e.g. "건강 사용 캘린더", "취침").
 * Features a tactile drop shadow, rounded ink border, subtle inner frame, and season-linked
 * decorations (Winter: Christmas tree ornaments & snowdrifts; Spring: cherry blossom flower crown;
 * Summer: sunglasses, striped swim tube & waves; Autumn: crimson/gold autumn leaves & acorn).
 * Uses drawWithCache (0fps static rendering) for zero idle CPU/GPU cost.
 */
@Composable
fun ItvSeasonalTitleSignboard(
    title: String,
    modifier: Modifier = Modifier,
    textSize: TextUnit = 19.5.sp,
    minWidth: Dp = 176.dp,
    seasonMode: SeasonThemeMode = UserThemeStore.rememberSeasonMode()
) {
    val activeSeason = remember(seasonMode) { UserThemeStore.resolveActiveSeason(seasonMode) }
    val isDark = LocalDarkTheme.current
    val inkColor = ItvInkBorder
    val shadowColor = ItvInkShadow
    val textColor = when (activeSeason) {
        SeasonThemeMode.WINTER -> if (isDark) Color(0xFFF5EFE2) else Color(0xFF2B2118)
        SeasonThemeMode.SPRING -> if (isDark) Color(0xFFFFEEF4) else Color(0xFF4A2535)
        SeasonThemeMode.SUMMER -> if (isDark) Color(0xFFEAF8FF) else Color(0xFF173A4A)
        SeasonThemeMode.AUTUMN -> if (isDark) Color(0xFFFFF0DF) else Color(0xFF462714)
        SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> if (isDark) Color(0xFFE6EFE8) else Color(0xFF241E19)
    }
    val textShadowColor = if (isDark) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.75f)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = minWidth, minHeight = 52.dp)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val dp1 = 1.dp.toPx()

                // Plaque rect leaves slight top overhang for snow/crown/sunglasses & bottom-right room for 3D shadow
                val padTop = 5.5f * dp1
                val padSide = 5f * dp1
                val shadowX = 2.2f * dp1
                val shadowY = 3.6f * dp1
                val boardLeft = padSide
                val boardTop = padTop
                val boardW = (w - padSide * 2f - shadowX).coerceAtLeast(24f * dp1)
                val boardH = (h - padTop - shadowY).coerceAtLeast(28f * dp1)
                val boardRight = boardLeft + boardW
                val boardBottom = boardTop + boardH
                val cornerR = CornerRadius(15f * dp1, 15f * dp1)
                val innerInset = 3.8f * dp1
                val innerCornerR = CornerRadius(11.5f * dp1, 11.5f * dp1)

                val palette = seasonalSignboardPalette(activeSeason, isDark)
                val bgTop = palette.bgTop
                val bgBottom = palette.bgBottom
                val rimTint = palette.rimTint

                val plaqueBrush = Brush.verticalGradient(
                    colors = listOf(bgTop, bgBottom),
                    startY = boardTop,
                    endY = boardBottom
                )
                val borderStroke = Stroke(width = 2f * dp1, join = StrokeJoin.Round)
                val innerStroke = Stroke(
                    width = 1.1f * dp1,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * dp1, 3.5f * dp1), 0f)
                )
                val thinStroke = Stroke(width = 1.25f * dp1, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val medStroke = Stroke(width = 1.6f * dp1, cap = StrokeCap.Round, join = StrokeJoin.Round)

                // Precompute season-specific paths
                val winterSnowPath = if (activeSeason == SeasonThemeMode.WINTER) {
                    Path().apply {
                        moveTo(boardLeft + 14f * dp1, boardTop + 1f * dp1)
                        quadraticTo(boardLeft + boardW * 0.20f, boardTop - 5.5f * dp1, boardLeft + boardW * 0.34f, boardTop + 1f * dp1)
                        quadraticTo(boardLeft + boardW * 0.44f, boardTop + 3.5f * dp1, boardLeft + boardW * 0.54f, boardTop + 0.5f * dp1)
                        quadraticTo(boardLeft + boardW * 0.68f, boardTop - 5.5f * dp1, boardRight - 16f * dp1, boardTop + 1f * dp1)
                        quadraticTo(boardLeft + boardW * 0.72f, boardTop + 4f * dp1, boardLeft + boardW * 0.52f, boardTop + 3f * dp1)
                        quadraticTo(boardLeft + boardW * 0.30f, boardTop + 4.5f * dp1, boardLeft + 14f * dp1, boardTop + 1f * dp1)
                        close()
                    }
                } else null

                val springCrownLeft = if (activeSeason == SeasonThemeMode.SPRING) {
                    Path().apply {
                        moveTo(boardLeft + 4f * dp1, boardTop + boardH * 0.68f)
                        quadraticTo(boardLeft + 1f * dp1, boardTop + 4f * dp1, boardLeft + 34f * dp1, boardTop - 1f * dp1)
                    }
                } else null
                val springCrownRight = if (activeSeason == SeasonThemeMode.SPRING) {
                    Path().apply {
                        moveTo(boardRight - 4f * dp1, boardTop + boardH * 0.68f)
                        quadraticTo(boardRight - 1f * dp1, boardTop + 4f * dp1, boardRight - 34f * dp1, boardTop - 1f * dp1)
                    }
                } else null

                val summerWavePath = if (activeSeason == SeasonThemeMode.SUMMER) {
                    Path().apply {
                        val wy = boardBottom - 4.5f * dp1
                        moveTo(boardLeft + 18f * dp1, wy)
                        quadraticTo(boardLeft + boardW * 0.32f, wy - 3f * dp1, boardLeft + boardW * 0.48f, wy)
                        quadraticTo(boardLeft + boardW * 0.66f, wy + 3f * dp1, boardRight - 18f * dp1, wy)
                    }
                } else null

                val autumnTwigLeft = if (activeSeason == SeasonThemeMode.AUTUMN) {
                    Path().apply {
                        moveTo(boardLeft + 5f * dp1, boardBottom - 8f * dp1)
                        quadraticTo(boardLeft + 4f * dp1, boardTop + 6f * dp1, boardLeft + 28f * dp1, boardTop + 2f * dp1)
                    }
                } else null
                val autumnTwigRight = if (activeSeason == SeasonThemeMode.AUTUMN) {
                    Path().apply {
                        moveTo(boardRight - 5f * dp1, boardBottom - 8f * dp1)
                        quadraticTo(boardRight - 4f * dp1, boardTop + 6f * dp1, boardRight - 28f * dp1, boardTop + 2f * dp1)
                    }
                } else null

                val snowFill = if (isDark) Color(0xFFE3F0FA) else Color.White
                val pineGreen = if (isDark) Color(0xFF338556) else Color(0xFF2E7D4F)
                val vineBrown = if (isDark) Color(0xFFA6866C) else Color(0xFF7B5A42)
                val springLeafGreen = if (isDark) Color(0xFF66BA7A) else Color(0xFF56A868)

                val renderTitlePlaque: DrawScope.() -> Unit = {
                    // 1. Tactile hard drop shadow
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(boardLeft + shadowX, boardTop + shadowY),
                        size = Size(boardW, boardH),
                        cornerRadius = cornerR
                    )

                    // 2. Smooth plaque surface fill (clean backdrop for high text legibility)
                    drawRoundRect(
                        brush = plaqueBrush,
                        topLeft = Offset(boardLeft, boardTop),
                        size = Size(boardW, boardH),
                        cornerRadius = cornerR
                    )

                    // 3. Inner decorative frame
                    drawRoundRect(
                        color = rimTint.copy(alpha = if (isDark) 0.42f else 0.55f),
                        topLeft = Offset(boardLeft + innerInset, boardTop + innerInset),
                        size = Size(boardW - innerInset * 2f, boardH - innerInset * 2f),
                        cornerRadius = innerCornerR,
                        style = innerStroke
                    )

                    // 4. Outer bold ink outline
                    drawRoundRect(
                        color = inkColor,
                        topLeft = Offset(boardLeft, boardTop),
                        size = Size(boardW, boardH),
                        cornerRadius = cornerR,
                        style = borderStroke
                    )

                    // 6. Season-linked decorations framing the signboard
                    when (activeSeason) {
                        SeasonThemeMode.WINTER -> {
                            // Snowdrifts sitting along upper rim
                            winterSnowPath?.let {
                                drawPath(it, color = snowFill)
                                drawPath(it, color = inkColor, style = thinStroke)
                            }
                            // Left Christmas tree ornaments: pine sprig + glossy red bauble + tiny gold star
                            val leftAnchor = Offset(boardLeft + 9f * dp1, boardTop + 10f * dp1)
                            drawSignPineNeedle(leftAnchor, -38f, 9f * dp1, pineGreen, inkColor)
                            drawSignPineNeedle(Offset(leftAnchor.x + 2f * dp1, leftAnchor.y + 4f * dp1), 12f, 8.5f * dp1, pineGreen, inkColor)
                            val redBall = Offset(boardLeft + 10f * dp1, boardTop + boardH * 0.56f)
                            drawLine(Color(0xFFE6B84C), Offset(redBall.x, boardTop + 8f * dp1), Offset(redBall.x, redBall.y - 6f * dp1), 1.3f * dp1)
                            drawCircle(Color(0xFFD94444), 6.2f * dp1, redBall)
                            drawCircle(inkColor, 6.2f * dp1, redBall, style = thinStroke)
                            drawCircle(Color.White.copy(alpha = 0.72f), 1.7f * dp1, Offset(redBall.x - 2f * dp1, redBall.y - 2f * dp1))
                            drawRect(Color(0xFFF6C64C), Offset(redBall.x - 2.2f * dp1, redBall.y - 7.6f * dp1), Size(4.4f * dp1, 2.4f * dp1))

                            // Right Christmas ornaments: holly leaves + red berries + gold bauble
                            val rightTop = Offset(boardRight - 10f * dp1, boardTop + 9f * dp1)
                            drawSignPineNeedle(rightTop, 36f, 9f * dp1, pineGreen, inkColor)
                            drawSignPineNeedle(Offset(rightTop.x - 3f * dp1, rightTop.y + 4f * dp1), 165f, 8f * dp1, pineGreen, inkColor)
                            val goldBall = Offset(boardRight - 10f * dp1, boardTop + boardH * 0.58f)
                            drawLine(Color(0xFFE6B84C), Offset(goldBall.x, boardTop + 8f * dp1), Offset(goldBall.x, goldBall.y - 5.5f * dp1), 1.3f * dp1)
                            drawCircle(Color(0xFFF6C445), 5.6f * dp1, goldBall)
                            drawCircle(inkColor, 5.6f * dp1, goldBall, style = thinStroke)
                            drawCircle(Color.White.copy(alpha = 0.78f), 1.5f * dp1, Offset(goldBall.x - 1.8f * dp1, goldBall.y - 1.8f * dp1))
                            // Holly berry trio at upper right corner
                            drawCircle(Color(0xFFDC3E3E), 2.3f * dp1, Offset(rightTop.x - 1f * dp1, rightTop.y + 1f * dp1))
                            drawCircle(Color(0xFFDC3E3E), 2.1f * dp1, Offset(rightTop.x + 2.5f * dp1, rightTop.y + 2.5f * dp1))
                            drawCircle(Color(0xFFDC3E3E), 2.1f * dp1, Offset(rightTop.x + 0.5f * dp1, rightTop.y - 2f * dp1))
                        }

                        SeasonThemeMode.SPRING -> {
                            // Cherry blossom flower crown (화관) framing top-left & top-right corners
                            springCrownLeft?.let { drawPath(it, color = vineBrown, style = medStroke) }
                            springCrownRight?.let { drawPath(it, color = vineBrown, style = medStroke) }
                            // Small fresh leaves along the crown
                            drawSignLeaf(Offset(boardLeft + 23f * dp1, boardTop + 2f * dp1), 5.5f * dp1, -24f, springLeafGreen, inkColor)
                            drawSignLeaf(Offset(boardRight - 23f * dp1, boardTop + 2f * dp1), 5.5f * dp1, 24f, springLeafGreen, inkColor)
                            drawSignLeaf(Offset(boardLeft + 5f * dp1, boardTop + boardH * 0.58f), 5f * dp1, -72f, springLeafGreen, inkColor)
                            drawSignLeaf(Offset(boardRight - 5f * dp1, boardTop + boardH * 0.58f), 5f * dp1, 72f, springLeafGreen, inkColor)
                            // Layered sakura blossoms forming a flower wreath
                            drawBlossomCluster(Offset(boardLeft + 9f * dp1, boardTop + 7f * dp1), 7.8f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(boardLeft + 18f * dp1, boardTop + 1f * dp1), 5.8f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(boardLeft + 8f * dp1, boardBottom - 9f * dp1), 5.2f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(boardRight - 9f * dp1, boardTop + 7f * dp1), 7.8f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(boardRight - 18f * dp1, boardTop + 1f * dp1), 5.8f * dp1, isDark, inkColor)
                            drawBlossomCluster(Offset(boardRight - 8f * dp1, boardBottom - 9f * dp1), 5.2f * dp1, isDark, inkColor)
                        }

                        SeasonThemeMode.SUMMER -> {
                            // Subtle aqua wave along bottom edge
                            summerWavePath?.let {
                                drawPath(it, color = Color(0xFF47B5D8).copy(alpha = 0.55f), style = medStroke)
                            }
                            // Left: Coral-red & white striped swim ring (튜브)
                            val tubeCenter = Offset(boardLeft + 10.5f * dp1, boardTop + boardH * 0.50f)
                            val outerR = 9.2f * dp1
                            val innerR = 4.0f * dp1
                            val midR = (outerR + innerR) * 0.5f
                            val ringThickness = outerR - innerR
                            drawCircle(Color.White, midR, tubeCenter, style = Stroke(width = ringThickness))
                            val stripeArc = Stroke(width = ringThickness, cap = StrokeCap.Butt)
                            val arcTopLeft = Offset(tubeCenter.x - midR, tubeCenter.y - midR)
                            val arcSz = Size(midR * 2f, midR * 2f)
                            val coral = Color(0xFFEF5350)
                            drawArc(coral, -35f, 45f, false, arcTopLeft, arcSz, style = stripeArc)
                            drawArc(coral, 55f, 45f, false, arcTopLeft, arcSz, style = stripeArc)
                            drawArc(coral, 145f, 45f, false, arcTopLeft, arcSz, style = stripeArc)
                            drawArc(coral, 235f, 45f, false, arcTopLeft, arcSz, style = stripeArc)
                            drawCircle(inkColor, outerR, tubeCenter, style = thinStroke)
                            drawCircle(inkColor, innerR, tubeCenter, style = thinStroke)

                            // Top-right: Jaunty tilted sunglasses (썬글라스) perched on the upper-right edge
                            val sgPivot = Offset(boardRight - 14f * dp1, boardTop + 6f * dp1)
                            rotate(14f, pivot = sgPivot) {
                                val frameColor = Color(0xFFFFCA28)
                                val lensColor = Color(0xFF1D3B58)
                                val leftLens = Offset(sgPivot.x - 11.5f * dp1, sgPivot.y - 3.6f * dp1)
                                val rightLens = Offset(sgPivot.x + 1.5f * dp1, sgPivot.y - 3.6f * dp1)
                                val lensSize = Size(9.5f * dp1, 7.2f * dp1)
                                val lensCorner = CornerRadius(3.2f * dp1, 3.2f * dp1)
                                // Bridge & outer frame glow
                                drawLine(frameColor, Offset(sgPivot.x - 2f * dp1, sgPivot.y - 1f * dp1), Offset(sgPivot.x + 2f * dp1, sgPivot.y - 1f * dp1), 2.4f * dp1, StrokeCap.Round)
                                drawRoundRect(frameColor, Offset(leftLens.x - 1.2f * dp1, leftLens.y - 1.2f * dp1), Size(lensSize.width + 2.4f * dp1, lensSize.height + 2.4f * dp1), CornerRadius(4f * dp1, 4f * dp1))
                                drawRoundRect(frameColor, Offset(rightLens.x - 1.2f * dp1, rightLens.y - 1.2f * dp1), Size(lensSize.width + 2.4f * dp1, lensSize.height + 2.4f * dp1), CornerRadius(4f * dp1, 4f * dp1))
                                // Dark lenses
                                drawRoundRect(lensColor, leftLens, lensSize, lensCorner)
                                drawRoundRect(lensColor, rightLens, lensSize, lensCorner)
                                // Crisp lens sheen lines
                                drawLine(Color.White.copy(alpha = 0.65f), Offset(leftLens.x + 2f * dp1, leftLens.y + 5f * dp1), Offset(leftLens.x + 4.8f * dp1, leftLens.y + 1.5f * dp1), 1.1f * dp1, StrokeCap.Round)
                                drawLine(Color.White.copy(alpha = 0.65f), Offset(rightLens.x + 2f * dp1, rightLens.y + 5f * dp1), Offset(rightLens.x + 4.8f * dp1, rightLens.y + 1.5f * dp1), 1.1f * dp1, StrokeCap.Round)
                                // Ink outlines
                                drawRoundRect(inkColor, Offset(leftLens.x - 1.2f * dp1, leftLens.y - 1.2f * dp1), Size(lensSize.width + 2.4f * dp1, lensSize.height + 2.4f * dp1), CornerRadius(4f * dp1, 4f * dp1), style = thinStroke)
                                drawRoundRect(inkColor, Offset(rightLens.x - 1.2f * dp1, rightLens.y - 1.2f * dp1), Size(lensSize.width + 2.4f * dp1, lensSize.height + 2.4f * dp1), CornerRadius(4f * dp1, 4f * dp1), style = thinStroke)
                            }
                            // Sun sparkle dot near bottom-right
                            val sp = Offset(boardRight - 10f * dp1, boardBottom - 10f * dp1)
                            val sunGold = Color(0xFFF6B73C)
                            drawLine(sunGold, Offset(sp.x - 3.5f * dp1, sp.y), Offset(sp.x + 3.5f * dp1, sp.y), 1.4f * dp1, StrokeCap.Round)
                            drawLine(sunGold, Offset(sp.x, sp.y - 3.5f * dp1), Offset(sp.x, sp.y + 3.5f * dp1), 1.4f * dp1, StrokeCap.Round)
                        }

                        SeasonThemeMode.AUTUMN -> {
                            autumnTwigLeft?.let { drawPath(it, color = vineBrown, style = medStroke) }
                            autumnTwigRight?.let { drawPath(it, color = vineBrown, style = medStroke) }
                            // Left: crimson + orange autumn leaves & cute acorn (도토리)
                            drawAutumnLeafMotif(Offset(boardLeft + 9f * dp1, boardTop + 10f * dp1), 7.2f * dp1, -35f, Color(0xFFC84630), inkColor)
                            drawAutumnLeafMotif(Offset(boardLeft + 17f * dp1, boardTop + 4f * dp1), 5.6f * dp1, 18f, Color(0xFFE6A835), inkColor)
                            // Acorn at lower-left corner
                            val ac = Offset(boardLeft + 10f * dp1, boardBottom - 10f * dp1)
                            drawOval(Color(0xFFB36B39), Offset(ac.x - 3.8f * dp1, ac.y - 2.2f * dp1), Size(7.6f * dp1, 7.2f * dp1))
                            drawOval(inkColor, Offset(ac.x - 3.8f * dp1, ac.y - 2.2f * dp1), Size(7.6f * dp1, 7.2f * dp1), style = thinStroke)
                            drawArc(Color(0xFF6B3E26), 180f, 180f, true, Offset(ac.x - 4.4f * dp1, ac.y - 4.4f * dp1), Size(8.8f * dp1, 5.2f * dp1))
                            drawArc(inkColor, 180f, 180f, true, Offset(ac.x - 4.4f * dp1, ac.y - 4.4f * dp1), Size(8.8f * dp1, 5.2f * dp1), style = thinStroke)
                            // Right: golden & deep crimson leaves
                            drawAutumnLeafMotif(Offset(boardRight - 9f * dp1, boardTop + 10f * dp1), 7.2f * dp1, 32f, Color(0xFFE6A835), inkColor)
                            drawAutumnLeafMotif(Offset(boardRight - 17f * dp1, boardTop + 4f * dp1), 5.6f * dp1, -22f, Color(0xFFD96432), inkColor)
                            drawAutumnLeafMotif(Offset(boardRight - 9f * dp1, boardBottom - 10f * dp1), 5.5f * dp1, -40f, Color(0xFFC44536), inkColor)
                        }

                        SeasonThemeMode.OFF, SeasonThemeMode.AUTO -> {
                            // Classic brass corner rivets for storybook wooden signboard
                            val rivetCol = if (isDark) Color(0xFFD4B57E) else Color(0xFFC69755)
                            val r = 2.6f * dp1
                            val rx1 = boardLeft + 10f * dp1
                            val rx2 = boardRight - 10f * dp1
                            val ry = boardTop + boardH * 0.5f
                            drawCircle(rivetCol, r, Offset(rx1, ry))
                            drawCircle(inkColor, r, Offset(rx1, ry), style = thinStroke)
                            drawCircle(rivetCol, r, Offset(rx2, ry))
                            drawCircle(inkColor, r, Offset(rx2, ry), style = thinStroke)
                        }
                    }
                }

                val bw = w.roundToInt()
                val bh = h.roundToInt()
                val baked = SeasonalDecorBitmapCache.getOrCreate(
                    key = "title|${activeSeason.name}|$isDark|${inkColor.toArgb()}|${shadowColor.toArgb()}|${bw}x${bh}",
                    widthPx = bw,
                    heightPx = bh,
                    density = this,
                    layoutDirection = layoutDirection,
                    render = renderTitlePlaque
                )
                val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))

                onDrawBehind {
                    if (baked != null) {
                        drawImage(image = baked, dstSize = dstSize)
                    } else {
                        renderTitlePlaque()
                    }
                }
            }
            .padding(start = 28.dp, end = 30.dp, top = 11.dp, bottom = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontSize = textSize,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
                color = textColor,
                shadow = Shadow(
                    color = textShadowColor,
                    offset = Offset(0f, 2f),
                    blurRadius = 0f
                )
            ),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

private fun DrawScope.drawSignPineNeedle(
    origin: Offset,
    angleDeg: Float,
    length: Float,
    color: Color,
    inkColor: Color
) {
    val stroke = Stroke(1.0.dp.toPx())
    rotate(angleDeg, pivot = origin) {
        val tl = Offset(origin.x - length * 0.25f, origin.y - length * 0.30f)
        val sz = Size(length * 1.15f, length * 0.60f)
        drawOval(color = color, topLeft = tl, size = sz)
        drawOval(color = inkColor.copy(alpha = 0.7f), topLeft = tl, size = sz, style = stroke)
    }
}

private fun DrawScope.drawSignLeaf(
    center: Offset,
    radius: Float,
    angleDeg: Float,
    color: Color,
    inkColor: Color
) {
    val stroke = Stroke(0.95.dp.toPx())
    rotate(angleDeg, pivot = center) {
        val tl = Offset(center.x - radius, center.y - radius * 0.52f)
        val sz = Size(radius * 2f, radius * 1.04f)
        drawOval(color = color, topLeft = tl, size = sz)
        drawOval(color = inkColor.copy(alpha = 0.6f), topLeft = tl, size = sz, style = stroke)
    }
}
