package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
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
    val cardColor: Int get() = attr(R.attr.appCardBackgroundColor)
    val isDark: Boolean get() = ColorUtils.calculateLuminance(attr(R.attr.appBackgroundColor)) < DARK_LUMINANCE
    val good: Int get() = ContextCompat.getColor(context, R.color.pi_good)
    val bad: Int get() = ContextCompat.getColor(context, R.color.pi_bad)

    /** Brand accent: Sutra cyan on dark backgrounds, deep blue on light ones. */
    val accent: Int
        get() = ContextCompat.getColor(context, if (isDark) R.color.pi_cyan else R.color.pi_blue_deep)

    val onAccent: Int get() = if (isDark) Color.parseColor("#06223F") else Color.WHITE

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
            ContextCompat.getColor(context, R.color.pi_blue_indigo),
            ContextCompat.getColor(context, R.color.pi_blue_deep),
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

    fun chip(label: String, @ColorInt color: Int): TextView = text(label, CAPTION, bold = true, color = color).apply {
        setPadding(dp(10), dp(4), dp(10), dp(4))
        background = rounded(ColorUtils.setAlphaComponent(color, CHIP_ALPHA), CHIP_RADIUS_DP)
    }

    fun primaryButton(label: String, onClick: () -> Unit): MaterialButton = MaterialButton(context).apply {
        text = label
        isAllCaps = false
        textSize = BODY
        typeface = Typeface.DEFAULT_BOLD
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

    /** Adds a rounded card to [parent] and returns its inner column. */
    fun card(parent: LinearLayout, title: String? = null, subtitle: String? = null): LinearLayout {
        val root = LayoutInflater.from(context).inflate(R.layout.pi_card, parent, false)
        parent.addView(root)
        val body = root.findViewById<LinearLayout>(R.id.piCardBody)
        if (title != null) {
            body.addView(text(title, HEADLINE, bold = true))
            if (subtitle != null) body.addView(muted(subtitle).apply { setPadding(0, dp(4), 0, 0) })
            body.addView(spacer(SPACE_2))
        }
        return body
    }

    fun emptyState(parent: LinearLayout, @DrawableRes iconRes: Int, line: String) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(40), dp(24), dp(40))
            layoutParams = lp()
        }
        box.addView(badge(iconRes, accent, 72))
        box.addView(spacer(SPACE_2))
        box.addView(text(line, BODY, color = textMuted).apply { gravity = Gravity.CENTER })
        parent.addView(box)
    }

    /** Pulsing placeholder cards shown while data loads, so the screen is never blank. */
    fun skeleton(parent: LinearLayout, cards: Int = 3) {
        repeat(cards) {
            val body = card(parent)
            repeat(3) { index ->
                val bar = View(context).apply {
                    layoutParams = lp(width = if (index == 0) dp(120) else ViewGroup.LayoutParams.MATCH_PARENT, height = dp(14))
                        .apply { bottomMargin = dp(SPACE_1 + 4) }
                    background = rounded(ColorUtils.setAlphaComponent(textPrimary, SKELETON_ALPHA), 7)
                }
                body.addView(bar)
                pulse(bar)
            }
        }
    }

    private fun pulse(view: View) {
        ObjectAnimator.ofFloat(view, View.ALPHA, 1f, PULSE_LOW).apply {
            duration = PULSE_MS
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) = cancel()
            })
        }
    }

    /** Fade and slide children in one after another. 200ms each, ease-in-out. */
    fun staggerIn(parent: ViewGroup) {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            child.alpha = 0f
            child.translationY = dp(SPACE_2).toFloat()
            child.animate().alpha(1f).translationY(0f)
                .setStartDelay(i * STAGGER_MS).setDuration(ANIM_MS)
                .setInterpolator(AccelerateDecelerateInterpolator()).start()
        }
    }

    fun divider(): View = View(context).apply {
        layoutParams = lp(height = 1)
        setBackgroundColor(ColorUtils.setAlphaComponent(textPrimary, DIVIDER_ALPHA))
    }

    /** Thin rounded progress bar, 0f..1f. */
    fun progressBar(fraction: Float, @ColorInt color: Int): View {
        val track = LinearLayout(context).apply {
            layoutParams = lp(height = dp(6))
            background = rounded(ColorUtils.setAlphaComponent(textPrimary, DIVIDER_ALPHA), 3)
        }
        val fill = View(context).apply {
            background = rounded(color, 3)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, fraction.coerceIn(MIN_FILL, 1f))
        }
        track.weightSum = 1f
        track.addView(fill)
        track.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - fraction.coerceIn(MIN_FILL, 1f))
        })
        return track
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
        const val CARD_RADIUS_DP = 20
        private const val CHIP_RADIUS_DP = 12
        private const val BUTTON_HEIGHT_DP = 56
        private const val MIN_TOUCH_DP = 48
        private const val MUTED_ALPHA = 178
        private const val BADGE_ALPHA = 36
        private const val CHIP_ALPHA = 36
        private const val SKELETON_ALPHA = 30
        private const val DIVIDER_ALPHA = 30
        private const val DARK_LUMINANCE = 0.4
        private const val PULSE_MS = 700L
        private const val PULSE_LOW = 0.35f
        private const val STAGGER_MS = 40L
        private const val ANIM_MS = 200L
        private const val MIN_FILL = 0.02f
    }
}
