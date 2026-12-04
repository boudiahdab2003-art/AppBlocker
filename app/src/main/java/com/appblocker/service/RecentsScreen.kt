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
 * was found with no card around it — the tree is not shaped the way [cardFor] expects.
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
    private const val MIN_HEIGHT_PER_LABEL = 4
    private const val MAX_GAP_PER_LABEL = 3
    private const val TITLE_TOP_SHARE = 0.25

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
        fun isEmpty(): Boolean = width <= 0 || height <= 0
    }

    /**
     * Whether a node found by its name is itself a whole card — a launcher can put the app's name on
     * the card as its description rather than in a title above it. Then there is no title to keep
     * visible, and the whole card is covered.
     */
    fun isWholeCard(box: Box, screenWidth: Int): Boolean =
        !box.isEmpty() && screenWidth > 0 &&
            box.width >= screenWidth * MIN_WIDTH_SHARE && box.width <= screenWidth * MAX_WIDTH_SHARE &&
            box.height >= box.width * MIN_ASPECT

    /**
     * The card that [label] (an app's name, read as text) belongs to, among [candidates] — the
     * label's ancestors and their children — or null when none has a card's shape. The smallest one
     * that qualifies, so the whole list of cards around it never stands in for one card.
     */
    fun cardFor(label: Box, candidates: List<Box>, screenWidth: Int): Box? {
        if (label.isEmpty() || screenWidth <= 0) return null
        return candidates.filter { isCardFor(label, it, screenWidth) }
            .minByOrNull { it.width.toLong() * it.height }
    }

    internal fun isCardFor(label: Box, c: Box, screenWidth: Int): Boolean {
        if (!isWholeCard(c, screenWidth)) return false
        if (c.height < label.height * MIN_HEIGHT_PER_LABEL) return false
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
}

/** What one look at the screen found about Recents. */
internal data class RecentsReading(
    /** Recents is on screen. */
    val inRecents: Boolean,
    /** Where the pictures to hide are. */
    val patches: List<RecentsScreen.Box> = emptyList(),
    /** Blocked names found with no card shape around them — [RecentsScreen.cardFor] said no. */
    val unshaped: Int = 0,
) {
    companion object {
        val NOT_RECENTS = RecentsReading(inRecents = false)
    }
}

private const val RECENTS_MAX_NODES = 300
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
    val screenWidth = root.box().width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
    val patches = LinkedHashSet<RecentsScreen.Box>()
    var unshaped = 0
    val queue = ArrayDeque<AccessibilityNodeInfo>()
    queue.add(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < RECENTS_MAX_NODES) {
        val node = queue.removeFirst()
        visited++
        val named = RecentsScreen.names(RecentsScreen.key(node.text), hiddenNames) ||
            RecentsScreen.names(RecentsScreen.key(node.contentDescription), hiddenNames)
        if (named && node.isVisibleToUser) {
            val box = node.box()
            val patch = if (RecentsScreen.isWholeCard(box, screenWidth)) {
                box
            } else {
                RecentsScreen.cardFor(box, cardCandidates(node), screenWidth)
                    ?.let { RecentsScreen.patchFor(box, it) }
            }
            if (patch != null) {
                patches += patch
            } else {
                unshaped++
            }
            // A card's own children are its title and picture; nothing under it is another card.
            continue
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
    }
    return RecentsReading(inRecents = true, patches = patches.toList(), unshaped = unshaped)
}

/** The boxes a card can be, for the name at [node]: its ancestors, and the children of the nearest
 *  few (a launcher may draw the name beside the picture rather than inside the card). */
private fun cardCandidates(node: AccessibilityNodeInfo): List<RecentsScreen.Box> {
    val out = mutableListOf<RecentsScreen.Box>()
    var parent = node.parent
    var level = 0
    while (parent != null && level < RECENTS_ANCESTOR_LEVELS) {
        out += parent.box()
        if (level < RECENTS_CHILD_LEVELS) {
            for (i in 0 until minOf(parent.childCount, RECENTS_MAX_CHILDREN)) {
                parent.getChild(i)?.let { out += it.box() }
            }
        }
        parent = parent.parent
        level++
    }
    return out
}
