package com.appblocker.service

import android.content.Context
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.view.Gravity
import android.util.TypedValue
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
import com.appblocker.ui.BreathingRingsView

/**
 * Paints a chosen look and arrangement onto an inflated block-screen layout.
 *
 * Lifted out of [BlockOverlay] so the settings preview can render with **exactly** this code
 * rather than a Compose imitation of it. An imitation would be a second source of truth for what
 * the block screen looks like, and would eventually disagree with the screen it claims to preview
 * — the same drift that has caused most of this app's bugs. The preview inflates the real layout
 * and calls the real renderer; if they ever differ, it is because the screen changed.
 */
internal object BlockScreenRenderer {

    /**
     * Paints the chosen look (Profile ▸ Block screen) onto the single shared layout, and returns
     * it so the caller can use its accent for the quote line.
     *
     * There is one `overlay_block.xml`, not one per theme, on purpose: four copies of the layout
     * would be four things to keep in step every time the screen changes, which is the drift shape
     * behind most of this app's past bugs. Only the backdrop is a per-theme drawable, because those
     * differ in structure rather than just colour; the badge and button are tinted.
     */
    fun applyTheme(context: Context, v: View): BlockThemes.BlockTheme =
        applyTheme(context, v, BlockThemes.current(context))

    /** As above, for a caller that has already read the theme — see [BlockOverlay.show], which
     *  reads it to decide whether any of this needs doing at all. */
    fun applyTheme(context: Context, v: View, t: BlockThemes.BlockTheme): BlockThemes.BlockTheme {
        v.setBackgroundResource(t.backgroundRes)
        v.findViewById<TextView>(R.id.overlay_title)?.setTextColor(t.secondaryText)
        v.findViewById<TextView>(R.id.overlay_stat_number)?.setTextColor(t.primaryText)
        v.findViewById<TextView>(R.id.overlay_stat_label)?.setTextColor(t.accent)
        v.findViewById<TextView>(R.id.overlay_quote)?.setTextColor(t.primaryText)
        v.findViewById<TextView>(R.id.overlay_quote_author)?.setTextColor(t.accent)
        v.findViewById<TextView>(R.id.overlay_subtitle)?.setTextColor(t.primaryText)
        v.findViewById<TextView>(R.id.overlay_coach)?.setTextColor(t.primaryText)
        // mutate() so tinting one theme's drawable can't bleed into the shared constant state
        // (Android caches drawables by resource id across every view that inflates them).
        v.findViewById<View>(R.id.overlay_badge_bg)?.background =
            ContextCompat.getDrawable(context, R.drawable.overlay_badge)?.mutate()?.apply {
                setTint(t.badge)
            }
        v.findViewById<Button>(R.id.overlay_close)?.apply {
            setTextColor(t.buttonText)
            background = ContextCompat.getDrawable(context, R.drawable.overlay_btn)?.mutate()
                ?.apply { if (!t.gradientButton) setTint(t.button) }
        }
        applyBreath(context, v, t)
        // Some of the app's own colour taken away where the theme asks (Tide). Set on the view, not
        // the bitmap, so it holds for every icon this reused cover shows; CLEARED for the others,
        // or a theme picked after Tide would keep its grey icon.
        v.findViewById<ImageView>(R.id.overlay_icon)?.colorFilter =
            if (t.iconSaturation >= 1f) null
            else ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(t.iconSaturation) })
        return t
    }

    /**
     * Clips the app icon to a circle — the icon-art PNGs are full-bleed squares, and this matches
     * how the icon picker (and most launchers) present icons. Once per inflation.
     *
     * Here rather than in [BlockOverlay] since 29 Nov 2026 (invariant 118): only the real cover did
     * it, so the picker's preview, which calls itself "the real block screen", drew our mark as a
     * dark square — sitting on Tide's round breathing rings, the one place it could not be missed.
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
     * The breathing rings and the line under them (invariant 118). Shown only by a theme with a
     * [BlockThemes.BlockTheme.breathColor], and only in a layout that has them (Focus); hidden
     * otherwise, which also stops their animation (it runs only while visible).
     */
    private fun applyBreath(context: Context, v: View, t: BlockThemes.BlockTheme) {
        val rings = v.findViewById<BreathingRingsView>(R.id.overlay_breath) ?: return
        val cue = v.findViewById<TextView>(R.id.overlay_breath_cue)
        val color = t.breathColor
        if (color == null) {
            rings.visibility = View.GONE
            cue?.visibility = View.GONE
            return
        }
        rings.color = color
        rings.cue = cue
        rings.inhaleText = context.getString(R.string.block_breathe_in)
        rings.exhaleText = context.getString(R.string.block_breathe_out)
        rings.stillText = context.getString(R.string.block_breathe_still)
        cue?.apply {
            setTextColor(t.secondaryText)
            // Something true before the first breath begins, rather than a blank line.
            if (text.isNullOrBlank()) text = context.getString(R.string.block_breathe_in)
            visibility = View.VISIBLE
        }
        rings.visibility = View.VISIBLE
    }

    /**
     * Applies the owner's element order / visibility / alignment (Profile ▸ Block screen) to
     * whichever layout is up.
     *
     * Runs on every show() for the same reason the theme does: the view is cached and reused
     * across blocks, so a change made in between would otherwise not appear until the service
     * restarted. That has now been the trap three times in this class.
     *
     * Deliberately touches only visibility, child order and gravity — never a size, colour or
     * margin. The four layouts are hand-tuned and must keep looking exactly as they shipped; this
     * rearranges them, it does not restyle them.
     */
    fun applyArrangement(context: Context, v: View): BlockArrangement.Arrangement =
        applyArrangement(v, BlockArrangement.load(context))

    /** As above, for a caller that has already loaded the arrangement. */
    fun applyArrangement(v: View, arrangement: BlockArrangement.Arrangement): BlockArrangement.Arrangement {
        // Before the early returns below, so the quote's side is applied on every layout — the
        // ones without a quote simply find no view to align.
        alignQuote(v, arrangement.quoteAlign)
        // The elements this layout actually has, in the owner's order. A layout without a quote
        // simply contributes nothing here.
        val present = arrangement.order.mapNotNull { element ->
            v.findViewById<View>(element.id)?.let { element to it }
        }
        if (present.isEmpty()) return arrangement

        present.forEach { (element, child) ->
            child.visibility = if (arrangement.isVisible(element)) View.VISIBLE else View.GONE
            scaleText(child, arrangement.factorFor(element))
        }

        val stack = present.first().second.parent as? LinearLayout ?: return arrangement
        // Reorder in place. Each element is moved to sit at the index of the earliest slot any
        // element currently occupies, in turn — so the elements shuffle among the positions they
        // already hold and the layout's other children (spacers, the Got it button) never move.
        val slots = present.map { (_, child) -> stack.indexOfChild(child) }.sorted()
        present.forEachIndexed { i, (_, child) ->
            val target = slots[i]
            if (stack.indexOfChild(child) != target) {
                stack.removeView(child)
                stack.addView(child, target)
            }
        }

        when (arrangement.align) {
            BlockArrangement.Align.LEFT -> stack.gravity = Gravity.START
            BlockArrangement.Align.CENTRE -> stack.gravity = Gravity.CENTER_HORIZONTAL
            // Untouched: keep whatever the layout itself declares.
            BlockArrangement.Align.DEFAULT -> Unit
        }
        return arrangement
    }

    /**
     * Puts the quote's text on the chosen side.
     *
     * The stack gravity above cannot do this: the quote TextView is `match_parent` wide, so moving
     * its *parent's* gravity leaves it exactly where it was — only its own gravity moves the text
     * inside it. The author line is the opposite case (`wrap_content`), so it moves via its layout
     * gravity instead; setting text gravity there would do nothing, as the view is already as wide
     * as its text. Both are set on every show for the same reason as everything else here — the
     * view is reused across blocks, so an unset side would keep the previous choice.
     */
    private fun alignQuote(v: View, align: BlockArrangement.QuoteAlign) {
        val gravity = when (align) {
            BlockArrangement.QuoteAlign.LEFT -> Gravity.START
            BlockArrangement.QuoteAlign.CENTRE -> Gravity.CENTER_HORIZONTAL
            BlockArrangement.QuoteAlign.RIGHT -> Gravity.END
            // Untouched: keep whatever the layout itself declares, exactly as Align.DEFAULT does
            // above. This is what lets Focus centre its quote while Editorial keeps it left —
            // writing a gravity here on every show would make the XML's value unreachable.
            BlockArrangement.QuoteAlign.DEFAULT -> return
        }
        v.findViewById<TextView>(R.id.overlay_quote)?.gravity = gravity
        v.findViewById<TextView>(R.id.overlay_quote_author)?.let { author ->
            (author.layoutParams as? LinearLayout.LayoutParams)?.let {
                it.gravity = gravity
                author.layoutParams = it
            }
        }
    }

    /**
     * Scales every text inside [root] to [factor] of the size its layout declared.
     *
     * The base size is captured on the first pass and reused forever after, because the cover's
     * view is **reused across blocks**: scaling by reading the current size would multiply again
     * on every single block until the text filled the screen. Always base × factor, never
     * current × factor.
     *
     * The quote itself is skipped — its size already belongs to the quote-length logic in
     * [BlockOverlay] (a short line goes huge, a long one stays readable), so the factor is applied
     * there instead. Scaling it here as well would apply the factor twice.
     */
    /** The quote never shrinks below this, however crowded the screen. */
    const val QUOTE_MIN_SP = 15f

    /**
     * One step of fitting the quote to the screen: if the pieces are taller than the space above
     * "Got it", the quote goes down 8 % and this answers true — call again after the next layout.
     *
     * His report, 9 Nov 2026: "if the font size is large the quotes sometime look weird or do not
     * fit correctly". The quote's size is three numbers multiplied — its length tier, the layout's
     * scale and his own Smaller/Larger choice — and the phone's font size multiplies that again,
     * with nothing asking whether the result fits. The scroller kept "Got it" on screen, so what
     * overflowed was the quote itself, cut off at the fold. Now it gives way until it fits.
     */
    fun shrinkQuoteOnce(root: View): Boolean {
        val scroll = root.findViewById<ViewGroup>(R.id.overlay_scroll) ?: return false
        val quote = root.findViewById<TextView>(R.id.overlay_quote) ?: return false
        // A quote switched off in Pieces has nothing to give; its group is what is hidden.
        if (quote.visibility != View.VISIBLE || (quote.parent as? View)?.visibility != View.VISIBLE) return false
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
                if (root.id == R.id.overlay_quote) return
                val density = root.resources.displayMetrics.scaledDensity
                val base = root.getTag(R.id.base_text_size_sp) as? Float
                    ?: (root.textSize / density).also { root.setTag(R.id.base_text_size_sp, it) }
                root.setTextSize(TypedValue.COMPLEX_UNIT_SP, base * factor)
            }
            // Icons scale too. Without this the Size buttons looked broken on Focus, whose app
            // piece is a 96dp icon with a line of text under it: the text moved, the picture
            // beside it did not, and the piece as a whole barely changed. Same base-capture rule
            // as the text above, and for the same reason — the cover's view is reused across
            // blocks, so scaling from the CURRENT size would compound every time.
            is ImageView -> {
                val lp = root.layoutParams ?: return
                val base = root.getTag(R.id.base_icon_size_px) as? IntArray
                    ?: intArrayOf(lp.width, lp.height)
                        .also { root.setTag(R.id.base_icon_size_px, it) }
                // Only a fixed size scales. wrap_content / match_parent are the layout deciding
                // from its context, and overwriting them with a number would break that.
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
