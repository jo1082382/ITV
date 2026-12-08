package com.example.itv.presentation.coaching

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.itv.domain.coaching.CharacterIntensity
import com.example.itv.domain.coaching.DailyDismissPolicy
import com.example.itv.domain.coaching.RestDurationOption
import com.example.itv.infrastructure.coaching.DailyDismissStore
import com.example.itv.infrastructure.coaching.PendingNotificationOffer
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvTactileActionButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.ItvToastHost
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PuppyFaceMascot

/**
 * In-app 4-choice dialog opened when the user taps a coaching OS notification (SRS FR-08 / FR-09).
 *
 * Choices:
 * - "쉬기" (휴식하기): explicitly starts the rest mission
 * - "나중에": defers coaching until the reminder cooldown elapses
 * - "계속하기": explicitly continues watching (suppresses current session)
 * - "닫기": dismisses the offer without starting a mission
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoachingNotificationChoiceDialog(
    offer: PendingNotificationOffer,
    onSelectChoice: (choice: String, durationOption: RestDurationOption?) -> Unit,
) {
    val isDark = LocalDarkTheme.current
    val context = LocalContext.current
    val dismissStatus = remember(offer.offerId) {
        DailyDismissStore.getInstance(context).getStatus()
    }
    val showDurationPicker = !offer.isRetry && offer.durationRecommendations.isNotEmpty()
    var selectedDuration by remember(offer.offerId) {
        mutableStateOf(offer.defaultDurationOption)
    }
    val activeRecommendation = if (showDurationPicker) {
        offer.durationRecommendations[selectedDuration] ?: offer.recommendation
    } else {
        offer.recommendation
    }

    val sheetBg = if (isDark) Color(0xFF121C16) else Color(0xFFF7F2E8)
    val badgeBg = when {
        offer.isBedtimeCare -> if (isDark) Color(0xFF28223C) else Color(0xFFEDE7F6)
        offer.isRetry -> if (isDark) Color(0xFF3A2419) else Color(0xFFFFF3E0)
        offer.intensity == CharacterIntensity.STRONG -> if (isDark) Color(0xFF3B1E1E) else Color(0xFFFFEBEE)
        else -> if (isDark) Color(0xFF1D3326) else Color(0xFFE7F4EB)
    }
    val badgeFg = when {
        offer.isBedtimeCare -> if (isDark) Color(0xFFD1C4E9) else Color(0xFF4527A0)
        offer.isRetry -> if (isDark) Color(0xFFFFCC80) else Color(0xFFE65100)
        offer.intensity == CharacterIntensity.STRONG -> if (isDark) Color(0xFFFFAB91) else Color(0xFFC62828)
        else -> if (isDark) Color(0xFF9EE6B6) else ItvGreen
    }
    val badgeLabel = when {
        offer.isBedtimeCare -> "취침 케어 알림"
        offer.isRetry -> "휴식 재안내"
        offer.isPreIntervention -> "가벼운 사전 알림"
        else -> "알림 코칭"
    }

    val restDurationSec = if (showDurationPicker) {
        selectedDuration.durationSeconds(offer.useTestModeDurations)
    } else {
        offer.remainingRestSeconds?.takeIf { it > 0L } ?: offer.requiredRestSeconds
    }
    val restDurationLabel = if (restDurationSec >= 60L && restDurationSec % 60L == 0L) {
        "${restDurationSec / 60L}분"
    } else {
        "${restDurationSec}초"
    }
    val missionGuideText = if (activeRecommendation.isFacedownRequired) {
        "휴식하기를 누른 뒤 ${offer.prepareSeconds}초 안에 스마트폰을 바닥에 엎어 화면을 끄고 ${restDurationLabel} 동안 쉬어가요."
    } else {
        "휴식하기를 누른 뒤 ${offer.prepareSeconds}초 안에 화면을 끄고 ${restDurationLabel} 동안 쉬어가요."
    }

    Dialog(
        onDismissRequest = { onSelectChoice("닫기", null) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            ItvTactileCard(
                modifier = Modifier
                    .fillMaxWidth(0.92f),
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
                    // Header row with badge + mascot
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(ItvInsetSurface)
                                .border(1.4.dp, ItvInkBorder.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            PuppyFaceMascot(modifier = Modifier.size(44.dp))
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(badgeBg)
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                )
                            }
                            Text(
                                text = offer.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    // Coach message card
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
                                text = offer.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 21.sp,
                            )

                            if (offer.reasons.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    offer.reasons.take(3).forEach { reason ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(ItvInsetSurface)
                                                .padding(horizontal = 9.dp, vertical = 4.dp),
                                        ) {
                                            Text(
                                                text = reason,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showDurationPicker) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "휴식 시간 선택 · 길게 쉴수록 추가 보너스!",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RestDurationOption.entries.forEach { option ->
                                    val isSelected = selectedDuration == option
                                    val cardBg = if (isSelected) {
                                        ItvGreen
                                    } else {
                                        ItvCardSurface
                                    }
                                    val cardBorder = if (isSelected) {
                                        ItvGreen
                                    } else {
                                        ItvInkBorder.copy(alpha = 0.35f)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = cardBg,
                                        border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, cardBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedDuration = option },
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 9.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = option.displayLabel(offer.useTestModeDurations),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = option.shortCaption,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                color = if (isSelected) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                            Text(
                                                text = option.bonusBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color(0xFFFFF59D) else if (isDark) Color(0xFF9EE6B6) else ItvGreen,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Recommended rest mission summary
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDark) Color(0xFF18281F) else Color(0xFFEAF5EE),
                        border = BorderStroke(1.2.dp, ItvGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "추천 휴식 미션 · ${activeRecommendation.title}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) Color(0xFF9EE6B6) else ItvGreen,
                            )
                            Text(
                                text = activeRecommendation.action,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 19.sp,
                            )
                            HorizontalDivider(color = ItvGreen.copy(alpha = 0.2f))
                            Text(
                                text = missionGuideText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 17.sp,
                            )
                        }
                    }

                    // Primary CTA: 휴식하기 (explicitly starts rest mission)
                    ItvTactileActionButton(
                        text = "휴식하기 (${restDurationLabel} 미션 시작)",
                        onClick = { onSelectChoice("쉬기", if (showDurationPicker) selectedDuration else null) },
                        primary = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Secondary row: 나중에 / 계속하기
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ItvTactileActionButton(
                            text = "나중에",
                            onClick = { onSelectChoice("나중에", null) },
                            primary = false,
                            modifier = Modifier.weight(1f),
                        )
                        ItvTactileActionButton(
                            text = "계속하기",
                            onClick = { onSelectChoice("계속하기", null) },
                            primary = false,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (offer.showLateWakeOption && !offer.isRetry) {
                        ItvTactileActionButton(
                            text = "🌙 내일 늦게 일어나요 (취침 기준 1회 미루기)",
                            onClick = { onSelectChoice(CoachingOverlayFactory.LATE_WAKE_TOMORROW_CHOICE, null) },
                            primary = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (!offer.isPreIntervention) {
                        val hintColor = if (dismissStatus.nextDismissIsFree) {
                            if (isDark) Color(0xFF9EE6B6) else ItvGreen
                        } else {
                            if (isDark) Color(0xFFFFAB91) else Color(0xFFC62828)
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = hintColor.copy(alpha = if (isDark) 0.14f else 0.1f),
                            border = BorderStroke(0.8.dp, hintColor.copy(alpha = 0.28f)),
                        ) {
                            Text(
                                text = DailyDismissPolicy.notificationDismissHint(dismissStatus),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = hintColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }

                    // Dismiss link: 닫기
                    TextButton(
                        onClick = { onSelectChoice("닫기", null) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "닫기",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Spacer(modifier = Modifier.height(0.dp))
                }
            }
            ItvToastHost(bottomOffset = 88.dp, isDialogOverlay = true)
        }
    }
}
