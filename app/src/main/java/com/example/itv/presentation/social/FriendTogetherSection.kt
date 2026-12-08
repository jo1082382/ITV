package com.example.itv.presentation.social

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.example.itv.presentation.components.ItvTactileConfirmDialog
import com.example.itv.presentation.components.ItvToast
import com.example.itv.presentation.components.ItvToastTone
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.auth.AuthProvider
import com.example.itv.domain.auth.UserProfile
import com.example.itv.domain.records.DailyHealthTier
import com.example.itv.domain.reward.LevelProfileFrame
import com.example.itv.domain.reward.LevelRewardPolicy
import com.example.itv.domain.social.FriendActivityCategory
import com.example.itv.domain.social.FriendActivityPresence
import com.example.itv.domain.social.FriendRequestItem
import com.example.itv.domain.social.FriendRequestStatus
import com.example.itv.domain.social.FriendSocialState
import com.example.itv.domain.social.FriendStreakPolicy
import com.example.itv.domain.social.FriendStreakViewItem
import com.example.itv.domain.social.FriendshipRecord
import com.example.itv.domain.social.PublicFriendProfile
import com.example.itv.infrastructure.reward.LevelRewardStore
import com.example.itv.infrastructure.reward.UserRewardStore
import com.example.itv.infrastructure.social.FriendStreakRepository
import java.time.LocalDate
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.ItvTactileDialog
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.reward.LevelProfileFramedContainer
import com.example.itv.presentation.reward.LevelTitleChip
import com.example.itv.presentation.usage.DailyHealthStampBadge
import com.example.itv.presentation.usage.StampCharacterRegistry
import com.example.itv.presentation.usage.stampInkColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 홈 상단 바 '친구' 버튼용 깔끔한 0fps 벡터 아이콘 (나란히 선 두 친구 실루엣 + 알림 시 따뜻한 포인트).
 */
@Composable
internal fun FriendsHeaderIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    hasAlert: Boolean = false
) {
    Box(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val rightTint = tint.copy(alpha = 0.88f)
            val leftBody = Path().apply {
                moveTo(w * 0.14f, h * 0.80f)
                quadraticTo(w * 0.16f, h * 0.56f, w * 0.37f, h * 0.56f)
                quadraticTo(w * 0.58f, h * 0.56f, w * 0.60f, h * 0.80f)
            }
            val rightBody = Path().apply {
                moveTo(w * 0.57f, h * 0.58f)
                quadraticTo(w * 0.71f, h * 0.56f, w * 0.84f, h * 0.68f)
                lineTo(w * 0.87f, h * 0.80f)
            }
            val leftHeadCenter = Offset(w * 0.37f, h * 0.34f)
            val leftHeadRadius = w * 0.145f
            val rightHeadCenter = Offset(w * 0.69f, h * 0.38f)
            val rightHeadRadius = w * 0.125f
            val alertCenter = Offset(w * 0.54f, h * 0.17f)
            val alertRadius = w * 0.068f

            onDrawBehind {
                // 왼쪽(메인) 친구 머리 + 어깨
                drawCircle(
                    color = tint,
                    radius = leftHeadRadius,
                    center = leftHeadCenter,
                    style = stroke
                )
                drawPath(leftBody, color = tint, style = stroke)

                // 오른쪽 친구 머리 + 어깨
                drawCircle(
                    color = rightTint,
                    radius = rightHeadRadius,
                    center = rightHeadCenter,
                    style = stroke
                )
                drawPath(rightBody, color = rightTint, style = stroke)

                if (hasAlert) {
                    drawCircle(
                        color = Color(0xFFE07A2F),
                        radius = alertRadius,
                        center = alertCenter
                    )
                }
            }
        }
    )
}

/**
 * 홈(캘린더) 탭의 개인 스트릭 카드 바로 아래에 표시되는 "친구와 함께 스트릭" 카드.
 * (0fps 정적 렌더링 — 무한 애니메이션 없음)
 */
@Composable
internal fun FriendStreakHomeCard(
    socialState: FriendSocialState,
    currentUser: UserProfile?,
    onOpenManageDialog: (initialTab: Int) -> Unit,
    onOpenAccountSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    var nudgeTarget by remember { mutableStateOf<FriendStreakViewItem?>(null) }

    ItvTactileCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        containerColor = ItvCardSurface,
        contentColor = textInk,
        borderColor = ItvInkBorder,
        shadowColor = ItvInkShadow,
        borderWidth = 2.dp,
        shadowOffsetX = 2.dp,
        shadowOffsetY = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("🤝", fontSize = 18.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "친구와 함께 스트릭",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = textInk
                        )
                        Text(
                            text = if (socialState.isSocialSignedIn) {
                                "둘 다 건강 스탬프를 받으면 함께 스트릭이 올라가요"
                            } else {
                                "카카오·구글·네이버 로그인 시 친구와 함께 도전해요"
                            },
                            fontSize = 11.sp,
                            color = subInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (socialState.isSocialSignedIn) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (socialState.incomingRequests.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFE05245),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onOpenManageDialog(2) }
                            ) {
                                Text(
                                    text = "요청 ${socialState.incomingRequests.size}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ItvInsetSurface,
                            border = BorderStroke(1.dp, ItvLine),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenManageDialog(if (socialState.friends.isEmpty()) 1 else 0) }
                        ) {
                            Text(
                                text = if (socialState.friends.isEmpty()) "+ 친구 추가" else "관리",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ItvGreen,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (!socialState.isSocialSignedIn || currentUser == null || currentUser.isAnonymous) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = ItvInsetSurface,
                    border = BorderStroke(0.9.dp, ItvLine.copy(alpha = 0.78f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "로그인 방식(카카오·구글·네이버)이 달라도 친구 코드나 초대 링크로 바로 함께 스트릭을 시작할 수 있어요.",
                            fontSize = 11.8.sp,
                            color = subInk
                        )
                        ItvTactileButton(
                            onClick = onOpenAccountSettings,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            containerColor = ItvGreen,
                            contentColor = Color.White,
                            borderColor = ItvInkBorder,
                            shadowColor = ItvInkShadow,
                            borderWidth = 1.6.dp,
                            shadowOffsetX = 1.5.dp,
                            shadowOffsetY = 3.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "소셜 로그인하고 친구와 함께하기",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            } else {
                // My Friend Code + Quick Share Strip
                val myCode = socialState.myProfile?.friendCode
                val myName = socialState.myProfile?.displayName ?: currentUser.displayName ?: "친구"
                if (myCode != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(13.dp),
                        color = ItvInsetSurface,
                        border = BorderStroke(0.9.dp, ItvLine.copy(alpha = 0.78f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 11.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { copyFriendCode(context, myCode) }
                            ) {
                                Text("내 친구 코드 (터치 복사)", fontSize = 10.sp, color = subInk)
                                Text(
                                    text = myCode,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.2.sp,
                                    color = textInk
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = ItvCardSurface,
                                    border = BorderStroke(1.dp, ItvLine),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { copyFriendCode(context, myCode) }
                                ) {
                                    Text(
                                        text = "복사",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = textInk,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = ItvGreen,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { shareFriendInvite(context, myName, myCode) }
                                ) {
                                    Text(
                                        text = "초대 공유",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Today's received cheer banner (first unread/today cheer)
                val todayCheerer = socialState.friends.firstOrNull { !it.receivedNudgeToday.isNullOrBlank() }
                if (todayCheerer != null) {
                    val senderName = todayCheerer.friendProfile?.displayName ?: "친구"
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDark) Color(0xFF332A19) else Color(0xFFFFF6DE),
                        border = BorderStroke(1.dp, Color(0xFFE0A826).copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "💌 ${senderName}님의 응원: ${todayCheerer.receivedNudgeToday}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) Color(0xFFFFE18A) else Color(0xFF8A5900),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                // Error notice with retry
                if (socialState.errorMessage != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = socialState.errorMessage,
                            fontSize = 11.sp,
                            color = Color(0xFFD14B3F),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "다시 시도",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ItvGreen,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onRefresh() }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                // Friends Preview List
                when {
                    socialState.isLoading && socialState.friends.isEmpty() -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ItvGreen
                            )
                            Text(
                                text = "친구 목록 불러오는 중...",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = subInk
                            )
                        }
                    }
                    socialState.friends.isEmpty() -> {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(13.dp))
                                .clickable { onOpenManageDialog(1) },
                            shape = RoundedCornerShape(13.dp),
                            color = ItvInsetSurface,
                            border = BorderStroke(0.9.dp, ItvLine.copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "아직 함께하는 친구가 없어요",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textInk
                                )
                                Text(
                                    text = "초대 링크를 카톡으로 보내거나 친구 코드를 입력해 보세요!",
                                    fontSize = 11.sp,
                                    color = subInk,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                    else -> {
                        val previewList = FriendStreakPolicy.sortFriendViewItems(socialState.friends)
                            .take(FriendStreakPolicy.MAX_HOME_PREVIEW_FRIENDS)
                        val homeNowMs = System.currentTimeMillis()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            previewList.forEach { item ->
                                FriendStreakCompactRow(
                                    item = item,
                                    isBusy = socialState.isBusyAction,
                                    onNudgeClick = { nudgeTarget = item },
                                    onKnockClick = {
                                        val friendName = item.friendProfile?.displayName ?: "친구"
                                        scope.launch {
                                            val res = FriendStreakRepository.sendFriendKnock(
                                                currentUser = currentUser,
                                                friendUid = item.friendUid,
                                                friendName = friendName
                                            )
                                            val toastText = res.getOrElse { it.message ?: "똑똑을 보내지 못했어요." }
                                            ItvToast.show(
                                                context = context,
                                                message = toastText,
                                                tone = if (res.isSuccess) ItvToastTone.SUCCESS else ItvToastTone.WARNING
                                            )
                                        }
                                    },
                                    nowMs = homeNowMs
                                )
                            }
                            if (socialState.friends.size > previewList.size) {
                                Text(
                                    text = "전체 ${socialState.friends.size}명 보기 →",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ItvGreen,
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenManageDialog(0) }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    nudgeTarget?.let { target ->
        FriendNudgePickerDialog(
            friendName = target.friendProfile?.displayName ?: "친구",
            onSelectMessage = { msg ->
                nudgeTarget = null
                scope.launch {
                    val res = FriendStreakRepository.sendNudge(target.friendship.pairId, msg)
                    val toastText = res.getOrElse { it.message ?: "응원을 보내지 못했어요." }
                    ItvToast.show(
                        context = context,
                        message = toastText,
                        tone = if (res.isSuccess) ItvToastTone.SUCCESS else ItvToastTone.WARNING
                    )
                }
            },
            onDismiss = { nudgeTarget = null }
        )
    }
}

/**
 * 개인/친구 프로필용 오늘의 스탬프 얼굴 아바타.
 * 캘린더와 동일한 [DailyHealthStampBadge]를 사용해 해맑음·웃음·슬픔·화남·아픔 얼굴을 그대로 표시합니다.
 */
@Composable
internal fun FriendStampProfileAvatar(
    tier: DailyHealthTier?,
    characterId: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    reactionPhase: Float = 0f,
    borderWidth: Dp = 1.5.dp,
    profileFrame: LevelProfileFrame? = null
) {
    val isDark = LocalDarkTheme.current
    val resolvedTier = if (FriendStreakPolicy.isDisplayableStampTier(tier)) {
        tier!!
    } else {
        DailyHealthTier.IN_PROGRESS
    }
    val character = remember(characterId) { StampCharacterRegistry.findById(characterId) }
    val inkColor = stampInkColor(resolvedTier)
    val bgColor = when (resolvedTier) {
        DailyHealthTier.GOLD -> if (isDark) Color(0xFF1A3022) else Color(0xFFECFDF3)
        DailyHealthTier.SILVER -> if (isDark) Color(0xFF192B38) else Color(0xFFF0F9FF)
        DailyHealthTier.BRONZE -> if (isDark) Color(0xFF23253A) else Color(0xFFEEF2FF)
        DailyHealthTier.WARNING -> if (isDark) Color(0xFF342419) else Color(0xFFFFF7ED)
        DailyHealthTier.CRITICAL -> if (isDark) Color(0xFF361D1F) else Color(0xFFFEF2F2)
        else -> ItvCardSurface
    }
    val borderColor = if (resolvedTier == DailyHealthTier.IN_PROGRESS) {
        ItvLine
    } else {
        inkColor.copy(alpha = if (isDark) 0.72f else 0.62f)
    }

    if (profileFrame != null) {
        LevelProfileFramedContainer(
            frame = profileFrame,
            innerBg = bgColor,
            modifier = modifier,
            size = size
        ) {
            DailyHealthStampBadge(
                tier = resolvedTier,
                size = size * 0.58f,
                reactionPhase = reactionPhase,
                character = character
            )
        }
    } else {
        Surface(
            shape = CircleShape,
            color = bgColor,
            border = BorderStroke(borderWidth, borderColor),
            modifier = modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                DailyHealthStampBadge(
                    tier = resolvedTier,
                    size = size * 0.76f,
                    reactionPhase = reactionPhase,
                    character = character
                )
            }
        }
    }
}

@Composable
private fun StampMoodChip(
    tier: DailyHealthTier?,
    prefix: String = ""
) {
    val isDark = LocalDarkTheme.current
    val hasStamp = FriendStreakPolicy.isDisplayableStampTier(tier)
    val resolved = if (hasStamp) tier!! else DailyHealthTier.IN_PROGRESS
    val ink = if (hasStamp) stampInkColor(resolved) else if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val labelText = if (hasStamp) {
        "${prefix}${resolved.label}"
    } else {
        if (prefix.isNotEmpty()) "${prefix}대기 중" else "스탬프 대기"
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (hasStamp) ink.copy(alpha = if (isDark) 0.18f else 0.12f) else ItvCardSurface,
        border = BorderStroke(0.8.dp, if (hasStamp) ink.copy(alpha = 0.45f) else ItvLine)
    ) {
        Text(
            text = labelText,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = ink,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
        )
    }
}

@Composable
private fun ActivityPresencePill(
    presence: FriendActivityPresence,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    val isDark = LocalDarkTheme.current
    val accentColor = when (presence.category) {
        FriendActivityCategory.RESTING -> if (isDark) Color(0xFF9EA6A0) else Color(0xFF525654)
        FriendActivityCategory.BEDTIME_PREP -> if (isDark) Color(0xFF9FB4FF) else Color(0xFF4757A8)
        else -> if (isDark) Color(0xFF6DD496) else Color(0xFF2B7A4B)
    }
    val bgColor = when (presence.category) {
        FriendActivityCategory.RESTING -> if (isDark) Color(0xFF2A2D2B) else Color(0xFFECEEED)
        FriendActivityCategory.BEDTIME_PREP -> if (isDark) Color(0xFF21263D) else Color(0xFFEEF1FF)
        else -> if (isDark) Color(0xFF1E2D24) else Color(0xFFF1F8F3)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Canvas(modifier = Modifier.size(5.5.dp)) {
                drawCircle(color = accentColor)
            }
            Text(
                text = FriendStreakPolicy.formatCompactActivityBadge(presence, nowMs),
                fontSize = 10.2.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MyFriendProfileCard(
    myProfile: PublicFriendProfile?,
    fallbackName: String,
    isActivitySharingEnabled: Boolean,
    myActivityPresence: FriendActivityPresence?,
    nowMs: Long,
    onProfileClick: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val displayName = myProfile?.displayName?.ifBlank { fallbackName } ?: fallbackName
    val level = myProfile?.level ?: 1
    val personalStreak = myProfile?.currentStreak ?: 0
    val levelPerks = remember(level, myProfile?.equippedTitleLevel, myProfile?.equippedFrameId) {
        LevelRewardPolicy.buildPerks(
            level = level,
            selectedTitleLevel = myProfile?.equippedTitleLevel,
            selectedFrameId = myProfile?.equippedFrameId
        )
    }
    val activePresence = if (isActivitySharingEnabled) {
        FriendStreakPolicy.resolveActivePresence(myActivityPresence, nowMs)
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onProfileClick),
        shape = RoundedCornerShape(14.dp),
        color = ItvInsetSurface,
        border = BorderStroke(1.dp, ItvGreen.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FriendStampProfileAvatar(
                tier = myProfile?.lastStampTier,
                characterId = myProfile?.characterId,
                size = 54.dp,
                borderWidth = 1.8.dp,
                profileFrame = levelPerks.equippedFrame
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ItvGreen
                    ) {
                        Text(
                            text = "나",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = displayName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Lv.$level",
                        fontSize = 10.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = subInk
                    )
                }
                LevelTitleChip(
                    emoji = levelPerks.equippedTitleMilestone.titleEmoji,
                    title = levelPerks.equippedTitleMilestone.title,
                    frame = levelPerks.equippedFrame,
                    compact = true
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StampMoodChip(tier = myProfile?.lastStampTier, prefix = "오늘 · ")
                    Text(
                        text = if (personalStreak > 0) "🔥 ${personalStreak}일 연속" else "스탬프 도전 중",
                        fontSize = 10.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = subInk,
                        maxLines = 1
                    )
                }
                if (activePresence != null) {
                    ActivityPresencePill(presence = activePresence, nowMs = nowMs)
                }
            }
            Text(
                text = "프로필 ›",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ItvGreen
            )
        }
    }
}

@Composable
private fun FriendStreakCompactRow(
    item: FriendStreakViewItem,
    isBusy: Boolean,
    onNudgeClick: () -> Unit,
    onKnockClick: () -> Unit,
    onProfileClick: (() -> Unit)? = null,
    nowMs: Long = System.currentTimeMillis()
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val knockAccent = if (isDark) Color(0xFFFFB870) else Color(0xFFC45B0E)
    val knockBg = if (isDark) Color(0xFF38271B) else Color(0xFFFFF3E6)
    val starColor = if (isDark) Color(0xFFF6C65B) else Color(0xFFD98B12)
    val profile = item.friendProfile
    val friendName = profile?.displayName ?: "친구"
    val level = profile?.level ?: 1
    val friendPerks = remember(level, profile?.equippedTitleLevel, profile?.equippedFrameId) {
        LevelRewardPolicy.buildPerks(
            level = level,
            selectedTitleLevel = profile?.equippedTitleLevel,
            selectedFrameId = profile?.equippedFrameId
        )
    }
    val activePresence = FriendStreakPolicy.resolveActivePresence(item.activityPresence, nowMs)
    val isFriendActive = FriendStreakPolicy.isFriendActivelyUsingPhone(item.activityPresence, nowMs)
    val knockCooldownMs = FriendStreakPolicy.knockCooldownRemainingMs(item.lastSentKnockAtMs, nowMs)
    val canKnockNow = isFriendActive && knockCooldownMs == 0L
    val knockLabel = when {
        knockCooldownMs > 0L -> {
            val mins = ((knockCooldownMs + 59_999L) / 60_000L).coerceAtLeast(1L)
            "${mins}분"
        }
        isFriendActive -> "똑똑 👋"
        else -> "똑똑"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onProfileClick != null) Modifier.clickable(onClick = onProfileClick) else Modifier),
        shape = RoundedCornerShape(12.dp),
        color = ItvInsetSurface,
        border = BorderStroke(
            0.9.dp,
            when {
                item.isFavorite -> starColor.copy(alpha = 0.55f)
                item.didBothCompleteLatestDay -> ItvGreen.copy(alpha = 0.50f)
                else -> ItvLine.copy(alpha = 0.78f)
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FriendStampProfileAvatar(
                tier = profile?.lastStampTier,
                characterId = profile?.characterId,
                size = 42.dp,
                borderWidth = 1.4.dp,
                profileFrame = friendPerks.equippedFrame
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (item.isFavorite) {
                        Text(
                            text = "★",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = starColor
                        )
                    }
                    Text(
                        text = friendName,
                        fontSize = 12.8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "Lv.$level",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = subInk,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                LevelTitleChip(
                    emoji = friendPerks.equippedTitleMilestone.titleEmoji,
                    title = friendPerks.equippedTitleMilestone.title,
                    frame = friendPerks.equippedFrame,
                    compact = true
                )

                if (activePresence != null) {
                    ActivityPresencePill(presence = activePresence, nowMs = nowMs)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (item.canNudgeToday && !isBusy) ItvCardSurface else ItvInsetSurface,
                    border = BorderStroke(
                        0.9.dp,
                        if (item.canNudgeToday && !isBusy) ItvGreen.copy(alpha = 0.65f) else ItvLine
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = item.canNudgeToday && !isBusy, onClick = onNudgeClick)
                ) {
                    Text(
                        text = if (item.canNudgeToday) "응원 💌" else "응원 완료",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (item.canNudgeToday && !isBusy) ItvGreen else subInk,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (canKnockNow && !isBusy) knockBg else ItvInsetSurface,
                    border = BorderStroke(
                        0.9.dp,
                        if (canKnockNow && !isBusy) knockAccent.copy(alpha = 0.65f) else ItvLine
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isBusy, onClick = onKnockClick)
                ) {
                    Text(
                        text = knockLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (canKnockNow && !isBusy) knockAccent else subInk,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * 친구 다이얼로그의 액션 핸들러.
 * 실제 화면에서는 [FriendStreakRepository]를 호출하고,
 * 테스트 탭 미리보기에서는 Firestore를 건드리지 않는 로컬 인메모리 구현체를 주입해
 * 단 하나의 [FriendTogetherDialog] Composable을 100% 동일하게 재사용합니다.
 */
internal data class FriendTogetherActions(
    val sendFriendRequestByCode: suspend (rawCode: String) -> Result<String>,
    val acceptFriendRequest: suspend (request: FriendRequestItem) -> Result<String>,
    val declineFriendRequest: suspend (request: FriendRequestItem) -> Result<String>,
    val cancelSentRequest: suspend (request: FriendRequestItem) -> Result<String>,
    val sendNudge: suspend (pairId: String, message: String) -> Result<String>,
    val sendKnock: suspend (friendUid: String, friendName: String) -> Result<String>,
    val toggleFavorite: suspend (friendUid: String, friendName: String) -> Result<String>,
    val removeFriend: suspend (pairId: String) -> Result<String>,
    val setActivitySharingEnabled: suspend (enabled: Boolean) -> Result<String>,
    val setFriendKnockReceiveEnabled: suspend (enabled: Boolean) -> Result<String>
)

internal fun defaultFriendTogetherActions(
    context: Context,
    currentUser: UserProfile?
): FriendTogetherActions = FriendTogetherActions(
    sendFriendRequestByCode = { rawCode ->
        val user = currentUser ?: return@FriendTogetherActions Result.failure(
            IllegalStateException("소셜 로그인 후 이용할 수 있어요.")
        )
        FriendStreakRepository.sendFriendRequestByCode(context, user, rawCode)
    },
    acceptFriendRequest = { req ->
        val user = currentUser ?: return@FriendTogetherActions Result.failure(
            IllegalStateException("소셜 로그인 후 이용할 수 있어요.")
        )
        FriendStreakRepository.acceptFriendRequest(user, req)
    },
    declineFriendRequest = { req -> FriendStreakRepository.declineFriendRequest(req) },
    cancelSentRequest = { req -> FriendStreakRepository.cancelSentRequest(req) },
    sendNudge = { pairId, msg -> FriendStreakRepository.sendNudge(pairId, msg) },
    sendKnock = { friendUid, friendName ->
        FriendStreakRepository.sendFriendKnock(currentUser, friendUid, friendName)
    },
    toggleFavorite = { friendUid, friendName ->
        FriendStreakRepository.toggleFriendFavorite(context, friendUid, friendName)
    },
    removeFriend = { pairId -> FriendStreakRepository.removeFriend(pairId) },
    setActivitySharingEnabled = { enabled -> FriendStreakRepository.setActivitySharingEnabled(context, enabled) },
    setFriendKnockReceiveEnabled = { enabled -> FriendStreakRepository.setFriendKnockReceiveEnabled(context, enabled) }
)

/**
 * 친구 관리 · 친구 코드 입력/공유 · 받은/보낸 요청 수락·거절 전체 다이얼로그.
 */
@Composable
internal fun FriendTogetherDialog(
    socialState: FriendSocialState,
    currentUser: UserProfile?,
    initialTab: Int = 0,
    prefilledInviteCode: String? = null,
    onOpenAccountSettings: () -> Unit = {},
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    actions: FriendTogetherActions? = null,
    autoRefreshOnOpen: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultActions = remember(context, currentUser) {
        defaultFriendTogetherActions(context, currentUser)
    }
    val resolvedActions = actions ?: defaultActions
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val isSocialSignedIn = currentUser != null && !currentUser.isAnonymous

    var selectedTab by remember(initialTab, prefilledInviteCode) {
        mutableIntStateOf(if (!prefilledInviteCode.isNullOrBlank()) 1 else initialTab.coerceIn(0, 3))
    }
    var codeInput by remember(prefilledInviteCode) {
        mutableStateOf(prefilledInviteCode.orEmpty())
    }
    var actionNotice by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var nudgeTarget by remember { mutableStateOf<FriendStreakViewItem?>(null) }
    var removeTarget by remember { mutableStateOf<FriendStreakViewItem?>(null) }
    var viewingMyProfile by remember { mutableStateOf(false) }
    var viewingFriendPairId by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    LaunchedEffect(isSocialSignedIn, autoRefreshOnOpen) {
        if (isSocialSignedIn && autoRefreshOnOpen) {
            onRefresh()
        }
    }

    val levelCustomFlow by LevelRewardStore.customization.collectAsState()
    val localLevelCustom = levelCustomFlow ?: remember(context) { LevelRewardStore.getCustomization(context) }
    val localRewardFlow by UserRewardStore.rewardState.collectAsState()
    val localUserReward = localRewardFlow ?: remember(context) { UserRewardStore.getReward(context) }

    // 실제 친구 창(autoRefreshOnOpen == true)에서는 캐릭터 탭에서 방금 장착한 칭호·테두리를
    // Firestore 재동기화 전에도 내 프로필·설정 미리보기에 즉시 반영합니다.
    val effectiveMyProfile = remember(
        socialState.myProfile,
        localLevelCustom,
        localUserReward.currentLevel,
        autoRefreshOnOpen
    ) {
        val base = socialState.myProfile
        if (!autoRefreshOnOpen) {
            base
        } else if (base != null) {
            val effectiveLevel = maxOf(base.level, localUserReward.currentLevel)
            val perks = LevelRewardPolicy.buildPerks(
                level = effectiveLevel,
                selectedTitleLevel = localLevelCustom.selectedTitleLevel ?: base.equippedTitleLevel,
                selectedFrameId = localLevelCustom.selectedFrameId ?: base.equippedFrameId
            )
            base.copy(
                level = effectiveLevel,
                equippedTitleLevel = perks.equippedTitleMilestone.requiredLevel,
                equippedFrameId = perks.equippedFrame.id
            )
        } else {
            null
        }
    }

    val receivedCheersToday = remember(socialState.friends) {
        socialState.friends.mapNotNull { item ->
            val msg = item.receivedNudgeToday ?: return@mapNotNull null
            (item.friendProfile?.displayName ?: "친구") to msg
        }
    }

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "친구",
        icon = "👥",
        subtitle = "함께 스트릭 · 하루 1회 응원",
        widthFraction = 0.93f,
        maxHeight = 640.dp,
        scrollable = false,
        headerActions = if (isSocialSignedIn) {
            {
                ItvTactileButton(
                    onClick = { if (!socialState.isLoading) onRefresh() },
                    enabled = !socialState.isLoading,
                    shape = CircleShape,
                    containerColor = ItvCardSurface,
                    contentColor = subInk,
                    borderColor = ItvInkBorder,
                    shadowColor = ItvInkShadow,
                    borderWidth = 1.4.dp,
                    shadowOffsetX = 1.dp,
                    shadowOffsetY = 2.dp,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (socialState.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = ItvGreen
                            )
                        } else {
                            Text(
                                text = "↻",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = subInk
                            )
                        }
                    }
                }
            }
        } else null,
        confirmLabel = null
    ) {
        if (!isSocialSignedIn) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = ItvInsetSurface,
                border = BorderStroke(1.dp, ItvLine)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "게스트 상태에서는 친구 기능을 사용할 수 없어요.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk
                    )
                    Text(
                        text = "카카오·구글·네이버 중 어떤 계정이든 로그인하면 친구 코드로 서로 연결하고, 매일 아침 스탬프를 함께 이어가며 하루 1회 응원 메시지를 주고받을 수 있어요.\n(수면 시각·앱 사용 내역은 공유되지 않아요)",
                        fontSize = 11.8.sp,
                        color = subInk
                    )
                    ItvTactileButton(
                        onClick = {
                            onDismiss()
                            onOpenAccountSettings()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        containerColor = ItvGreen,
                        contentColor = Color.White,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.6.dp,
                        shadowOffsetX = 1.5.dp,
                        shadowOffsetY = 3.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "소셜 계정 연동하기",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
            return@ItvTactileDialog
        }

        // 4-Tab Switcher inside a crisp recessed segmented tray
        val tabLabels = listOf(
            "친구 (${socialState.friends.size})",
            "친구 추가",
            "요청 (${socialState.incomingRequests.size + socialState.outgoingRequests.size})",
            "설정"
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = ItvInsetSurface,
            border = BorderStroke(1.dp, ItvLine)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                tabLabels.forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (active) ItvGreen else Color.Transparent,
                        border = if (active) BorderStroke(1.dp, ItvInkBorder.copy(alpha = 0.55f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .clickable {
                                selectedTab = idx
                                actionNotice = null
                            }
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.2.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (active) Color.White else textInk,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 3.dp)
                        )
                    }
                }
            }
        }

                socialState.errorMessage?.let { err ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(onClick = onRefresh),
                        shape = RoundedCornerShape(11.dp),
                        color = if (isDark) Color(0xFF3A1F1F) else Color(0xFFFDECEC)
                    ) {
                        Text(
                            text = "⚠ $err (탭해서 다시 시도)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD14B3F),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                actionNotice?.let { (isSuccess, msg) ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(11.dp),
                        color = if (isSuccess) {
                            if (isDark) Color(0xFF1F3828) else Color(0xFFE7F6EC)
                        } else {
                            if (isDark) Color(0xFF3A1F1F) else Color(0xFFFDECEC)
                        }
                    ) {
                        Text(
                            text = msg,
                            fontSize = 11.8.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSuccess) ItvGreen else Color(0xFFD14B3F),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                val isInitialLoading = socialState.isLoading ||
                    (autoRefreshOnOpen && socialState.lastSyncedAtMs == 0L && socialState.errorMessage == null)
                val showInlineRefreshBanner = socialState.isLoading && when (selectedTab) {
                    0 -> socialState.friends.isNotEmpty()
                    1 -> socialState.myProfile?.friendCode != null
                    2 -> socialState.incomingRequests.isNotEmpty() || socialState.outgoingRequests.isNotEmpty()
                    else -> true
                }
                if (showInlineRefreshBanner) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = ItvGreen.copy(alpha = if (isDark) 0.16f else 0.09f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.8.dp,
                                color = ItvGreen
                            )
                            Text(
                                text = "친구 정보를 불러오는 중...",
                                fontSize = 11.4.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDark) Color(0xFF9EE6B6) else ItvGreen
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val myName = effectiveMyProfile?.displayName ?: currentUser.displayName ?: "나"
                    when (selectedTab) {
                        0 -> {
                            MyFriendProfileCard(
                                myProfile = effectiveMyProfile,
                                fallbackName = myName,
                                isActivitySharingEnabled = socialState.isActivitySharingEnabled,
                                myActivityPresence = socialState.myActivityPresence,
                                nowMs = nowMs,
                                onProfileClick = { viewingMyProfile = true }
                            )

                            // 오늘 도착한 친구 응원 배너
                            if (receivedCheersToday.isNotEmpty()) {
                                val (senderName, cheerMsg) = receivedCheersToday.first()
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isDark) Color(0xFF213127) else Color(0xFFF0FAF2),
                                    border = BorderStroke(1.dp, ItvGreen.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 11.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("💌", fontSize = 15.sp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${senderName}님의 오늘 응원",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = ItvGreen
                                            )
                                            Text(
                                                text = cheerMsg,
                                                fontSize = 12.sp,
                                                color = textInk,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            if (socialState.friends.isEmpty() && isInitialLoading) {
                                FriendLoadingPlaceholder(
                                    title = "친구 목록을 불러오는 중...",
                                    subtitle = "함께하는 친구와 오늘 스탬프 현황을 가져오고 있어요.",
                                    textInk = textInk,
                                    subInk = subInk
                                )
                            } else if (socialState.friends.isEmpty()) {
                                EmptyFriendPlaceholder(
                                    title = "아직 함께하는 친구가 없어요",
                                    subtitle = "'친구 추가' 탭에서 친구 코드를 입력하거나 내 초대 링크를 보내보세요.",
                                    textInk = textInk,
                                    subInk = subInk
                                )
                            } else {
                                val sortedFriends = remember(socialState.friends) {
                                    FriendStreakPolicy.sortFriendViewItems(socialState.friends)
                                }
                                val favoriteFriends = remember(sortedFriends) {
                                    sortedFriends.filter { it.isFavorite }
                                }
                                val regularFriends = remember(sortedFriends) {
                                    sortedFriends.filterNot { it.isFavorite }
                                }
                                val favHeaderColor = if (isDark) Color(0xFFF6C65B) else Color(0xFFB8710B)
                                val handleKnockClick: (FriendStreakViewItem) -> Unit = { item ->
                                    val friendName = item.friendProfile?.displayName ?: "친구"
                                    val remainMs = FriendStreakPolicy.knockCooldownRemainingMs(item.lastSentKnockAtMs, nowMs)
                                    when {
                                        !FriendStreakPolicy.isFriendActivelyUsingPhone(item.activityPresence, nowMs) -> {
                                            actionNotice = false to "${friendName}님이 지금 쉬고 있거나 활동 공유가 꺼져 있어 똑똑을 보낼 수 없어요."
                                        }
                                        remainMs > 0L -> {
                                            val mins = ((remainMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                                            actionNotice = false to "이미 똑똑을 보냈어요. 약 ${mins}분 뒤에 다시 똑똑할 수 있어요."
                                        }
                                        else -> {
                                            scope.launch {
                                                val res = resolvedActions.sendKnock(item.friendUid, friendName)
                                                actionNotice = res.fold(
                                                    onSuccess = { true to it },
                                                    onFailure = { false to (it.message ?: "똑똑을 보내지 못했어요.") }
                                                )
                                            }
                                        }
                                    }
                                }

                                if (favoriteFriends.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "★ 즐겨찾기 (${favoriteFriends.size})",
                                            fontSize = 11.2.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = favHeaderColor
                                        )
                                        favoriteFriends.forEach { item ->
                                            FriendStreakCompactRow(
                                                item = item,
                                                isBusy = socialState.isBusyAction,
                                                onNudgeClick = { nudgeTarget = item },
                                                onKnockClick = { handleKnockClick(item) },
                                                onProfileClick = { viewingFriendPairId = item.friendship.pairId },
                                                nowMs = nowMs
                                            )
                                        }
                                    }
                                }

                                if (regularFriends.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (favoriteFriends.isNotEmpty()) {
                                                "친구 (${regularFriends.size}) · 가나다순"
                                            } else {
                                                "친구 (${regularFriends.size}) · 가나다순 · 프로필에서 즐겨찾기 가능"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = subInk
                                        )
                                        regularFriends.forEach { item ->
                                            FriendStreakCompactRow(
                                                item = item,
                                                isBusy = socialState.isBusyAction,
                                                onNudgeClick = { nudgeTarget = item },
                                                onKnockClick = { handleKnockClick(item) },
                                                onProfileClick = { viewingFriendPairId = item.friendship.pairId },
                                                nowMs = nowMs
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            val myCode = socialState.myProfile?.friendCode
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = ItvInsetSurface,
                                border = BorderStroke(1.dp, ItvLine)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("내 친구 코드 공유하기", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = textInk)
                                    if (myCode != null) {
                                        Text(
                                            text = myCode,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 2.sp,
                                            color = ItvGreen
                                        )
                                    } else {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = ItvGreen
                                            )
                                            Text(
                                                text = "내 친구 코드 불러오는 중...",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ItvGreen
                                            )
                                        }
                                    }
                                    Text(
                                        text = "카카오·구글·네이버 어떤 계정으로 로그인했든 코드나 링크로 바로 연결돼요. 수면 시각·앱 사용 내역은 공유되지 않습니다.",
                                        fontSize = 11.sp,
                                        color = subInk
                                    )
                                    if (myCode != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ItvTactileButton(
                                                onClick = { copyFriendCode(context, myCode) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(11.dp),
                                                containerColor = ItvCardSurface,
                                                contentColor = textInk,
                                                borderColor = ItvInkBorder,
                                                shadowColor = ItvInkShadow,
                                                borderWidth = 1.4.dp,
                                                shadowOffsetX = 1.dp,
                                                shadowOffsetY = 2.5.dp
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("코드 복사", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            ItvTactileButton(
                                                onClick = { shareFriendInvite(context, myName, myCode) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(11.dp),
                                                containerColor = ItvGreen,
                                                contentColor = Color.White,
                                                borderColor = ItvInkBorder,
                                                shadowColor = ItvInkShadow,
                                                borderWidth = 1.4.dp,
                                                shadowOffsetX = 1.dp,
                                                shadowOffsetY = 2.5.dp
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("카톡·링크 공유", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = ItvInsetSurface,
                                border = BorderStroke(1.dp, ItvLine)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("친구 코드 입력해서 요청 보내기", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = textInk)
                                    OutlinedTextField(
                                        value = codeInput,
                                        onValueChange = { codeInput = it.take(64) },
                                        placeholder = { Text("예: ABC234 또는 초대 링크 붙여넣기", fontSize = 12.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    ItvTactileButton(
                                        onClick = {
                                            if (socialState.isBusyAction) return@ItvTactileButton
                                            scope.launch {
                                                val res = resolvedActions.sendFriendRequestByCode(codeInput)
                                                res.onSuccess { msg ->
                                                    codeInput = ""
                                                    actionNotice = true to msg
                                                }.onFailure { err ->
                                                    actionNotice = false to (err.message ?: "요청을 보내지 못했어요.")
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        containerColor = ItvGreen,
                                        contentColor = Color.White,
                                        borderColor = ItvInkBorder,
                                        shadowColor = ItvInkShadow,
                                        borderWidth = 1.6.dp,
                                        shadowOffsetX = 1.5.dp,
                                        shadowOffsetY = 3.dp
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (socialState.isBusyAction) "처리 중..." else "친구 요청 보내기",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            if (socialState.incomingRequests.isEmpty() && socialState.outgoingRequests.isEmpty() && isInitialLoading) {
                                FriendLoadingPlaceholder(
                                    title = "친구 요청을 불러오는 중...",
                                    subtitle = "받은 요청과 보낸 요청을 확인하고 있어요.",
                                    textInk = textInk,
                                    subInk = subInk
                                )
                            } else if (socialState.incomingRequests.isEmpty() && socialState.outgoingRequests.isEmpty()) {
                                EmptyFriendPlaceholder(
                                    title = "대기 중인 친구 요청이 없어요",
                                    subtitle = "친구가 요청을 보내면 여기에서 바로 수락할 수 있어요.",
                                    textInk = textInk,
                                    subInk = subInk
                                )
                            } else {
                                if (socialState.incomingRequests.isNotEmpty()) {
                                    Text("받은 친구 요청", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = textInk)
                                    socialState.incomingRequests.forEach { req ->
                                        IncomingRequestRow(
                                            request = req,
                                            isBusy = socialState.isBusyAction,
                                            onAccept = {
                                                scope.launch {
                                                    val res = resolvedActions.acceptFriendRequest(req)
                                                    actionNotice = res.fold(
                                                        onSuccess = { true to it },
                                                        onFailure = { false to (it.message ?: "수락 실패") }
                                                    )
                                                }
                                            },
                                            onDecline = {
                                                scope.launch {
                                                    val res = resolvedActions.declineFriendRequest(req)
                                                    actionNotice = res.fold(
                                                        onSuccess = { true to it },
                                                        onFailure = { false to (it.message ?: "거절 실패") }
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }

                                if (socialState.outgoingRequests.isNotEmpty()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text("보낸 친구 요청", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = textInk)
                                    socialState.outgoingRequests.forEach { req ->
                                        OutgoingRequestRow(
                                            request = req,
                                            isBusy = socialState.isBusyAction,
                                            onCancel = {
                                                scope.launch {
                                                    val res = resolvedActions.cancelSentRequest(req)
                                                    actionNotice = res.fold(
                                                        onSuccess = { true to it },
                                                        onFailure = { false to (it.message ?: "취소 실패") }
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        3 -> {
                            FriendSettingsTabContent(
                                myProfile = effectiveMyProfile,
                                fallbackName = myName,
                                isActivitySharingEnabled = socialState.isActivitySharingEnabled,
                                isFriendKnockReceiveEnabled = socialState.isFriendKnockReceiveEnabled,
                                myActivityPresence = socialState.myActivityPresence,
                                isBusy = socialState.isBusyAction,
                                nowMs = nowMs,
                                onToggleActivitySharing = { nextEnabled ->
                                    scope.launch {
                                        val res = resolvedActions.setActivitySharingEnabled(nextEnabled)
                                        actionNotice = res.fold(
                                            onSuccess = { true to it },
                                            onFailure = { false to (it.message ?: "설정을 변경하지 못했어요.") }
                                        )
                                    }
                                },
                                onToggleFriendKnockReceive = { nextEnabled ->
                                    scope.launch {
                                        val res = resolvedActions.setFriendKnockReceiveEnabled(nextEnabled)
                                        actionNotice = res.fold(
                                            onSuccess = { true to it },
                                            onFailure = { false to (it.message ?: "설정을 변경하지 못했어요.") }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
    }

    nudgeTarget?.let { target ->
        FriendNudgePickerDialog(
            friendName = target.friendProfile?.displayName ?: "친구",
            onSelectMessage = { msg ->
                nudgeTarget = null
                scope.launch {
                    val res = resolvedActions.sendNudge(target.friendship.pairId, msg)
                    actionNotice = res.fold(
                        onSuccess = { true to it },
                        onFailure = { false to (it.message ?: "응원을 보내지 못했어요.") }
                    )
                }
            },
            onDismiss = { nudgeTarget = null }
        )
    }

    removeTarget?.let { target ->
        val name = target.friendProfile?.displayName ?: "친구"
        ItvTactileConfirmDialog(
            onDismiss = { removeTarget = null },
            title = "친구 해제",
            message = "${name}님과의 함께 스트릭 연결을 해제할까요?\n개인 기록과 개인 스트릭은 그대로 유지돼요.",
            confirmLabel = "해제",
            confirmDestructive = true,
            onConfirm = {
                val pairId = target.friendship.pairId
                removeTarget = null
                scope.launch {
                    val res = resolvedActions.removeFriend(pairId)
                    actionNotice = res.fold(
                        onSuccess = { true to it },
                        onFailure = { false to (it.message ?: "해제하지 못했어요") }
                    )
                }
            }
        )
    }

    if (viewingMyProfile && isSocialSignedIn) {
        val fallbackName = currentUser.displayName?.takeIf { it.isNotBlank() } ?: "나"
        FriendProfileDetailDialog(
            isSelf = true,
            profile = effectiveMyProfile,
            fallbackName = fallbackName,
            friendItem = null,
            activityPresence = if (socialState.isActivitySharingEnabled) socialState.myActivityPresence else null,
            isActivitySharingEnabled = socialState.isActivitySharingEnabled,
            nowMs = nowMs,
            isBusy = socialState.isBusyAction,
            onNudgeClick = null,
            onRemoveClick = null,
            onDismiss = { viewingMyProfile = false }
        )
    }

    viewingFriendPairId?.let { pairId ->
        val freshItem = socialState.friends.firstOrNull { it.friendship.pairId == pairId }
        if (freshItem == null) {
            viewingFriendPairId = null
        } else {
            FriendProfileDetailDialog(
                isSelf = false,
                profile = freshItem.friendProfile,
                fallbackName = freshItem.friendProfile?.displayName ?: "친구",
                friendItem = freshItem,
                activityPresence = freshItem.activityPresence,
                isActivitySharingEnabled = true,
                isFavorite = freshItem.isFavorite,
                nowMs = nowMs,
                isBusy = socialState.isBusyAction,
                onToggleFavoriteClick = {
                    val friendName = freshItem.friendProfile?.displayName ?: "친구"
                    scope.launch {
                        val res = resolvedActions.toggleFavorite(freshItem.friendUid, friendName)
                        actionNotice = res.fold(
                            onSuccess = { true to it },
                            onFailure = { false to (it.message ?: "즐겨찾기를 변경하지 못했어요.") }
                        )
                    }
                },
                onNudgeClick = {
                    viewingFriendPairId = null
                    nudgeTarget = freshItem
                },
                onRemoveClick = {
                    viewingFriendPairId = null
                    removeTarget = freshItem
                },
                onDismiss = { viewingFriendPairId = null }
            )
        }
    }
}

@Composable
private fun FriendSettingsTabContent(
    myProfile: PublicFriendProfile?,
    fallbackName: String,
    isActivitySharingEnabled: Boolean,
    isFriendKnockReceiveEnabled: Boolean,
    myActivityPresence: FriendActivityPresence?,
    isBusy: Boolean,
    nowMs: Long,
    onToggleActivitySharing: (Boolean) -> Unit,
    onToggleFriendKnockReceive: (Boolean) -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val activePresence = if (isActivitySharingEnabled) {
        FriendStreakPolicy.resolveActivePresence(myActivityPresence, nowMs)
    } else {
        null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ItvInsetSurface,
        border = BorderStroke(
            1.dp,
            if (isActivitySharingEnabled) ItvGreen.copy(alpha = 0.55f) else ItvLine
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "사용 카테고리 공유",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = textInk
                    )
                    Text(
                        text = "친구 탭과 내 프로필에 지금 하는 큰 활동 카테고리(숏폼·영상·게임·휴식 등)와 경과 시간을 표시해요.",
                        fontSize = 11.2.sp,
                        color = subInk
                    )
                }
                Switch(
                    checked = isActivitySharingEnabled,
                    onCheckedChange = { if (!isBusy) onToggleActivitySharing(it) },
                    enabled = !isBusy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ItvGreen
                    )
                )
            }

            // 친구 화면 미리보기 박스
            val previewLevel = myProfile?.level ?: 1
            val previewPerks = remember(previewLevel, myProfile?.equippedTitleLevel, myProfile?.equippedFrameId) {
                LevelRewardPolicy.buildPerks(
                    level = previewLevel,
                    selectedTitleLevel = myProfile?.equippedTitleLevel,
                    selectedFrameId = myProfile?.equippedFrameId
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                color = ItvCardSurface,
                border = BorderStroke(0.9.dp, ItvLine.copy(alpha = 0.85f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    FriendStampProfileAvatar(
                        tier = myProfile?.lastStampTier,
                        characterId = myProfile?.characterId,
                        size = 44.dp,
                        borderWidth = 1.4.dp,
                        profileFrame = previewPerks.equippedFrame
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "${myProfile?.displayName?.ifBlank { fallbackName } ?: fallbackName} · 친구에게 보이는 상태",
                            fontSize = 11.2.sp,
                            fontWeight = FontWeight.Bold,
                            color = textInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LevelTitleChip(
                            emoji = previewPerks.equippedTitleMilestone.titleEmoji,
                            title = previewPerks.equippedTitleMilestone.title,
                            frame = previewPerks.equippedFrame,
                            compact = true
                        )
                        if (activePresence != null) {
                            ActivityPresencePill(presence = activePresence, nowMs = nowMs)
                        } else if (isActivitySharingEnabled) {
                            Text(
                                text = "🌿 활동 카테고리를 준비 중이에요 (잠시 후 표시)",
                                fontSize = 10.8.sp,
                                color = ItvGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Text(
                                text = "현재 꺼짐 · 친구에게 내 활동 상태가 보이지 않아요",
                                fontSize = 10.8.sp,
                                color = subInk
                            )
                        }
                    }
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ItvInsetSurface,
        border = BorderStroke(
            1.dp,
            if (isFriendKnockReceiveEnabled) ItvGreen.copy(alpha = 0.55f) else ItvLine
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "친구 '똑똑' 알림 받기",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = textInk
                )
                Text(
                    text = "친구가 똑똑을 보내면 개입 가능한 순간 바로 부드러운 사전 개입으로 알려줘요. 일반 개입·격상 횟수에는 영향을 주지 않아요.",
                    fontSize = 11.2.sp,
                    color = subInk
                )
            }
            Switch(
                checked = isFriendKnockReceiveEnabled,
                onCheckedChange = { if (!isBusy) onToggleFriendKnockReceive(it) },
                enabled = !isBusy,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ItvGreen
                )
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "프라이버시 보호 기준",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = textInk
            )
            Text(
                text = "• 서로 수락한 친구에게만 표시되며, 비친구·외부는 절대 조회할 수 없어요.",
                fontSize = 11.sp,
                color = subInk
            )
            Text(
                text = "• 숏폼·영상·게임·SNS·음악·웹·문서·취침 준비·휴식 같은 큰 카테고리만 공유돼요.",
                fontSize = 11.sp,
                color = subInk
            )
            Text(
                text = "• 개별 앱 이름, 은행·금융·의료 앱, 시청 콘텐츠, 대화 내용, 수면 시각은 절대 공유되지 않아요.",
                fontSize = 11.sp,
                color = subInk
            )
            Text(
                text = "• 스위치를 끄면 서버에서 즉시 삭제되며, 앱을 닫아도 20분 뒤 자동으로 사라져요.",
                fontSize = 11.sp,
                color = subInk
            )
        }
    }
}

/**
 * 내 프로필(친구에게 보이는 모습) 및 친구 프로필 상세 확인 다이얼로그.
 * - 오늘의 스탬프 얼굴을 크게 표시하며, 얼굴을 탭하면 해당 스탬프 표정 리액션을 재생합니다(유휴 시 0fps).
 * - 수면 시각·개별 앱 이름은 절대 노출하지 않고 공개 스트릭·레벨·스탬프 표정과(허용 시) 활동 카테고리만 보여줍니다.
 */
@Composable
private fun FriendProfileDetailDialog(
    isSelf: Boolean,
    profile: PublicFriendProfile?,
    fallbackName: String,
    friendItem: FriendStreakViewItem?,
    activityPresence: FriendActivityPresence?,
    isActivitySharingEnabled: Boolean,
    isFavorite: Boolean = false,
    nowMs: Long,
    isBusy: Boolean,
    onToggleFavoriteClick: (() -> Unit)? = null,
    onNudgeClick: (() -> Unit)?,
    onRemoveClick: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val starAccent = if (isDark) Color(0xFFF6C65B) else Color(0xFFC47A0E)
    val starBg = if (isDark) Color(0xFF3A311B) else Color(0xFFFFF6DE)
    val scope = rememberCoroutineScope()

    val displayName = profile?.displayName?.ifBlank { fallbackName } ?: fallbackName
    val level = profile?.level ?: 1
    val detailPerks = remember(level, profile?.equippedTitleLevel, profile?.equippedFrameId) {
        LevelRewardPolicy.buildPerks(
            level = level,
            selectedTitleLevel = profile?.equippedTitleLevel,
            selectedFrameId = profile?.equippedFrameId
        )
    }
    val personalStreak = profile?.currentStreak ?: 0
    val bestPersonalStreak = profile?.bestStreak ?: personalStreak
    val tier = profile?.lastStampTier
    val hasStamp = FriendStreakPolicy.isDisplayableStampTier(tier)
    val reactionAnim = remember(profile?.uid, tier) { Animatable(0f) }

    LaunchedEffect(profile?.uid, tier) {
        if (hasStamp) {
            reactionAnim.snapTo(0f)
            reactionAnim.animateTo(1f, animationSpec = tween(durationMillis = 1050, easing = LinearEasing))
            reactionAnim.snapTo(0f)
        }
    }

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = if (isSelf) "내 프로필" else "친구 프로필",
        icon = "🐾",
        subtitle = if (isSelf) "친구에게 보이는 나의 모습" else displayName,
        widthFraction = 0.89f,
        bodyHorizontalAlignment = Alignment.CenterHorizontally,
        headerActions = if (!isSelf && onToggleFavoriteClick != null) {
            {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isFavorite) starBg else ItvCardSurface,
                    border = BorderStroke(
                        1.1.dp,
                        if (isFavorite) starAccent.copy(alpha = 0.72f) else ItvInkBorder.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = !isBusy, onClick = onToggleFavoriteClick)
                ) {
                    Text(
                        text = if (isFavorite) "★ 즐겨찾기" else "☆ 즐겨찾기",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isFavorite) starAccent else subInk,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        } else null,
        confirmLabel = "닫기"
    ) {

                // 오늘의 스탬프 얼굴 + 장착된 레벨 프로필 테두리 (탭하면 반응 재생)
                FriendStampProfileAvatar(
                    tier = tier,
                    characterId = profile?.characterId,
                    size = 102.dp,
                    reactionPhase = reactionAnim.value,
                    borderWidth = 2.4.dp,
                    profileFrame = detailPerks.equippedFrame,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = hasStamp) {
                            scope.launch {
                                reactionAnim.snapTo(0f)
                                reactionAnim.animateTo(
                                    1f,
                                    animationSpec = tween(durationMillis = 1050, easing = LinearEasing)
                                )
                                reactionAnim.snapTo(0f)
                            }
                        }
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = displayName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = textInk
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ItvInsetSurface,
                            border = BorderStroke(0.9.dp, ItvLine)
                        ) {
                            Text(
                                text = "Lv.$level",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = subInk,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    LevelTitleChip(
                        emoji = detailPerks.equippedTitleMilestone.titleEmoji,
                        title = detailPerks.equippedTitleMilestone.title,
                        frame = detailPerks.equippedFrame
                    )
                    Text(
                        text = "${detailPerks.equippedFrame.emoji} ${detailPerks.equippedFrame.title}",
                        fontSize = 10.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = subInk
                    )
                    StampMoodChip(tier = tier, prefix = "오늘의 스탬프 · ")
                    Text(
                        text = if (hasStamp) {
                            "스탬프 얼굴을 탭해 표정 보기 · 매일 아침 스탬프에 따라 바뀌어요"
                        } else {
                            "아침 스탬프가 확정되면 프로필 얼굴이 자동으로 바뀌어요"
                        },
                        fontSize = 10.8.sp,
                        color = subInk,
                        textAlign = TextAlign.Center
                    )
                }

                // 실시간 활동 카테고리 상태 배너 (허용된 친구 또는 내 공유 ON 시 표시)
                val activePresence = FriendStreakPolicy.resolveActivePresence(activityPresence, nowMs)
                if (activePresence != null) {
                    val presenceAccent = when (activePresence.category) {
                        FriendActivityCategory.RESTING -> if (isDark) Color(0xFF9EA6A0) else Color(0xFF525654)
                        FriendActivityCategory.BEDTIME_PREP -> if (isDark) Color(0xFF9FB4FF) else Color(0xFF4757A8)
                        else -> ItvGreen
                    }
                    val presenceBg = when (activePresence.category) {
                        FriendActivityCategory.RESTING -> if (isDark) Color(0xFF2A2D2B) else Color(0xFFECEEED)
                        FriendActivityCategory.BEDTIME_PREP -> if (isDark) Color(0xFF21263D) else Color(0xFFEEF1FF)
                        else -> if (isDark) Color(0xFF1D3025) else Color(0xFFECF9F0)
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = presenceBg,
                        border = BorderStroke(1.dp, presenceAccent.copy(alpha = 0.48f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Canvas(modifier = Modifier.size(7.dp)) {
                                drawCircle(color = presenceAccent)
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = "지금 활동",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = presenceAccent
                                )
                                Text(
                                    text = FriendStreakPolicy.formatDetailedActivityStatus(activePresence, nowMs),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textInk
                                )
                            }
                        }
                    }
                } else if (isSelf && !isActivitySharingEnabled) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ItvInsetSurface,
                        border = BorderStroke(0.9.dp, ItvLine)
                    ) {
                        Text(
                            text = "사용 카테고리 공유 꺼짐 · '설정' 탭에서 켤 수 있어요",
                            fontSize = 11.2.sp,
                            color = subInk,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                // 공개 스트릭 지표 카드
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileStatTile(
                        label = "개인 스트릭",
                        value = "🔥 ${personalStreak}일",
                        modifier = Modifier.weight(1f)
                    )
                    ProfileStatTile(
                        label = "개인 최고",
                        value = "🏆 ${bestPersonalStreak}일",
                        modifier = Modifier.weight(1f)
                    )
                    if (friendItem != null) {
                        ProfileStatTile(
                            label = "함께 스트릭",
                            value = "🤝 ${friendItem.effectiveFriendStreak}일",
                            subValue = if (friendItem.bestFriendStreak > 0) "최고 ${friendItem.bestFriendStreak}일" else null,
                            highlight = friendItem.effectiveFriendStreak > 0,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (friendItem != null) {
                    val jointStatusText = when {
                        friendItem.didBothCompleteLatestDay -> "최근 스탬프 둘 다 완료 ✓ 함께 스트릭이 이어지고 있어요!"
                        friendItem.didFriendCompleteLatestDay -> "${displayName}님은 완료! 내 스탬프만 찍으면 함께 이어져요"
                        friendItem.didICompleteLatestDay -> "나는 완료! ${displayName}님에게 응원을 보내보세요"
                        else -> "오늘 함께 건강한 하루에 도전 중이에요"
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ItvInsetSurface,
                        border = BorderStroke(
                            0.9.dp,
                            if (friendItem.didBothCompleteLatestDay) ItvGreen.copy(alpha = 0.5f) else ItvLine
                        )
                    ) {
                        Text(
                            text = jointStatusText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (friendItem.didBothCompleteLatestDay) ItvGreen else textInk,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }

                    friendItem.receivedNudgeToday?.let { cheer ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDark) Color(0xFF213127) else Color(0xFFF0FAF2),
                            border = BorderStroke(1.dp, ItvGreen.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "💌 오늘 도착한 응원",
                                    fontSize = 10.8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ItvGreen
                                )
                                Text(
                                    text = cheer,
                                    fontSize = 12.sp,
                                    color = textInk
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onNudgeClick != null) {
                            val canNudge = friendItem.canNudgeToday && !isBusy
                            ItvTactileButton(
                                onClick = { if (canNudge) onNudgeClick() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                containerColor = if (canNudge) ItvGreen else ItvInsetSurface,
                                contentColor = if (canNudge) Color.White else subInk,
                                borderColor = ItvInkBorder,
                                shadowColor = ItvInkShadow,
                                borderWidth = 1.5.dp,
                                shadowOffsetX = 1.5.dp,
                                shadowOffsetY = 3.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (friendItem.canNudgeToday) "💌 응원 보내기" else "오늘 응원 완료",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                        if (onRemoveClick != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ItvInsetSurface,
                                border = BorderStroke(1.dp, ItvLine),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isBusy, onClick = onRemoveClick)
                            ) {
                                Text(
                                    text = "친구 해제",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFD14B3F),
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "수면 시각·개별 앱 이름은 다른 친구에게 공개되지 않아요.",
                    fontSize = 10.5.sp,
                    color = subInk,
                    textAlign = TextAlign.Center
                )
    }
}

@Composable
private fun ProfileStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subValue: String? = null,
    highlight: Boolean = false
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) {
            if (isDark) Color(0xFF38271B) else Color(0xFFFFF4E6)
        } else {
            ItvInsetSurface
        },
        border = BorderStroke(
            0.9.dp,
            if (highlight) Color(0xFFE07A2F).copy(alpha = 0.6f) else ItvLine
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, fontSize = 10.sp, color = subInk, maxLines = 1)
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (highlight) {
                    if (isDark) Color(0xFFFFB870) else Color(0xFFC45B0E)
                } else {
                    textInk
                },
                maxLines = 1
            )
            if (subValue != null) {
                Text(subValue, fontSize = 9.5.sp, color = subInk, maxLines = 1)
            }
        }
    }
}

@Composable
private fun IncomingRequestRow(
    request: FriendRequestItem,
    isBusy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            FriendStampProfileAvatar(
                tier = request.fromStampTier,
                characterId = request.fromCharacterId,
                size = 38.dp,
                borderWidth = 1.4.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(request.fromName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textInk)
                    StampMoodChip(tier = request.fromStampTier)
                }
                Text("개인 스트릭 ${request.fromStreak}일", fontSize = 11.sp, color = subInk)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = ItvCardSurface,
                    border = BorderStroke(1.dp, ItvLine),
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(enabled = !isBusy, onClick = onDecline)
                ) {
                    Text(
                        text = "거절",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = subInk,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = ItvGreen,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(enabled = !isBusy, onClick = onAccept)
                ) {
                    Text(
                        text = "수락",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun OutgoingRequestRow(
    request: FriendRequestItem,
    isBusy: Boolean,
    onCancel: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(request.toName.ifBlank { "친구" }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textInk)
                Text("상대방 수락 대기 중", fontSize = 11.sp, color = subInk)
            }
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = ItvCardSurface,
                border = BorderStroke(1.dp, ItvLine),
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(enabled = !isBusy, onClick = onCancel)
            ) {
                Text(
                    text = "요청 취소",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = subInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun FriendLoadingPlaceholder(
    title: String,
    subtitle: String,
    textInk: Color,
    subInk: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.4.dp,
                color = ItvGreen
            )
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textInk)
            Text(subtitle, fontSize = 11.5.sp, color = subInk, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun EmptyFriendPlaceholder(
    title: String,
    subtitle: String,
    textInk: Color,
    subInk: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ItvInsetSurface,
        border = BorderStroke(0.9.dp, ItvLine)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textInk)
            Text(subtitle, fontSize = 11.5.sp, color = subInk, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun FriendNudgePickerDialog(
    friendName: String,
    onSelectMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = "${friendName}님에게 응원 보내기",
        subtitle = "하루에 한 번 가벼운 응원 메시지를 보낼 수 있어요.",
        icon = "💌",
        confirmLabel = "닫기",
        onConfirm = onDismiss
    ) {
        FriendStreakPolicy.DEFAULT_NUDGE_MESSAGES.forEach { msg ->
            ItvTactileButton(
                onClick = { onSelectMessage(msg) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                containerColor = ItvInsetSurface,
                contentColor = textInk,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.3.dp,
                shadowOffsetX = 1.dp,
                shadowOffsetY = 2.dp
            ) {
                Text(
                    text = msg,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textInk,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
    }
}

private fun copyFriendCode(context: Context, code: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("ITV 친구 코드", code))
        FriendStreakRepository.markInviteShared(context, code)
        ItvToast.info(context, "친구 코드($code)를 복사했어요")
    }
}

private fun shareFriendInvite(context: Context, displayName: String, code: String) {
    runCatching {
        FriendStreakRepository.markInviteShared(context, code)
        val text = FriendStreakPolicy.buildShareInviteText(displayName, code)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "ITV 친구 함께 스트릭 초대")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "친구 초대 공유하기"))
    }.onFailure {
        com.example.itv.presentation.components.ItvToast.warning(context, "초대장을 공유할 수 있는 앱을 찾지 못했어요")
    }
}

/**
 * 테스트 탭 미리보기용 친구 상태 픽스처 및 인메모리 액션 생성기.
 * 실제 [FriendTogetherDialog]를 100% 그대로 렌더링하면서 Firestore에는 전혀 접근하지 않습니다.
 */
internal object FriendTogetherPreviewFixtures {
    private const val PREVIEW_MY_UID = "preview_me_001"
    private const val PREVIEW_MY_CODE = "H7K9M2"
    // 미리보기 더미 친구는 heartbeat 갱신이 없으므로 오래 열어 두어도 상태가 만료되지 않도록 24시간 TTL 적용
    private const val PREVIEW_PRESENCE_TTL_MS = 24 * 60 * 60_000L

    fun sampleSocialUser(): UserProfile = UserProfile(
        uid = PREVIEW_MY_UID,
        provider = AuthProvider.KAKAO,
        displayName = "나(민수)",
        email = "preview@itv.app",
        photoUrl = null,
        isAnonymous = false
    )

    fun buildGuestState(): FriendSocialState = FriendSocialState(
        isSocialSignedIn = false
    )

    fun buildEmptySocialState(today: LocalDate = LocalDate.now()): FriendSocialState {
        val nowMs = System.currentTimeMillis()
        val myProfile = PublicFriendProfile(
            uid = PREVIEW_MY_UID,
            friendCode = PREVIEW_MY_CODE,
            displayName = "나(민수)",
            characterId = "puppy",
            level = 6,
            currentStreak = 4,
            bestStreak = 12,
            lastPositiveDate = today.minusDays(1),
            lastStampTier = DailyHealthTier.GOLD,
            updatedAt = nowMs
        )
        return FriendSocialState(
            isSocialSignedIn = true,
            myProfile = myProfile,
            friends = emptyList(),
            incomingRequests = emptyList(),
            outgoingRequests = emptyList(),
            lastSyncedAtMs = nowMs
        )
    }

    fun buildRichSampleState(today: LocalDate = LocalDate.now()): FriendSocialState {
        val nowMs = System.currentTimeMillis()
        val yesterday = today.minusDays(1)
        val twoDaysAgo = today.minusDays(2)

        val myProfile = PublicFriendProfile(
            uid = PREVIEW_MY_UID,
            friendCode = PREVIEW_MY_CODE,
            displayName = "나(민수)",
            characterId = "puppy",
            level = 6,
            currentStreak = 8,
            bestStreak = 14,
            lastPositiveDate = yesterday,
            lastStampTier = DailyHealthTier.GOLD,
            updatedAt = nowMs,
            equippedTitleLevel = 5,
            equippedFrameId = LevelProfileFrame.WARM_SUNLIGHT.id
        )

        // 1) 지은: 둘 다 완료 · 7일 함께 스트릭 · 오늘 도착한 응원 있음 · 내가 아직 응원 가능
        val jieunUid = "preview_friend_jieun"
        val jieunProfile = PublicFriendProfile(
            uid = jieunUid,
            friendCode = "J8R4P5",
            displayName = "지은",
            characterId = "puppy",
            level = 10,
            currentStreak = 12,
            bestStreak = 18,
            lastPositiveDate = yesterday,
            lastStampTier = DailyHealthTier.GOLD,
            updatedAt = nowMs,
            equippedTitleLevel = 10,
            equippedFrameId = LevelProfileFrame.SILVER_RIBBON.id
        )
        val (pairJieun, jA, jB) = FriendStreakPolicy.buildPair(PREVIEW_MY_UID, jieunUid)
        val jieunIsA = jA == jieunUid
        val jieunRecord = FriendshipRecord(
            pairId = pairJieun,
            uidA = jA,
            uidB = jB,
            members = listOf(jA, jB),
            friendStreak = 7,
            bestFriendStreak = 9,
            lastJointDate = yesterday,
            aLastPositiveDate = yesterday,
            bLastPositiveDate = yesterday,
            aLastNudgeDate = if (jieunIsA) today else null,
            bLastNudgeDate = if (jieunIsA) null else today,
            aLastNudgeMsg = if (jieunIsA) "오늘도 같이 꿀잠·건강 스탬프 도전해요! 🐾" else null,
            bLastNudgeMsg = if (jieunIsA) null else "오늘도 같이 꿀잠·건강 스탬프 도전해요! 🐾",
            aLastNudgeAt = if (jieunIsA) nowMs - 1_800_000L else null,
            bLastNudgeAt = if (jieunIsA) null else nowMs - 1_800_000L,
            createdAt = nowMs - 86_400_000L * 14,
            updatedAt = nowMs
        )

        // 2) 하준: 친구는 완료, 나는 아직 대기 · 3일 함께 스트릭 유지 중
        val hajunUid = "preview_friend_hajun"
        val hajunProfile = PublicFriendProfile(
            uid = hajunUid,
            friendCode = "K3N7W2",
            displayName = "하준",
            characterId = "puppy",
            level = 4,
            currentStreak = 5,
            bestStreak = 9,
            lastPositiveDate = yesterday,
            lastStampTier = DailyHealthTier.SILVER,
            updatedAt = nowMs
        )
        val (pairHajun, hA, hB) = FriendStreakPolicy.buildPair(PREVIEW_MY_UID, hajunUid)
        val meIsHajunA = hA == PREVIEW_MY_UID
        val hajunRecord = FriendshipRecord(
            pairId = pairHajun,
            uidA = hA,
            uidB = hB,
            members = listOf(hA, hB),
            friendStreak = 3,
            bestFriendStreak = 6,
            lastJointDate = twoDaysAgo,
            aLastPositiveDate = if (meIsHajunA) twoDaysAgo else yesterday,
            bLastPositiveDate = if (meIsHajunA) yesterday else twoDaysAgo,
            createdAt = nowMs - 86_400_000L * 9,
            updatedAt = nowMs
        )

        // 3) 서연: 나는 완료, 친구 대기 · 화남 스탬프 얼굴 · 오늘 내가 이미 응원 완료
        val seoyeonUid = "preview_friend_seoyeon"
        val seoyeonProfile = PublicFriendProfile(
            uid = seoyeonUid,
            friendCode = "M5V9X4",
            displayName = "서연",
            characterId = "puppy",
            level = 3,
            currentStreak = 2,
            bestStreak = 5,
            lastPositiveDate = today.minusDays(3),
            lastStampTier = DailyHealthTier.WARNING,
            updatedAt = nowMs
        )
        val (pairSeoyeon, sA, sB) = FriendStreakPolicy.buildPair(PREVIEW_MY_UID, seoyeonUid)
        val meIsSeoyeonA = sA == PREVIEW_MY_UID
        val seoyeonRecord = FriendshipRecord(
            pairId = pairSeoyeon,
            uidA = sA,
            uidB = sB,
            members = listOf(sA, sB),
            friendStreak = 0,
            bestFriendStreak = 2,
            lastJointDate = null,
            aLastPositiveDate = if (meIsSeoyeonA) yesterday else today.minusDays(3),
            bLastPositiveDate = if (meIsSeoyeonA) today.minusDays(3) else yesterday,
            aLastNudgeDate = if (meIsSeoyeonA) today else null,
            bLastNudgeDate = if (meIsSeoyeonA) null else today,
            aLastNudgeMsg = if (meIsSeoyeonA) "잠들기 전 폰 내려놓고 푹 쉬어요 🌙" else null,
            bLastNudgeMsg = if (meIsSeoyeonA) null else "잠들기 전 폰 내려놓고 푹 쉬어요 🌙",
            aLastNudgeAt = if (meIsSeoyeonA) nowMs - 3_600_000L else null,
            bLastNudgeAt = if (meIsSeoyeonA) null else nowMs - 3_600_000L,
            createdAt = nowMs - 86_400_000L * 4,
            updatedAt = nowMs
        )

        // 4) 유진: 아픔 스탬프 얼굴 · 함께 도전 중 · 응원 가능
        val yujinUid = "preview_friend_yujin"
        val yujinProfile = PublicFriendProfile(
            uid = yujinUid,
            friendCode = "P2T6Y8",
            displayName = "유진",
            characterId = "puppy",
            level = 5,
            currentStreak = 0,
            bestStreak = 7,
            lastPositiveDate = today.minusDays(4),
            lastStampTier = DailyHealthTier.CRITICAL,
            updatedAt = nowMs
        )
        val (pairYujin, yA, yB) = FriendStreakPolicy.buildPair(PREVIEW_MY_UID, yujinUid)
        val meIsYujinA = yA == PREVIEW_MY_UID
        val yujinRecord = FriendshipRecord(
            pairId = pairYujin,
            uidA = yA,
            uidB = yB,
            members = listOf(yA, yB),
            friendStreak = 0,
            bestFriendStreak = 4,
            lastJointDate = null,
            aLastPositiveDate = if (meIsYujinA) yesterday else today.minusDays(4),
            bLastPositiveDate = if (meIsYujinA) today.minusDays(4) else yesterday,
            createdAt = nowMs - 86_400_000L * 6,
            updatedAt = nowMs
        )

        val presenceExpiresAt = nowMs + PREVIEW_PRESENCE_TTL_MS
        val friends = FriendStreakPolicy.sortFriendViewItems(
            listOf(
                FriendStreakPolicy.toViewItem(
                    friendship = jieunRecord,
                    myUid = PREVIEW_MY_UID,
                    friendProfile = jieunProfile,
                    today = today,
                    activityPresence = FriendActivityPresence(
                        uid = jieunUid,
                        category = FriendActivityCategory.SHORTFORM,
                        startedAtMs = nowMs - 14 * 60_000L,
                        expiresAtMs = presenceExpiresAt,
                        updatedAt = nowMs
                    ),
                    isFavorite = true
                ),
                FriendStreakPolicy.toViewItem(
                    friendship = hajunRecord,
                    myUid = PREVIEW_MY_UID,
                    friendProfile = hajunProfile,
                    today = today,
                    activityPresence = FriendActivityPresence(
                        uid = hajunUid,
                        category = FriendActivityCategory.VIDEO,
                        startedAtMs = nowMs - 22 * 60_000L,
                        expiresAtMs = presenceExpiresAt,
                        updatedAt = nowMs
                    )
                ),
                FriendStreakPolicy.toViewItem(
                    friendship = seoyeonRecord,
                    myUid = PREVIEW_MY_UID,
                    friendProfile = seoyeonProfile,
                    today = today,
                    activityPresence = FriendActivityPresence(
                        uid = seoyeonUid,
                        category = FriendActivityCategory.GAME,
                        startedAtMs = nowMs - 8 * 60_000L,
                        expiresAtMs = presenceExpiresAt,
                        updatedAt = nowMs
                    )
                ),
                FriendStreakPolicy.toViewItem(
                    friendship = yujinRecord,
                    myUid = PREVIEW_MY_UID,
                    friendProfile = yujinProfile,
                    today = today,
                    activityPresence = FriendActivityPresence(
                        uid = yujinUid,
                        category = FriendActivityCategory.RESTING,
                        startedAtMs = nowMs - 35 * 60_000L,
                        expiresAtMs = presenceExpiresAt,
                        updatedAt = nowMs
                    )
                )
            )
        )

        val incoming = listOf(
            FriendRequestItem(
                id = FriendStreakPolicy.buildRequestId("preview_req_doyun", PREVIEW_MY_UID),
                fromUid = "preview_req_doyun",
                toUid = PREVIEW_MY_UID,
                fromName = "도윤",
                fromCharacterId = "puppy",
                fromStreak = 4,
                fromStampTier = DailyHealthTier.BRONZE,
                toName = myProfile.displayName,
                status = FriendRequestStatus.PENDING,
                createdAt = nowMs - 900_000L,
                updatedAt = nowMs - 900_000L
            )
        )

        val outgoing = listOf(
            FriendRequestItem(
                id = FriendStreakPolicy.buildRequestId(PREVIEW_MY_UID, "preview_req_subin"),
                fromUid = PREVIEW_MY_UID,
                toUid = "preview_req_subin",
                fromName = myProfile.displayName,
                fromCharacterId = "puppy",
                fromStreak = myProfile.currentStreak,
                fromStampTier = myProfile.lastStampTier,
                toName = "수빈",
                status = FriendRequestStatus.PENDING,
                createdAt = nowMs - 1_500_000L,
                updatedAt = nowMs - 1_500_000L
            )
        )

        return FriendSocialState(
            isSocialSignedIn = true,
            myProfile = myProfile,
            isActivitySharingEnabled = false,
            myActivityPresence = null,
            friends = friends,
            incomingRequests = incoming,
            outgoingRequests = outgoing,
            lastSyncedAtMs = nowMs
        )
    }

    fun buildInteractivePreviewActions(
        getState: () -> FriendSocialState,
        setState: (FriendSocialState) -> Unit,
        today: LocalDate = LocalDate.now()
    ): FriendTogetherActions = FriendTogetherActions(
        sendFriendRequestByCode = { rawCode ->
            val current = getState()
            val normalized = FriendStreakPolicy.normalizeFriendCode(rawCode)
                ?: return@FriendTogetherActions Result.failure(
                    IllegalArgumentException("6자리 친구 코드 또는 초대 링크를 확인해 주세요.")
                )
            if (normalized == current.myProfile?.friendCode) {
                return@FriendTogetherActions Result.failure(
                    IllegalArgumentException("내 친구 코드는 입력할 수 없어요.")
                )
            }
            if (current.friends.any { it.friendProfile?.friendCode == normalized }) {
                return@FriendTogetherActions Result.failure(
                    IllegalArgumentException("이미 함께하고 있는 친구예요.")
                )
            }
            val fakeUid = "preview_code_$normalized"
            if (current.outgoingRequests.any { it.toUid == fakeUid }) {
                return@FriendTogetherActions Result.failure(
                    IllegalArgumentException("이미 친구 요청을 보냈어요.")
                )
            }
            val nowMs = System.currentTimeMillis()
            val newReq = FriendRequestItem(
                id = FriendStreakPolicy.buildRequestId(PREVIEW_MY_UID, fakeUid),
                fromUid = PREVIEW_MY_UID,
                toUid = fakeUid,
                fromName = current.myProfile?.displayName ?: "나(민수)",
                fromCharacterId = current.myProfile?.characterId ?: "puppy",
                fromStreak = current.myProfile?.currentStreak ?: 0,
                fromStampTier = current.myProfile?.lastStampTier,
                toName = "친구($normalized)",
                status = FriendRequestStatus.PENDING,
                createdAt = nowMs,
                updatedAt = nowMs
            )
            setState(current.copy(outgoingRequests = listOf(newReq) + current.outgoingRequests))
            Result.success("친구($normalized)에게 요청을 보냈어요! (미리보기)")
        },
        acceptFriendRequest = { req ->
            val current = getState()
            val nowMs = System.currentTimeMillis()
            val yesterday = today.minusDays(1)
            val (pairId, uidA, uidB) = FriendStreakPolicy.buildPair(PREVIEW_MY_UID, req.fromUid)
            val newProfile = PublicFriendProfile(
                uid = req.fromUid,
                friendCode = FriendStreakPolicy.generateFriendCode(),
                displayName = req.fromName,
                characterId = req.fromCharacterId,
                level = 3,
                currentStreak = req.fromStreak,
                bestStreak = maxOf(req.fromStreak, 4),
                lastPositiveDate = if (req.fromStreak > 0) yesterday else null,
                lastStampTier = req.fromStampTier ?: DailyHealthTier.SILVER,
                updatedAt = nowMs
            )
            val record = FriendshipRecord(
                pairId = pairId,
                uidA = uidA,
                uidB = uidB,
                members = listOf(uidA, uidB),
                friendStreak = if (req.fromStreak > 0) 1 else 0,
                bestFriendStreak = if (req.fromStreak > 0) 1 else 0,
                lastJointDate = if (req.fromStreak > 0) yesterday else null,
                aLastPositiveDate = yesterday,
                bLastPositiveDate = if (req.fromStreak > 0) yesterday else null,
                createdAt = nowMs,
                updatedAt = nowMs
            )
            val newItem = FriendStreakPolicy.toViewItem(
                friendship = record,
                myUid = PREVIEW_MY_UID,
                friendProfile = newProfile,
                today = today,
                activityPresence = FriendActivityPresence(
                    uid = req.fromUid,
                    category = FriendActivityCategory.MUSIC_AUDIO,
                    startedAtMs = nowMs - 11 * 60_000L,
                    expiresAtMs = nowMs + PREVIEW_PRESENCE_TTL_MS,
                    updatedAt = nowMs
                )
            )
            setState(
                current.copy(
                    friends = FriendStreakPolicy.sortFriendViewItems(listOf(newItem) + current.friends),
                    incomingRequests = current.incomingRequests.filterNot { it.id == req.id }
                )
            )
            Result.success("${req.fromName}님과 친구가 됐어요 (미리보기)")
        },
        declineFriendRequest = { req ->
            val current = getState()
            setState(current.copy(incomingRequests = current.incomingRequests.filterNot { it.id == req.id }))
            Result.success("${req.fromName}님의 요청을 거절했어요 (미리보기)")
        },
        cancelSentRequest = { req ->
            val current = getState()
            setState(current.copy(outgoingRequests = current.outgoingRequests.filterNot { it.id == req.id }))
            Result.success("보낸 친구 요청을 취소했어요 (미리보기)")
        },
        sendNudge = { pairId, message ->
            val current = getState()
            val target = current.friends.firstOrNull { it.friendship.pairId == pairId }
                ?: return@FriendTogetherActions Result.failure(IllegalStateException("친구를 찾을 수 없어요"))
            val updatedRecord = FriendStreakPolicy.applyMemberNudge(
                friendship = target.friendship,
                actorUid = PREVIEW_MY_UID,
                message = message,
                today = today,
                nowMs = System.currentTimeMillis()
            ) ?: return@FriendTogetherActions Result.failure(
                IllegalStateException("오늘은 이미 이 친구에게 응원을 보냈어요")
            )
            val updatedFriends = current.friends.map { item ->
                if (item.friendship.pairId == pairId) {
                    FriendStreakPolicy.toViewItem(
                        friendship = updatedRecord,
                        myUid = PREVIEW_MY_UID,
                        friendProfile = item.friendProfile,
                        today = today,
                        activityPresence = item.activityPresence,
                        lastSentKnockAtMs = item.lastSentKnockAtMs,
                        isFavorite = item.isFavorite
                    )
                } else {
                    item
                }
            }
            setState(current.copy(friends = updatedFriends))
            Result.success("${target.friendProfile?.displayName ?: "친구"}님에게 따뜻한 응원을 보냈어요 (미리보기)")
        },
        sendKnock = { friendUid, friendName ->
            val current = getState()
            val nowMs = System.currentTimeMillis()
            val target = current.friends.firstOrNull { it.friendUid == friendUid }
                ?: return@FriendTogetherActions Result.failure(IllegalStateException("친구를 찾을 수 없어요"))
            if (!FriendStreakPolicy.isFriendActivelyUsingPhone(target.activityPresence, nowMs)) {
                return@FriendTogetherActions Result.failure(
                    IllegalStateException("${friendName}님이 지금 쉬고 있어 똑똑을 보낼 수 없어요")
                )
            }
            val remainMs = FriendStreakPolicy.knockCooldownRemainingMs(target.lastSentKnockAtMs, nowMs)
            if (remainMs > 0L) {
                val mins = ((remainMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                return@FriendTogetherActions Result.failure(
                    IllegalStateException("이미 똑똑을 보냈어요. 약 ${mins}분 뒤에 다시 똑똑할 수 있어요")
                )
            }
            val updatedFriends = current.friends.map { item ->
                if (item.friendUid == friendUid) item.copy(lastSentKnockAtMs = nowMs) else item
            }
            setState(current.copy(friends = updatedFriends))
            Result.success("${friendName}님에게 똑똑 노크를 보냈어요 (미리보기)")
        },
        toggleFavorite = { friendUid, friendName ->
            val current = getState()
            val target = current.friends.firstOrNull { it.friendUid == friendUid }
                ?: return@FriendTogetherActions Result.failure(IllegalStateException("친구를 찾을 수 없어요"))
            val nextFav = !target.isFavorite
            val updatedFriends = FriendStreakPolicy.sortFriendViewItems(
                current.friends.map { item ->
                    if (item.friendUid == friendUid) item.copy(isFavorite = nextFav) else item
                }
            )
            setState(current.copy(friends = updatedFriends))
            if (nextFav) {
                Result.success("${friendName}님을 즐겨찾기에 담아뒀어요 (미리보기)")
            } else {
                Result.success("${friendName}님을 즐겨찾기에서 뺐어요 (미리보기)")
            }
        },
        removeFriend = { pairId ->
            val current = getState()
            val removedName = current.friends
                .firstOrNull { it.friendship.pairId == pairId }
                ?.friendProfile?.displayName ?: "친구"
            setState(current.copy(friends = current.friends.filterNot { it.friendship.pairId == pairId }))
            Result.success("${removedName}님과의 연결을 해제했어요 (미리보기)")
        },
        setActivitySharingEnabled = { enabled ->
            val current = getState()
            val nowMs = System.currentTimeMillis()
            val nextPresence = if (enabled) {
                FriendActivityPresence(
                    uid = PREVIEW_MY_UID,
                    category = FriendActivityCategory.VIDEO,
                    startedAtMs = nowMs - 6 * 60_000L,
                    expiresAtMs = nowMs + PREVIEW_PRESENCE_TTL_MS,
                    updatedAt = nowMs
                )
            } else {
                null
            }
            setState(
                current.copy(
                    isActivitySharingEnabled = enabled,
                    myActivityPresence = nextPresence
                )
            )
            if (enabled) {
                Result.success("사용 카테고리 공유를 켰어요 (미리보기)")
            } else {
                Result.success("사용 카테고리 공유를 껐어요 (미리보기)")
            }
        },
        setFriendKnockReceiveEnabled = { enabled ->
            val current = getState()
            setState(current.copy(isFriendKnockReceiveEnabled = enabled))
            if (enabled) {
                Result.success("친구 '똑똑' 알림 받기를 켰어요 (미리보기)")
            } else {
                Result.success("친구 '똑똑' 알림 받기를 껐어요 (미리보기)")
            }
        }
    )
}
