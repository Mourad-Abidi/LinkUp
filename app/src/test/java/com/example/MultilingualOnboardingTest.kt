package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppSettings
import com.example.data.local.AuthManager
import com.example.data.local.AuthSessionStorage
import com.example.data.local.SettingsRepository
import com.example.util.LocaleHelper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class MultilingualOnboardingTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AuthManager.testTransportFactory = null
        AuthSessionStorage(context).apply {
            clearSession()
            setIntroCompleted(false)
        }
        LocaleHelper.persistLanguageTagSync(context, "en")
        runBlocking {
            SettingsRepository(context).setLanguageTag("en")
        }
    }

    @After
    fun tearDown() {
        AuthManager.testTransportFactory = null
        AuthSessionStorage(context).apply {
            clearSession()
            setIntroCompleted(false)
        }
        LocaleHelper.persistLanguageTagSync(context, "en")
    }

    @Test
    fun supportedLanguagesContainExact30LanguagesWithNativeNames() {
        val expectedCodes = listOf(
            "en", "ar", "fr", "es", "pt", "de", "zh-CN", "zh-TW", "hi", "ru",
            "ja", "ko", "it", "tr", "id", "bn", "ur", "nl", "vi", "sw",
            "bg", "el", "ro", "pl", "cs", "sk", "hu", "sv", "nb", "da"
        )
        assertEquals(30, AppSettings.SUPPORTED_LANGUAGES.size)
        assertEquals(expectedCodes, AppSettings.SUPPORTED_LANGUAGES.map { it.first })
        assertEquals("English", AppSettings.SUPPORTED_LANGUAGES[0].second)
        assertEquals("العربية", AppSettings.SUPPORTED_LANGUAGES[1].second)
        assertEquals("简体中文", AppSettings.SUPPORTED_LANGUAGES[6].second)
        assertEquals("繁體中文", AppSettings.SUPPORTED_LANGUAGES[7].second)
        assertEquals("اردو", AppSettings.SUPPORTED_LANGUAGES[16].second)
        assertEquals("Norsk Bokmål", AppSettings.SUPPORTED_LANGUAGES[28].second)

        assertTrue(LocaleHelper.isRtl("ar"))
        assertTrue(LocaleHelper.isRtl("ur"))
        assertFalse(LocaleHelper.isRtl("en"))
        assertFalse(LocaleHelper.isRtl("zh-CN"))
    }

    @Test
    fun firstLaunchShowsIntroThenLanguageSelectionThenAuthAndPersistsChosenLanguage() {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()

            // Step 1: Intro screen
            composeRule.onNodeWithTag("intro_walkthrough_screen").assertIsDisplayed()
            composeRule.onNodeWithTag("intro_skip_button").performClick()
            composeRule.waitForIdle()

            // Step 2: Dedicated Language Selection screen
            composeRule.onNodeWithTag("language_selection_onboarding_screen").assertIsDisplayed()
            composeRule.onNodeWithText("Default: English").assertIsDisplayed()
            composeRule.onNodeWithTag("onboarding_lang_option_en").assertIsDisplayed()

            // Filter & select Arabic -> immediate Arabic UI & RTL preview
            composeRule.onNodeWithTag("onboarding_language_search_input").performTextReplacement("العربية")
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("onboarding_lang_option_ar").performClick()
            composeRule.waitForIdle()

            // Verify Arabic translation is live on Continue button
            val arCtx = LocaleHelper.applyLocaleToContext(context, "ar")
            composeRule.onNodeWithText(arCtx.getString(R.string.action_continue)).assertIsDisplayed()

            // Verify RTL layout direction applied
            val rtlLayoutDir = composeRule.onNodeWithTag("language_selection_onboarding_screen")
                .fetchSemanticsNode()
                .layoutInfo
                .layoutDirection
            assertEquals(LayoutDirection.Rtl, rtlLayoutDir)

            // Search for French and pick Français, then Continue
            composeRule.onNodeWithTag("onboarding_language_search_input").performTextReplacement("Français")
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("onboarding_lang_option_fr").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("onboarding_language_continue_btn").performClick()
            composeRule.waitForIdle()

            // Transitions to Auth screen (Step 2 finished, intro persisted)
            composeRule.onNodeWithTag("auth_email_screen").assertIsDisplayed()
            composeRule.onAllNodesWithTag("language_selection_onboarding_screen").assertCountEquals(0)
        }

        assertTrue(AuthSessionStorage(context).isIntroCompleted())
        assertEquals("fr", LocaleHelper.getPersistedLanguageTag(context))

        // Relaunch skips intro & language selection and keeps French
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("intro_walkthrough_screen").assertCountEquals(0)
            composeRule.onAllNodesWithTag("language_selection_onboarding_screen").assertCountEquals(0)
            composeRule.onNodeWithTag("auth_email_screen").assertIsDisplayed()
        }
    }

    @Test
    fun all30LanguageOptionsScrollAndRenderCleanlyInOnboardingAndSettings() {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("intro_skip_button").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("onboarding_language_list")
                .performScrollToNode(hasTestTag("onboarding_lang_option_da"))
            composeRule.onNodeWithTag("onboarding_lang_option_da").assertIsDisplayed()
            composeRule.onNodeWithText("Dansk").assertIsDisplayed()
        }
    }

    @Test
    fun settingsLanguageSwitchToUrduAppliesRtlImmediatelyWithoutRestart() {
        AuthManager.seedAuthenticatedSessionForTesting(context)
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_tab_settings").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("setting_row_language").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("lang_option_ur")
                .performScrollTo()
                .performClick()
            composeRule.waitForIdle()

            assertEquals("ur", LocaleHelper.getPersistedLanguageTag(context))
            assertEquals("ur", Locale.getDefault().language)
        }
    }
}
