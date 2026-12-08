package com.example.itv.presentation.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.view.WindowManager
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.example.itv.domain.customization.CalendarPaperTheme
import com.example.itv.domain.widget.WidgetBoundaryZone
import com.example.itv.presentation.coaching.HudPuppyFaceRenderer
import com.example.itv.presentation.components.PuppyMood
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Android 17(API 37) RemoteViews 비트맵 메모리 한도(`6 * W * H`)를 엄격히 준수하면서
 * ITV 홈 화면 위젯용 일러스트 배경 + 대형 강아지 아바타 비트맵을 사전 렌더링·캐싱합니다.
 *
 * - [getSceneBitmap]: 2×2 / 1×1 정사각형 위젯용 풀블리드 일러스트 씬 (`RGB_565`, 260×260 ≈ 135 KB)
 * - [getAvatarBitmap]: 2×1 가로형 위젯용 대형 원형 강아지 아바타 (`ARGB_8888`, 160×160 ≈ 100 KB)
 */
internal object WidgetPuppyAvatarRenderer {

    private const val TARGET_AVATAR_PX = 160
    private const val MIN_AVATAR_PX = 96

    private const val TARGET_SCENE_PX = 260
    private const val MIN_SCENE_PX = 140
    private const val MAX_SCENE_CACHE_ENTRIES = 12

    private val avatarCache = ConcurrentHashMap<String, Bitmap>()
    private val sceneCache = ConcurrentHashMap<String, Bitmap>()

    /**
     * 시스템 `RemoteViews` 비트맵 총 메모리 한도 추정치(`6 * width * height` bytes).
     */
    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching {
                context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
            }.getOrNull()
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return 6L * bounds.width().toLong() * bounds.height().toLong()
            }
        }
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(320).toLong()
        val h = dm.heightPixels.coerceAtLeast(480).toLong()
        return 6L * w * h
    }

    /**
     * 2×1 가로형 위젯용 원형 강아지 아바타(`ARGB_8888`, ~100 KB).
     */
    fun getAvatarBitmap(
        context: Context,
        mood: PuppyMood,
        zone: WidgetBoundaryZone,
        isDark: Boolean
    ): Bitmap {
        val ringColor = resolveRingColorInt(zone = zone, isDark = isDark)
        val key = "${mood.name}:${zone.name}:$isDark"
        avatarCache[key]?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val appCtx = context.applicationContext
        val capBytes = calculateWidgetMemoryCapBytes(appCtx)
        // 반응형 2개 공유 비트맵 중 1개이므로 전체 한도의 1/8 이하로 보수적 제한
        val safePerImageBytes = (capBytes / 8L).coerceAtLeast(MIN_AVATAR_PX.toLong() * MIN_AVATAR_PX * 4L)
        val maxSideFromCap = sqrt((safePerImageBytes / 4L).toDouble()).toInt().coerceAtLeast(MIN_AVATAR_PX)
        val sidePx = min(TARGET_AVATAR_PX, maxSideFromCap)

        val built = renderCircularAvatar(
            context = appCtx,
            mood = mood,
            ringColorInt = ringColor,
            isDark = isDark,
            sizePx = sidePx
        )
        avatarCache[key] = built
        return built
    }

    /**
     * 2×2 / 1×1 정사각형 위젯용 풀블리드 일러스트 카드 씬 (`RGB_565`, ~135 KB).
     *
     * 사용자가 장착한 [CalendarPaperTheme]에 맞는 일러스트 배경(하늘·언덕·구름·벚꽃·별빛·오로라 등) 위에
     * 74점 경계 톤 아우라와 큼지막한 5단계 강아지 캐릭터를 중앙에 배치합니다.
     */
    fun getSceneBitmap(
        context: Context,
        mood: PuppyMood,
        zone: WidgetBoundaryZone,
        paperTheme: CalendarPaperTheme,
        isDark: Boolean
    ): Bitmap {
        val key = "${mood.name}:${zone.name}:${paperTheme.id}:$isDark"
        sceneCache[key]?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val appCtx = context.applicationContext
        val capBytes = calculateWidgetMemoryCapBytes(appCtx)
        // RGB_565 (2 bytes/px) — 전체 한도의 1/8 이하로 보수적 제한
        val safePerImageBytes = (capBytes / 8L).coerceAtLeast(MIN_SCENE_PX.toLong() * MIN_SCENE_PX * 2L)
        val maxSideFromCap = sqrt((safePerImageBytes / 2L).toDouble()).toInt().coerceAtLeast(MIN_SCENE_PX)
        val sidePx = min(TARGET_SCENE_PX, maxSideFromCap)

        val built = renderIllustratedScene(
            context = appCtx,
            mood = mood,
            zone = zone,
            paperTheme = paperTheme,
            isDark = isDark,
            sizePx = sidePx
        )
        if (sceneCache.size >= MAX_SCENE_CACHE_ENTRIES) {
            sceneCache.clear()
        }
        sceneCache[key] = built
        return built
    }

    private fun resolveRingColorInt(zone: WidgetBoundaryZone, isDark: Boolean): Int = when (zone) {
        WidgetBoundaryZone.FRESH_DAY -> if (isDark) 0xFF4ADE80.toInt() else 0xFF22A06B.toInt()
        WidgetBoundaryZone.RELAXED -> if (isDark) 0xFF4ADE80.toInt() else 0xFF16A34A.toInt()
        WidgetBoundaryZone.CAUTION -> if (isDark) 0xFFFBBF24.toInt() else 0xFFD97706.toInt()
        WidgetBoundaryZone.DANGER -> if (isDark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()
    }

    private fun renderCircularAvatar(
        context: Context,
        mood: PuppyMood,
        ringColorInt: Int,
        isDark: Boolean,
        sizePx: Int
    ): Bitmap {
        val out = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val s = sizePx.toFloat()
        val cx = s / 2f
        val cy = s / 2f
        val outerRingW = (s * 0.06f).coerceAtLeast(5f)
        val innerGap = (s * 0.024f).coerceAtLeast(2.5f)
        val clipR = (s / 2f) - outerRingW - innerGap

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDark) 0xFF1F2A22.toInt() else 0xFFFFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, (s / 2f) - outerRingW * 0.45f, haloPaint)

        val faceBitmap = HudPuppyFaceRenderer.getFaceBitmap(context, mood)
        canvas.save()
        val clipPath = Path().apply { addCircle(cx, cy, clipR, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        val dst = RectF(cx - clipR, cy - clipR, cx + clipR, cy + clipR)
        val src = Rect(0, 0, faceBitmap.width, faceBitmap.height)
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(faceBitmap, src, dst, bmpPaint)
        canvas.restore()

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = outerRingW
            color = ringColorInt
        }
        canvas.drawCircle(cx, cy, (s / 2f) - outerRingW / 2f, ringPaint)

        return out
    }

    private fun renderIllustratedScene(
        context: Context,
        mood: PuppyMood,
        zone: WidgetBoundaryZone,
        paperTheme: CalendarPaperTheme,
        isDark: Boolean,
        sizePx: Int
    ): Bitmap {
        val out = createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        val canvas = Canvas(out)
        val s = sizePx.toFloat()
        val primary = (if (isDark) paperTheme.darkPrimaryArgb else paperTheme.lightPrimaryArgb).toInt()
        val cardBase = (if (isDark) paperTheme.darkCardArgb else paperTheme.lightCardArgb).toInt()
        val mintBase = (if (isDark) paperTheme.darkMintArgb else paperTheme.lightMintArgb).toInt()
        val bgBase = (if (isDark) paperTheme.darkBackgroundArgb else paperTheme.lightBackgroundArgb).toInt()
        val ringColor = resolveRingColorInt(zone = zone, isDark = isDark)

        // 1. 테마 기반 소프트 그라데이션 배경
        val topSky = when (paperTheme) {
            CalendarPaperTheme.CLASSIC_GRID ->
                if (isDark) 0xFF162720.toInt() else 0xFFEDF8EE.toInt()
            CalendarPaperTheme.CRAFT_DIARY ->
                if (isDark) 0xFF281E15.toInt() else 0xFFFBF1E1.toInt()
            CalendarPaperTheme.SAKURA_PAPER ->
                if (isDark) 0xFF2B1823.toInt() else 0xFFFFEEF4.toInt()
            CalendarPaperTheme.BOTANICAL_FOREST ->
                if (isDark) 0xFF102825.toInt() else 0xFFE3F5EE.toInt()
            CalendarPaperTheme.COZY_LATTE ->
                if (isDark) 0xFF272119.toInt() else 0xFFFAF2E3.toInt()
            CalendarPaperTheme.MIDNIGHT_STARLIGHT ->
                if (isDark) 0xFF111A32.toInt() else 0xFF22345E.toInt()
            CalendarPaperTheme.AURORA_DREAM ->
                if (isDark) 0xFF1B1333.toInt() else 0xFFEDE4FF.toInt()
        }
        val bottomTint = when (paperTheme) {
            CalendarPaperTheme.MIDNIGHT_STARLIGHT ->
                if (isDark) 0xFF1C294A.toInt() else 0xFF334B80.toInt()
            else -> ColorUtils.blendARGB(cardBase, mintBase, 0.55f)
        }
        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, s, topSky, bottomTint, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, s, s, skyPaint)

        // 2. 테마별 맞춤 일러스트 배경 장식 (하늘·패턴·꽃잎·별빛·언덕)
        drawThemeBackdropIllustration(
            canvas = canvas,
            s = s,
            theme = paperTheme,
            primary = primary,
            bgBase = bgBase,
            isDark = isDark
        )

        // 3. 상태별 분위기 후광 (여유 = 산뜻한 햇살, 주의 = 따뜻한 노을, 위험 = 은은한 경고 글로우)
        val cx = s * 0.50f
        val cy = s * 0.515f
        val auraR = s * 0.48f
        val auraAlpha = when (zone) {
            WidgetBoundaryZone.DANGER -> if (isDark) 78 else 64
            WidgetBoundaryZone.CAUTION -> if (isDark) 68 else 56
            else -> if (isDark) 58 else 46
        }
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                auraR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(ringColor, auraAlpha),
                    ColorUtils.setAlphaComponent(ringColor, 0)
                ),
                floatArrayOf(0.28f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, auraR, auraPaint)

        // 4. 큼지막한 중앙 히어로 강아지 메달 (전체 카드 높이의 ~65% 차지!)
        val heroR = s * 0.325f
        val ringW = (s * 0.030f).coerceAtLeast(5.5f)
        val innerWhiteGap = (s * 0.016f).coerceAtLeast(2.8f)

        // 부드러운 바닥 그림자
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDark) 0x55000000 else 0x26281E14
        }
        canvas.drawOval(
            RectF(cx - heroR * 0.80f, cy + heroR * 0.78f, cx + heroR * 0.80f, cy + heroR * 1.07f),
            shadowPaint
        )

        // 메달 바탕 원 (다크모드/일러스트 배경 위에서 강아지가 또렷하게 돋보이도록)
        val medallionBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDark) 0xFF1F2A22.toInt() else 0xFFFFFFFF.toInt()
        }
        canvas.drawCircle(cx, cy, heroR, medallionBg)

        // 원형 클리핑 후 실제 ITV 5단계 강아지 얼굴 크게 그리기
        val clipR = heroR - ringW - innerWhiteGap
        val faceBitmap = HudPuppyFaceRenderer.getFaceBitmap(context, mood)
        canvas.save()
        val clipPath = Path().apply { addCircle(cx, cy, clipR, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        val dst = RectF(cx - clipR, cy - clipR, cx + clipR, cy + clipR)
        val src = Rect(0, 0, faceBitmap.width, faceBitmap.height)
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(faceBitmap, src, dst, bmpPaint)
        canvas.restore()

        // 74점 경계 3단계 굵은 상태 링
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ringW
            color = ringColor
        }
        canvas.drawCircle(cx, cy, heroR - ringW * 0.5f, ringPaint)

        // 5. 강아지 주변 반짝이 포인트 (상태에 따라 생기 더하기)
        val accentStarColor = when (zone) {
            WidgetBoundaryZone.DANGER -> ColorUtils.setAlphaComponent(ringColor, 185)
            WidgetBoundaryZone.CAUTION -> ColorUtils.setAlphaComponent(ringColor, 200)
            else -> if (isDark) 0xCCFFE58F.toInt() else ColorUtils.setAlphaComponent(ringColor, 175)
        }
        drawFourPointStar(canvas, cx - heroR * 1.13f, cy - heroR * 0.42f, s * 0.026f, accentStarColor)
        drawFourPointStar(canvas, cx + heroR * 1.12f, cy - heroR * 0.30f, s * 0.022f, accentStarColor)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorUtils.setAlphaComponent(accentStarColor, 150)
        }
        canvas.drawCircle(cx - heroR * 1.08f, cy + heroR * 0.38f, s * 0.013f, dotPaint)
        canvas.drawCircle(cx + heroR * 1.07f, cy + heroR * 0.45f, s * 0.015f, dotPaint)

        return out
    }

    private fun drawThemeBackdropIllustration(
        canvas: Canvas,
        s: Float,
        theme: CalendarPaperTheme,
        primary: Int,
        bgBase: Int,
        isDark: Boolean
    ) {
        when (theme) {
            CalendarPaperTheme.CLASSIC_GRID -> {
                // 은은한 모눈 노트 격자
                val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(primary, if (isDark) 26 else 22)
                    strokeWidth = (s * 0.004f).coerceAtLeast(1f)
                }
                val step = s / 10f
                var p = step
                while (p < s) {
                    canvas.drawLine(p, 0f, p, s, gridPaint)
                    canvas.drawLine(0f, p, s, p, gridPaint)
                    p += step
                }
                // 포근한 구름
                val cloudColor = if (isDark) 0x1FFFFFFF else 0xCCFFFFFF.toInt()
                drawFluffyCloud(canvas, s * 0.18f, s * 0.25f, s * 0.09f, cloudColor)
                drawFluffyCloud(canvas, s * 0.84f, s * 0.22f, s * 0.075f, cloudColor)
                // 하단 연두빛 언덕 2겹
                drawRollingHills(
                    canvas = canvas,
                    s = s,
                    backHillColor = if (isDark) 0xFF1D3828.toInt() else 0xFFCDEED6.toInt(),
                    frontHillColor = if (isDark) 0xFF234731.toInt() else 0xFFB4E4C3.toInt()
                )
            }

            CalendarPaperTheme.CRAFT_DIARY -> {
                // 노트 가로 줄무늬
                val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(primary, if (isDark) 34 else 28)
                    strokeWidth = (s * 0.0045f).coerceAtLeast(1f)
                }
                val step = s / 9f
                var y = step
                while (y < s) {
                    canvas.drawLine(s * 0.06f, y, s * 0.94f, y, rulePaint)
                    y += step
                }
                // 상단 중앙 반투명 마스킹 테이프
                val tapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDark) 0x55C4915C else 0x77E6B97A
                }
                canvas.drawRoundRect(
                    RectF(s * 0.34f, 0f, s * 0.66f, s * 0.085f),
                    s * 0.02f,
                    s * 0.02f,
                    tapePaint
                )
                drawRollingHills(
                    canvas = canvas,
                    s = s,
                    backHillColor = if (isDark) 0xFF3A2B1D.toInt() else 0xFFF0DEC2.toInt(),
                    frontHillColor = if (isDark) 0xFF473523.toInt() else 0xFFE6CCA5.toInt()
                )
            }

            CalendarPaperTheme.SAKURA_PAPER -> {
                drawRollingHills(
                    canvas = canvas,
                    s = s,
                    backHillColor = if (isDark) 0xFF3E202E.toInt() else 0xFFFCDCE7.toInt(),
                    frontHillColor = if (isDark) 0xFF4D273A.toInt() else 0xFFF9C8DA.toInt()
                )
                // 흩날리는 벚꽃 꽃잎
                val petalMain = if (isDark) 0x88F59AB8.toInt() else 0xBBF48FB1.toInt()
                val petalLight = if (isDark) 0x66FFD2E2.toInt() else 0xCCFFB8D0.toInt()
                drawPetal(canvas, s * 0.14f, s * 0.28f, s * 0.042f, -25f, petalMain)
                drawPetal(canvas, s * 0.86f, s * 0.25f, s * 0.046f, 32f, petalMain)
                drawPetal(canvas, s * 0.12f, s * 0.72f, s * 0.036f, 40f, petalLight)
                drawPetal(canvas, s * 0.89f, s * 0.69f, s * 0.040f, -38f, petalLight)
                drawPetal(canvas, s * 0.25f, s * 0.19f, s * 0.028f, 15f, petalLight)
                drawPetal(canvas, s * 0.76f, s * 0.78f, s * 0.030f, -15f, petalMain)
            }

            CalendarPaperTheme.BOTANICAL_FOREST -> {
                drawRollingHills(
                    canvas = canvas,
                    s = s,
                    backHillColor = if (isDark) 0xFF173A35.toInt() else 0xFFC5EAE0.toInt(),
                    frontHillColor = if (isDark) 0xFF1E4A43.toInt() else 0xFFAADED0.toInt()
                )
                val leafDark = if (isDark) 0x6663D4C3.toInt() else 0x55207A6B.toInt()
                val leafLight = if (isDark) 0x448CE6D8.toInt() else 0x444AA393.toInt()
                // 좌우 코너 유칼립투스 잎사귀
                drawPetal(canvas, s * 0.10f, s * 0.30f, s * 0.060f, -32f, leafDark)
                drawPetal(canvas, s * 0.17f, s * 0.21f, s * 0.046f, -55f, leafLight)
                drawPetal(canvas, s * 0.90f, s * 0.29f, s * 0.058f, 35f, leafDark)
                drawPetal(canvas, s * 0.83f, s * 0.20f, s * 0.045f, 55f, leafLight)
            }

            CalendarPaperTheme.COZY_LATTE -> {
                // 포근한 깅엄 체크 패턴
                val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(primary, if (isDark) 24 else 18)
                }
                val band = s / 8f
                var i = 0
                while (i * band < s) {
                    if (i % 2 == 0) {
                        canvas.drawRect(i * band, 0f, (i + 1) * band, s, stripePaint)
                        canvas.drawRect(0f, i * band, s, (i + 1) * band, stripePaint)
                    }
                    i++
                }
                drawRollingHills(
                    canvas = canvas,
                    s = s,
                    backHillColor = if (isDark) 0xFF3B3022.toInt() else 0xFFF3E4CA.toInt(),
                    frontHillColor = if (isDark) 0xFF493A28.toInt() else 0xFFEAD3B0.toInt()
                )
            }

            CalendarPaperTheme.MIDNIGHT_STARLIGHT -> {
                // 밤하늘 은하수 빛결
                val nebulaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x307AA2FF
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.14f
                    strokeCap = Paint.Cap.ROUND
                }
                val path = Path().apply {
                    moveTo(-s * 0.05f, s * 0.72f)
                    quadTo(s * 0.48f, s * 0.36f, s * 1.05f, s * 0.20f)
                }
                canvas.drawPath(path, nebulaPaint)

                // 황금 초승달 (좌상단)
                val moonX = s * 0.16f
                val moonY = s * 0.28f
                val moonR = s * 0.055f
                val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF7D57A.toInt() }
                canvas.drawCircle(moonX, moonY, moonR, moonPaint)
                val moonCut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDark) 0xFF141E3A.toInt() else 0xFF263A68.toInt()
                }
                canvas.drawCircle(moonX + moonR * 0.44f, moonY - moonR * 0.18f, moonR * 0.86f, moonCut)

                // 반짝이는 별들
                val starGold = 0xE6FFE58F.toInt()
                drawFourPointStar(canvas, s * 0.85f, s * 0.26f, s * 0.032f, starGold)
                drawFourPointStar(canvas, s * 0.79f, s * 0.35f, s * 0.020f, starGold)
                drawFourPointStar(canvas, s * 0.14f, s * 0.67f, s * 0.024f, starGold)
                drawFourPointStar(canvas, s * 0.87f, s * 0.68f, s * 0.026f, starGold)

                drawRollingHills(
                    canvas = canvas,
                    s = s,
                    backHillColor = if (isDark) 0xFF192442.toInt() else 0xFF2B3F70.toInt(),
                    frontHillColor = if (isDark) 0xFF131C36.toInt() else 0xFF1F3059.toInt()
                )
            }

            CalendarPaperTheme.AURORA_DREAM -> {
                // 몽환적인 오로라 빛결 리본
                val ribbon1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.12f
                    strokeCap = Paint.Cap.ROUND
                    color = if (isDark) 0x4466E6D4 else 0x4475D8C8
                }
                val ribbon2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = s * 0.11f
                    strokeCap = Paint.Cap.ROUND
                    color = if (isDark) 0x48B98CFF else 0x44A578F0
                }
                val p1 = Path().apply {
                    moveTo(-s * 0.05f, s * 0.34f)
                    quadTo(s * 0.45f, s * 0.12f, s * 1.05f, s * 0.30f)
                }
                val p2 = Path().apply {
                    moveTo(-s * 0.05f, s * 0.48f)
                    quadTo(s * 0.55f, s * 0.24f, s * 1.05f, s * 0.42f)
                }
                canvas.drawPath(p1, ribbon1)
                canvas.drawPath(p2, ribbon2)

                val sparkle = if (isDark) 0xDDFFE58F.toInt() else 0xCC9B6BF2.toInt()
                drawFourPointStar(canvas, s * 0.15f, s * 0.26f, s * 0.030f, sparkle)
                drawFourPointStar(canvas, s * 0.85f, s * 0.24f, s * 0.028f, sparkle)
                drawFourPointStar(canvas, s * 0.88f, s * 0.66f, s * 0.024f, sparkle)

                drawRollingHills(
                    canvas = canvas,
                    s = s,
                    backHillColor = if (isDark) 0xFF281D4A.toInt() else 0xFFE2D4FA.toInt(),
                    frontHillColor = if (isDark) 0xFF33255E.toInt() else 0xFFD4C1F5.toInt()
                )
            }
        }

        // 미세한 외곽 깊이감 비네트
        val edgeTint = ColorUtils.setAlphaComponent(bgBase, if (isDark) 36 else 22)
        val borderSoft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = s * 0.04f
            color = edgeTint
        }
        canvas.drawRect(0f, 0f, s, s, borderSoft)
    }

    private fun drawRollingHills(
        canvas: Canvas,
        s: Float,
        backHillColor: Int,
        frontHillColor: Int
    ) {
        val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = backHillColor
        }
        val backPath = Path().apply {
            moveTo(0f, s * 0.78f)
            quadTo(s * 0.28f, s * 0.64f, s * 0.62f, s * 0.75f)
            quadTo(s * 0.84f, s * 0.81f, s, s * 0.71f)
            lineTo(s, s)
            lineTo(0f, s)
            close()
        }
        canvas.drawPath(backPath, backPaint)

        val frontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = frontHillColor
        }
        val frontPath = Path().apply {
            moveTo(0f, s * 0.84f)
            quadTo(s * 0.35f, s * 0.76f, s * 0.70f, s * 0.83f)
            quadTo(s * 0.88f, s * 0.87f, s, s * 0.80f)
            lineTo(s, s)
            lineTo(0f, s)
            close()
        }
        canvas.drawPath(frontPath, frontPaint)
    }

    private fun drawFluffyCloud(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        canvas.drawCircle(cx - r * 0.85f, cy + r * 0.12f, r * 0.72f, paint)
        canvas.drawCircle(cx, cy - r * 0.14f, r * 0.92f, paint)
        canvas.drawCircle(cx + r * 0.85f, cy + r * 0.14f, r * 0.68f, paint)
    }

    private fun drawPetal(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        rotationDeg: Float,
        color: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotationDeg)
        canvas.drawOval(RectF(-r, -r * 0.56f, r, r * 0.56f), paint)
        canvas.restore()
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        val path = Path()
        val inner = r * 0.30f
        for (i in 0 until 8) {
            val rad = Math.toRadians((i * 45.0) - 90.0)
            val dist = if (i % 2 == 0) r else inner
            val x = cx + (cos(rad) * dist).toFloat()
            val y = cy + (sin(rad) * dist).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }
}
