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
        /** The pieces this layout's XML actually contains, in its handcrafted visual order. */
        val defaultOrder: List<BlockArrangement.Element>,
        /** Pieces pinned in a structural slot (e.g., top header bar or horizon dome) that can be
         *  toggled and resized but do not move up/down against the main body stack. */
        val pinnedElements: Set<BlockArrangement.Element> = emptySet(),
        /** App icon large and centred near the middle/top, rather than in a small row. */
        val appCentred: Boolean = false,
        /** Multiplier on the quote's length-based size ([Quotes.sizeSpFor]). */
        val quoteScale: Float = 1f,
        /** True when this layout pairs with the theme's high-contrast primary CTA (Monolith). */
        val contrastButton: Boolean = false,
        /** False when every piece already spans the width, so Left / Centred would change nothing. */
        val canAlign: Boolean = true,
        /** True for the floating frosted monolith card silhouette (used by the picker miniature). */
        val isMonolithCard: Boolean = false,
    ) {
        /** The set of pieces this layout contains (order-independent view of [defaultOrder]). */
        val elements: Set<BlockArrangement.Element> get() = defaultOrder.toSet()

        /** Pieces in the order shown on screen for [arrangement]. */
        fun orderedPieces(arrangement: BlockArrangement.Arrangement): List<BlockArrangement.Element> {
            val base = if (arrangement.usesLayoutOrder) {
                defaultOrder
            } else {
                arrangement.order.filter { it in elements } +
                    defaultOrder.filter { it !in arrangement.order }
            }
            // Pinned header pieces stay at their visual slot ahead of the movable body pieces.
            val pinned = defaultOrder.filter { it in pinnedElements }
            val movable = base.filter { it !in pinnedElements }
            return pinned + movable
        }

        /**
         * [arrangement] after [element] trades places with the next movable piece [delta] away
         * (-1 = up, +1 = down), counted in the order this layout really shows. Unchanged when there
         * is nothing to trade with.
         */
        fun moved(
            arrangement: BlockArrangement.Arrangement,
            element: BlockArrangement.Element,
            delta: Int,
        ): BlockArrangement.Arrangement {
            val movable = orderedPieces(arrangement).filter { it !in pinnedElements }
            val at = movable.indexOf(element)
            if (at < 0) return arrangement
            val target = movable.getOrNull(at + delta) ?: return arrangement
            // Start from the order on screen, so the first tap already swaps what he sees.
            val list = if (arrangement.usesLayoutOrder) {
                (defaultOrder + BlockArrangement.Element.entries.filter { it !in defaultOrder }).toMutableList()
            } else {
                arrangement.order.toMutableList()
            }
            val to = list.indexOf(target)
            list.add(to, list.removeAt(list.indexOf(element)))
            return arrangement.copy(order = list, moved = true)
        }
    }

    val OPTIONS = listOf(
        BlockLayout(
            id = "focus",
            label = "Sanctuary",
            blurb = "Precision watch-dial bezel around the app icon, with breathing rings on Tide and a quiet quote.",
            layoutRes = R.layout.overlay_block_focus,
            defaultOrder = listOf(
                BlockArrangement.Element.KICKER,
                BlockArrangement.Element.NUMBER,
                BlockArrangement.Element.APP,
                BlockArrangement.Element.QUOTE,
            ),
            pinnedElements = setOf(
                BlockArrangement.Element.KICKER,
                BlockArrangement.Element.NUMBER,
            ),
            appCentred = true,
            canAlign = false,
            quoteScale = 0.62f,
        ),
        BlockLayout(
            id = "monolith",
            label = "Monolith",
            blurb = "Dawn horizon arc and a floating frosted card holding the app, quote and reclaimed time.",
            layoutRes = R.layout.overlay_block_monolith,
            defaultOrder = listOf(
                BlockArrangement.Element.KICKER,
                BlockArrangement.Element.APP,
                BlockArrangement.Element.QUOTE,
                BlockArrangement.Element.NUMBER,
            ),
            pinnedElements = setOf(BlockArrangement.Element.KICKER),
            quoteScale = 0.72f,
            contrastButton = true,
            isMonolithCard = true,
        ),
        BlockLayout(
            id = "editorial",
            label = "Editorial",
            blurb = "Silk corner arcs, metallic reclaimed minutes up top, a sapphire-ribbon quote and a quiet app footer.",
            layoutRes = R.layout.overlay_block,
            defaultOrder = listOf(
                BlockArrangement.Element.KICKER,
                BlockArrangement.Element.NUMBER,
                BlockArrangement.Element.QUOTE,
                BlockArrangement.Element.APP,
            ),
            quoteScale = 0.90f,
        ),
        BlockLayout(
            id = "scoreboard",
            label = "Scoreboard",
            blurb = "Today's reclaimed minutes, huge and centred. No quote.",
            layoutRes = R.layout.overlay_block_scoreboard,
            defaultOrder = listOf(
                BlockArrangement.Element.KICKER,
                BlockArrangement.Element.NUMBER,
                BlockArrangement.Element.APP,
            ),
        ),
        BlockLayout(
            id = "quote",
            label = "Quote",
            blurb = "The line fills the screen; the app shrinks to a quiet header. No number.",
            layoutRes = R.layout.overlay_block_quote,
            defaultOrder = listOf(
                BlockArrangement.Element.APP,
                BlockArrangement.Element.QUOTE,
            ),
            canAlign = false,
        ),
    )

    /** The layout with this id, falling back to the first if the id is unknown. */
    fun byId(id: String?): BlockLayout = OPTIONS.firstOrNull { it.id == id } ?: OPTIONS.first()

    /** The chosen layout, falling back to the first if the stored id is unknown. */
    fun current(context: Context): BlockLayout = byId(SettingsStore.blockLayout(context))
}
