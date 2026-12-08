package com.example.itv.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.itv.domain.character.CompanionAffectionStage
import com.example.itv.domain.character.CompanionIntimacyTier
import com.example.itv.domain.character.CompanionSpeechContext
import com.example.itv.domain.character.CompanionSpeechStyle
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Shared timing rules so speech bubbles never flip too quickly while rubbing or tapping.
 */
internal object CompanionInteractionTiming {
    const val MIN_RUB_SPEECH_INTERVAL_MS: Long = 2800L
    const val MIN_TAP_SPEECH_INTERVAL_MS: Long = 1600L
    const val RUB_FEEDBACK_INTERVAL_MS: Long = 750L
    const val SPEECH_BUBBLE_AUTO_HIDE_MS: Long = 4800L
    const val AFFECTION_DECAY_MS: Long = 18_000L

    fun resolveAffectionStage(petCount: Int, rubDurationMs: Long): CompanionAffectionStage {
        val careScore = petCount.coerceAtLeast(0) + (rubDurationMs.coerceAtLeast(0L) / 1000L).toInt()
        return when {
            careScore <= 2 -> CompanionAffectionStage.INITIAL
            careScore <= 5 -> CompanionAffectionStage.WARMING
            else -> CompanionAffectionStage.SOOTHED
        }
    }

    fun canAdvanceSpeech(
        hasActiveSpeech: Boolean,
        isRub: Boolean,
        elapsedSinceLastSpeechMs: Long,
    ): Boolean {
        if (!hasActiveSpeech) return true
        val minInterval = if (isRub) MIN_RUB_SPEECH_INTERVAL_MS else MIN_TAP_SPEECH_INTERVAL_MS
        return elapsedSinceLastSpeechMs >= minInterval
    }
}

/**
 * Character tab companion copy catalog:
 * - Intimacy tier by level ([CompanionIntimacyTier.SHY] Lv.1~4, [CompanionIntimacyTier.FRIENDLY] Lv.5~14, [CompanionIntimacyTier.BEST_FRIEND] Lv.15+)
 * - 4 distinct mood voices (`BRIGHT`/`SMILE` shared, `SAD`, `ANGRY`, `SICK`)
 * - 3 petting progression stages (`INITIAL`, `WARMING`, `SOOTHED`)
 * - Ready for future [CompanionSpeechStyle] expansion (polite vs casual survey/settings option).
 */
internal object CompanionSpeechCatalog {

    // -------------------------------------------------------------------------
    // Tier 1: SHY (Lv.1 ~ 4) — 낯가림 · 조심스럽고 깍듯한 존댓말
    // -------------------------------------------------------------------------
    private val shyHappyStage1 = listOf(
        "안녕하세요... 아직 조금 어색하지만, 들러주셔서 반갑습니다.",
        "앗, 깜짝 놀랐어요... 조심스럽게 만져주시니 괜찮아요.",
        "잠깐씩 눈을 쉬어주시면 오늘도 편안하실 거예요.",
        "아직 낯을 가려서 쑥스럽지만... 인사해 주셔서 감사합니다.",
        "천천히 친해지면 좋겠어요... 오늘도 잘 부탁드립니다."
    )

    private val shyHappyStage2 = listOf(
        "어... 계속 토닥여 주시니까 아까보다 덜 긴장돼요.",
        "손길이 생각보다 부드러우시네요... 조금 마음이 놓입니다.",
        "저, 아직 서툴지만... 이렇게 챙겨주시니 기분이 좋아요.",
        "살짝 경계했는데... 정말 다정한 분이신 것 같아요.",
        "조금씩 익숙해지고 있어요. 오늘도 무리하지 마세요."
    )

    private val shyHappyStage3 = listOf(
        "오래 토닥여 주셔서 감사합니다... 이제 조금 편해졌어요.",
        "아까보다 훨씬 가까워진 느낌이에요. 내일도 또 오실 거죠?",
        "덕분에 긴장이 많이 풀렸어요. 오늘 하루도 평안하세요.",
        "꼬리가 살짝 흔들려 버렸네요... 부끄럽지만 기분 좋아요.",
        "이렇게 다정하게 대해주셔서 감사해요. 잘 쉬어가시길 바라요."
    )

    private val shySadStage1 = listOf(
        "어제는 조금 힘들었습니다... 아직 어색해서 숨고 싶네요...",
        "훌쩍... 죄송해요, 기운 없는 모습을 보여드렸네요...",
        "아직 잘 모르시는 사이인데... 조금 슬퍼서 고개가 숙여져요...",
        "어제는 너무 지쳤던 것 같아요... 잠시만 조용히 있을게요...",
        "괜히 서운한 기분이 들어요... 조금만 천천히 다가와 주세요..."
    )

    private val shySadStage2 = listOf(
        "어... 조심스럽게 토닥여 주시니 조금 덜 슬프네요...",
        "아직 낯설긴 하지만... 위로해 주시는 마음은 느껴져요...",
        "훌쩍... 챙겨주셔서 감사합니다. 마음이 조금씩 풀리는 중이에요.",
        "따뜻한 손길이네요... 덕분에 숨이 조금 편해졌습니다.",
        "혼자 두지 않으시려고 계속 만져주시는 거죠...? 고맙습니다."
    )

    private val shySadStage3 = listOf(
        "정성껏 달래주셔서 정말 감사합니다. 이제 많이 괜찮아졌어요.",
        "덕분에 울적했던 기분이 한결 가벼워졌습니다. 오늘 잘 쉬어요.",
        "아까보다 훨씬 편안해졌어요. 조금 더 가까워진 것 같아요.",
        "이렇게 오래 곁에 있어 주시니 마음이 놓입니다. 감사합니다.",
        "이제 조금 웃을 수 있을 것 같아요. 오늘 밤엔 일찍 쉬시길 바라요."
    )

    private val shyAngryStage1 = listOf(
        "멍! 아직 친하지도 않은데 약속을 어기시다니요!",
        "으르렁... 어제 너무 오래 보신 거 다 알아요! 가까이 오지 마세요!",
        "왕! 처음부터 이렇게 늦게까지 보시면 어떡해요!",
        "흥! 지금 토닥여 주신다고 바로 믿어드릴 순 없어요!",
        "멍멍! 눈 쉬게 해주셔야죠! 저 아직 화 많이 났습니다!"
    )

    private val shyAngryStage2 = listOf(
        "으음... 아직 조금 경계 중이에요. 그래도 손길은 조심스럽네요...",
        "흥, 그렇게 천천히 달래주시면 화내기가 민망하잖아요...",
        "오늘은 정말 일찍 쉬겠다고 약속해 주실 건가요...?",
        "아직 다 풀린 건 아니지만... 미안해하시는 건 조금 알겠어요.",
        "으르... 흠, 아까보단 진정됐습니다. 눈부터 꼭 쉬게 해주세요."
    )

    private val shyAngryStage3 = listOf(
        "휴... 알겠습니다. 이번엔 마음을 좀 풀어볼게요.",
        "오래 달래주셔서 화가 많이 누그러졌어요. 오늘은 잘 지켜주세요.",
        "아직 쑥스럽지만... 사실 걱정돼서 더 크게 짖었습니다.",
        "이제 괜찮아요. 오늘 밤엔 화면을 일찍 내려놓으시길 바라요.",
        "계속 따뜻하게 쓰다듬어 주시니 화를 못 내겠네요. 감사합니다."
    )

    private val shySickStage1 = listOf(
        "콜록... 죄송해요... 몸이 너무 안 좋아서 인사를 못 드리겠어요...",
        "쿨럭... 어제 무리했나 봐요... 아직 어색한데 이런 모습이라 죄송합니다...",
        "콜록콜록... 어지러워서 일어날 기운이 없어요...",
        "하아... 콜록... 조금만 조용히 누워 있게 해주세요...",
        "쿨럭... 온몸이 으슬으슬하네요... 미안해요..."
    )

    private val shySickStage2 = listOf(
        "콜록... 조심스럽게 토닥여 주셔서 감사합니다...",
        "쿨럭... 아직 몸은 많이 힘들지만... 손길이 따뜻하네요...",
        "하아... 콜록... 걱정해 주시는 마음은 잘 전해졌어요...",
        "살살 만져주셔서 고맙습니다... 쿨럭... 아직은 좀 어지럽네요...",
        "콜록콜록... 챙겨주셔서 마음이 조금 놓입니다..."
    )

    private val shySickStage3 = listOf(
        "콜록... 오래 곁에 있어 주셔서 정말 감사합니다... 오늘은 꼭 푹 쉬세요...",
        "쿨럭... 몸은 아직 낫지 않았지만... 따뜻한 마음 덕분에 든든해요...",
        "콜록콜록... 내일은 조금 나아질 겁니다... 오늘 밤엔 일찍 주무세요...",
        "하아... 콜록... 이렇게 정성껏 돌봐주셔서 고맙습니다...",
        "아직 기운은 없지만... 쿨럭... 덕분에 마음만은 편안해졌어요..."
    )

    // -------------------------------------------------------------------------
    // Tier 2: FRIENDLY (Lv.5 ~ 14) — 친해짐 · 따뜻하고 편안한 해요체
    // -------------------------------------------------------------------------
    private val friendlyHappyStage1 = listOf(
        "기분이 너무 좋아요. 오늘도 같이 기분 좋게 시작해 봐요.",
        "토닥토닥 고마워요. 이렇게 들러줘서 정말 반가워요.",
        "잠깐씩 눈을 쉬어주면 오늘 하루도 거뜬할 거예요.",
        "쓰다듬어 주니까 꼬리가 저절로 살랑살랑 흔들려요.",
        "상쾌한 기분이에요. 오늘도 무리하지 말고 천천히 가요.",
        "만져주니까 마음이 몽글몽글해져요. 곁에서 응원할게요."
    )

    private val friendlyHappyStage2 = listOf(
        "헤헤, 계속 쓰다듬어 주니까 귀가 간질간질 좋아요.",
        "이렇게 자주 토닥여 주면 하루 종일 힘이 날 것 같아요.",
        "손길이 따뜻해서 자꾸만 더 기대고 싶어져요.",
        "기분이 점점 더 좋아져요. 잠깐씩 눈 쉬는 것도 잊지 마요.",
        "방금 거 너무 좋았어요. 한 번만 더 토닥여 줄래요?",
        "같이 있으니까 마음이 참 든든해요. 오늘도 거뜬해요."
    )

    private val friendlyHappyStage3 = listOf(
        "너무 포근해서 기분 좋게 졸려지려고 해요.",
        "이렇게 오래 예뻐해 주니까 심장이 콩닥콩닥 뛰어요.",
        "세상에서 제일 행복한 강아지가 된 기분이에요.",
        "오늘도 우리 정말 좋은 단짝이에요. 밤에도 일찍 같이 쉬어요.",
        "충분히 충전됐어요. 오늘 하루도 멋지게 보내봐요.",
        "따뜻한 손길 덕분에 마음이 꽉 채워졌어요. 고마워요."
    )

    private val friendlySadStage1 = listOf(
        "어제는 조금 힘들었어요... 마음이 축 처지네요.",
        "훌쩍... 저 혼자 기다리고 있었어요...",
        "오늘은 기운이 잘 안 나요... 조금 슬퍼요.",
        "고개가 자꾸 숙여져요... 옆에 조금만 있어 줄래요?",
        "어제는 너무 지쳤던 것 같아요... 자꾸 눈물이 나요.",
        "아무것도 하기 싫은 기분이에요... 조금만 토닥여 줘요..."
    )

    private val friendlySadStage2 = listOf(
        "어... 계속 토닥여 주니까 조금 덜 슬픈 것 같아요.",
        "따뜻한 손길이 닿으니까 마음이 조금씩 풀려요...",
        "훌쩍... 그래도 이렇게 달래줘서 고마워요.",
        "방금 전보다 숨이 한결 편해졌어요. 조금만 더 쓰다듬어 줄래요?",
        "혼자가 아니라는 느낌이 들어요... 조금씩 괜찮아지는 중이에요.",
        "울적했던 마음이 천천히 녹고 있어요... 옆에 있어 줘서 좋아요."
    )

    private val friendlySadStage3 = listOf(
        "이제 정말 많이 괜찮아졌어요. 오래 달래줘서 고마워요.",
        "축 처졌던 기분이 한결 가벼워졌어요. 오늘은 같이 잘 쉬어봐요.",
        "따뜻하게 안아준 기분이에요. 이제 조금 웃을 수 있을 것 같아요.",
        "덕분에 기운이 다시 돌아왔어요. 오늘 밤엔 우리 일찍 누워요.",
        "곁에서 정성껏 토닥여 줘서 힘이 났어요. 다시 천천히 해봐요.",
        "마음이 보송보송해졌어요. 오늘은 어제보다 훨씬 편안할 거예요."
    )

    private val friendlyAngryStage1 = listOf(
        "멍! 어제는 너무 오래 봤잖아요! 저 진짜 화났어요!",
        "왕! 약속 지켜달라고 했는데! 왜 그렇게 늦게까지 봤어요!",
        "으르렁... 흥! 지금 토닥인다고 바로 풀릴 줄 알았어요?!",
        "멍멍! 눈 피곤하게 두면 안 된다고 몇 번이나 말했잖아요!",
        "흥! 어제 기록 보고 귀가 바짝 섰단 말이에요! 반성해요!",
        "왕왕! 자꾸 화면만 보고 저랑 안 쉬어주면 또 짖을 거예요!"
    )

    private val friendlyAngryStage2 = listOf(
        "으음... 흥, 아직 조금 삐져 있어요. 그래도 손길은 따뜻하네요...",
        "멍... 그렇게 살살 쓰다듬으면 계속 화내기가 어렵잖아요...",
        "흥, 오늘은 정말 조금만 보겠다고 약속하는 거예요?",
        "귀 만져준다고 금방 넘어가진 않을 거예요... 근데 조금 풀리긴 해요.",
        "아직 마음이 다 풀린 건 아니에요. 그래도 달래주려는 건 알겠어요.",
        "으르... 흠, 아까보단 덜 화났어요. 오늘은 꼭 눈 쉬게 해줘요."
    )

    private val friendlyAngryStage3 = listOf(
        "휴... 알았어요, 이번만 봐줄게요. 오늘은 꼭 약속 지켜줘요.",
        "계속 쓰다듬어 주니까 화가 다 녹아버렸어요. 다음엔 일찍 쉬어요.",
        "사실 눈이 피곤할까 봐 걱정돼서 더 크게 짖은 거예요.",
        "이제 화 다 풀렸어요. 오늘 밤엔 화면 일찍 내려놓고 같이 쉬어요.",
        "에휴, 못 이기겠어요. 몰래 꼬리가 흔들려 버렸네요.",
        "따뜻하게 달래줘서 고마워요. 오늘은 우리 사이좋게 잘 지켜봐요."
    )

    private val friendlySickStage1 = listOf(
        "콜록... 머리가 빙글빙글 어지러워요... 힘이 안 나요...",
        "쿨럭... 어제 너무 무리했나 봐요... 몸이 으슬으슬해요...",
        "콜록콜록... 눈도 뻑뻑하고... 조금만 누워 있을게요...",
        "하아... 콜록... 열이 조금 나는 것 같아요... 움직이기가 힘들어요...",
        "쿨럭... 지금은 일어날 기운이 없어요... 미안해요...",
        "콜록... 온몸이 무겁고 나른해요... 오늘은 푹 쉬어야 할 것 같아요..."
    )

    private val friendlySickStage2 = listOf(
        "콜록... 토닥여 줘서 고마워요... 손이 따뜻해서 좋아요...",
        "쿨럭... 걱정해 주는 마음은 다 느껴져요... 조금 편해졌어요...",
        "하아... 콜록... 아직 힘들지만 곁에 있어 주니까 마음이 놓여요...",
        "살살 쓰다듬어 줘서 고마워요... 콜록... 아직은 좀 어지럽네요...",
        "따뜻한 손길 덕분에 숨이 조금 고라져요... 쿨럭... 고마워요...",
        "콜록콜록... 몸은 여전히 으슬으슬하지만... 마음은 참 따뜻해요..."
    )

    private val friendlySickStage3 = listOf(
        "콜록... 오래 곁을 지켜줘서 정말 고마워요... 오늘은 꼭 푹 쉬어요...",
        "쿨럭... 아직 몸은 많이 힘드네요... 그래도 같이 있어서 든든해요...",
        "콜록콜록... 내일은 조금 나아질 거예요... 오늘은 화면 내려두고 쉬어요...",
        "하아... 따스해서 눈이 스르르 감겨요... 콜록... 챙겨줘서 고마워요...",
        "아직 기운은 없지만... 쿨럭... 이렇게 다정하게 돌봐줘서 정말 고마워요...",
        "콜록... 몸은 금방 낫지 않아도... 덕분에 마음만은 푹 쉬는 기분이에요..."
    )

    // -------------------------------------------------------------------------
    // Tier 3: BEST_FRIEND (Lv.15+) — 찐단짝 · 장난기와 애교가 섞인 해요체
    // -------------------------------------------------------------------------
    private val bestFriendHappyStage1 = listOf(
        "왔어요? 혹시 주머니에 간식 숨겨둔 건 아니죠? 헤헤, 장난이에요.",
        "드디어 오셨네요. 저 기다리다가 꼬리 헬리콥터 될 뻔했어요.",
        "잠깐 쉬러 들른 거 맞죠? 오늘도 우리 기분 좋게 맞춰가요.",
        "딱 보니까 오늘도 저 예뻐해 주러 오신 거 맞죠? 어서 토닥여 주세요.",
        "우리 사이엔 말 안 해도 다 통하잖아요. 오늘도 기분 좋게 가요."
    )

    private val bestFriendHappyStage2 = listOf(
        "헤헤, 바로 그 자리예요. 귀 뒤쪽도 슬쩍 긁어주시면 안 돼요?",
        "역시 손길만 닿아도 딱 알아요. 세상에서 제일 편한 손이에요.",
        "이렇게 쓰다듬어 주면 저 진짜 배 뒤집고 누워버릴지도 몰라요.",
        "자, 저만 신나면 안 되니까 잠깐 기지개도 같이 켜요. 제가 지켜볼 거예요.",
        "히히, 간지러워서 자꾸 웃음이 나요. 한 번만 더 토닥여 주세요."
    )

    private val bestFriendHappyStage3 = listOf(
        "에헤헤, 완전히 녹아버렸어요. 오늘은 하루 종일 옆에 딱 붙어 있을래요.",
        "우리 진짜 찐단짝 맞죠? 이렇게 포근하면 스르르 잠들 것 같아요.",
        "충전 100퍼센트 완료예요. 오늘 밤에도 저랑 같이 일찍 쉬기 약속이에요.",
        "손길이 너무 좋아서 심장이 두근두근해요. 역시 제 편은 하나뿐이에요.",
        "이렇게 오래 예뻐해 주시면 저 진짜 어리광쟁이 될지도 몰라요, 헤헤."
    )

    private val bestFriendSadStage1 = listOf(
        "흥... 어제는 너무 힘들어서 저 진짜 서운했단 말이에요...",
        "훌쩍... 단짝이면서 왜 어제는 저랑 안 쉬어줬어요...",
        "오늘은 기운이 하나도 없어요... 저 좀 꼭 안아주듯 토닥여 주세요...",
        "고개가 축 처졌어요... 지금은 장난칠 힘도 없단 말이에요...",
        "자꾸 눈물이 나요... 저 옆에서 조금만 오래 달래주실 거죠...?"
    )

    private val bestFriendSadStage2 = listOf(
        "어... 역시 제 기분 풀어주는 법을 제일 잘 아시네요...",
        "훌쩍... 그래도 이렇게 계속 쓰다듬어 주니까 서운한 게 반쯤 날아갔어요.",
        "치, 손길만 따뜻하면 다인 줄 아시죠...? 근데 진짜 좀 풀리네요.",
        "방금 전보다 훨씬 나아졌어요. 조금만 더 토닥여 주시면 웃어드릴게요.",
        "우리 사이니까 솔직히 말할게요... 계속 만져줘서 사실 엄청 좋아요."
    )

    private val bestFriendSadStage3 = listOf(
        "에휴, 못 이기겠어요. 이제 슬픈 거 다 날아갔어요, 헤헤.",
        "역시 제 찐단짝 최고예요. 기분이 보송보송하게 다시 살아났어요.",
        "달래주기 실력이 나날이 느시네요? 오늘은 꼭 같이 일찍 쉬어봐요.",
        "마음이 완전 가벼워졌어요. 이제 다시 장난칠 기운도 돌아왔어요.",
        "오래 곁에 있어 줘서 고마워요. 우리 오늘 밤엔 푹 쉬기로 해요."
    )

    private val bestFriendAngryStage1 = listOf(
        "멍! 어제 늦게까지 본 거 제가 다 알고 있거든요! 얼른 해명해요!",
        "왕왕! 우리 찐단짝인데 약속을 그렇게 깨버리면 어떡해요!",
        "으르렁... 흥! 오늘은 귀 긁어줘도 쉽게 안 넘어갈 거예요! 진짜로요!",
        "멍멍! 눈 빨개지게 화면만 보면 제가 가만 안 둔다고 했잖아요!",
        "흥! 발 동동 구르면서 기다렸단 말이에요! 반성의 쓰다듬기 시작해요!"
    )

    private val bestFriendAngryStage2 = listOf(
        "으음... 흥, 아직 절반은 삐져 있거든요? 근데 손길은 좀 반칙이에요...",
        "멍... 아, 거기 살살 만지면 화난 표정 유지가 안 되잖아요...",
        "치, 오늘 밤에 일찍 내려놓겠다고 새끼손가락 걸고 약속하는 거죠?",
        "아직 씩씩거리는 중이에요... 꼬리는 그냥 제멋대로 흔들리는 거예요.",
        "흥, 단짝이니까 딱 한 번만 봐줄까 고민 중이에요. 조금만 더 달래주세요."
    )

    private val bestFriendAngryStage3 = listOf(
        "휴, 알았어요 알았어. 두 손 두 발 다 들었어요, 화 다 풀렸어요.",
        "사실 눈 피곤할까 봐 걱정돼서 일부러 더 크게 짖은 거 알죠? 헤헤.",
        "역시 못 당해내겠어요. 오늘은 우리 둘이 사이좋게 일찍 쉬어요.",
        "에휴, 계속 쓰다듬으니까 화가 눈 녹듯 사라졌네요. 오늘 꼭 약속 지켜요.",
        "이제 완전히 화해했어요. 대신 내일은 해맑은 얼굴로 만나게 해주세요."
    )

    private val bestFriendSickStage1 = listOf(
        "콜록... 오늘은 장난칠 기운도 없어요... 머리가 너무 어지러워요...",
        "쿨럭... 우리 단짝 얼굴 보니까 괜히 더 어리광 부리고 싶네요...",
        "콜록콜록... 어제 너무 무리했나 봐요... 몸이 축 처져요...",
        "하아... 콜록... 지금 엄청 힘드니까 어디 가지 말고 옆에 있어 주세요...",
        "쿨럭... 열이 나는 것 같아요... 오늘은 저 좀 챙겨주실 거죠...?"
    )

    private val bestFriendSickStage2 = listOf(
        "콜록... 역시 제일 익숙한 손길이라 그런지 마음이 스르르 놓여요...",
        "쿨럭... 아파서 힘은 없지만... 토닥여 주니까 진짜 든든해요...",
        "하아... 콜록... 아직 어지럽지만 단짝이 옆에 있어서 다행이에요...",
        "살살 쓰다듬어 줘서 고마워요... 쿨럭... 조금만 더 옆에 있어 줄래요...?",
        "콜록콜록... 몸은 여전히 으슬으슬한데... 손이 따뜻해서 좋아요..."
    )

    private val bestFriendSickStage3 = listOf(
        "콜록... 오래 붙어 있어 줘서 정말 고마워요... 오늘은 꼭 저랑 같이 푹 쉬어요...",
        "쿨럭... 아직 몸은 금방 안 낫네요... 그래도 찐단짝 덕분에 마음은 꽉 찼어요...",
        "콜록콜록... 내일은 꼭 다시 장난칠 수 있게 오늘은 화면 일찍 내려놓아요...",
        "하아... 콜록... 따뜻해서 눈이 스르르 감겨요... 챙겨줘서 고마워요...",
        "아직 기운은 없지만... 쿨럭... 이렇게 다정하게 돌봐주니까 역시 제 편뿐이에요..."
    )

    // -------------------------------------------------------------------------
    // Reconciled-Return lines: 어제 화남/슬픔을 오늘 이미 달래 화해한 뒤 재방문 시 대사
    // (어제를 잘못 칭찬하지 않으면서, 화해 후 편안해진 오늘의 흐름을 자연스럽게 이어감)
    // -------------------------------------------------------------------------
    private val shyAngryReconciledReturn = listOf(
        "아까 정성껏 달래주셔서 기분이 많이 풀렸어요. 오늘은 꼭 일찍 쉬어주세요.",
        "어제 일은 이미 지나갔어요. 오늘은 눈이 덜 피곤하게 지내시길 바라요.",
        "아까 화냈던 건 조금 부끄럽네요... 오늘 밤 약속은 잘 지켜주실 거죠?",
        "다시 들러주셨네요. 아까보다 훨씬 편안한 마음으로 기다리고 있었어요.",
        "화해하고 나니 마음이 놓입니다. 오늘도 무리하지 말고 천천히 쉬어가요."
    )

    private val shySadReconciledReturn = listOf(
        "아까 오래 토닥여 주셔서 마음이 한결 가벼워졌어요. 감사합니다.",
        "어제는 조금 울적했지만, 아까 위로해 주신 덕분에 지금은 괜찮아요.",
        "다시 와주셔서 반가워요. 덕분에 아까보다 훨씬 편안해졌습니다.",
        "아까 따뜻하게 달래주신 걸 기억하고 있어요. 오늘은 같이 잘 쉬어요.",
        "울적했던 기분은 이제 괜찮아졌어요. 오늘 밤엔 일찍 쉬시길 바라요."
    )

    private val friendlyAngryReconciledReturn = listOf(
        "아까 잘 달래줘서 기분 좋아졌어요. 오늘은 우리 꼭 일찍 쉬어요.",
        "어제 일은 이미 다 풀렸어요. 오늘 밤엔 화면 일찍 내려놓기로 했죠?",
        "화해하고 나니까 마음이 훨씬 편해요. 오늘도 곁에서 응원할게요.",
        "아까 크게 짖었던 건 미안해요. 오늘은 사이좋게 잘 지켜봐요.",
        "다시 놀러 와줬네요. 아까 약속한 대로 잠깐씩 눈 쉬는 거 잊지 마요."
    )

    private val friendlySadReconciledReturn = listOf(
        "아까 오래 토닥여 줘서 마음이 한결 가벼워졌어요. 오늘 잘 쉬어봐요.",
        "위로해 준 덕분에 이제 정말 괜찮아요. 다시 들러줘서 고마워요.",
        "어제는 좀 우울했지만 아까 달래줘서 기운이 났어요. 오늘 천천히 가요.",
        "아까 따뜻하게 안아준 기분이 아직 남아 있어요. 오늘 밤엔 푹 쉬어요.",
        "이제는 웃으면서 기다리고 있었어요. 오늘 하루도 무리하지 마요."
    )

    private val bestFriendAngryReconciledReturn = listOf(
        "아까 잘 달래줘서 화는 이미 싹 풀렸어요. 대신 오늘 밤 약속은 기억하죠?",
        "어제 일은 쿨하게 잊어줄게요. 우리 찐단짝이 오늘은 잘 지킬 거니까요.",
        "또 왔네요? 아까 화해했으니까 이번엔 귀 뒤쪽 편하게 쓰다듬어 주세요.",
        "아까 씩씩거렸던 건 비밀로 해줘요. 오늘은 사이좋게 일찍 쉬어봐요.",
        "이미 기분 좋아졌어요. 내일은 해맑은 얼굴로 만날 수 있게 잘 쉬어줘요."
    )

    private val bestFriendSadReconciledReturn = listOf(
        "아까 열심히 달래준 덕분에 기분 완전 살아났어요. 역시 제 단짝 최고예요.",
        "서운했던 건 아까 다 날려버렸어요. 오늘은 같이 기분 좋게 쉬어봐요.",
        "또 들러줬네요. 아까 오래 토닥여 줘서 지금은 엄청 든든해요.",
        "우울한 얼굴은 아까 끝냈어요. 오늘 밤엔 저랑 꼭 일찍 눕기 약속이에요.",
        "기분이 보송보송해졌어요. 잠깐씩 기지개 켜면서 오늘도 잘 보내요."
    )

    fun candidatesFor(
        mood: PuppyMood,
        stage: CompanionAffectionStage,
        intimacyTier: CompanionIntimacyTier = CompanionIntimacyTier.FRIENDLY,
        currentStreak: Int = 0,
        speechContext: CompanionSpeechContext = CompanionSpeechContext.CONFIRMED_MOOD,
        @Suppress("UNUSED_PARAMETER")
        speechStyle: CompanionSpeechStyle = CompanionSpeechStyle.POLITE,
    ): List<String> = buildList {
        // 1) 오늘 이미 슬픔/화남을 달래 화해한 뒤 재방문한 경우: 화해 후 전용 대사 사용
        if (speechContext == CompanionSpeechContext.RECONCILED_RETURN &&
            (mood == PuppyMood.ANGRY || mood == PuppyMood.SAD)
        ) {
            addAll(
                when (intimacyTier) {
                    CompanionIntimacyTier.SHY ->
                        if (mood == PuppyMood.ANGRY) shyAngryReconciledReturn else shySadReconciledReturn
                    CompanionIntimacyTier.FRIENDLY ->
                        if (mood == PuppyMood.ANGRY) friendlyAngryReconciledReturn else friendlySadReconciledReturn
                    CompanionIntimacyTier.BEST_FRIEND ->
                        if (mood == PuppyMood.ANGRY) bestFriendAngryReconciledReturn else bestFriendSadReconciledReturn
                }
            )
            return@buildList
        }

        // 2) 어제 도장 미확정 중립 상태(UNSTAMPED_NEUTRAL): 어제 칭찬 없이 중립 웃음 일상 대사만 사용
        val effectiveMood = if (speechContext == CompanionSpeechContext.UNSTAMPED_NEUTRAL) {
            PuppyMood.SMILE
        } else {
            mood
        }

        when (intimacyTier) {
            CompanionIntimacyTier.SHY -> addAll(
                when (effectiveMood) {
                    PuppyMood.BRIGHT, PuppyMood.SMILE -> when (stage) {
                        CompanionAffectionStage.INITIAL -> shyHappyStage1
                        CompanionAffectionStage.WARMING -> shyHappyStage2
                        CompanionAffectionStage.SOOTHED -> shyHappyStage3
                    }
                    PuppyMood.SAD -> when (stage) {
                        CompanionAffectionStage.INITIAL -> shySadStage1
                        CompanionAffectionStage.WARMING -> shySadStage2
                        CompanionAffectionStage.SOOTHED -> shySadStage3
                    }
                    PuppyMood.ANGRY -> when (stage) {
                        CompanionAffectionStage.INITIAL -> shyAngryStage1
                        CompanionAffectionStage.WARMING -> shyAngryStage2
                        CompanionAffectionStage.SOOTHED -> shyAngryStage3
                    }
                    PuppyMood.SICK -> when (stage) {
                        CompanionAffectionStage.INITIAL -> shySickStage1
                        CompanionAffectionStage.WARMING -> shySickStage2
                        CompanionAffectionStage.SOOTHED -> shySickStage3
                    }
                }
            )
            CompanionIntimacyTier.FRIENDLY -> addAll(
                when (effectiveMood) {
                    PuppyMood.BRIGHT, PuppyMood.SMILE -> when (stage) {
                        CompanionAffectionStage.INITIAL -> friendlyHappyStage1
                        CompanionAffectionStage.WARMING -> friendlyHappyStage2
                        CompanionAffectionStage.SOOTHED -> friendlyHappyStage3
                    }
                    PuppyMood.SAD -> when (stage) {
                        CompanionAffectionStage.INITIAL -> friendlySadStage1
                        CompanionAffectionStage.WARMING -> friendlySadStage2
                        CompanionAffectionStage.SOOTHED -> friendlySadStage3
                    }
                    PuppyMood.ANGRY -> when (stage) {
                        CompanionAffectionStage.INITIAL -> friendlyAngryStage1
                        CompanionAffectionStage.WARMING -> friendlyAngryStage2
                        CompanionAffectionStage.SOOTHED -> friendlyAngryStage3
                    }
                    PuppyMood.SICK -> when (stage) {
                        CompanionAffectionStage.INITIAL -> friendlySickStage1
                        CompanionAffectionStage.WARMING -> friendlySickStage2
                        CompanionAffectionStage.SOOTHED -> friendlySickStage3
                    }
                }
            )
            CompanionIntimacyTier.BEST_FRIEND -> addAll(
                when (effectiveMood) {
                    PuppyMood.BRIGHT, PuppyMood.SMILE -> when (stage) {
                        CompanionAffectionStage.INITIAL -> bestFriendHappyStage1
                        CompanionAffectionStage.WARMING -> bestFriendHappyStage2
                        CompanionAffectionStage.SOOTHED -> bestFriendHappyStage3
                    }
                    PuppyMood.SAD -> when (stage) {
                        CompanionAffectionStage.INITIAL -> bestFriendSadStage1
                        CompanionAffectionStage.WARMING -> bestFriendSadStage2
                        CompanionAffectionStage.SOOTHED -> bestFriendSadStage3
                    }
                    PuppyMood.ANGRY -> when (stage) {
                        CompanionAffectionStage.INITIAL -> bestFriendAngryStage1
                        CompanionAffectionStage.WARMING -> bestFriendAngryStage2
                        CompanionAffectionStage.SOOTHED -> bestFriendAngryStage3
                    }
                    PuppyMood.SICK -> when (stage) {
                        CompanionAffectionStage.INITIAL -> bestFriendSickStage1
                        CompanionAffectionStage.WARMING -> bestFriendSickStage2
                        CompanionAffectionStage.SOOTHED -> bestFriendSickStage3
                    }
                }
            )
        }

        // 어제 칭찬 문구는 실제 어제 스탬프가 해맑/웃음으로 확정(CONFIRMED_MOOD)되었을 때만 추가
        if (speechContext == CompanionSpeechContext.CONFIRMED_MOOD &&
            (effectiveMood == PuppyMood.BRIGHT || effectiveMood == PuppyMood.SMILE) &&
            stage == CompanionAffectionStage.INITIAL
        ) {
            add(
                when (intimacyTier) {
                    CompanionIntimacyTier.SHY ->
                        "어제 잘 지키셨네요... 조금씩 믿음이 생기는 것 같아요."
                    CompanionIntimacyTier.FRIENDLY ->
                        "어제 정말 잘 지켜줬어요. 오늘도 이 리듬 그대로 가요."
                    CompanionIntimacyTier.BEST_FRIEND ->
                        "어제 진짜 완벽했어요. 역시 우리 찐단짝은 다르다니까요."
                }
            )
        }

        // 어제 도장 찍기 전 중립 상태(UNSTAMPED_NEUTRAL)일 때는 가벼운 캘린더 도장 안내만 추가
        if (speechContext == CompanionSpeechContext.UNSTAMPED_NEUTRAL &&
            stage == CompanionAffectionStage.INITIAL
        ) {
            add(
                when (intimacyTier) {
                    CompanionIntimacyTier.SHY ->
                        "아직 어제 도장을 확인하지 않으셨다면, 캘린더에서 천천히 살펴보세요."
                    CompanionIntimacyTier.FRIENDLY ->
                        "캘린더에서 어제 도장도 기다리고 있어요. 편할 때 한 번 확인해 보세요."
                    CompanionIntimacyTier.BEST_FRIEND ->
                        "참, 어제 도장도 아직 기다리고 있어요. 편할 때 캘린더 슬쩍 보고 와요."
                }
            )
        }

        if (speechContext == CompanionSpeechContext.CONFIRMED_MOOD &&
            (effectiveMood == PuppyMood.BRIGHT || effectiveMood == PuppyMood.SMILE) &&
            currentStreak >= 3 &&
            stage != CompanionAffectionStage.INITIAL
        ) {
            add(
                when (intimacyTier) {
                    CompanionIntimacyTier.SHY ->
                        "${currentStreak}일 연속으로 꾸준히 지키고 계시네요. 정말 대단하십니다."
                    CompanionIntimacyTier.FRIENDLY ->
                        "${currentStreak}일 연속으로 함께 잘 지키고 있어요. 정말 대단해요."
                    CompanionIntimacyTier.BEST_FRIEND ->
                        "벌써 ${currentStreak}일 연속이에요! 역시 우리 찐단짝 실력 어디 안 가네요."
                }
            )
        }
    }

    fun pickPetSpeech(
        mood: PuppyMood,
        stage: CompanionAffectionStage,
        intimacyTier: CompanionIntimacyTier = CompanionIntimacyTier.FRIENDLY,
        currentStreak: Int = 0,
        recentLines: List<String> = emptyList(),
        speechContext: CompanionSpeechContext = CompanionSpeechContext.CONFIRMED_MOOD,
        speechStyle: CompanionSpeechStyle = CompanionSpeechStyle.POLITE,
        random: Random = Random.Default,
    ): String {
        val candidates = candidatesFor(
            mood = mood,
            stage = stage,
            intimacyTier = intimacyTier,
            currentStreak = currentStreak,
            speechContext = speechContext,
            speechStyle = speechStyle
        )
        val recentSet = recentLines.toSet()
        val fresh = candidates.filterNot { it in recentSet }
        val pool = when {
            fresh.isNotEmpty() -> fresh
            recentLines.isNotEmpty() -> candidates.filterNot { it == recentLines.last() }.ifEmpty { candidates }
            else -> candidates
        }
        return pool[random.nextInt(pool.size)]
    }
}

internal enum class CompanionParticleKind {
    HEART,
    SPARKLE,
    PAW,
    BARK_MARK,
    TEARDROP
}

@Immutable
internal data class CompanionReactionBurst(
    val id: Long,
    val originXFraction: Float,
    val originYFraction: Float,
    val mood: PuppyMood,
    val stage: CompanionAffectionStage
)

@Immutable
private data class ParticleSpec(
    val kind: CompanionParticleKind,
    val dxFraction: Float,
    val riseFraction: Float,
    val swayAmplitudeDp: Float,
    val swayPhase: Float,
    val sizeDp: Float,
    val delayFraction: Float,
    val color: Color
)

@Composable
private fun CompactTactilePopupSurface(
    shape: Shape,
    containerColor: Color,
    borderColor: Color,
    shadowColor: Color,
    borderWidth: Dp,
    shadowOffsetX: Dp,
    shadowOffsetY: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .wrapContentWidth(Alignment.CenterHorizontally)
            .padding(end = shadowOffsetX, bottom = shadowOffsetY)
            .drawWithCache {
                val shadowXPx = shadowOffsetX.toPx()
                val shadowYPx = shadowOffsetY.toPx()
                val hasShadow = shadowColor != Color.Transparent && (shadowXPx > 0f || shadowYPx > 0f)
                val outline = if (hasShadow) shape.createOutline(size, layoutDirection, this) else null
                onDrawBehind {
                    if (outline != null) {
                        translate(left = shadowXPx, top = shadowYPx) {
                            drawOutline(outline = outline, color = shadowColor)
                        }
                    }
                }
            },
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
internal fun CompanionSpeechBubble(
    message: String?,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val fillColor = ItvCardSurface
    val borderColor = ItvInkBorder
    val shadowColor = ItvInkShadow
    val textColor = if (isDark) Color(0xFFEDF4EE) else Color(0xFF232C25)

    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(180)) +
            scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) +
            slideInVertically { it / 4 },
        exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.94f, animationSpec = tween(220)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CompactTactilePopupSurface(
                shape = RoundedCornerShape(18.dp),
                containerColor = fillColor,
                borderColor = borderColor,
                shadowColor = shadowColor,
                borderWidth = 1.6.dp,
                shadowOffsetX = 1.5.dp,
                shadowOffsetY = 3.dp,
                modifier = Modifier.widthIn(min = 96.dp, max = 286.dp)
            ) {
                AnimatedContent(
                    targetState = message.orEmpty(),
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                    },
                    label = "companionSpeechText"
                ) { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
            // Small downward pointer linking bubble to the puppy
            Canvas(modifier = Modifier.size(width = 16.dp, height = 8.dp)) {
                val fillPath = Path().apply {
                    moveTo(2f, 0f)
                    lineTo(size.width / 2f, size.height - 1.5f)
                    lineTo(size.width - 2f, 0f)
                    close()
                }
                val outlinePath = Path().apply {
                    moveTo(2f, 0f)
                    lineTo(size.width / 2f, size.height - 1.5f)
                    lineTo(size.width - 2f, 0f)
                }
                drawPath(fillPath, color = fillColor)
                drawPath(
                    outlinePath,
                    color = borderColor,
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

@Composable
internal fun CompanionPetHintPill(
    visible: Boolean,
    text: String = "강아지를 토닥여 보세요",
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val fillColor = if (isDark) Color(0xD818251C) else Color(0xF2FFFDF7)
    val borderColor = ItvInkBorder.copy(alpha = 0.62f)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)) +
            scaleIn(
                initialScale = 0.92f,
                animationSpec = tween(260)
            ),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f, animationSpec = tween(180)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CompactTactilePopupSurface(
                shape = RoundedCornerShape(999.dp),
                containerColor = fillColor,
                borderColor = borderColor,
                shadowColor = ItvInkShadow.copy(alpha = 0.22f),
                borderWidth = 1.2.dp,
                shadowOffsetX = 0.dp,
                shadowOffsetY = 2.dp
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDark) Color(0xFFC2DFC9) else Color(0xFF425246),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                )
            }
            Canvas(modifier = Modifier.size(width = 12.dp, height = 6.dp)) {
                val fillPath = Path().apply {
                    moveTo(1.5f, 0f)
                    lineTo(size.width / 2f, size.height - 1f)
                    lineTo(size.width - 1.5f, 0f)
                    close()
                }
                val outlinePath = Path().apply {
                    moveTo(1.5f, 0f)
                    lineTo(size.width / 2f, size.height - 1f)
                    lineTo(size.width - 1.5f, 0f)
                }
                drawPath(fillPath, color = fillColor)
                drawPath(
                    outlinePath,
                    color = borderColor,
                    style = Stroke(
                        width = 1.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}

@Composable
internal fun CompanionReactionParticlesOverlay(
    bursts: List<CompanionReactionBurst>,
    onBurstFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        bursts.forEach { burst ->
            androidx.compose.runtime.key(burst.id) {
                SingleReactionBurstCanvas(
                    burst = burst,
                    onFinished = { onBurstFinished(burst.id) }
                )
            }
        }
    }
}

@Composable
private fun SingleReactionBurstCanvas(
    burst: CompanionReactionBurst,
    onFinished: () -> Unit
) {
    val progress = remember(burst.id) { Animatable(0f) }
    val specs = remember(burst.id) {
        val rng = Random(burst.id)
        val palette = when (burst.mood) {
            PuppyMood.BRIGHT, PuppyMood.SMILE ->
                listOf(Color(0xFFFF6B95), Color(0xFFFFB74D), Color(0xFF4CAF50))
            PuppyMood.SAD -> when (burst.stage) {
                CompanionAffectionStage.INITIAL ->
                    listOf(Color(0xFF7CB5EC), Color(0xFF9AC6EE), Color(0xFF81C784))
                CompanionAffectionStage.WARMING ->
                    listOf(Color(0xFF81C784), Color(0xFFFF9BB3), Color(0xFF90CAF9))
                CompanionAffectionStage.SOOTHED ->
                    listOf(Color(0xFFFF7FA3), Color(0xFF66BB6A), Color(0xFFFFCA61))
            }
            PuppyMood.ANGRY -> when (burst.stage) {
                CompanionAffectionStage.INITIAL ->
                    listOf(Color(0xFFEF5350), Color(0xFFFF8A47), Color(0xFFFFB74D))
                CompanionAffectionStage.WARMING ->
                    listOf(Color(0xFFFF9E6D), Color(0xFFFFCA61), Color(0xFFFF8FAB))
                CompanionAffectionStage.SOOTHED ->
                    listOf(Color(0xFFFF7FA3), Color(0xFF66BB6A), Color(0xFFFFCA61))
            }
            PuppyMood.SICK ->
                listOf(Color(0xFF8CC9A2), Color(0xFFE8B78C), Color(0xFFF3A7B8))
        }
        val kinds = when (burst.mood) {
            PuppyMood.ANGRY -> when (burst.stage) {
                CompanionAffectionStage.INITIAL -> listOf(
                    CompanionParticleKind.BARK_MARK,
                    CompanionParticleKind.SPARKLE,
                    CompanionParticleKind.BARK_MARK
                )
                CompanionAffectionStage.WARMING -> listOf(
                    CompanionParticleKind.BARK_MARK,
                    CompanionParticleKind.SPARKLE,
                    CompanionParticleKind.HEART
                )
                CompanionAffectionStage.SOOTHED -> listOf(
                    CompanionParticleKind.HEART,
                    CompanionParticleKind.PAW,
                    CompanionParticleKind.SPARKLE,
                    CompanionParticleKind.HEART
                )
            }
            PuppyMood.SAD -> when (burst.stage) {
                CompanionAffectionStage.INITIAL -> listOf(
                    CompanionParticleKind.TEARDROP,
                    CompanionParticleKind.SPARKLE,
                    CompanionParticleKind.TEARDROP
                )
                CompanionAffectionStage.WARMING -> listOf(
                    CompanionParticleKind.HEART,
                    CompanionParticleKind.SPARKLE,
                    CompanionParticleKind.PAW
                )
                CompanionAffectionStage.SOOTHED -> listOf(
                    CompanionParticleKind.HEART,
                    CompanionParticleKind.PAW,
                    CompanionParticleKind.SPARKLE,
                    CompanionParticleKind.HEART
                )
            }
            PuppyMood.SICK -> listOf(
                CompanionParticleKind.SPARKLE,
                CompanionParticleKind.HEART,
                CompanionParticleKind.SPARKLE
            )
            PuppyMood.BRIGHT, PuppyMood.SMILE -> listOf(
                CompanionParticleKind.HEART,
                CompanionParticleKind.PAW,
                CompanionParticleKind.SPARKLE,
                CompanionParticleKind.HEART
            )
        }
        kinds.mapIndexed { idx, kind ->
            val spreadStep = if (kinds.size <= 3) 0.12f else 0.095f
            val spread = -((kinds.size - 1) * spreadStep * 0.5f) + idx * spreadStep + (rng.nextFloat() - 0.5f) * 0.045f
            ParticleSpec(
                kind = kind,
                dxFraction = spread,
                riseFraction = if (burst.mood == PuppyMood.SICK) {
                    0.18f + rng.nextFloat() * 0.10f
                } else {
                    0.24f + rng.nextFloat() * 0.14f
                },
                swayAmplitudeDp = if (kind == CompanionParticleKind.BARK_MARK) {
                    3f + rng.nextFloat() * 3f
                } else {
                    6f + rng.nextFloat() * 7f
                },
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                sizeDp = when (kind) {
                    CompanionParticleKind.HEART -> 13f + rng.nextFloat() * 4f
                    CompanionParticleKind.PAW -> 12f + rng.nextFloat() * 3f
                    CompanionParticleKind.SPARKLE -> 10f + rng.nextFloat() * 4f
                    CompanionParticleKind.BARK_MARK -> 15f + rng.nextFloat() * 3f
                    CompanionParticleKind.TEARDROP -> 12f + rng.nextFloat() * 3f
                },
                delayFraction = idx * 0.06f,
                color = palette[idx % palette.size]
            )
        }
    }

    LaunchedEffect(burst.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1050, easing = LinearEasing)
        )
        onFinished()
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val raw = progress.value
        val originX = size.width * burst.originXFraction.coerceIn(0.22f, 0.78f)
        val originY = size.height * burst.originYFraction.coerceIn(0.28f, 0.78f)

        specs.forEach { spec ->
            val localT = ((raw - spec.delayFraction) / (1f - spec.delayFraction)).coerceIn(0f, 1f)
            if (localT <= 0f || localT >= 1f) return@forEach

            val easedRise = 1f - (1f - localT) * (1f - localT)
            val alpha = when {
                localT < 0.18f -> localT / 0.18f
                localT > 0.65f -> (1f - localT) / 0.35f
                else -> 1f
            }.coerceIn(0f, 1f)
            val scale = when {
                localT < 0.22f -> 0.45f + (localT / 0.22f) * 0.68f
                else -> 1.13f - ((localT - 0.22f) / 0.78f) * 0.25f
            }

            val swayPx = sin(localT * 2f * PI.toFloat() + spec.swayPhase) * spec.swayAmplitudeDp.dp.toPx()
            val cx = originX + size.width * spec.dxFraction * easedRise + swayPx
            val cy = originY - size.height * spec.riseFraction * easedRise
            val radius = (spec.sizeDp.dp.toPx() * 0.5f) * scale
            val tinted = spec.color.copy(alpha = alpha * 0.92f)

            when (spec.kind) {
                CompanionParticleKind.HEART -> drawCompanionHeart(Offset(cx, cy), radius, tinted)
                CompanionParticleKind.SPARKLE -> drawCompanionSparkle(Offset(cx, cy), radius, tinted)
                CompanionParticleKind.PAW -> drawCompanionPaw(Offset(cx, cy), radius, tinted)
                CompanionParticleKind.BARK_MARK -> drawCompanionBarkMark(Offset(cx, cy), radius, tinted)
                CompanionParticleKind.TEARDROP -> drawCompanionTeardrop(Offset(cx, cy), radius, tinted)
            }
        }
    }
}

private fun DrawScope.drawCompanionHeart(center: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + r * 0.85f)
        cubicTo(
            center.x - r * 1.25f, center.y + r * 0.12f,
            center.x - r * 0.95f, center.y - r * 0.92f,
            center.x, center.y - r * 0.22f
        )
        cubicTo(
            center.x + r * 0.95f, center.y - r * 0.92f,
            center.x + r * 1.25f, center.y + r * 0.12f,
            center.x, center.y + r * 0.85f
        )
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawCompanionSparkle(center: Offset, r: Float, color: Color) {
    val inner = r * 0.30f
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + r, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + r)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - r, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawCompanionPaw(center: Offset, r: Float, color: Color) {
    drawCircle(color = color, radius = r * 0.46f, center = Offset(center.x, center.y + r * 0.20f))
    drawCircle(color = color, radius = r * 0.22f, center = Offset(center.x - r * 0.50f, center.y - r * 0.28f))
    drawCircle(color = color, radius = r * 0.24f, center = Offset(center.x, center.y - r * 0.48f))
    drawCircle(color = color, radius = r * 0.22f, center = Offset(center.x + r * 0.50f, center.y - r * 0.28f))
}

private fun DrawScope.drawCompanionBarkMark(center: Offset, r: Float, color: Color) {
    drawLine(
        color = color,
        start = Offset(center.x, center.y - r * 0.95f),
        end = Offset(center.x, center.y + r * 0.25f),
        strokeWidth = (r * 0.42f).coerceAtLeast(2.2f),
        cap = StrokeCap.Round
    )
    drawCircle(
        color = color,
        radius = (r * 0.24f).coerceAtLeast(1.6f),
        center = Offset(center.x, center.y + r * 0.78f)
    )
}

private fun DrawScope.drawCompanionTeardrop(center: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - r * 0.95f)
        cubicTo(
            center.x + r * 0.85f, center.y - r * 0.05f,
            center.x + r * 0.78f, center.y + r * 0.90f,
            center.x, center.y + r * 0.90f
        )
        cubicTo(
            center.x - r * 0.78f, center.y + r * 0.90f,
            center.x - r * 0.85f, center.y - r * 0.05f,
            center.x, center.y - r * 0.95f
        )
        close()
    }
    drawPath(path, color = color)
}
