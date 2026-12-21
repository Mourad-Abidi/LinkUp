package com.example.ui.screens.explore

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.data.ads.ExploreAd
import com.example.data.ads.ExploreAdMediaType
import com.example.share.util.ShareSoundManager
import com.example.ui.theme.GoldenBorderStrong
import com.example.ui.theme.GoldenChampagne
import com.example.ui.theme.GoldenDivider
import com.example.ui.theme.GoldenOnPrimary
import com.example.ui.theme.GoldenPrimary
import com.example.ui.theme.GoldenSoftText
import com.example.ui.theme.GoldenSurface
import com.example.ui.theme.GoldenText
import com.example.ui.theme.LocalIsGoldenTheme
import com.example.util.rememberReducedMotion
import kotlinx.coroutines.delay

/**
 * Explore page Advertisement Widget (rendered strictly for non-VIP users).
 *
 * Matches the Tasks widget width, height, rounded corners (20.dp), borders, margins, and internal
 * spacing so the Explore feed stays visually seamless across Light, Dark, and Golden themes.
 *
 * Supports:
 * - IMAGE advertisements (Coil disk+memory cached)
 * - BANNER promotional cards (layered gradient + optional thumbnail/background image)
 * - Short VIDEO advertisements (Media3 ExoPlayer, muted autoplay, looping, lifecycle-aware)
 * - Automatic rotation with smooth Crossfade (no blinking or layout shift)
 * - Automatic fallback to the next ad when a creative fails to load
 */
@Composable
fun ExploreAdvertisementWidget(
    ads: List<ExploreAd>,
    matchedHeightDp: Dp?,
    cardBg: Color,
    innerTileBg: Color,
    cardBorder: Color,
    innerBorder: Color,
    sectionHeaderColor: Color,
    subtextColor: Color,
    accentColor: Color,
    isDark: Boolean,
    onAdUnavailable: (String) -> Unit,
    onAdClick: (ExploreAd) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (ads.isEmpty()) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isGolden = LocalIsGoldenTheme.current
    val reducedMotion = rememberReducedMotion()

    val effectiveCardBg = if (isGolden) GoldenSurface else cardBg
    val effectiveCardBorder = if (isGolden) GoldenDivider else cardBorder
    val effectiveInnerBorder = if (isGolden) GoldenBorderStrong.copy(alpha = 0.45f) else innerBorder
    val effectiveHeaderColor = if (isGolden) GoldenText else sectionHeaderColor
    val effectiveSubtextColor = if (isGolden) GoldenSoftText.copy(alpha = 0.82f) else subtextColor
    val effectiveAccent = if (isGolden) GoldenPrimary else accentColor
    val effectiveCtaContent = if (isGolden) GoldenOnPrimary else Color.White

    var isResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentIndex by remember { mutableIntStateOf(0) }
    val safeIndex = currentIndex % ads.size
    val activeAd = ads[safeIndex]
    val adsKey = remember(ads) { ads.joinToString("|") { it.id } }

    // Smooth auto-rotation paused when lifecycle is stopped or only one ad is available
    LaunchedEffect(adsKey, safeIndex, isResumed) {
        if (ads.size <= 1 || !isResumed) return@LaunchedEffect
        delay(activeAd.effectiveRotationMillis())
        currentIndex = (safeIndex + 1) % ads.size
    }

    val openAd: (ExploreAd) -> Unit = { ad ->
        ShareSoundManager.playClick()
        val safeUrl = ad.safeTargetUrl()
        if (safeUrl != null) {
            onAdClick(ad)
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    val heightModifier = if (matchedHeightDp != null && matchedHeightDp > 0.dp) {
        Modifier.height(matchedHeightDp)
    } else {
        Modifier.heightIn(min = 240.dp)
    }

    val openDesc = stringResource(
        R.string.explore_ad_open_desc,
        activeAd.title.ifBlank { stringResource(R.string.explore_ad_sponsored) }
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = effectiveCardBg),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = Brush.linearGradient(
                listOf(effectiveCardBorder, effectiveCardBorder.copy(alpha = 0.6f))
            )
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(heightModifier)
            .clip(RoundedCornerShape(20.dp))
            .clickable { openAd(activeAd) }
            .semantics { contentDescription = openDesc }
            .testTag("explore_advertisement_widget")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Header Row mirroring Tasks widget rhythm
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                if (isGolden) {
                                    Brush.linearGradient(listOf(GoldenPrimary, GoldenChampagne))
                                } else {
                                    Brush.linearGradient(listOf(effectiveAccent, effectiveAccent.copy(alpha = 0.78f)))
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (activeAd.resolvedMediaType() == ExploreAdMediaType.VIDEO) {
                                Icons.Default.PlayCircle
                            } else {
                                Icons.Default.Campaign
                            },
                            contentDescription = null,
                            tint = effectiveCtaContent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(effectiveAccent.copy(alpha = 0.16f))
                                .border(0.8.dp, effectiveAccent.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = activeAd.badgeLabel.ifBlank { stringResource(R.string.explore_ad_badge) },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = effectiveAccent,
                                maxLines = 1,
                                modifier = Modifier.testTag("explore_ad_badge")
                            )
                        }
                        Text(
                            text = if (activeAd.resolvedMediaType() == ExploreAdMediaType.VIDEO) {
                                stringResource(R.string.explore_ad_video_label)
                            } else {
                                stringResource(R.string.explore_ad_sponsored)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = effectiveSubtextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (ads.size > 1) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.explore_ad_position_fmt, safeIndex + 1, ads.size),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = effectiveSubtextColor,
                            modifier = Modifier.testTag("explore_ad_counter")
                        )
                        IconButton(
                            onClick = {
                                ShareSoundManager.playClick()
                                currentIndex = if (safeIndex == 0) ads.lastIndex else safeIndex - 1
                            },
                            modifier = Modifier.testTag("explore_ad_prev_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = stringResource(R.string.explore_ad_prev_desc),
                                tint = effectiveSubtextColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                ShareSoundManager.playClick()
                                currentIndex = (safeIndex + 1) % ads.size
                            },
                            modifier = Modifier.testTag("explore_ad_next_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = stringResource(R.string.explore_ad_next_desc),
                                tint = effectiveSubtextColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Fixed-space creative area with smooth crossfade rotation (no layout shifts or blinking)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(innerTileBg)
                    .border(0.8.dp, effectiveInnerBorder, RoundedCornerShape(14.dp))
            ) {
                Crossfade(
                    targetState = activeAd,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 280),
                    label = "explore_ad_crossfade",
                    modifier = Modifier.fillMaxSize()
                ) { ad ->
                    when (ad.resolvedMediaType()) {
                        ExploreAdMediaType.IMAGE -> ImageAdCreative(
                            ad = ad,
                            accentColor = effectiveAccent,
                            ctaContentColor = effectiveCtaContent,
                            isGolden = isGolden,
                            onMediaFailed = { onAdUnavailable(ad.id) },
                            onCtaClick = { openAd(ad) }
                        )

                        ExploreAdMediaType.VIDEO -> VideoAdCreative(
                            ad = ad,
                            isResumed = isResumed,
                            accentColor = effectiveAccent,
                            ctaContentColor = effectiveCtaContent,
                            isGolden = isGolden,
                            onMediaFailed = { onAdUnavailable(ad.id) },
                            onCtaClick = { openAd(ad) }
                        )

                        ExploreAdMediaType.BANNER -> BannerAdCreative(
                            ad = ad,
                            defaultAccent = effectiveAccent,
                            headerColor = effectiveHeaderColor,
                            subtextColor = effectiveSubtextColor,
                            ctaContentColor = effectiveCtaContent,
                            isDark = isDark,
                            isGolden = isGolden,
                            onCtaClick = { openAd(ad) }
                        )
                    }
                }
            }

            // Subtle pagination dots when rotating through multiple ads
            if (ads.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_ad_dots"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ads.forEachIndexed { idx, _ ->
                        val isSelected = idx == safeIndex
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(5.dp)
                                .width(if (isSelected) 18.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) effectiveAccent
                                    else effectiveSubtextColor.copy(alpha = 0.35f)
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageAdCreative(
    ad: ExploreAd,
    accentColor: Color,
    ctaContentColor: Color,
    isGolden: Boolean,
    onMediaFailed: () -> Unit,
    onCtaClick: () -> Unit
) {
    val context = LocalContext.current
    val mediaUrl = ad.safeMediaUrl() ?: run {
        LaunchedEffect(ad.id) { onMediaFailed() }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("explore_ad_image_${ad.id}")
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(mediaUrl)
                .crossfade(true)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build(),
            contentDescription = ad.title.ifBlank { stringResource(R.string.explore_ad_sponsored) },
            contentScale = ContentScale.Crop,
            onError = { onMediaFailed() },
            modifier = Modifier.fillMaxSize()
        )
        if (ad.title.isNotBlank() || ad.description.isNotBlank() || ad.ctaLabel.isNotBlank()) {
            AdOverlayFooter(
                ad = ad,
                accentColor = accentColor,
                ctaContentColor = ctaContentColor,
                isGolden = isGolden,
                onCtaClick = onCtaClick,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoAdCreative(
    ad: ExploreAd,
    isResumed: Boolean,
    accentColor: Color,
    ctaContentColor: Color,
    isGolden: Boolean,
    onMediaFailed: () -> Unit,
    onCtaClick: () -> Unit
) {
    val context = LocalContext.current
    val mediaUrl = ad.safeMediaUrl() ?: run {
        LaunchedEffect(ad.id) { onMediaFailed() }
        return
    }
    val thumbUrl = ad.safeThumbnailUrl()
    var isMuted by remember(ad.id) { mutableStateOf(true) }
    var videoReady by remember(ad.id) { mutableStateOf(false) }

    val exoPlayer = remember(ad.id, mediaUrl) {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(Uri.parse(mediaUrl)))
                prepare()
                playWhenReady = isResumed
            }
        }.getOrNull()
    }

    LaunchedEffect(exoPlayer) {
        if (exoPlayer == null) {
            onMediaFailed()
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(exoPlayer, isResumed) {
        exoPlayer?.playWhenReady = isResumed
    }

    DisposableEffect(exoPlayer, ad.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    videoReady = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                onMediaFailed()
            }
        }
        exoPlayer?.addListener(listener)
        onDispose {
            exoPlayer?.removeListener(listener)
            runCatching { exoPlayer?.release() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("explore_ad_video_${ad.id}")
    ) {
        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                    }
                },
                update = { view -> view.player = exoPlayer },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Poster thumbnail displayed smoothly until first video frame renders
        if (!videoReady && thumbUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(thumbUrl)
                    .crossfade(true)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = ad.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Mute / Unmute toggle with 48dp accessible touch target
        IconButton(
            onClick = { isMuted = !isMuted },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .testTag("explore_ad_mute_btn")
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isMuted) {
                        stringResource(R.string.explore_ad_unmute_desc)
                    } else {
                        stringResource(R.string.explore_ad_mute_desc)
                    },
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (ad.title.isNotBlank() || ad.description.isNotBlank() || ad.ctaLabel.isNotBlank()) {
            AdOverlayFooter(
                ad = ad,
                accentColor = accentColor,
                ctaContentColor = ctaContentColor,
                isGolden = isGolden,
                onCtaClick = onCtaClick,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun BannerAdCreative(
    ad: ExploreAd,
    defaultAccent: Color,
    headerColor: Color,
    subtextColor: Color,
    ctaContentColor: Color,
    isDark: Boolean,
    isGolden: Boolean,
    onCtaClick: () -> Unit
) {
    val context = LocalContext.current
    val bannerAccent = remember(ad.accentColorHex, defaultAccent, isGolden) {
        if (isGolden) GoldenPrimary else parseHexColor(ad.accentColorHex) ?: defaultAccent
    }
    var thumbFailed by remember(ad.id) { mutableStateOf(false) }
    val imageUrl = ad.safeThumbnailUrl() ?: ad.safeMediaUrl()

    val gradientBrush = Brush.linearGradient(
        colors = if (isGolden) {
            listOf(
                Color(0xFF1E1A0F),
                Color(0xFF141214),
                bannerAccent.copy(alpha = 0.22f)
            )
        } else if (isDark) {
            listOf(
                bannerAccent.copy(alpha = 0.26f),
                Color(0xFF0A192F),
                bannerAccent.copy(alpha = 0.14f)
            )
        } else {
            listOf(
                bannerAccent.copy(alpha = 0.14f),
                Color.White,
                bannerAccent.copy(alpha = 0.08f)
            )
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(gradientBrush)
            .padding(14.dp)
            .testTag("explore_ad_banner_${ad.id}")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (ad.title.isNotBlank()) {
                        Text(
                            text = ad.title,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = headerColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("explore_ad_title")
                        )
                    }
                    if (ad.description.isNotBlank()) {
                        Text(
                            text = ad.description,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = subtextColor,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("explore_ad_description")
                        )
                    }
                }

                if (imageUrl != null && !thumbFailed) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(imageUrl)
                            .crossfade(true)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        contentDescription = ad.title,
                        contentScale = ContentScale.Crop,
                        onError = { thumbFailed = true },
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(0.8.dp, bannerAccent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    )
                }
            }

            if (ad.safeTargetUrl() != null || ad.ctaLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onCtaClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = bannerAccent,
                            contentColor = ctaContentColor
                        ),
                        border = if (isGolden) BorderStroke(0.8.dp, GoldenChampagne.copy(alpha = 0.6f)) else null,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("explore_ad_cta_btn")
                    ) {
                        Text(
                            text = ad.ctaLabel.ifBlank { stringResource(R.string.explore_ad_default_cta) },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdOverlayFooter(
    ad: ExploreAd,
    accentColor: Color,
    ctaContentColor: Color,
    isGolden: Boolean,
    onCtaClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrim = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            Color.Black.copy(alpha = 0.62f),
            Color.Black.copy(alpha = 0.86f)
        )
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(scrim)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (ad.title.isNotBlank()) {
                Text(
                    text = ad.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("explore_ad_title")
                )
            }
            if (ad.description.isNotBlank()) {
                Text(
                    text = ad.description,
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("explore_ad_description")
                )
            }
        }

        if (ad.safeTargetUrl() != null || ad.ctaLabel.isNotBlank()) {
            Button(
                onClick = onCtaClick,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isGolden) GoldenPrimary else accentColor,
                    contentColor = ctaContentColor
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("explore_ad_cta_btn")
            ) {
                Text(
                    text = ad.ctaLabel.ifBlank { stringResource(R.string.explore_ad_default_cta) },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

private fun parseHexColor(raw: String): Color? {
    val clean = raw.trim()
    if (!clean.startsWith("#") || (clean.length != 7 && clean.length != 9)) return null
    return runCatching {
        Color(android.graphics.Color.parseColor(clean))
    }.getOrNull()
}
