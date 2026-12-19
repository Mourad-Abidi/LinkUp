package com.example.shortcuts

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.util.LocaleHelper

data class LinkUpShortcutSpec(
    val id: String,
    val routeId: String,
    val shortLabel: String,
    val longLabel: String,
    val description: String,
    @param:DrawableRes val iconResId: Int,
    val accentColor: Color,
    val requestCode: Int,
    val aliasClassName: String,
    @param:StringRes val shortLabelRes: Int = 0,
    @param:StringRes val longLabelRes: Int = 0,
    @param:StringRes val descriptionRes: Int = 0,
    val isVipOnly: Boolean = false
)

sealed interface ShortcutPinRequestResult {
    data class ConfirmationPrompted(val spec: LinkUpShortcutSpec) : ShortcutPinRequestResult
    data class UnsupportedLauncher(val spec: LinkUpShortcutSpec) : ShortcutPinRequestResult
    data class Failed(val spec: LinkUpShortcutSpec, val reason: String) : ShortcutPinRequestResult
}

object LinkUpShortcutManager {
    const val ACTION_OPEN_SHORTCUT = "com.example.action.OPEN_SHORTCUT"
    const val EXTRA_SHORTCUT_ROUTE = "extra_shortcut_route"
    const val EXTRA_PINNED_SHORTCUT_ID = "extra_pinned_shortcut_id"
    const val EXTRA_PINNED_SHORTCUT_LABEL = "extra_pinned_shortcut_label"
    private const val SHORTCUT_URI_HOST = "shortcut"

    val shortcuts: List<LinkUpShortcutSpec> = listOf(
        LinkUpShortcutSpec(
            id = "shortcut_music",
            routeId = "quick_music",
            shortLabel = "Music",
            longLabel = "Open LinkUp Music",
            description = "Opens your existing Music library and player",
            iconResId = R.drawable.ic_shortcut_music,
            accentColor = Color(0xFFF97316),
            requestCode = 4101,
            aliasClassName = "com.example.shortcuts.MusicLauncherShortcut",
            shortLabelRes = R.string.shortcut_music_short,
            longLabelRes = R.string.shortcut_music_long,
            descriptionRes = R.string.shortcut_music_desc
        ),
        LinkUpShortcutSpec(
            id = "shortcut_videos",
            routeId = "quick_videos",
            shortLabel = "Videos",
            longLabel = "Open LinkUp Videos",
            description = "Opens Films, Videos & Shorts directly",
            iconResId = R.drawable.ic_shortcut_videos,
            accentColor = Color(0xFFEC4899),
            requestCode = 4102,
            aliasClassName = "com.example.shortcuts.VideosLauncherShortcut",
            shortLabelRes = R.string.shortcut_videos_short,
            longLabelRes = R.string.shortcut_videos_long,
            descriptionRes = R.string.shortcut_videos_desc
        ),
        LinkUpShortcutSpec(
            id = "shortcut_images",
            routeId = "quick_photos",
            shortLabel = "Images",
            longLabel = "Open LinkUp Images",
            description = "Opens the Gallery images & Favorites grid",
            iconResId = R.drawable.ic_shortcut_images,
            accentColor = Color(0xFF8B5CF6),
            requestCode = 4103,
            aliasClassName = "com.example.shortcuts.ImagesLauncherShortcut",
            shortLabelRes = R.string.shortcut_images_short,
            longLabelRes = R.string.shortcut_images_long,
            descriptionRes = R.string.shortcut_images_desc
        ),
        LinkUpShortcutSpec(
            id = "shortcut_documents",
            routeId = "quick_documents",
            shortLabel = "Documents",
            longLabel = "Open LinkUp Documents",
            description = "Opens your Documents browser and filters",
            iconResId = R.drawable.ic_shortcut_documents,
            accentColor = Color(0xFF0284C7),
            requestCode = 4104,
            aliasClassName = "com.example.shortcuts.DocumentsLauncherShortcut",
            shortLabelRes = R.string.shortcut_documents_short,
            longLabelRes = R.string.shortcut_documents_long,
            descriptionRes = R.string.shortcut_documents_desc
        ),
        LinkUpShortcutSpec(
            id = "shortcut_downloads",
            routeId = "quick_downloads",
            shortLabel = "Downloads",
            longLabel = "Open LinkUp Downloads",
            description = "Opens Downloads files and utilities",
            iconResId = R.drawable.ic_shortcut_downloads,
            accentColor = Color(0xFF10B981),
            requestCode = 4105,
            aliasClassName = "com.example.shortcuts.DownloadsLauncherShortcut",
            shortLabelRes = R.string.shortcut_downloads_short,
            longLabelRes = R.string.shortcut_downloads_long,
            descriptionRes = R.string.shortcut_downloads_desc
        ),
        LinkUpShortcutSpec(
            id = "shortcut_favorites",
            routeId = "quick_favorite",
            shortLabel = "Favorites",
            longLabel = "Open LinkUp Favorites",
            description = "Opens your saved Favorites list",
            iconResId = R.drawable.ic_shortcut_favorites,
            accentColor = Color(0xFFF59E0B),
            requestCode = 4106,
            aliasClassName = "com.example.shortcuts.FavoritesLauncherShortcut",
            shortLabelRes = R.string.shortcut_favorites_short,
            longLabelRes = R.string.shortcut_favorites_long,
            descriptionRes = R.string.shortcut_favorites_desc
        ),
        LinkUpShortcutSpec(
            id = "shortcut_cloud_storage",
            routeId = "quick_cloud_storage",
            shortLabel = "Cloud Storage",
            longLabel = "Open LinkUp Cloud Storage",
            description = "Opens Google Drive Cloud Storage accounts & files",
            iconResId = R.drawable.ic_shortcut_cloud_storage,
            accentColor = Color(0xFF06B6D4),
            requestCode = 4107,
            aliasClassName = "com.example.shortcuts.CloudStorageLauncherShortcut",
            shortLabelRes = R.string.shortcut_cloud_storage_short,
            longLabelRes = R.string.shortcut_cloud_storage_long,
            descriptionRes = R.string.shortcut_cloud_storage_desc,
            isVipOnly = true
        )
    )

    private val allowedRoutes: Set<String> = shortcuts.mapTo(mutableSetOf()) { it.routeId }

    fun findShortcutForComponent(
        className: String?,
        metadataRouteId: String? = null
    ): LinkUpShortcutSpec? {
        if (!metadataRouteId.isNullOrBlank()) {
            shortcuts.firstOrNull { it.routeId == metadataRouteId }?.let { return it }
        }
        if (!className.isNullOrBlank()) {
            return shortcuts.firstOrNull {
                it.aliasClassName == className || className.endsWith(".${it.aliasClassName.substringAfterLast('.')}")
            }
        }
        return null
    }

    fun createShortcutUri(routeId: String): Uri =
        Uri.parse("${BuildConfig.APPLICATION_ID}://$SHORTCUT_URI_HOST/$routeId")

    fun createShortcutIntent(context: Context, spec: LinkUpShortcutSpec): Intent =
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_SHORTCUT
            data = createShortcutUri(spec.routeId)
            putExtra(EXTRA_SHORTCUT_ROUTE, spec.routeId)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

    fun extractShortcutRoute(intent: Intent?): String? {
        if (intent == null) return null
        val fromExtra = intent.getStringExtra(EXTRA_SHORTCUT_ROUTE)?.trim()
        if (!fromExtra.isNullOrEmpty() && fromExtra in allowedRoutes) {
            return fromExtra
        }
        val uri = intent.data
        if (uri != null &&
            uri.scheme == BuildConfig.APPLICATION_ID &&
            uri.host == SHORTCUT_URI_HOST
        ) {
            val segment = uri.lastPathSegment?.trim()
            if (!segment.isNullOrEmpty() && segment in allowedRoutes) {
                return segment
            }
        }
        return null
    }

    fun clearShortcutExtras(intent: Intent?) {
        intent ?: return
        intent.removeExtra(EXTRA_SHORTCUT_ROUTE)
        if (intent.action == ACTION_OPEN_SHORTCUT) {
            intent.action = Intent.ACTION_MAIN
            if (intent.data?.host == SHORTCUT_URI_HOST) {
                intent.data = null
            }
        }
    }

    fun buildShortcutInfo(context: Context, spec: LinkUpShortcutSpec): ShortcutInfoCompat {
        val localized = LocaleHelper.withPersistedLocale(context)
        val shortLabel = if (spec.shortLabelRes != 0) localized.getString(spec.shortLabelRes) else spec.shortLabel
        val longLabel = if (spec.longLabelRes != 0) localized.getString(spec.longLabelRes) else spec.longLabel
        return ShortcutInfoCompat.Builder(localized, spec.id)
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithResource(localized, spec.iconResId))
            .setIntent(createShortcutIntent(localized, spec))
            .build()
    }

    fun registerDynamicShortcuts(context: Context) {
        try {
            val localized = LocaleHelper.withPersistedLocale(context)
            val maxAllowed = ShortcutManagerCompat.getMaxShortcutCountPerActivity(localized)
                .takeIf { it > 0 } ?: 4
            val dynamicList = shortcuts.take(maxAllowed).map { spec ->
                buildShortcutInfo(localized, spec)
            }
            ShortcutManagerCompat.setDynamicShortcuts(localized, dynamicList)
        } catch (_: Throwable) {
            // Some launchers/environments restrict dynamic shortcuts cleanly
        }
    }

    fun isRequestPinShortcutSupported(context: Context): Boolean =
        try {
            ShortcutManagerCompat.isRequestPinShortcutSupported(context)
        } catch (_: Throwable) {
            false
        }

    fun getPinnedShortcutIds(context: Context): Set<String> =
        try {
            ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED)
                .map { it.id }
                .toSet()
        } catch (_: Throwable) {
            emptySet()
        }

    fun requestPinShortcut(
        context: Context,
        spec: LinkUpShortcutSpec
    ): ShortcutPinRequestResult {
        val localized = LocaleHelper.withPersistedLocale(context)
        if (!isRequestPinShortcutSupported(localized)) {
            return ShortcutPinRequestResult.UnsupportedLauncher(spec)
        }
        val localizedShortLabel = if (spec.shortLabelRes != 0) {
            localized.getString(spec.shortLabelRes)
        } else {
            spec.shortLabel
        }
        return try {
            val shortcutInfo = buildShortcutInfo(localized, spec)
            val callbackIntent = Intent(localized, PinnedShortcutReceiver::class.java).apply {
                putExtra(EXTRA_PINNED_SHORTCUT_ID, spec.id)
                putExtra(EXTRA_PINNED_SHORTCUT_LABEL, localizedShortLabel)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val successCallback = PendingIntent.getBroadcast(
                localized,
                spec.requestCode,
                callbackIntent,
                flags
            )
            val launched = ShortcutManagerCompat.requestPinShortcut(
                localized,
                shortcutInfo,
                successCallback.intentSender
            )
            if (launched) {
                ShortcutPinRequestResult.ConfirmationPrompted(spec)
            } else {
                ShortcutPinRequestResult.Failed(
                    spec = spec,
                    reason = localized.getString(R.string.shortcut_pin_declined)
                )
            }
        } catch (e: Exception) {
            ShortcutPinRequestResult.Failed(
                spec = spec,
                reason = e.localizedMessage ?: localized.getString(R.string.shortcut_pin_unable)
            )
        }
    }
}
