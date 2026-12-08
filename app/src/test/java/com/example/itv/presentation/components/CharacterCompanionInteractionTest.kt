package com.example.itv.presentation.components

import com.example.itv.domain.character.CompanionAffectionStage
import com.example.itv.domain.character.CompanionCarePolicy
import com.example.itv.domain.character.CompanionCareSnapshot
import com.example.itv.domain.character.CompanionIntimacyTier
import com.example.itv.domain.character.CompanionSpeechContext
import com.example.itv.domain.character.CompanionSpeechStyle
import com.example.itv.domain.reward.DailyStampCyclePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CharacterCompanionInteractionTest {

    @Test
    fun `every intimacy tier mood and stage provides multiple warm emoji-free lines`() {
        val emojiRegex = Regex("[\uD83C-\uDBFF\uDC00-\uDFFF]+")
        CompanionIntimacyTier.entries.forEach { tier ->
            PuppyMood.entries.forEach { mood ->
                CompanionAffectionStage.entries.forEach { stage ->
                    val pool = CompanionSpeechCatalog.candidatesFor(
                        mood = mood,
                        stage = stage,
                        intimacyTier = tier
                    )
                    assertTrue("Expected at least 5 lines for $tier/$mood/$stage", pool.size >= 5)
                    pool.forEach { line ->
                        assertTrue("Expected non-blank line for $tier/$mood/$stage", line.isNotBlank())
                        assertFalse("Expected no emoji in companion speech: $line", emojiRegex.containsMatchIn(line))
                    }
                }
            }
        }
    }

    @Test
    fun `intimacy tiers have distinct voices and map cleanly from level`() {
        assertEquals(CompanionIntimacyTier.SHY, CompanionIntimacyTier.fromLevel(1))
        assertEquals(CompanionIntimacyTier.SHY, CompanionIntimacyTier.fromLevel(4))
        assertEquals(CompanionIntimacyTier.FRIENDLY, CompanionIntimacyTier.fromLevel(5))
        assertEquals(CompanionIntimacyTier.FRIENDLY, CompanionIntimacyTier.fromLevel(14))
        assertEquals(CompanionIntimacyTier.BEST_FRIEND, CompanionIntimacyTier.fromLevel(15))
        assertEquals(CompanionIntimacyTier.BEST_FRIEND, CompanionIntimacyTier.fromLevel(30))

        PuppyMood.entries.forEach { mood ->
            CompanionAffectionStage.entries.forEach { stage ->
                val shy = CompanionSpeechCatalog.candidatesFor(mood, stage, CompanionIntimacyTier.SHY).toSet()
                val friendly = CompanionSpeechCatalog.candidatesFor(mood, stage, CompanionIntimacyTier.FRIENDLY).toSet()
                val best = CompanionSpeechCatalog.candidatesFor(mood, stage, CompanionIntimacyTier.BEST_FRIEND).toSet()

                assertTrue("SHY and FRIENDLY should be distinct for $mood/$stage", shy.intersect(friendly).isEmpty())
                assertTrue("SHY and BEST_FRIEND should be distinct for $mood/$stage", shy.intersect(best).isEmpty())
                assertTrue("FRIENDLY and BEST_FRIEND should be distinct for $mood/$stage", friendly.intersect(best).isEmpty())
            }
        }
    }

    @Test
    fun `bright and smile share voice while sad angry and sick are all distinct`() {
        CompanionIntimacyTier.entries.forEach { tier ->
            CompanionAffectionStage.entries.forEach { stage ->
                val bright = CompanionSpeechCatalog.candidatesFor(PuppyMood.BRIGHT, stage, tier).toSet()
                val smile = CompanionSpeechCatalog.candidatesFor(PuppyMood.SMILE, stage, tier).toSet()
                val sad = CompanionSpeechCatalog.candidatesFor(PuppyMood.SAD, stage, tier).toSet()
                val angry = CompanionSpeechCatalog.candidatesFor(PuppyMood.ANGRY, stage, tier).toSet()
                val sick = CompanionSpeechCatalog.candidatesFor(PuppyMood.SICK, stage, tier).toSet()

                assertEquals("BRIGHT and SMILE should share the same cheerful pool ($tier/$stage)", bright, smile)
                assertTrue(bright.intersect(sad).isEmpty())
                assertTrue(bright.intersect(angry).isEmpty())
                assertTrue(bright.intersect(sick).isEmpty())
                assertTrue(sad.intersect(angry).isEmpty())
                assertTrue(sad.intersect(sick).isEmpty())
                assertTrue(angry.intersect(sick).isEmpty())
            }
        }
    }

    @Test
    fun `angry stage 1 uses exclamation marks and softens by stage 3 across all tiers`() {
        CompanionIntimacyTier.entries.forEach { tier ->
            val stage1 = CompanionSpeechCatalog.candidatesFor(PuppyMood.ANGRY, CompanionAffectionStage.INITIAL, tier)
            val stage3 = CompanionSpeechCatalog.candidatesFor(PuppyMood.ANGRY, CompanionAffectionStage.SOOTHED, tier)

            assertTrue("All ANGRY stage 1 lines ($tier) should include exclamation mark", stage1.all { it.contains("!") })
            assertTrue("ANGRY stage 3 lines ($tier) should calm down without exclamation marks", stage3.none { it.contains("!") })
        }
    }

    @Test
    fun `sick mood keeps weak coughing tone across all stages and intimacy tiers`() {
        val coughCues = listOf("콜록", "쿨럭")
        CompanionIntimacyTier.entries.forEach { tier ->
            CompanionAffectionStage.entries.forEach { stage ->
                val lines = CompanionSpeechCatalog.candidatesFor(PuppyMood.SICK, stage, tier)
                assertTrue(
                    "All SICK lines in $tier/$stage should keep weak ellipsis tone",
                    lines.all { it.contains("...") }
                )
                assertTrue(
                    "All SICK lines in $tier/$stage should include coughing cues",
                    lines.all { line -> coughCues.any { cue -> line.contains(cue) } }
                )
            }
        }
    }

    @Test
    fun `pickPetSpeech avoids repeating recently shown lines`() {
        val recent = mutableListOf<String>()
        val rng = Random(2026)
        repeat(5) {
            val next = CompanionSpeechCatalog.pickPetSpeech(
                mood = PuppyMood.SAD,
                stage = CompanionAffectionStage.WARMING,
                intimacyTier = CompanionIntimacyTier.BEST_FRIEND,
                recentLines = recent,
                random = rng
            )
            assertFalse("Should not repeat any line in recent window: $next", next in recent)
            recent += next
        }
        val afterPool = CompanionSpeechCatalog.pickPetSpeech(
            mood = PuppyMood.SAD,
            stage = CompanionAffectionStage.WARMING,
            intimacyTier = CompanionIntimacyTier.BEST_FRIEND,
            recentLines = recent,
            random = rng
        )
        assertNotEquals("Should still not repeat immediately previous line", recent.last(), afterPool)
    }

    @Test
    fun `resolveAffectionStage progresses across three stages by count or rub duration`() {
        assertEquals(CompanionAffectionStage.INITIAL, CompanionInteractionTiming.resolveAffectionStage(1, 0L))
        assertEquals(CompanionAffectionStage.INITIAL, CompanionInteractionTiming.resolveAffectionStage(2, 0L))
        assertEquals(CompanionAffectionStage.WARMING, CompanionInteractionTiming.resolveAffectionStage(3, 0L))
        assertEquals(CompanionAffectionStage.WARMING, CompanionInteractionTiming.resolveAffectionStage(5, 0L))
        assertEquals(CompanionAffectionStage.SOOTHED, CompanionInteractionTiming.resolveAffectionStage(6, 0L))

        assertEquals(CompanionAffectionStage.INITIAL, CompanionInteractionTiming.resolveAffectionStage(1, 800L))
        assertEquals(CompanionAffectionStage.WARMING, CompanionInteractionTiming.resolveAffectionStage(1, 2800L))
        assertEquals(CompanionAffectionStage.SOOTHED, CompanionInteractionTiming.resolveAffectionStage(1, 5600L))
    }

    @Test
    fun `canAdvanceSpeech enforces minimum hold time while rubbing and tapping`() {
        assertTrue(CompanionInteractionTiming.canAdvanceSpeech(hasActiveSpeech = false, isRub = true, elapsedSinceLastSpeechMs = 0L))
        assertTrue(CompanionInteractionTiming.canAdvanceSpeech(hasActiveSpeech = false, isRub = false, elapsedSinceLastSpeechMs = 0L))

        assertFalse(CompanionInteractionTiming.canAdvanceSpeech(hasActiveSpeech = true, isRub = true, elapsedSinceLastSpeechMs = 1500L))
        assertFalse(CompanionInteractionTiming.canAdvanceSpeech(hasActiveSpeech = true, isRub = true, elapsedSinceLastSpeechMs = 2799L))
        assertTrue(CompanionInteractionTiming.canAdvanceSpeech(hasActiveSpeech = true, isRub = true, elapsedSinceLastSpeechMs = 2800L))

        assertFalse(CompanionInteractionTiming.canAdvanceSpeech(hasActiveSpeech = true, isRub = false, elapsedSinceLastSpeechMs = 1200L))
        assertTrue(CompanionInteractionTiming.canAdvanceSpeech(hasActiveSpeech = true, isRub = false, elapsedSinceLastSpeechMs = 1600L))
    }

    @Test
    fun `comfortProgressFor softens sad and angry gradually across 3 stages and never cures sick`() {
        assertEquals(0f, CompanionCarePolicy.comfortProgressFor("SAD", CompanionAffectionStage.INITIAL), 0.001f)
        assertTrue(CompanionCarePolicy.comfortProgressFor("SAD", CompanionAffectionStage.WARMING) in 0.4f..0.65f)
        assertEquals(1f, CompanionCarePolicy.comfortProgressFor("SAD", CompanionAffectionStage.SOOTHED), 0.001f)

        assertEquals(0f, CompanionCarePolicy.comfortProgressFor("ANGRY", CompanionAffectionStage.INITIAL), 0.001f)
        assertTrue(CompanionCarePolicy.comfortProgressFor("ANGRY", CompanionAffectionStage.WARMING) in 0.4f..0.65f)
        assertEquals(1f, CompanionCarePolicy.comfortProgressFor("ANGRY", CompanionAffectionStage.SOOTHED), 0.001f)
        assertEquals(1f, CompanionCarePolicy.comfortProgressFor("ANGRY", CompanionAffectionStage.INITIAL, alreadySoothedInCycle = true), 0.001f)

        assertEquals(0f, CompanionCarePolicy.comfortProgressFor("SICK", CompanionAffectionStage.INITIAL), 0.001f)
        assertEquals(0f, CompanionCarePolicy.comfortProgressFor("SICK", CompanionAffectionStage.WARMING), 0.001f)
        assertEquals(0f, CompanionCarePolicy.comfortProgressFor("SICK", CompanionAffectionStage.SOOTHED, alreadySoothedInCycle = true), 0.001f)
    }

    @Test
    fun `stamp cycle policy resets only when a new latest stamp is recorded`() {
        val preStamp = DailyStampCyclePolicy.resolveCycleKey(emptySet())
        assertEquals(DailyStampCyclePolicy.INITIAL_PRE_STAMP_CYCLE_KEY, preStamp)

        val afterFirstStamp = DailyStampCyclePolicy.resolveCycleKey(setOf("2026-12-05"))
        assertEquals("stamp:2026-12-05", afterFirstStamp)
        assertNotEquals(preStamp, afterFirstStamp)

        // Backfilling an older missed date or replaying the same date must not reset the current cycle
        val afterOlderBackfill = DailyStampCyclePolicy.resolveCycleKey(setOf("2026-12-03", "2026-12-05"))
        assertEquals(afterFirstStamp, afterOlderBackfill)

        // Recording the next day's stamp starts a fresh cycle immediately
        val afterNextStamp = DailyStampCyclePolicy.resolveCycleKey(setOf("2026-12-03", "2026-12-05", "2026-12-06"))
        assertEquals("stamp:2026-12-06", afterNextStamp)
        assertNotEquals(afterFirstStamp, afterNextStamp)
    }

    @Test
    fun `care snapshot persists reward and reconciliation until next stamp cycle`() {
        val cycle1 = DailyStampCyclePolicy.resolveCycleKey(setOf("2026-12-05"))
        val cycle2 = DailyStampCyclePolicy.resolveCycleKey(setOf("2026-12-05", "2026-12-06"))
        val snapshot = CompanionCareSnapshot(
            lastRewardedCycleKey = cycle1,
            soothedCycleKey = cycle1,
            soothedMoodName = "ANGRY",
            speechStyle = CompanionSpeechStyle.fromKey("casual")
        )

        // Even past midnight, if the user hasn't stamped the next stamp yet, cycle1 stays active
        assertTrue(snapshot.hasClaimedDailyReward(cycle1))
        assertTrue(snapshot.isMoodSoothedInCycle("ANGRY", cycle1))
        assertFalse(snapshot.isMoodSoothedInCycle("SAD", cycle1))

        // As soon as the next stamp is stamped, cycle2 resets both daily reward and mood reconciliation
        assertFalse(snapshot.hasClaimedDailyReward(cycle2))
        assertFalse(snapshot.isMoodSoothedInCycle("ANGRY", cycle2))
        assertEquals(CompanionSpeechStyle.CASUAL, snapshot.speechStyle)
        assertEquals(CompanionSpeechStyle.POLITE, CompanionSpeechStyle.fromKey(null))
    }

    @Test
    fun `unstamped neutral context never praises yesterday while confirmed happy does`() {
        val yesterdayPraiseCues = listOf("어제 잘", "어제 정말", "어제 진짜")
        CompanionIntimacyTier.entries.forEach { tier ->
            CompanionAffectionStage.entries.forEach { stage ->
                val unstamped = CompanionSpeechCatalog.candidatesFor(
                    mood = PuppyMood.SMILE,
                    stage = stage,
                    intimacyTier = tier,
                    speechContext = CompanionSpeechContext.UNSTAMPED_NEUTRAL
                )
                assertTrue("Expected >= 5 neutral lines for $tier/$stage", unstamped.size >= 5)
                assertTrue(
                    "Unstamped neutral lines should never praise yesterday ($tier/$stage)",
                    unstamped.none { line -> yesterdayPraiseCues.any { cue -> line.contains(cue) } }
                )
            }
            val confirmedInitial = CompanionSpeechCatalog.candidatesFor(
                mood = PuppyMood.SMILE,
                stage = CompanionAffectionStage.INITIAL,
                intimacyTier = tier,
                speechContext = CompanionSpeechContext.CONFIRMED_MOOD
            )
            assertTrue(
                "Confirmed SMILE stage 1 should include yesterday praise ($tier)",
                confirmedInitial.any { line -> yesterdayPraiseCues.any { cue -> line.contains(cue) } }
            )
        }
    }

    @Test
    fun `reconciled return context uses warm post-reconciliation copy without barking or false praise`() {
        val emojiRegex = Regex("[\uD83C-\uDBFF\uDC00-\uDFFF]+")
        val yesterdayPraiseCues = listOf("어제 잘", "어제 정말", "어제 진짜")
        CompanionIntimacyTier.entries.forEach { tier ->
            listOf(PuppyMood.ANGRY, PuppyMood.SAD).forEach { mood ->
                val lines = CompanionSpeechCatalog.candidatesFor(
                    mood = mood,
                    stage = CompanionAffectionStage.SOOTHED,
                    intimacyTier = tier,
                    speechContext = CompanionSpeechContext.RECONCILED_RETURN
                )
                assertTrue("Expected >= 5 reconciled-return lines for $tier/$mood", lines.size >= 5)
                assertTrue("No emojis in reconciled-return lines", lines.none { emojiRegex.containsMatchIn(it) })
                assertTrue("No angry exclamation barking in reconciled-return lines", lines.none { it.contains("!") })
                assertTrue(
                    "Reconciled-return lines must never falsely praise yesterday",
                    lines.none { line -> yesterdayPraiseCues.any { cue -> line.contains(cue) } }
                )
            }
        }
    }
}
