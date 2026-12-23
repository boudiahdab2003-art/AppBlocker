package com.appblocker.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * **What Recents keeps of a blocked screen** (invariant 126).
 *
 * 4 Dec 2026, his words: *"when instagram is blocked … i can minimize all tabs and see what image i
 * clicked, it caused me to relapse"*, then a screenshot of Recents with *"I can see what i already
 * opened from here"*. Every cover in this app is a window drawn **over** the blocked app. Android's
 * picture of a task for Recents is taken from the app's own window, without anything drawn over it,
 * so the card of a covered app shows exactly what the cover was hiding: the image he had tapped, the
 * blocked page, the feed. A block screen protects the moment; Recents keeps the picture for days.
 *
 * So, while Recents is on screen, the card of any app that is blocked right now (Instagram, the apps
 * on his list, a browser locked by a word), or that left the front while a cover was over it
 * ([com.appblocker.data.RecentsTaint]), gets an opaque panel over its picture ([RecentsShield]). The
 * panel does not take touches: the card can still be opened (and is covered there at once) or
 * swiped away, which is how the picture really leaves.
 *
 * ## What Recents is recognised by — HyperOS only, and the part that is NOT measured
 *
 * - His screenshot of Recents (4 Dec 2026) is named `…com.miui.home.jpg`: Recents is drawn by the
 *   launcher, `com.miui.home`, whose cards each carry the app's name as text above the picture.
 * - The clear-all X at the bottom is `com.miui.home:id/clearAnimView` — named by two independent
 *   sources (an LSPosed module that hides "RecentsContainer's clearAnimView" and an Auto.js script
 *   that taps it to clear Recents), not read on his phone.
 * - With another launcher as home, Recents is `com.miui.home.recents.RecentsActivity`.
 *
 * ⚠️ **Fails open.** No marker, no Recents: every other phone, and HyperOS if Xiaomi renames the
 * button, behaves exactly as before. That is why the report carries `recents` ("12 seen 5 hid 0
 * odd"): a zero "seen" on his phone means the marker is wrong, and "odd" means a blocked app's name
 * was found with no card around it — the tree is not shaped the way [judge] expects, and
 * `recentsShape` says how it is shaped instead.
 *
 * ⚠️ **Not a wall, a backstop.** The panels go up once the launcher's tree can be read, a fraction
 * of a second into Recents; during the animation into it the picture can still show. Xiaomi's own
 * **Blur app previews** does this inside the launcher, with no gap — Settings ▸ Home screen ▸ Arrange
 * items in Recents ▸ Blur app previews, one switch per app, per space (Xiaomi's support pages give
 * that path). It was the advice given the same night; this is for the apps and the times it does
 * not cover.
 */
internal object RecentsScreen {

    /** HyperOS's launcher, which draws Recents. */
    const val MIUI_HOME = "com.miui.home"

    /** Recents' clear-all button — see the class comment for where the name comes from. */
    const val MIUI_CLEAR_ALL_ID = "com.miui.home:id/clearAnimView"

    /** Recents as an activity of its own, used when another launcher is the default home. */
    const val MIUI_RECENTS_ACTIVITY = "com.miui.home.recents.RecentsActivity"

    /** A name this short ("X", "Go") matches too much of an unrelated screen to act on. */
    private const val MIN_LABEL_CHARS = 2

    // The shape of a card, from his screenshot (Recents arranged vertically, two columns): each card
    // is about 43 % of the screen wide and twice as tall as it is wide, with the app's name above
    // the picture. Arranged horizontally the cards are wider and keep the screen's tall shape. A home
    // screen icon cell (4×7 grid) is roughly square, which is what MIN_ASPECT keeps out.
    private const val MIN_WIDTH_SHARE = 0.2
    private const val MAX_WIDTH_SHARE = 0.95
    private const val MIN_ASPECT = 1.3

    /** The screen's own shape plus a title, with room to spare. A taller box of a card's width is the
     *  column the cards sit in, and a panel over that would hide every card in it. */
    private const val MAX_ASPECT = 3.0
    private const val MIN_HEIGHT_PER_LABEL = 4
    private const val MAX_GAP_PER_LABEL = 3
    private const val TITLE_TOP_SHARE = 0.25

    // What is left of a card the screen has cut off — see [isCutCard].
    /** Flatter than this it is a line of text, not the rest of a picture. */
    private const val MIN_CUT_ASPECT = 0.25
    /** A card cut at its side keeps its height, and a card is most of the screen tall there. */
    private const val MIN_SIDE_HEIGHT_SHARE = 0.4
    private const val EDGE_SLACK_PX = 2

    /** Whether [pkg] draws Recents on this phone. */
    fun isRecentsHost(pkg: String?): Boolean = pkg == MIUI_HOME

    /** Whether [viewId] is Recents' clear-all button. */
    fun isRecentsMarker(viewId: String?): Boolean = viewId == MIUI_CLEAR_ALL_ID

    /** Whether a window-state event's [className] is Recents as an activity of its own. */
    fun isRecentsWindowClass(className: String?): Boolean = className == MIUI_RECENTS_ACTIVITY

    /**
     * Whether an app blocked for [why] keeps its picture hidden in Recents. Everything that covers an
     * app for what is in it does. Two do not: the **Allowlist** blocks every app he did not list, and
     * hiding all of those would hide Recents itself, and the **5 % battery lock** blocks everything
     * but calls and messages for a reason that has nothing to do with what is on the screen.
     */
    fun hidesFor(why: String): Boolean = why != BlockWhy.ALLOWLIST && why != BlockWhy.LOW_BATTERY

    /**
     * Whether a cover over an app means the app's Recents picture shows what the cover hid
     * ([com.appblocker.data.RecentsTaint]). A whole app ([isAppBlock]), a page or a word (`web`), a
     * Short, Google's feed and a Gemini temporary chat: yes. The off-switch guard, the purchase
     * sheet and the battery-saver menu cover a *control*, not something to look at, and hiding
     * Settings' card for them would only confuse. A cover raised for a reason [hidesFor] leaves
     * out — the Allowlist, the 5 % lock — says nothing about what is in the app either.
     *
     * @param why the rule that raised the cover ([BlockWhy]), or null when the cover named none.
     */
    fun coverTaints(why: String?, counterKey: String?, isAppBlock: Boolean): Boolean {
        if (counterKey == null) return false
        if (why != null && !hidesFor(why)) return false
        return counterKey in CONTENT_KEYS || isAppBlock
    }

    /** The covers raised for what is on the screen rather than for the app it is in. */
    private val CONTENT_KEYS = setOf(CoverGate.WEB_KEY, CoverGate.SHORTS_KEY, DiscoverFeed.KEY, GeminiTempChat.KEY)

    /** [text] as it is compared with an app's name: trimmed, single-spaced, lower case; or null. */
    fun key(text: CharSequence?): String? {
        val k = text?.toString()?.trim()?.replace(Regex("\\s+"), " ")?.lowercase(Locale.ROOT)
            ?: return null
        return k.takeIf { it.length >= MIN_LABEL_CHARS }
    }

    /**
     * Whether [text] (already through [key]) names one of [hidden]: the name itself, or the name
     * followed by more after a separator — a launcher may describe a card as "Instagram, 2 minutes
     * ago". A longer app name that merely starts the same way ("chrome remote desktop" for
     * "chrome") matches too; hiding one card too many is the safe direction here.
     */
    fun names(text: String?, hidden: Set<String>): Boolean {
        if (text == null) return false
        if (text in hidden) return true
        return hidden.any { name ->
            text.length > name.length && text.startsWith(name) && text[name.length] in SEPARATORS
        }
    }

    private val SEPARATORS = setOf(' ', ',', ':', '-', '\u00b7', '|')

    /** A rectangle in screen pixels — Android's `Rect` is a stub in a JVM test, so the rules use this. */
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        val area: Long get() = width.toLong() * height
        fun isEmpty(): Boolean = width <= 0 || height <= 0
        /** The part of this box inside [o] as well; empty when they do not meet. */
        fun within(o: Box): Box =
            Box(maxOf(left, o.left), maxOf(top, o.top), minOf(right, o.right), minOf(bottom, o.bottom))
    }

    /**
     * Whether a node found by its name is itself a whole card — a launcher can put the app's name on
     * the card as its description rather than in a title above it. Then there is no title to keep
     * visible, and the whole card is covered.
     */
    fun isWholeCard(box: Box, screenWidth: Int): Boolean =
        !box.isEmpty() && screenWidth > 0 &&
            box.width >= screenWidth * MIN_WIDTH_SHARE && box.width <= screenWidth * MAX_WIDTH_SHARE &&
            box.height >= box.width * MIN_ASPECT && box.height <= box.width * MAX_ASPECT

    /** Whether [box] is too wide to be a card: the list they are in, or something around that. */
    fun isWiderThanACard(box: Box, screenWidth: Int): Boolean = box.width > screenWidth * MAX_WIDTH_SHARE

    /**
     * Whether [c] is what is left of a card the edge of the screen has cut off.
     *
     * **Android reports a view's box clipped to whatever it scrolls in**, so a card hanging off the
     * bottom of Recents is reported only as tall as the part that shows. Under two thirds of a card is
     * no longer "tall", [isWholeCard] said no, and the picture stayed up. Two rows of cards fit on his
     * screen and the third is always cut, so that was the ordinary case rather than the odd one: his
     * phone counted 40 visits with a picture hidden and 26 with one it could not place (21 Dec 2026).
     *
     * So the shape is forgiven exactly where it is known to be wrong — on a box whose edge lies on the
     * edge of [frame], the part of the screen the cards are shown in — and nowhere else. A box like
     * that in the middle of the screen is still not a card.
     */
    fun isCutCard(c: Box, frame: Box, screenWidth: Int): Boolean {
        if (c.isEmpty() || frame.isEmpty() || screenWidth <= 0) return false
        if (c.width > screenWidth * MAX_WIDTH_SHARE) return false
        val atTop = c.top <= frame.top + EDGE_SLACK_PX
        val atBottom = c.bottom >= frame.bottom - EDGE_SLACK_PX
        if (atTop && atBottom) return false // from one end to the other: what the cards sit in
        val atSide = c.left <= frame.left + EDGE_SLACK_PX || c.right >= frame.right - EDGE_SLACK_PX
        if (atSide && c.height >= frame.height * MIN_SIDE_HEIGHT_SHARE) return true
        return (atTop || atBottom) && c.width >= screenWidth * MIN_WIDTH_SHARE &&
            c.height >= c.width * MIN_CUT_ASPECT && c.height <= c.width * MAX_ASPECT
    }

    /**
     * The card that [label] (an app's name, read as text) belongs to, among [candidates] — the
     * label's ancestors and their children — or null when none has a card's shape. The smallest one
     * that qualifies, so the whole list of cards around it never stands in for one card.
     */
    fun cardFor(label: Box, candidates: List<Box>, screenWidth: Int): Box? {
        if (label.isEmpty() || screenWidth <= 0) return null
        return candidates.filter { isCardFor(label, it, screenWidth) }.minByOrNull { it.area }
    }

    internal fun isCardFor(label: Box, c: Box, screenWidth: Int): Boolean =
        isWholeCard(c, screenWidth) && c.height >= label.height * MIN_HEIGHT_PER_LABEL && belongs(label, c)

    /**
     * What is left of the cut-off card [label] belongs to, or null. Asked only once [cardFor] has found
     * no whole one. The **largest** that qualifies here, not the smallest: the row the name sits in
     * touches the edge as well when the card does, and choosing it would cover the name and leave the
     * picture.
     */
    fun cutCardFor(label: Box, candidates: List<Box>, frame: Box, screenWidth: Int): Box? {
        if (label.isEmpty()) return null
        return candidates.filter { isCutCard(it, frame, screenWidth) && belongs(label, it) }
            .maxByOrNull { it.area }
    }

    /** Whether [c] is where the picture of the card named at [label] would be. */
    private fun belongs(label: Box, c: Box): Boolean {
        // It is this name's card: under it sideways...
        val overlap = minOf(c.right, label.right) - maxOf(c.left, label.left)
        if (overlap * 2 < label.width) return false
        // ...and either holding the name or starting just below it.
        val holds = c.top <= label.top && c.bottom >= label.bottom
        val below = c.top >= label.top && c.top - label.bottom <= label.height * MAX_GAP_PER_LABEL
        return holds || below
    }

    /**
     * What to cover of [card] for the name at [label]: the picture. A name at the top of the card
     * stays visible — he should see *which* card is hidden — so the panel starts under it; a name
     * anywhere else, or a card that starts below its name, is covered whole. Null for a sliver too
     * thin to hide anything.
     */
    fun patchFor(label: Box, card: Box): Box? {
        val titleOnTop = card.top <= label.top && label.top - card.top <= card.height * TITLE_TOP_SHARE
        val top = if (titleOnTop) maxOf(card.top, label.bottom) else card.top
        return Box(card.left, top, card.right, card.bottom).takeIf { it.height >= label.height * 2 }
    }

    /** One place in Recents that names an app whose picture must not show. */
    data class Named(
        val box: Box,
        /** Named by its own text — a title. Otherwise by a description, which a whole card can carry. */
        val byText: Boolean,
        /** Whether the name itself can be seen. It scrolls out of sight before its picture does. */
        val inSight: Boolean,
        /** Every box its card can be: the boxes around it, and what sits beside it in the nearest few. */
        val candidates: List<Box>,
        /** The boxes around it that can be seen themselves. */
        val around: List<Box>,
        /** The part of the screen the cards are shown in: where one is cut off. */
        val frame: Box,
    )

    /** What to do about one [Named]: the panel to put up, or that its card could not be found. */
    data class Verdict(val patch: Box? = null, val odd: Boolean = false)

    /**
     * Where the picture for [n] is.
     *
     * A name that has scrolled out of sight is still in the tree, and its picture may be on show with
     * nothing else to say whose it is: the card is then the largest of the boxes around it that has
     * the shape of one. Finding none is not "odd" there — a card can be entirely out of sight.
     */
    fun judge(n: Named, screenWidth: Int): Verdict {
        if (!n.inSight) {
            return Verdict(
                n.around.filter { isWholeCard(it, screenWidth) || isCutCard(it, n.frame, screenWidth) }
                    .maxByOrNull { it.area },
            )
        }
        val isItself = isWholeCard(n.box, screenWidth) ||
            (!n.byText && isCutCard(n.box, n.frame, screenWidth))
        if (isItself) return Verdict(n.box)
        val card = cardFor(n.box, n.candidates, screenWidth)
            ?: cutCardFor(n.box, n.candidates, n.frame, screenWidth)
            // Too close to the end for a picture to fit under the name: nothing there to hide.
            ?: return Verdict(odd = n.frame.isEmpty() || n.frame.bottom - n.box.bottom >= n.box.height * 2)
        // No patch here means the same: a sliver of the picture, not a card gone missing.
        return Verdict(patchFor(n.box, card))
    }

    /**
     * The shape [judge] could not make sense of, for the report: positions as percentages of
     * [screen], and nothing else. No name and no app, only where the boxes are — the one thing that
     * can say why a card on a phone nobody here holds was not recognised.
     */
    fun shapeOf(n: Named, screen: Box): String {
        fun pct(v: Int, whole: Int) = if (whole <= 0) 0 else v * 100 / whole
        fun at(b: Box) = "${pct(b.left - screen.left, screen.width)},${pct(b.top - screen.top, screen.height)}," +
            "${pct(b.right - screen.left, screen.width)},${pct(b.bottom - screen.top, screen.height)}"
        val largest = n.candidates.filterNot { it.isEmpty() }.distinct()
            .sortedByDescending { it.area }.take(SHAPE_BOXES)
        return "name ${at(n.box)} in ${at(n.frame)}: " + largest.joinToString(" ") { at(it) }
    }

    private const val SHAPE_BOXES = 4
}

/** What one look at the screen found about Recents. */
internal data class RecentsReading(
    /** Recents is on screen. */
    val inRecents: Boolean,
    /** Where the pictures to hide are. */
    val patches: List<RecentsScreen.Box> = emptyList(),
    /** Blocked names in sight with no card found around them ([RecentsScreen.judge] said odd), or a
     *  reading that had to stop before it had seen everything. Either way a picture may be showing. */
    val unshaped: Int = 0,
    /** What the first of those looked like ([RecentsScreen.shapeOf]). */
    val oddShape: String? = null,
) {
    companion object {
        val NOT_RECENTS = RecentsReading(inRecents = false)
    }
}

/** A dozen cards of ten or so nodes each, and the launcher's own around them: the home screen's pages
 *  are in the same window. A name past the end of this is never found, so running out is counted. */
private const val RECENTS_MAX_NODES = 600
private const val RECENTS_ANCESTOR_LEVELS = 5
private const val RECENTS_CHILD_LEVELS = 3
private const val RECENTS_MAX_CHILDREN = 24

private fun AccessibilityNodeInfo.box(): RecentsScreen.Box {
    val r = Rect()
    getBoundsInScreen(r)
    return RecentsScreen.Box(r.left, r.top, r.right, r.bottom)
}

/**
 * Whether Recents is on screen: HyperOS's launcher in front with its clear-all button visible, or
 * Recents as its own activity ([windowClass] is the last window-state event's class). Anything
 * unreadable is "no" — this protection fails open (see [RecentsScreen]).
 */
internal fun AccessibilityService.recentsOnScreen(windowClass: String?): Boolean {
    val root = rootInActiveWindow ?: return false
    if (!RecentsScreen.isRecentsHost(root.packageName?.toString())) return false
    if (RecentsScreen.isRecentsWindowClass(windowClass)) return true
    return runCatching {
        root.findAccessibilityNodeInfosByViewId(RecentsScreen.MIUI_CLEAR_ALL_ID)
            .any { RecentsScreen.isRecentsMarker(it.viewIdResourceName) && it.isVisibleToUser }
    }.getOrDefault(false)
}

/**
 * Reads Recents for the cards of [hiddenNames] (app names, already through [RecentsScreen.key]):
 * where each one's picture is, or that its name was found with no card around it. Call it only once
 * [recentsOnScreen] has said yes; it reads the same window again and answers [RecentsReading.NOT_RECENTS]
 * if that has changed in between.
 *
 * The screen's width is the launcher window's own: Recents fills the screen, and it is measured in
 * the same units as the cards, whatever the rotation.
 */
internal fun AccessibilityService.readRecentsCards(hiddenNames: Set<String>): RecentsReading {
    val root = rootInActiveWindow ?: return RecentsReading.NOT_RECENTS
    if (!RecentsScreen.isRecentsHost(root.packageName?.toString())) return RecentsReading.NOT_RECENTS
    if (hiddenNames.isEmpty()) return RecentsReading(inRecents = true)
    val screen = root.box()
    val screenWidth = screen.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
    val patches = LinkedHashSet<RecentsScreen.Box>()
    var unshaped = 0
    var oddShape: String? = null
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < RECENTS_MAX_NODES) {
        val node = queue.removeFirst()
        visited++
        val byText = RecentsScreen.names(RecentsScreen.key(node.text), hiddenNames)
        if (byText || RecentsScreen.names(RecentsScreen.key(node.contentDescription), hiddenNames)) {
            val named = namedAt(node, byText, screen, screenWidth)
            val verdict = RecentsScreen.judge(named, screenWidth)
            verdict.patch?.let { patches += it }
            if (verdict.odd) {
                unshaped++
                if (oddShape == null) oddShape = RecentsScreen.shapeOf(named, screen)
            }
            // A card's own children are its title and picture; nothing under it is another card.
            continue
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
    }
    if (queue.isNotEmpty()) {
        unshaped++
        if (oddShape == null) oddShape = "stopped at $RECENTS_MAX_NODES parts"
    }
    return RecentsReading(
        inRecents = true, patches = patches.toList(), unshaped = unshaped, oddShape = oddShape,
    )
}

/**
 * Everything [RecentsScreen.judge] needs to know about the name at [node]: its ancestors, and the
 * children of the nearest few (a launcher may draw the name beside the picture rather than inside
 * the card). What the cards are shown in is where every ancestor too wide to be a card overlaps —
 * the list may stop short of the screen, and it is the list that cuts a card off.
 */
private fun namedAt(
    node: AccessibilityNodeInfo,
    byText: Boolean,
    screen: RecentsScreen.Box,
    screenWidth: Int,
): RecentsScreen.Named {
    val candidates = mutableListOf<RecentsScreen.Box>()
    val around = mutableListOf<RecentsScreen.Box>()
    var frame = screen
    var parent = node.parent
    var level = 0
    while (parent != null && level < RECENTS_ANCESTOR_LEVELS) {
        val box = parent.box()
        candidates += box
        if (RecentsScreen.isWiderThanACard(box, screenWidth)) {
            frame = frame.within(box)
        } else if (parent.isVisibleToUser) {
            around += box
        }
        if (level < RECENTS_CHILD_LEVELS) {
            for (i in 0 until minOf(parent.childCount, RECENTS_MAX_CHILDREN)) {
                parent.getChild(i)?.let { candidates += it.box() }
            }
        }
        parent = parent.parent
        level++
    }
    return RecentsScreen.Named(node.box(), byText, node.isVisibleToUser, candidates, around, frame)
}
