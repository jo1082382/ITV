package com.example.itv.presentation.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.itv.domain.auth.AuthProvider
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

/**
 * 게스트 상태에서 소셜 계정(Google, Kakao, Naver)으로 로그인/연동할 때
 * 데이터 연동 안내 및 기존 계정 병합 시 게스트 정보가 대체·병합됨을 사전 경고하는 다이얼로그
 */
@Composable
fun GuestAccountLinkDialog(
    provider: AuthProvider,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val providerName = when (provider) {
        AuthProvider.GOOGLE -> "Google"
        AuthProvider.KAKAO -> "카카오"
        AuthProvider.NAVER -> "네이버"
        else -> "소셜"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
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
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. 헤더: 강아지 마스코트 + 타이틀
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            modifier = Modifier.size(42.dp),
                            shape = CircleShape,
                            color = ItvMint,
                            border = BorderStroke(1.4.dp, ItvInkBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                PuppyFaceMascot(modifier = Modifier.size(32.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "계정 연동 및 데이터 통합 안내",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "게스트 모드에서 $providerName 계정으로 전환",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Text(
                                text = "✕",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = ItvLine.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(14.dp))

                    // 2. 시각적 연동 다이어그램 카드
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = ItvMint,
                        border = BorderStroke(1.2.dp, ItvLine)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            // 현재: 게스트
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(
                                    modifier = Modifier.size(42.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    GuestUserIcon(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "현재 게스트",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // 연결 화살표 & 뱃지
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "🔗 연동 · 병합",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "────────▶",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                            )
                        }

                        // 대상: 소셜 계정
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                modifier = Modifier.size(42.dp),
                                shape = CircleShape,
                                color = when (provider) {
                                    AuthProvider.GOOGLE -> Color.White
                                    AuthProvider.KAKAO -> Color(0xFFFEE500)
                                    AuthProvider.NAVER -> Color(0xFF03C75A)
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                },
                                shadowElevation = 2.dp,
                                border = when (provider) {
                                    AuthProvider.GOOGLE -> BorderStroke(1.dp, Color(0xFFE4E4E4))
                                    AuthProvider.KAKAO -> BorderStroke(1.dp, Color(0xFFEAD200))
                                    else -> null
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    when (provider) {
                                        AuthProvider.GOOGLE -> GoogleLogoIcon(modifier = Modifier.size(22.dp))
                                        AuthProvider.KAKAO -> KakaoLogoIcon(modifier = Modifier.size(21.dp))
                                        AuthProvider.NAVER -> NaverLogoIcon(fontSize = 17.sp)
                                        else -> {}
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$providerName 계정",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                    // 3. 안내 및 경고 박스
                    val warnBg = if (isDark) Color(0xFF332315) else Color(0xFFFFF7ED)
                    val warnBorder = if (isDark) Color(0xFFB45309) else Color(0xFFFDBA74)
                    val warnTitleColor = if (isDark) Color(0xFFFDBA74) else Color(0xFF9A3412)
                    val warnBodyColor = if (isDark) Color(0xFFFED7AA) else Color(0xFF7C2D12)

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = warnBg,
                            border = BorderStroke(1.2.dp, warnBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "⚠️", fontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "원래 사용하던 계정으로 로그인 시",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = warnTitleColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "기존에 이미 가입하여 사용하시던 $providerName 계정으로 로그인하시면, 현재 게스트 계정의 임시 이용 기록은 사라지고 로그인한 계정의 기존 데이터로 병합 및 전환됩니다.",
                                    fontSize = 12.sp,
                                    lineHeight = 16.5.sp,
                                    color = warnBodyColor
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = ItvInsetSurface,
                            border = BorderStroke(1.2.dp, ItvLine)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "💡", fontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "새로운 계정으로 연동 시",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = ItvGreen
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "지금까지 기록된 숏폼 시청 시간, 목표 설정 및 캐릭터 코칭 데이터가 새로 연결할 $providerName 계정에 안전하게 보존되어 기기 변경이나 앱 삭제 시에도 복원할 수 있습니다.",
                                    fontSize = 12.sp,
                                    lineHeight = 16.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 4. 하단 버튼 영역: 연동 진행 택타일 버튼 + 취소 버튼
                    val ctaBg = when (provider) {
                        AuthProvider.KAKAO -> Color(0xFFFEE500)
                        AuthProvider.NAVER -> Color(0xFF03C75A)
                        else -> Color.White
                    }
                    val ctaFg = when (provider) {
                        AuthProvider.KAKAO -> Color(0xFF191919)
                        AuthProvider.NAVER -> Color.White
                        else -> Color(0xFF1F1F1F)
                    }
                    val ctaLabel = when (provider) {
                        AuthProvider.KAKAO -> "카카오로 연동 및 계속하기"
                        AuthProvider.NAVER -> "네이버로 연동 및 계속하기"
                        else -> "Google로 연동 및 계속하기"
                    }

                    ItvTactileButton(
                        onClick = onConfirm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(15.dp),
                        containerColor = ctaBg,
                        contentColor = ctaFg,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.6.dp,
                        shadowOffsetX = 1.5.dp,
                        shadowOffsetY = 3.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (provider) {
                                AuthProvider.KAKAO -> KakaoLogoIcon(modifier = Modifier.size(19.dp))
                                AuthProvider.NAVER -> NaverLogoIcon(fontSize = 16.sp)
                                else -> GoogleLogoIcon(modifier = Modifier.size(19.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(ctaLabel, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = ctaFg)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "취소 (게스트 계정 유지)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
