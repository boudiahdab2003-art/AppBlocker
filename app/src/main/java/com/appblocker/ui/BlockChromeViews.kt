package com.appblocker.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.appblocker.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Keeps block-screen content and action buttons at a comfortable reading width on tablets and
 * landscape phones (640 dp cap, matching `Dimens.PageMaxWidth` in Compose), while staying full
 * width on portrait phones.
 */
class MaxWidthLinearLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val maxWidthPx = (MAX_WIDTH_DP * resources.displayMetrics.density).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(widthMeasureSpec)
        val size = MeasureSpec.getSize(widthMeasureSpec)
        val capped = if (mode != MeasureSpec.UNSPECIFIED && size > maxWidthPx) {
            MeasureSpec.makeMeasureSpec(maxWidthPx, mode)
        } else {
            widthMeasureSpec
        }
        super.onMeasure(capped, heightMeasureSpec)
    }

    companion object {
        const val MAX_WIDTH_DP = 640
    }
}

/**
 * Sanctuary's top bar: "Blocked" at the start, the reclaimed minutes at the end — on one line while
 * both fit whole, and the minutes on a second line when they do not.
 *
 * A plain weighted row gave the minutes their full width first and left the title the rest, so at a
 * large font, or with a piece set to Huge, "Blocked" was cut into "Block / ed" and "Locked during
 * Strict Mode" stood four lines tall. Deliberately not a [LinearLayout]: the piece editor reorders
 * and re-aligns those, and this bar keeps its own two slots.
 */
class HeaderBarLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ViewGroup(context, attrs) {

    private val gapPx = (12 * resources.displayMetrics.density).toInt()
    private val lineGapPx = (4 * resources.displayMetrics.density).toInt()

    /** True when the two pieces stand on two lines. Visible for the rendering tests. */
    var stacked = false
        private set

    private fun shown(): List<View> = (0 until childCount).map(::getChildAt).filter { it.visibility != GONE }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val unbounded = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED
        val avail = (MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight).coerceAtLeast(0)
        val childWidth = if (unbounded) MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        else MeasureSpec.makeMeasureSpec(avail, MeasureSpec.AT_MOST)
        val childHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val pieces = shown()
        pieces.forEach { it.measure(childWidth, childHeight) }
        val oneLine = pieces.sumOf { it.measuredWidth } + gapPx * (pieces.size - 1).coerceAtLeast(0)
        // A title that already wrapped reports the full width, so it lands here too.
        stacked = !unbounded && oneLine > avail
        val contentHeight = if (stacked) {
            pieces.sumOf { it.measuredHeight } + lineGapPx * (pieces.size - 1)
        } else {
            pieces.fold(0) { tallest, piece -> max(tallest, piece.measuredHeight) }
        }
        setMeasuredDimension(
            if (unbounded) oneLine + paddingLeft + paddingRight else MeasureSpec.getSize(widthMeasureSpec),
            resolveSize(contentHeight + paddingTop + paddingBottom, heightMeasureSpec),
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val inner = height - paddingTop - paddingBottom
        var y = paddingTop
        shown().forEach { piece ->
            // The minutes sit at the end of the line; on a second line, at the start.
            val atEnd = !stacked && indexOfChild(piece) > 0
            val x = if (atEnd == rtl) paddingLeft else width - paddingRight - piece.measuredWidth
            val top = if (stacked) y else paddingTop + (inner - piece.measuredHeight) / 2
            piece.layout(x, top, x + piece.measuredWidth, top + piece.measuredHeight)
            if (stacked) y += piece.measuredHeight + lineGapPx
        }
    }
}

/**
 * Precision watch-dial bezel behind the app icon on the Sanctuary block screen (Option A).
 *
 * Pure geometry drawn with pre-allocated [Paint]s and pre-computed unit vectors so the cover
 * remains instantaneous with zero per-frame allocations. When Tide is active, [BreathingRingsView]
 * expands smoothly inside this outer dial.
 */
class ChronometerDialView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var ringColor: Int = Color.WHITE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var accentColor: Int = 0xFF60A5FA.toInt()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val density = resources.displayMetrics.density
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outerR = min(width, height) / 2f - 2f * density
        if (outerR <= 0f) return
        val innerR = outerR * 0.72f

        // Subtle recessed dial face tint inside the outer bezel.
        facePaint.color = withAlpha(ringColor, 0.04f)
        canvas.drawCircle(cx, cy, outerR, facePaint)

        // Outer precision bezel + inner track ring.
        ringPaint.strokeWidth = 1f * density
        ringPaint.color = withAlpha(ringColor, 0.24f)
        canvas.drawCircle(cx, cy, outerR, ringPaint)

        ringPaint.color = withAlpha(ringColor, 0.16f)
        canvas.drawCircle(cx, cy, innerR, ringPaint)

        // 48 fine radial ticks around the bezel (4 cardinal accent, 8 major, 36 minor).
        val outerTickEnd = outerR - 3f * density
        for (i in 0 until TICK_COUNT) {
            val ux = COS[i]
            val uy = SIN[i]
            val isCardinal = i % 12 == 0
            val isMajor = i % 4 == 0
            val len = when {
                isCardinal -> 10f * density
                isMajor -> 7f * density
                else -> 4f * density
            }
            tickPaint.strokeWidth = when {
                isCardinal -> 1.6f * density
                isMajor -> 1.1f * density
                else -> 0.85f * density
            }
            tickPaint.color = when {
                isCardinal -> withAlpha(accentColor, 0.88f)
                isMajor -> withAlpha(ringColor, 0.45f)
                else -> withAlpha(ringColor, 0.18f)
            }
            val startR = outerTickEnd - len
            canvas.drawLine(
                cx + ux * startR,
                cy + uy * startR,
                cx + ux * outerTickEnd,
                cy + uy * outerTickEnd,
                tickPaint,
            )
        }
    }

    private companion object {
        const val TICK_COUNT = 48
        val COS = FloatArray(TICK_COUNT) { i ->
            cos(Math.toRadians(i * (360.0 / TICK_COUNT) - 90.0)).toFloat()
        }
        val SIN = FloatArray(TICK_COUNT) { i ->
            sin(Math.toRadians(i * (360.0 / TICK_COUNT) - 90.0)).toFloat()
        }

        fun withAlpha(color: Int, alpha: Float): Int =
            Color.argb((alpha.coerceIn(0f, 1f) * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    }
}

/**
 * Quiet editorial diamond divider (`—— ◆ ——`) separating the app header and the quote on centered
 * block screens.
 */
class BlockOrnamentView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var lineColor: Int = Color.WHITE
        set(value) {
            if (field != value) {
                field = value
                shaderW = 0
                invalidate()
            }
        }

    var accentColor: Int = 0xFF60A5FA.toInt()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val diamondPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val diamondPath = Path()
    private var shaderW = 0

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val cx = w / 2f
        val cy = h / 2f
        val gap = 10f * density
        val r = 3.2f * density

        if (shaderW != w) {
            val edge = Color.argb(0, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
            val mid = Color.argb(72, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
            linePaint.shader = LinearGradient(
                0f, cy, w.toFloat(), cy,
                intArrayOf(edge, mid, mid, edge),
                floatArrayOf(0f, 0.36f, 0.64f, 1f),
                Shader.TileMode.CLAMP,
            )
            shaderW = w
        }
        linePaint.strokeWidth = 1f * density
        if (cx - gap > 0f) {
            canvas.drawLine(0f, cy, cx - gap, cy, linePaint)
            canvas.drawLine(cx + gap, cy, w.toFloat(), cy, linePaint)
        }

        diamondPath.reset()
        diamondPath.moveTo(cx, cy - r)
        diamondPath.lineTo(cx + r, cy)
        diamondPath.lineTo(cx, cy + r)
        diamondPath.lineTo(cx - r, cy)
        diamondPath.close()
        diamondPaint.color = accentColor
        canvas.drawPath(diamondPath, diamondPaint)
    }
}

/**
 * Architectural backdrop accent layer behind block-screen layouts:
 *  - [STYLE_HORIZON] (Monolith): sweeping dawn horizon dome across the upper third with a fine
 *    1 dp specular edge.
 *  - [STYLE_CORNER_ARCS] (Editorial & Scoreboard): concentric silk arcs anchored at the top-end
 *    corner (mirrors automatically in RTL / Arabic).
 *
 * Shaders and paths are cached by viewport size and colour so drawing costs almost nothing.
 */
class BlockBackdropAccentView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var accentStyle: Int = STYLE_HORIZON
        set(value) {
            if (field != value) {
                field = value
                cachedW = 0
                invalidate()
            }
        }

    var glowColor: Int = 0xFF3B82F6.toInt()
        set(value) {
            if (field != value) {
                field = value
                cachedW = 0
                invalidate()
            }
        }

    var strokeColor: Int = Color.WHITE
        set(value) {
            if (field != value) {
                field = value
                cachedW = 0
                invalidate()
            }
        }

    var glowAlpha: Float = 0.20f
        set(value) {
            if (field != value) {
                field = value
                cachedW = 0
                invalidate()
            }
        }

    var strokeAlpha: Float = 0.16f
        set(value) {
            if (field != value) {
                field = value
                cachedW = 0
                invalidate()
            }
        }

    private val density = resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val horizonFillPath = Path()
    private val horizonEdgePath = Path()
    private var cachedW = 0
    private var cachedH = 0
    private var cachedRtl = false

    init {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.BlockBackdropAccentView)
            accentStyle = a.getInt(R.styleable.BlockBackdropAccentView_accentStyle, STYLE_HORIZON)
            a.recycle()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        if (cachedW != w || cachedH != h || cachedRtl != rtl) {
            rebuildGeometry(w, h, rtl)
            cachedW = w
            cachedH = h
            cachedRtl = rtl
        }
        if (accentStyle == STYLE_HORIZON) {
            canvas.drawPath(horizonFillPath, fillPaint)
            strokePaint.strokeWidth = 1f * density
            strokePaint.color = withAlpha(strokeColor, strokeAlpha)
            canvas.drawPath(horizonEdgePath, strokePaint)
        } else {
            val cx = if (rtl) 0f else w.toFloat()
            val cy = 0f
            val baseR = min(w, h).toFloat()
            canvas.drawCircle(cx, cy, baseR * 0.72f, fillPaint)
            strokePaint.strokeWidth = 1f * density
            strokePaint.color = withAlpha(strokeColor, strokeAlpha)
            canvas.drawCircle(cx, cy, baseR * 0.32f, strokePaint)
            strokePaint.color = withAlpha(strokeColor, strokeAlpha * 0.72f)
            canvas.drawCircle(cx, cy, baseR * 0.48f, strokePaint)
            strokePaint.color = withAlpha(strokeColor, strokeAlpha * 0.46f)
            canvas.drawCircle(cx, cy, baseR * 0.64f, strokePaint)
        }
    }

    private fun rebuildGeometry(w: Int, h: Int, rtl: Boolean) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        if (accentStyle == STYLE_HORIZON) {
            val sideY = hf * 0.25f
            val ctrlY = hf * 0.39f
            horizonFillPath.reset()
            horizonFillPath.moveTo(0f, 0f)
            horizonFillPath.lineTo(wf, 0f)
            horizonFillPath.lineTo(wf, sideY)
            horizonFillPath.quadTo(wf * 0.5f, ctrlY, 0f, sideY)
            horizonFillPath.close()

            horizonEdgePath.reset()
            horizonEdgePath.moveTo(0f, sideY)
            horizonEdgePath.quadTo(wf * 0.5f, ctrlY, wf, sideY)

            fillPaint.shader = RadialGradient(
                wf * 0.5f,
                hf * 0.08f,
                (wf * 0.75f).coerceAtLeast(1f),
                withAlpha(glowColor, glowAlpha),
                withAlpha(glowColor, glowAlpha * 0.12f),
                Shader.TileMode.CLAMP,
            )
        } else {
            val cx = if (rtl) 0f else wf
            val baseR = min(w, h).toFloat()
            fillPaint.shader = RadialGradient(
                cx,
                0f,
                (baseR * 0.72f).coerceAtLeast(1f),
                withAlpha(glowColor, glowAlpha * 0.75f),
                Color.argb(0, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor)),
                Shader.TileMode.CLAMP,
            )
        }
    }

    companion object {
        const val STYLE_HORIZON = 0
        const val STYLE_CORNER_ARCS = 1

        private fun withAlpha(color: Int, alpha: Float): Int =
            Color.argb((alpha.coerceIn(0f, 1f) * 255).toInt(), Color.red(color), Color.green(color), Color.blue(color))
    }
}
