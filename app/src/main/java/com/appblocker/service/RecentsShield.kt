package com.appblocker.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/**
 * **The panels laid over blocked apps' pictures in Recents** — invariant 126, [RecentsScreen].
 *
 * ⚠️ **An accessibility overlay, not the cover's window type, and that is the point.** The panels
 * are opaque and must not take touches: the card under one can still be swiped away, which is how
 * the picture really leaves, or opened, where the cover takes over. Android 12 and later drop a touch
 * that passes through an *ordinary* overlay window this opaque (untrusted-touch occlusion), so a
 * `TYPE_APPLICATION_OVERLAY` panel would have frozen the cards under it. An accessibility service's
 * own overlay is trusted: touches go through it to the launcher.
 *
 * Laid out in screen pixels, the units `getBoundsInScreen` reads the cards in: no inset fitting, and
 * allowed into the cut-out ([CoverWindow.cutoutMode]), so nothing shifts a panel off its card.
 *
 * Main thread only, like every window this service draws.
 */
internal class RecentsShield(
    private val service: AccessibilityService,
    /** The words on a panel, in the app's language — read when a panel is made. */
    private val label: () -> String,
) {
    private val wm by lazy { service.getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private val views = mutableListOf<View>()
    private var shown: List<RecentsScreen.Box> = emptyList()

    /** Whether any panel is up. */
    val isShowing: Boolean get() = views.isNotEmpty()

    /**
     * Puts one panel over each of [patches]. The panels already up are **moved**, and only the
     * difference is added or taken away: scrolling changes how many cards are in sight all the time,
     * and taking every panel down to put one more up showed every picture for a moment each time.
     */
    fun show(patches: List<RecentsScreen.Box>) {
        if (patches.isEmpty()) return remove()
        if (patches == shown && views.size == patches.size) return
        while (views.size > patches.size) {
            val v = views.removeAt(views.size - 1)
            runCatching { wm.removeViewImmediate(v) }
        }
        for ((i, p) in patches.withIndex()) {
            if (i < views.size) {
                runCatching { wm.updateViewLayout(views[i], params(p)) }
            } else {
                val v = panel()
                if (runCatching { wm.addView(v, params(p)) }.isSuccess) views += v
            }
        }
        shown = patches
    }

    /** Takes every panel down at once. Safe to call when none is up. */
    fun remove() {
        views.forEach { v -> runCatching { wm.removeViewImmediate(v) } }
        views.clear()
        shown = emptyList()
    }

    private fun params(p: RecentsScreen.Box) = WindowManager.LayoutParams(
        p.width,
        p.height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = p.left
        y = p.top
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        CoverWindow.cutoutMode(Build.VERSION.SDK_INT)?.let { layoutInDisplayCutoutMode = it }
        title = "AppBlocker: hidden picture"
    }

    private fun panel(): View {
        val dp = service.resources.displayMetrics.density
        return FrameLayout(service).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            background = GradientDrawable().apply {
                setColor(PANEL_COLOR)
                cornerRadius = CORNER_DP * dp
            }
            addView(
                TextView(service).apply {
                    text = label()
                    setTextColor(TEXT_COLOR)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    val pad = (12 * dp).toInt()
                    setPadding(pad, pad, pad, pad)
                },
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                ),
            )
        }
    }

    private companion object {
        /** Opaque: a panel that lets the picture through hides nothing. */
        const val PANEL_COLOR = 0xFF1F2124.toInt()
        const val TEXT_COLOR = 0xFFB8BCC2.toInt()
        /** Close to the rounding of HyperOS's cards, so a panel reads as the card, not a sticker. */
        const val CORNER_DP = 16f
    }
}
