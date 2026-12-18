package com.appblocker

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the design-system invariants for First-Time Setup and Home Banners:
 * - No sub-16sp typography styles (`bodySmall`, `labelMedium`, `labelSmall`)
 * - No hardcoded dark-only amber/maroon banner fills (`0xFF3A2A12`, `0xFF3A1520`)
 * - No harsh `colorScheme.error` in the wizard
 * - Uses shared theme tokens (`appStatusColors`, `pageWidth`, `animationsEnabled`)
 */
class OnboardingUiTest {

    private fun readUi(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/appblocker/ui/$name"),
            File("app/src/main/java/com/appblocker/ui/$name"),
        )
        return candidates.first { it.exists() }.readText()
    }

    @Test
    fun onboardingAndGuideAndBannersKeepAllTextAtLeast16sp() {
        val files = listOf("OnboardingScreen.kt", "SetupGuide.kt", "HomeBanners.kt")
        val smallStyles = listOf("typography.bodySmall", "typography.labelMedium", "typography.labelSmall")
        for (file in files) {
            val src = readUi(file)
            for (style in smallStyles) {
                assertFalse("$file must not use $style (below 16sp)", src.contains(style))
            }
        }
    }

    @Test
    fun homeBannersUseThemeAwareStatusColorsInsteadOfDarkOnlyHex() {
        val banners = readUi("HomeBanners.kt")
        assertFalse("SetupBanner/UpdatePausedBanner must not hardcode dark brown 0xFF3A2A12", banners.contains("0xFF3A2A12"))
        assertFalse("StoppedBanner must not hardcode dark maroon 0xFF3A1520", banners.contains("0xFF3A1520"))
        assertTrue("HomeBanners must read appStatusColors()", banners.contains("appStatusColors()"))
    }

    @Test
    fun onboardingUsesSharedTokensAndRespectsReduceMotionAndTabletWidth() {
        val onboarding = readUi("OnboardingScreen.kt")
        assertFalse("OnboardingScreen must not hardcode dark brown 0xFF3A2A12", onboarding.contains("0xFF3A2A12"))
        assertFalse("OnboardingScreen must not use harsh colorScheme.error", onboarding.contains("colorScheme.error"))
        assertTrue("OnboardingScreen must cap width with pageWidth()", onboarding.contains("pageWidth()"))
        assertTrue("OnboardingScreen must respect animationsEnabled()", onboarding.contains("animationsEnabled()"))
        assertTrue("OnboardingScreen must use appStatusColors()", onboarding.contains("appStatusColors()"))
    }
}
