package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.LocalAppPreferences
import com.example.util.LocalDevicePerformanceProfile
import com.example.util.rememberAllowAmbientMotion
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BackgroundAtmosphere(modifier: Modifier = Modifier) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val isGolden = com.example.ui.theme.LocalIsGoldenTheme.current
    val prefs = LocalAppPreferences.current
    val perfProfile = LocalDevicePerformanceProfile.current
    val allowAmbientMotion = rememberAllowAmbientMotion()
    val accentColor = prefs.accentColor
    val bgDrawable = if (isDark) R.drawable.bg_linkup_dark else R.drawable.bg_linkup_light

    val context = LocalContext.current
    val overlayBrush = remember(isDark, isGolden) {
        when {
            isGolden -> Brush.verticalGradient(
                listOf(
                    Color(0xFF070709),
                    Color(0xFF0E0D11),
                    Color(0xFF141216),
                    Color(0xFF09080B)
                )
            )
            isDark -> Brush.verticalGradient(
                listOf(
                    Color(0x66030914),
                    Color(0x99030914),
                    Color(0xCC030914)
                )
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color(0x40FFFFFF),
                    Color(0x66EFF9FF),
                    Color(0xAAEFF9FF)
                )
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isGolden) {
            // Pure luxury obsidian-to-charcoal canvas with subtle metallic gold corner sheen
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(overlayBrush)
                    .drawWithCache {
                        val w = size.width.coerceAtLeast(1f)
                        val h = size.height.coerceAtLeast(1f)
                        val topRightGlow = Brush.radialGradient(
                            colors = listOf(
                                com.example.ui.theme.GoldenPrimary.copy(alpha = 0.14f),
                                com.example.ui.theme.GoldenChampagne.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.88f, h * 0.10f),
                            radius = (w * 0.72f).coerceAtLeast(1f)
                        )
                        val bottomLeftGlow = Brush.radialGradient(
                            colors = listOf(
                                com.example.ui.theme.GoldenBurnished.copy(alpha = 0.12f),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.12f, h * 0.88f),
                            radius = (w * 0.65f).coerceAtLeast(1f)
                        )
                        onDrawBehind {
                            drawRect(brush = topRightGlow)
                            drawRect(brush = bottomLeftGlow)
                        }
                    }
            )
        } else {
            AsyncImage(
                model = remember(bgDrawable, perfProfile.backgroundArtworkMaxPx, perfProfile.preferRgb565) {
                    ImageRequest.Builder(context)
                        .data(bgDrawable)
                        .size(perfProfile.backgroundArtworkMaxPx)
                        .allowRgb565(perfProfile.preferRgb565)
                        .crossfade(false)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (allowAmbientMotion) {
            val transition = rememberInfiniteTransition(label = "bg_waves")
            val phase by transition.animateFloat(
                initialValue = 0f,
                targetValue = (2 * Math.PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = if (isGolden) 9000 else 7000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "wave_phase"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val width = size.width
                        val height = size.height
                        val reusablePath = Path()
                        val strokeStyle = Stroke(width = if (isGolden) 1.8f else 2.5f)
                        val waveColor = if (isGolden) {
                            com.example.ui.theme.GoldenChampagne.copy(alpha = 0.13f)
                        } else {
                            accentColor.copy(alpha = if (isDark) 0.14f else 0.10f)
                        }
                        val radialCenter = Offset(width * 0.85f, height * 0.15f)
                        val radialRadius = (width * 0.45f).coerceAtLeast(1f)
                        val radialBrush = Brush.radialGradient(
                            colors = listOf(
                                if (isGolden) com.example.ui.theme.GoldenMetallicLight.copy(alpha = 0.11f)
                                else accentColor.copy(alpha = if (isDark) 0.16f else 0.08f),
                                Color.Transparent
                            ),
                            center = radialCenter,
                            radius = radialRadius
                        )
                        val baseHeight = height * 0.28f
                        val safeWidth = width.coerceAtLeast(1f)

                        onDrawBehind {
                            reusablePath.reset()
                            reusablePath.moveTo(0f, baseHeight)
                            var x = 0f
                            while (x <= width) {
                                val y = baseHeight + sin((x / safeWidth) * 2.5f * Math.PI + phase).toFloat() * 18f
                                reusablePath.lineTo(x, y)
                                x += 24f
                            }
                            drawPath(
                                path = reusablePath,
                                color = waveColor,
                                style = strokeStyle
                            )
                            drawCircle(
                                brush = radialBrush,
                                radius = radialRadius,
                                center = radialCenter
                            )
                        }
                    }
            )
        }

        if (!isGolden) {
            // Subtle gradient overlay to ensure UI elements and cards have optimal readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(overlayBrush)
            )
        }
    }
}

/**
 * Lightweight GPU-friendly ambient radial aura overlay for LinkUp onboarding screens.
 * Uses cached brushes and skips continuous motion on low-end devices or when reduced motion is active.
 */
@Composable
fun OnboardingAmbientOverlay(
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val allowAmbientMotion = rememberAllowAmbientMotion()
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val driftPhase = if (allowAmbientMotion) {
        val transition = rememberInfiniteTransition(label = "onboarding_ambient_drift")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "onboarding_drift_phase"
        )
        value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val topRadius = (w * 0.62f).coerceAtLeast(1f)
                val bottomRadius = (w * 0.56f).coerceAtLeast(1f)
                val topGlowColors = listOf(
                    accentColor.copy(alpha = if (isDark) 0.16f else 0.11f),
                    Color.Transparent
                )
                val bottomGlowColors = listOf(
                    tertiaryColor.copy(alpha = if (isDark) 0.12f else 0.08f),
                    secondaryColor.copy(alpha = if (isDark) 0.05f else 0.03f),
                    Color.Transparent
                )

                onDrawBehind {
                    val driftX = if (allowAmbientMotion) cos(driftPhase) * (w * 0.05f) else 0f
                    val driftY = if (allowAmbientMotion) sin(driftPhase) * (h * 0.025f) else 0f

                    val topCenter = Offset(w * 0.80f + driftX, h * 0.16f + driftY)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = topGlowColors,
                            center = topCenter,
                            radius = topRadius
                        ),
                        radius = topRadius,
                        center = topCenter
                    )

                    val bottomCenter = Offset(w * 0.20f - driftX, h * 0.82f - driftY)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = bottomGlowColors,
                            center = bottomCenter,
                            radius = bottomRadius
                        ),
                        radius = bottomRadius,
                        center = bottomCenter
                    )
                }
            }
    )
}
