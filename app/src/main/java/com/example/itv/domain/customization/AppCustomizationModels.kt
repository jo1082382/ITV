package com.example.itv.domain.customization

import com.example.itv.infrastructure.theme.SeasonThemeMode
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * 앱 꾸미기 아이템의 해금/접근 정책.
 * - [FREE]: 모든 사용자 기본 제공
 * - [POINTS]: 포인트로 영구 해금 (구독자도 포인트로 수집 — A형 구분형 정책)
 * - [POINTS_OR_PLUS]: 포인트로 영구 해금 가능하며, ITV Plus 구독 중에는 즉시 이용 가능 (예: 4계절 배경)
 * - [PLUS_ONLY]: ITV Plus 구독 전용 프리미엄 아이템
 */
enum class CustomizationAccessPolicy {
    FREE,
    POINTS,
    POINTS_OR_PLUS,
    PLUS_ONLY
}

/**
 * 코칭 오버레이 말풍선 내부 장식 패턴.
 */
enum class BubbleDecorPattern {
    NONE,
    POSTIT_TAPE,
    MANUSCRIPT_GRID,
    DOUBLE_CLOUD,
    DASHED_POSTCARD,
    NIGHT_STARS,
    GOLD_LETTER_SEAL
}

/**
 * 코칭 오버레이 말풍선 스타일 카탈로그.
 * ARGB Int 색상을 사용해 Android View([PuppyBubbleDrawable])와 Jetpack Compose 미리보기 모두에서 1:1 동일하게 렌더링합니다.
 */
enum class CoachingBubbleStyle(
    val id: String,
    val title: String,
    val emoji: String,
    val description: String,
    val accessPolicy: CustomizationAccessPolicy,
    val pricePoints: Long,
    val fillColorArgb: Int,
    val fillSecondaryColorArgb: Int,
    val strokeColorArgb: Int,
    val textColorArgb: Int,
    val subTextColorArgb: Int,
    val accentColorArgb: Int,
    val decorPattern: BubbleDecorPattern
) {
    WARM_CREAM(
        id = "warm_cream",
        title = "포근한 크림",
        emoji = "🥛",
        description = "따뜻한 크림색 바탕에 갈색 테두리의 기본 말풍선",
        accessPolicy = CustomizationAccessPolicy.FREE,
        pricePoints = 0L,
        fillColorArgb = 0xFFFFF9EB.toInt(),
        fillSecondaryColorArgb = 0xFFFFF9EB.toInt(),
        strokeColorArgb = 0xFF71492B.toInt(),
        textColorArgb = 0xFF182216.toInt(),
        subTextColorArgb = 0xFF5D6A56.toInt(),
        accentColorArgb = 0xFF71492B.toInt(),
        decorPattern = BubbleDecorPattern.NONE
    ),
    YELLOW_POSTIT(
        id = "yellow_postit",
        title = "노란 포스트잇",
        emoji = "📝",
        description = "마스킹 테이프·노트 줄무늬·접힌 귀퉁이가 어우러진 포스트잇 말풍선",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 300L,
        fillColorArgb = 0xFFFFF7B8.toInt(),
        fillSecondaryColorArgb = 0xFFFFF29C.toInt(),
        strokeColorArgb = 0xFFB58118.toInt(),
        textColorArgb = 0xFF3A2A08.toInt(),
        subTextColorArgb = 0xFF745B1F.toInt(),
        accentColorArgb = 0xFFE6B63E.toInt(),
        decorPattern = BubbleDecorPattern.POSTIT_TAPE
    ),
    MANUSCRIPT_GRID(
        id = "manuscript_grid",
        title = "모눈 원고지",
        emoji = "📓",
        description = "원고지 격자·이중 가이드선·미니 번호칸이 들어간 다이어리 스타일",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 450L,
        fillColorArgb = 0xFFFCFAF4.toInt(),
        fillSecondaryColorArgb = 0xFFF5F0E4.toInt(),
        strokeColorArgb = 0xFF2F6652.toInt(),
        textColorArgb = 0xFF1A2D25.toInt(),
        subTextColorArgb = 0xFF516B60.toInt(),
        accentColorArgb = 0xFF3E876B.toInt(),
        decorPattern = BubbleDecorPattern.MANUSCRIPT_GRID
    ),
    FLUFFY_CLOUD(
        id = "fluffy_cloud",
        title = "몽글 구름 풍선",
        emoji = "☁️",
        description = "파스텔 무지개와 푹신한 뭉게구름 배경이 포근하게 감싸는 하늘 말풍선",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 500L,
        fillColorArgb = 0xFFE8F6FF.toInt(),
        fillSecondaryColorArgb = 0xFFD4ECFF.toInt(),
        strokeColorArgb = 0xFF4587B8.toInt(),
        textColorArgb = 0xFF16324A.toInt(),
        subTextColorArgb = 0xFF476985.toInt(),
        accentColorArgb = 0xFF6AB2E6.toInt(),
        decorPattern = BubbleDecorPattern.DOUBLE_CLOUD
    ),
    MINT_POSTCARD(
        id = "mint_postcard",
        title = "민트 엽서",
        emoji = "💌",
        description = "에어메일 사선 줄무늬와 우표·소인 도장이 찍힌 빈티지 엽서 스타일",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 550L,
        fillColorArgb = 0xFFEBFAF3.toInt(),
        fillSecondaryColorArgb = 0xFFD9F3E7.toInt(),
        strokeColorArgb = 0xFF2A7A58.toInt(),
        textColorArgb = 0xFF143627.toInt(),
        subTextColorArgb = 0xFF466D5B.toInt(),
        accentColorArgb = 0xFF42A87C.toInt(),
        decorPattern = BubbleDecorPattern.DASHED_POSTCARD
    ),
    MIDNIGHT_STAR(
        id = "midnight_star",
        title = "밤하늘 별빛",
        emoji = "🌙",
        description = "황금 초승달·은하수 빛결·별자리 선이 수놓인 야간 감성 말풍선",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 600L,
        fillColorArgb = 0xFF1D2742.toInt(),
        fillSecondaryColorArgb = 0xFF141C31.toInt(),
        strokeColorArgb = 0xFFF2C96B.toInt(),
        textColorArgb = 0xFFF6F7FB.toInt(),
        subTextColorArgb = 0xFFC4CEE6.toInt(),
        accentColorArgb = 0xFFF6D57C.toInt(),
        decorPattern = BubbleDecorPattern.NIGHT_STARS
    ),
    ROYAL_GOLD_LETTER(
        id = "royal_gold_letter",
        title = "로열 골드 레터",
        emoji = "✦",
        description = "금박 코너 필리그리·실크 광택·왁스 실링이 빛나는 ITV Plus 전용 편지",
        accessPolicy = CustomizationAccessPolicy.PLUS_ONLY,
        pricePoints = 0L,
        fillColorArgb = 0xFFFFFBF0.toInt(),
        fillSecondaryColorArgb = 0xFFF8EBC8.toInt(),
        strokeColorArgb = 0xFFC59324.toInt(),
        textColorArgb = 0xFF33240B.toInt(),
        subTextColorArgb = 0xFF70582A.toInt(),
        accentColorArgb = 0xFFDAA938.toInt(),
        decorPattern = BubbleDecorPattern.GOLD_LETTER_SEAL
    );

    val ownershipKey: String get() = "bubble:$id"

    companion object {
        val DEFAULT: CoachingBubbleStyle = WARM_CREAM

        fun fromId(id: String?): CoachingBubbleStyle =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * 앱 캘린더·홈 화면 전체의 라이트/다크 색상 팔레트 테마.
 * [CLASSIC_GRID]는 기존 ITV 기본 색상을 100% 그대로 유지합니다.
 */
enum class CalendarPaperTheme(
    val id: String,
    val title: String,
    val emoji: String,
    val description: String,
    val accessPolicy: CustomizationAccessPolicy,
    val pricePoints: Long,
    val lightPrimaryArgb: Long,
    val darkPrimaryArgb: Long,
    val lightSecondaryArgb: Long,
    val darkSecondaryArgb: Long,
    val lightBackgroundArgb: Long,
    val darkBackgroundArgb: Long,
    val lightCardArgb: Long,
    val darkCardArgb: Long,
    val lightMintArgb: Long,
    val darkMintArgb: Long,
    val lightInsetArgb: Long,
    val darkInsetArgb: Long,
    val lightLineArgb: Long,
    val darkLineArgb: Long,
    val lightPrimaryContainerArgb: Long,
    val darkPrimaryContainerArgb: Long,
    val lightOnPrimaryContainerArgb: Long,
    val darkOnPrimaryContainerArgb: Long
) {
    CLASSIC_GRID(
        id = "classic_grid",
        title = "기본 모눈 다이어리",
        emoji = "📗",
        description = "편안한 포레스트 그린과 따뜻한 종이 색감의 기본 테마",
        accessPolicy = CustomizationAccessPolicy.FREE,
        pricePoints = 0L,
        lightPrimaryArgb = 0xFF237A4B,
        darkPrimaryArgb = 0xFF5ED38C,
        lightSecondaryArgb = 0xFF4B6D54,
        darkSecondaryArgb = 0xFF90B598,
        lightBackgroundArgb = 0xFFEAE4DA,
        darkBackgroundArgb = 0xFF0B0F0D,
        lightCardArgb = 0xFFFFFFFF,
        darkCardArgb = 0xFF1D2721,
        lightMintArgb = 0xFFF3EFE7,
        darkMintArgb = 0xFF26342C,
        lightInsetArgb = 0xFFF5F1E9,
        darkInsetArgb = 0xFF141C17,
        lightLineArgb = 0xFFCFC5B6,
        darkLineArgb = 0xFF3E5446,
        lightPrimaryContainerArgb = 0xFFDCF0E2,
        darkPrimaryContainerArgb = 0xFF1D472D,
        lightOnPrimaryContainerArgb = 0xFF134025,
        darkOnPrimaryContainerArgb = 0xFFA8F7C0
    ),
    CRAFT_DIARY(
        id = "craft_diary",
        title = "따뜻한 크라프트 노트",
        emoji = "📔",
        description = "바인더 펀칭·노트 줄무늬·마스킹 테이프가 꾸며진 빈티지 다이어리",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 750L,
        lightPrimaryArgb = 0xFF8C5327,
        darkPrimaryArgb = 0xFFE3A972,
        lightSecondaryArgb = 0xFF7D6249,
        darkSecondaryArgb = 0xFFC4A78B,
        lightBackgroundArgb = 0xFFE9DCCB,
        darkBackgroundArgb = 0xFF14100C,
        lightCardArgb = 0xFFFFFAF2,
        darkCardArgb = 0xFF261E17,
        lightMintArgb = 0xFFF4E9D8,
        darkMintArgb = 0xFF33281E,
        lightInsetArgb = 0xFFF1E4D1,
        darkInsetArgb = 0xFF1C1610,
        lightLineArgb = 0xFFD2BEAA,
        darkLineArgb = 0xFF544334,
        lightPrimaryContainerArgb = 0xFFF5DFC8,
        darkPrimaryContainerArgb = 0xFF4B311B,
        lightOnPrimaryContainerArgb = 0xFF4B280D,
        darkOnPrimaryContainerArgb = 0xFFFFDFC0
    ),
    SAKURA_PAPER(
        id = "sakura_paper",
        title = "봄빛 벚꽃 페이퍼",
        emoji = "🌸",
        description = "수채화 벚꽃 가지와 흩날리는 꽃잎 일러스트가 담긴 봄빛 캘린더",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 850L,
        lightPrimaryArgb = 0xFFC24B74,
        darkPrimaryArgb = 0xFFF59AB8,
        lightSecondaryArgb = 0xFF8E5A6C,
        darkSecondaryArgb = 0xFFCFA0B1,
        lightBackgroundArgb = 0xFFF2E4E9,
        darkBackgroundArgb = 0xFF150E12,
        lightCardArgb = 0xFFFFFBFC,
        darkCardArgb = 0xFF281B22,
        lightMintArgb = 0xFFFAEEF2,
        darkMintArgb = 0xFF36242E,
        lightInsetArgb = 0xFFF7E8ED,
        darkInsetArgb = 0xFF1E1419,
        lightLineArgb = 0xFFE0C5CF,
        darkLineArgb = 0xFF583B4A,
        lightPrimaryContainerArgb = 0xFFFBDCE7,
        darkPrimaryContainerArgb = 0xFF522337,
        lightOnPrimaryContainerArgb = 0xFF5C1832,
        darkOnPrimaryContainerArgb = 0xFFFFD8E6
    ),
    BOTANICAL_FOREST(
        id = "botanical_forest",
        title = "숲속 보태니컬 노트",
        emoji = "🌿",
        description = "유칼립투스 잎사귀 줄기와 수채화 숲속 감성이 어우러진 캘린더",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 900L,
        lightPrimaryArgb = 0xFF1E6F63,
        darkPrimaryArgb = 0xFF63D4C3,
        lightSecondaryArgb = 0xFF4B756D,
        darkSecondaryArgb = 0xFF8FBDB4,
        lightBackgroundArgb = 0xFFDEEBE6,
        darkBackgroundArgb = 0xFF0A1312,
        lightCardArgb = 0xFFFAFFFD,
        darkCardArgb = 0xFF162624,
        lightMintArgb = 0xFFEAF5F1,
        darkMintArgb = 0xFF203633,
        lightInsetArgb = 0xFFE5F1EC,
        darkInsetArgb = 0xFF101D1B,
        lightLineArgb = 0xFFB8D1C8,
        darkLineArgb = 0xFF33544E,
        lightPrimaryContainerArgb = 0xFFCDEEE7,
        darkPrimaryContainerArgb = 0xFF154740,
        lightOnPrimaryContainerArgb = 0xFF0D3B34,
        darkOnPrimaryContainerArgb = 0xFFA8F7EA
    ),
    COZY_LATTE(
        id = "cozy_latte",
        title = "코지 라떼 체크",
        emoji = "☕",
        description = "따뜻한 깅엄 체크·스티치 테두리·라떼 컵 일러스트가 담긴 카페 감성",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 950L,
        lightPrimaryArgb = 0xFFA66B2C,
        darkPrimaryArgb = 0xFFF0BE7D,
        lightSecondaryArgb = 0xFF7D6B57,
        darkSecondaryArgb = 0xFFC5B49F,
        lightBackgroundArgb = 0xFFEDE6DA,
        darkBackgroundArgb = 0xFF14120F,
        lightCardArgb = 0xFFFFFDF8,
        darkCardArgb = 0xFF25211B,
        lightMintArgb = 0xFFF6F0E4,
        darkMintArgb = 0xFF312B23,
        lightInsetArgb = 0xFFF2EBDD,
        darkInsetArgb = 0xFF1C1914,
        lightLineArgb = 0xFFD7CBB8,
        darkLineArgb = 0xFF4F4639,
        lightPrimaryContainerArgb = 0xFFF8E6CC,
        darkPrimaryContainerArgb = 0xFF4A361C,
        lightOnPrimaryContainerArgb = 0xFF4F2F0B,
        darkOnPrimaryContainerArgb = 0xFFFFE5C2
    ),
    MIDNIGHT_STARLIGHT(
        id = "midnight_starlight",
        title = "미드나잇 별빛 다이어리",
        emoji = "🌌",
        description = "초승달·별자리 연결선·별똥별이 반짝이는 밤하늘 일러스트 캘린더",
        accessPolicy = CustomizationAccessPolicy.POINTS,
        pricePoints = 1000L,
        lightPrimaryArgb = 0xFF3B5598,
        darkPrimaryArgb = 0xFF8CAEFF,
        lightSecondaryArgb = 0xFF596A94,
        darkSecondaryArgb = 0xFFA3B4DB,
        lightBackgroundArgb = 0xFFE2E7F2,
        darkBackgroundArgb = 0xFF0B0F1A,
        lightCardArgb = 0xFFFAFCFF,
        darkCardArgb = 0xFF172034,
        lightMintArgb = 0xFFEDF1FA,
        darkMintArgb = 0xFF202C47,
        lightInsetArgb = 0xFFE8EEF8,
        darkInsetArgb = 0xFF111829,
        lightLineArgb = 0xFFC1CBE0,
        darkLineArgb = 0xFF35476B,
        lightPrimaryContainerArgb = 0xFFD9E4FF,
        darkPrimaryContainerArgb = 0xFF203566,
        lightOnPrimaryContainerArgb = 0xFF192B5C,
        darkOnPrimaryContainerArgb = 0xFFD6E3FF
    ),
    AURORA_DREAM(
        id = "aurora_dream",
        title = "오로라 드림 다이어리",
        emoji = "✦",
        description = "몽환적인 오로라 빛결 물결과 금빛 별빛이 흐르는 ITV Plus 전용 테마",
        accessPolicy = CustomizationAccessPolicy.PLUS_ONLY,
        pricePoints = 0L,
        lightPrimaryArgb = 0xFF6B4BB8,
        darkPrimaryArgb = 0xFFC2A3FF,
        lightSecondaryArgb = 0xFF3E7B8C,
        darkSecondaryArgb = 0xFF7ED2E6,
        lightBackgroundArgb = 0xFFE9E4F4,
        darkBackgroundArgb = 0xFF100C1A,
        lightCardArgb = 0xFFFDFAFF,
        darkCardArgb = 0xFF1E1730,
        lightMintArgb = 0xFFF2EDFA,
        darkMintArgb = 0xFF292042,
        lightInsetArgb = 0xFFECE6F7,
        darkInsetArgb = 0xFF161124,
        lightLineArgb = 0xFFCEC3E5,
        darkLineArgb = 0xFF47396B,
        lightPrimaryContainerArgb = 0xFFE8DDFF,
        darkPrimaryContainerArgb = 0xFF392469,
        lightOnPrimaryContainerArgb = 0xFF321869,
        darkOnPrimaryContainerArgb = 0xFFECE0FF
    );

    val ownershipKey: String get() = "calendar:$id"

    companion object {
        val DEFAULT: CalendarPaperTheme = CLASSIC_GRID

        fun fromId(id: String?): CalendarPaperTheme =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * 첫 계절 1개 7일 체험 상태.
 */
data class SeasonTrialStatus(
    val trialSeason: SeasonThemeMode?,
    val startedAtMs: Long,
    val remainingDays: Int,
    val isActive: Boolean
)

/**
 * 앱 꾸미기 상점의 전체 상태 스냅샷.
 */
data class AppCustomizationSnapshot(
    val ownedItemIds: Set<String> = emptySet(),
    val selectedBubbleStyle: CoachingBubbleStyle = CoachingBubbleStyle.DEFAULT,
    val selectedCalendarTheme: CalendarPaperTheme = CalendarPaperTheme.DEFAULT,
    val seasonTrialSeason: SeasonThemeMode? = null,
    val seasonTrialStartedAtMs: Long = 0L
)

/**
 * 앱 꾸미기 권한·가격·계절 체험·구독 폴백 중앙 정책 (순수 도메인 로직).
 */
object AppCustomizationPolicy {
    /** 4계절 배경 개별 영구 해금 포인트 */
    const val SEASON_UNLOCK_PRICE_POINTS: Long = 1500L

    /** 첫 계절 1개 무료 체험 기간 (7일) */
    const val SEASON_TRIAL_DAYS: Int = 7
    const val SEASON_TRIAL_DURATION_MS: Long = SEASON_TRIAL_DAYS * 24L * 60L * 60L * 1000L

    /** ITV Plus 구독자 포인트 추가 보너스 (+20%) */
    const val PLUS_POINT_BONUS_PERCENT: Int = 20

    val PURCHASABLE_SEASONS: List<SeasonThemeMode> = listOf(
        SeasonThemeMode.SPRING,
        SeasonThemeMode.SUMMER,
        SeasonThemeMode.AUTUMN,
        SeasonThemeMode.WINTER
    )

    fun seasonOwnershipKey(mode: SeasonThemeMode): String = "season:${mode.name}"

    fun isPurchasableSeason(mode: SeasonThemeMode): Boolean = mode in PURCHASABLE_SEASONS

    fun evaluateSeasonTrial(
        trialSeason: SeasonThemeMode?,
        startedAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): SeasonTrialStatus {
        if (trialSeason == null || !isPurchasableSeason(trialSeason) || startedAtMs <= 0L) {
            return SeasonTrialStatus(
                trialSeason = null,
                startedAtMs = 0L,
                remainingDays = 0,
                isActive = false
            )
        }
        val elapsed = (nowMs - startedAtMs).coerceAtLeast(0L)
        val remainingMs = (SEASON_TRIAL_DURATION_MS - elapsed).coerceAtLeast(0L)
        val active = remainingMs > 0L
        val remainingDays = if (active) {
            ceil(remainingMs.toDouble() / (24.0 * 60.0 * 60.0 * 1000.0)).toInt().coerceIn(1, SEASON_TRIAL_DAYS)
        } else {
            0
        }
        return SeasonTrialStatus(
            trialSeason = trialSeason,
            startedAtMs = startedAtMs,
            remainingDays = remainingDays,
            isActive = active
        )
    }

    fun ownedSeasonCount(ownedItemIds: Set<String>): Int =
        PURCHASABLE_SEASONS.count { seasonOwnershipKey(it) in ownedItemIds }

    fun hasAllFourSeasonsOwned(ownedItemIds: Set<String>): Boolean =
        ownedSeasonCount(ownedItemIds) >= PURCHASABLE_SEASONS.size

    fun isSeasonPermanentlyOwned(mode: SeasonThemeMode, ownedItemIds: Set<String>): Boolean = when (mode) {
        SeasonThemeMode.OFF -> true
        SeasonThemeMode.AUTO -> hasAllFourSeasonsOwned(ownedItemIds)
        else -> seasonOwnershipKey(mode) in ownedItemIds
    }

    fun isSeasonUsable(
        mode: SeasonThemeMode,
        ownedItemIds: Set<String>,
        isPlusActive: Boolean,
        trialStatus: SeasonTrialStatus
    ): Boolean = when (mode) {
        SeasonThemeMode.OFF -> true
        SeasonThemeMode.AUTO -> isPlusActive || hasAllFourSeasonsOwned(ownedItemIds)
        else -> isPlusActive ||
            seasonOwnershipKey(mode) in ownedItemIds ||
            (trialStatus.isActive && trialStatus.trialSeason == mode)
    }

    /**
     * 구독 만료 또는 7일 계절 체험 종료 시 미보유 계절을 안전하게 폴백합니다.
     */
    fun resolveEffectiveSeasonMode(
        requestedMode: SeasonThemeMode,
        ownedItemIds: Set<String>,
        isPlusActive: Boolean,
        trialStatus: SeasonTrialStatus
    ): SeasonThemeMode {
        if (isSeasonUsable(requestedMode, ownedItemIds, isPlusActive, trialStatus)) {
            return requestedMode
        }
        if (trialStatus.isActive && trialStatus.trialSeason != null) {
            return trialStatus.trialSeason
        }
        return SeasonThemeMode.OFF
    }

    fun isBubbleStyleOwned(style: CoachingBubbleStyle, ownedItemIds: Set<String>): Boolean =
        style.accessPolicy == CustomizationAccessPolicy.FREE || style.ownershipKey in ownedItemIds

    fun isBubbleStyleUsable(
        style: CoachingBubbleStyle,
        ownedItemIds: Set<String>,
        isPlusActive: Boolean
    ): Boolean = when (style.accessPolicy) {
        CustomizationAccessPolicy.FREE -> true
        CustomizationAccessPolicy.POINTS -> style.ownershipKey in ownedItemIds
        CustomizationAccessPolicy.POINTS_OR_PLUS -> isPlusActive || style.ownershipKey in ownedItemIds
        CustomizationAccessPolicy.PLUS_ONLY -> isPlusActive
    }

    fun resolveEffectiveBubbleStyle(
        requested: CoachingBubbleStyle,
        ownedItemIds: Set<String>,
        isPlusActive: Boolean
    ): CoachingBubbleStyle =
        if (isBubbleStyleUsable(requested, ownedItemIds, isPlusActive)) requested else CoachingBubbleStyle.DEFAULT

    fun isCalendarThemeOwned(theme: CalendarPaperTheme, ownedItemIds: Set<String>): Boolean =
        theme.accessPolicy == CustomizationAccessPolicy.FREE || theme.ownershipKey in ownedItemIds

    fun isCalendarThemeUsable(
        theme: CalendarPaperTheme,
        ownedItemIds: Set<String>,
        isPlusActive: Boolean
    ): Boolean = when (theme.accessPolicy) {
        CustomizationAccessPolicy.FREE -> true
        CustomizationAccessPolicy.POINTS -> theme.ownershipKey in ownedItemIds
        CustomizationAccessPolicy.POINTS_OR_PLUS -> isPlusActive || theme.ownershipKey in ownedItemIds
        CustomizationAccessPolicy.PLUS_ONLY -> isPlusActive
    }

    fun resolveEffectiveCalendarTheme(
        requested: CalendarPaperTheme,
        ownedItemIds: Set<String>,
        isPlusActive: Boolean
    ): CalendarPaperTheme =
        if (isCalendarThemeUsable(requested, ownedItemIds, isPlusActive)) requested else CalendarPaperTheme.DEFAULT

    /**
     * ITV Plus 구독자 포인트 보너스(+20%) 적용.
     */
    fun applyPlusPointBonus(basePoints: Long, isPlusActive: Boolean): Long {
        if (basePoints <= 0L || !isPlusActive) return basePoints.coerceAtLeast(0L)
        return (basePoints * (100.0 + PLUS_POINT_BONUS_PERCENT) / 100.0).roundToLong()
    }
}
