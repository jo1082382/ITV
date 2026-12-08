package com.example.itv.presentation.usage

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.util.LruCache
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.StampInkFrameStyle
import com.example.itv.domain.reward.StampInkStyle
import com.example.itv.infrastructure.reward.StampInkStyleStore
import com.example.itv.presentation.components.LocalDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Classic 5-tier monochrome stamp ink color (preserved unchanged regardless of selected border style,
 * so health tiers remain immediately recognizable across the calendar).
 */
internal fun resolveStampInkColor(
    tier: DailyHealthTier,
    isDark: Boolean,
    onSelectedSurface: Boolean = false
): Color {
    if (onSelectedSurface) return Color.White
    return when (tier) {
        DailyHealthTier.GOLD -> if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)     // 1단계: 해맑음
        DailyHealthTier.SILVER -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0369A1)   // 2단계: 웃음
        DailyHealthTier.BRONZE -> if (isDark) Color(0xFFA5B4FC) else Color(0xFF4F46E5)   // 3단계: 슬픔
        DailyHealthTier.WARNING -> if (isDark) Color(0xFFFB923C) else Color(0xFFD97706)  // 4단계: 화남
        DailyHealthTier.CRITICAL -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626) // 5단계: 아픔
        DailyHealthTier.IN_PROGRESS -> if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
        DailyHealthTier.NO_DATA -> Color.Transparent
    }
}

/**
 * Signature UI accent color for each decorative stamp border style.
 */
internal fun resolveStampBorderAccentColor(
    style: StampInkStyle,
    isDark: Boolean
): Color = when (style) {
    StampInkStyle.FOREST_DEFAULT -> if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    StampInkStyle.SAKURA_BLOSSOM -> if (isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
    StampInkStyle.STARLIGHT_DAWN -> if (isDark) Color(0xFF818CF8) else Color(0xFF4338CA)
    StampInkStyle.MUGUNGHWA_BLOOM -> if (isDark) Color(0xFFF472C4) else Color(0xFFC0267D)
    StampInkStyle.ROYAL_GOLD -> if (isDark) Color(0xFFFACC15) else Color(0xFFB45309)
}

@Composable
internal fun stampBorderAccentColor(
    style: StampInkStyle = StampInkStyleStore.rememberSelectedStyle()
): Color = resolveStampBorderAccentColor(style = style, isDark = LocalDarkTheme.current)

/**
 * Resolves the monochrome rubber-stamp ink color for each tier (keeps existing health tier colors intact).
 */
@Composable
internal fun stampInkColor(
    tier: DailyHealthTier,
    onSelectedSurface: Boolean = false,
    @Suppress("UNUSED_PARAMETER") inkStyleOverride: StampInkStyle? = null
): Color {
    val isDark = LocalDarkTheme.current
    return resolveStampInkColor(
        tier = tier,
        isDark = isDark,
        onSelectedSurface = onSelectedSurface
    )
}

/**
 * Monochrome ink-outline rubber stamp using ITV's real puppy character silhouette (`itv_puppy_face`)
 * with 5 expressions and optional animated tier reaction (`reactionPhase` in 0f..1f):
 * - GOLD (1단계): 혀 내밀고 해맑게 웃는 얼굴 + 행복한 바운스 & 반짝이/하트
 * - SILVER (2단계): 기분 좋게 웃는 얼굴 + 행복한 바운스 & 반짝이/하트
 * - BRONZE (3단계): 슬픈 얼굴 + 눈물이 흐르는 모션
 * - WARNING (4단계): 화난 얼굴 + 짖는 모션 (입 벌림 + 음파 + 화남 마크)
 * - CRITICAL (5단계): 아픈 얼굴 (체온계) + 열이 나는 모션 (오한 떨림 + 열기 김 + 체온계 펄스)
 * - IN_PROGRESS: 기상 전 집계 중 점선 시계 링
 */
@Composable
internal fun DailyHealthStampBadge(
    tier: DailyHealthTier,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    onSelectedSurface: Boolean = false,
    tiltDegrees: Float = 0f,
    reactionPhase: Float = 0f,
    chewLookProgress: Float = 0f,
    chewGazeYBias: Float = 0f,
    chewForgiveProgress: Float = 0f,
    character: StampCharacterSpec = StampCharacterRegistry.default,
    preloadedOutlineBitmap: ImageBitmap? = null,
    inkStyleOverride: StampInkStyle? = null
) {
    val cachedOutline = preloadedOutlineBitmap ?: remember(character.id) {
        StampCharacterBitmapCache.getCachedMonochromeOutline(character.id)
    }
    val outlineBitmap: ImageBitmap? = if (cachedOutline != null) {
        cachedOutline
    } else {
        val context = LocalContext.current
        val loaded by produceState<ImageBitmap?>(
            initialValue = null,
            key1 = context,
            key2 = character.id
        ) {
            value = withContext(Dispatchers.Default) {
                StampCharacterBitmapCache.getMonochromeOutline(context, character)
            }
        }
        loaded
    }
    val isDark = LocalDarkTheme.current
    val effectiveStyle = inkStyleOverride ?: StampInkStyleStore.rememberSelectedStyle()
    val ink = stampInkColor(tier, onSelectedSurface)
    val p = reactionPhase.coerceIn(0f, 1f)
    val lookP = chewLookProgress.coerceIn(0f, 1f)
    val gazeYBias = chewGazeYBias.coerceIn(-1f, 1f)
    val forgiveP = chewForgiveProgress.coerceIn(0f, 1f)

    // Fast static bitmap cache path: all 37+ resting stamps (including IN_PROGRESS dashed clock)
    // share ~10 tiny cached bitmaps -> 1 GPU drawImage call per stamp, ZERO SW Path Masks!
    if (p <= 0.001f && lookP <= 0.001f && forgiveP <= 0.001f &&
        tier != DailyHealthTier.NO_DATA
    ) {
        Box(
            modifier = modifier
                .size(size)
                .drawWithCache {
                    val wPx = this.size.width.roundToInt().coerceAtLeast(1)
                    val hPx = this.size.height.roundToInt().coerceAtLeast(1)
                    val baked = StaticStampBitmapCache.getOrCreate(
                        character = character,
                        tier = tier,
                        inkStyle = effectiveStyle,
                        ink = ink,
                        isDark = isDark,
                        onSelectedSurface = onSelectedSurface,
                        outlineBitmap = outlineBitmap,
                        widthPx = wPx,
                        heightPx = hPx,
                        density = this,
                        layoutDirection = layoutDirection
                    )
                    val dstSize = IntSize(wPx, hPx)
                    onDrawBehind {
                        if (tiltDegrees != 0f) {
                            rotate(degrees = tiltDegrees, pivot = center) {
                                drawImage(image = baked, dstSize = dstSize)
                            }
                        } else {
                            drawImage(image = baked, dstSize = dstSize)
                        }
                    }
                }
        )
        return
    }

    val tintFilter = remember(ink) { ColorFilter.tint(ink) }

    Canvas(modifier = modifier.size(size)) {
        if (tier == DailyHealthTier.NO_DATA) return@Canvas
        if (tier == DailyHealthTier.IN_PROGRESS) {
            drawInProgressStamp(ink)
            return@Canvas
        }

        val isAnimating = p > 0.001f
        val negDamp = (1f - forgiveP * 1.4f).coerceIn(0f, 1f)

        // Compute whole-face motion offsets for the post-stamp reaction phase
        var animTx = 0f
        var animTy = 0f
        var animRot = 0f
        var animScaleX = 1f
        var animScaleY = 1f

        if (isAnimating) {
            when (tier) {
                DailyHealthTier.GOLD, DailyHealthTier.SILVER -> {
                    // Joyful bounce & happy head wiggle
                    val bounce = abs(sin(p * PI * 3.0)).toFloat()
                    animTy = -this.size.height * 0.055f * bounce
                    animRot = sin(p * PI * 4.0).toFloat() * 7.5f
                    animScaleX = 1f + 0.05f * (1f - bounce)
                    animScaleY = 1f + 0.06f * bounce
                }
                DailyHealthTier.BRONZE -> {
                    // Gentle sad droop & sniffle sway (fades away cleanly when softened by dog chew)
                    val droop = sin(p * PI * 2.0).toFloat()
                    animTy = this.size.height * 0.025f * abs(droop) * negDamp
                    animRot = -3.5f * droop * negDamp
                }
                DailyHealthTier.WARNING -> {
                    // 3 rhythmic barking lunges (fades away cleanly when softened by dog chew)
                    val bark = computeBarkPulse(p) * negDamp
                    animTy = -this.size.height * 0.045f * bark
                    animRot = -5.5f * bark
                    animScaleX = 1f + 0.045f * bark
                    animScaleY = 1f + 0.045f * bark
                }
                DailyHealthTier.CRITICAL -> {
                    // Feverish shiver tremble (calms down cleanly when softened by dog chew)
                    val shiver = sin(p * PI * 24.0).toFloat() * negDamp
                    animTx = this.size.width * 0.016f * shiver
                    animRot = shiver * 1.8f
                }
                else -> Unit
            }
        }

        // Curious head tilt toward the lower-left dog chew + warm contented nod when forgiven!
        if (lookP > 0.001f || forgiveP > 0.001f) {
            val happyPulse = if (forgiveP > 0.45f) {
                val ht = ((forgiveP - 0.45f) / 0.55f).coerceIn(0f, 1f)
                sin(ht * PI).toFloat()
            } else {
                0f
            }
            val postHoldBob = if (forgiveP >= 0.98f && isAnimating) {
                abs(sin(p * PI * 2.0)).toFloat()
            } else {
                0f
            }
            animRot += -6.2f * lookP + sin(forgiveP * PI * 2.0).toFloat() * 2.4f
            animTy += -this.size.height * (0.022f * happyPulse + 0.024f * postHoldBob)
            animScaleX += 0.022f * happyPulse
            animScaleY += 0.026f * happyPulse
        }

        withTransform({
            translate(left = animTx, top = animTy)
            rotate(degrees = tiltDegrees + animRot, pivot = center)
            scale(scaleX = animScaleX, scaleY = animScaleY, pivot = center)
        }) {
            drawRealCharacterStamp(
                tier = tier,
                inkStyle = effectiveStyle,
                ink = ink,
                isDark = isDark,
                onSelectedSurface = onSelectedSurface,
                tintFilter = tintFilter,
                outlineBitmap = outlineBitmap,
                character = character,
                reactionPhase = p,
                chewLookProgress = lookP,
                chewGazeYBias = gazeYBias,
                chewForgiveProgress = forgiveP
            )
        }
    }
}

/**
 * In-memory LRU cache of pre-rasterized static rubber-stamp badges (typically ~10 entries, <500 KB total).
 * Shared across all calendar day cells, tally badges, and test bar items so scrolling requires zero vector path work.
 */
private object StaticStampBitmapCache {
    private val cache = LruCache<String, ImageBitmap>(60)
    private val drawScope = CanvasDrawScope()

    fun getOrCreate(
        character: StampCharacterSpec,
        tier: DailyHealthTier,
        inkStyle: StampInkStyle,
        ink: Color,
        isDark: Boolean,
        onSelectedSurface: Boolean,
        outlineBitmap: ImageBitmap?,
        widthPx: Int,
        heightPx: Int,
        density: Density,
        layoutDirection: LayoutDirection
    ): ImageBitmap {
        val key = "${character.id}|${tier.name}|${inkStyle.id}|${ink.toArgb()}|$isDark|$onSelectedSurface|${widthPx}x${heightPx}|${outlineBitmap != null}"
        cache.get(key)?.let { return it }

        val bitmap = ImageBitmap(widthPx, heightPx, ImageBitmapConfig.Argb8888)
        val canvas = ComposeCanvas(bitmap)
        val tintFilter = ColorFilter.tint(ink)
        drawScope.draw(
            density = density,
            layoutDirection = layoutDirection,
            canvas = canvas,
            size = Size(widthPx.toFloat(), heightPx.toFloat())
        ) {
            if (tier == DailyHealthTier.IN_PROGRESS) {
                drawInProgressStamp(ink)
            } else {
                drawRealCharacterStamp(
                    tier = tier,
                    inkStyle = inkStyle,
                    ink = ink,
                    isDark = isDark,
                    onSelectedSurface = onSelectedSurface,
                    tintFilter = tintFilter,
                    outlineBitmap = outlineBitmap,
                    character = character,
                    reactionPhase = 0f
                )
            }
        }
        cache.put(key, bitmap)
        return bitmap
    }
}

/**
 * Computes a crisp 3-bark rhythmic pulse (0f..1f) over phase `p` in [0..1].
 */
private fun computeBarkPulse(p: Float): Float {
    if (p <= 0.01f) return 0f
    val local = (p * 3f) % 1f
    return when {
        local < 0.22f -> sin((local / 0.22f) * PI).toFloat().coerceIn(0f, 1f)
        local < 0.44f -> sin(((local - 0.22f) / 0.22f) * PI).toFloat().coerceIn(0f, 1f) * 0.65f
        else -> 0f
    }
}

/**
 * Compact inline "도장 쾅!" slam wrapper used in the detail verdict banner.
 */
@Composable
internal fun SlammablePuppyStamp(
    tier: DailyHealthTier,
    slamKey: Int,
    modifier: Modifier = Modifier,
    size: Dp = 62.dp,
    onSelectedSurface: Boolean = false,
    tiltDegrees: Float = -4f,
    character: StampCharacterSpec = StampCharacterRegistry.default,
    inkStyleOverride: StampInkStyle? = null
) {
    val haptic = LocalHapticFeedback.current
    val ink = stampInkColor(tier, onSelectedSurface, inkStyleOverride = inkStyleOverride)
    val scale = remember { Animatable(1f) }
    val alpha = remember { Animatable(1f) }
    val rippleProgress = remember { Animatable(1f) }

    LaunchedEffect(slamKey) {
        if (slamKey <= 0) return@LaunchedEffect
        scale.snapTo(2.2f)
        alpha.snapTo(0.25f)
        rippleProgress.snapTo(0f)

        alpha.animateTo(1f, tween(durationMillis = 110))
        scale.animateTo(
            targetValue = 0.86f,
            animationSpec = tween(durationMillis = 130, easing = FastOutLinearInEasing)
        )
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        rippleProgress.animateTo(1f, tween(durationMillis = 340))
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (rippleProgress.value < 0.99f) {
            Canvas(modifier = Modifier.size(size)) {
                val p = rippleProgress.value
                val r = (this.size.minDimension * 0.46f) * (1f + p * 0.55f)
                drawCircle(
                    color = ink.copy(alpha = (1f - p) * 0.55f),
                    radius = r,
                    style = Stroke(width = (this.size.minDimension * 0.042f * (1f - p * 0.6f)).coerceAtLeast(1f))
                )
            }
        }

        DailyHealthStampBadge(
            tier = tier,
            size = size,
            onSelectedSurface = onSelectedSurface,
            tiltDegrees = tiltDegrees,
            character = character,
            inkStyleOverride = inkStyleOverride,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            }
        )
    }
}

private fun DrawScope.drawStampBorderFrame(
    frameStyle: StampInkFrameStyle,
    isDark: Boolean,
    onSelectedSurface: Boolean
) {
    if (frameStyle == StampInkFrameStyle.NONE) return
    val minDim = size.minDimension
    val strokeW = (minDim * 0.028f).coerceAtLeast(1.0f)

    when (frameStyle) {
        StampInkFrameStyle.NONE -> Unit

        StampInkFrameStyle.SAKURA_WREATH -> {
            // 봄 벚꽃 테두리: 연분홍 꽃가지 링 + 5장 노치 벚꽃 송이 + 흩날리는 꽃잎
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val outerR = minDim * 0.436f
            val ringColor = when {
                onSelectedSurface -> Color.White.copy(alpha = 0.78f)
                isDark -> Color(0xFFF472B6).copy(alpha = 0.75f)
                else -> Color(0xFFEC4899).copy(alpha = 0.62f)
            }
            val petalFill = when {
                onSelectedSurface -> Color(0xFFFFF1F7)
                isDark -> Color(0xFFFBCFE8)
                else -> Color(0xFFFCE7F3)
            }
            val petalStroke = when {
                onSelectedSurface -> Color.White
                isDark -> Color(0xFFF472B6)
                else -> Color(0xFFDB2777)
            }
            val centerDotColor = when {
                onSelectedSurface -> Color(0xFFFDA4AF)
                isDark -> Color(0xFFF43F5E)
                else -> Color(0xFFE11D48)
            }
            val pollenColor = if (onSelectedSurface) Color.White else Color(0xFFFDE047)

            // 부드러운 분홍 이중 화관 링
            drawCircle(
                color = ringColor,
                radius = outerR,
                center = center,
                style = Stroke(width = strokeW * 0.95f)
            )
            drawCircle(
                color = petalFill.copy(alpha = 0.65f),
                radius = outerR * 0.925f,
                center = center,
                style = Stroke(
                    width = strokeW * 0.65f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(minDim * 0.045f, minDim * 0.045f), 0f)
                )
            )

            // 5송이 벚꽃 (상단 + 네 모서리 대칭 배치, 캔버스 경계 안쪽에 꼭 맞게 배치)
            val blossomSpecs = listOf(
                Triple(-90.0, 0.062f, 18f),
                Triple(-142.0, 0.058f, -12f),
                Triple(-38.0, 0.058f, 12f),
                Triple(142.0, 0.060f, 24f),
                Triple(38.0, 0.060f, -24f)
            )
            blossomSpecs.forEach { (deg, rFrac, rotDeg) ->
                val rad = deg * (PI / 180.0)
                val bx = center.x + (cos(rad) * outerR).toFloat()
                val by = center.y + (sin(rad) * outerR).toFloat()
                drawSakuraBlossom(
                    center = Offset(bx, by),
                    radius = minDim * rFrac,
                    rotationDeg = rotDeg,
                    petalFill = petalFill,
                    petalStroke = petalStroke,
                    centerColor = centerDotColor,
                    pollenColor = pollenColor,
                    strokeW = (minDim * 0.014f).coerceAtLeast(0.75f)
                )
            }

            // 링 사이사이 흩날리는 작은 벚꽃잎
            val petalAngles = listOf(-178.0, -2.0, 90.0, 114.0, 66.0)
            petalAngles.forEachIndexed { idx, deg ->
                val rad = deg * (PI / 180.0)
                val px = center.x + (cos(rad) * outerR).toFloat()
                val py = center.y + (sin(rad) * outerR).toFloat()
                drawLooseSakuraPetal(
                    center = Offset(px, py),
                    length = minDim * 0.056f,
                    angleDeg = (deg + if (idx % 2 == 0) 35.0 else -35.0).toFloat(),
                    fill = petalFill,
                    outline = petalStroke,
                    strokeW = (minDim * 0.011f).coerceAtLeast(0.65f)
                )
            }
        }

        StampInkFrameStyle.STARLIGHT_RING -> {
            // 새벽 별빛 테두리: 인디고 밤하늘 링 + 금빛 초승달 + 반짝이는 4각 별빛 & 별가루
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val outerR = minDim * 0.438f
            val ringColor = when {
                onSelectedSurface -> Color.White.copy(alpha = 0.82f)
                isDark -> Color(0xFF818CF8)
                else -> Color(0xFF4338CA)
            }
            val orbitColor = when {
                onSelectedSurface -> Color.White.copy(alpha = 0.55f)
                isDark -> Color(0xFF38BDF8).copy(alpha = 0.72f)
                else -> Color(0xFF0284C7).copy(alpha = 0.58f)
            }
            val starGold = when {
                onSelectedSurface -> Color(0xFFFFFBEB)
                isDark -> Color(0xFFFDE047)
                else -> Color(0xFFF59E0B)
            }
            val starHighlight = if (onSelectedSurface) Color.White else Color(0xFFFFFBEB)

            drawCircle(
                color = ringColor,
                radius = outerR,
                center = center,
                style = Stroke(width = strokeW * 1.05f)
            )
            drawCircle(
                color = orbitColor,
                radius = outerR * 0.92f,
                center = center,
                style = Stroke(
                    width = strokeW * 0.65f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(minDim * 0.032f, minDim * 0.042f), 0f)
                )
            )

            // 좌상단 금빛 초승달
            val moonRad = (-130.0) * (PI / 180.0)
            val moonCenter = Offset(
                center.x + (cos(moonRad) * outerR).toFloat(),
                center.y + (sin(moonRad) * outerR).toFloat()
            )
            drawCrescentMoon(
                center = moonCenter,
                radius = minDim * 0.060f,
                fill = starGold,
                outline = ringColor,
                strokeW = (minDim * 0.013f).coerceAtLeast(0.75f)
            )

            // 반짝이는 4각 별 (우상단, 우하단, 좌하단, 상단)
            val stars = listOf(
                Triple(-42.0, 0.060f, starGold),
                Triple(32.0, 0.052f, orbitColor),
                Triple(138.0, 0.056f, starGold),
                Triple(-82.0, 0.042f, starHighlight)
            )
            stars.forEach { (deg, rFrac, col) ->
                val rad = deg * (PI / 180.0)
                val sx = center.x + (cos(rad) * outerR).toFloat()
                val sy = center.y + (sin(rad) * outerR).toFloat()
                drawSparkleStarFilled(
                    center = Offset(sx, sy),
                    radius = minDim * rFrac,
                    fill = col,
                    coreHighlight = starHighlight
                )
            }

            // 잔잔한 별가루 점
            val dustAngles = listOf(-170.0, -5.0, 75.0, 108.0, 178.0)
            dustAngles.forEachIndexed { idx, deg ->
                val rad = deg * (PI / 180.0)
                val dx = center.x + (cos(rad) * outerR).toFloat()
                val dy = center.y + (sin(rad) * outerR).toFloat()
                drawCircle(
                    color = if (idx % 2 == 0) starGold else orbitColor,
                    radius = (minDim * 0.018f).coerceAtLeast(0.9f),
                    center = Offset(dx, dy)
                )
            }
        }

        StampInkFrameStyle.MUGUNGHWA_WREATH -> {
            // 무궁화 테두리: 연분홍~자주 링 + 싱그러운 초록 잎사귀 + 5장 둥근 꽃잎 & 진홍 단심(중심) 무궁화
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val outerR = minDim * 0.432f
            val ringColor = when {
                onSelectedSurface -> Color.White.copy(alpha = 0.80f)
                isDark -> Color(0xFFE879F9).copy(alpha = 0.72f)
                else -> Color(0xFFC0267D).copy(alpha = 0.65f)
            }
            val leafFill = when {
                onSelectedSurface -> Color(0xFFDCFCE7)
                isDark -> Color(0xFF4ADE80)
                else -> Color(0xFF22C55E)
            }
            val leafStroke = when {
                onSelectedSurface -> Color.White
                isDark -> Color(0xFF16A34A)
                else -> Color(0xFF15803D)
            }
            val petalOuter = when {
                onSelectedSurface -> Color(0xFFFFF5FA)
                isDark -> Color(0xFFF5D0FE)
                else -> Color(0xFFFCE7F3)
            }
            val petalRim = when {
                onSelectedSurface -> Color.White
                isDark -> Color(0xFFF077B8)
                else -> Color(0xFFD94695)
            }
            val dansimCrimson = when {
                onSelectedSurface -> Color(0xFFFB7185)
                isDark -> Color(0xFFE11D48)
                else -> Color(0xFFBE123C)
            }
            val stamenGold = if (onSelectedSurface) Color.White else Color(0xFFFACC15)

            // 은은한 무궁화 링
            drawCircle(
                color = ringColor,
                radius = outerR,
                center = center,
                style = Stroke(width = strokeW * 1.0f)
            )
            drawCircle(
                color = petalRim.copy(alpha = 0.42f),
                radius = outerR * 0.92f,
                center = center,
                style = Stroke(width = strokeW * 0.55f)
            )

            // 무궁화 꽃 위치 3곳(상단, 좌하단, 우하단) + 각 꽃 양옆 초록 잎사귀
            val flowerSpecs = listOf(
                Triple(-90.0, 0.066f, 0f),
                Triple(148.0, 0.064f, -20f),
                Triple(32.0, 0.064f, 20f)
            )
            // 먼저 잎사귀를 그려 꽃잎 뒤에서 자연스럽게 뻗어나오게 연출
            flowerSpecs.forEach { (deg, _, _) ->
                listOf(-22.0, 22.0).forEach { offsetDeg ->
                    val leafDeg = deg + offsetDeg
                    val rad = leafDeg * (PI / 180.0)
                    val lx = center.x + (cos(rad) * outerR).toFloat()
                    val ly = center.y + (sin(rad) * outerR).toFloat()
                    drawMugunghwaLeaf(
                        center = Offset(lx, ly),
                        length = minDim * 0.064f,
                        angleDeg = (leafDeg + if (offsetDeg > 0) 75.0 else -75.0).toFloat(),
                        fill = leafFill,
                        outline = leafStroke,
                        strokeW = (minDim * 0.012f).coerceAtLeast(0.7f)
                    )
                }
            }

            // 좌우 여백 작은 무궁화 봉오리
            listOf(-152.0, -28.0, 90.0).forEach { deg ->
                val rad = deg * (PI / 180.0)
                val bx = center.x + (cos(rad) * outerR).toFloat()
                val by = center.y + (sin(rad) * outerR).toFloat()
                drawCircle(color = petalRim, radius = (minDim * 0.024f).coerceAtLeast(1.0f), center = Offset(bx, by))
                drawCircle(color = petalOuter, radius = (minDim * 0.014f).coerceAtLeast(0.65f), center = Offset(bx, by))
            }

            // 5장 둥근 꽃잎 + 진홍 단심 + 황금 꽃술 무궁화 그리기
            flowerSpecs.forEach { (deg, rFrac, rotDeg) ->
                val rad = deg * (PI / 180.0)
                val fx = center.x + (cos(rad) * outerR).toFloat()
                val fy = center.y + (sin(rad) * outerR).toFloat()
                drawMugunghwaFlower(
                    center = Offset(fx, fy),
                    radius = minDim * rFrac,
                    rotationDeg = rotDeg,
                    petalFill = petalOuter,
                    petalStroke = petalRim,
                    dansimColor = dansimCrimson,
                    stamenColor = stamenGold,
                    strokeW = (minDim * 0.013f).coerceAtLeast(0.75f)
                )
            }
        }

        StampInkFrameStyle.ROYAL_CROWN_DOUBLE -> {
            // 황금 왕관 테두리: 찬란한 이중 황금 링 + 상단 중앙 3봉우리 왕관(보석 포함) + 반짝이는 스파클
            val center = Offset(size.width * 0.5f, size.height * 0.545f)
            val outerR = minDim * 0.415f
            val goldPrimary = when {
                onSelectedSurface -> Color.White
                isDark -> Color(0xFFFACC15)
                else -> Color(0xFFD97706)
            }
            val goldBright = when {
                onSelectedSurface -> Color(0xFFFFFBEB)
                isDark -> Color(0xFFFEF08A)
                else -> Color(0xFFFBBF24)
            }
            val goldDeep = when {
                onSelectedSurface -> Color.White.copy(alpha = 0.85f)
                isDark -> Color(0xFFB45309)
                else -> Color(0xFF92400E)
            }
            val rubyGem = if (onSelectedSurface) Color(0xFFFDA4AF) else Color(0xFFE11D48)
            val emeraldGem = if (onSelectedSurface) Color(0xFFBBF7D0) else Color(0xFF10B981)

            // 외곽 광택 황금 링 + 내부 필리그리 점선 링
            drawCircle(
                color = goldPrimary,
                radius = outerR,
                center = center,
                style = Stroke(width = strokeW * 1.25f)
            )
            drawCircle(
                color = goldBright.copy(alpha = 0.85f),
                radius = outerR * 0.945f,
                center = center,
                style = Stroke(width = strokeW * 0.55f)
            )
            drawCircle(
                color = goldPrimary.copy(alpha = 0.65f),
                radius = outerR * 0.885f,
                center = center,
                style = Stroke(
                    width = strokeW * 0.65f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(minDim * 0.036f, minDim * 0.030f), 0f)
                )
            )

            // 측면·하단 황금 구슬 포인트
            val beadAngles = listOf(-150.0, -30.0, 15.0, 55.0, 90.0, 125.0, 165.0)
            beadAngles.forEach { deg ->
                val rad = deg * (PI / 180.0)
                val gx = center.x + (cos(rad) * outerR).toFloat()
                val gy = center.y + (sin(rad) * outerR).toFloat()
                drawCircle(color = goldDeep, radius = (minDim * 0.022f).coerceAtLeast(1.0f), center = Offset(gx, gy))
                drawCircle(color = goldBright, radius = (minDim * 0.013f).coerceAtLeast(0.7f), center = Offset(gx, gy))
            }

            // 상단 정중앙 황금 왕관! (캔버스 상단에 잘리지 않도록 안전하게 배치)
            val crownBaseY = center.y - outerR + minDim * 0.020f
            val crownW = minDim * 0.27f
            val crownH = minDim * 0.132f
            val crownPath = Path().apply {
                moveTo(center.x - crownW * 0.42f, crownBaseY)
                lineTo(center.x - crownW * 0.50f, crownBaseY - crownH * 0.72f)
                lineTo(center.x - crownW * 0.20f, crownBaseY - crownH * 0.34f)
                lineTo(center.x, crownBaseY - crownH * 0.96f)
                lineTo(center.x + crownW * 0.20f, crownBaseY - crownH * 0.34f)
                lineTo(center.x + crownW * 0.50f, crownBaseY - crownH * 0.72f)
                lineTo(center.x + crownW * 0.42f, crownBaseY)
                close()
            }
            drawPath(crownPath, color = goldBright)
            drawPath(
                crownPath,
                color = goldDeep,
                style = Stroke(width = (minDim * 0.017f).coerceAtLeast(0.9f), join = StrokeJoin.Round)
            )

            // 왕관 하단 밴드 & 보석 (중앙 루비 + 좌우 에메랄드)
            drawLine(
                color = goldDeep,
                start = Offset(center.x - crownW * 0.40f, crownBaseY - crownH * 0.16f),
                end = Offset(center.x + crownW * 0.40f, crownBaseY - crownH * 0.16f),
                strokeWidth = (minDim * 0.014f).coerceAtLeast(0.8f),
                cap = StrokeCap.Round
            )
            val gemR = (minDim * 0.019f).coerceAtLeast(0.9f)
            drawCircle(color = rubyGem, radius = gemR, center = Offset(center.x, crownBaseY - crownH * 0.32f))
            drawCircle(color = emeraldGem, radius = gemR * 0.78f, center = Offset(center.x - crownW * 0.24f, crownBaseY - crownH * 0.26f))
            drawCircle(color = emeraldGem, radius = gemR * 0.78f, center = Offset(center.x + crownW * 0.24f, crownBaseY - crownH * 0.26f))

            // 왕관 세 꼭대기 황금 진주 장식
            val orbR = (minDim * 0.020f).coerceAtLeast(0.95f)
            listOf(
                Offset(center.x, crownBaseY - crownH * 0.98f),
                Offset(center.x - crownW * 0.50f, crownBaseY - crownH * 0.74f),
                Offset(center.x + crownW * 0.50f, crownBaseY - crownH * 0.74f)
            ).forEach { orb ->
                drawCircle(color = goldDeep, radius = orbR, center = orb)
                drawCircle(color = Color(0xFFFFFBEB), radius = orbR * 0.58f, center = orb)
            }

            // 왕관 좌우 + 테두리 사방 반짝이는 황금 스파클 (✦)
            val crownSparkles = listOf(
                Triple(Offset(center.x - crownW * 0.78f, crownBaseY - crownH * 0.56f), 0.056f, goldBright),
                Triple(Offset(center.x + crownW * 0.78f, crownBaseY - crownH * 0.56f), 0.056f, goldBright),
                Triple(
                    Offset(
                        center.x + (cos(145.0 * PI / 180.0) * outerR).toFloat(),
                        center.y + (sin(145.0 * PI / 180.0) * outerR).toFloat()
                    ),
                    0.048f,
                    goldBright
                ),
                Triple(
                    Offset(
                        center.x + (cos(35.0 * PI / 180.0) * outerR).toFloat(),
                        center.y + (sin(35.0 * PI / 180.0) * outerR).toFloat()
                    ),
                    0.048f,
                    goldBright
                )
            )
            crownSparkles.forEach { (pos, rFrac, col) ->
                drawSparkleStarFilled(
                    center = pos,
                    radius = minDim * rFrac,
                    fill = col,
                    coreHighlight = Color(0xFFFFFBEB)
                )
            }
        }
    }
}

private fun DrawScope.drawSakuraBlossom(
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    petalFill: Color,
    petalStroke: Color,
    centerColor: Color,
    pollenColor: Color,
    strokeW: Float
) {
    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = rotationDeg, pivot = Offset.Zero)
    }) {
        for (i in 0 until 5) {
            rotate(degrees = i * 72f, pivot = Offset.Zero) {
                // 벚꽃 특유의 끝이 살짝 갈라진(노치) 꽃잎
                val petal = Path().apply {
                    moveTo(0f, -radius * 0.12f)
                    cubicTo(
                        -radius * 0.44f, -radius * 0.34f,
                        -radius * 0.46f, -radius * 0.88f,
                        -radius * 0.14f, -radius * 0.98f
                    )
                    lineTo(0f, -radius * 0.80f) // 벚꽃 노치!
                    lineTo(radius * 0.14f, -radius * 0.98f)
                    cubicTo(
                        radius * 0.46f, -radius * 0.88f,
                        radius * 0.44f, -radius * 0.34f,
                        0f, -radius * 0.12f
                    )
                    close()
                }
                drawPath(petal, color = petalFill)
                drawPath(petal, color = petalStroke, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            }
        }
        drawCircle(color = centerColor, radius = radius * 0.24f, center = Offset.Zero)
        drawCircle(color = pollenColor, radius = radius * 0.11f, center = Offset.Zero)
    }
}

private fun DrawScope.drawLooseSakuraPetal(
    center: Offset,
    length: Float,
    angleDeg: Float,
    fill: Color,
    outline: Color,
    strokeW: Float
) {
    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
    }) {
        val r = length * 0.5f
        val path = Path().apply {
            moveTo(0f, r)
            cubicTo(-r * 0.72f, r * 0.2f, -r * 0.65f, -r * 0.85f, -r * 0.16f, -r)
            lineTo(0f, -r * 0.72f)
            lineTo(r * 0.16f, -r)
            cubicTo(r * 0.65f, -r * 0.85f, r * 0.72f, r * 0.2f, 0f, r)
            close()
        }
        drawPath(path, color = fill)
        drawPath(path, color = outline, style = Stroke(width = strokeW, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawMugunghwaFlower(
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    petalFill: Color,
    petalStroke: Color,
    dansimColor: Color,
    stamenColor: Color,
    strokeW: Float
) {
    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = rotationDeg, pivot = Offset.Zero)
    }) {
        // 5장의 넓고 둥근 무궁화 꽃잎
        for (i in 0 until 5) {
            rotate(degrees = i * 72f, pivot = Offset.Zero) {
                val petal = Path().apply {
                    moveTo(0f, -radius * 0.08f)
                    cubicTo(
                        -radius * 0.56f, -radius * 0.26f,
                        -radius * 0.60f, -radius * 0.96f,
                        0f, -radius * 1.00f
                    )
                    cubicTo(
                        radius * 0.60f, -radius * 0.96f,
                        radius * 0.56f, -radius * 0.26f,
                        0f, -radius * 0.08f
                    )
                    close()
                }
                drawPath(petal, color = petalFill)
                drawPath(petal, color = petalStroke, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            }
        }
        // 무궁화 특유의 진홍색 단심(중심) + 꽃잎 안쪽으로 뻗는 방사형 결
        drawCircle(color = dansimColor, radius = radius * 0.34f, center = Offset.Zero)
        for (i in 0 until 5) {
            val rad = (i * 72.0 - 90.0) * (PI / 180.0)
            drawLine(
                color = dansimColor.copy(alpha = 0.88f),
                start = Offset.Zero,
                end = Offset((cos(rad) * radius * 0.52f).toFloat(), (sin(rad) * radius * 0.52f).toFloat()),
                strokeWidth = (strokeW * 1.05f).coerceAtLeast(0.75f),
                cap = StrokeCap.Round
            )
        }
        // 중앙 황금빛 꽃술
        drawCircle(color = stamenColor, radius = radius * 0.14f, center = Offset.Zero)
    }
}

private fun DrawScope.drawMugunghwaLeaf(
    center: Offset,
    length: Float,
    angleDeg: Float,
    fill: Color,
    outline: Color,
    strokeW: Float
) {
    withTransform({
        translate(left = center.x, top = center.y)
        rotate(degrees = angleDeg, pivot = Offset.Zero)
    }) {
        val r = length * 0.5f
        val leaf = Path().apply {
            moveTo(0f, r)
            cubicTo(-r * 0.72f, r * 0.35f, -r * 0.58f, -r * 0.45f, 0f, -r)
            cubicTo(r * 0.58f, -r * 0.45f, r * 0.72f, r * 0.35f, 0f, r)
            close()
        }
        drawPath(leaf, color = fill)
        drawPath(leaf, color = outline, style = Stroke(width = strokeW, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawCrescentMoon(
    center: Offset,
    radius: Float,
    fill: Color,
    outline: Color,
    strokeW: Float
) {
    val path = Path().apply {
        moveTo(center.x + radius * 0.25f, center.y - radius * 0.88f)
        cubicTo(
            center.x - radius * 0.92f, center.y - radius * 0.72f,
            center.x - radius * 0.92f, center.y + radius * 0.72f,
            center.x + radius * 0.25f, center.y + radius * 0.88f
        )
        cubicTo(
            center.x - radius * 0.26f, center.y + radius * 0.45f,
            center.x - radius * 0.26f, center.y - radius * 0.45f,
            center.x + radius * 0.25f, center.y - radius * 0.88f
        )
        close()
    }
    drawPath(path, color = fill)
    drawPath(path, color = outline, style = Stroke(width = strokeW, join = StrokeJoin.Round))
}

private fun DrawScope.drawSparkleStarFilled(
    center: Offset,
    radius: Float,
    fill: Color,
    coreHighlight: Color
) {
    val inner = radius * 0.26f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x + inner * 0.4f, center.y - inner * 0.4f, center.x + radius, center.y)
        quadraticTo(center.x + inner * 0.4f, center.y + inner * 0.4f, center.x, center.y + radius)
        quadraticTo(center.x - inner * 0.4f, center.y + inner * 0.4f, center.x - radius, center.y)
        quadraticTo(center.x - inner * 0.4f, center.y - inner * 0.4f, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = fill)
    drawCircle(color = coreHighlight, radius = (radius * 0.24f).coerceAtLeast(0.6f), center = center)
}

private fun DrawScope.drawRealCharacterStamp(
    tier: DailyHealthTier,
    inkStyle: StampInkStyle,
    ink: Color,
    isDark: Boolean,
    onSelectedSurface: Boolean,
    tintFilter: ColorFilter,
    outlineBitmap: ImageBitmap?,
    character: StampCharacterSpec,
    reactionPhase: Float,
    chewLookProgress: Float = 0f,
    chewGazeYBias: Float = 0f,
    chewForgiveProgress: Float = 0f
) {
    val w = size.width
    val h = size.height

    // Decorative outer stamp border for unlocked streak styles (preserves classic stamp colors inside!)
    drawStampBorderFrame(inkStyle.frameStyle, isDark = isDark, onSelectedSurface = onSelectedSurface)

    // Maximize inner puppy silhouette inside the decorative border while leaving clean ring clearance
    val imgW = when (inkStyle.frameStyle) {
        StampInkFrameStyle.NONE -> w * 0.96f
        StampInkFrameStyle.ROYAL_CROWN_DOUBLE -> w * 0.78f
        else -> w * 0.82f
    }
    val imgH = imgW / character.aspectRatio
    val imgLeft = (w - imgW) * 0.5f
    val imgTop = (h - imgH) * when (inkStyle.frameStyle) {
        StampInkFrameStyle.NONE -> 0.56f
        StampInkFrameStyle.ROYAL_CROWN_DOUBLE -> 0.59f
        else -> 0.53f
    }

    // Map normalized face landmarks using `character.landmarks` so any swapped/added mascot aligns cleanly!
    fun pt(nx: Float, ny: Float): Offset =
        character.landmarks.toCanvasOffset(nx, ny, imgLeft, imgTop, imgW, imgH)

    // 1. Draw ITV's genuine puppy face outline silhouette in pure monochrome stamp ink
    if (outlineBitmap != null) {
        drawImage(
            image = outlineBitmap,
            dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()),
            dstSize = IntSize(imgW.roundToInt().coerceAtLeast(1), imgH.roundToInt().coerceAtLeast(1)),
            colorFilter = tintFilter
        )
    } else {
        drawFallbackHeadOutline(imgLeft, imgTop, imgW, imgH, ink)
    }

    val lineW = (imgW * 0.064f).coerceAtLeast(2.1f)
    val thinW = (imgW * 0.050f).coerceAtLeast(1.65f)
    val stroke = Stroke(width = lineW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val thinStroke = Stroke(width = thinW, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // 2. Cute puppy nose dot centered at exact real landmark (0.515, 0.610)
    val noseCenter = pt(0.515f, 0.612f)
    drawOval(
        color = ink,
        topLeft = Offset(noseCenter.x - imgW * 0.044f, noseCenter.y - imgH * 0.032f),
        size = Size(imgW * 0.088f, imgH * 0.064f)
    )

    val isAnim = reactionPhase > 0.001f

    // 3. Monochrome ink expressions aligned precisely to (0.405, 0.515) & (0.625, 0.515) eyes
    when (tier) {
        DailyHealthTier.GOLD -> {
            // 1단계: 혀를 내밀고 해맑게 웃는 얼굴
            val leftEye = Path().apply {
                val p0 = pt(0.355f, 0.535f)
                val ctrl = pt(0.405f, 0.445f)
                val p1 = pt(0.455f, 0.535f)
                moveTo(p0.x, p0.y)
                quadraticTo(ctrl.x, ctrl.y, p1.x, p1.y)
            }
            val rightEye = Path().apply {
                val p0 = pt(0.575f, 0.535f)
                val ctrl = pt(0.625f, 0.445f)
                val p1 = pt(0.675f, 0.535f)
                moveTo(p0.x, p0.y)
                quadraticTo(ctrl.x, ctrl.y, p1.x, p1.y)
            }
            drawPath(leftEye, color = ink, style = stroke)
            drawPath(rightEye, color = ink, style = stroke)

            // Wide happy open mouth + playful tongue outline (subtle wiggle when animating)
            val tongueWiggle = if (isAnim) sin(reactionPhase * PI * 6.0).toFloat() * 0.015f else 0f
            val mouthTop = Path().apply {
                val m0 = pt(0.415f, 0.675f)
                val mc = pt(0.515f, 0.725f)
                val m1 = pt(0.615f, 0.675f)
                moveTo(m0.x, m0.y)
                quadraticTo(mc.x, mc.y, m1.x, m1.y)
            }
            drawPath(mouthTop, color = ink, style = thinStroke)

            val tongue = Path().apply {
                val tL = pt(0.465f + tongueWiggle, 0.700f)
                val tLB = pt(0.465f + tongueWiggle, 0.785f)
                val cL = pt(0.465f + tongueWiggle, 0.855f)
                val cR = pt(0.565f + tongueWiggle, 0.855f)
                val tRB = pt(0.565f + tongueWiggle, 0.785f)
                val tR = pt(0.565f + tongueWiggle, 0.700f)
                moveTo(tL.x, tL.y)
                lineTo(tLB.x, tLB.y)
                cubicTo(cL.x, cL.y, cR.x, cR.y, tRB.x, tRB.y)
                lineTo(tR.x, tR.y)
            }
            drawPath(tongue, color = ink, style = thinStroke)
            drawLine(
                color = ink,
                start = pt(0.515f + tongueWiggle, 0.715f),
                end = pt(0.515f + tongueWiggle, 0.790f),
                strokeWidth = thinW * 0.75f,
                cap = StrokeCap.Round
            )

            // Happy sparkle rays above head (static subtle rays + animated floating sparkles & hearts)
            if (!isAnim) {
                drawLine(ink, pt(0.515f, 0.01f), pt(0.515f, -0.08f), thinW * 0.85f, StrokeCap.Round)
                drawLine(ink, pt(0.39f, 0.05f), pt(0.34f, -0.02f), thinW * 0.85f, StrokeCap.Round)
                drawLine(ink, pt(0.64f, 0.05f), pt(0.69f, -0.02f), thinW * 0.85f, StrokeCap.Round)
            } else {
                drawHappyCelebrationEffects(pt = ::pt, imgW = imgW, ink = ink, thinW = thinW, p = reactionPhase, extraRich = true)
            }
        }

        DailyHealthTier.SILVER -> {
            // 2단계: 기분 좋게 웃는 얼굴 (동글 반짝 눈 + 귀여운 w 미소)
            val eyeRadius = (imgW * 0.042f).coerceAtLeast(1.8f)
            drawCircle(color = ink, radius = eyeRadius, center = pt(0.405f, 0.515f))
            drawCircle(color = ink, radius = eyeRadius, center = pt(0.625f, 0.515f))

            // Cute happy 'w' puppy smile
            val smile = Path().apply {
                val p0 = pt(0.415f, 0.690f)
                val c1 = pt(0.465f, 0.765f)
                val mid = pt(0.515f, 0.680f)
                val c2 = pt(0.565f, 0.765f)
                val p1 = pt(0.615f, 0.690f)
                moveTo(p0.x, p0.y)
                quadraticTo(c1.x, c1.y, mid.x, mid.y)
                quadraticTo(c2.x, c2.y, p1.x, p1.y)
            }
            drawPath(smile, color = ink, style = thinStroke)

            if (isAnim) {
                drawHappyCelebrationEffects(pt = ::pt, imgW = imgW, ink = ink, thinW = thinW, p = reactionPhase, extraRich = false)
            }
        }

        DailyHealthTier.BRONZE -> {
            // 3단계: 슬픈 얼굴 -> 강아지 껌을 바라보며 눈썹·입매가 사르르 풀어지는 미소로 전환!
            val lookP = chewLookProgress.coerceIn(0f, 1f)
            val forgiveP = chewForgiveProgress.coerceIn(0f, 1f)
            val gazeX = -0.030f * lookP
            val gazeY = (0.022f * chewGazeYBias) * lookP

            // Sad brows gently lift & straighten out, fading softly as expression relaxes
            val browAlpha = (1f - ((forgiveP - 0.35f) / 0.50f).coerceIn(0f, 1f))
            if (browAlpha > 0.02f) {
                val lift = forgiveP.coerceIn(0f, 1f)
                drawLine(
                    ink.copy(alpha = browAlpha),
                    pt(0.355f, 0.455f - 0.034f * lift),
                    pt(0.445f, 0.415f + 0.004f * lift),
                    thinW,
                    StrokeCap.Round
                )
                drawLine(
                    ink.copy(alpha = browAlpha),
                    pt(0.675f, 0.455f - 0.034f * lift),
                    pt(0.585f, 0.415f + 0.004f * lift),
                    thinW,
                    StrokeCap.Round
                )
            }

            // Round eyes track the descending dog chew down-left & brighten slightly!
            val eyeRadius = (imgW * (0.040f + 0.005f * forgiveP)).coerceAtLeast(1.7f)
            drawCircle(color = ink, radius = eyeRadius, center = pt(0.405f + gazeX, 0.525f + gazeY))
            drawCircle(color = ink, radius = eyeRadius, center = pt(0.625f + gazeX, 0.525f + gazeY))

            // Smooth mouth transition: downturned sad frown -> warm relieved 'w' puppy smile
            val frownAlpha = (1f - ((forgiveP - 0.10f) / 0.34f).coerceIn(0f, 1f))
            if (frownAlpha > 0.02f) {
                val flatten = (forgiveP / 0.45f).coerceIn(0f, 1f)
                val frown = Path().apply {
                    val p0 = pt(0.435f, 0.755f - 0.025f * flatten)
                    val ctrl = pt(0.515f, 0.675f + 0.055f * flatten)
                    val p1 = pt(0.595f, 0.755f - 0.025f * flatten)
                    moveTo(p0.x, p0.y)
                    quadraticTo(ctrl.x, ctrl.y, p1.x, p1.y)
                }
                drawPath(frown, color = ink.copy(alpha = frownAlpha), style = thinStroke)
            }
            val smileT = ((forgiveP - 0.28f) / 0.52f).coerceIn(0f, 1f)
            if (smileT > 0.02f) {
                drawSoftPuppySmile(pt = ::pt, ink = ink, thinStroke = thinStroke, progress = smileT)
            }

            // Tears fade out gently as the puppy notices the dog chew
            val tearPresence = (1f - (forgiveP / 0.36f).coerceIn(0f, 1f))
            if (tearPresence > 0.02f) {
                if (!isAnim) {
                    drawTeardrop(
                        center = pt(0.655f, 0.600f),
                        dropW = imgW * 0.048f,
                        ink = ink,
                        strokeW = thinW * 0.8f,
                        alpha = tearPresence
                    )
                } else {
                    val cycles = listOf(
                        Triple(0.375f, 0.0f, 1.0f),
                        Triple(0.655f, 0.35f, 1.0f),
                        Triple(0.385f, 0.65f, 0.9f),
                        Triple(0.645f, 0.85f, 0.9f)
                    )
                    cycles.forEach { (eyeX, phaseOffset, scaleMul) ->
                        val t = ((reactionPhase * 1.9f + phaseOffset) % 1f)
                        val tearY = 0.565f + t * 0.32f
                        val tearAlpha = when {
                            t < 0.15f -> t / 0.15f
                            t > 0.78f -> (1f - t) / 0.22f
                            else -> 1f
                        }.coerceIn(0f, 1f) * tearPresence
                        val tearSize = imgW * 0.052f * scaleMul * (0.75f + 0.35f * sin(t * PI).toFloat())
                        drawTeardrop(
                            center = pt(eyeX, tearY),
                            dropW = tearSize,
                            ink = ink,
                            strokeW = thinW * 0.85f,
                            alpha = tearAlpha
                        )
                    }
                    drawArc(
                        color = ink.copy(alpha = 0.65f * tearPresence),
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(pt(0.365f, 0.525f).x, pt(0.365f, 0.525f).y),
                        size = Size(imgW * 0.08f, imgH * 0.045f),
                        style = Stroke(width = thinW * 0.7f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ink.copy(alpha = 0.65f * tearPresence),
                        startAngle = 15f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(pt(0.585f, 0.525f).x, pt(0.585f, 0.525f).y),
                        size = Size(imgW * 0.08f, imgH * 0.045f),
                        style = Stroke(width = thinW * 0.7f, cap = StrokeCap.Round)
                    )
                }
            }

            if (forgiveP > 0.42f) {
                drawChewForgivenWarmEffects(
                    pt = ::pt,
                    imgW = imgW,
                    ink = ink,
                    thinW = thinW,
                    forgiveP = forgiveP,
                    reactionPhase = reactionPhase
                )
            }
        }

        DailyHealthTier.WARNING -> {
            // 4단계: 화난 얼굴 -> 강아지 껌을 바라보며 찌푸린 눈썹과 화남 마크가 풀리고 부드러운 미소로 전환!
            val lookP = chewLookProgress.coerceIn(0f, 1f)
            val forgiveP = chewForgiveProgress.coerceIn(0f, 1f)
            val gazeX = -0.030f * lookP
            val gazeY = (0.022f * chewGazeYBias) * lookP
            val bark = if (isAnim && forgiveP < 0.25f) computeBarkPulse(reactionPhase) * (1f - forgiveP * 4f).coerceIn(0f, 1f) else 0f

            // Sharp furrowed angry brows un-furrow upward & fade smoothly away!
            val browAlpha = (1f - ((forgiveP - 0.22f) / 0.46f).coerceIn(0f, 1f))
            if (browAlpha > 0.02f) {
                val relax = (forgiveP / 0.65f).coerceIn(0f, 1f)
                drawLine(
                    ink.copy(alpha = browAlpha),
                    pt(0.345f, 0.430f - 0.015f * relax),
                    pt(0.460f, 0.485f - 0.072f * relax),
                    lineW * (1f - 0.25f * relax),
                    StrokeCap.Round
                )
                drawLine(
                    ink.copy(alpha = browAlpha),
                    pt(0.685f, 0.430f - 0.015f * relax),
                    pt(0.570f, 0.485f - 0.072f * relax),
                    lineW * (1f - 0.25f * relax),
                    StrokeCap.Round
                )
            }

            // Intense small eyes soften into warm curious round eyes gazing right at the dog chew!
            val eyeRadius = (imgW * (0.030f + 0.014f * forgiveP)).coerceAtLeast(1.2f)
            drawCircle(color = ink, radius = eyeRadius, center = pt(0.410f + gazeX, 0.535f - 0.014f * forgiveP + gazeY))
            drawCircle(color = ink, radius = eyeRadius, center = pt(0.620f + gazeX, 0.535f - 0.014f * forgiveP + gazeY))

            if (bark > 0.12f) {
                val openH = imgH * (0.07f + 0.12f * bark)
                val openW = imgW * (0.12f + 0.07f * bark)
                val mouthCenter = pt(0.515f, 0.735f)
                drawOval(
                    color = ink,
                    topLeft = Offset(mouthCenter.x - openW / 2f, mouthCenter.y - openH / 2f),
                    size = Size(openW, openH),
                    style = stroke
                )
                val fangTopY = mouthCenter.y - openH * 0.42f
                val fangBotY = mouthCenter.y - openH * 0.08f
                drawLine(ink, Offset(mouthCenter.x - openW * 0.25f, fangTopY), Offset(mouthCenter.x - openW * 0.20f, fangBotY), thinW * 0.85f, StrokeCap.Round)
                drawLine(ink, Offset(mouthCenter.x + openW * 0.25f, fangTopY), Offset(mouthCenter.x + openW * 0.20f, fangBotY), thinW * 0.85f, StrokeCap.Round)

                val waveOrigin = pt(0.75f, 0.65f)
                for (i in 0 until 3) {
                    val r = imgW * (0.075f + i * 0.055f + bark * 0.045f)
                    val waveAlpha = (bark * (1f - i * 0.22f)).coerceIn(0f, 1f)
                    drawArc(
                        color = ink.copy(alpha = waveAlpha),
                        startAngle = -42f,
                        sweepAngle = 84f,
                        useCenter = false,
                        topLeft = Offset(waveOrigin.x - r, waveOrigin.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = thinW * 0.9f, cap = StrokeCap.Round)
                    )
                }
                val leftWaveOrigin = pt(0.28f, 0.65f)
                for (i in 0 until 2) {
                    val r = imgW * (0.07f + i * 0.055f + bark * 0.04f)
                    val waveAlpha = (bark * (0.9f - i * 0.25f)).coerceIn(0f, 1f)
                    drawArc(
                        color = ink.copy(alpha = waveAlpha),
                        startAngle = 138f,
                        sweepAngle = 84f,
                        useCenter = false,
                        topLeft = Offset(leftWaveOrigin.x - r, leftWaveOrigin.y - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = thinW * 0.85f, cap = StrokeCap.Round)
                    )
                }
            } else {
                val grumpyAlpha = (1f - ((forgiveP - 0.12f) / 0.34f).coerceIn(0f, 1f))
                if (grumpyAlpha > 0.02f) {
                    val soften = (forgiveP / 0.45f).coerceIn(0f, 1f)
                    val angryMouth = Path().apply {
                        val p0 = pt(0.420f, 0.755f - 0.030f * soften)
                        val mid = pt(0.515f, 0.690f + 0.032f * soften)
                        val p1 = pt(0.610f, 0.755f - 0.030f * soften)
                        moveTo(p0.x, p0.y)
                        lineTo(mid.x, mid.y)
                        lineTo(p1.x, p1.y)
                    }
                    drawPath(angryMouth, color = ink.copy(alpha = grumpyAlpha), style = thinStroke)
                }
                val smileT = ((forgiveP - 0.28f) / 0.52f).coerceIn(0f, 1f)
                if (smileT > 0.02f) {
                    drawSoftPuppySmile(pt = ::pt, ink = ink, thinStroke = thinStroke, progress = smileT)
                }
            }

            // Comic anger vein mark shrinks & melts away as soon as the dog chew appears!
            val angerAlpha = (1f - (forgiveP / 0.44f).coerceIn(0f, 1f))
            if (angerAlpha > 0.02f) {
                val angerCenter = pt(0.75f, 0.08f)
                val angerR = imgW * 0.052f * (1f + bark * 0.35f) * (0.55f + 0.45f * angerAlpha)
                drawAngerMark(center = angerCenter, r = angerR, ink = ink.copy(alpha = angerAlpha), strokeW = thinW * 0.9f)
            }

            if (forgiveP > 0.42f) {
                drawChewForgivenWarmEffects(
                    pt = ::pt,
                    imgW = imgW,
                    ink = ink,
                    thinW = thinW,
                    forgiveP = forgiveP,
                    reactionPhase = reactionPhase
                )
            }
        }

        DailyHealthTier.CRITICAL -> {
            // 5단계: 아픈 얼굴 -> 강아지 껌을 보고 힘없는 > < 눈이 동그랗게 떠지며 체온계·열기가 사라지고 미소!
            val lookP = chewLookProgress.coerceIn(0f, 1f)
            val forgiveP = chewForgiveProgress.coerceIn(0f, 1f)
            val gazeX = -0.030f * lookP
            val gazeY = (0.022f * chewGazeYBias) * lookP

            val sickEyeAlpha = (1f - (forgiveP / 0.38f).coerceIn(0f, 1f))
            if (sickEyeAlpha > 0.02f) {
                val leftSickEye = Path().apply {
                    val p0 = pt(0.365f, 0.465f)
                    val mid = pt(0.445f, 0.515f)
                    val p1 = pt(0.365f, 0.565f)
                    moveTo(p0.x, p0.y)
                    lineTo(mid.x, mid.y)
                    lineTo(p1.x, p1.y)
                }
                val rightSickEye = Path().apply {
                    val p0 = pt(0.665f, 0.465f)
                    val mid = pt(0.585f, 0.515f)
                    val p1 = pt(0.665f, 0.565f)
                    moveTo(p0.x, p0.y)
                    lineTo(mid.x, mid.y)
                    lineTo(p1.x, p1.y)
                }
                drawPath(leftSickEye, color = ink.copy(alpha = sickEyeAlpha), style = thinStroke)
                drawPath(rightSickEye, color = ink.copy(alpha = sickEyeAlpha), style = thinStroke)
            }

            val openEyeAlpha = ((forgiveP - 0.18f) / 0.34f).coerceIn(0f, 1f)
            if (openEyeAlpha > 0.02f) {
                val eyeR = (imgW * 0.043f * (0.72f + 0.28f * openEyeAlpha)).coerceAtLeast(1.6f)
                drawCircle(color = ink.copy(alpha = openEyeAlpha), radius = eyeR, center = pt(0.405f + gazeX, 0.520f + gazeY))
                drawCircle(color = ink.copy(alpha = openEyeAlpha), radius = eyeR, center = pt(0.625f + gazeX, 0.520f + gazeY))
            }

            // Weak 'o' mouth + thermometer gently slip away as the relieved smile blooms
            val sickMouthAlpha = (1f - (forgiveP / 0.42f).coerceIn(0f, 1f))
            if (sickMouthAlpha > 0.02f) {
                val mouthTopLeft = pt(0.465f, 0.695f)
                drawArc(
                    color = ink.copy(alpha = sickMouthAlpha),
                    startAngle = 145f,
                    sweepAngle = 230f,
                    useCenter = false,
                    topLeft = mouthTopLeft,
                    size = Size(imgW * 0.10f, imgH * 0.085f),
                    style = thinStroke
                )

                val thermoSlip = (forgiveP / 0.42f).coerceIn(0f, 1f) * 0.08f
                val thermoStart = pt(0.525f + thermoSlip, 0.740f + thermoSlip * 0.6f)
                val thermoEnd = pt(0.785f + thermoSlip, 0.915f + thermoSlip * 0.6f)
                val dx = thermoEnd.x - thermoStart.x
                val dy = thermoEnd.y - thermoStart.y
                val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                val halfThick = imgW * 0.025f
                val nx = -dy / len * halfThick
                val ny = dx / len * halfThick

                val thermoBody = Path().apply {
                    moveTo(thermoStart.x + nx, thermoStart.y + ny)
                    lineTo(thermoEnd.x + nx, thermoEnd.y + ny)
                    lineTo(thermoEnd.x - nx, thermoEnd.y - ny)
                    lineTo(thermoStart.x - nx, thermoStart.y - ny)
                    close()
                }
                drawPath(
                    thermoBody,
                    color = ink.copy(alpha = sickMouthAlpha),
                    style = Stroke(width = thinW * 0.85f, join = StrokeJoin.Round)
                )
                drawLine(
                    color = ink.copy(alpha = sickMouthAlpha),
                    start = Offset(thermoStart.x + dx * 0.25f, thermoStart.y + dy * 0.25f),
                    end = thermoEnd,
                    strokeWidth = thinW * 0.65f,
                    cap = StrokeCap.Round
                )
                val feverPulse = if (isAnim) (0.5f + 0.5f * sin(reactionPhase * PI * 8.0).toFloat()) else 0f
                drawCircle(
                    color = ink.copy(alpha = sickMouthAlpha),
                    radius = (imgW * (0.032f + 0.008f * feverPulse)).coerceAtLeast(1.2f),
                    center = thermoEnd
                )
                if (isAnim) {
                    drawCircle(
                        color = ink.copy(alpha = (1f - feverPulse) * 0.65f * sickMouthAlpha),
                        radius = imgW * (0.045f + 0.045f * feverPulse),
                        center = thermoEnd,
                        style = Stroke(width = thinW * 0.75f)
                    )
                }
            }

            val smileT = ((forgiveP - 0.30f) / 0.50f).coerceIn(0f, 1f)
            if (smileT > 0.02f) {
                drawSoftPuppySmile(pt = ::pt, ink = ink, thinStroke = thinStroke, progress = smileT)
            }

            // Fever heat steam waves fade away smoothly as puppy feels comforted
            val feverPresence = (1f - (forgiveP / 0.46f).coerceIn(0f, 1f))
            if (feverPresence > 0.02f) {
                val steamXPositions = listOf(0.41f, 0.515f, 0.62f)
                steamXPositions.forEachIndexed { i, sx ->
                    val rise = if (isAnim) ((reactionPhase * 1.8f + i * 0.33f) % 1f) else 0f
                    val steamAlpha = (if (!isAnim) 0.9f else {
                        when {
                            rise < 0.2f -> rise / 0.2f
                            rise > 0.75f -> (1f - rise) / 0.25f
                            else -> 1f
                        }.coerceIn(0f, 1f)
                    }) * feverPresence
                    val baseY = 0.07f - rise * 0.14f
                    val sway = if (isAnim) sin((reactionPhase * 4f + i) * PI).toFloat() * 0.022f else 0.015f
                    val wave = Path().apply {
                        val p0 = pt(sx, baseY)
                        val c1 = pt(sx - sway, baseY - 0.055f)
                        val mid = pt(sx, baseY - 0.105f)
                        val c2 = pt(sx + sway, baseY - 0.155f)
                        val p1 = pt(sx, baseY - 0.20f)
                        moveTo(p0.x, p0.y)
                        quadraticTo(c1.x, c1.y, mid.x, mid.y)
                        if (isAnim) {
                            quadraticTo(c2.x, c2.y, p1.x, p1.y)
                        }
                    }
                    drawPath(
                        path = wave,
                        color = ink.copy(alpha = steamAlpha),
                        style = Stroke(width = thinW * 0.85f, cap = StrokeCap.Round)
                    )
                }

                if (isAnim) {
                    val sweatT = (reactionPhase * 1.5f) % 1f
                    val sweatAlpha = (1f - sweatT).coerceIn(0f, 1f) * feverPresence
                    drawTeardrop(
                        center = pt(0.715f, 0.32f + sweatT * 0.16f),
                        dropW = imgW * 0.044f,
                        ink = ink,
                        strokeW = thinW * 0.75f,
                        alpha = sweatAlpha
                    )
                }
            }

            if (forgiveP > 0.42f) {
                drawChewForgivenWarmEffects(
                    pt = ::pt,
                    imgW = imgW,
                    ink = ink,
                    thinW = thinW,
                    forgiveP = forgiveP,
                    reactionPhase = reactionPhase
                )
            }
        }

        else -> Unit
    }
}

private fun DrawScope.drawSoftPuppySmile(
    pt: (Float, Float) -> Offset,
    ink: Color,
    thinStroke: Stroke,
    progress: Float
) {
    val t = progress.coerceIn(0f, 1f)
    val curveDepth = 0.068f * t
    val smile = Path().apply {
        val p0 = pt(0.420f, 0.696f + 0.012f * (1f - t))
        val c1 = pt(0.468f, 0.702f + curveDepth)
        val mid = pt(0.515f, 0.686f + 0.014f * (1f - t))
        val c2 = pt(0.562f, 0.702f + curveDepth)
        val p1 = pt(0.610f, 0.696f + 0.012f * (1f - t))
        moveTo(p0.x, p0.y)
        quadraticTo(c1.x, c1.y, mid.x, mid.y)
        quadraticTo(c2.x, c2.y, p1.x, p1.y)
    }
    drawPath(smile, color = ink.copy(alpha = t), style = thinStroke)
}

private fun DrawScope.drawChewForgivenWarmEffects(
    pt: (Float, Float) -> Offset,
    imgW: Float,
    ink: Color,
    thinW: Float,
    forgiveP: Float,
    reactionPhase: Float
) {
    val warmT = ((forgiveP - 0.42f) / 0.58f).coerceIn(0f, 1f)
    if (warmT <= 0.02f) return

    // Soft monochrome cheek blush slashes under both eyes
    val blushAlpha = warmT * 0.58f
    val blushW = thinW * 0.65f
    listOf(0.305f, 0.340f).forEach { bx ->
        drawLine(
            ink.copy(alpha = blushAlpha),
            pt(bx, 0.635f),
            pt(bx - 0.022f, 0.665f),
            blushW,
            StrokeCap.Round
        )
    }
    listOf(0.715f, 0.750f).forEach { bx ->
        drawLine(
            ink.copy(alpha = blushAlpha),
            pt(bx, 0.635f),
            pt(bx - 0.022f, 0.665f),
            blushW,
            StrokeCap.Round
        )
    }

    // Gentle twinkling sparkles & a tiny floating heart blooming once expression softens
    val heartT = ((forgiveP - 0.54f) / 0.46f).coerceIn(0f, 1f)
    if (heartT > 0.02f) {
        val drift = if (reactionPhase > 0.001f) sin(reactionPhase * PI * 2.0).toFloat() * 0.022f else 0f
        val heartPos = pt(0.24f + drift, 0.16f - heartT * 0.10f)
        drawHeartOutline(
            center = heartPos,
            size = imgW * 0.068f * (0.65f + 0.35f * heartT),
            ink = ink.copy(alpha = heartT * 0.88f),
            strokeW = thinW * 0.82f
        )
        val sparklePulse = 0.65f + 0.35f * sin((heartT + reactionPhase * 1.4f) * PI).toFloat().coerceIn(0f, 1f)
        drawFourPointStar(
            center = pt(0.78f, 0.10f - heartT * 0.05f),
            r = imgW * 0.048f * sparklePulse,
            ink = ink.copy(alpha = heartT * 0.85f),
            strokeW = thinW * 0.78f
        )
        drawFourPointStar(
            center = pt(0.16f, 0.34f),
            r = imgW * 0.036f * sparklePulse,
            ink = ink.copy(alpha = heartT * 0.75f),
            strokeW = thinW * 0.72f
        )
    }
}

private fun DrawScope.drawHappyCelebrationEffects(
    pt: (Float, Float) -> Offset,
    imgW: Float,
    ink: Color,
    thinW: Float,
    p: Float,
    extraRich: Boolean
) {
    // Twinkling 4-point sparkles popping around the puppy's head
    val sparkles = if (extraRich) {
        listOf(
            Triple(0.22f, 0.02f, 0.0f),
            Triple(0.515f, -0.10f, 0.25f),
            Triple(0.80f, 0.02f, 0.50f),
            Triple(0.14f, 0.28f, 0.72f),
            Triple(0.88f, 0.28f, 0.18f)
        )
    } else {
        listOf(
            Triple(0.24f, 0.03f, 0.10f),
            Triple(0.78f, 0.03f, 0.45f),
            Triple(0.515f, -0.09f, 0.75f)
        )
    }

    sparkles.forEach { (sx, sy, offset) ->
        val t = (p * 2.2f + offset) % 1f
        val pulse = sin(t * PI).toFloat().coerceIn(0f, 1f)
        val r = imgW * 0.055f * (0.4f + 0.8f * pulse)
        val c = pt(sx, sy - t * 0.05f)
        val sparkleAlpha = pulse * 0.95f
        drawFourPointStar(center = c, r = r, ink = ink.copy(alpha = sparkleAlpha), strokeW = thinW * 0.85f)
    }

    // Floating cute outline heart rising on the top-right
    val heartT = (p * 1.4f) % 1f
    val heartAlpha = sin(heartT * PI).toFloat().coerceIn(0f, 1f)
    val heartCenter = pt(0.82f + sin(heartT * PI * 2.0).toFloat() * 0.03f, 0.16f - heartT * 0.22f)
    drawHeartOutline(
        center = heartCenter,
        size = imgW * 0.075f * (0.8f + 0.25f * heartAlpha),
        ink = ink.copy(alpha = heartAlpha * 0.9f),
        strokeW = thinW * 0.85f
    )
}

private fun DrawScope.drawFourPointStar(center: Offset, r: Float, ink: Color, strokeW: Float) {
    drawLine(ink, Offset(center.x - r, center.y), Offset(center.x + r, center.y), strokeW, StrokeCap.Round)
    drawLine(ink, Offset(center.x, center.y - r), Offset(center.x, center.y + r), strokeW, StrokeCap.Round)
    val d = r * 0.42f
    drawLine(ink, Offset(center.x - d, center.y - d), Offset(center.x + d, center.y + d), strokeW * 0.7f, StrokeCap.Round)
    drawLine(ink, Offset(center.x + d, center.y - d), Offset(center.x - d, center.y + d), strokeW * 0.7f, StrokeCap.Round)
}

private fun DrawScope.drawHeartOutline(center: Offset, size: Float, ink: Color, strokeW: Float) {
    val s = size * 0.5f
    val path = Path().apply {
        moveTo(center.x, center.y + s * 0.85f)
        cubicTo(
            center.x - s * 1.25f, center.y + s * 0.1f,
            center.x - s * 1.15f, center.y - s * 0.95f,
            center.x, center.y - s * 0.25f
        )
        cubicTo(
            center.x + s * 1.15f, center.y - s * 0.95f,
            center.x + s * 1.25f, center.y + s * 0.1f,
            center.x, center.y + s * 0.85f
        )
        close()
    }
    drawPath(path, color = ink, style = Stroke(width = strokeW, join = StrokeJoin.Round))
}

private fun DrawScope.drawTeardrop(center: Offset, dropW: Float, ink: Color, strokeW: Float, alpha: Float) {
    val r = dropW * 0.5f
    val tear = Path().apply {
        moveTo(center.x, center.y - r * 1.55f)
        quadraticTo(center.x + r * 1.25f, center.y + r * 0.55f, center.x, center.y + r * 1.15f)
        quadraticTo(center.x - r * 1.25f, center.y + r * 0.55f, center.x, center.y - r * 1.55f)
        close()
    }
    drawPath(tear, color = ink.copy(alpha = alpha), style = Stroke(width = strokeW, join = StrokeJoin.Round))
}

private fun DrawScope.drawAngerMark(center: Offset, r: Float, ink: Color, strokeW: Float) {
    val gap = r * 0.25f
    // Top-left L
    drawLine(ink, Offset(center.x - r, center.y - gap), Offset(center.x - gap, center.y - gap), strokeW, StrokeCap.Round)
    drawLine(ink, Offset(center.x - gap, center.y - r), Offset(center.x - gap, center.y - gap), strokeW, StrokeCap.Round)
    // Bottom-right L
    drawLine(ink, Offset(center.x + r, center.y + gap), Offset(center.x + gap, center.y + gap), strokeW, StrokeCap.Round)
    drawLine(ink, Offset(center.x + gap, center.y + r), Offset(center.x + gap, center.y + gap), strokeW, StrokeCap.Round)
    // Top-right L
    drawLine(ink, Offset(center.x + r, center.y - gap), Offset(center.x + gap, center.y - gap), strokeW, StrokeCap.Round)
    drawLine(ink, Offset(center.x + gap, center.y - r), Offset(center.x + gap, center.y - gap), strokeW, StrokeCap.Round)
    // Bottom-left L
    drawLine(ink, Offset(center.x - r, center.y + gap), Offset(center.x - gap, center.y + gap), strokeW, StrokeCap.Round)
    drawLine(ink, Offset(center.x - gap, center.y + r), Offset(center.x - gap, center.y + gap), strokeW, StrokeCap.Round)
}

private fun DrawScope.drawFallbackHeadOutline(
    imgLeft: Float,
    imgTop: Float,
    imgW: Float,
    imgH: Float,
    ink: Color
) {
    val stroke = Stroke(width = (imgW * 0.064f).coerceAtLeast(2.0f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun pt(nx: Float, ny: Float) = Offset(imgLeft + nx * imgW, imgTop + ny * imgH)
    val head = Path().apply {
        moveTo(pt(0.28f, 0.25f).x, pt(0.28f, 0.25f).y)
        cubicTo(pt(0.38f, 0.06f).x, pt(0.38f, 0.06f).y, pt(0.64f, 0.06f).x, pt(0.64f, 0.06f).y, pt(0.74f, 0.25f).x, pt(0.74f, 0.25f).y)
        cubicTo(pt(0.84f, 0.50f).x, pt(0.84f, 0.50f).y, pt(0.80f, 0.92f).x, pt(0.80f, 0.92f).y, pt(0.51f, 0.93f).x, pt(0.51f, 0.93f).y)
        cubicTo(pt(0.22f, 0.92f).x, pt(0.22f, 0.92f).y, pt(0.18f, 0.50f).x, pt(0.18f, 0.50f).y, pt(0.28f, 0.25f).x, pt(0.28f, 0.25f).y)
        close()
    }
    drawPath(head, color = ink, style = stroke)
}

private fun DrawScope.drawInProgressStamp(ink: Color) {
    val w = size.width
    val center = Offset(w * 0.5f, w * 0.5f)
    val radius = w * 0.34f
    val strokeW = (w * 0.088f).coerceAtLeast(2.0f)

    drawCircle(
        color = ink.copy(alpha = 0.72f),
        radius = radius,
        center = center,
        style = Stroke(
            width = strokeW,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.13f, w * 0.09f), 0f)
        )
    )
    drawLine(
        color = ink,
        start = center,
        end = Offset(center.x, center.y - radius * 0.48f),
        strokeWidth = strokeW * 0.9f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = ink,
        start = center,
        end = Offset(center.x + radius * 0.38f, center.y + radius * 0.14f),
        strokeWidth = strokeW * 0.9f,
        cap = StrokeCap.Round
    )
}
