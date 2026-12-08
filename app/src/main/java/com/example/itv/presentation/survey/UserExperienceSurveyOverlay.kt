package com.example.itv.presentation.survey

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.survey.SurveyStatus
import com.example.itv.domain.survey.UserSurveySpec
import com.example.itv.domain.survey.UserSurveySubmission
import com.example.itv.infrastructure.survey.UserSurveyStore
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PuppyFaceMascot
import kotlinx.coroutines.launch

/**
 * Gentle one-time Home invitation popup for the User Experience Survey (SRS FR-15).
 * Offers immediate participation, snoozing to Mailbox `[공지]`, or explicit skip (`SKIPPED`).
 */
@Composable
internal fun SurveyInvitationPopupDialog(
    onParticipateNow: () -> Unit,
    onLaterInMailbox: () -> Unit,
    onSkip: () -> Unit,
) {
    val isDark = LocalDarkTheme.current
    val sheetBg = if (isDark) Color(0xFF131D17) else Color(0xFFF7F2E8)

    Dialog(
        onDismissRequest = onLaterInMailbox,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ItvTactileCard(
            modifier = Modifier.fillMaxWidth(0.90f),
            shape = RoundedCornerShape(26.dp),
            containerColor = sheetBg,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 2.dp,
            shadowOffsetX = 2.5.dp,
            shadowOffsetY = 5.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(ItvInsetSurface)
                        .border(1.4.dp, ItvInkBorder.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    PuppyFaceMascot(modifier = Modifier.size(52.dp))
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isDark) Color(0xFF232C3F) else Color(0xFFE8EEFA))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "📝 1분 사용자 경험 설문 · +${UserSurveySpec.REWARD_POINTS}P",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) Color(0xFFAEC8FF) else Color(0xFF2850A7),
                    )
                }

                Text(
                    text = "잠깐! ITV 사용 소감을 들려주실래요?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "별점 3개와 짧은 의견만 남겨주시면 더 편안한 코칭을 만드는 데 큰 도움이 돼요.\n완료 즉시 +${UserSurveySpec.REWARD_EXP} EXP와 +${UserSurveySpec.REWARD_POINTS}P를 드립니다!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp,
                )

                Button(
                    onClick = onParticipateNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ItvGreen,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                ) {
                    Text(
                        text = "지금 참여하기 (+${UserSurveySpec.REWARD_POINTS}P)",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                OutlinedButton(
                    onClick = onLaterInMailbox,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, ItvInkBorder.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                ) {
                    Text(
                        text = "나중에 우편함 공지에서 할게요",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "건너뛰기 (다시 묻지 않기)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Full User Experience Survey modal (`UI-07` / SRS FR-15).
 * Opens either from the Mailbox `[공지]` survey notice or from [SurveyInvitationPopupDialog].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserExperienceSurveyDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalDarkTheme.current
    val sheetBg = if (isDark) Color(0xFF131D17) else Color(0xFFF7F2E8)

    val surveyState by UserSurveyStore.state.collectAsState()
    val existing = surveyState.lastSubmission?.takeIf { it.status == SurveyStatus.SUBMITTED }

    var overallSatisfaction by rememberSaveable(existing?.submittedAtMs) {
        mutableStateOf(existing?.overallSatisfaction)
    }
    var coachingHelpfulness by rememberSaveable(existing?.submittedAtMs) {
        mutableStateOf(existing?.coachingHelpfulness)
    }
    var fatigueReduction by rememberSaveable(existing?.submittedAtMs) {
        mutableStateOf(existing?.fatigueReduction)
    }
    var preferredFeature by rememberSaveable(existing?.submittedAtMs) {
        mutableStateOf(existing?.preferredFeature)
    }
    var freeComment by rememberSaveable(existing?.submittedAtMs) {
        mutableStateOf(existing?.freeComment ?: "")
    }
    var isSubmitting by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        com.example.itv.presentation.components.ItvToastHost(
            bottomOffset = 88.dp,
            isDialogOverlay = true
        )
        ItvTactileCard(
            modifier = Modifier.fillMaxWidth(0.94f),
            shape = RoundedCornerShape(26.dp),
            containerColor = sheetBg,
            borderColor = ItvInkBorder,
            shadowColor = ItvInkShadow,
            borderWidth = 2.dp,
            shadowOffsetX = 2.5.dp,
            shadowOffsetY = 5.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Top title bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = if (existing != null) "📝 제출한 사용자 설문" else "📝 사용자 경험 설문조사",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (existing != null) {
                                "참여해 주셔서 감사합니다! (+${UserSurveySpec.REWARD_POINTS}P 지급 완료)"
                            } else {
                                "완료 시 +${UserSurveySpec.REWARD_EXP} EXP · +${UserSurveySpec.REWARD_POINTS}P 즉시 지급"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDark) Color(0xFF9EE6B6) else ItvGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(
                        onClick = { if (!isSubmitting) onDismiss() },
                    ) {
                        Text("닫기", fontWeight = FontWeight.Bold)
                    }
                }

                if (existing != null) {
                    SubmittedSurveyReceiptCard(
                        submission = existing,
                        isDark = isDark,
                    )
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ItvGreen,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Text("확인", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    SurveyRatingCard(
                        questionNumber = 1,
                        title = "ITV 앱 전반적인 사용 경험은 어떠신가요?",
                        selectedScore = overallSatisfaction,
                        onSelectScore = {
                            overallSatisfaction = it
                            validationError = null
                        },
                        isDark = isDark,
                    )

                    SurveyRatingCard(
                        questionNumber = 2,
                        title = "강아지 코칭(오버레이/알림)과 휴식 미션이 도움이 되었나요?",
                        selectedScore = coachingHelpfulness,
                        onSelectScore = {
                            coachingHelpfulness = it
                            validationError = null
                        },
                        isDark = isDark,
                    )

                    SurveyRatingCard(
                        questionNumber = 3,
                        title = "숏폼 과몰입이나 눈·수면 피로를 줄이는 데 체감이 있었나요?",
                        selectedScore = fatigueReduction,
                        onSelectScore = {
                            fatigueReduction = it
                            validationError = null
                        },
                        isDark = isDark,
                    )

                    // Optional most helpful feature selector
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ItvCardSurface,
                        border = BorderStroke(1.2.dp, ItvInkBorder.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Q4. 가장 도움이 되었던 기능은 무엇인가요? (선택)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UserSurveySpec.HELPFUL_FEATURES.forEach { feature ->
                                    val selected = preferredFeature == feature
                                    val chipBg = if (selected) {
                                        ItvGreen
                                    } else {
                                        ItvInsetSurface
                                    }
                                    val chipFg = if (selected) {
                                        Color.White
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(chipBg)
                                            .border(
                                                width = 1.dp,
                                                color = if (selected) ItvGreen else ItvInkBorder.copy(alpha = 0.35f),
                                                shape = RoundedCornerShape(999.dp),
                                            )
                                            .clickable {
                                                preferredFeature = if (selected) null else feature
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                    ) {
                                        Text(
                                            text = feature,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = chipFg,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Free comment
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ItvCardSurface,
                        border = BorderStroke(1.2.dp, ItvInkBorder.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Q5. 바라는 점이나 개선 의견 (선택)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${freeComment.length}/${UserSurveySpec.MAX_COMMENT_LENGTH}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedTextField(
                                value = freeComment,
                                onValueChange = { input ->
                                    if (input.length <= UserSurveySpec.MAX_COMMENT_LENGTH) {
                                        freeComment = input
                                    }
                                },
                                placeholder = {
                                    Text(
                                        text = "불편했던 점이나 추가됐으면 하는 기능을 자유롭게 적어주세요.",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                },
                                minLines = 3,
                                maxLines = 5,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                            )
                        }
                    }

                    validationError?.let { errorMsg ->
                        Text(
                            text = "⚠️ $errorMsg",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Button(
                        onClick = {
                            val o = overallSatisfaction
                            val h = coachingHelpfulness
                            val f = fatigueReduction
                            if (o == null || h == null || f == null) {
                                validationError = "필수 별점 항목(Q1~Q3)을 모두 선택해 주세요."
                                return@Button
                            }
                            isSubmitting = true
                            validationError = null
                            scope.launch {
                                val res = UserSurveyStore.submitSurvey(
                                    context = context,
                                    overallSatisfaction = o,
                                    coachingHelpfulness = h,
                                    fatigueReduction = f,
                                    preferredFeature = preferredFeature,
                                    freeComment = freeComment,
                                )
                                isSubmitting = false
                                res.onSuccess { outcome ->
                                    val rewardText = if (outcome.rewardJustGranted) {
                                        " (+${outcome.expGained} EXP · +${outcome.pointsGained} P 챙겨드렸어요)"
                                    } else {
                                        ""
                                    }
                                    com.example.itv.presentation.components.ItvToast.success(
                                        context,
                                        "소중한 의견 고마워요$rewardText",
                                        isLong = true,
                                    )
                                    onDismiss()
                                }.onFailure { err ->
                                    validationError = err.message ?: "설문 저장 중 문제가 발생했습니다."
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ItvGreen,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = "설문 제출하고 +${UserSurveySpec.REWARD_POINTS}P 받기",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            if (isSubmitting) return@TextButton
                            isSubmitting = true
                            scope.launch {
                                UserSurveyStore.skipSurvey(context)
                                isSubmitting = false
                                com.example.itv.presentation.components.ItvToast.info(
                                    context,
                                    "설문을 건너뛰었어요. 나중에 우편함 [공지]에서 언제든 참여할 수 있어요",
                                )
                                onDismiss()
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "건너뛰기",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(0.dp))
            }
        }
    }
}

@Composable
private fun SurveyRatingCard(
    questionNumber: Int,
    title: String,
    selectedScore: Int?,
    onSelectScore: (Int) -> Unit,
    isDark: Boolean,
) {
    val labels = listOf("아쉬워요", "조금", "보통", "좋아요", "최고예요")
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ItvCardSurface,
        border = BorderStroke(1.2.dp, ItvInkBorder.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Q$questionNumber. $title *",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 19.sp,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (score in 1..5) {
                    val selected = selectedScore == score
                    val bg = if (selected) {
                        ItvGreen
                    } else if (isDark) {
                        Color(0xFF1D2A22)
                    } else {
                        ItvInsetSurface
                    }
                    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .border(
                                width = if (selected) 1.6.dp else 1.dp,
                                color = if (selected) ItvGreen else ItvInkBorder.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable { onSelectScore(score) }
                            .padding(vertical = 8.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = score.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = fg,
                        )
                        Text(
                            text = labels[score - 1],
                            fontSize = 10.sp,
                            color = if (selected) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubmittedSurveyReceiptCard(
    submission: UserSurveySubmission,
    isDark: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ItvCardSurface,
        border = BorderStroke(1.2.dp, ItvGreen.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("✅", fontSize = 18.sp)
                Text(
                    text = "참여가 완료된 설문이에요",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) Color(0xFF9EE6B6) else ItvGreen,
                )
            }
            HorizontalDivider(color = ItvInkBorder.copy(alpha = 0.2f))
            SurveySummaryRow("전반적인 앱 만족도", "${submission.overallSatisfaction ?: "-"} / 5점")
            SurveySummaryRow("코칭·휴식 미션 도움", "${submission.coachingHelpfulness ?: "-"} / 5점")
            SurveySummaryRow("시청 피로·과몰입 완화", "${submission.fatigueReduction ?: "-"} / 5점")
            submission.preferredFeature?.let { feature ->
                SurveySummaryRow("가장 도움 된 기능", feature)
            }
            if (submission.freeComment.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "남긴 의견",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = submission.freeComment,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 19.sp,
                    )
                }
            }
            Text(
                text = if (submission.syncedToCloud) {
                    "☁️ 응답이 안전하게 서버에 저장되었습니다."
                } else {
                    "📱 응답이 기기에 안전하게 저장되었습니다."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SurveySummaryRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
