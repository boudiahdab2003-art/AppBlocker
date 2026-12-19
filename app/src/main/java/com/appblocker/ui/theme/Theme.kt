package com.appblocker.ui.theme

import android.animation.ValueAnimator
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2D7FF9),        // bright blue accent (AppBlock-style)
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF15233F),
    onPrimaryContainer = Color(0xFFCFE0FF),
    background = Color(0xFF0A0E18),      // near-black navy
    onBackground = Color(0xFFECEFF4),
    surface = Color(0xFF181B22),
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = Color(0xFF20242E),
    onSurfaceVariant = Color(0xFFB9C2D0),  // brighter secondary text for clarity
    outline = Color(0xFF2A2F3A),
    // The clock's AM / PM switch is the one thing that uses these; left out, it was Material's red.
    tertiaryContainer = Color(0xFF1E3A6E),
    onTertiaryContainer = Color(0xFFCFE0FF),
)

// Same brand blue, light surfaces. Keeps the accent gradient (Gradients.kt) identical, so
// white-on-accent content stays correct; only the plain surfaces/text flip.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2D7FF9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE8FF),
    onPrimaryContainer = Color(0xFF0A2A5E),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF11151D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF11151D),
    surfaceVariant = Color(0xFFEBEFF6),
    onSurfaceVariant = Color(0xFF515B6B),
    outline = Color(0xFFD4DBE6),
    tertiaryContainer = Color(0xFFC4D9FF),
    onTertiaryContainer = Color(0xFF0A2A5E),
)

/** True when the app is showing its dark theme — read by [appBackground] and any other
 *  code that must pick a light/dark variant of a hardcoded (non-colorScheme) value. */
val LocalAppDark = staticCompositionLocalOf { true }

/** Carries the current theme mode ("system"/"light"/"dark") + a setter down the tree so the
 *  Appearance picker in Profile can change it live. Provided in MainActivity. */
class ThemeController(val mode: String, val onChange: (String) -> Unit)

val LocalThemeController = staticCompositionLocalOf<ThemeController> {
    error("No ThemeController provided")
}

/**
 * Bigger, bolder, clearer type than the Material defaults — headings are Bold, body text
 * is larger and Medium-weight, labels are SemiBold. Every screen reads from these styles.
 */
private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold),
    headlineSmall = TextStyle(fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun AppBlockerTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppDark provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            content = content,
        )
    }
}

/**
 * Meaningful semantic accents that stay legible in both light and dark mode:
 * - [positive]: protections actively holding for you (calm emerald)
 * - [warm]: gentle, non-punishing backup or calm caution (warm amber-bronze — never harsh error red)
 * - [violet]: calm locked-duration badges matching the Strict/Locks indigo-violet family
 * - [alert]: critical "blocking has stopped" notice that stays legible in both light and dark mode
 */
data class AppStatusColors(
    val positive: Color,
    val positiveContainer: Color,
    val warm: Color,
    val warmContainer: Color,
    val warmBorder: Color,
    val violet: Color,
    val violetContainer: Color,
    val alert: Color,
    val alertContainer: Color,
    val alertBorder: Color,
)

private val DarkStatusColors = AppStatusColors(
    positive = Color(0xFF34D399),
    positiveContainer = Color(0x2434D399),
    warm = Color(0xFFF5B041),
    warmContainer = Color(0x1AF5B041),
    warmBorder = Color(0x47F5B041),
    violet = Color(0xFFC4B5FD),
    violetContainer = Color(0x2E7C5CFF),
    alert = Color(0xFFFF6B81),
    alertContainer = Color(0x26FF5A6E),
    alertBorder = Color(0x5CFF5A6E),
)

private val LightStatusColors = AppStatusColors(
    positive = Color(0xFF0E8A44),
    positiveContainer = Color(0x1C12A150),
    warm = Color(0xFF9A5508),
    warmContainer = Color(0xFFFFF7EB),
    warmBorder = Color(0xFFEDD1A7),
    violet = Color(0xFF5B21B6),
    violetContainer = Color(0xFFEFEAFE),
    alert = Color(0xFFBE123C),
    alertContainer = Color(0xFFFFF1F2),
    alertBorder = Color(0xFFFECDD3),
)

/** Status and calm-support accents for the active light/dark theme. */
@Composable
fun appStatusColors(): AppStatusColors =
    if (LocalAppDark.current) DarkStatusColors else LightStatusColors

/**
 * Whether the phone has animations switched on (respects "Remove animations" in Accessibility /
 * Developer options). Mirrors [com.appblocker.ui.BreathingRingsView].
 */
@Composable
fun animationsEnabled(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        return ValueAnimator.areAnimatorsEnabled()
    }
    val resolver = LocalContext.current.contentResolver
    return runCatching {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)
}
