package com.example.itv.presentation.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.itv.MainActivity
import com.example.itv.R
import com.example.itv.domain.customization.CalendarPaperTheme
import com.example.itv.domain.reward.StreakFlameStage
import com.example.itv.domain.widget.HomeWidgetStatusSnapshot
import com.example.itv.domain.widget.WidgetBoundaryZone
import com.example.itv.presentation.components.PuppyMood

/**
 * ITV 홈 화면 강아지 상태 & 스트릭 위젯 (Jetpack Glance, 반응형 1×1 · 2×1 · 2×2).
 *
 * - 일러스트 배경: 장착한 [CalendarPaperTheme]에 맞춘 하늘·언덕·구름·벚꽃·별빛·오로라 일러스트 + 대형 강아지
 * - 표정: ITV 캘린더 5단계(`해맑 / 웃음 / 슬픔 / 화남 / 아픔`) 그대로 표시
 * - 경고 톤: 74점(웃음/슬픔 경계선) 기준 3단계(`여유 / 주의 / 위험`)로 링·배지 색상 강조
 * - 크기 조절: 기본 2×2는 물론 홈 화면에서 2×1 가로형이나 1×1 초소형으로도 자유롭게 축소 가능
 * - 메모리 안전: Android 17 `RemoteViews` 비트맵 한도 준수를 위해 `provideContent` 바깥에서
 *   공유 씬 비트맵(`RGB_565` ~135 KB)과 원형 아바타(`ARGB_8888` ~100 KB)만 1회 캐시해 모든 크기에서 재사용합니다.
 */
class ItvStatusWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            SIZE_COMPACT_1X1,
            SIZE_WIDE_2X1,
            SIZE_SQUARE_2X2
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        // SizeMode.Responsive는 provideContent를 크기별로 여러 번 호출하므로
        // 공유 비트맵은 반드시 provideContent 바깥에 캐시해 RemoteViews가 자동 중복 제거하도록 유지합니다.
        var cachedRevision = Int.MIN_VALUE
        var cachedKey = ""
        var cachedScene: Bitmap = WidgetPuppyAvatarRenderer.getSceneBitmap(
            context = context,
            mood = PuppyMood.SMILE,
            zone = WidgetBoundaryZone.FRESH_DAY,
            paperTheme = CalendarPaperTheme.DEFAULT,
            isDark = isDark
        )
        var cachedAvatar: Bitmap = WidgetPuppyAvatarRenderer.getAvatarBitmap(
            context = context,
            mood = PuppyMood.SMILE,
            zone = WidgetBoundaryZone.FRESH_DAY,
            isDark = isDark
        )

        provideContent {
            val prefs = currentState<Preferences>()
            val revision = prefs[KEY_REVISION] ?: 0
            val snapshot = readSnapshotFromPreferences(prefs)
            val paperTheme = CalendarPaperTheme.fromId(snapshot.paperThemeId)
            val renderKey = "${snapshot.mood.name}:${snapshot.boundaryZone.name}:${paperTheme.id}:$isDark"

            if (revision != cachedRevision || renderKey != cachedKey) {
                cachedRevision = revision
                cachedKey = renderKey
                cachedScene = WidgetPuppyAvatarRenderer.getSceneBitmap(
                    context = context,
                    mood = snapshot.mood,
                    zone = snapshot.boundaryZone,
                    paperTheme = paperTheme,
                    isDark = isDark
                )
                cachedAvatar = WidgetPuppyAvatarRenderer.getAvatarBitmap(
                    context = context,
                    mood = snapshot.mood,
                    zone = snapshot.boundaryZone,
                    isDark = isDark
                )
            }

            ItvStatusWidgetContent(
                snapshot = snapshot,
                sceneBitmap = cachedScene,
                avatarBitmap = cachedAvatar
            )
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable
    ) {
        // Zero-bitmap text-only fallback so Android 17 memory limits never leave a broken widget
        val fallback = RemoteViews(context.packageName, R.layout.itv_widget_error_fallback)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }

    private fun readSnapshotFromPreferences(prefs: Preferences): HomeWidgetStatusSnapshot {
        val dateIso = prefs[KEY_DATE_ISO] ?: return HomeWidgetStatusSnapshot.empty()
        val streakDays = prefs[KEY_STREAK_DAYS] ?: 0
        val flameStage = StreakFlameStage.entries.firstOrNull { it.name == prefs[KEY_FLAME_STAGE] }
            ?: StreakFlameStage.NONE
        val mood = PuppyMood.entries.firstOrNull { it.name == prefs[KEY_MOOD] }
            ?: PuppyMood.SMILE
        val tierLabel = prefs[KEY_TIER_LABEL] ?: "시작"
        val zone = WidgetBoundaryZone.fromNameOrDefault(prefs[KEY_BOUNDARY_ZONE])
        val score = prefs[KEY_PREDICTED_SCORE] ?: -1
        val margin = prefs[KEY_MARGIN] ?: 0
        val pendingStamp = prefs[KEY_PENDING_STAMP] ?: false
        val paperThemeId = prefs[KEY_PAPER_THEME_ID] ?: CalendarPaperTheme.DEFAULT.id

        return HomeWidgetStatusSnapshot(
            dateIso = dateIso,
            streakDays = streakDays,
            flameStage = flameStage,
            mood = mood,
            tierShortLabel = tierLabel,
            boundaryZone = zone,
            predictedScore = score,
            marginFromBoundary = margin,
            hasPendingYesterdayStamp = pendingStamp,
            paperThemeId = paperThemeId
        )
    }

    companion object {
        private val SIZE_COMPACT_1X1 = DpSize(64.dp, 64.dp)
        private val SIZE_WIDE_2X1 = DpSize(140.dp, 64.dp)
        private val SIZE_SQUARE_2X2 = DpSize(130.dp, 130.dp)

        val KEY_REVISION = intPreferencesKey("widget_revision")
        val KEY_DATE_ISO = stringPreferencesKey("widget_date_iso")
        val KEY_STREAK_DAYS = intPreferencesKey("widget_streak_days")
        val KEY_FLAME_STAGE = stringPreferencesKey("widget_flame_stage")
        val KEY_MOOD = stringPreferencesKey("widget_mood")
        val KEY_TIER_LABEL = stringPreferencesKey("widget_tier_label")
        val KEY_BOUNDARY_ZONE = stringPreferencesKey("widget_boundary_zone")
        val KEY_PREDICTED_SCORE = intPreferencesKey("widget_predicted_score")
        val KEY_MARGIN = intPreferencesKey("widget_margin")
        val KEY_PENDING_STAMP = booleanPreferencesKey("widget_pending_stamp")
        val KEY_PAPER_THEME_ID = stringPreferencesKey("widget_paper_theme_id")
    }
}

private data class DayNightColor(val day: Color, val night: Color) {
    fun asProvider() = ColorProvider(day = day, night = night)
}

private data class WidgetVisualPalette(
    val outerBorder: DayNightColor,
    val cardSurface: DayNightColor,
    val streakPillBg: DayNightColor,
    val streakPillText: DayNightColor,
    val tierPillBg: DayNightColor,
    val tierLabelText: DayNightColor,
    val bottomPillBg: DayNightColor,
    val bottomPillText: DayNightColor
)

private fun resolveWidgetPalette(snapshot: HomeWidgetStatusSnapshot): WidgetVisualPalette {
    val paperTheme = CalendarPaperTheme.fromId(snapshot.paperThemeId)
    val cardSurface = DayNightColor(
        day = Color(paperTheme.lightCardArgb),
        night = Color(paperTheme.darkCardArgb)
    )

    val streakBg = when {
        snapshot.streakDays <= 0 -> DayNightColor(Color(0xEEFFFFFF), Color(0xE6222B25))
        snapshot.flameStage == StreakFlameStage.CROWN -> DayNightColor(Color(0xF5FFF4D6), Color(0xEB3E3012))
        snapshot.flameStage == StreakFlameStage.BLUE -> DayNightColor(Color(0xF5E0F2FE), Color(0xEB192B45))
        else -> DayNightColor(Color(0xF5FFEDE0), Color(0xEB3C2518))
    }
    val streakText = when {
        snapshot.streakDays <= 0 -> DayNightColor(Color(0xFF4C5950), Color(0xFFD0DDD4))
        snapshot.flameStage == StreakFlameStage.CROWN -> DayNightColor(Color(0xFFB45309), Color(0xFFFACC15))
        snapshot.flameStage == StreakFlameStage.BLUE -> DayNightColor(Color(0xFF0369A1), Color(0xFF7DD3FC))
        else -> DayNightColor(Color(0xFFC2410C), Color(0xFFFB923C))
    }

    val border: DayNightColor
    val badgeBg: DayNightColor
    val badgeText: DayNightColor
    val tierBg: DayNightColor
    val tierText: DayNightColor
    when (snapshot.boundaryZone) {
        WidgetBoundaryZone.FRESH_DAY -> {
            border = DayNightColor(Color(0xFF22A06B), Color(0xFF4ADE80))
            badgeBg = DayNightColor(Color(0xF5E6F8ED), Color(0xEB1B3326))
            badgeText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
            tierBg = DayNightColor(Color(0xEEFFFFFF), Color(0xE61B2E24))
            tierText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
        }
        WidgetBoundaryZone.RELAXED -> {
            border = DayNightColor(Color(0xFF16A34A), Color(0xFF4ADE80))
            badgeBg = DayNightColor(Color(0xF5E6F8ED), Color(0xEB1B3326))
            badgeText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
            tierBg = DayNightColor(Color(0xEEFFFFFF), Color(0xE61B2E24))
            tierText = DayNightColor(Color(0xFF15803D), Color(0xFF86EFAC))
        }
        WidgetBoundaryZone.CAUTION -> {
            border = DayNightColor(Color(0xFFD97706), Color(0xFFFBBF24))
            badgeBg = DayNightColor(Color(0xF5FFF3D6), Color(0xEB3D2E12))
            badgeText = DayNightColor(Color(0xFFB45309), Color(0xFFFDE68A))
            tierBg = DayNightColor(Color(0xEEFFFDF7), Color(0xE6362912))
            tierText = DayNightColor(Color(0xFFB45309), Color(0xFFFCD34D))
        }
        WidgetBoundaryZone.DANGER -> {
            border = DayNightColor(Color(0xFFDC2626), Color(0xFFF87171))
            badgeBg = DayNightColor(Color(0xF5FEE2E2), Color(0xEB3E1D21))
            badgeText = DayNightColor(Color(0xFFB91C1C), Color(0xFFFCA5A5))
            tierBg = DayNightColor(Color(0xEEFFF9F9), Color(0xE63A1B1F))
            tierText = DayNightColor(Color(0xFFB91C1C), Color(0xFFFCA5A5))
        }
    }

    val finalBottomBg = if (snapshot.hasPendingYesterdayStamp) {
        DayNightColor(Color(0xF5DFF7E8), Color(0xEB1E3A2A))
    } else {
        badgeBg
    }
    val finalBottomText = if (snapshot.hasPendingYesterdayStamp) {
        DayNightColor(Color(0xFF15803D), Color(0xFF4ADE80))
    } else {
        badgeText
    }

    return WidgetVisualPalette(
        outerBorder = border,
        cardSurface = cardSurface,
        streakPillBg = streakBg,
        streakPillText = streakText,
        tierPillBg = tierBg,
        tierLabelText = tierText,
        bottomPillBg = finalBottomBg,
        bottomPillText = finalBottomText
    )
}

@Composable
private fun ItvStatusWidgetContent(
    snapshot: HomeWidgetStatusSnapshot,
    sceneBitmap: Bitmap,
    avatarBitmap: Bitmap
) {
    val palette = resolveWidgetPalette(snapshot = snapshot)
    val size = LocalSize.current
    val isCompactSquare = size.width < 115.dp && size.height < 115.dp
    val isWideBar = size.width >= 115.dp && size.height < 115.dp

    when {
        isCompactSquare -> CompactSquareWidgetLayout(
            snapshot = snapshot,
            palette = palette,
            sceneBitmap = sceneBitmap
        )
        isWideBar -> WideBarWidgetLayout(
            snapshot = snapshot,
            palette = palette,
            avatarBitmap = avatarBitmap
        )
        else -> IllustratedSquareWidgetLayout(
            snapshot = snapshot,
            palette = palette,
            sceneBitmap = sceneBitmap
        )
    }
}

/**
 * 기본 2×2 풀블리드 일러스트 + 대형 중앙 강아지 레이아웃.
 */
@Composable
private fun IllustratedSquareWidgetLayout(
    snapshot: HomeWidgetStatusSnapshot,
    palette: WidgetVisualPalette,
    sceneBitmap: Bitmap
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(22.dp)
            .background(palette.outerBorder.asProvider())
            .padding(2.dp)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(palette.cardSurface.asProvider()),
            contentAlignment = Alignment.Center
        ) {
            // 1. 풀블리드 테마 일러스트 배경 + 중앙 대형 강아지 씬
            Image(
                provider = ImageProvider(sceneBitmap),
                contentDescription = "오늘의 강아지 표정: ${snapshot.tierShortLabel}",
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
            )

            // 2. 상단·하단 플로팅 뱃지 오버레이 (중앙 대형 강아지를 가리지 않고 상하 여백에 배치)
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(999.dp)
                            .background(palette.streakPillBg.asProvider())
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = snapshot.streakPillText,
                            style = TextStyle(
                                color = palette.streakPillText.asProvider(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = GlanceModifier.defaultWeight())

                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(999.dp)
                            .background(palette.tierPillBg.asProvider())
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = snapshot.tierShortLabel,
                            style = TextStyle(
                                color = palette.tierLabelText.asProvider(),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(palette.bottomPillBg.asProvider())
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = snapshot.bottomBadgeText,
                        style = TextStyle(
                            color = palette.bottomPillText.asProvider(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 2×1 가로 축소형 위젯 레이아웃: 좌측 대형 강아지 + 우측 스트릭·표정·경계 상태.
 */
@Composable
private fun WideBarWidgetLayout(
    snapshot: HomeWidgetStatusSnapshot,
    palette: WidgetVisualPalette,
    avatarBitmap: Bitmap
) {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(palette.outerBorder.asProvider())
            .padding(2.dp)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(18.dp)
                .background(palette.cardSurface.asProvider())
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                provider = ImageProvider(avatarBitmap),
                contentDescription = "오늘의 강아지 표정: ${snapshot.tierShortLabel}",
                contentScale = ContentScale.Fit,
                modifier = GlanceModifier.size(54.dp)
            )

            Spacer(modifier = GlanceModifier.width(8.dp))

            Column(
                modifier = GlanceModifier.defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(999.dp)
                            .background(palette.streakPillBg.asProvider())
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = snapshot.streakPillText,
                            style = TextStyle(
                                color = palette.streakPillText.asProvider(),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = GlanceModifier.width(5.dp))

                    Text(
                        text = snapshot.tierShortLabel,
                        style = TextStyle(
                            color = palette.tierLabelText.asProvider(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }

                Spacer(modifier = GlanceModifier.height(4.dp))

                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(palette.bottomPillBg.asProvider())
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = snapshot.bottomBadgeText,
                        style = TextStyle(
                            color = palette.bottomPillText.asProvider(),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 1×1 초소형 아이콘 크기 위젯 레이아웃: 풀블리드 강아지 일러스트 + 하단 미니 스트릭 뱃지.
 */
@Composable
private fun CompactSquareWidgetLayout(
    snapshot: HomeWidgetStatusSnapshot,
    palette: WidgetVisualPalette,
    sceneBitmap: Bitmap
) {
    val compactPillText = if (snapshot.hasPendingYesterdayStamp) {
        "🐾 도장"
    } else {
        snapshot.streakPillText
    }
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(18.dp)
            .background(palette.outerBorder.asProvider())
            .padding(2.dp)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(16.dp)
                .background(palette.cardSurface.asProvider()),
            contentAlignment = Alignment.BottomCenter
        ) {
            Image(
                provider = ImageProvider(sceneBitmap),
                contentDescription = "오늘의 강아지 표정: ${snapshot.tierShortLabel}",
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(16.dp)
            )

            Box(
                modifier = GlanceModifier
                    .padding(bottom = 4.dp)
                    .cornerRadius(999.dp)
                    .background(palette.streakPillBg.asProvider())
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = compactPillText,
                    style = TextStyle(
                        color = palette.streakPillText.asProvider(),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
