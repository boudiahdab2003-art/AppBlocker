package com.appblocker.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.min

/**
 * **Rings that breathe, around the blocked app's icon** — the "Tide" block screen (invariant 118).
 *
 * 29 Nov 2026, his ask "can you update the style of the blocking screen"; shown three looks side
 * by side, he picked Tide: deep sea-blue, and rings that slowly grow and shrink so he can breathe
 * with them while the urge passes. The moment of a block is the moment the urge is strongest, and
 * an urge is a wave — it rises, peaks and falls within minutes. This gives him something to do
 * with those minutes instead of fighting the screen.
 *
 * One breath is [BREATH_MS]: in for [INHALE_FRACTION] of it, out for the rest (a longer out-breath
 * is the calming one). [cue], when set, says which half he is in.
 *
 * Runs only while it can be seen: the animator starts when the view becomes visible in an attached
 * window and stops when it is hidden or the cover is taken down, so a cover that is cached between
 * blocks costs nothing. With the phone's animations switched off it draws one still frame and the
 * cue says [stillText] instead.
 */
class BreathingRingsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** The rings' colour; the theme's own, set by `BlockScreenRenderer.applyTheme`. */
    var color: Int = Color.WHITE
        set(value) {
            field = value
            glowFor = 0f // rebuild the glow shader in the new colour
            invalidate()
        }

    /** The line under the rings that follows the breath; null when the layout has none. */
    var cue: TextView? = null
    var inhaleText: CharSequence = ""
    var exhaleText: CharSequence = ""
    var stillText: CharSequence = ""

    /** 0 = fully out, 1 = fully in. */
    private var amount = 0f
    private var inhaling: Boolean? = null
    private var animator: ValueAnimator? = null

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private var glowFor = 0f
    private val density = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val max = min(width, height) / 2f - 2 * density
        if (max <= 0f) return
        val scale = MIN_SCALE + (1f - MIN_SCALE) * amount
        // The soft glow inside the innermost ring, in the theme's colour. Built once per size and
        // colour, then drawn through a scaled canvas: a new shader every frame would be an
        // allocation sixty times a second for as long as the cover is up.
        val base = max * 0.56f
        if (glowFor != base) {
            glow.shader = RadialGradient(
                cx, cy, base.coerceAtLeast(1f),
                withAlpha(color, 0.22f), withAlpha(color, 0.03f), Shader.TileMode.CLAMP,
            )
            glowFor = base
        }
        val inner = base * scale
        canvas.save()
        canvas.scale(scale, scale, cx, cy)
        canvas.drawCircle(cx, cy, base, glow)
        canvas.restore()
        ring(canvas, cx, cy, max * scale, 1f, 0.12f + 0.06f * amount)
        ring(canvas, cx, cy, max * 0.78f * scale, 1f, 0.24f + 0.10f * amount)
        ring(canvas, cx, cy, inner, 2f, 0.50f + 0.35f * amount)
    }

    private fun ring(canvas: Canvas, cx: Float, cy: Float, r: Float, widthDp: Float, alpha: Float) {
        stroke.strokeWidth = widthDp * density
        stroke.color = withAlpha(color, alpha)
        canvas.drawCircle(cx, cy, r, stroke)
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) start() else stop()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    private fun start() {
        if (animator != null) return
        val animationsOn = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()
        if (!animationsOn) {
            amount = 0.5f
            inhaling = null
            cue?.text = stillText
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = BREATH_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { a ->
                val b = breathAt(a.animatedValue as Float)
                amount = b.amount
                if (inhaling != b.inhaling) {
                    inhaling = b.inhaling
                    cue?.text = if (b.inhaling) inhaleText else exhaleText
                }
                invalidate()
            }
            start()
        }
    }

    private fun stop() {
        animator?.cancel()
        animator = null
        inhaling = null
    }

    /** Where in one breath a moment is: which half, and how full. */
    data class Breath(val inhaling: Boolean, val amount: Float)

    companion object {
        /** One breath: four seconds in, six out. */
        const val BREATH_MS = 10_000L
        const val INHALE_FRACTION = 0.4f

        /** How small the rings get on the out-breath, against their full size. */
        const val MIN_SCALE = 0.84f

        /**
         * The breath at [fraction] of one cycle (0..1). Pure, so the rhythm is tested rather than
         * watched: eased in and out at both ends, never a jump.
         */
        fun breathAt(fraction: Float): Breath {
            val f = fraction.coerceIn(0f, 1f)
            return if (f < INHALE_FRACTION) {
                Breath(true, ease(f / INHALE_FRACTION))
            } else {
                Breath(false, 1f - ease((f - INHALE_FRACTION) / (1f - INHALE_FRACTION)))
            }
        }

        private fun ease(x: Float): Float = ((1 - cos(Math.PI * x)) / 2).toFloat()

        private fun withAlpha(c: Int, a: Float): Int =
            Color.argb((a.coerceIn(0f, 1f) * 255).toInt(), Color.red(c), Color.green(c), Color.blue(c))
    }
}
