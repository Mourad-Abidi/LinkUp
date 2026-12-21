package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.ads.ExploreAd
import com.example.data.ads.ExploreAdMediaType
import com.example.data.ads.ExploreAdRepository
import com.example.data.local.AuthSessionStorage
import com.example.data.local.VaultManager
import com.example.data.vip.VipOffer
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.explore.ExploreAdvertisementWidget
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.LinkUpTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ExploreAdvertisementWidgetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var vaultManager: VaultManager

    private val sampleBannerAd = ExploreAd(
        id = "ad_banner_1",
        mediaType = "banner",
        title = "Upgrade Cloud Backup",
        description = "Keep your important files safe and organized across devices.",
        ctaLabel = "Explore Offer",
        targetUrl = "https://example.com/cloud-offer",
        badgeLabel = "AD",
        accentColorHex = "#0EA5E9",
        priority = 1,
        rotationSeconds = 8,
        active = true
    )

    private val sampleSecondBannerAd = ExploreAd(
        id = "ad_banner_2",
        mediaType = "banner",
        title = "Fast File Tools",
        description = "Compress, organize, and share large files effortlessly.",
        ctaLabel = "Learn More",
        targetUrl = "https://example.com/tools",
        priority = 2,
        rotationSeconds = 8,
        active = true
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Application>()
        context.getSharedPreferences(AuthSessionStorage.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("linkup_vault_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("linkup_explore_ads_cache_v1", Context.MODE_PRIVATE).edit().clear().commit()
        vaultManager = VaultManager(context)
        vaultManager.setSubscriptionStatus("FREE")
    }

    private fun setGuestMode(enabled: Boolean) {
        AuthSessionStorage(context).setGuestMode(enabled)
    }

    private fun renderExplore(
        ads: List<ExploreAd>?,
        themeMode: AppThemeMode = AppThemeMode.BLACK,
        onAdClick: (ExploreAd) -> Unit = {},
        onAdUnavailable: (String) -> Unit = {}
    ) {
        composeRule.setContent {
            LinkUpTheme(themeMode = themeMode) {
                ExploreScreen(
                    storageDevice = null,
                    recentFiles = emptyList(),
                    notes = emptyList(),
                    isPlayingAudio = false,
                    onFreeUpSpace = {},
                    onFindDuplicates = {},
                    onOrganizeDownloads = {},
                    onProtectFiles = {},
                    onCategoryClick = {},
                    onToggleAudio = {},
                    onOpenNote = {},
                    onNewNote = {},
                    onToggleNoteDone = {},
                    onFileClick = {},
                    vaultManager = vaultManager,
                    exploreAds = ads,
                    onExploreAdClick = onAdClick,
                    onExploreAdUnavailable = onAdUnavailable
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun nonVip_seesAdvertisementWidget_directlyAboveTasks_withMatchedWidthAndHeight() {
        setGuestMode(false)
        vaultManager.setSubscriptionStatus("FREE")

        renderExplore(ads = listOf(sampleBannerAd, sampleSecondBannerAd))

        val adNode = composeRule.onNodeWithTag("explore_advertisement_widget")
        val tasksNode = composeRule.onNodeWithTag("explore_tasks_card")
        adNode.assertIsDisplayed()
        tasksNode.assertIsDisplayed()

        val adBounds = adNode.getUnclippedBoundsInRoot()
        val tasksBounds = tasksNode.getUnclippedBoundsInRoot()

        val adWidth = adBounds.right - adBounds.left
        val tasksWidth = tasksBounds.right - tasksBounds.left
        val adHeight = adBounds.bottom - adBounds.top
        val tasksHeight = tasksBounds.bottom - tasksBounds.top

        assertTrue("Ad widget must appear directly above Tasks widget", adBounds.bottom <= tasksBounds.top)
        assertEquals("Ad widget left margin must match Tasks", tasksBounds.left.value, adBounds.left.value, 1f)
        assertEquals("Ad widget width must match Tasks", tasksWidth.value, adWidth.value, 1f)
        assertEquals("Ad widget height must match Tasks", tasksHeight.value, adHeight.value, 2f)

        // Manual rotation control moves smoothly to next ad
        composeRule.onNodeWithTag("explore_ad_next_btn").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("explore_ad_banner_ad_banner_2", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun vipMember_neverSeesAdvertisementWidget_tasksStartsAtTop() {
        setGuestMode(false)
        vaultManager.activateOffer(VipOffer.VIP_MONTHLY.id)
        assertTrue(vaultManager.isVipActive())

        renderExplore(ads = listOf(sampleBannerAd))

        assertEquals(0, composeRule.onAllNodesWithTag("explore_advertisement_widget").fetchSemanticsNodes().size)
        val tasksBounds = composeRule.onNodeWithTag("explore_tasks_card").getUnclippedBoundsInRoot()
        assertTrue("Tasks widget should start near top without empty ad gap", tasksBounds.top < 24.dp)
    }

    @Test
    fun guestVipUser_neverSeesAdvertisementWidget() {
        setGuestMode(true)
        assertTrue(vaultManager.isVipActive())

        renderExplore(ads = listOf(sampleBannerAd))

        assertEquals(0, composeRule.onAllNodesWithTag("explore_advertisement_widget").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("explore_tasks_card").assertIsDisplayed()
    }

    @Test
    fun emptyAds_hidesAdvertisementWidgetCompletely() {
        setGuestMode(false)
        vaultManager.setSubscriptionStatus("FREE")

        renderExplore(ads = emptyList())

        assertEquals(0, composeRule.onAllNodesWithTag("explore_advertisement_widget").fetchSemanticsNodes().size)
        val tasksBounds = composeRule.onNodeWithTag("explore_tasks_card").getUnclippedBoundsInRoot()
        assertTrue("Tasks widget should sit directly at top when no ads exist", tasksBounds.top < 24.dp)
    }

    @Test
    fun goldenTheme_rendersBannerAdCleanly_andSafeClickCallbackFires() {
        var clickedAd: ExploreAd? = null
        composeRule.setContent {
            LinkUpTheme(themeMode = AppThemeMode.GOLDEN) {
                ExploreAdvertisementWidget(
                    ads = listOf(sampleBannerAd),
                    matchedHeightDp = 260.dp,
                    cardBg = androidx.compose.ui.graphics.Color(0xFF071426),
                    innerTileBg = androidx.compose.ui.graphics.Color(0xFF0F2038),
                    cardBorder = androidx.compose.ui.graphics.Color(0xFF142B4E),
                    innerBorder = androidx.compose.ui.graphics.Color(0xFF1E3A8A),
                    sectionHeaderColor = androidx.compose.ui.graphics.Color.White,
                    subtextColor = androidx.compose.ui.graphics.Color(0xFF94A3B8),
                    accentColor = DarkElectricBlue,
                    isDark = true,
                    onAdUnavailable = {},
                    onAdClick = { clickedAd = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("explore_advertisement_widget").assertIsDisplayed()
        composeRule.onNodeWithTag("explore_ad_cta_btn").performClick()
        assertNotNull(clickedAd)
        assertEquals("ad_banner_1", clickedAd?.id)
    }

    @Test
    fun repository_cachesEligibleAds_filtersExpiredInactiveAndUnsafeUrls_andSupportsFallback() {
        var fakeNow = 1_000_000_000L
        val repo = ExploreAdRepository(
            context = context,
            firestoreProvider = { null },
            clock = { fakeNow }
        )

        val validImage = ExploreAd(
            id = "img_ok",
            mediaType = "image",
            title = "Image Ad",
            mediaUrl = "https://example.com/ad.png",
            targetUrl = "https://example.com/landing",
            priority = 2,
            active = true
        )
        val validBanner = sampleBannerAd.copy(id = "ban_first", priority = 1)
        val inactiveAd = sampleBannerAd.copy(id = "inactive_ad", active = false)
        val expiredAd = sampleBannerAd.copy(id = "expired_ad", endsAtMillis = fakeNow - 10_000L)
        val futureAd = sampleBannerAd.copy(id = "future_ad", startsAtMillis = fakeNow + 60_000L)
        val unsafeImageAd = ExploreAd(
            id = "unsafe_img",
            mediaType = "image",
            title = "Bad Scheme",
            mediaUrl = "javascript:alert(1)",
            targetUrl = "file:///etc/passwd",
            active = true
        )

        assertNull(ExploreAd.sanitizeHttpUrl("javascript:alert(1)"))
        assertNull(ExploreAd.sanitizeHttpUrl("file:///sdcard/secret"))
        assertNull(ExploreAd.sanitizeHttpUrl("intent://hack"))
        assertEquals("https://example.com/safe", ExploreAd.sanitizeHttpUrl("https://example.com/safe"))
        assertEquals(ExploreAdMediaType.IMAGE, validImage.resolvedMediaType())
        assertEquals(ExploreAdMediaType.VIDEO, ExploreAd(id = "v1", mediaType = "VIDEO", mediaUrl = "https://example.com/v.mp4").resolvedMediaType())

        repo.applyRemoteAds(listOf(validImage, validBanner, inactiveAd, expiredAd, futureAd, unsafeImageAd), fakeNow)
        val available = repo.getAvailableAds(fakeNow)
        assertEquals(listOf("ban_first", "img_ok"), available.map { it.id })

        // Cache persistence: a new repository instance restores eligible ads without network
        val reloaded = ExploreAdRepository(
            context = context,
            firestoreProvider = { null },
            clock = { fakeNow }
        )
        assertEquals(listOf("ban_first", "img_ok"), reloaded.getAvailableAds(fakeNow).map { it.id })

        // Unavailable ad falls back to next ad; if all fail, list is empty (widget hides)
        reloaded.markAdUnavailable("ban_first")
        assertEquals(listOf("img_ok"), reloaded.getAvailableAds(fakeNow).map { it.id })
        reloaded.markAdUnavailable("img_ok")
        assertTrue(reloaded.getAvailableAds(fakeNow).isEmpty())

        // After cache TTL expires, stale cache is ignored
        val expiredRepo = ExploreAdRepository(
            context = context,
            firestoreProvider = { null },
            clock = { fakeNow + ExploreAdRepository.DEFAULT_CACHE_TTL_MS + 1_000L }
        )
        assertFalse(expiredRepo.getAvailableAds().isNotEmpty())
    }
}
