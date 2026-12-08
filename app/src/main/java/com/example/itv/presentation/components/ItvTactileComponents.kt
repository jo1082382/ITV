package com.example.itv.presentation.components

import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

/**
 * Concept 1: Soft Ink Brutalism x Stamp Journal tactile design tokens.
 * Warm espresso ink strokes in light mode (matching the puppy mascot's outlines)
 * and crisp sage-ink strokes in dark mode, paired with solid 3D offset lips.
 */
val ItvInkBorder: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalDarkTheme.current) Color(0xFF4F6B59) else Color(0xFF3A2E25)

val ItvInkShadow: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalDarkTheme.current) Color(0xFF040705) else Color(0xFF3A2E25)

val ItvDotGridColor: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalDarkTheme.current) Color(0xFF202D25) else Color(0xFFC5B9A6)

/**
 * Builds a tiny repeatable BitmapShader tile (~12 KB) for the notebook dot-grid so painting
 * the entire screen takes ONE GPU drawRect call instead of ~1,600 drawCircle calls.
 */
internal fun buildDotGridBrush(
    stepPx: Float,
    radiusPx: Float,
    dotColor: Color
): ShaderBrush? {
    val tilePx = stepPx.roundToInt()
    if (tilePx < 4) return null
    val tile = createBitmap(tilePx, tilePx)
    val canvas = AndroidCanvas(tile)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = dotColor.toArgb()
        style = AndroidPaint.Style.FILL
    }
    val center = tilePx * 0.5f
    canvas.drawCircle(center, center, radiusPx, paint)
    val shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    return ShaderBrush(shader)
}

/**
 * Clean stationery canvas background without dot-grid pattern.
 */
@Composable
fun ItvDotGridBackground(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") dotSpacing: Dp = 18.dp,
    @Suppress("UNUSED_PARAMETER") dotRadius: Dp = 1.25.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier.background(bgColor),
        content = content
    )
}

/**
 * Soft-brutalist paper card with an ink outline and hard 3D offset bottom-right lip.
 * Draws the offset shadow directly via drawWithCache (no extra wrapper Box or matchParentSize pass).
 */
@Composable
fun ItvTactileCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    containerColor: Color = ItvCardSurface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = ItvInkBorder,
    shadowColor: Color = ItvInkShadow,
    borderWidth: Dp = 1.8.dp,
    shadowOffsetX: Dp = 2.dp,
    shadowOffsetY: Dp = 4.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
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
        contentColor = contentColor,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * Pressable 3D tactile button/chip that physically depresses into its hard shadow lip on press.
 * Press displacement is deferred strictly to the Draw phase via graphicsLayer (zero recomposition
 * and zero relayout during press/release animations).
 */
@Composable
fun ItvTactileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    shape: Shape = RoundedCornerShape(18.dp),
    containerColor: Color = ItvCardSurface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = ItvInkBorder,
    shadowColor: Color = ItvInkShadow,
    borderWidth: Dp = 1.8.dp,
    shadowOffsetX: Dp = 1.5.dp,
    shadowOffsetY: Dp = 3.5.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val activeShadowX = if (enabled) shadowOffsetX else 0.dp
    val activeShadowY = if (enabled) shadowOffsetY else 0.dp

    // Keep as State<Float> (do NOT delegate with `by`) so reading happens exclusively in graphicsLayer Draw phase.
    val pressProgress = animateFloatAsState(
        targetValue = if (isPressed && enabled) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tactilePress"
    )

    Box(
        modifier = modifier
            .padding(end = shadowOffsetX, bottom = shadowOffsetY)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = role,
                onClick = onClick
            )
            .drawWithCache {
                val shadowXPx = activeShadowX.toPx()
                val shadowYPx = activeShadowY.toPx()
                val hasShadow = enabled && shadowColor != Color.Transparent && (shadowXPx > 0f || shadowYPx > 0f)
                val outline = if (hasShadow) shape.createOutline(size, layoutDirection, this) else null
                onDrawBehind {
                    if (outline != null) {
                        translate(left = shadowXPx, top = shadowYPx) {
                            drawOutline(outline = outline, color = shadowColor)
                        }
                    }
                }
            },
        propagateMinConstraints = true
    ) {
        Surface(
            modifier = Modifier.graphicsLayer {
                val p = pressProgress.value
                if (p > 0.001f) {
                    translationX = activeShadowX.toPx() * p
                    translationY = activeShadowY.toPx() * p
                }
            },
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = if (borderWidth > 0.dp && borderColor != Color.Transparent) {
                BorderStroke(borderWidth, borderColor)
            } else {
                null
            }
        ) {
            Box(content = content)
        }
    }
}

/**
 * Unified tactile 3D modal dialog shell combining:
 * 1. Season-linked signboard header bar (tactile circular icon badge + bold title + optional
 *    subtitle/badge/actions + circular tactile ✕ close button) paired with a 3D bevel highlight rim
 *    and hard ink drop shadow lip.
 * 2. Clean, high-contrast layered body surface (optional scroll) + optional unified tactile footer.
 * 3. Lightweight spring entrance motion (0.94 -> 1.0 scale + fade-in, Draw-phase only, 0fps idle).
 */
@Composable
fun ItvTactileDialog(
    onDismiss: () -> Unit,
    title: String,
    icon: String? = null,
    iconContent: (@Composable BoxScope.() -> Unit)? = null,
    subtitle: String? = null,
    widthFraction: Float = 0.93f,
    maxHeight: Dp = 660.dp,
    fillMaxHeightFraction: Float? = null,
    scrollable: Boolean = true,
    bodyPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    bodyVerticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    bodyHorizontalAlignment: Alignment.Horizontal = Alignment.Start,
    showTopCloseButton: Boolean = true,
    titleBadge: (@Composable () -> Unit)? = null,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    confirmLabel: String? = "닫기",
    onConfirm: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalDarkTheme.current
    val textInk = if (isDark) Color(0xFFE2EBE4) else Color(0xFF241E19)
    val subInk = if (isDark) Color(0xFFA6B7A9) else Color(0xFF61564B)
    val bevelHighlight = if (isDark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.65f)
    val footerBg = if (isDark) Color(0xFF151E19) else Color(0xFFF6F1E7)
    val inkShadowColor = ItvInkShadow
    val dialogShape = RoundedCornerShape(26.dp)
    val shadowX = 2.5.dp
    val shadowY = 5.dp

    // 4) Lightweight spring entrance (Draw-phase only, settles to 0fps)
    val entranceProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entranceProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = 520f
            )
        )
    }

    val sizeModifier = if (fillMaxHeightFraction != null) {
        Modifier
            .fillMaxWidth(widthFraction)
            .fillMaxHeight(fillMaxHeightFraction)
    } else {
        Modifier
            .fillMaxWidth(widthFraction)
            .heightIn(max = maxHeight)
    }

    PauseSeasonalMotionWhileActive()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = sizeModifier
                .graphicsLayer {
                    val p = entranceProgress.value
                    val s = 0.94f + 0.06f * p
                    scaleX = s
                    scaleY = s
                    alpha = p.coerceIn(0f, 1f)
                }
                .padding(end = shadowX, bottom = shadowY)
                .drawWithCache {
                    val sx = shadowX.toPx()
                    val sy = shadowY.toPx()
                    val outline = dialogShape.createOutline(size, layoutDirection, this)
                    onDrawBehind {
                        translate(left = sx, top = sy) {
                            drawOutline(outline = outline, color = inkShadowColor)
                        }
                    }
                },
            shape = dialogShape,
            color = ItvCardSurface,
            contentColor = textInk,
            border = BorderStroke(2.dp, ItvInkBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithCache {
                        val dp1 = 1.dp.toPx()
                        val inset = 2.2f * dp1
                        val r = 23.8f * dp1
                        val bevelStroke = Stroke(width = 1.3f * dp1)
                        onDrawWithContent {
                            drawContent()
                            // Subtle 3D inner bevel highlight around the card rim
                            drawRoundRect(
                                color = bevelHighlight,
                                topLeft = Offset(inset, inset),
                                size = Size(
                                    (size.width - inset * 2f).coerceAtLeast(0f),
                                    (size.height - inset * 2f).coerceAtLeast(0f)
                                ),
                                cornerRadius = CornerRadius(r, r),
                                style = bevelStroke
                            )
                        }
                    }
            ) {
                // 1) Season-linked 3D Header Band
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .itvSeasonalSignboardSurface(
                            accent = SeasonalSurfaceAccent.WIDE_BAR,
                            cornerRadius = 24.dp
                        )
                        .padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (iconContent != null || icon != null) {
                        Surface(
                            shape = CircleShape,
                            color = ItvCardSurface,
                            border = BorderStroke(1.4.dp, ItvInkBorder),
                            shadowElevation = 1.dp,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (iconContent != null) {
                                    iconContent()
                                } else if (icon != null) {
                                    Text(text = icon, fontSize = 17.sp)
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = title,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = textInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            titleBadge?.invoke()
                        }
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = subInk,
                                maxLines = 2,
                                lineHeight = 15.sp,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (headerActions != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            content = headerActions
                        )
                    }

                    if (showTopCloseButton) {
                        ItvTactileButton(
                            onClick = onDismiss,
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
                                Text(
                                    text = "✕",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = subInk
                                )
                            }
                        }
                    }
                }

                // Crisp ink-tinted separator between seasonal header and clean content surface
                HorizontalDivider(
                    thickness = 1.4.dp,
                    color = ItvInkBorder.copy(alpha = if (isDark) 0.55f else 0.28f)
                )

                // 2) Clean Body Layer
                val bodyWeightModifier = if (fillMaxHeightFraction != null) {
                    Modifier.weight(1f)
                } else {
                    Modifier.weight(1f, fill = false)
                }
                val bodyScrollModifier = if (scrollable) {
                    Modifier.verticalScroll(rememberScrollState())
                } else {
                    Modifier
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(bodyWeightModifier)
                        .graphicsLayer()
                        .then(bodyScrollModifier)
                        .padding(bodyPadding),
                    verticalArrangement = bodyVerticalArrangement,
                    horizontalAlignment = bodyHorizontalAlignment,
                    content = content
                )

                // 3) Unified Tactile Footer Bar
                if (footer != null || confirmLabel != null) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = ItvLine.copy(alpha = if (isDark) 0.55f else 0.75f)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(footerBg)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (footer != null) {
                            footer()
                        } else if (confirmLabel != null) {
                            ItvTactileButton(
                                onClick = { (onConfirm ?: onDismiss).invoke() },
                                shape = RoundedCornerShape(14.dp),
                                containerColor = ItvCardSurface,
                                contentColor = textInk,
                                borderColor = ItvInkBorder,
                                shadowColor = ItvInkShadow,
                                borderWidth = 1.6.dp,
                                shadowOffsetX = 1.5.dp,
                                shadowOffsetY = 2.5.dp,
                                modifier = Modifier.fillMaxWidth(0.54f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = confirmLabel,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = textInk
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        ItvToastHost(bottomOffset = 88.dp, isDialogOverlay = true)
    }
}

/**
 * Recessed inset tray card for grouping related details inside [ItvTactileDialog] with clean
 * layered depth.
 */
@Composable
fun ItvDialogInsetSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    verticalSpacing: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = LocalDarkTheme.current
    val labelColor = if (isDark) Color(0xFF85E3B3) else ItvGreen
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        color = ItvInsetSurface,
        border = BorderStroke(1.dp, ItvLine.copy(alpha = if (isDark) 0.60f else 0.85f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = labelColor
                )
            }
            content()
        }
    }
}

/**
 * ITV 전 서브 화면(계정 관리·코칭 설정·고객센터·권한·사용 리포트 등)에서 공통 사용하는 상단 바.
 *
 * 뒤로가기 버튼 문구("‹ 뒤로"), 택타일 버튼 스타일, 제목 폰트/색상, 상태바 여백을
 * 전 화면에서 동일하게 통일합니다.
 */
@Composable
fun ItvSubScreenTopBar(
    title: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    backLabel: String = "‹ 뒤로",
    titleBadge: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    val isDark = LocalDarkTheme.current
    val titleColor = if (isDark) Color(0xFF9BE6BC) else ItvGreen
    val bgColor = MaterialTheme.colorScheme.background

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ItvTactileButton(
                onClick = onNavigateBack,
                shape = RoundedCornerShape(12.dp),
                containerColor = ItvCardSurface,
                contentColor = titleColor,
                borderColor = ItvInkBorder,
                shadowColor = ItvInkShadow,
                borderWidth = 1.4.dp,
                shadowOffsetX = 1.dp,
                shadowOffsetY = 2.dp
            ) {
                Text(
                    text = backLabel,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 17.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                titleBadge?.invoke()
            }

            if (actions != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = actions
                )
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = ItvLine.copy(alpha = if (isDark) 0.55f else 0.78f)
        )
    }
}

/**
 * ITV 기본 `AlertDialog`를 대체하는 통일된 택타일 확인/안내/입력 다이얼로그.
 *
 * [ItvTactileDialog] 위에 일관된 확인/취소 2버튼 푸터를 제공합니다.
 */
@Composable
fun ItvTactileConfirmDialog(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String? = null,
    icon: String? = null,
    message: String? = null,
    confirmLabel: String = "확인",
    onConfirm: () -> Unit = onDismiss,
    dismissLabel: String? = "취소",
    confirmDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
    showTopCloseButton: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    val isDark = LocalDarkTheme.current
    val textInk = MaterialTheme.colorScheme.onSurface
    val confirmBg = when {
        !confirmEnabled -> ItvInsetSurface
        confirmDestructive -> Color(0xFFC8433A)
        else -> ItvGreen
    }
    val confirmFg = if (!confirmEnabled) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        Color.White
    }

    ItvTactileDialog(
        onDismiss = onDismiss,
        title = title,
        subtitle = subtitle,
        icon = icon,
        showTopCloseButton = showTopCloseButton,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!dismissLabel.isNullOrBlank()) {
                    ItvTactileButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        containerColor = ItvCardSurface,
                        contentColor = textInk,
                        borderColor = ItvInkBorder,
                        shadowColor = ItvInkShadow,
                        borderWidth = 1.5.dp,
                        shadowOffsetX = 1.dp,
                        shadowOffsetY = 2.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dismissLabel,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = textInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                ItvTactileButton(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = confirmBg,
                    contentColor = confirmFg,
                    borderColor = if (confirmEnabled) ItvInkBorder else ItvLine,
                    shadowColor = if (confirmEnabled) ItvInkShadow else Color.Transparent,
                    borderWidth = 1.6.dp,
                    shadowOffsetX = 1.5.dp,
                    shadowOffsetY = 2.5.dp,
                    modifier = Modifier.weight(if (!dismissLabel.isNullOrBlank()) 1.15f else 1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = confirmFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    ) {
        if (!message.isNullOrBlank()) {
            Text(
                text = message,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = if (isDark) Color(0xFFDCE7DF) else Color(0xFF3A3530)
            )
        }
        content?.invoke(this)
    }
}

/**
 * 서브 화면의 기본 `OutlinedButton`/`Button`을 대체하는 일관된 택타일 액션 버튼.
 */
@Composable
fun ItvTactileActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    destructive: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
) {
    val isDark = LocalDarkTheme.current
    val containerColor = when {
        !enabled -> ItvInsetSurface
        destructive && primary -> Color(0xFFC8433A)
        destructive -> if (isDark) Color(0xFF331D1C) else Color(0xFFFFF1F0)
        primary -> ItvGreen
        else -> ItvCardSurface
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        destructive && primary -> Color.White
        destructive -> if (isDark) Color(0xFFFF8F85) else Color(0xFFC8433A)
        primary -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        !enabled -> ItvLine
        destructive && !primary -> if (isDark) Color(0xFF8C4540) else Color(0xFFD67A73)
        else -> ItvInkBorder
    }

    ItvTactileButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        containerColor = containerColor,
        contentColor = contentColor,
        borderColor = borderColor,
        shadowColor = if (enabled) ItvInkShadow else Color.Transparent,
        borderWidth = 1.5.dp,
        shadowOffsetX = 1.2.dp,
        shadowOffsetY = 2.5.dp,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontSize = 13.5.sp,
                fontWeight = if (primary) FontWeight.ExtraBold else FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


