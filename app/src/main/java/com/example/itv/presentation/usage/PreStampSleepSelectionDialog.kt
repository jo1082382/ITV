package com.example.itv.presentation.usage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.records.ScoredSleepCandidate
import com.example.itv.domain.records.SleepConfirmation
import com.example.itv.domain.records.SleepConfirmationPolicy
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.LocalDarkTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToLong

internal data class PendingAmbiguousSleepSelection(
    val nightDate: LocalDate,
    val wakeDate: LocalDate,
    val zone: ZoneId,
    val rankedCandidates: List<ScoredSleepCandidate>,
    val hasPersonalProfile: Boolean,
    val isMorningAuto: Boolean,
    val selectedCharacter: StampCharacterSpec,
    val sourceCellBounds: Rect?,
    val isSleepOnlyConfirm: Boolean = false
)

/**
 * Lightweight pre-stamp dialog shown when yesterday's night has 2+ ambiguous sleep candidates,
 * letting the user pick their actual sleep segment before computing the final score and stamping.
 */
@Composable
internal fun PreStampSleepSelectionDialog(
    pending: PendingAmbiguousSleepSelection,
    saving: Boolean,
    errorMessage: String?,
    onConfirmSleep: (SleepConfirmation) -> Unit,
    onDismissLater: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val titleColor = if (isDark) Color(0xFF9EE7BC) else Color(0xFF1B4332)
    val bodyColor = if (isDark) Color(0xFFE2EBE4) else Color(0xFF243025)
    val mutedColor = if (isDark) Color(0xFFA8BDB0) else Color(0xFF56685C)
    val accentGreen = if (isDark) Color(0xFF5ED38C) else ItvGreen
    val cardSelectedBg = if (isDark) Color(0xFF233A2D) else Color(0xFFEAF6ED)
    val cardUnselectedBg = ItvInsetSurface

    var selectedIndex by remember(pending.wakeDate, pending.rankedCandidates) { mutableIntStateOf(0) }
    var manualEditing by remember { mutableStateOf(false) }
    var manualStart by remember(pending.wakeDate) {
        val top = pending.rankedCandidates.firstOrNull()?.segment
        mutableStateOf(
            top?.start?.let { Instant.ofEpochMilli(it).atZone(pending.zone).toLocalDateTime() }
                ?: pending.nightDate.atTime(23, 30)
        )
    }
    var manualEnd by remember(pending.wakeDate) {
        val top = pending.rankedCandidates.firstOrNull()?.segment
        mutableStateOf(
            top?.end?.let { Instant.ofEpochMilli(it).atZone(pending.zone).toLocalDateTime() }
                ?: pending.wakeDate.atTime(7, 30)
        )
    }
    var manualError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!saving) onDismissLater() },
        properties = DialogProperties(
            dismissOnBackPress = !saving,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = ItvCardSurface,
            contentColor = bodyColor,
            border = BorderStroke(2.dp, ItvInkBorder),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "실제 취침 시간을 선택해 주세요",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = titleColor
                )
                Text(
                    text = if (pending.isSleepOnlyConfirm) {
                        "${pending.nightDate.monthValue}월 ${pending.nightDate.dayOfMonth}일 밤 3시간 이상 비사용 구간이 ${pending.rankedCandidates.size}개 감지되어 자동 선택이 어려웠어요. 실제 주무신 구간을 선택해 주세요."
                    } else {
                        "${pending.nightDate.monthValue}월 ${pending.nightDate.dayOfMonth}일 밤 3시간 이상 비사용 구간이 ${pending.rankedCandidates.size}개 감지되었어요. 실제 주무신 구간을 선택하면 정확한 점수로 스탬프를 찍어드릴게요."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                    lineHeight = 19.sp
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pending.rankedCandidates.forEachIndexed { idx, scored ->
                        val seg = scored.segment
                        val isSelected = idx == selectedIndex
                        val timeRangeText = formatCandidateRange(
                            startMs = seg.start,
                            endMs = seg.end ?: seg.start,
                            nightDate = pending.nightDate,
                            wakeDate = pending.wakeDate,
                            zone = pending.zone
                        )
                        val totalMins = seg.minutes.roundToLong().coerceAtLeast(0L)
                        val durationText = "${totalMins / 60}시간 ${totalMins % 60}분"

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSelected) cardSelectedBg else cardUnselectedBg)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) accentGreen else ItvLine,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable(enabled = !saving) { selectedIndex = idx }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 2.dp,
                                        color = if (isSelected) accentGreen else mutedColor.copy(alpha = 0.6f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(accentGreen)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = timeRangeText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = bodyColor
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = durationText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = mutedColor
                                    )
                                    if (idx == 0) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = accentGreen.copy(alpha = if (isDark) 0.22f else 0.16f)
                                        ) {
                                            Text(
                                                text = if (pending.hasPersonalProfile) "추천 · 평소 패턴" else "추천",
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = accentGreen
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Button(
                    onClick = {
                        val picked = pending.rankedCandidates.getOrNull(selectedIndex)?.segment ?: return@Button
                        val endMs = picked.end ?: return@Button
                        onConfirmSleep(
                            SleepConfirmation(
                                date = pending.wakeDate.toString(),
                                zoneId = pending.zone.id,
                                choice = "SLEEP",
                                startMs = picked.start,
                                endMs = endMs,
                                origin = if (pending.isSleepOnlyConfirm) "AMBIGUOUS_SLEEP_SELECTED" else "PRE_STAMP_SELECTED",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    },
                    enabled = !saving && pending.rankedCandidates.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentGreen,
                        contentColor = if (isDark) Color(0xFF0E2417) else Color.White
                    )
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = if (isDark) Color(0xFF0E2417) else Color.White
                        )
                    } else {
                        Text(
                            text = if (pending.isSleepOnlyConfirm) "선택한 수면 시간 저장" else "선택한 시간으로 스탬프 찍기",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val current = pending.rankedCandidates.getOrNull(selectedIndex)?.segment
                            manualStart = current?.start?.let {
                                Instant.ofEpochMilli(it).atZone(pending.zone).toLocalDateTime()
                            } ?: pending.nightDate.atTime(23, 30)
                            manualEnd = current?.end?.let {
                                Instant.ofEpochMilli(it).atZone(pending.zone).toLocalDateTime()
                            } ?: pending.wakeDate.atTime(7, 30)
                            manualError = null
                            manualEditing = true
                        },
                        enabled = !saving,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ItvLine),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = bodyColor)
                    ) {
                        Text("직접 입력", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            onConfirmSleep(
                                SleepConfirmation(
                                    date = pending.wakeDate.toString(),
                                    zoneId = pending.zone.id,
                                    choice = "NOT_SLEEP",
                                    startMs = null,
                                    endMs = null,
                                    origin = if (pending.isSleepOnlyConfirm) "AMBIGUOUS_SLEEP_NO_SLEEP" else "PRE_STAMP_NO_SLEEP",
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        },
                        enabled = !saving,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ItvLine),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = bodyColor)
                    ) {
                        Text("수면 없음(밤샘)", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(
                        onClick = onDismissLater,
                        enabled = !saving
                    ) {
                        Text(
                            text = "나중에 선택할게요",
                            style = MaterialTheme.typography.labelMedium,
                            color = mutedColor
                        )
                    }
                }
            }
        }
    }

    if (manualEditing) {
        com.example.itv.presentation.components.ItvTactileConfirmDialog(
            onDismiss = { if (!saving) manualEditing = false },
            title = "실제 취침 시간 직접 입력",
            confirmLabel = if (pending.isSleepOnlyConfirm) "저장" else "적용 후 스탬프",
            dismissLabel = "취소",
            confirmEnabled = !saving,
            onConfirm = {
                try {
                    fun toEpochMs(local: LocalDateTime): Long {
                        val offsets = pending.zone.rules.getValidOffsets(local)
                        require(offsets.size == 1) { "이 시간대에서 유효한 시각을 선택해 주세요." }
                        return local.atOffset(offsets.single()).toInstant().toEpochMilli()
                    }
                    val startMs = toEpochMs(manualStart)
                    val endMs = toEpochMs(manualEnd)
                    val conf = SleepConfirmation(
                        date = pending.wakeDate.toString(),
                        zoneId = pending.zone.id,
                        choice = "SLEEP",
                        startMs = startMs,
                        endMs = endMs,
                        origin = if (pending.isSleepOnlyConfirm) "AMBIGUOUS_SLEEP_MANUAL" else "PRE_STAMP_MANUAL",
                        updatedAt = System.currentTimeMillis()
                    )
                    SleepConfirmationPolicy.validate(conf, System.currentTimeMillis())
                    manualEditing = false
                    onConfirmSleep(conf)
                } catch (e: Exception) {
                    manualError = e.message ?: "날짜와 시간을 확인해 주세요."
                }
            }
        ) {
            SleepDateTimePicker("시작", manualStart) { manualStart = it }
            Spacer(Modifier.height(2.dp))
            SleepDateTimePicker("종료", manualEnd) { manualEnd = it }
            manualError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun formatCandidateRange(
    startMs: Long,
    endMs: Long,
    nightDate: LocalDate,
    wakeDate: LocalDate,
    zone: ZoneId
): String {
    val startZdt = Instant.ofEpochMilli(startMs).atZone(zone)
    val endZdt = Instant.ofEpochMilli(endMs).atZone(zone)
    val today = LocalDate.now(zone)
    val useRelative = wakeDate == today
    val startDate = startZdt.toLocalDate()
    val endDate = endZdt.toLocalDate()
    val startDayLabel = when {
        useRelative && startDate == nightDate -> "어제"
        useRelative && startDate == wakeDate -> "오늘"
        else -> "${startDate.monthValue}/${startDate.dayOfMonth}"
    }
    val endDayLabel = when {
        endDate == startDate -> ""
        useRelative && endDate == wakeDate -> "오늘 "
        useRelative && endDate == nightDate -> "어제 "
        else -> "${endDate.monthValue}/${endDate.dayOfMonth} "
    }
    val startStr = "%02d:%02d".format(startZdt.hour, startZdt.minute)
    val endStr = "%02d:%02d".format(endZdt.hour, endZdt.minute)
    return "$startDayLabel $startStr ~ $endDayLabel$endStr"
}
