package com.example.ui.screens.intro

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ui.components.BackgroundAtmosphere
import com.example.ui.components.GlassmorphicBadge
import com.example.ui.components.OnboardingAmbientOverlay
import com.example.ui.components.glassmorphicSurface
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.theme.DarkSuccess
import com.example.ui.theme.LightDeepBlue
import com.example.ui.theme.LightSuccess
import com.example.util.LocalAppPreferences
import com.example.util.pressScaleAnimation
import com.example.util.rememberReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.abs

data class IntroSlide(
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val gradientColors: List<Color>,
    val highlightPoints: List<String>
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IntroWalkthroughScreen(
    onCompleteIntro: () -> Unit,
    onNavigateToAuth: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background == DarkPrimaryBackground
    val prefs = LocalAppPreferences.current
    val primaryAccent = prefs.accentColor
    val secondaryAccent = MaterialTheme.colorScheme.secondary
    val tertiaryAccent = MaterialTheme.colorScheme.tertiary
    val successAccent = if (isDark) DarkSuccess else LightSuccess
    val reducedMotion = rememberReducedMotion()
    val coroutineScope = rememberCoroutineScope()

    val slides = listOf(
        IntroSlide(
            title = stringResource(R.string.intro_slide1_title),
            subtitle = stringResource(R.string.intro_slide1_subtitle),
            badge = stringResource(R.string.intro_slide1_badge),
            icon = Icons.Default.Storage,
            gradientColors = listOf(primaryAccent, secondaryAccent),
            highlightPoints = listOf(
                stringResource(R.string.intro_slide1_p1),
                stringResource(R.string.intro_slide1_p2),
                stringResource(R.string.intro_slide1_p3)
            )
        ),
        IntroSlide(
            title = stringResource(R.string.intro_slide2_title),
            subtitle = stringResource(R.string.intro_slide2_subtitle),
            badge = stringResource(R.string.intro_slide2_badge),
            icon = Icons.Default.Lock,
            gradientColors = listOf(tertiaryAccent, LightDeepBlue),
            highlightPoints = listOf(
                stringResource(R.string.intro_slide2_p1),
                stringResource(R.string.intro_slide2_p2),
                stringResource(R.string.intro_slide2_p3)
            )
        ),
        IntroSlide(
            title = stringResource(R.string.intro_slide3_title),
            subtitle = stringResource(R.string.intro_slide3_subtitle),
            badge = stringResource(R.string.intro_slide3_badge),
            icon = Icons.Default.AutoAwesome,
            gradientColors = listOf(successAccent, secondaryAccent),
            highlightPoints = listOf(
                stringResource(R.string.intro_slide3_p1),
                stringResource(R.string.intro_slide3_p2),
                stringResource(R.string.intro_slide3_p3)
            )
        ),
        IntroSlide(
            title = stringResource(R.string.intro_slide4_title),
            subtitle = stringResource(R.string.intro_slide4_subtitle),
            badge = stringResource(R.string.intro_slide4_badge),
            icon = Icons.Default.Security,
            gradientColors = listOf(primaryAccent, tertiaryAccent),
            highlightPoints = listOf(
                stringResource(R.string.intro_slide4_p1),
                stringResource(R.string.intro_slide4_p2),
                stringResource(R.string.intro_slide4_p3)
            )
        )
    )

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val isLastPage = pagerState.currentPage == slides.size - 1

    val logoReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            logoReveal.snapTo(1f)
        } else {
            logoReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("intro_walkthrough_screen")
    ) {
        // Exact LinkUp application background & atmosphere
        BackgroundAtmosphere()
        OnboardingAmbientOverlay(accentColor = primaryAccent, isDark = isDark)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .widthIn(max = 540.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar: Compact Brand Pill (slides 2-4) + Step Counter + Skip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = pagerState.currentPage > 0,
                        enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(220)),
                        exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(160))
                    ) {
                        LinkUpCompactBrandPill(
                            primaryAccent = primaryAccent,
                            isDark = isDark,
                            frostedEnabled = prefs.frostedGlassEnabled
                        )
                    }

                    GlassmorphicBadge(
                        text = stringResource(R.string.intro_step_of, pagerState.currentPage + 1, slides.size),
                        badgeColor = primaryAccent,
                        isDark = isDark,
                        fontSize = 11.sp
                    )
                }

                val skipInteraction = remember { MutableInteractionSource() }
                TextButton(
                    onClick = onCompleteIntro,
                    interactionSource = skipInteraction,
                    modifier = Modifier
                        .pressScaleAnimation(skipInteraction, reducedMotion)
                        .testTag("intro_skip_button")
                ) {
                    Text(
                        text = stringResource(R.string.intro_skip),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sliding Pager with GPU-accelerated page transitions & staggered reveals
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val slide = slides[page]
                val isCurrentPage = pagerState.currentPage == page
                IntroSlidePageContent(
                    page = page,
                    slide = slide,
                    isCurrentPage = isCurrentPage,
                    pageOffsetProvider = {
                        ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .coerceIn(-1f, 1f)
                    },
                    logoRevealValue = logoReveal.value,
                    isDark = isDark,
                    frostedEnabled = prefs.frostedGlassEnabled,
                    primaryAccent = primaryAccent,
                    secondaryAccent = secondaryAccent,
                    tertiaryAccent = tertiaryAccent,
                    successAccent = successAccent,
                    reducedMotion = reducedMotion
                )
            }

            // Smooth Animated Page Indicators
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(slides.size) { index ->
                    val isSelected = pagerState.currentPage == index
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (isSelected) 28.dp else 8.dp,
                        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        label = "indicator_width_$index"
                    )
                    val indicatorColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            primaryAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                        },
                        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 220),
                        label = "indicator_color_$index"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(indicatorWidth)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(indicatorColor)
                            .clickable {
                                coroutineScope.launch {
                                    if (reducedMotion) {
                                        pagerState.scrollToPage(index)
                                    } else {
                                        pagerState.animateScrollToPage(index)
                                    }
                                }
                            }
                            .testTag("intro_page_indicator_$index")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Action Buttons with gentle press animations
            if (isLastPage) {
                val getStartedInteraction = remember { MutableInteractionSource() }
                val signInLastInteraction = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCompleteIntro,
                        interactionSource = getStartedInteraction,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .pressScaleAnimation(getStartedInteraction, reducedMotion)
                            .testTag("intro_get_started_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.intro_get_started),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    OutlinedButton(
                        onClick = onNavigateToAuth,
                        interactionSource = signInLastInteraction,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            primaryAccent.copy(alpha = if (isDark) 0.55f else 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pressScaleAnimation(signInLastInteraction, reducedMotion)
                            .testTag("intro_signin_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.intro_sign_in_create),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent
                        )
                    }
                }
            } else {
                val signInInteraction = remember { MutableInteractionSource() }
                val nextInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateToAuth,
                        interactionSource = signInInteraction,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            primaryAccent.copy(alpha = if (isDark) 0.55f else 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .pressScaleAnimation(signInInteraction, reducedMotion)
                    ) {
                        Text(
                            text = stringResource(R.string.intro_sign_in),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryAccent
                        )
                    }

                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val nextPage = (pagerState.currentPage + 1).coerceAtMost(slides.lastIndex)
                                if (reducedMotion) {
                                    pagerState.scrollToPage(nextPage)
                                } else {
                                    pagerState.animateScrollToPage(nextPage)
                                }
                            }
                        },
                        interactionSource = nextInteraction,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .pressScaleAnimation(nextInteraction, reducedMotion)
                            .testTag("intro_next_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_next),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LinkUpCompactBrandPill(
    primaryAccent: Color,
    isDark: Boolean,
    frostedEnabled: Boolean
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .glassmorphicSurface(
                isDark = isDark,
                shape = CircleShape,
                accentColor = primaryAccent,
                frostedEnabled = frostedEnabled
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("intro_topbar_brand"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = remember {
                ImageRequest.Builder(context)
                    .data(R.drawable.ic_linkup_ribbon)
                    .size(72)
                    .build()
            },
            contentDescription = stringResource(R.string.auth_logo_desc),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.app_name),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun IntroSlidePageContent(
    page: Int,
    slide: IntroSlide,
    isCurrentPage: Boolean,
    pageOffsetProvider: () -> Float,
    logoRevealValue: Float,
    isDark: Boolean,
    frostedEnabled: Boolean,
    primaryAccent: Color,
    secondaryAccent: Color,
    tertiaryAccent: Color,
    successAccent: Color,
    reducedMotion: Boolean
) {
    val density = LocalDensity.current
    val slideUpPx = remember(density) { with(density) { 14.dp.toPx() } }
    val parallaxPx = remember(density) { with(density) { 26.dp.toPx() } }

    val heroReveal = remember { Animatable(if (reducedMotion || page == 0) 1f else 0f) }
    val textReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val cardReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(isCurrentPage, reducedMotion) {
        if (reducedMotion) {
            heroReveal.snapTo(1f)
            textReveal.snapTo(1f)
            cardReveal.snapTo(1f)
        } else if (isCurrentPage) {
            if (heroReveal.value < 1f) {
                launch {
                    heroReveal.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
                }
            }
            if (textReveal.value < 1f) {
                launch {
                    textReveal.animateTo(1f, tween(durationMillis = 270, delayMillis = 35, easing = FastOutSlowInEasing))
                }
            }
            if (cardReveal.value < 1f) {
                launch {
                    cardReveal.animateTo(1f, tween(durationMillis = 280, delayMillis = 70, easing = FastOutSlowInEasing))
                }
            }
        }
    }

    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .graphicsLayer {
                if (!reducedMotion) {
                    val offset = abs(pageOffsetProvider())
                    val focus = (1f - offset).coerceIn(0f, 1f)
                    alpha = lerp(0.55f, 1f, focus)
                    val scale = lerp(0.95f, 1f, focus)
                    scaleX = scale
                    scaleY = scale
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Animated LinkUp logo on the first screen
        if (page == 0) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = logoRevealValue
                        val scale = lerp(0.86f, 1f, logoRevealValue)
                        scaleX = scale
                        scaleY = scale
                        translationY = (1f - logoRevealValue) * slideUpPx
                    }
                    .testTag("intro_brand_logo")
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(primaryAccent, secondaryAccent, tertiaryAccent)
                            )
                        )
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = remember {
                            ImageRequest.Builder(context)
                                .data(R.drawable.ic_linkup_ribbon)
                                .size(192)
                                .build()
                        },
                        contentDescription = stringResource(R.string.auth_logo_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }

        // Hero Illustration with LinkUp glassmorphic halo & smooth parallax
        val heroSize = if (page == 0) 94.dp else 118.dp
        val iconSize = if (page == 0) 48.dp else 60.dp
        Box(
            modifier = Modifier
                .graphicsLayer {
                    alpha = heroReveal.value
                    val s = lerp(0.90f, 1f, heroReveal.value)
                    scaleX = s
                    scaleY = s
                    if (!reducedMotion) {
                        translationX = pageOffsetProvider() * parallaxPx
                    }
                }
                .size(heroSize + 18.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(
                    Brush.radialGradient(
                        listOf(
                            slide.gradientColors.first().copy(alpha = if (isDark) 0.28f else 0.18f),
                            Color.Transparent
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(heroSize)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(slide.gradientColors))
                    .border(
                        width = 2.dp,
                        color = Color.White.copy(alpha = if (isDark) 0.28f else 0.55f),
                        shape = RoundedCornerShape(28.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = slide.icon,
                    contentDescription = slide.title,
                    tint = Color.White,
                    modifier = Modifier.size(iconSize)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (page == 0) 14.dp else 20.dp))

        // Badge + Title + Subtitle reveal
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = textReveal.value
                translationY = (1f - textReveal.value) * slideUpPx
            }
        ) {
            GlassmorphicBadge(
                text = slide.badge,
                badgeColor = primaryAccent,
                isDark = isDark,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = slide.title,
                fontSize = 23.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                lineHeight = 29.sp,
                letterSpacing = (-0.5).sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = slide.subtitle,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Glassmorphic Feature Highlight Card matching main LinkUp UI
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = cardReveal.value
                    translationY = (1f - cardReveal.value) * slideUpPx
                }
                .glassmorphicSurface(
                    isDark = isDark,
                    shape = RoundedCornerShape(18.dp),
                    accentColor = primaryAccent,
                    frostedEnabled = frostedEnabled
                )
                .testTag("intro_slide_card_$page")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                slide.highlightPoints.forEach { point ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = successAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = point,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
