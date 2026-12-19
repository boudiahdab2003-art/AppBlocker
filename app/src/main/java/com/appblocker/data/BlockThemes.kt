package com.appblocker.data

import android.content.Context
import com.appblocker.R

/**
 * The look of the block screen (Profile ▸ Block screen). Same screen, same information, same
 * behaviour — only the colours and backdrop change.
 *
 * Deliberately **not** five copies of each layout XML. Every layout shares the same view ids and
 * [com.appblocker.service.BlockScreenRenderer] paints these theme tokens onto whichever layout is
 * active, so a theme update never drifts across layouts.
 */
object BlockThemes {

    data class BlockTheme(
        val id: String,
        val label: String,
        /** One-line description shown under the name in the picker. */
        val blurb: String,
        val backgroundRes: Int,
        val primaryText: Int,
        val secondaryText: Int,
        /** Quote author, reclaimed-minutes accent, and ornamental highlights. */
        val accent: Int,
        /** Fill behind the white shield mark. */
        val badge: Int,
        /** Primary "Got it" button fill (when [gradientButton] is false). */
        val button: Int,
        val buttonText: Int,
        /** True for the theme that paints a tactile top-lit sapphire gradient on "Got it". */
        val gradientButton: Boolean = false,
        /** When set, the quote's author line and editorial numeral sweep [accent] → this. */
        val accentGradientEnd: Int? = null,
        /**
         * When set, rings in this colour breathe around the app's icon, with a line that follows
         * the breath (invariant 118, "Tide"). Shown on layouts that include the breathing rings
         * (Sanctuary / Focus and Monolith); everywhere else this theme is just its colours.
         */
        val breathColor: Int? = null,
        /** How much of the blocked app's own colour its icon keeps: 1 = all of it. */
        val iconSaturation: Float = 1f,
        /** True for light-mode Paper so cards, hairlines, icon rings and contrast buttons invert cleanly. */
        val isLight: Boolean = false,
        /** Frosted card surface fill (used by Monolith). */
        val cardFill: Int = 0xE60F172A.toInt(),
        /** Crisp 1 dp card border and specular frame colour. */
        val cardBorder: Int = 0x26FFFFFF,
        /** Quiet horizontal dividers and chronometer dial rings. */
        val hairline: Int = 0x24FFFFFF,
        /** Recessed matte fill for the secondary "Talk to coach" button. */
        val coachFill: Int = 0x10FFFFFF,
        /** Hairline border for the secondary "Talk to coach" button. */
        val coachBorder: Int = 0x24FFFFFF,
        /** Text colour for "Talk to coach". */
        val coachText: Int = primaryText,
        /** Circular hairline ring framing the blocked app's icon. */
        val iconRing: Int = 0x33FFFFFF,
        /** High-contrast primary button fill for Monolith (porcelain white on Midnight, obsidian on Paper). */
        val contrastButton: Int = button,
        val contrastButtonText: Int = buttonText,
        /** Architectural backdrop accent glow and hairline stroke (horizon dome & silk corner arcs). */
        val backdropGlow: Int = accent,
        val backdropStroke: Int = primaryText,
    )

    private const val WHITE = 0xFFFFFFFF.toInt()

    val OPTIONS = listOf(
        BlockTheme(
            id = "midnight",
            label = "Midnight",
            blurb = "Deep velvety sapphire with soft zenith light. Calm and focused.",
            backgroundRes = R.drawable.overlay_bg,
            primaryText = WHITE,
            secondaryText = 0xFFA8B3C7.toInt(),
            accent = 0xFF60A5FA.toInt(),
            badge = 0xFF3B82F6.toInt(),
            button = 0xFF2563EB.toInt(),
            buttonText = WHITE,
            gradientButton = true,
            accentGradientEnd = 0xFF818CF8.toInt(),
            cardFill = 0xEB0E1629.toInt(),
            cardBorder = 0x2693C5FD,
            hairline = 0x2293C5FD,
            coachFill = 0x0FFFFFFF,
            coachBorder = 0x24FFFFFF,
            coachText = 0xFFE2E8F0.toInt(),
            iconRing = 0x3893C5FD,
            contrastButton = 0xFFF8FAFC.toInt(),
            contrastButtonText = 0xFF0B1120.toInt(),
            backdropGlow = 0xFF3B82F6.toInt(),
            backdropStroke = 0xFF93C5FD.toInt(),
        ),
        BlockTheme(
            id = "aurora",
            label = "Aurora",
            blurb = "The full brand gradient, edge to edge. Bold and bright.",
            backgroundRes = R.drawable.overlay_bg_aurora,
            primaryText = WHITE,
            secondaryText = 0xFFE2E0FF.toInt(),
            accent = WHITE,
            badge = 0x33FFFFFF,
            button = WHITE,
            buttonText = 0xFF1E1B4B.toInt(),
            cardFill = 0x260F172A,
            cardBorder = 0x38FFFFFF,
            hairline = 0x2EFFFFFF,
            coachFill = 0x1AFFFFFF,
            coachBorder = 0x38FFFFFF,
            coachText = WHITE,
            iconRing = 0x4DFFFFFF,
            contrastButton = WHITE,
            contrastButtonText = 0xFF1E1B4B.toInt(),
            backdropGlow = WHITE,
            backdropStroke = WHITE,
        ),
        BlockTheme(
            id = "paper",
            label = "Paper",
            blurb = "Porcelain light and crisp slate. Easiest on the eyes in daylight.",
            backgroundRes = R.drawable.overlay_bg_paper,
            primaryText = 0xFF0F172A.toInt(),
            secondaryText = 0xFF475569.toInt(),
            accent = 0xFF2563EB.toInt(),
            badge = 0xFF2563EB.toInt(),
            button = 0xFF1D4ED8.toInt(),
            buttonText = WHITE,
            isLight = true,
            cardFill = WHITE,
            cardBorder = 0x1F0F172A,
            hairline = 0x1A0F172A,
            coachFill = WHITE,
            coachBorder = 0x220F172A,
            coachText = 0xFF0F172A.toInt(),
            iconRing = 0x260F172A,
            contrastButton = 0xFF0F172A.toInt(),
            contrastButtonText = WHITE,
            backdropGlow = 0xFF3B82F6.toInt(),
            backdropStroke = 0xFF2563EB.toInt(),
        ),
        BlockTheme(
            id = "ink",
            label = "Ink",
            blurb = "Pure black, quiet graphite lines. Minimal distraction.",
            backgroundRes = R.drawable.overlay_bg_ink,
            primaryText = WHITE,
            secondaryText = 0xFF94A3B8.toInt(),
            accent = 0xFFCBD5E1.toInt(),
            badge = 0xFF262626.toInt(),
            button = WHITE,
            buttonText = 0xFF000000.toInt(),
            cardFill = 0xFF101012.toInt(),
            cardBorder = 0x24FFFFFF,
            hairline = 0x1FFFFFFF,
            coachFill = 0x12FFFFFF,
            coachBorder = 0x26FFFFFF,
            coachText = 0xFFE5E7EB.toInt(),
            iconRing = 0x33FFFFFF,
            contrastButton = WHITE,
            contrastButtonText = 0xFF000000.toInt(),
            backdropGlow = 0xFF475569.toInt(),
            backdropStroke = 0xFF94A3B8.toInt(),
        ),
        // 29 Nov 2026, his pick from three looks drawn side by side (invariant 118). Deep water,
        // because an urge is a wave that rises and passes; teal moonlight, because it is calm.
        BlockTheme(
            id = "tide",
            label = "Tide",
            blurb = "Calm, deep sea-blue. Breathing rings expand and contract so you can breathe with them.",
            backgroundRes = R.drawable.overlay_bg_tide,
            primaryText = 0xFFEAF7F6.toInt(),
            secondaryText = 0xFF8BD8D1.toInt(),
            accent = 0xFF67CFC7.toInt(),
            badge = 0xFF155D67.toInt(),
            button = 0xFFDDF4F1.toInt(),
            buttonText = 0xFF05303A.toInt(),
            breathColor = 0xFF7FD8D1.toInt(),
            iconSaturation = 0.35f,
            cardFill = 0xDE062331.toInt(),
            cardBorder = 0x337FD8D1,
            hairline = 0x287FD8D1,
            coachFill = 0x147FD8D1,
            coachBorder = 0x2E7FD8D1,
            coachText = 0xFFEAF7F6.toInt(),
            iconRing = 0x4D7FD8D1,
            contrastButton = 0xFFDDF4F1.toInt(),
            contrastButtonText = 0xFF05303A.toInt(),
            backdropGlow = 0xFF2DD4BF.toInt(),
            backdropStroke = 0xFF7FD8D1.toInt(),
        ),
    )

    /** The chosen theme, falling back to the first if the stored id is unknown (e.g. a theme
     *  removed in a later version — never leave the block screen unstyled). */
    fun current(context: Context): BlockTheme =
        OPTIONS.firstOrNull { it.id == SettingsStore.blockTheme(context) } ?: OPTIONS.first()
}

/** The flat backdrop colour for a theme, for the Compose fallback screen and the picker's
 *  thumbnails — the real overlay backdrops are XML drawables it cannot inflate. Midnight keeps
 *  its Compose gradient (see BlockScreenActivity), so only the flat ones need an answer here. */
internal fun BlockThemes.BlockTheme.backdropSolid(): Int = when (id) {
    "paper" -> 0xFFF4F7FC.toInt()
    "ink" -> 0xFF000000.toInt()
    "aurora" -> 0xFF4E6BFF.toInt()
    "tide" -> 0xFF052231.toInt()
    else -> 0xFF070B16.toInt()
}
