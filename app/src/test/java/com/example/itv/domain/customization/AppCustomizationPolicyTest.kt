package com.example.itv.domain.customization

import com.example.itv.infrastructure.customization.AppCustomizationStore
import com.example.itv.infrastructure.theme.SeasonThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCustomizationPolicyTest {

    @Test
    fun firstSeasonSevenDayTrial_activeThenFallsBackToOffWhenExpired() {
        val startMs = 1_700_000_000_000L
        val day1Ms = startMs + 12L * 60L * 60L * 1000L
        val day7EndMs = startMs + AppCustomizationPolicy.SEASON_TRIAL_DURATION_MS + 1_000L

        val activeTrial = AppCustomizationPolicy.evaluateSeasonTrial(
            trialSeason = SeasonThemeMode.WINTER,
            startedAtMs = startMs,
            nowMs = day1Ms
        )
        assertTrue(activeTrial.isActive)
        assertEquals(7, activeTrial.remainingDays)
        assertTrue(
            AppCustomizationPolicy.isSeasonUsable(
                mode = SeasonThemeMode.WINTER,
                ownedItemIds = emptySet(),
                isPlusActive = false,
                trialStatus = activeTrial
            )
        )
        // Only the current calendar season is in trial; other 3 seasons stay locked
        assertFalse(
            AppCustomizationPolicy.isSeasonUsable(
                mode = SeasonThemeMode.SPRING,
                ownedItemIds = emptySet(),
                isPlusActive = false,
                trialStatus = activeTrial
            )
        )
        // Default AUTO resolves to the active trial season for first-time users
        assertEquals(
            SeasonThemeMode.WINTER,
            AppCustomizationPolicy.resolveEffectiveSeasonMode(
                requestedMode = SeasonThemeMode.AUTO,
                ownedItemIds = emptySet(),
                isPlusActive = false,
                trialStatus = activeTrial
            )
        )

        // After 7 days, trial expires and unowned season falls back to OFF
        val expiredTrial = AppCustomizationPolicy.evaluateSeasonTrial(
            trialSeason = SeasonThemeMode.WINTER,
            startedAtMs = startMs,
            nowMs = day7EndMs
        )
        assertFalse(expiredTrial.isActive)
        assertEquals(0, expiredTrial.remainingDays)
        assertEquals(
            SeasonThemeMode.OFF,
            AppCustomizationPolicy.resolveEffectiveSeasonMode(
                requestedMode = SeasonThemeMode.WINTER,
                ownedItemIds = emptySet(),
                isPlusActive = false,
                trialStatus = expiredTrial
            )
        )
    }

    @Test
    fun owningAllFourSeasons_permanentlyUnlocksAutoSeasonWithoutPlus() {
        val expiredTrial = SeasonTrialStatus(SeasonThemeMode.WINTER, 1_000L, 0, false)
        val threeSeasons = setOf(
            AppCustomizationPolicy.seasonOwnershipKey(SeasonThemeMode.SPRING),
            AppCustomizationPolicy.seasonOwnershipKey(SeasonThemeMode.SUMMER),
            AppCustomizationPolicy.seasonOwnershipKey(SeasonThemeMode.AUTUMN)
        )
        assertFalse(AppCustomizationPolicy.hasAllFourSeasonsOwned(threeSeasons))
        assertFalse(
            AppCustomizationPolicy.isSeasonUsable(
                mode = SeasonThemeMode.AUTO,
                ownedItemIds = threeSeasons,
                isPlusActive = false,
                trialStatus = expiredTrial
            )
        )

        val allFour = threeSeasons + AppCustomizationPolicy.seasonOwnershipKey(SeasonThemeMode.WINTER)
        assertTrue(AppCustomizationPolicy.hasAllFourSeasonsOwned(allFour))
        assertTrue(
            AppCustomizationPolicy.isSeasonUsable(
                mode = SeasonThemeMode.AUTO,
                ownedItemIds = allFour,
                isPlusActive = false,
                trialStatus = expiredTrial
            )
        )
        assertEquals(
            SeasonThemeMode.AUTO,
            AppCustomizationPolicy.resolveEffectiveSeasonMode(
                requestedMode = SeasonThemeMode.AUTO,
                ownedItemIds = allFour,
                isPlusActive = false,
                trialStatus = expiredTrial
            )
        )
    }

    @Test
    fun typeASubscriptionModel_plusUnlocksSeasonsAndPlusOnlyItems_whileRegularItemsStayPointOwned() {
        val expiredTrial = SeasonTrialStatus(SeasonThemeMode.WINTER, 1_000L, 0, false)

        // Plus unlocks all 4 seasons + AUTO immediately
        AppCustomizationPolicy.PURCHASABLE_SEASONS.forEach { season ->
            assertTrue(
                AppCustomizationPolicy.isSeasonUsable(season, emptySet(), isPlusActive = true, trialStatus = expiredTrial)
            )
        }
        assertTrue(
            AppCustomizationPolicy.isSeasonUsable(SeasonThemeMode.AUTO, emptySet(), isPlusActive = true, trialStatus = expiredTrial)
        )

        // Plus unlocks Plus-only premium items
        assertTrue(AppCustomizationPolicy.isBubbleStyleUsable(CoachingBubbleStyle.ROYAL_GOLD_LETTER, emptySet(), isPlusActive = true))
        assertTrue(AppCustomizationPolicy.isCalendarThemeUsable(CalendarPaperTheme.AURORA_DREAM, emptySet(), isPlusActive = true))

        // Type A separation: regular point items still require point purchase even for Plus subscribers
        assertFalse(AppCustomizationPolicy.isBubbleStyleUsable(CoachingBubbleStyle.YELLOW_POSTIT, emptySet(), isPlusActive = true))
        assertFalse(AppCustomizationPolicy.isCalendarThemeUsable(CalendarPaperTheme.SAKURA_PAPER, emptySet(), isPlusActive = true))

        // Once purchased with points, items remain permanently owned even after Plus expires
        val pointOwned = setOf(
            CoachingBubbleStyle.YELLOW_POSTIT.ownershipKey,
            CalendarPaperTheme.SAKURA_PAPER.ownershipKey,
            AppCustomizationPolicy.seasonOwnershipKey(SeasonThemeMode.SPRING)
        )
        assertEquals(
            CoachingBubbleStyle.YELLOW_POSTIT,
            AppCustomizationPolicy.resolveEffectiveBubbleStyle(CoachingBubbleStyle.YELLOW_POSTIT, pointOwned, isPlusActive = false)
        )
        assertEquals(
            CalendarPaperTheme.SAKURA_PAPER,
            AppCustomizationPolicy.resolveEffectiveCalendarTheme(CalendarPaperTheme.SAKURA_PAPER, pointOwned, isPlusActive = false)
        )
        assertEquals(
            SeasonThemeMode.SPRING,
            AppCustomizationPolicy.resolveEffectiveSeasonMode(SeasonThemeMode.SPRING, pointOwned, isPlusActive = false, trialStatus = expiredTrial)
        )

        // Plus-only items & unowned seasons safely fall back to defaults when Plus expires
        assertEquals(
            CoachingBubbleStyle.DEFAULT,
            AppCustomizationPolicy.resolveEffectiveBubbleStyle(CoachingBubbleStyle.ROYAL_GOLD_LETTER, pointOwned, isPlusActive = false)
        )
        assertEquals(
            CalendarPaperTheme.DEFAULT,
            AppCustomizationPolicy.resolveEffectiveCalendarTheme(CalendarPaperTheme.AURORA_DREAM, pointOwned, isPlusActive = false)
        )
        assertEquals(
            SeasonThemeMode.OFF,
            AppCustomizationPolicy.resolveEffectiveSeasonMode(SeasonThemeMode.AUTUMN, pointOwned, isPlusActive = false, trialStatus = expiredTrial)
        )
    }

    @Test
    fun plusPointBonus_addsTwentyPercentOnlyWhenActive() {
        assertEquals(100L, AppCustomizationPolicy.applyPlusPointBonus(100L, isPlusActive = false))
        assertEquals(120L, AppCustomizationPolicy.applyPlusPointBonus(100L, isPlusActive = true))
        assertEquals(18L, AppCustomizationPolicy.applyPlusPointBonus(15L, isPlusActive = true))
        assertEquals(0L, AppCustomizationPolicy.applyPlusPointBonus(0L, isPlusActive = true))
    }

    @Test
    fun mergeSnapshots_unionsOwnedItemsAndPreservesEarliestTrialStart() {
        val local = AppCustomizationSnapshot(
            ownedItemIds = setOf(CoachingBubbleStyle.YELLOW_POSTIT.ownershipKey),
            selectedBubbleStyle = CoachingBubbleStyle.YELLOW_POSTIT,
            selectedCalendarTheme = CalendarPaperTheme.DEFAULT,
            seasonTrialSeason = SeasonThemeMode.WINTER,
            seasonTrialStartedAtMs = 2_000_000L
        )
        val remote = AppCustomizationSnapshot(
            ownedItemIds = setOf(CalendarPaperTheme.CRAFT_DIARY.ownershipKey),
            selectedBubbleStyle = CoachingBubbleStyle.DEFAULT,
            selectedCalendarTheme = CalendarPaperTheme.CRAFT_DIARY,
            seasonTrialSeason = SeasonThemeMode.AUTUMN,
            seasonTrialStartedAtMs = 1_000_000L
        )

        val merged = AppCustomizationStore.mergeSnapshots(local, remote, mergeWithLocal = true)
        assertEquals(
            setOf(
                CoachingBubbleStyle.YELLOW_POSTIT.ownershipKey,
                CalendarPaperTheme.CRAFT_DIARY.ownershipKey
            ),
            merged.ownedItemIds
        )
        assertEquals(CoachingBubbleStyle.YELLOW_POSTIT, merged.selectedBubbleStyle)
        assertEquals(CalendarPaperTheme.CRAFT_DIARY, merged.selectedCalendarTheme)
        // Earliest valid trial start wins so relinking cannot reset the 7-day trial
        assertEquals(SeasonThemeMode.AUTUMN, merged.seasonTrialSeason)
        assertEquals(1_000_000L, merged.seasonTrialStartedAtMs)
    }

    @Test
    fun seasonalUnlockPrice_is1500Points() {
        assertEquals(1500L, AppCustomizationPolicy.SEASON_UNLOCK_PRICE_POINTS)
    }
}
