package com.example.itv.presentation.components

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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntSize
import com.example.itv.domain.customization.CalendarPaperTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 선택한 [CalendarPaperTheme]에 맞는 일러스트 종이 배경과 장식 모티프를
 * 실제 홈 캘린더 카드와 상점 미리보기 카드에 1:1 동일하게 그려주는 공용 Modifier.
 * 정적 종이 패턴을 크기/테마/다크모드 변경 시 단 1회만 오프스크린 ImageBitmap으로 구워
 * 스와이프·계절 파티클 틱 중 SW Path Mask 재생성 없이 drawImage 1회(~0.15ms)로 렌더링합니다.
 */
fun Modifier.calendarPaperBackdrop(
    theme: CalendarPaperTheme,
    isDark: Boolean,
    isCompactPreview: Boolean = false
): Modifier = this.drawWithCache {
    if (theme == CalendarPaperTheme.CLASSIC_GRID) {
        return@drawWithCache onDrawBehind {}
    }

    val primary = Color(if (isDark) theme.darkPrimaryArgb else theme.lightPrimaryArgb)
    val secondary = Color(if (isDark) theme.darkSecondaryArgb else theme.lightSecondaryArgb)
    val line = Color(if (isDark) theme.darkLineArgb else theme.lightLineArgb)
    val container = Color(if (isDark) theme.darkPrimaryContainerArgb else theme.lightPrimaryContainerArgb)
    val scale = if (isCompactPreview) 0.72f else 1f
    val alphaBoost = if (isCompactPreview) 1.25f else 1f

    val renderPaper: DrawScope.() -> Unit = {
        when (theme) {
            CalendarPaperTheme.CLASSIC_GRID -> Unit

            CalendarPaperTheme.CRAFT_DIARY -> drawCraftDiaryBackdrop(
                primary = primary,
                secondary = secondary,
                line = line,
                isDark = isDark,
                scale = scale,
                alphaBoost = alphaBoost
            )

            CalendarPaperTheme.SAKURA_PAPER -> drawSakuraPaperBackdrop(
                primary = primary,
                container = container,
                isDark = isDark,
                scale = scale,
                alphaBoost = alphaBoost
            )

            CalendarPaperTheme.BOTANICAL_FOREST -> drawBotanicalForestBackdrop(
                primary = primary,
                secondary = secondary,
                container = container,
                isDark = isDark,
                scale = scale,
                alphaBoost = alphaBoost
            )

            CalendarPaperTheme.COZY_LATTE -> drawCozyLatteBackdrop(
                primary = primary,
                secondary = secondary,
                line = line,
                isDark = isDark,
                scale = scale,
                alphaBoost = alphaBoost
            )

            CalendarPaperTheme.MIDNIGHT_STARLIGHT -> drawMidnightStarlightBackdrop(
                primary = primary,
                secondary = secondary,
                container = container,
                isDark = isDark,
                scale = scale,
                alphaBoost = alphaBoost
            )

            CalendarPaperTheme.AURORA_DREAM -> drawAuroraDreamBackdrop(
                primary = primary,
                secondary = secondary,
                container = container,
                isDark = isDark,
                scale = scale,
                alphaBoost = alphaBoost
            )
        }
    }

    val bw = size.width.roundToInt()
    val bh = size.height.roundToInt()
    val bakedPaper: ImageBitmap? = if (bw in 1..2160 && bh in 1..4096) {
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
                block = renderPaper
            )
            img
        }.getOrNull()
    } else {
        null
    }
    val dstSize = IntSize(bw.coerceAtLeast(1), bh.coerceAtLeast(1))

    onDrawBehind {
        if (bakedPaper != null) {
            drawImage(image = bakedPaper, dstSize = dstSize)
        } else {
            renderPaper()
        }
    }
}

private fun DrawScope.drawCraftDiaryBackdrop(
    primary: Color,
    secondary: Color,
    line: Color,
    isDark: Boolean,
    scale: Float,
    alphaBoost: Float
) {
    val w = size.width
    val h = size.height
    val d = density * scale

    // 1. 따뜻한 종이 가장자리 빈티지 워시
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                primary.copy(alpha = (if (isDark) 0.14f else 0.08f) * alphaBoost),
                Color.Transparent,
                secondary.copy(alpha = (if (isDark) 0.16f else 0.10f) * alphaBoost)
            )
        )
    )

    // 2. 아날로그 노트 가로 줄무늬 (연하게)
    val lineStep = 24f * d
    var y = 26f * d
    while (y < h - 10f * d) {
        drawLine(
            color = line.copy(alpha = if (isDark) 0.22f else 0.28f),
            start = Offset(18f * d, y),
            end = Offset(w - 10f * d, y),
            strokeWidth = 0.9f * density
        )
        y += lineStep
    }

    // 3. 좌측 바인더 펀칭 구멍 + 세로 여백선
    drawLine(
        color = primary.copy(alpha = (if (isDark) 0.34f else 0.28f) * alphaBoost),
        start = Offset(16f * d, 10f * d),
        end = Offset(16f * d, h - 10f * d),
        strokeWidth = 1.2f * density
    )
    val holeSpacing = 28f * d
    var hy = 22f * d
    while (hy < h - 14f * d) {
        drawCircle(
            color = secondary.copy(alpha = if (isDark) 0.35f else 0.26f),
            radius = 3.2f * d,
            center = Offset(8.5f * d, hy)
        )
        drawCircle(
            color = primary.copy(alpha = if (isDark) 0.45f else 0.35f),
            radius = 3.2f * d,
            center = Offset(8.5f * d, hy),
            style = Stroke(width = 0.9f * density)
        )
        hy += holeSpacing
    }

    // 4. 우상단 대각선 마스킹 테이프 포인트
    rotate(degrees = 28f, pivot = Offset(w - 22f * d, 14f * d)) {
        drawRoundRect(
            color = primary.copy(alpha = (if (isDark) 0.30f else 0.22f) * alphaBoost),
            topLeft = Offset(w - 44f * d, 7f * d),
            size = Size(46f * d, 13f * d),
            cornerRadius = CornerRadius(2.5f * d, 2.5f * d)
        )
    }

    // 5. 우하단 크라프트 우표 워터마크 원
    val stampCenter = Offset(w - 28f * d, h - 24f * d)
    drawCircle(
        color = primary.copy(alpha = (if (isDark) 0.22f else 0.16f) * alphaBoost),
        radius = 18f * d,
        center = stampCenter,
        style = Stroke(
            width = 1.4f * density,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * density, 3f * density))
        )
    )
    drawCircle(
        color = primary.copy(alpha = (if (isDark) 0.16f else 0.12f) * alphaBoost),
        radius = 12f * d,
        center = stampCenter,
        style = Stroke(width = 1f * density)
    )
}

private fun DrawScope.drawSakuraPaperBackdrop(
    primary: Color,
    container: Color,
    isDark: Boolean,
    scale: Float,
    alphaBoost: Float
) {
    val w = size.width
    val h = size.height
    val d = density * scale

    // 1. 봄빛 수채화 핑크 워시 (우상단 & 좌하단 부드러운 블룸)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                container.copy(alpha = (if (isDark) 0.48f else 0.65f) * alphaBoost),
                Color.Transparent
            ),
            center = Offset(w * 0.88f, h * 0.14f),
            radius = w * 0.55f
        ),
        radius = w * 0.55f,
        center = Offset(w * 0.88f, h * 0.14f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                primary.copy(alpha = (if (isDark) 0.18f else 0.12f) * alphaBoost),
                Color.Transparent
            ),
            center = Offset(w * 0.14f, h * 0.86f),
            radius = w * 0.48f
        ),
        radius = w * 0.48f,
        center = Offset(w * 0.14f, h * 0.86f)
    )

    // 2. 우상단 벚꽃 가지 & 5장 꽃잎 일러스트
    val branchColor = (if (isDark) Color(0xFFB38491) else Color(0xFF8C5A68)).copy(alpha = 0.34f * alphaBoost)
    val branchPath = Path().apply {
        moveTo(w + 4f * d, 18f * d)
        quadraticTo(w - 34f * d, 24f * d, w - 66f * d, 50f * d)
    }
    drawPath(branchPath, branchColor, style = Stroke(width = 2f * d, cap = StrokeCap.Round))
    drawSakuraBlossom(Offset(w - 24f * d, 26f * d), 11f * d, primary, isDark, alphaBoost)
    drawSakuraBlossom(Offset(w - 50f * d, 40f * d), 8.5f * d, primary, isDark, alphaBoost)

    // 3. 좌하단 벚꽃 송이 & 흩날리는 꽃잎들
    drawSakuraBlossom(Offset(26f * d, h - 24f * d), 11.5f * d, primary, isDark, alphaBoost)
    drawSakuraBlossom(Offset(52f * d, h - 14f * d), 7.5f * d, primary, isDark, alphaBoost)

    val petalColor = primary.copy(alpha = (if (isDark) 0.30f else 0.24f) * alphaBoost)
    drawFloatingPetal(Offset(w * 0.22f, h * 0.20f), 6.5f * d, -25f, petalColor)
    drawFloatingPetal(Offset(w * 0.62f, h * 0.26f), 5.5f * d, 35f, petalColor)
    drawFloatingPetal(Offset(w * 0.82f, h * 0.64f), 6.5f * d, -40f, petalColor)
    drawFloatingPetal(Offset(w * 0.42f, h * 0.80f), 5.5f * d, 20f, petalColor)
}

private fun DrawScope.drawSakuraBlossom(
    center: Offset,
    radius: Float,
    primary: Color,
    isDark: Boolean,
    alphaBoost: Float
) {
    val petalFill = primary.copy(alpha = (if (isDark) 0.32f else 0.24f) * alphaBoost)
    val coreFill = (if (isDark) Color(0xFFFFD6E4) else Color(0xFFFFF4D2)).copy(alpha = 0.65f)
    for (i in 0 until 5) {
        val angle = (i * 72f - 90f)
        val rad = angle * (PI / 180.0)
        val px = center.x + (cos(rad) * radius * 0.56f).toFloat()
        val py = center.y + (sin(rad) * radius * 0.56f).toFloat()
        rotate(degrees = angle + 90f, pivot = Offset(px, py)) {
            drawOval(
                color = petalFill,
                topLeft = Offset(px - radius * 0.34f, py - radius * 0.52f),
                size = Size(radius * 0.68f, radius * 0.92f)
            )
        }
    }
    drawCircle(color = coreFill, radius = radius * 0.22f, center = center)
}

private fun DrawScope.drawFloatingPetal(center: Offset, sizePx: Float, angleDeg: Float, color: Color) {
    rotate(degrees = angleDeg, pivot = center) {
        drawOval(
            color = color,
            topLeft = Offset(center.x - sizePx * 0.55f, center.y - sizePx * 0.32f),
            size = Size(sizePx * 1.1f, sizePx * 0.64f)
        )
    }
}

private fun DrawScope.drawBotanicalForestBackdrop(
    primary: Color,
    secondary: Color,
    container: Color,
    isDark: Boolean,
    scale: Float,
    alphaBoost: Float
) {
    val w = size.width
    val h = size.height
    val d = density * scale

    // 1. 숲속 수채화 민트/세이지 배경 글로우
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                container.copy(alpha = (if (isDark) 0.34f else 0.42f) * alphaBoost),
                Color.Transparent,
                primary.copy(alpha = (if (isDark) 0.16f else 0.10f) * alphaBoost)
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )
    )

    // 2. 좌상단 유칼립투스 잎사귀 줄기
    val stemColor = primary.copy(alpha = (if (isDark) 0.36f else 0.28f) * alphaBoost)
    val leafFill = primary.copy(alpha = (if (isDark) 0.28f else 0.20f) * alphaBoost)
    val leafAlt = secondary.copy(alpha = (if (isDark) 0.26f else 0.18f) * alphaBoost)

    val topStem = Path().apply {
        moveTo(-4f * d, 10f * d)
        quadraticTo(28f * d, 26f * d, 56f * d, 58f * d)
    }
    drawPath(topStem, stemColor, style = Stroke(width = 1.6f * d, cap = StrokeCap.Round))
    drawBotanicalLeaf(Offset(18f * d, 14f * d), 13f * d, -18f, leafFill)
    drawBotanicalLeaf(Offset(16f * d, 34f * d), 12f * d, 68f, leafAlt)
    drawBotanicalLeaf(Offset(38f * d, 30f * d), 11f * d, -10f, leafFill)
    drawBotanicalLeaf(Offset(42f * d, 52f * d), 10f * d, 58f, leafAlt)

    // 3. 우하단 보태니컬 잎사귀 클러스터
    val botStem = Path().apply {
        moveTo(w + 4f * d, h - 10f * d)
        quadraticTo(w - 30f * d, h - 26f * d, w - 62f * d, h - 56f * d)
    }
    drawPath(botStem, stemColor, style = Stroke(width = 1.6f * d, cap = StrokeCap.Round))
    drawBotanicalLeaf(Offset(w - 18f * d, h - 18f * d), 14f * d, 155f, leafFill)
    drawBotanicalLeaf(Offset(w - 20f * d, h - 38f * d), 12f * d, -110f, leafAlt)
    drawBotanicalLeaf(Offset(w - 42f * d, h - 32f * d), 11.5f * d, 165f, leafFill)
    drawBotanicalLeaf(Offset(w - 54f * d, h - 50f * d), 9.5f * d, -125f, leafAlt)

    // 4. 은은한 안쪽 보태니컬 보더 라인
    val inset = 6f * d
    drawRoundRect(
        color = primary.copy(alpha = (if (isDark) 0.22f else 0.16f) * alphaBoost),
        topLeft = Offset(inset, inset),
        size = Size(w - inset * 2f, h - inset * 2f),
        cornerRadius = CornerRadius(14f * d, 14f * d),
        style = Stroke(width = 1f * density)
    )
}

private fun DrawScope.drawBotanicalLeaf(center: Offset, length: Float, angleDeg: Float, color: Color) {
    rotate(degrees = angleDeg, pivot = center) {
        val path = Path().apply {
            moveTo(center.x - length * 0.5f, center.y)
            quadraticTo(center.x, center.y - length * 0.42f, center.x + length * 0.5f, center.y)
            quadraticTo(center.x, center.y + length * 0.42f, center.x - length * 0.5f, center.y)
            close()
        }
        drawPath(path, color)
    }
}

private fun DrawScope.drawCozyLatteBackdrop(
    primary: Color,
    secondary: Color,
    line: Color,
    isDark: Boolean,
    scale: Float,
    alphaBoost: Float
) {
    val w = size.width
    val h = size.height
    val d = density * scale

    // 1. 포근한 깅엄 체크 패브릭 패턴 (가로/세로 교차 밴드)
    val bandWidth = 22f * d
    val step = 44f * d
    val stripeColor = primary.copy(alpha = (if (isDark) 0.11f else 0.075f) * alphaBoost)
    val subStripe = secondary.copy(alpha = (if (isDark) 0.09f else 0.055f) * alphaBoost)

    var x = 0f
    while (x < w) {
        drawRect(color = stripeColor, topLeft = Offset(x, 0f), size = Size(bandWidth, h))
        x += step
    }
    var y = 0f
    while (y < h) {
        drawRect(color = subStripe, topLeft = Offset(0f, y), size = Size(w, bandWidth))
        y += step
    }

    // 2. 패브릭 점선 스티치 안쪽 테두리
    val inset = 6.5f * d
    drawRoundRect(
        color = primary.copy(alpha = (if (isDark) 0.34f else 0.28f) * alphaBoost),
        topLeft = Offset(inset, inset),
        size = Size(w - inset * 2f, h - inset * 2f),
        cornerRadius = CornerRadius(14f * d, 14f * d),
        style = Stroke(
            width = 1.2f * density,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f * density, 4f * density))
        )
    )

    // 3. 우하단 따뜻한 라떼 컵 & 김 워터마크
    val cupColor = primary.copy(alpha = (if (isDark) 0.28f else 0.20f) * alphaBoost)
    val cx = w - 28f * d
    val cy = h - 20f * d
    drawRoundRect(
        color = cupColor,
        topLeft = Offset(cx - 11f * d, cy - 8f * d),
        size = Size(20f * d, 14f * d),
        cornerRadius = CornerRadius(4f * d, 4f * d)
    )
    drawCircle(
        color = cupColor,
        radius = 4.5f * d,
        center = Offset(cx + 10.5f * d, cy - 1f * d),
        style = Stroke(width = 2.2f * d)
    )
    // 모락모락 김 2줄
    for (offsetX in listOf(-4f * d, 3f * d)) {
        val steam = Path().apply {
            moveTo(cx + offsetX, cy - 11f * d)
            quadraticTo(cx + offsetX - 3f * d, cy - 16f * d, cx + offsetX + 1f * d, cy - 21f * d)
        }
        drawPath(steam, line.copy(alpha = (if (isDark) 0.45f else 0.55f)), style = Stroke(1.3f * d, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawMidnightStarlightBackdrop(
    primary: Color,
    secondary: Color,
    container: Color,
    isDark: Boolean,
    scale: Float,
    alphaBoost: Float
) {
    val w = size.width
    val h = size.height
    val d = density * scale

    // 1. 고요한 달빛 인디고 그라데이션
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                primary.copy(alpha = (if (isDark) 0.24f else 0.14f) * alphaBoost),
                Color.Transparent,
                container.copy(alpha = (if (isDark) 0.28f else 0.30f) * alphaBoost)
            )
        )
    )

    val starGold = (if (isDark) Color(0xFFFFDF85) else Color(0xFF4C68B2)).copy(alpha = (if (isDark) 0.55f else 0.32f) * alphaBoost)
    val lineGlow = secondary.copy(alpha = (if (isDark) 0.34f else 0.24f) * alphaBoost)

    // 2. 좌상단 초승달 일러스트
    val moonCenter = Offset(24f * d, 22f * d)
    val moonR = 10f * d
    val moonPath = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(moonCenter.x - moonR, moonCenter.y - moonR, moonCenter.x + moonR, moonCenter.y + moonR))
    }
    val cutCenter = Offset(moonCenter.x + moonR * 0.44f, moonCenter.y - moonR * 0.22f)
    val cutPath = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(cutCenter.x - moonR * 0.85f, cutCenter.y - moonR * 0.85f, cutCenter.x + moonR * 0.85f, cutCenter.y + moonR * 0.85f))
    }
    val crescent = Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moonPath, cutPath)
    drawPath(crescent, starGold)

    // 3. 우상단 별자리 점선 & 4각 별들
    val p1 = Offset(w - 58f * d, 18f * d)
    val p2 = Offset(w - 36f * d, 30f * d)
    val p3 = Offset(w - 18f * d, 16f * d)
    drawLine(lineGlow, p1, p2, strokeWidth = 1f * density)
    drawLine(lineGlow, p2, p3, strokeWidth = 1f * density)
    drawPaperFourPointStar(p1, 4.5f * d, starGold)
    drawPaperFourPointStar(p2, 6f * d, starGold)
    drawPaperFourPointStar(p3, 4f * d, starGold)

    // 4. 하단 반짝이는 별빛 & 별똥별 궤적
    drawPaperFourPointStar(Offset(26f * d, h - 20f * d), 5.5f * d, starGold)
    drawPaperFourPointStar(Offset(w - 26f * d, h - 22f * d), 6.2f * d, starGold)
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, starGold),
            start = Offset(w - 64f * d, h - 38f * d),
            end = Offset(w - 26f * d, h - 22f * d)
        ),
        start = Offset(w - 64f * d, h - 38f * d),
        end = Offset(w - 26f * d, h - 22f * d),
        strokeWidth = 1.5f * d,
        cap = StrokeCap.Round
    )
    drawCircle(starGold.copy(alpha = starGold.alpha * 0.7f), 2f * d, Offset(w * 0.52f, 16f * d))
    drawCircle(starGold.copy(alpha = starGold.alpha * 0.7f), 1.8f * d, Offset(w * 0.44f, h - 14f * d))
}

private fun DrawScope.drawAuroraDreamBackdrop(
    primary: Color,
    secondary: Color,
    container: Color,
    isDark: Boolean,
    scale: Float,
    alphaBoost: Float
) {
    val w = size.width
    val h = size.height
    val d = density * scale

    // 1. 오로라 웨이브 리본 1 (라벤더 → 민트 → 로즈)
    val ribbon1 = Path().apply {
        moveTo(-10f, h * 0.24f)
        cubicTo(w * 0.28f, h * 0.04f, w * 0.64f, h * 0.36f, w + 10f, h * 0.14f)
        lineTo(w + 10f, h * 0.36f)
        cubicTo(w * 0.62f, h * 0.56f, w * 0.28f, h * 0.26f, -10f, h * 0.44f)
        close()
    }
    drawPath(
        path = ribbon1,
        brush = Brush.horizontalGradient(
            colors = listOf(
                primary.copy(alpha = (if (isDark) 0.28f else 0.18f) * alphaBoost),
                secondary.copy(alpha = (if (isDark) 0.30f else 0.20f) * alphaBoost),
                Color(0xFFE07BC8).copy(alpha = (if (isDark) 0.26f else 0.16f) * alphaBoost)
            )
        )
    )

    // 2. 오로라 웨이브 리본 2 (하단 부드러운 물결)
    val ribbon2 = Path().apply {
        moveTo(-10f, h * 0.72f)
        cubicTo(w * 0.34f, h * 0.56f, w * 0.70f, h * 0.88f, w + 10f, h * 0.66f)
        lineTo(w + 10f, h + 10f)
        lineTo(-10f, h + 10f)
        close()
    }
    drawPath(
        path = ribbon2,
        brush = Brush.horizontalGradient(
            colors = listOf(
                secondary.copy(alpha = (if (isDark) 0.24f else 0.16f) * alphaBoost),
                container.copy(alpha = (if (isDark) 0.36f else 0.40f) * alphaBoost),
                primary.copy(alpha = (if (isDark) 0.24f else 0.16f) * alphaBoost)
            )
        )
    )

    // 3. Plus 전용 프리미엄 골드-라벤더 이중 코너 프레임 & 별빛 스파클
    val frameColor = (if (isDark) Color(0xFFE5C4FF) else primary).copy(alpha = (if (isDark) 0.42f else 0.30f) * alphaBoost)
    val goldSparkle = (if (isDark) Color(0xFFFFE08A) else Color(0xFFD49A2A)).copy(alpha = (if (isDark) 0.72f else 0.52f) * alphaBoost)
    val inset = 6f * d
    drawRoundRect(
        color = frameColor,
        topLeft = Offset(inset, inset),
        size = Size(w - inset * 2f, h - inset * 2f),
        cornerRadius = CornerRadius(14f * d, 14f * d),
        style = Stroke(width = 1.15f * density)
    )

    drawPaperFourPointStar(Offset(20f * d, 20f * d), 6.5f * d, goldSparkle)
    drawPaperFourPointStar(Offset(w - 22f * d, 22f * d), 7.5f * d, goldSparkle)
    drawPaperFourPointStar(Offset(w * 0.50f, 14f * d), 4.5f * d, frameColor)
    drawPaperFourPointStar(Offset(24f * d, h - 22f * d), 5.5f * d, frameColor)
    drawPaperFourPointStar(Offset(w - 24f * d, h - 20f * d), 6.5f * d, goldSparkle)
    drawCircle(goldSparkle, 2f * d, Offset(w * 0.72f, h * 0.26f))
    drawCircle(frameColor, 2.2f * d, Offset(w * 0.26f, h * 0.74f))
}

private fun DrawScope.drawPaperFourPointStar(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.32f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color)
}
