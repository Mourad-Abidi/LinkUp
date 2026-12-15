package com.example.util

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext

/**
 * Checks Android accessibility "Remove animations" / animator scale setting safely.
 */
fun isSystemReducedMotionEnabled(context: Context): Boolean {
    val scale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)
    return scale <= 0f
}

/**
 * Returns true when either Android accessibility reduced motion is enabled
 * or the user disabled animations inside LinkUp preferences.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    val prefs = LocalAppPreferences.current
    val systemReduced = remember(context) { isSystemReducedMotionEnabled(context) }
    return systemReduced || !prefs.animationsEnabled
}

/**
 * Returns true when subtle continuous ambient background motion is appropriate
 * for the user's accessibility settings, preferences, and device tier.
 */
@Composable
fun rememberAllowAmbientMotion(): Boolean {
    val reducedMotion = rememberReducedMotion()
    val prefs = LocalAppPreferences.current
    val perfProfile = LocalDevicePerformanceProfile.current
    return !reducedMotion && prefs.animatedWavesEnabled && perfProfile.enableComplexAnimations
}

/**
 * Lightweight GPU-only press feedback modifier using [graphicsLayer].
 * Automatically becomes a no-op when [reducedMotion] is true.
 */
fun Modifier.pressScaleAnimation(
    interactionSource: MutableInteractionSource,
    reducedMotion: Boolean,
    pressedScale: Float = 0.97f
): Modifier = composed {
    if (reducedMotion) {
        this
    } else {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed) pressedScale else 1f,
            animationSpec = tween(durationMillis = 110),
            label = "button_press_scale"
        )
        this.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }
}
