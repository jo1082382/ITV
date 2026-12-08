package com.example.itv.presentation.components

import com.example.itv.domain.reward.StreakProtectionSource
import com.example.itv.infrastructure.theme.SeasonThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItvFeedbackCopyTest {

    private fun containsEmojiOrSymbolDecoration(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val type = Character.getType(cp)
            val isEmojiBlock = cp in 0x1F300..0x1FAFF ||
                cp in 0x2600..0x27BF ||
                cp == 0x2B50 || // ⭐
                cp == 0x231B    // ⌛
            if (isEmojiBlock || type == Character.OTHER_SYMBOL.toInt()) {
                return true
            }
            i += Character.charCount(cp)
        }
        return false
    }

    @Test
    fun allFeedbackMessages_haveNoEmojisAndNoExclamationSpam() {
        val samples = listOf(
            ItvFeedbackCopy.bubbleEquipped("노란 포스트잇"),
            ItvFeedbackCopy.bubblePurchased("노란 포스트잇"),
            ItvFeedbackCopy.calendarThemeEquipped("봄빛 벚꽃 페이퍼"),
            ItvFeedbackCopy.calendarThemePurchased("봄빛 벚꽃 페이퍼"),
            ItvFeedbackCopy.seasonEquipped(SeasonThemeMode.SPRING),
            ItvFeedbackCopy.seasonEquipped(SeasonThemeMode.AUTO),
            ItvFeedbackCopy.seasonEquipped(SeasonThemeMode.OFF),
            ItvFeedbackCopy.seasonPurchased(SeasonThemeMode.WINTER, unlockedAutoSeasonBonus = false),
            ItvFeedbackCopy.seasonPurchased(SeasonThemeMode.WINTER, unlockedAutoSeasonBonus = true),
            ItvFeedbackCopy.stampStyleEquipped("따뜻한 먹물"),
            ItvFeedbackCopy.titleEquipped("아침 산책가"),
            ItvFeedbackCopy.profileFrameEquipped("벚꽃 화관"),
            ItvFeedbackCopy.dogChewPurchased(),
            ItvFeedbackCopy.dogChewAlreadyFull(),
            ItvFeedbackCopy.insufficientPoints(200),
            ItvFeedbackCopy.streakProtected(StreakProtectionSource.SHIELD, 7, 150),
            ItvFeedbackCopy.streakProtected(StreakProtectionSource.POINTS, 7, 150),
            ItvFeedbackCopy.streakProtectionUnavailable(),
            ItvFeedbackCopy.FACEDOWN_DETECTED_LOCK_FALLBACK,
            ItvFeedbackCopy.FACEDOWN_GUIDE_TOUCH,
            ItvFeedbackCopy.SLEEP_SOUND_STOPPED,
            ItvFeedbackCopy.SCREEN_COLOR_RESTORED,
        )

        samples.forEach { msg ->
            assertFalse("이모지 포함 금지: $msg", containsEmojiOrSymbolDecoration(msg))
            assertFalse("감탄부호 남발 금지: $msg", msg.contains('!'))
            assertFalse("딱딱한 피동/합쇼체 금지: $msg", msg.contains("되었습니다") || msg.contains("했습니다"))
        }
    }

    @Test
    fun seasonEquipped_handlesOffAndAutoNaturally() {
        assertTrue(ItvFeedbackCopy.seasonEquipped(SeasonThemeMode.OFF).contains("끄고"))
        assertTrue(ItvFeedbackCopy.seasonEquipped(SeasonThemeMode.AUTO).contains("계절에 맞춰"))
        assertTrue(ItvFeedbackCopy.seasonEquipped(SeasonThemeMode.SPRING).contains("봄 · 벚꽃"))
    }
}
