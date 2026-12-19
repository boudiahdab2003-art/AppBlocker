package com.appblocker.data

import android.content.Context
import com.appblocker.R

/**
 * The *shape* of the block screen — what is on it and where. Chosen separately from
 * [BlockThemes], which decides the colours, so any layout works in any colour.
 *
 * All layouts share **the same view ids** so [com.appblocker.service.BlockOverlay] and
 * [com.appblocker.service.BlockScreenRenderer] fill and style any of them through one code path.
 */
object BlockLayouts {

    data class BlockLayout(
        val id: String,
        val label: String,
        val blurb: String,
        val layoutRes: Int,
        /** The pieces this layout's XML actually contains. */
        val elements: Set<BlockArrangement.Element>,
        /** App icon large and centred near the middle/top, rather than in a small row. */
        val appCentred: Boolean = false,
        /** Multiplier on the quote's length-based size ([Quotes.sizeSpFor]). */
        val quoteScale: Float = 1f,
        /** True when this layout pairs with the theme's high-contrast primary CTA (Monolith). */
        val contrastButton: Boolean = false,
        /** True for the floating frosted monolith card silhouette (used by the picker miniature). */
        val isMonolithCard: Boolean = false,
    )

    val OPTIONS = listOf(
        BlockLayout(
            id = "focus",
            label = "Sanctuary",
            blurb = "Precision watch-dial bezel around the app icon, with breathing rings on Tide and a quiet quote.",
            layoutRes = R.layout.overlay_block_focus,
            elements = setOf(
                BlockArrangement.Element.KICKER, BlockArrangement.Element.QUOTE,
                BlockArrangement.Element.APP,
            ),
            appCentred = true,
            quoteScale = 0.62f,
        ),
        BlockLayout(
            id = "monolith",
            label = "Monolith",
            blurb = "Dawn horizon arc and a floating frosted card holding the app, quote and reclaimed time.",
            layoutRes = R.layout.overlay_block_monolith,
            elements = setOf(
                BlockArrangement.Element.KICKER, BlockArrangement.Element.APP,
                BlockArrangement.Element.QUOTE, BlockArrangement.Element.NUMBER,
            ),
            quoteScale = 0.72f,
            contrastButton = true,
            isMonolithCard = true,
        ),
        BlockLayout(
            id = "editorial",
            label = "Editorial",
            blurb = "Silk corner arcs, metallic reclaimed minutes up top, a sapphire-ribbon quote and a quiet app footer.",
            layoutRes = R.layout.overlay_block,
            elements = setOf(
                BlockArrangement.Element.KICKER, BlockArrangement.Element.NUMBER,
                BlockArrangement.Element.QUOTE, BlockArrangement.Element.APP,
            ),
            quoteScale = 0.90f,
        ),
        BlockLayout(
            id = "scoreboard",
            label = "Scoreboard",
            blurb = "Today's reclaimed minutes, huge and centred. No quote.",
            layoutRes = R.layout.overlay_block_scoreboard,
            elements = setOf(
                BlockArrangement.Element.KICKER, BlockArrangement.Element.NUMBER,
                BlockArrangement.Element.APP,
            ),
        ),
        BlockLayout(
            id = "quote",
            label = "Quote",
            blurb = "The line fills the screen; the app shrinks to a quiet header. No number.",
            layoutRes = R.layout.overlay_block_quote,
            elements = setOf(BlockArrangement.Element.QUOTE, BlockArrangement.Element.APP),
        ),
    )

    /** The layout with this id, falling back to the first if the id is unknown. */
    fun byId(id: String?): BlockLayout = OPTIONS.firstOrNull { it.id == id } ?: OPTIONS.first()

    /** The chosen layout, falling back to the first if the stored id is unknown. */
    fun current(context: Context): BlockLayout = byId(SettingsStore.blockLayout(context))
}
