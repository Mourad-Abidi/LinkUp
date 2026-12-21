package com.example.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import com.example.ui.theme.AppThemeMode

/**
 * Single centralized theme source of truth for all LinkUp home screen widgets
 * (LinkUp Home Clock/Wisdom widget, Music Player widget, and Tasks widget).
 */
data class LinkUpWidgetThemeTokens(
    val themeMode: AppThemeMode,
    val isDark: Boolean,
    val accentColor: Int,
    val accentSoftColor: Int,
    val accentMutedColor: Int,
    val frostedGlassEnabled: Boolean,
    val bgStartColor: Int,
    val bgEndColor: Int,
    val borderColor: Int,
    val surfaceColor: Int,
    val surfaceBorderColor: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val textCompleted: Int,
    val badgeBgColor: Int,
    val badgeTextColor: Int,
    val dividerColor: Int,
    val progressTrackColor: Int,
    val progressFillColor: Int,
    val iconTintColor: Int,
    val playCircleColor: Int,
    val statusAlertColor: Int
) {
    val cacheKey: String
        get() = "${themeMode.name}|$isDark|$accentColor|$frostedGlassEnabled"
}

object WidgetThemePrefsStore {
    private const val PREFS_NAME = "linkup_widget_theme"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_ACCENT_COLOR = "accent_color_argb"
    private const val KEY_FROSTED_GLASS = "frosted_glass_enabled"

    fun saveSync(
        context: Context,
        themeMode: AppThemeMode,
        accentColorArgb: Long,
        frostedGlassEnabled: Boolean
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, themeMode.name)
            .putLong(KEY_ACCENT_COLOR, accentColorArgb)
            .putBoolean(KEY_FROSTED_GLASS, frostedGlassEnabled)
            .apply()
    }

    fun updateThemeModeSync(context: Context, themeMode: AppThemeMode) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, themeMode.name)
            .apply()
    }

    fun updateAccentColorSync(context: Context, accentColorArgb: Long) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ACCENT_COLOR, accentColorArgb)
            .apply()
    }

    fun updateFrostedGlassSync(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FROSTED_GLASS, enabled)
            .apply()
    }

    fun resetSync(context: Context) {
        saveSync(
            context = context,
            themeMode = AppThemeMode.BLACK,
            accentColorArgb = 0xFF00A8FFL,
            frostedGlassEnabled = true
        )
    }

    fun readThemeMode(context: Context): AppThemeMode {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, AppThemeMode.BLACK.name)
        return runCatching { AppThemeMode.valueOf(raw ?: AppThemeMode.BLACK.name) }
            .getOrDefault(AppThemeMode.BLACK)
    }

    fun readAccentArgb(context: Context): Long {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_ACCENT_COLOR, 0xFF00A8FFL)
    }

    fun readFrostedGlass(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FROSTED_GLASS, true)
    }
}

object LinkUpWidgetTheme {

    private val bitmapCache = object : android.util.LruCache<String, Bitmap>(16) {}

    fun resolve(context: Context): LinkUpWidgetThemeTokens {
        val appCtx = context.applicationContext
        val rawMode = WidgetThemePrefsStore.readThemeMode(appCtx)
        val isVipForGolden = rawMode == AppThemeMode.GOLDEN &&
            runCatching { com.example.data.local.VaultManager(appCtx).isVipActive() }.getOrDefault(false)
        val mode = if (rawMode == AppThemeMode.GOLDEN && !isVipForGolden) AppThemeMode.BLACK else rawMode
        val isGolden = mode == AppThemeMode.GOLDEN
        val accentArgb = if (isGolden) 0xFFD4AF37L else WidgetThemePrefsStore.readAccentArgb(appCtx)
        val frosted = WidgetThemePrefsStore.readFrostedGlass(appCtx)

        val isDark = when (mode) {
            AppThemeMode.BLACK -> true
            AppThemeMode.GOLDEN -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SYSTEM -> {
                val nightFlags = appCtx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightFlags != Configuration.UI_MODE_NIGHT_NO
            }
        }

        val accentInt = accentArgb.toInt()
        val accentSoft = withAlpha(accentInt, if (isDark) 0xE6 else 0xFF)
        val accentMuted = withAlpha(accentInt, if (isDark) 0x99 else 0xB8)

        return if (isGolden) {
            val bgAlphaStart = if (frosted) 0xF0 else 0xFC
            val bgAlphaEnd = if (frosted) 0xEC else 0xFC
            LinkUpWidgetThemeTokens(
                themeMode = mode,
                isDark = true,
                accentColor = accentInt,
                accentSoftColor = Color.parseColor("#E6C87A"),
                accentMutedColor = withAlpha(accentInt, 0xAA),
                frostedGlassEnabled = frosted,
                bgStartColor = Color.argb(bgAlphaStart, 7, 7, 9),
                bgEndColor = Color.argb(bgAlphaEnd, 22, 20, 25),
                borderColor = withAlpha(Color.parseColor("#D4AF37"), 0x7A),
                surfaceColor = Color.argb(if (frosted) 0xAA else 0xE0, 22, 21, 25),
                surfaceBorderColor = withAlpha(Color.parseColor("#E6C87A"), 0x55),
                textPrimary = Color.parseColor("#FAF6EB"),
                textSecondary = Color.parseColor("#E7D39F"),
                textMuted = Color.parseColor("#BFA86D"),
                textCompleted = Color.parseColor("#A6925E"),
                badgeBgColor = withAlpha(accentInt, 0x33),
                badgeTextColor = Color.parseColor("#F3D578"),
                dividerColor = withAlpha(accentInt, 0x45),
                progressTrackColor = Color.argb(0x70, 44, 38, 22),
                progressFillColor = Color.parseColor("#D4AF37"),
                iconTintColor = Color.parseColor("#E6C87A"),
                playCircleColor = Color.parseColor("#D4AF37"),
                statusAlertColor = Color.parseColor("#F87171")
            )
        } else if (isDark) {
            val bgAlphaStart = if (frosted) 0xEB else 0xFA
            val bgAlphaEnd = if (frosted) 0xE8 else 0xFA
            LinkUpWidgetThemeTokens(
                themeMode = mode,
                isDark = true,
                accentColor = accentInt,
                accentSoftColor = accentSoft,
                accentMutedColor = accentMuted,
                frostedGlassEnabled = frosted,
                bgStartColor = Color.argb(bgAlphaStart, 7, 17, 36),
                bgEndColor = Color.argb(bgAlphaEnd, 14, 29, 59),
                borderColor = withAlpha(accentInt, 0x58),
                surfaceColor = Color.argb(if (frosted) 0x8F else 0xCC, 16, 33, 68),
                surfaceBorderColor = withAlpha(accentInt, 0x40),
                textPrimary = Color.parseColor("#F4FAFF"),
                textSecondary = Color.parseColor("#A9C3DE"),
                textMuted = Color.parseColor("#7E9CBD"),
                textCompleted = Color.parseColor("#7E9CBD"),
                badgeBgColor = withAlpha(accentInt, 0x33),
                badgeTextColor = Color.parseColor("#E6F4FF"),
                dividerColor = withAlpha(accentInt, 0x38),
                progressTrackColor = Color.argb(0x66, 25, 50, 92),
                progressFillColor = accentInt,
                iconTintColor = Color.parseColor("#E6F4FF"),
                playCircleColor = accentInt,
                statusAlertColor = Color.parseColor("#F87171")
            )
        } else {
            val bgAlphaStart = if (frosted) 0xEC else 0xFC
            val bgAlphaEnd = if (frosted) 0xF2 else 0xFF
            LinkUpWidgetThemeTokens(
                themeMode = mode,
                isDark = false,
                accentColor = darkenForLightContrast(accentInt),
                accentSoftColor = withAlpha(darkenForLightContrast(accentInt), 0xE8),
                accentMutedColor = withAlpha(darkenForLightContrast(accentInt), 0x99),
                frostedGlassEnabled = frosted,
                bgStartColor = Color.argb(bgAlphaStart, 240, 246, 255),
                bgEndColor = Color.argb(bgAlphaEnd, 224, 237, 255),
                borderColor = withAlpha(accentInt, 0x66),
                surfaceColor = Color.argb(if (frosted) 0xD9 else 0xF5, 255, 255, 255),
                surfaceBorderColor = withAlpha(accentInt, 0x45),
                textPrimary = Color.parseColor("#0B162C"),
                textSecondary = Color.parseColor("#3B557B"),
                textMuted = Color.parseColor("#64748B"),
                textCompleted = Color.parseColor("#64748B"),
                badgeBgColor = withAlpha(accentInt, 0x24),
                badgeTextColor = Color.parseColor("#0B162C"),
                dividerColor = withAlpha(accentInt, 0x30),
                progressTrackColor = Color.argb(0x38, 15, 23, 42),
                progressFillColor = darkenForLightContrast(accentInt),
                iconTintColor = Color.parseColor("#0B162C"),
                playCircleColor = darkenForLightContrast(accentInt),
                statusAlertColor = Color.parseColor("#DC2626")
            )
        }
    }

    fun getOrCreateGlassBitmap(
        tokens: LinkUpWidgetThemeTokens,
        variant: String,
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float,
        useSurfaceColors: Boolean = false
    ): Bitmap {
        val safeW = widthPx.coerceIn(64, 900)
        val safeH = heightPx.coerceIn(40, 900)
        val key = "${tokens.cacheKey}|$variant|$safeW|$safeH|$cornerRadiusPx|$useSurfaceColors"
        bitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rect = RectF(1f, 1f, safeW - 1f, safeH - 1f)

        val start = if (useSurfaceColors) tokens.surfaceColor else tokens.bgStartColor
        val end = if (useSurfaceColors) tokens.surfaceColor else tokens.bgEndColor
        val stroke = if (useSurfaceColors) tokens.surfaceBorderColor else tokens.borderColor

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f, safeW.toFloat(), safeH.toFloat(),
                start, end, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, fillPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = stroke
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, strokePaint)

        bitmapCache.put(key, bitmap)
        return bitmap
    }

    fun refreshAllAppWidgets(context: Context) {
        val appCtx = context.applicationContext
        runCatching { LinkUpHomeWidgetUpdater.refreshAllWidgetsAsync(appCtx) }
        runCatching { TasksWidgetUpdater.refreshAllWidgetsAsync(appCtx) }
        runCatching { BlockNoteWidgetUpdater.refreshAllWidgetsAsync(appCtx) }
        runCatching {
            val state = com.example.data.music.MusicPlaybackHolder.getController(appCtx).state.value
            MusicWidgetUpdater.updateAllWidgets(appCtx, state)
        }
    }

    fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun darkenForLightContrast(color: Int): Int {
        val r = (Color.red(color) * 0.78f).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * 0.78f).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * 0.85f).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }
}
