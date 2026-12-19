package com.appblocker.service

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.appblocker.R
import com.appblocker.data.BlockArrangement
import com.appblocker.data.BlockThemes
import com.appblocker.ui.BlockBackdropAccentView
import com.appblocker.ui.BlockOrnamentView
import com.appblocker.ui.BreathingRingsView
import com.appblocker.ui.ChronometerDialView

/**
 * Paints a chosen look and arrangement onto an inflated block-screen layout.
 *
 * Shared between [BlockOverlay] and the settings preview so the preview is always the real screen.
 */
internal object BlockScreenRenderer {

    fun applyTheme(context: Context, v: View): BlockThemes.BlockTheme =
        applyTheme(context, v, BlockThemes.current(context))

    fun applyTheme(context: Context, v: View, t: BlockThemes.BlockTheme): BlockThemes.BlockTheme {
        val density = context.resources.displayMetrics.density
        val isMonolith = v.findViewById<View>(R.id.overlay_card) != null
        val isSanctuaryHeader = v.findViewById<View>(R.id.overlay_header_group) != null
        val isEditorialRibbon = v.findViewById<View>(R.id.overlay_quote_ribbon) != null

        v.setBackgroundResource(t.backgroundRes)

        // Kicker text & shield
        v.findViewById<TextView>(R.id.overlay_title)?.setTextColor(
            if (isMonolith || isSanctuaryHeader || isEditorialRibbon) t.primaryText else t.secondaryText,
        )
        v.findViewById<ImageView>(R.id.overlay_kicker_shield)?.imageTintList =
            ColorStateList.valueOf(t.accent)

        // Reclaimed minutes number & label
        v.findViewById<TextView>(R.id.overlay_stat_number)?.apply {
            if (isMonolith || isSanctuaryHeader) {
                paint.shader = null
                setTextColor(t.accent)
            } else {
                setTextColor(t.primaryText)
                // Subtle metallic silver-to-sapphire sheen on Midnight's display numeral.
                paint.shader = if (t.accentGradientEnd != null) {
                    LinearGradient(
                        0f, 0f, 0f, textSize.coerceAtLeast(1f),
                        0xFFFFFFFF.toInt(), 0xFF93C5FD.toInt(), Shader.TileMode.CLAMP,
                    )
                } else null
            }
        }
        v.findViewById<TextView>(R.id.overlay_stat_label)?.setTextColor(
            if (isMonolith || isEditorialRibbon) t.secondaryText else t.accent,
        )
        v.findViewById<TextView>(R.id.overlay_stat_unit)?.setTextColor(t.accent)

        // Quote, author, subtitle & optional monolith tagline
        v.findViewById<TextView>(R.id.overlay_quote)?.setTextColor(t.primaryText)
        v.findViewById<TextView>(R.id.overlay_quote_author)?.setTextColor(t.accent)
        v.findViewById<TextView>(R.id.overlay_subtitle)?.setTextColor(t.primaryText)
        v.findViewById<TextView>(R.id.overlay_monolith_sub)?.setTextColor(t.secondaryText)

        // Architectural chrome: watch dial, diamond ornament, horizon/corner arcs, quote ribbon,
        // serif quote watermark, hairlines, and floating monolith card.
        v.findViewById<ChronometerDialView>(R.id.overlay_dial)?.apply {
            ringColor = t.primaryText
            accentColor = t.accent
        }
        v.findViewById<BlockOrnamentView>(R.id.overlay_ornament)?.apply {
            lineColor = t.primaryText
            accentColor = t.accent
        }
        v.findViewById<BlockBackdropAccentView>(R.id.overlay_backdrop_accent)?.apply {
            glowColor = t.backdropGlow
            strokeColor = t.backdropStroke
            glowAlpha = when {
                t.id == "ink" -> 0.08f
                t.isLight -> 0.16f
                else -> 0.22f
            }
            strokeAlpha = when {
                t.id == "ink" -> 0.12f
                t.isLight -> 0.14f
                else -> 0.16f
            }
        }
        v.findViewById<View>(R.id.overlay_quote_ribbon)?.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(t.accent, t.accentGradientEnd ?: t.accent),
        ).apply {
            cornerRadius = 2f * density
        }
        v.findViewById<TextView>(R.id.overlay_quote_mark)?.setTextColor(
            Color.argb(
                if (t.isLight) 20 else 24,
                Color.red(t.accent),
                Color.green(t.accent),
                Color.blue(t.accent),
            ),
        )
        v.findViewById<View>(R.id.overlay_divider_top)?.setBackgroundColor(t.hairline)
        v.findViewById<View>(R.id.overlay_divider_bot)?.setBackgroundColor(t.hairline)
        v.findViewById<View>(R.id.overlay_card)?.apply {
            background = buildMonolithCardDrawable(t, density)
            elevation = if (t.isLight) 6f * density else 0f
        }

        // Primary "Got it" button: tactile 14 dp executive button with crisp specular rim.
        v.findViewById<Button>(R.id.overlay_close)?.apply {
            setTextColor(if (isMonolith) t.contrastButtonText else t.buttonText)
            background = buildPrimaryButtonDrawable(t, isMonolith, density)
        }

        // Secondary "Talk to coach" button: recessed matte surface with subtle hairline border.
        v.findViewById<TextView>(R.id.overlay_coach)?.apply {
            setTextColor(t.coachText)
            background = buildCoachButtonDrawable(t, density)
        }

        applyBreath(context, v, t, density)

        // Theme-aware circular hairline ring around the app icon + Tide desaturation.
        v.findViewById<ImageView>(R.id.overlay_icon)?.apply {
            foreground = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke((1.5f * density).toInt().coerceAtLeast(1), t.iconRing)
            }
            colorFilter = if (t.iconSaturation >= 1f) null
            else ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(t.iconSaturation) })
        }
        return t
    }

    private fun buildPrimaryButtonDrawable(
        t: BlockThemes.BlockTheme,
        isMonolith: Boolean,
        density: Float,
    ): Drawable {
        val radius = 14f * density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)
        val fill = if (!isMonolith && t.gradientButton) {
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF3B82F6.toInt(), 0xFF2563EB.toInt(), 0xFF1D4ED8.toInt()),
            )
        } else {
            GradientDrawable().apply {
                setColor(if (isMonolith) t.contrastButton else t.button)
            }
        }.apply { cornerRadius = radius }

        val rimColor = when {
            isMonolith && !t.isLight -> 0x33FFFFFF
            t.isLight && !isMonolith -> 0x33FFFFFF
            t.id == "tide" -> 0x44FFFFFF
            else -> 0x2EFFFFFF
        }
        val rim = GradientDrawable().apply {
            cornerRadius = radius
            setStroke(strokePx, rimColor)
        }
        val layer = LayerDrawable(arrayOf(fill, rim))
        val rippleColor = if (isMonolith && !t.isLight || t.id == "tide" || t.id == "ink" || t.id == "aurora") {
            0x260F172A
        } else {
            0x33FFFFFF
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), layer, fill)
    }

    private fun buildCoachButtonDrawable(t: BlockThemes.BlockTheme, density: Float): Drawable {
        val radius = 14f * density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)
        val shape = GradientDrawable().apply {
            cornerRadius = radius
            setColor(t.coachFill)
            setStroke(strokePx, t.coachBorder)
        }
        val rippleColor = if (t.isLight) 0x160F172A else 0x22FFFFFF
        return RippleDrawable(ColorStateList.valueOf(rippleColor), shape, shape)
    }

    private fun buildMonolithCardDrawable(t: BlockThemes.BlockTheme, density: Float): Drawable {
        val radius = 20f * density
        val strokePx = (1f * density).toInt().coerceAtLeast(1)
        val base = GradientDrawable().apply {
            cornerRadius = radius
            setColor(t.cardFill)
            setStroke(strokePx, t.cardBorder)
        }
        if (t.isLight) return base
        // Subtle 1 dp specular top highlight rim on dark themes.
        val topRim = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x1EFFFFFF, 0x00FFFFFF),
        ).apply {
            cornerRadius = radius
        }
        return LayerDrawable(arrayOf(base, topRim)).apply {
            setLayerInset(1, strokePx, strokePx, strokePx, (140f * density).toInt())
        }
    }

    /**
     * Clips the app icon to a circle — the icon-art PNGs are full-bleed squares, and this matches
     * how the icon picker (and most launchers) present icons. Once per inflation.
     */
    fun prepareIcon(context: Context, v: View) {
        v.findViewById<ImageView>(R.id.overlay_icon)?.apply {
            clipToOutline = true
            foreground = ContextCompat.getDrawable(context, R.drawable.overlay_icon_ring)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
    }

    /**
     * The breathing rings and the line that follows the breath (invariant 118). Shown only by a
     * theme with a [BlockThemes.BlockTheme.breathColor], and only in layouts that carry them;
     * hidden otherwise, which also stops their animation.
     */
    private fun applyBreath(context: Context, v: View, t: BlockThemes.BlockTheme, density: Float) {
        val rings = v.findViewById<BreathingRingsView>(R.id.overlay_breath) ?: return
        val cue = v.findViewById<TextView>(R.id.overlay_breath_cue)
        val monolithRow = v.findViewById<LinearLayout>(R.id.overlay_monolith_app_row)
        val monolithText = v.findViewById<LinearLayout>(R.id.overlay_monolith_app_text)
        val monolithSub = v.findViewById<View>(R.id.overlay_monolith_sub)
        val subtitle = v.findViewById<TextView>(R.id.overlay_subtitle)
        val color = t.breathColor
        if (color == null) {
            rings.visibility = View.GONE
            cue?.visibility = View.GONE
            if (monolithRow != null && monolithText != null) {
                monolithRow.orientation = LinearLayout.HORIZONTAL
                monolithRow.gravity = Gravity.CENTER_VERTICAL
                monolithText.gravity = Gravity.START
                (monolithText.layoutParams as? LinearLayout.LayoutParams)?.apply {
                    width = 0
                    weight = 1f
                    marginStart = (14f * density).toInt()
                    topMargin = 0
                    monolithText.layoutParams = this
                }
                subtitle?.gravity = Gravity.START
                monolithSub?.visibility = View.VISIBLE
            }
            return
        }
        rings.color = color
        rings.cue = cue
        rings.inhaleText = context.getString(R.string.block_breathe_in)
        rings.exhaleText = context.getString(R.string.block_breathe_out)
        rings.stillText = context.getString(R.string.block_breathe_still)
        if (monolithRow != null && monolithText != null) {
            monolithRow.orientation = LinearLayout.VERTICAL
            monolithRow.gravity = Gravity.CENTER_HORIZONTAL
            monolithText.gravity = Gravity.CENTER_HORIZONTAL
            (monolithText.layoutParams as? LinearLayout.LayoutParams)?.apply {
                width = LinearLayout.LayoutParams.MATCH_PARENT
                weight = 0f
                marginStart = 0
                topMargin = (6f * density).toInt()
                monolithText.layoutParams = this
            }
            subtitle?.gravity = Gravity.CENTER_HORIZONTAL
            monolithSub?.visibility = View.GONE
        }
        cue?.apply {
            setTextColor(t.secondaryText)
            if (text.isNullOrBlank()) text = context.getString(R.string.block_breathe_in)
            visibility = View.VISIBLE
        }
        rings.visibility = View.VISIBLE
    }

    fun applyArrangement(context: Context, v: View): BlockArrangement.Arrangement =
        applyArrangement(v, BlockArrangement.load(context))

    fun applyArrangement(v: View, arrangement: BlockArrangement.Arrangement): BlockArrangement.Arrangement {
        alignQuote(v, arrangement.quoteAlign)
        val present = arrangement.order.mapNotNull { element ->
            v.findViewById<View>(element.id)?.let { element to it }
        }
        if (present.isEmpty()) return arrangement

        present.forEach { (element, child) ->
            child.visibility = if (arrangement.isVisible(element)) View.VISIBLE else View.GONE
            scaleText(child, arrangement.factorFor(element))
        }

        // Reorder within each parent LinearLayout independently (single stack on most layouts;
        // horizon header + floating card stack on Monolith). When the arrangement is still on the
        // default order, preserve/restore each layout's own handcrafted XML order (so Sanctuary
        // keeps the dial above the quote and Monolith keeps app → quote → reclaimed time).
        val byParent = linkedMapOf<LinearLayout, MutableList<Pair<BlockArrangement.Element, View>>>()
        for (pair in present) {
            val parent = pair.second.parent as? LinearLayout ?: continue
            byParent.getOrPut(parent) { mutableListOf() }.add(pair)
        }
        val useLayoutOwnOrder = arrangement.usesLayoutOrder
        for ((stack, group) in byParent) {
            // Only vertical content stacks reorder and re-align. Sanctuary's top bar keeps its own
            // two slots (HeaderBarLayout is not a LinearLayout, so it never gets here).
            if (stack.orientation != LinearLayout.VERTICAL) continue
            // Capture each child's original XML position on the first pass so resetting back to
            // DEFAULT restores the handcrafted order even on a reused overlay view.
            group.forEach { (_, child) ->
                if (child.getTag(R.id.base_element_order) == null) {
                    child.setTag(R.id.base_element_order, stack.indexOfChild(child))
                }
            }
            val ordered = if (useLayoutOwnOrder) {
                group.sortedBy { (_, child) -> child.getTag(R.id.base_element_order) as Int }
            } else {
                group
            }
            val slots = ordered.map { (_, child) -> stack.indexOfChild(child) }.sorted()
            ordered.forEachIndexed { i, (_, child) ->
                val target = slots[i]
                if (stack.indexOfChild(child) != target) {
                    stack.removeView(child)
                    stack.addView(child, target)
                }
            }
            val side = when (arrangement.align) {
                BlockArrangement.Align.LEFT -> Gravity.START
                BlockArrangement.Align.CENTRE -> Gravity.CENTER_HORIZONTAL
                BlockArrangement.Align.DEFAULT -> null
            }
            alignStack(stack, side)
            // The number and its caption are two lines of different width in one block: moving the
            // block alone left "126" hanging at the left edge of a centred caption.
            group.forEach { (element, child) ->
                if (element == BlockArrangement.Element.NUMBER && child is LinearLayout &&
                    child.orientation == LinearLayout.VERTICAL
                ) alignStack(child, side)
            }
        }

        tidyDividers(v, byParent)

        // On Sanctuary, hide the header group (including its hairline) when both kicker and
        // reclaimed minutes are hidden, and keep the horizontal header row in its natural order.
        v.findViewById<ViewGroup>(R.id.overlay_header_group)?.let { header ->
            val kickerVis = v.findViewById<View>(R.id.el_kicker)?.visibility == View.VISIBLE
            val numVis = v.findViewById<View>(R.id.el_number)?.visibility == View.VISIBLE
            header.visibility = if (kickerVis || numVis) View.VISIBLE else View.GONE
        }

        // On Monolith, hide the floating card container itself if every piece inside it is hidden.
        v.findViewById<ViewGroup>(R.id.overlay_card)?.let { card ->
            val anyVisibleInside = (0 until card.childCount).any { card.getChildAt(it).visibility == View.VISIBLE }
            card.visibility = if (anyVisibleInside) View.VISIBLE else View.GONE
        }
        return arrangement
    }

    /**
     * Hairlines separate two pieces, so they follow the order and the switches: never a line above
     * the first piece or below the last one, never two on top of each other. Each layout draws its
     * lines inside a piece (`overlay_divider_top` under the app, `overlay_divider_bot` over the app
     * or the number), which is right only in the layout's own order with everything shown.
     */
    private fun tidyDividers(v: View, stacks: Map<LinearLayout, List<Pair<BlockArrangement.Element, View>>>) {
        val density = v.resources.displayMetrics.density
        for ((stack, group) in stacks) {
            val shown = group.map { it.second }.filter { it.visibility == View.VISIBLE }
                .sortedBy { stack.indexOfChild(it) }
            var lineJustDrawn = false
            shown.forEachIndexed { i, piece ->
                val last = i == shown.lastIndex
                piece.findViewById<View>(R.id.overlay_divider_bot)?.visibility = when {
                    i == 0 -> View.GONE
                    lineJustDrawn -> View.INVISIBLE // the gap stays, the second line does not
                    else -> View.VISIBLE
                }
                val below = piece.findViewById<View>(R.id.overlay_divider_top)
                below?.visibility = if (last) View.GONE else View.VISIBLE
                lineJustDrawn = below != null && !last
                // Monolith's minutes row is the card's foot: above another piece it needs its own air.
                if (stack.id == R.id.overlay_card && piece.id == R.id.el_number) {
                    piece.setPadding(0, 0, 0, if (last) 0 else (14 * density).toInt())
                }
            }
        }
    }

    /**
     * [side], or the stack's own XML gravity when null. The view is reused across blocks, so
     * "Default" has to put the layout's side back: leaving it untouched kept the last choice until
     * the service restarted.
     */
    private fun alignStack(stack: LinearLayout, side: Int?) {
        val own = stack.getTag(R.id.base_gravity) as? Int
            ?: stack.gravity.also { stack.setTag(R.id.base_gravity, it) }
        stack.gravity = side ?: own
    }

    private fun alignQuote(v: View, align: BlockArrangement.QuoteAlign) {
        val side = when (align) {
            BlockArrangement.QuoteAlign.LEFT -> Gravity.START
            BlockArrangement.QuoteAlign.CENTRE -> Gravity.CENTER_HORIZONTAL
            BlockArrangement.QuoteAlign.RIGHT -> Gravity.END
            BlockArrangement.QuoteAlign.DEFAULT -> null // the layout's own side, put back below
        }
        v.findViewById<TextView>(R.id.overlay_quote)?.let { quote ->
            val own = quote.getTag(R.id.base_gravity) as? Int
                ?: quote.gravity.also { quote.setTag(R.id.base_gravity, it) }
            quote.gravity = side ?: own
        }
        v.findViewById<TextView>(R.id.overlay_quote_author)?.let { author ->
            (author.layoutParams as? LinearLayout.LayoutParams)?.let {
                val own = author.getTag(R.id.base_gravity) as? Int
                    ?: it.gravity.also { g -> author.setTag(R.id.base_gravity, g) }
                it.gravity = side ?: own
                author.layoutParams = it
            }
        }
    }

    /**
     * Today's minutes as text, at the size this layout and his Size choice give it. Set on every
     * show: [shrinkNumberOnce] may have made it smaller for a longer number last time.
     */
    fun setNumber(v: View, minutes: Int, arrangement: BlockArrangement.Arrangement) {
        val number = v.findViewById<TextView>(R.id.overlay_stat_number) ?: return
        number.text = minutes.toString()
        scaleText(number, arrangement.factorFor(BlockArrangement.Element.NUMBER))
    }

    /**
     * One step of keeping the big number in one piece: "126" at Huge is wider than the phone and
     * was broken into "12 / 6". Answers true when it changed the size — measure again.
     */
    fun shrinkNumberOnce(root: View): Boolean {
        val number = root.findViewById<TextView>(R.id.overlay_stat_number) ?: return false
        if ((number.layout?.lineCount ?: 1) <= 1) return false
        val room = root.findViewById<View>(R.id.overlay_scroll)?.width ?: return false
        val needed = number.paint.measureText(number.text.toString())
        if (room <= 0 || needed <= 0f) return false
        number.setTextSize(TypedValue.COMPLEX_UNIT_PX, number.textSize * (room / needed * 0.97f).coerceAtMost(0.92f))
        return true
    }

    /** The quote never shrinks below this, however crowded the screen. */
    const val QUOTE_MIN_SP = 16f

    fun shrinkQuoteOnce(root: View): Boolean {
        val scroll = root.findViewById<ViewGroup>(R.id.overlay_scroll) ?: return false
        val quote = root.findViewById<TextView>(R.id.overlay_quote) ?: return false
        val quoteGroup = root.findViewById<View>(R.id.el_quote)
        if (quote.visibility != View.VISIBLE || quoteGroup?.visibility != View.VISIBLE) return false
        val content = scroll.getChildAt(0) ?: return false
        if (scroll.height <= 0 || content.height <= scroll.height) return false
        val sp = quote.textSize / root.resources.displayMetrics.scaledDensity
        if (sp <= QUOTE_MIN_SP) return false
        quote.setTextSize(TypedValue.COMPLEX_UNIT_SP, (sp * 0.92f).coerceAtLeast(QUOTE_MIN_SP))
        return true
    }

    private fun scaleText(root: View, factor: Float) {
        when (root) {
            is TextView -> {
                if (root.id == R.id.overlay_quote || root.id == R.id.overlay_quote_mark) return
                val density = root.resources.displayMetrics.scaledDensity
                val base = root.getTag(R.id.base_text_size_sp) as? Float
                    ?: (root.textSize / density).also { root.setTag(R.id.base_text_size_sp, it) }
                root.setTextSize(TypedValue.COMPLEX_UNIT_SP, base * factor)
            }
            is ImageView -> {
                val lp = root.layoutParams ?: return
                val base = root.getTag(R.id.base_icon_size_px) as? IntArray
                    ?: intArrayOf(lp.width, lp.height)
                        .also { root.setTag(R.id.base_icon_size_px, it) }
                if (base[0] > 0 && base[1] > 0) {
                    lp.width = (base[0] * factor).toInt()
                    lp.height = (base[1] * factor).toInt()
                    root.layoutParams = lp
                }
            }
            is ViewGroup -> for (i in 0 until root.childCount) scaleText(root.getChildAt(i), factor)
        }
    }
}
