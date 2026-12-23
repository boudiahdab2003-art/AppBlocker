package com.appblocker.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.PixelFormat
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import com.appblocker.R
import com.appblocker.data.AiCoach
import com.appblocker.data.AppIcons
import com.appblocker.data.AttemptCounter
import com.appblocker.data.Reclaimed
import com.appblocker.data.BlockArrangement
import com.appblocker.data.BlockLayouts
import com.appblocker.data.BlockThemes
import com.appblocker.data.Quotes

/**
 * The full-screen "blocked" cover: a window drawn straight over the offending app by
 * [BlockerAccessibilityService], which is instant, unlike starting an Activity (the Activity
 * in [com.appblocker.ui.BlockScreenActivity] is only the fallback when the overlay can't be
 * drawn).
 *
 * This class owns the window mechanics — inflating, attaching, filling in the content and
 * tearing down — so the service file can stay about deciding *when* to block. What happens
 * when the user presses "Got it" stays in the service (it has to reset the dismiss
 * bookkeeping and send the phone Home), handed in here as `onClose`.
 *
 * The detached view is kept after removal and reused for the next block: every field is
 * rewritten on show, and re-inflating cost a visible beat before the cover landed.
 */
internal class BlockOverlay(private val context: Context) {

    private val windowManager by lazy {
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }
    private val handler = Handler(Looper.getMainLooper())

    // Written on the main thread (all window work is), but read from the service's background
    // scans too — scanShorts asks isShowing/isAppBlock/counterKey to decide whether a Shorts
    // cover is up. Volatile so those reads see the current value rather than a stale one.
    @Volatile private var view: View? = null
    private var preInflated: View? = null
    /** Which layout `view`/`preInflated` was inflated from, so a layout picked in the meantime
     *  isn't ignored in favour of the cached view. 0 = nothing held. */
    private var heldLayoutRes = 0

    /**
     * What is currently painted on the held view, so a repeat block does not repaint what is
     * already there. The view survives between blocks (that is the point of `preInflated`), and
     * so does everything drawn onto it — but every show used to re-run the full paint anyway:
     * six colour lookups, two drawable copies, a text-scale pass, and a synchronous decode of
     * the launcher-icon art, all of it between deciding to block and the first frame.
     *
     * Compared by identity against the view, so a rebuilt view repaints from scratch. The
     * choices themselves are still *read* on every show — a look picked between two blocks has
     * to appear on the next one; reading is cheap, painting is not.
     */
    /** How many more times the pre-draw fit may shrink the quote for the cover now up. Refilled on
     *  every show; a budget rather than a loop so a layout that can never fit cannot spin. */
    private var fitBudget = 0

    private var styledView: View? = null
    private var styledThemeId: String? = null
    private var styledArrangement: BlockArrangement.Arrangement? = null

    /** The view the app-blocker mark is known to be on, and which art it is. Null view means
     *  "something else was drawn over it" — a blocked app's own icon lands there
     *  asynchronously, so after an app block the contents are no longer ours to assume. */
    private var markedView: View? = null
    private var heldMarkRes = 0

    /**
     * Until when (uptime) the visible cover is owed its time on screen, or 0. See [CoverHold].
     * Main thread only, like all window work here.
     */
    private var holdUntil = 0L

    /** The removal a hold postponed. One at most; every show and every real removal cancels it. */
    private val heldRemoval = Runnable { remove(now = true) }

    /** True while a cover is attached. */
    val isShowing: Boolean get() = view != null

    /** True when the visible cover is a whole-app block (not a web/word/purchase/Shorts cover). */
    @Volatile
    var isAppBlock = false
        private set

    /** The attempt-counter key the visible cover was raised for, or null. */
    @Volatile
    var counterKey: String? = null
        private set

    /**
     * The app the visible cover was raised **over**, or null when nothing is up.
     *
     * Not the same thing as the package passed to [show]: that one is set only for whole-app
     * blocks (it is what puts the app's icon and name on the cover), so every page, word, purchase
     * and guard cover used to be owned by nobody. Something that answers a different question would
     * then take it down — see [CoverGate.ownedByScan], which is the rule this field exists for.
     *
     * Written here rather than mirrored in the service for the usual reason: a flag tracking what
     * the overlay already knows is a second source of truth, and every one of those in this file's
     * history has drifted (docs/BLOCKING_INVARIANTS.md, invariant 8).
     */
    @Volatile
    var ownerPkg: String? = null
        private set

    /**
     * Which rule raised the visible cover ([BlockWhy]), or null when nothing is up or the caller
     * named none. Read by [RecentsScreen.coverTaints]: an app left under an Allowlist cover leaves
     * a picture of an ordinary app, not of something blocked for what it shows (invariant 126).
     */
    @Volatile
    var why: String? = null
        private set

    /**
     * Inflates the cover ahead of time (without attaching it) so the first block of a session
     * lands instantly instead of paying for inflation on the hot path.
     */
    fun warmUp(onClose: () -> Unit, onCoach: () -> Unit = {}) {
        if (view == null && preInflated == null) preInflated = newView(onClose, onCoach)
    }

    /**
     * Draws/updates the cover instantly. Returns false if it can't be drawn.
     *
     * [freshBlock] false means this is the *same* block being redrawn (the app came back
     * because Home never landed), so the quote stays put — re-rolling it would read as a
     * second, separate block.
     */
    fun show(
        packageName: String?,
        title: String,
        message: String,
        counterKey: String,
        isAppBlock: Boolean,
        ownerPkg: String?,
        onClose: () -> Unit,
        iconLoader: (String) -> Bitmap?,
        /** "Talk to coach" (invariant 114): closes the cover like Got it, then opens the coach. */
        onCoach: () -> Unit = {},
        freshBlock: Boolean = true,
        /** How long this cover must stay up once shown — see [CoverHold]. 0 for every ordinary
         *  block, which stays until something takes it down. */
        minVisibleMs: Long = 0L,
        /** Which rule raised it — see [why]. */
        why: String? = null,
    ): Boolean = try {
        // A removal still waiting belongs to the cover this one replaces.
        handler.removeCallbacks(heldRemoval)
        holdUntil = if (minVisibleMs > 0L) SystemClock.uptimeMillis() + minVisibleMs else 0L
        this.counterKey = counterKey
        this.isAppBlock = isAppBlock
        this.ownerPkg = ownerPkg
        this.why = why
        // The layout can be changed between blocks, and both `view` and `preInflated` outlive a
        // single block — so a cached view built from the previous choice has to go, or the new
        // one would not appear until the service restarted.
        val layout = BlockLayouts.current(context)
        if (heldLayoutRes != layout.layoutRes) {
            view?.let { runCatching { windowManager.removeView(it) } }
            view = null
            preInflated = null
            heldLayoutRes = 0
        }
        // True only when this call attaches the cover. A cover already up and redrawn (the same
        // block, or a new one over it) does not fade in again: that would read as a second block.
        var entering = false
        val v = view ?: (preInflated ?: newView(onClose, onCoach)).also {
            preInflated = null
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            // Faded in and out by the window manager itself. A cover that is cut in and cut out
            // again a moment later is a flash, whatever the reason it went up for (invariant 106).
            // What is ON it fades in piece by piece on top of that (playEntrance, invariant 133).
            params.windowAnimations = R.style.BlockCoverWindow
            // Edge to edge, the camera's strip included (invariant 118). Left at the default, a
            // phone with a camera cut-out laid the cover out BELOW that strip: on the Android 16
            // emulator, 29 Nov 2026, YouTube's own logo showed through above the cover. Every
            // layout keeps 56dp+ of top padding (BlockScreenDesignTest), so nothing of ours lands under the camera.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                CoverWindow.cutoutMode(Build.VERSION.SDK_INT)?.let { mode -> params.layoutInDisplayCutoutMode = mode }
            }
            windowManager.addView(it, params)
            view = it
            // Fits the quote before it is drawn: a frame that would overflow is skipped, the
            // quote steps down, and the next layout is judged again. Registered on every attach,
            // not once at inflation: a listener lives in the window's observer, and the window is
            // new each time this reused view goes up.
            val root = it
            it.viewTreeObserver.addOnPreDrawListener {
                if (fitBudget > 0 &&
                    (BlockScreenRenderer.shrinkNumberOnce(root) || BlockScreenRenderer.shrinkQuoteOnce(root))
                ) {
                    fitBudget--
                    false
                } else {
                    // The first frame that will really be drawn: the pieces start now, not at
                    // attach. Started at attach, a fit that skipped frames (a long quote) or a slow
                    // first layout played most of the entrance before anything was on screen.
                    if (entrancePending && view === root) startEntrance(root)
                    true
                }
            }
            entering = true
        }
        // Re-applied whenever it could have changed, not just on inflate: the view is cached and
        // reused across blocks (and survives in preInflated), so a theme picked between two blocks
        // would otherwise not appear until the service restarted. But an unchanged look repainted
        // identically is pure delay in front of the cover — see [styledView].
        val theme = BlockThemes.current(context)
        val arrangement = BlockArrangement.load(context)
        if (v !== styledView || theme.id != styledThemeId || arrangement != styledArrangement) {
            BlockScreenRenderer.applyTheme(context, v, theme)
            BlockScreenRenderer.applyArrangement(v, layout, arrangement)
            styledView = v
            styledThemeId = theme.id
            styledArrangement = arrangement
        }
        BlockScreenRenderer.showCoach(v, AiCoach.allowed(context))
        // Every lookup below is null-safe: a layout that leaves the number or the quote out is a
        // valid choice (see BlockLayouts), not a broken layout.
        v.findViewById<TextView>(R.id.overlay_title)?.text = title
        v.findViewById<TextView>(R.id.overlay_subtitle)?.text = message
        // Masthead: every dodged open counts as ~3 minutes of life back.
        BlockScreenRenderer.setNumber(
            v, Reclaimed.minutes(AttemptCounter.totalToday(context)), arrangement,
        )
        // Fresh motivation every time a NEW block appears (the view is reused across blocks).
        val quoteView = v.findViewById<TextView>(R.id.overlay_quote)
        if (quoteView != null && (freshBlock || quoteView.text.isNullOrBlank())) {
            val quote = Quotes.random(context)
            quoteView.apply {
                text = quote.text
                // Three things multiply, none of them replace: the quote's own size scales with
                // its length, the layout scales that to its own proportions (Focus wants a
                // quiet line, Editorial a hero), and the owner's Smaller/Larger choice scales
                // that again. So a long quote still shrinks to stay readable whatever the
                // layout and whichever size was picked.
                setTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    Quotes.sizeSpFor(quote.text) *
                        layout.quoteScale *
                        arrangement.factorFor(BlockArrangement.Element.QUOTE),
                )
            }
            v.findViewById<TextView>(R.id.overlay_quote_author)?.apply {
                text = "— ${quote.author}"
                // Brand sweep across the author line, but only where the theme asks for one —
                // on the gradient and light backdrops a second gradient fights the first.
                // The shader must be CLEARED otherwise: the view is reused, so a leftover
                // shader would keep painting the old theme's colours over the new one.
                val end = theme.accentGradientEnd
                paint.shader = if (end == null) null else LinearGradient(
                    0f, 0f, paint.measureText(text.toString()).coerceAtLeast(1f), 0f,
                    theme.accent, end, Shader.TileMode.CLAMP,
                )
            }
        }
        // The sizes above are multiplied together and by the phone's font size; whether the result
        // fits is only known once it is measured. See BlockScreenRenderer.shrinkQuoteOnce.
        fitBudget = MAX_FIT_STEPS
        val iconView = v.findViewById<ImageView>(R.id.overlay_icon)
        // Our own mark must be the launcher icon the user actually picked (icon switcher),
        // not the hardcoded default that stops matching the moment they change it.
        //
        // setImageResource decodes the art synchronously, on the way to the first frame. Skipped
        // only when this exact view is known to be showing this exact mark already — which a page
        // or word block re-raised in the same browser always is, and a repeat app block never is,
        // because that app's own icon was drawn over the mark a moment after the last cover.
        val markRes = AppIcons.current(context).previewRes
        val markOnly = packageName == null
        if (iconView != null && !(markOnly && markedView === v && heldMarkRes == markRes)) {
            iconView.setImageResource(markRes)
            heldMarkRes = markRes
            markedView = if (markOnly) v else null
        }
        if (iconView != null && packageName != null) {
            // The icon can need a PackageManager decode (cache miss) — keep it off the
            // first frame so the cover lands instantly; guard against a torn-down cover.
            handler.post {
                if (view == v) iconLoader(packageName)?.let(iconView::setImageBitmap)
            }
        }
        // Last, once the owner's arrangement has put the pieces in their order and decided which
        // are shown: the fade follows the order they are on screen in.
        if (entering) playEntrance(v, quick = minVisibleMs > 0L)
        true
    } catch (e: Exception) {
        Log.w(TAG, "overlay failed, falling back to activity", e)
        false
    }

    /**
     * Detaches the cover (keeping the view for reuse). Safe to call when nothing is up.
     *
     * A cover still inside its [CoverHold] is taken down when the hold ends instead — unless
     * [now], which is for a person's own tap and for the service going away.
     */
    fun remove(now: Boolean = false) {
        if (view != null) {
            val wait = CoverHold.waitMs(holdUntil, SystemClock.uptimeMillis(), now)
            if (wait > 0L) {
                handler.removeCallbacks(heldRemoval)
                handler.postDelayed(heldRemoval, wait)
                return
            }
        }
        handler.removeCallbacks(heldRemoval)
        holdUntil = 0L
        view?.let {
            settle(it)
            runCatching { windowManager.removeView(it) }
            preInflated = it
        }
        view = null
        counterKey = null
        ownerPkg = null
        why = null
        // Must be cleared too: the Strict-guard safety net checks isAppBlock on its own (no
        // isShowing beside it), so a value left over from the last app block made it a no-op
        // and could strand a "Locked during Strict Mode" cover.
        isAppBlock = false
    }

    /** Set once a cover is attached and its pieces hidden; the first frame the quote fit lets
     *  through starts them ([startEntrance]). Main thread only. */
    private var entrancePending = false

    /** The cover now entering is a notice (see [CoverHold]): its pieces arrive faster. */
    private var entranceQuick = false

    /**
     * **Everything on the block screen fades in, one piece after another** (invariant 133, his words
     * on 16 Dec 2026: "Remove the last effect we made and add a fade in effect to what is on the
     * blocking page the logo and quotes and other", then "Its very hard to see the fade in sometime
     * i think you can work more on it"). The logo or app row, the "Blocked" line, the minutes number
     * and the quote each fade in and rise into place, in the order they stand on screen (his
     * arrangement decides it), then Got it, then Talk to coach. The icon also pops from a little
     * smaller, so the logo arrives visibly.
     *
     * **Hidden here, started on the first real frame** ([startEntrance], from the pre-draw listener).
     * v1.207 started the animations at attach, and two things then ate them unseen: the quote fit,
     * which skips frames while it shrinks a long quote, and a slow first layout. The animations kept
     * time while nothing was drawn, so on those blocks most of the entrance was over before the
     * screen appeared — "sometimes", exactly as he saw it.
     *
     * **The backdrop is not part of it.** What is being covered is covered from the first frame;
     * only the words and buttons on top of it arrive in turn. The window's own short fade
     * (`block_cover_in`) is the backdrop's.
     *
     * Every piece is touchable while it fades — a tap on Got it before it has fully appeared still
     * closes the cover, which is the one thing that button does. A notice ([quick], a cover with a
     * [CoverHold]) stands for under a second, so its pieces come in fast enough to be read.
     *
     * And it always finishes: [entranceDone] puts every piece fully in place if no frame comes, and
     * again shortly after the last piece should have landed. A piece stuck at nothing would be a
     * block screen with no words and no visible way out.
     */
    private fun playEntrance(root: View, quick: Boolean) {
        handler.removeCallbacks(entranceDone)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !android.animation.ValueAnimator.areAnimatorsEnabled()) {
            finishEntrance(root)
            return
        }
        val lift = ENTRANCE_RISE_DP * root.resources.displayMetrics.density
        for (piece in entrancePieces(root)) {
            piece.animate().cancel()
            piece.alpha = 0f
            piece.translationY = lift
        }
        root.findViewById<View>(R.id.overlay_icon)?.apply {
            animate().cancel()
            scaleX = ICON_FROM_SCALE
            scaleY = ICON_FROM_SCALE
        }
        entranceQuick = quick
        entrancePending = true
        // A cover whose first frame never comes must not keep its words hidden when it does draw.
        handler.postDelayed(entranceDone, ENTRANCE_NO_FRAME_MS)
    }

    /** The pieces' animations, from the first frame the cover is really drawn on. */
    private fun startEntrance(root: View) {
        entrancePending = false
        handler.removeCallbacks(entranceDone)
        val first = if (entranceQuick) QUICK_FIRST_MS else ENTRANCE_FIRST_MS
        val stagger = if (entranceQuick) QUICK_STAGGER_MS else ENTRANCE_STAGGER_MS
        val fade = if (entranceQuick) QUICK_FADE_MS else ENTRANCE_FADE_MS
        val icon = root.findViewById<View>(R.id.overlay_icon)
        var iconStarted = false
        var step = 0
        for (piece in entrancePieces(root)) {
            val delay = first + step * stagger
            piece.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delay)
                .setDuration(fade)
                .setInterpolator(ENTRANCE_EASE)
                .start()
            // The icon pops with the piece it sits in.
            val isCard = piece.id == R.id.overlay_card
            if (icon != null && !iconStarted && !isCard && piece.findViewById<View>(R.id.overlay_icon) === icon) {
                popIcon(icon, delay, fade)
                iconStarted = true
            }
            // Only a piece that is shown and named takes a turn. A hidden one costs no wait, and a
            // layout's dividers and spacers (no id) come in together with the piece after them, and so
            // does Monolith's card surface.
            if (piece.visibility == View.VISIBLE && piece.id != View.NO_ID && !isCard) step++
        }
        if (icon != null && !iconStarted) popIcon(icon, first, fade)
        // When the last piece shown should have landed, plus a margin.
        val landed = first + step * stagger + fade
        handler.postDelayed(entranceDone, landed + ENTRANCE_BACKSTOP_MS)
    }

    private fun popIcon(icon: View, delay: Long, duration: Long) {
        icon.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(delay)
            .setDuration(duration)
            .setInterpolator(OvershootInterpolator(ICON_OVERSHOOT))
            .start()
    }

    /**
     * What fades in, in the order it fades: the content stack's children as they stand now (the
     * arrangement reorders them in place), then the buttons under it. Read fresh every time — the
     * view is reused, and the arrangement can change between two blocks.
     */
    private fun entrancePieces(root: View): List<View> {
        val card = root.findViewById<View>(R.id.overlay_card)
        val inStack = if (card is ViewGroup) {
            // Monolith: the label, the card's surface, then the pieces on it one by one — his words
            // (invariant 133) are about the logo, the quote and the rest, not the box around them.
            listOfNotNull(root.findViewById<View>(R.id.el_kicker), card) +
                List(card.childCount, card::getChildAt)
        } else {
            val stack = (root.findViewById<ViewGroup>(R.id.overlay_scroll)?.getChildAt(0) as? ViewGroup)
                ?: BlockArrangement.Element.entries
                    .firstNotNullOfOrNull { root.findViewById<View>(it.id) }?.parent as? ViewGroup
            if (stack == null) emptyList() else List(stack.childCount, stack::getChildAt)
        }
        return inStack + listOfNotNull(
            root.findViewById<View>(R.id.overlay_close),
            root.findViewById<View>(R.id.overlay_coach),
        )
    }

    /** The entrance's backstop: every piece fully in place, now, if its animation has not got it
     *  there. */
    private val entranceDone = Runnable { view?.let { finishEntrance(it) } }

    private fun finishEntrance(root: View) {
        entrancePending = false
        for (piece in entrancePieces(root)) {
            piece.animate().cancel()
            piece.alpha = 1f
            piece.translationY = 0f
        }
        root.findViewById<View>(R.id.overlay_icon)?.apply {
            animate().cancel()
            scaleX = 1f
            scaleY = 1f
        }
    }

    /** Ends the entrance where it was going, so a reused view never starts half-faded. */
    private fun settle(root: View) {
        handler.removeCallbacks(entranceDone)
        finishEntrance(root)
    }

    /** Inflates the cover and wires its Close and "Talk to coach" buttons (not yet attached). */
    private fun newView(onClose: () -> Unit, onCoach: () -> Unit): View =
        LayoutInflater.from(context).inflate(BlockLayouts.current(context).layoutRes, null).also {
            heldLayoutRes = BlockLayouts.current(context).layoutRes
            it.findViewById<Button>(R.id.overlay_close)?.setOnClickListener { onClose() }
            it.findViewById<View>(R.id.overlay_coach)?.setOnClickListener { onCoach() }
            // Lines of even length instead of one long line and an orphaned word.
            it.findViewById<TextView>(R.id.overlay_quote)?.apply {
                breakStrategy = android.text.Layout.BREAK_STRATEGY_BALANCED
                hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            }

            // The icon in its circle, shared with the picker's preview (invariant 118).
            BlockScreenRenderer.prepareIcon(context, it)
        }

    private companion object {
        const val TAG = "AppBlocker"

        /** How far each piece rises as it fades in (invariant 133). v1.207's 8 dp was hard to see. */
        const val ENTRANCE_RISE_DP = 20f

        /** When the first piece starts, counted from the first drawn frame: once the backdrop's own
         *  120 ms fade is done, so the empty backdrop is seen first and the pieces visibly arrive. */
        const val ENTRANCE_FIRST_MS = 120L

        /** The gap between one piece starting and the next. */
        const val ENTRANCE_STAGGER_MS = 100L

        /** How long each piece takes. v1.207's 300 ms, front-loaded, was mostly over in 100 ms. */
        const val ENTRANCE_FADE_MS = 520L

        /** A notice ([CoverHold], under a second on screen): fast enough for the title to be read. */
        const val QUICK_FIRST_MS = 0L
        const val QUICK_STAGGER_MS = 40L
        const val QUICK_FADE_MS = 260L

        /** The icon starts this much smaller and pops to full size, overshooting a touch. */
        const val ICON_FROM_SCALE = 0.8f
        const val ICON_OVERSHOOT = 1.6f

        /** How long after the last piece should have landed the backstop finishes it regardless. */
        const val ENTRANCE_BACKSTOP_MS = 250L

        /** If no frame has come this long after attach, the pieces are put in place regardless. */
        const val ENTRANCE_NO_FRAME_MS = 1_500L

        /** Slow in, slow out: the fade spends its time where it can be seen, and the rise settles
         *  softly. Stateless, so one instance serves every piece. */
        val ENTRANCE_EASE = PathInterpolator(0.4f, 0f, 0.2f, 1f)

        /** 0.92^24 is about a seventh: enough to bring any quote down to its floor. */
        const val MAX_FIT_STEPS = 24
    }
}

/**
 * **A notice gets its moment on screen.**
 *
 * Some covers are not a wall but a notice: the off-switch guard, Google's news feed, the Ultra
 * battery saver's ways in. They go up, the phone is sent HOME, and the launcher's own window event
 * took the cover down again a fraction of a second later — too short to read, and cut rather than
 * faded. His words, 9 Nov 2026: "it blocks a real thing … but then it flash in an unprofessional
 * way". So a notice stays [NOTICE_MS] before anything but a tap may remove it, and the window
 * fades. The longest it can stand is unchanged: each of those covers already had a safety net at
 * 1.5 s, which is past the hold and therefore still removes at once.
 */
internal object CoverHold {

    /** Long enough to read a title; shorter than every notice's own safety net. */
    const val NOTICE_MS = 900L

    /**
     * How long a removal asked for at [nowMs] must wait; 0 means remove now. Never longer than
     * [NOTICE_MS], whatever the clocks say: a hold may delay a removal, never prevent one.
     */
    fun waitMs(holdUntilMs: Long, nowMs: Long, force: Boolean): Long =
        if (force || holdUntilMs <= 0L) 0L else (holdUntilMs - nowMs).coerceIn(0L, NOTICE_MS)
}

/**
 * **The cover reaches the top edge** (invariant 118). Pure, so the choice is tested rather than
 * trusted: ALWAYS where it exists (Android 11+), SHORT_EDGES on Android 9-10 (the cut-out is on a
 * short edge in portrait), nothing before 9, which has no cut-out API at all.
 */
internal object CoverWindow {
    fun cutoutMode(sdk: Int): Int? = when {
        sdk >= 30 -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        sdk >= 28 -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        else -> null
    }
}
