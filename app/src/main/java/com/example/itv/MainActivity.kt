package com.example.itv

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.itv.composition.AuthComposition
import com.example.itv.composition.CoachingAccess
import com.example.itv.data.local.ItvDatabase
import com.example.itv.infrastructure.coaching.CoachingNotificationOfferBus
import com.example.itv.infrastructure.coaching.MailboxNavigationBus
import com.example.itv.infrastructure.consent.FileConsentStore
import com.example.itv.infrastructure.observation.accessibility.WritingGuard
import com.example.itv.infrastructure.sleep.SleepSelectionNavigationBus
import com.example.itv.infrastructure.social.FriendInviteBus
import com.example.itv.presentation.auth.LoginScreen
import com.example.itv.presentation.coaching.CoachingAutoStart
import com.example.itv.presentation.components.ItvCardSurface
import com.example.itv.presentation.components.ItvGreen
import com.example.itv.presentation.components.ItvInkBorder
import com.example.itv.presentation.components.ItvInkShadow
import com.example.itv.presentation.components.ItvInsetSurface
import com.example.itv.presentation.components.ItvLine
import com.example.itv.presentation.components.ItvMint
import com.example.itv.presentation.components.ItvTactileButton
import com.example.itv.presentation.components.ItvTactileCard
import com.example.itv.presentation.components.LocalDarkTheme
import com.example.itv.presentation.components.PuppyFaceMascot
import com.example.itv.presentation.goal.GoalSettingsScreen
import com.example.itv.presentation.goal.GoalSettingsViewModel
import com.example.itv.ui.theme.ITVTheme
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FORCE_ONBOARDING = "com.team.itv.EXTRA_FORCE_ONBOARDING"
        const val EXTRA_OPEN_MAILBOX = "com.team.itv.EXTRA_OPEN_MAILBOX"
        const val EXTRA_OPEN_COACHING_CHOICE = "com.team.itv.EXTRA_OPEN_COACHING_CHOICE"
        const val EXTRA_OPEN_SLEEP_SELECTION_DATE = "com.team.itv.EXTRA_OPEN_SLEEP_SELECTION_DATE"
    }

    private var forceOnboardingState by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        com.example.itv.presentation.coaching.CoachingAutoStart.sync(this)
    }

    private fun handleInviteIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals("itv", ignoreCase = true) && data.host.equals("invite", ignoreCase = true)) {
            val code = data.getQueryParameter("code") ?: data.toString()
            FriendInviteBus.dispatchRawInvite(code)
            intent.data = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInviteIntent(intent)
        if (intent.getBooleanExtra(EXTRA_FORCE_ONBOARDING, false)) {
            forceOnboardingState = true
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_MAILBOX, false)) {
            intent.removeExtra(EXTRA_OPEN_MAILBOX)
            MailboxNavigationBus.requestOpenMailbox()
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_COACHING_CHOICE, false)) {
            intent.removeExtra(EXTRA_OPEN_COACHING_CHOICE)
            CoachingNotificationOfferBus.requestOpenChoiceSheet()
            com.example.itv.presentation.coaching.CoachingMonitorService.notifyNotificationChoiceSheetOpened(this)
        }
        intent.getStringExtra(EXTRA_OPEN_SLEEP_SELECTION_DATE)?.let { wakeDateIso ->
            intent.removeExtra(EXTRA_OPEN_SLEEP_SELECTION_DATE)
            SleepSelectionNavigationBus.requestOpenSleepSelection(wakeDateIso)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleInviteIntent(intent)

        if (intent.getBooleanExtra(EXTRA_FORCE_ONBOARDING, false)) {
            forceOnboardingState = true
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_MAILBOX, false)) {
            intent.removeExtra(EXTRA_OPEN_MAILBOX)
            MailboxNavigationBus.requestOpenMailbox()
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_COACHING_CHOICE, false)) {
            intent.removeExtra(EXTRA_OPEN_COACHING_CHOICE)
            CoachingNotificationOfferBus.requestOpenChoiceSheet()
            com.example.itv.presentation.coaching.CoachingMonitorService.notifyNotificationChoiceSheetOpened(this)
        }
        intent.getStringExtra(EXTRA_OPEN_SLEEP_SELECTION_DATE)?.let { wakeDateIso ->
            intent.removeExtra(EXTRA_OPEN_SLEEP_SELECTION_DATE)
            SleepSelectionNavigationBus.requestOpenSleepSelection(wakeDateIso)
        }

        val viewModel = ViewModelProvider(this,
            GoalSettingsViewModel.Factory(ItvDatabase.get(this)))[GoalSettingsViewModel::class.java]
        val introMarker = File(noBackupFilesDir, "permission_intro_v2_seen")
        val loginMarker = File(noBackupFilesDir, "login_completed_v1")

        setContent {
            var showPermissionIntro by remember(forceOnboardingState) {
                mutableStateOf(forceOnboardingState || !introMarker.exists())
            }
            var showLoginScreen by remember(forceOnboardingState) {
                mutableStateOf(forceOnboardingState || (!loginMarker.exists() && AuthComposition.authRepository.currentUser.value == null))
            }
            var skipStartupIntro by remember { mutableStateOf(false) }
            var introError by remember { mutableStateOf<String?>(null) }

            fun acknowledgeIntro() {
                try {
                    FileConsentStore(this@MainActivity).setCollectionConsent(true)
                    CoachingAutoStart.sync(this@MainActivity)
                    introMarker.writeText("seen")
                    showPermissionIntro = false
                } catch (_: Exception) {
                    introError = "안내 완료 저장에 실패했습니다. 앱을 재실행하거나 설정 탭에서 다시 시도해 주세요."
                }
            }

            ITVTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    if (showPermissionIntro) {
                        PermissionIntroDialog(
                            onConfirm = { acknowledgeIntro() },
                            onDismiss = if (forceOnboardingState) {
                                {
                                    forceOnboardingState = false
                                    skipStartupIntro = true
                                    showPermissionIntro = false
                                    showLoginScreen = false
                                }
                            } else null
                        )
                    }

                    introError?.let { message ->
                        com.example.itv.presentation.components.ItvTactileConfirmDialog(
                            onDismiss = { introError = null },
                            title = "안내",
                            message = message,
                            confirmLabel = "확인",
                            dismissLabel = null,
                            onConfirm = { introError = null }
                        )
                    }

                    if (showLoginScreen && !showPermissionIntro) {
                        val showContinueAction = forceOnboardingState || BuildConfig.DEBUG
                        val continueLabel = if (forceOnboardingState) {
                            "기존 기록 유지하고 돌아가기"
                        } else {
                            "기존 기록 유지하고 계속하기"
                        }
                        // 권한 안내 이후 나타나는 로그인 화면
                        LoginScreen(
                            onLoginSuccess = {
                                try { loginMarker.writeText("done") } catch (_: Exception) {}
                                forceOnboardingState = false
                                skipStartupIntro = true
                                showLoginScreen = false
                            },
                            onContinueWithCurrentAccount = if (showContinueAction) {
                                {
                                    try { loginMarker.writeText("done") } catch (_: Exception) {}
                                    forceOnboardingState = false
                                    skipStartupIntro = true
                                    showLoginScreen = false
                                }
                            } else null,
                            continueWithCurrentAccountLabel = continueLabel,
                            onGoogleSignInRequested = { callback ->
                                lifecycleScope.launch {
                                    try {
                                        val client = AuthComposition.googleAuthClient(this@MainActivity)
                                        val tokenRes = client.getGoogleIdToken()
                                        tokenRes.onSuccess { idToken ->
                                            callback(idToken)
                                        }.onFailure { err ->
                                            com.example.itv.presentation.components.ItvToast.error(
                                                this@MainActivity,
                                                "구글 로그인을 완료하지 못했어요 (${err.message})"
                                            )
                                        }
                                    } catch (e: Exception) {
                                        com.example.itv.presentation.components.ItvToast.error(
                                            this@MainActivity,
                                            "구글 로그인 중 문제가 생겼어요 (${e.message})"
                                        )
                                    }
                                }
                            }
                        )
                    } else if (!showLoginScreen) {
                        Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                            GoalSettingsScreen(
                                viewModel = viewModel,
                                modifier = Modifier
                                    .padding(padding)
                                    .consumeWindowInsets(padding),
                                skipStartupIntro = skipStartupIntro
                            )
                        }
                    }

                    com.example.itv.presentation.components.ItvToastHost(
                        bottomOffset = if (showLoginScreen) 88.dp else 118.dp
                    )
                }
            }
        }
    }
}

private fun checkUsageAccess(context: Context): Boolean {
    return try {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }
}

private fun checkOverlayAccess(context: Context): Boolean {
    return try {
        Settings.canDrawOverlays(context)
    } catch (_: Exception) {
        false
    }
}

private fun checkAccessibilityAccess(context: Context): Boolean {
    if (WritingGuard.connected) return true
    return try {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        enabledServices.contains(context.packageName)
    } catch (_: Exception) {
        false
    }
}

private fun checkNotificationAccess(context: Context): Boolean {
    return try {
        CoachingAccess.notifications(context)
    } catch (_: Exception) {
        false
    }
}

private fun openUsageSettings(context: Context) {
    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: Exception) {
            com.example.itv.presentation.components.ItvToast.warning(context, "사용 정보 접근 설정을 열지 못했어요")
        }
    }
}

private fun openOverlaySettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        } catch (_: Exception) {
            com.example.itv.presentation.components.ItvToast.warning(context, "다른 앱 위에 표시 설정을 열지 못했어요")
        }
    }
}

private fun openAccessibilitySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    } catch (_: Exception) {
        com.example.itv.presentation.components.ItvToast.warning(context, "접근성 설정을 열지 못했어요")
    }
}

private fun openNotificationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        try {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            })
            return
        } catch (_: Exception) {}
    }
    try {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        })
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
            com.example.itv.presentation.components.ItvToast.warning(context, "알림 설정을 열지 못했어요")
        }
    }
}

/**
 * ITV 스테이셔너리/택타일 톤으로 통일한 앱 접근권한 안내 팝업 창
 */
@Composable
private fun PermissionIntroDialog(
    onConfirm: () -> Unit,
    onDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasUsage by remember { mutableStateOf(checkUsageAccess(context)) }
    var hasOverlay by remember { mutableStateOf(checkOverlayAccess(context)) }
    var hasAccessibility by remember { mutableStateOf(checkAccessibilityAccess(context)) }
    var hasNotifications by remember { mutableStateOf(checkNotificationAccess(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsage = checkUsageAccess(context)
                hasOverlay = checkOverlayAccess(context)
                hasAccessibility = checkAccessibilityAccess(context)
                hasNotifications = checkNotificationAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val requiredGrantedCount = (if (hasUsage) 1 else 0) + (if (hasOverlay) 1 else 0)
    val canConfirm = hasUsage && hasOverlay

    Dialog(
        onDismissRequest = { onDismiss?.invoke() },
        properties = DialogProperties(
            dismissOnBackPress = onDismiss != null,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            ItvTactileCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                containerColor = ItvCardSurface,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 2.dp,
                shadowOffsetX = 2.dp,
                shadowOffsetY = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                ) {
                    // 1. 상단 배지 + 진행 상태 + 닫기(테스트 모드)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = ItvMint,
                                border = BorderStroke(1.dp, ItvLine)
                            ) {
                                Text(
                                    text = "🐾 시작 전 권한 안내",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ItvGreen,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (canConfirm) ItvGreen.copy(alpha = 0.14f) else ItvInsetSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (canConfirm) ItvGreen.copy(alpha = 0.65f) else ItvLine
                                )
                            ) {
                                Text(
                                    text = "필수 $requiredGrantedCount/2",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (canConfirm) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                                )
                            }
                        }
                        if (onDismiss != null) {
                            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                                Text(
                                    text = "✕",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 2. 헤더: 강아지 아이콘 + 타이틀
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = CircleShape,
                            color = ItvMint,
                            border = BorderStroke(1.4.dp, ItvInkBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                PuppyFaceMascot(modifier = Modifier.size(34.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ITV 시청 습관 코칭",
                                fontSize = 17.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "원활한 휴식 코칭을 위해 아래 권한이 필요해요.",
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = ItvLine.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // 3. 권한 목록 (터치 시 해당 설정 화면으로 이동)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PermissionItemRow(
                            icon = "⏱️",
                            title = "기기 및 앱 사용 기록",
                            isRequired = true,
                            isGranted = hasUsage,
                            description = "쇼츠·릴스 사용시간을 측정하여 과몰입 여부를 판단합니다.",
                            onClick = { openUsageSettings(context) }
                        )

                        PermissionItemRow(
                            icon = "🪟",
                            title = "다른 앱 위에 표시",
                            isRequired = true,
                            isGranted = hasOverlay,
                            description = "숏폼 시청 중 강아지 캐릭터가 화면 위에 나타나 휴식을 제안합니다.",
                            onClick = { openOverlaySettings(context) }
                        )

                        PermissionItemRow(
                            icon = "🛡️",
                            title = "접근성 서비스",
                            isRequired = false,
                            isGranted = hasAccessibility,
                            description = "글이나 댓글을 작성 중일 때는 방해되지 않도록 개입을 보류합니다. (입력 내용 일체 미수집)",
                            onClick = { openAccessibilitySettings(context) }
                        )

                        PermissionItemRow(
                            icon = "🔔",
                            title = "알림",
                            isRequired = false,
                            isGranted = hasNotifications,
                            description = "시청 목표 달성 및 권장 휴식 시간 알림을 전달합니다.",
                            onClick = { openNotificationSettings(context) }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 4. 하단 확인 CTA (필수 2개 모두 허용 시 활성화)
                    ItvTactileButton(
                        onClick = onConfirm,
                        enabled = canConfirm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(15.dp),
                        containerColor = if (canConfirm) ItvGreen else ItvInsetSurface,
                        contentColor = if (canConfirm) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        borderColor = if (canConfirm) ItvInkBorder else ItvLine,
                        shadowColor = if (canConfirm) ItvInkShadow else Color.Transparent,
                        borderWidth = 1.6.dp,
                        shadowOffsetX = 1.5.dp,
                        shadowOffsetY = 3.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (canConfirm) {
                                    "확인하고 계속하기"
                                } else {
                                    "필수 권한을 먼저 허용해 주세요 ($requiredGrantedCount/2)"
                                },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (canConfirm) 15.sp else 13.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (!canConfirm) {
                        Spacer(modifier = Modifier.height(7.dp))
                        Text(
                            text = "위 필수 항목 2개를 눌러 허용하면 다음으로 넘어갈 수 있어요",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionItemRow(
    icon: String,
    title: String,
    isRequired: Boolean,
    isGranted: Boolean,
    description: String,
    onClick: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val rowBg = when {
        isGranted && isDark -> Color(0xFF1A3326)
        isGranted -> Color(0xFFEAF6EE)
        else -> ItvInsetSurface
    }
    val rowBorder = if (isGranted) ItvGreen.copy(alpha = 0.72f) else ItvLine
    val tagBg = if (isRequired) ItvGreen.copy(alpha = 0.14f) else ItvLine.copy(alpha = 0.32f)
    val tagFg = if (isRequired) ItvGreen else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(15.dp),
        color = rowBg,
        border = BorderStroke(1.2.dp, rowBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(34.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (isGranted) ItvGreen.copy(alpha = 0.14f) else ItvCardSurface,
                border = BorderStroke(1.dp, if (isGranted) ItvGreen.copy(alpha = 0.45f) else ItvLine.copy(alpha = 0.7f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = icon, fontSize = 17.sp)
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = tagBg
                    ) {
                        Text(
                            text = if (isRequired) "필수" else "선택",
                            color = tagFg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = description,
                    fontSize = 11.2.sp,
                    lineHeight = 14.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isGranted) ItvGreen else ItvCardSurface,
                border = if (isGranted) null else BorderStroke(1.2.dp, ItvInkBorder)
            ) {
                Text(
                    text = if (isGranted) "허용됨 ✓" else "설정 ›",
                    color = if (isGranted) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.5.dp)
                )
            }
        }
    }
}

