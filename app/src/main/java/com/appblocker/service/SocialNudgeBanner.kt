package com.appblocker.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.appblocker.data.SocialNudge

/**
 * **The time check-in card** (invariant 134, [SocialNudge]): slides in at the top of the screen over
 * the app he is in, says how long he has been on social media, and slides away by itself.
 *
 * ⚠️ **It must never be in the way, and that decides the window.** An accessibility overlay that
 * cannot be touched: every tap goes through to the app under it. An ordinary overlay window would
 * not do — Android 12 and later drop a touch that passes through another app's opaque overlay
 * (untrusted-touch occlusion), so the strip under a `TYPE_APPLICATION_OVERLAY` card would go dead
 * for five seconds. An accessibility service's own overlay is trusted, as [RecentsShield] found.
 *
 * And it sits ABOVE the block cover in Android's stacking, so the watcher takes it down the moment a
 * cover goes up, and never raises one over a cover.
 *
 * The look, his ask ("I want a great design"): a deep navy card with soft rounded corners and a
 * shadow, the app's own icon in a ring of AppBlocker's blue-violet, a small caps label, the minutes
 * in large type, and a thin bar along the bottom that runs down the five seconds it stays.
 *
 * Main thread only, like every window this service draws.
 */
internal class SocialNudgeBanner(private val service: AccessibilityService) {

    private val wm by lazy { service.getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private val handler = Handler(Looper.getMainLooper())
    private var root: View? = null

    /** Whether a card is up. */
    val isShowing: Boolean get() = root != null

    /** Shows one card, replacing any still up. A window that cannot be added shows nothing. */
    fun show(kicker: String, title: String, subtitle: String, icon: Bitmap?, fallbackIconRes: Int) {
        remove()
        val parts = build(kicker, title, subtitle, icon, fallbackIconRes)
        if (runCatching { wm.addView(parts.root, params()) }.isFailure) return
        root = parts.root

        val dp = service.resources.displayMetrics.density
        parts.card.apply {
            alpha = 0f
            translationY = -IN_TRAVEL_DP * dp
            scaleX = IN_SCALE
            scaleY = IN_SCALE
            animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(IN_MS).setInterpolator(OvershootInterpolator(0.9f)).start()
        }
        // The countdown: the bar empties toward its start edge over the time the card stays.
        parts.bar.apply {
            post { pivotX = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) width.toFloat() else 0f }
            animate().scaleX(0f).setStartDelay(IN_MS)
                .setDuration(SocialNudge.SHOW_MS - IN_MS).setInterpolator(LinearInterpolator()).start()
        }
        handler.postDelayed(hide, SocialNudge.SHOW_MS)
        // Whatever happens to the exit animation, the window goes.
        handler.postDelayed(removeNow, SocialNudge.SHOW_MS + OUT_MS + BACKSTOP_MS)
    }

    /** Takes the card down at once. Safe to call when none is up. */
    fun remove() {
        handler.removeCallbacks(hide)
        handler.removeCallbacks(removeNow)
        root?.let { runCatching { wm.removeViewImmediate(it) } }
        root = null
    }

    private val removeNow = Runnable { remove() }

    private val hide = Runnable {
        val v = root ?: return@Runnable
        val card = (v as? ViewGroup)?.getChildAt(0) ?: return@Runnable remove()
        val dp = service.resources.displayMetrics.density
        card.animate().cancel()
        card.animate().alpha(0f).translationY(-OUT_TRAVEL_DP * dp).scaleX(IN_SCALE).scaleY(IN_SCALE)
            .setStartDelay(0L).setDuration(OUT_MS).setInterpolator(AccelerateInterpolator(1.5f))
            // Only this card's window: a newer card may have replaced it while this one left.
            .withEndAction { if (root === v) remove() }
            .start()
    }

    private fun params() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP
        // From the very top: the card sits below the status bar by its own padding, which leaves it
        // room to slide in from above without being cut off at the window's edge.
        y = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        CoverWindow.cutoutMode(Build.VERSION.SDK_INT)?.let { layoutInDisplayCutoutMode = it }
        title = "AppBlocker: time check-in"
    }

    private class Parts(val root: View, val card: View, val bar: View)

    private fun build(kicker: String, title: String, subtitle: String, icon: Bitmap?, fallbackIconRes: Int): Parts {
        val res = service.resources
        val dp = res.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()

        val bar = View(service).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(ACCENT_START, ACCENT_END),
            ).apply { cornerRadius = 2f * dp }
        }
        val track = FrameLayout(service).apply {
            background = GradientDrawable().apply {
                setColor(TRACK)
                cornerRadius = 2f * dp
            }
            addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        val ring = FrameLayout(service).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(ACCENT_START, ACCENT_END),
            ).apply { shape = GradientDrawable.OVAL }
            addView(
                ImageView(service).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(ICON_BG)
                    }
                    // A round crop, whatever shape the app's own icon is.
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setOval(0, 0, view.width, view.height)
                        }
                    }
                    clipToOutline = true
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    if (icon != null) setImageBitmap(icon) else setImageResource(fallbackIconRes)
                },
                FrameLayout.LayoutParams(px(ICON_DP), px(ICON_DP), Gravity.CENTER),
            )
        }

        val words = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(kicker, 11f, KICKER, bold = true).apply {
                letterSpacing = 0.12f
                isAllCaps = true
            })
            addView(text(title, 17f, Color.WHITE, medium = true).apply {
                maxLines = 2
                setPadding(0, px(2f), 0, 0)
            })
            addView(text(subtitle, 13.5f, SUBTITLE).apply {
                maxLines = 2
                setPadding(0, px(1f), 0, 0)
            })
        }

        val row = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ring, LinearLayout.LayoutParams(px(RING_DP), px(RING_DP)))
            addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = px(14f)
            })
        }

        val card = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(CARD)
                cornerRadius = CORNER_DP * dp
                setStroke(px(1f).coerceAtLeast(1), STROKE)
            }
            elevation = 14f * dp
            setPadding(px(16f), px(14f), px(16f), px(14f))
            addView(row)
            addView(track, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(3f)).apply {
                topMargin = px(14f)
            })
        }

        val statusBar = res.getIdentifier("status_bar_height", "dimen", "android")
            .takeIf { it != 0 }?.let { res.getDimensionPixelSize(it) } ?: px(24f)
        val frame = FrameLayout(service).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            clipChildren = false
            clipToPadding = false
            // Room for the shadow on every side, and the status bar above.
            setPadding(px(12f), statusBar + px(8f), px(12f), px(20f))
            addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        return Parts(frame, card, bar)
    }

    private fun text(s: String, sp: Float, color: Int, bold: Boolean = false, medium: Boolean = false) =
        TextView(service).apply {
            text = s
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            ellipsize = TextUtils.TruncateAt.END
            typeface = when {
                bold -> Typeface.create("sans-serif", Typeface.BOLD)
                medium -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                else -> Typeface.create("sans-serif", Typeface.NORMAL)
            }
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }

    private companion object {
        // AppBlocker's own accent, as everywhere else (ui/theme/Gradients.kt).
        const val ACCENT_START = 0xFF2E7BFF.toInt()
        const val ACCENT_END = 0xFF7C5CFF.toInt()
        /** Deep navy, nearly opaque: reads the same over a white feed and a black video. */
        const val CARD = 0xF516192A.toInt()
        const val STROKE = 0x26FFFFFF
        const val TRACK = 0x1FFFFFFF
        const val ICON_BG = 0xFF222633.toInt()
        const val KICKER = 0xFF9DB6FF.toInt()
        const val SUBTITLE = 0xFFB4BCC8.toInt()

        const val CORNER_DP = 24f
        const val RING_DP = 50f
        const val ICON_DP = 44f

        const val IN_MS = 420L
        const val OUT_MS = 260L
        const val BACKSTOP_MS = 400L
        const val IN_TRAVEL_DP = 28f
        const val OUT_TRAVEL_DP = 20f
        const val IN_SCALE = 0.96f
    }
}
