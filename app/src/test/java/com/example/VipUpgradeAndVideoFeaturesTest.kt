package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.VaultManager
import com.example.data.video.VideoCastState
import com.example.data.video.VideoCategory
import com.example.data.video.VideoItem
import com.example.data.video.VideoLibraryStore
import com.example.data.video.VideoPlaybackState
import com.example.ui.screens.premium.LinkUpSubscriptionPage
import com.example.ui.screens.premium.VipCrownBadge
import com.example.ui.screens.premium.VipGoldPrimaryButton
import com.example.ui.screens.premium.VipStatusIndicatorPill
import com.example.ui.screens.videos.EnhancedCastRemoteDialog
import com.example.ui.screens.videos.SharedVideoPlayerScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LinkUpTheme
import com.example.video.VideoPlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performScrollTo

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class VipUpgradeAndVideoFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var vaultManager: VaultManager

    private val sampleVideo = VideoItem(
        normalizedPath = "/storage/emulated/0/movies/sample_clip.mp4",
        path = "/storage/emulated/0/Movies/sample_clip.mp4",
        contentUriString = null,
        name = "sample_clip.mp4",
        title = "Sample Clip",
        durationMs = 120_000L,
        sizeBytes = 10_000_000L,
        modifiedTime = 1_760_000_000_000L,
        mimeType = "video/mp4",
        extension = "mp4",
        width = 1920,
        height = 1080,
        folderName = "Movies",
        category = VideoCategory.VIDEOS
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("linkup_vault_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("linkup_widget_theme", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("linkup_secure_auth_session", Context.MODE_PRIVATE).edit().clear().commit()
        vaultManager = VaultManager(context)
    }

    @Test
    fun subscriptionPageShowsBackgroundPlaybackVideoCastingAndLiveGoldenTheme() {
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.GOLDEN) {
                LinkUpSubscriptionPage(
                    vaultManager = vaultManager,
                    onBack = {}
                )
            }
        }

        val list = composeRule.onNodeWithTag("vip_subscription_list")
        list.performScrollToNode(hasText("Additional VIP Benefits", substring = false))
        composeRule.onNodeWithText("Background Video Playback", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Video Casting to TV", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Golden VIP Theme", useUnmergedTree = true).performScrollTo().assertIsDisplayed()

        // Ensure outdated COMING SOON label is gone
        val comingSoonCount = composeRule.onAllNodesWithText("COMING SOON", ignoreCase = true)
            .fetchSemanticsNodes().size
        assertEquals(0, comingSoonCount)
    }

    @Test
    fun nonVipUserSeesVipPreviewForCastAndBackgroundPlaybackInVideoPlayer() {
        var openPremiumCount = 0
        var audioOnlyToggled = false
        var backgroundCalled = false

        val pbState = VideoPlaybackState(
            currentVideo = sampleVideo,
            isPlayerOpen = true,
            isPlaying = false,
            controlsVisible = true,
            durationMs = 120_000L,
            positionMs = 15_000L
        )

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                SharedVideoPlayerScreen(
                    playbackState = pbState,
                    castState = VideoCastState(isCastFrameworkAvailable = true),
                    exoPlayerProvider = { null },
                    onBackWithoutBackground = {},
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSeekBy = {},
                    onVolumeChange = {},
                    onToggleMute = {},
                    onSpeedChange = {},
                    onToggleFullscreen = {},
                    onToggleControls = {},
                    onInteractionKeepAlive = {},
                    onSelectSubtitle = {},
                    onStartCastDiscovery = {},
                    onStopCastDiscovery = {},
                    onRefreshCastDevices = {},
                    onSelectCastDevice = {},
                    onToggleCastPlayPause = {},
                    onSeekCast = {},
                    onDisconnectCast = {},
                    onPlayInBackground = { backgroundCalled = true },
                    onToggleAudioOnlyMode = { audioOnlyToggled = true },
                    onSelectQueueVideo = {},
                    onStartFromBeginning = {},
                    onAssignCategory = { _, _ -> },
                    onShareVideo = {},
                    isVipActive = false,
                    onOpenPremium = { openPremiumCount++ }
                )
            }
        }

        // Cast button opens VIP Cast preview dialog
        composeRule.onNodeWithTag("video_player_cast_button").performClick()
        composeRule.onNodeWithTag("vip_cast_preview_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("vip_cast_preview_upgrade_cta").performClick()
        assertEquals(1, openPremiumCount)

        // Screen-off button opens VIP Background preview dialog without enabling audio-only
        composeRule.onNodeWithTag("video_player_audio_only_button").performClick()
        composeRule.onNodeWithTag("vip_background_preview_dialog").assertIsDisplayed()
        assertFalse(audioOnlyToggled)
        assertFalse(backgroundCalled)
    }

    @Test
    fun nonVipCastDialogShowsPreviewAndDoesNotStartDiscovery() {
        var discoveryStarted = false
        var upgradeClicked = false

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.BLACK) {
                EnhancedCastRemoteDialog(
                    castState = VideoCastState(isCastFrameworkAvailable = true),
                    currentVideo = sampleVideo,
                    onStartDiscovery = { discoveryStarted = true },
                    onStopDiscovery = {},
                    onRefreshDevices = {},
                    onSelectDevice = {},
                    onReconnectLastDevice = {},
                    onToggleCastPlayPause = {},
                    onSeekCast = {},
                    onCastVolumeChange = {},
                    onToggleCastMute = {},
                    onToggleCastSubtitles = {},
                    onDisconnect = {},
                    onDismiss = {},
                    isVipActive = false,
                    onOpenPremium = { upgradeClicked = true }
                )
            }
        }

        assertFalse(discoveryStarted)
        composeRule.onNodeWithTag("vip_cast_preview_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("vip_cast_preview_upgrade_cta").performClick()
        assertTrue(upgradeClicked)
    }

    @Test
    fun vipCastDialogStartsDiscoveryAndShowsVipBadgeAndCompatibilityNote() {
        var discoveryStarted = false

        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.GOLDEN) {
                EnhancedCastRemoteDialog(
                    castState = VideoCastState(
                        isCastFrameworkAvailable = true,
                        isDiscovering = true
                    ),
                    currentVideo = sampleVideo,
                    onStartDiscovery = { discoveryStarted = true },
                    onStopDiscovery = {},
                    onRefreshDevices = {},
                    onSelectDevice = {},
                    onReconnectLastDevice = {},
                    onToggleCastPlayPause = {},
                    onSeekCast = {},
                    onCastVolumeChange = {},
                    onToggleCastMute = {},
                    onToggleCastSubtitles = {},
                    onDisconnect = {},
                    onDismiss = {},
                    isVipActive = true
                )
            }
        }

        assertTrue(discoveryStarted)
        composeRule.onNodeWithTag("cast_device_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("VIP CAST", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(
            "Compatible with Google Cast & Android TV on the same Wi-Fi • MP4, WebM & MKV (receiver-dependent).",
            useUnmergedTree = true
        ).assertIsDisplayed()
    }

    @Test
    fun controllerEnforcesVipEntitlementForBackgroundPlaybackAudioOnlyAndCast() {
        val db = AppDatabase.getDatabase(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val controller = VideoPlaybackController(
                context = context,
                scope = scope,
                store = VideoLibraryStore(context, db.videoMetadataDao(), db.indexedFileDao())
            )
            // Free user checks
            assertFalse(vaultManager.isVipActive())
            assertFalse(controller.toggleBackgroundPlaybackMode())
            assertFalse(controller.setAudioOnlyMode(true))
            controller.castController.startDiscovery()
            assertFalse(controller.castState.value.isDiscovering)
            assertEquals(
                "Video casting is exclusive to LinkUp VIP Members.",
                controller.castState.value.statusMessage
            )

            // Activate VIP -> entitlement check passes
            vaultManager.activateOffer("vip_monthly")
            assertTrue(controller.enforceVipEntitlementIfNeeded())

            // Expire VIP -> entitlement check returns false cleanly without crashing
            vaultManager.expireCurrentOfferForTesting()
            assertFalse(controller.enforceVipEntitlementIfNeeded())
            assertFalse(controller.playbackState.value.isBackgroundAudioActive)
            assertFalse(controller.playbackState.value.isBackgroundPlaybackArmed)
            assertFalse(controller.playbackState.value.isAudioOnlyMode)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun vipVisualComponentsRenderCleanlyInAllThemes() {
        composeRule.setContent {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                AppThemeMode.entries.forEach { mode ->
                    LinkUpTheme(themeMode = mode) {
                        Column {
                            VipCrownBadge(label = "VIP ${mode.name}", glowing = true)
                            VipStatusIndicatorPill(isVip = true, label = "VIP ACTIVE ${mode.name}")
                            VipGoldPrimaryButton(text = "Become VIP ${mode.name}", onClick = {})
                        }
                    }
                }
            }
        }
        AppThemeMode.entries.forEach { mode ->
            composeRule.onNodeWithText("VIP ${mode.name}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("VIP ACTIVE ${mode.name}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText("Become VIP ${mode.name}", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
    }
}
