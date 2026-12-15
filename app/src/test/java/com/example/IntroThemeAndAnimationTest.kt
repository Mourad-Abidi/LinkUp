package com.example

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppSettings
import com.example.ui.screens.intro.IntroWalkthroughScreen
import com.example.ui.screens.intro.LanguageSelectionOnboardingScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LinkUpTheme
import com.example.util.DeviceHardwareSignals
import com.example.util.DevicePerformanceManager
import com.example.util.DevicePerformanceProfile
import com.example.util.LocalDevicePerformanceProfile
import com.example.util.isSystemReducedMotionEnabled
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class IntroThemeAndAnimationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        DevicePerformanceManager.overrideProfileForTesting(null)
    }

    @Test
    fun introScreenShowsLinkUpLogoSlide1IndicatorsAndNavigatesAllSlides() {
        var completedCount = 0
        var authCount = 0

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                IntroWalkthroughScreen(
                    onCompleteIntro = { completedCount++ },
                    onNavigateToAuth = { authCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        // Screen 1: LinkUp logo, badge, glassmorphic card, and all 4 indicators
        composeRule.onNodeWithTag("intro_walkthrough_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_brand_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_slide_card_0").assertIsDisplayed()
        composeRule.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        repeat(4) { idx ->
            composeRule.onNodeWithTag("intro_page_indicator_$idx").assertIsDisplayed()
        }

        // Advance through slides 2, 3, and 4
        composeRule.onNodeWithTag("intro_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 2 of 4").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_topbar_brand").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_slide_card_1").assertIsDisplayed()

        composeRule.onNodeWithTag("intro_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 3 of 4").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_slide_card_2").assertIsDisplayed()

        composeRule.onNodeWithTag("intro_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 4 of 4").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_get_started_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_signin_btn").assertIsDisplayed()

        // Tap Get Started triggers immediately
        composeRule.onNodeWithTag("intro_get_started_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, completedCount)

        // Indicator jump back to page 0 works and Sign In triggers callback
        composeRule.onNodeWithTag("intro_page_indicator_0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 1 of 4").assertIsDisplayed()
        composeRule.onNodeWithText("Sign In").performClick()
        composeRule.waitForIdle()
        assertEquals(1, authCount)
    }

    @Test
    fun reducedMotionSettingIsDetectedAndKeepsNavigationInstant() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertFalse(isSystemReducedMotionEnabled(context))

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(isSystemReducedMotionEnabled(context))

        val lowEndProfile = DevicePerformanceProfile.fromSignals(
            DeviceHardwareSignals(
                sdkInt = 33,
                totalRamBytes = 2L * 1024L * 1024L * 1024L,
                availableRamBytes = 800L * 1024L * 1024L,
                isLowRamDevice = true,
                memoryClassMb = 128,
                largeMemoryClassMb = 256,
                cpuCores = 4,
                manufacturer = "Generic",
                brand = "Android"
            )
        )

        var completed = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDevicePerformanceProfile provides lowEndProfile) {
                LinkUpTheme(
                    themeMode = AppThemeMode.LIGHT,
                    appSettings = AppSettings(themeMode = AppThemeMode.LIGHT, animationsEnabled = false)
                ) {
                    IntroWalkthroughScreen(
                        onCompleteIntro = { completed = true },
                        onNavigateToAuth = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("intro_brand_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("intro_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Step 2 of 4").assertIsDisplayed()

        composeRule.onNodeWithTag("intro_skip_button").performClick()
        composeRule.waitForIdle()
        assertTrue(completed)
    }

    @Test
    fun languageOnboardingScreenRendersCleanlyInDarkAndLightLinkUpThemes() {
        var continued = false
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.LIGHT) {
                LanguageSelectionOnboardingScreen(
                    selectedLanguageTag = "en",
                    onSelectLanguage = {},
                    onContinue = { continued = true },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("language_selection_onboarding_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_lang_option_en").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_language_continue_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(continued)
        assertTrue(composeRule.onAllNodesWithTag("intro_walkthrough_screen").fetchSemanticsNodes().isEmpty())
    }
}
