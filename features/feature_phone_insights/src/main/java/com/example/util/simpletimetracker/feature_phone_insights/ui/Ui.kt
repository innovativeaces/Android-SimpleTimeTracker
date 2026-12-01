package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.util.simpletimetracker.feature_phone_insights.R
import com.example.util.simpletimetracker.feature_phone_insights.domain.AppCategory
import com.google.android.material.button.MaterialButton

/**
 * Design tokens and small view builders. Colours come from the Simple Time Tracker theme
 * attributes so light, dark and accent themes keep working. Spacing follows an 8dp grid.
 */
class Ui(val context: Context) {

    private val density = context.resources.displayMetrics.density

    fun dp(value: Int): Int = (value * density).toInt()

    @ColorInt
    fun attr(@AttrRes attr: Int): Int {
        val tv = TypedValue()
        context.theme.resolveAttribute(attr, tv, true)
        return if (tv.resourceId != 0) ContextCompat.getColor(context, tv.resourceId) else tv.data
    }

    val textPrimary: Int get() = attr(R.attr.appTextPrimaryColor)
    val textMuted: Int get() = ColorUtils.setAlphaComponent(textPrimary, MUTED_ALPHA)

    /** Page and card surfaces for Sutra screens: tinted light, navy dark, so cards never vanish into the page. */
    val backgroundColor: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_bg_dark else R.color.pi_bg_light)
    val cardColor: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_card_dark else R.color.pi_card_light)
    val isDark: Boolean get() = ColorUtils.calculateLuminance(attr(R.attr.appBackgroundColor)) < DARK_LUMINANCE

    /** Warm streak colour, readable on cards in light and dark. */
    val streakColor: Int get() = if (isDark) Color.parseColor("#FFB74D") else Color.parseColor("#B45309")
    val good: Int get() = ContextCompat.getColor(context, R.color.pi_good)
    val bad: Int get() = ContextCompat.getColor(context, R.color.pi_bad)

    /** Brand accent: Sutra cyan on dark backgrounds, deep blue on light ones. */
    val accent: Int
        get() = ContextCompat.getColor(context, if (isDark) R.color.pi_cyan else R.color.pi_blue_deep)

    val onAccent: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_on_primary_dark else R.color.pi_on_primary_light)

    /** Material 3 container tones. */
    val primaryContainer: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_primary_container_dark else R.color.pi_primary_container_light)
    val onPrimaryContainer: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_on_primary_container_dark else R.color.pi_on_primary_container_light)
    val secondaryContainer: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_secondary_container_dark else R.color.pi_secondary_container_light)
    val tertiary: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_tertiary_dark else R.color.pi_tertiary_light)
    val navColor: Int get() = ContextCompat.getColor(context, if (isDark) R.color.pi_nav_dark else R.color.pi_nav_light)

    fun categoryColor(category: AppCategory): Int = ContextCompat.getColor(
        context,
        when (category) {
            AppCategory.SOCIAL -> R.color.pi_cat_social
            AppCategory.WORK -> R.color.pi_cat_work
            AppCategory.COMMUNICATION -> R.color.pi_cat_communication
            AppCategory.ENTERTAINMENT -> R.color.pi_cat_entertainment
            AppCategory.GAMES -> R.color.pi_cat_games
            AppCategory.SHOPPING -> R.color.pi_cat_shopping
            AppCategory.LEARNING -> R.color.pi_cat_learning
            AppCategory.OTHER -> R.color.pi_cat_other
        },
    )

    // ---- Type scale: display 40, title 20, headline 16, body 14, caption 12 ----

    fun text(
        value: CharSequence,
        sizeSp: Float = BODY,
        bold: Boolean = false,
        @ColorInt color: Int = textPrimary,
    ): TextView = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    fun muted(value: CharSequence, sizeSp: Float = CAPTION) = text(value, sizeSp, color = textMuted)

    fun lp(width: Int = ViewGroup.LayoutParams.MATCH_PARENT, height: Int = ViewGroup.LayoutParams.WRAP_CONTENT) =
        LinearLayout.LayoutParams(width, height)

    fun spacer(heightDp: Int): View = View(context).apply { layoutParams = lp(height = dp(heightDp)) }

    fun rounded(@ColorInt color: Int, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    fun heroGradient(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(
            ContextCompat.getColor(context, R.color.pi_blue_deep),
            ContextCompat.getColor(context, R.color.pi_blue_indigo),
        ),
    ).apply { cornerRadius = dp(CARD_RADIUS_DP).toFloat() }

    fun icon(@DrawableRes res: Int, sizeDp: Int = 24, @ColorInt tint: Int = textPrimary): ImageView =
        ImageView(context).apply {
            setImageResource(res)
            imageTintList = ColorStateList.valueOf(tint)
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    /** Round tinted badge with an icon, used in rows and onboarding. */
    fun badge(@DrawableRes res: Int, @ColorInt color: Int, sizeDp: Int = 48): View {
        val box = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(color, BADGE_ALPHA))
            }
        }
        box.addView(icon(res, sizeDp / 2, color))
        return box
    }

    /** Tinted pill. The text colour is nudged until it reads at 4.5:1 on its own tint over [surface]. */
    fun chip(label: String, @ColorInt color: Int, @ColorInt surface: Int = cardColor): TextView {
        val tint = ColorUtils.setAlphaComponent(color, CHIP_ALPHA)
        val pill = ColorUtils.compositeColors(tint, surface)
        return text(label, CAPTION, bold = true, color = readable(color, pill)).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = rounded(tint, CHIP_RADIUS_DP)
        }
    }

    /** Moves [color] toward black or white (whichever helps) until it reaches [MIN_CONTRAST] on [background]. */
    @ColorInt
    fun readable(@ColorInt color: Int, @ColorInt background: Int): Int {
        val target = if (ColorUtils.calculateLuminance(background) > MID_LUMINANCE) Color.BLACK else Color.WHITE
        var result = color
        var step = 0
        while (ColorUtils.calculateContrast(result, background) < MIN_CONTRAST && step < READABLE_STEPS) {
            step++
            result = ColorUtils.blendARGB(color, target, step / READABLE_STEPS.toFloat())
        }
        return result
    }

    fun primaryButton(label: String, onClick: () -> Unit): MaterialButton = MaterialButton(context).apply {
        text = label
        isAllCaps = false
        letterSpacing = 0f
        textSize = HEADLINE
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        minimumHeight = dp(BUTTON_HEIGHT_DP)
        cornerRadius = dp(BUTTON_HEIGHT_DP / 2)
        backgroundTintList = ColorStateList.valueOf(accent)
        setTextColor(onAccent)
        layoutParams = lp(height = dp(BUTTON_HEIGHT_DP))
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }
    }

    fun textButton(label: String, onClick: () -> Unit): MaterialButton = MaterialButton(context).apply {
        text = label
        isAllCaps = false
        letterSpacing = 0f
        backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        elevation = 0f
        stateListAnimator = null
        setTextColor(accent)
        minimumHeight = dp(MIN_TOUCH_DP)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }
    }

    /** Switch colours in the Sutra palette (primary track when on, tonal when off). */
    fun tintSwitch(switch: com.google.android.material.switchmaterial.SwitchMaterial) {
        val on = intArrayOf(android.R.attr.state_checked)
        val off = intArrayOf(-android.R.attr.state_checked)
        switch.thumbTintList = ColorStateList(arrayOf(on, off), intArrayOf(onAccent, textMuted))
        switch.trackTintList = ColorStateList(
            arrayOf(on, off),
            intArrayOf(accent, ColorUtils.setAlphaComponent(textPrimary, DIVIDER_ALPHA)),
        )
    }

    /** Adds a rounded card to [parent] and returns its inner column. */
    fun card(parent: LinearLayout, title: String? = null, subtitle: String? = null): LinearLayout {
        val root = LayoutInflater.from(context).inflate(R.layout.pi_card, parent, false)
        parent.addView(root)
        (root as? com.google.android.material.card.MaterialCardView)?.setCardBackgroundColor(cardColor)
        val body = root.findViewById<LinearLayout>(R.id.piCardBody)
        if (title != null) {
            body.addView(text(title, HEADLINE, bold = true))
            if (subtitle != null) body.addView(muted(subtitle).apply { setPadding(0, dp(4), 0, 0) })
            body.addView(spacer(SPACE_2))
        }
        return body
    }

    /** Friendly icon that pops in and floats gently, with one line of text under it. */
    fun emptyState(parent: LinearLayout, @DrawableRes iconRes: Int, line: String) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(40), dp(24), dp(40))
            layoutParams = lp()
        }
        val badge = badge(iconRes, accent, 72)
        val label = text(line, BODY, color = textMuted).apply { gravity = Gravity.CENTER }
        box.addView(badge)
        box.addView(spacer(SPACE_2))
        box.addView(label)
        parent.addView(box)
        if (Motion.reduced(context)) return
        badge.scaleX = 0f
        badge.scaleY = 0f
        label.alpha = 0f
        badge.animate().scaleX(1f).scaleY(1f).setDuration(EMPTY_POP_MS)
            .setInterpolator(OvershootInterpolator()).withEndAction { float(badge) }.start()
        label.animate().alpha(1f).setStartDelay(EMPTY_POP_MS / 2).setDuration(ANIM_MS).start()
    }

    private fun float(view: View) {
        if (!view.isAttachedToWindow) return
        view.animate().translationY(-dp(SPACE_1).toFloat()).setDuration(FLOAT_MS)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                if (view.isAttachedToWindow) {
                    view.animate().translationY(0f).setDuration(FLOAT_MS)
                        .setInterpolator(AccelerateDecelerateInterpolator())
                        .withEndAction { float(view) }.start()
                }
            }.start()
    }

    /** Ripple background for tappable rows, plus a haptic tick on tap. */
    fun makeTappable(view: View, onClick: () -> Unit) {
        val tv = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        view.setBackgroundResource(tv.resourceId)
        view.isClickable = true
        view.isFocusable = true
        view.setOnClickListener {
            Motion.haptic(it)
            onClick()
        }
    }

    /** Shimmering placeholder cards shown while data loads, so the screen is never blank. */
    fun skeleton(parent: LinearLayout, cards: Int = 3) {
        repeat(cards) {
            val body = card(parent)
            repeat(3) { index ->
                val bar = ShimmerView(context, textPrimary, dp(7).toFloat()).apply {
                    layoutParams = lp(width = if (index == 0) dp(120) else ViewGroup.LayoutParams.MATCH_PARENT, height = dp(14))
                        .apply { bottomMargin = dp(SPACE_1 + 4) }
                }
                body.addView(bar)
            }
        }
    }

    /** Fade and slide children in one after another. 200ms each, ease-in-out. */
    fun staggerIn(parent: ViewGroup) {
        if (Motion.reduced(context)) return
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            child.alpha = 0f
            child.translationY = dp(SPACE_2).toFloat()
            child.animate().alpha(1f).translationY(0f)
                .setStartDelay(minOf(i, STAGGER_MAX) * STAGGER_MS).setDuration(ANIM_MS)
                .setInterpolator(AccelerateDecelerateInterpolator()).start()
        }
    }

    fun divider(): View = View(context).apply {
        layoutParams = lp(height = 1)
        setBackgroundColor(ColorUtils.setAlphaComponent(textPrimary, DIVIDER_ALPHA))
    }

    /** Thin rounded progress bar, 0f..1f. */
    fun progressBar(fraction: Float, @ColorInt color: Int, index: Int = 0): View {
        val track = LinearLayout(context).apply {
            layoutParams = lp(height = dp(10))
            background = rounded(ColorUtils.setAlphaComponent(textPrimary, DIVIDER_ALPHA), 5)
        }
        val fill = View(context).apply {
            background = rounded(color, 5)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fraction.coerceIn(MIN_FILL, 1f))
        }
        track.weightSum = 1f
        Motion.drawIn(fill, index)
        track.addView(fill)
        track.addView(
            View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - fraction.coerceIn(MIN_FILL, 1f))
            },
        )
        return track
    }

    /** "Step 2 of 4" with a thin segmented bar, for the guided setup. Light text: it sits on the hero gradient. */
    fun stepBar(step: Int, total: Int, label: String = "Step"): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = lp()
        }
        box.addView(text("$label $step of $total", CAPTION, bold = true, color = Color.WHITE))
        box.addView(spacer(SPACE_1 * 2))
        val bar = LinearLayout(context).apply { gravity = Gravity.CENTER }
        repeat(total) { index ->
            val alpha = if (index < step) FULL_ALPHA else DIM_ALPHA
            bar.addView(
                View(context).apply {
                    background = rounded(ColorUtils.setAlphaComponent(Color.WHITE, alpha), 2)
                    layoutParams = LinearLayout.LayoutParams(dp(STEP_SEGMENT_DP), dp(4)).apply {
                        marginStart = dp(2)
                        marginEnd = dp(2)
                    }
                },
            )
        }
        box.addView(bar)
        box.addView(spacer(SPACE_2))
        return box
    }

    companion object {
        const val DISPLAY = 40f
        const val TITLE = 20f
        const val HEADLINE = 16f
        const val BODY = 14f
        const val CAPTION = 12f
        const val SPACE_1 = 4
        const val SPACE_2 = 8
        const val SPACE_3 = 16
        const val CARD_RADIUS_DP = 28
        private const val CHIP_RADIUS_DP = 16
        private const val BUTTON_HEIGHT_DP = 56
        private const val MIN_TOUCH_DP = 48
        private const val MUTED_ALPHA = 178
        private const val BADGE_ALPHA = 36
        private const val CHIP_ALPHA = 36
        private const val DIVIDER_ALPHA = 30
        private const val DARK_LUMINANCE = 0.4
        private const val MID_LUMINANCE = 0.5
        private const val MIN_CONTRAST = 4.5
        private const val READABLE_STEPS = 20
        private const val EMPTY_POP_MS = 420L
        private const val FLOAT_MS = 1600L
        private const val STAGGER_MAX = 8
        private const val STAGGER_MS = 40L
        private const val ANIM_MS = 200L
        private const val MIN_FILL = 0.02f
        private const val FULL_ALPHA = 255
        private const val DIM_ALPHA = 90
        private const val STEP_SEGMENT_DP = 36
    }
}
