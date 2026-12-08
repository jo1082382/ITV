package com.example.itv.presentation.coaching

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable

/**
 * Shared native-View tactile styling tokens & drawables for ITV floating overlays
 * (coaching HUDs, mission cards, bedtime care dialogs, and gentle top banners),
 * keeping out-of-app overlays visually unified with the in-app Compose tactile card system.
 */
internal object ItvOverlayTactileStyle {
    // Daytime warm paper palette (matches ItvVisualTheme light mode)
    val PAPER_BG: Int = Color.parseColor("#FFFDF7")
    val PAPER_INSET_BG: Int = Color.parseColor("#F3F6EE")
    val PAPER_INSET_BORDER: Int = Color.parseColor("#C7D9C8")
    val PAPER_SECONDARY_BG: Int = Color.parseColor("#F6F1E6")
    val INK_BORDER: Int = Color.parseColor("#2F3A32")
    val INK_SHADOW: Int = Color.parseColor("#3D241E19")
    val ITV_GREEN: Int = Color.parseColor("#2E7D32")
    val ITV_GREEN_DARK: Int = Color.parseColor("#1D4E22")
    val ITV_GREEN_PILL_BG: Int = Color.parseColor("#E6F3E8")
    val ITV_GREEN_PILL_BORDER: Int = Color.parseColor("#A7D0AE")
    val TEXT_PRIMARY: Int = Color.parseColor("#1D2C22")
    val TEXT_BODY: Int = Color.parseColor("#3B443D")
    val TEXT_MUTED: Int = Color.parseColor("#667068")
    val DIVIDER_WARM: Int = Color.parseColor("#E3DDD0")
    val ALERT_WARM: Int = Color.parseColor("#B8431B")
    val ALERT_RED: Int = Color.parseColor("#C62828")

    // Night warm forest palette (matches ItvVisualTheme dark mode, low blue-light glare)
    val NIGHT_BG: Int = Color.parseColor("#18231C")
    val NIGHT_INSET_BG: Int = Color.parseColor("#111A14")
    val NIGHT_BORDER: Int = Color.parseColor("#47624F")
    val NIGHT_INSET_BORDER: Int = Color.parseColor("#2F4336")
    val NIGHT_SHADOW: Int = Color.parseColor("#66080E0A")
    val NIGHT_TEXT_PRIMARY: Int = Color.parseColor("#F3EFE7")
    val NIGHT_TEXT_SUB: Int = Color.parseColor("#B4C3B7")
    val NIGHT_TEXT_MUTED: Int = Color.parseColor("#7D9183")
    val NIGHT_GREEN_FILL: Int = Color.parseColor("#245C36")
    val NIGHT_GREEN_STROKE: Int = Color.parseColor("#66BB80")
    val NIGHT_MINT_FILL: Int = Color.parseColor("#7DD39A")
    val NIGHT_MINT_INK: Int = Color.parseColor("#0D2215")
    val NIGHT_CHIP_ACTIVE_BG: Int = Color.parseColor("#1D4B2E")
    val NIGHT_CHIP_ACTIVE_STROKE: Int = Color.parseColor("#66BB80")
    val NIGHT_PILL_BG: Int = Color.parseColor("#F21A241D")
    val NIGHT_PILL_DEFAULT_STROKE: Int = Color.parseColor("#998BB899")
    val NIGHT_SECONDARY_BTN_BG: Int = Color.parseColor("#203026")
    val NIGHT_SECONDARY_BTN_STROKE: Int = Color.parseColor("#47624F")
    val NIGHT_STOP_RED: Int = Color.parseColor("#F28B82")

    private fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

    fun tactilePaperCard(
        context: Context,
        cornerRadiusDp: Float = 20f,
        fillColor: Int = PAPER_BG,
        strokeColor: Int = INK_BORDER,
        shadowColor: Int = INK_SHADOW,
        strokeWidthDp: Float = 1.8f,
        shadowOffsetXDp: Float = 2f,
        shadowOffsetYDp: Float = 4f,
    ): Drawable = buildTactileLayer(
        context = context,
        cornerRadiusDp = cornerRadiusDp,
        fillColor = fillColor,
        strokeColor = strokeColor,
        shadowColor = shadowColor,
        strokeWidthDp = strokeWidthDp,
        shadowOffsetXDp = shadowOffsetXDp,
        shadowOffsetYDp = shadowOffsetYDp,
    )

    fun tactileNightCard(
        context: Context,
        cornerRadiusDp: Float = 20f,
        fillColor: Int = NIGHT_BG,
        strokeColor: Int = NIGHT_BORDER,
        shadowColor: Int = NIGHT_SHADOW,
        strokeWidthDp: Float = 1.6f,
    ): Drawable = buildTactileLayer(
        context = context,
        cornerRadiusDp = cornerRadiusDp,
        fillColor = fillColor,
        strokeColor = strokeColor,
        shadowColor = shadowColor,
        strokeWidthDp = strokeWidthDp,
        shadowOffsetXDp = 2f,
        shadowOffsetYDp = 4f,
    )

    fun tactileInsetBox(
        context: Context,
        cornerRadiusDp: Float = 14f,
        fillColor: Int = PAPER_INSET_BG,
        strokeColor: Int = PAPER_INSET_BORDER,
        strokeWidthDp: Float = 1.2f,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = cornerRadiusDp * context.resources.displayMetrics.density
        setColor(fillColor)
        if (strokeWidthDp > 0f && strokeColor != Color.TRANSPARENT) {
            setStroke(dp(context, strokeWidthDp), strokeColor)
        }
    }

    fun tactilePillBadge(
        context: Context,
        fillColor: Int = ITV_GREEN_PILL_BG,
        strokeColor: Int = ITV_GREEN_PILL_BORDER,
        strokeWidthDp: Float = 1.2f,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 999f * context.resources.displayMetrics.density
        setColor(fillColor)
        if (strokeWidthDp > 0f && strokeColor != Color.TRANSPARENT) {
            setStroke(dp(context, strokeWidthDp), strokeColor)
        }
    }

    fun tactileButtonBackground(
        context: Context,
        fillColor: Int,
        strokeColor: Int,
        shadowColor: Int = INK_SHADOW,
        cornerRadiusDp: Float = 13f,
        strokeWidthDp: Float = 1.6f,
    ): StateListDrawable {
        val normal = buildTactileLayer(
            context = context,
            cornerRadiusDp = cornerRadiusDp,
            fillColor = fillColor,
            strokeColor = strokeColor,
            shadowColor = shadowColor,
            strokeWidthDp = strokeWidthDp,
            shadowOffsetXDp = 1.5f,
            shadowOffsetYDp = 3f,
        )
        val pressed = buildTactileLayer(
            context = context,
            cornerRadiusDp = cornerRadiusDp,
            fillColor = fillColor,
            strokeColor = strokeColor,
            shadowColor = Color.TRANSPARENT,
            strokeWidthDp = strokeWidthDp,
            shadowOffsetXDp = 0f,
            shadowOffsetYDp = 0f,
            topInsetDp = 2f,
        )
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    private fun buildTactileLayer(
        context: Context,
        cornerRadiusDp: Float,
        fillColor: Int,
        strokeColor: Int,
        shadowColor: Int,
        strokeWidthDp: Float,
        shadowOffsetXDp: Float,
        shadowOffsetYDp: Float,
        topInsetDp: Float = 0f,
    ): LayerDrawable {
        val density = context.resources.displayMetrics.density
        val radiusPx = cornerRadiusDp * density
        val strokePx = if (strokeWidthDp > 0f) dp(context, strokeWidthDp) else 0
        val ox = if (shadowOffsetXDp > 0f) dp(context, shadowOffsetXDp) else 0
        val oy = if (shadowOffsetYDp > 0f) dp(context, shadowOffsetYDp) else 0
        val topInset = if (topInsetDp > 0f) dp(context, topInsetDp) else 0

        val shadow = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(shadowColor)
        }
        val body = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            if (strokePx > 0 && strokeColor != Color.TRANSPARENT) {
                setStroke(strokePx, strokeColor)
            }
        }
        return LayerDrawable(arrayOf(shadow, body)).apply {
            setLayerInset(0, ox, oy + topInset, 0, 0)
            setLayerInset(1, 0, topInset, ox, oy)
        }
    }
}
