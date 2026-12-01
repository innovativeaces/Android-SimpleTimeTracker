package com.example.util.simpletimetracker.feature_phone_insights.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.Fragment
import com.google.android.material.transition.MaterialSharedAxis
import kotlin.math.abs

/** Shared motion helpers. Every effect is skipped when the system animation scale is 0. */
object Motion {

    private const val COUNT_UP_MS = 700L
    private const val PRESS_SCALE = 0.98f
    private const val TILT_DEGREES = 3f
    private const val PRESS_MS = 120L
    private const val RELEASE_MS = 260L
    private const val OVERSHOOT = 2.2f
    private const val CAMERA_DISTANCE_DP = 12000f
    private const val PARALLAX_FACTOR = 0.25f
    private const val PARALLAX_FADE_DP = 360f
    private const val PARALLAX_MIN_ALPHA = 0.55f
    private const val DRAW_IN_MS = 450L
    private const val DRAW_IN_STEP_MS = 50L
    private const val DRAW_IN_MAX_STEPS = 10

    fun reduced(context: Context): Boolean =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    fun haptic(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    /** Counts a number up. [format] builds the text for each intermediate value. */
    fun countUp(view: TextView, from: Long, to: Long, format: (Long) -> CharSequence) {
        view.text = format(to)
        if (reduced(view.context) || from == to) return
        val animator = ValueAnimator.ofFloat(from.toFloat(), to.toFloat()).apply {
            duration = COUNT_UP_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { view.text = format((it.animatedValue as Float).toLong()) }
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) = animator.cancel()
        })
        animator.start()
    }

    /** Gentle press: shrinks a little and tilts toward the finger, then springs back. */
    @SuppressLint("ClickableViewAccessibility")
    fun pressSpring(view: View) {
        view.cameraDistance = CAMERA_DISTANCE_DP * view.resources.displayMetrics.density
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> tilt(v, event)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release(v)
            }
            false
        }
    }

    private fun tilt(v: View, event: MotionEvent) {
        if (reduced(v.context) || v.width == 0 || v.height == 0) return
        val dx = ((event.x / v.width) * 2f - 1f).coerceIn(-1f, 1f)
        val dy = ((event.y / v.height) * 2f - 1f).coerceIn(-1f, 1f)
        v.animate().scaleX(PRESS_SCALE).scaleY(PRESS_SCALE)
            .rotationY(dx * TILT_DEGREES).rotationX(-dy * TILT_DEGREES)
            .setDuration(PRESS_MS).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun release(v: View) {
        v.animate().scaleX(1f).scaleY(1f).rotationX(0f).rotationY(0f)
            .setDuration(RELEASE_MS).setInterpolator(OvershootInterpolator(OVERSHOOT)).start()
    }

    /** Hero parallax: lags behind the scroll and fades slightly. Call from the scroll listener. */
    fun parallax(view: View, scrollY: Int) {
        val fadeRange = PARALLAX_FADE_DP * view.resources.displayMetrics.density
        view.translationY = scrollY * PARALLAX_FACTOR
        view.alpha = (1f - abs(scrollY) / fadeRange * (1f - PARALLAX_MIN_ALPHA)).coerceIn(PARALLAX_MIN_ALPHA, 1f)
    }

    /** Draws a bar in from the left. [index] staggers a column of bars. */
    fun drawIn(view: View, index: Int) {
        if (reduced(view.context)) return
        view.pivotX = 0f
        view.scaleX = 0f
        view.animate().scaleX(1f).setDuration(DRAW_IN_MS)
            .setStartDelay(minOf(index, DRAW_IN_MAX_STEPS) * DRAW_IN_STEP_MS)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    /** Slide + fade between screens on the horizontal axis. Skipped if the fragment already has one. */
    fun applyScreenTransitions(fragment: Fragment) {
        if (reduced(fragment.requireContext())) return
        if (fragment.enterTransition == null) fragment.enterTransition = MaterialSharedAxis(MaterialSharedAxis.X, true)
        if (fragment.returnTransition == null) fragment.returnTransition = MaterialSharedAxis(MaterialSharedAxis.X, false)
        if (fragment.exitTransition == null) fragment.exitTransition = MaterialSharedAxis(MaterialSharedAxis.X, true)
        if (fragment.reenterTransition == null) fragment.reenterTransition = MaterialSharedAxis(MaterialSharedAxis.X, false)
    }
}

/** Skeleton bar with a light sweep across it. Static when animations are off. */
class ShimmerView(context: Context, @ColorInt private val base: Int, radiusPx: Float) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val matrix = Matrix()
    private val radius = radiusPx
    private var shift = 0f
    private var animator: ValueAnimator? = null
    private val sweep = LinearGradient(
        0f, 0f, SWEEP_WIDTH, 0f,
        intArrayOf(0, ColorUtils.setAlphaComponent(base, SWEEP_ALPHA), 0),
        null, Shader.TileMode.CLAMP,
    )

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Motion.reduced(context)) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = SWEEP_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                shift = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        paint.shader = null
        paint.color = ColorUtils.setAlphaComponent(base, BASE_ALPHA)
        canvas.drawRoundRect(rect, radius, radius, paint)
        if (animator == null) return
        matrix.setTranslate(-SWEEP_WIDTH + shift * (width + SWEEP_WIDTH), 0f)
        sweep.setLocalMatrix(matrix)
        paint.shader = sweep
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private companion object {
        const val SWEEP_WIDTH = 240f
        const val SWEEP_MS = 1200L
        const val SWEEP_ALPHA = 60
        const val BASE_ALPHA = 30
    }
}
