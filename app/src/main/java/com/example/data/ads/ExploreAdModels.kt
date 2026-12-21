package com.example.data.ads

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class ExploreAdMediaType {
    IMAGE,
    BANNER,
    VIDEO;

    companion object {
        fun fromRaw(raw: String?): ExploreAdMediaType {
            return when (raw?.trim()?.lowercase()) {
                "image" -> IMAGE
                "video" -> VIDEO
                else -> BANNER
            }
        }
    }
}

/**
 * Remote-configurable advertisement displayed in the LinkUp Explore page for non-VIP users.
 *
 * Uses @Keep + @IgnoreExtraProperties + default values for crash-safe Firestore deserialization.
 * No client writes are permitted; ads are managed remotely via Firestore / Firebase Console.
 */
@Keep
@IgnoreExtraProperties
data class ExploreAd(
    @DocumentId
    val id: String = "",
    val mediaType: String = "banner",
    val title: String = "",
    val description: String = "",
    val mediaUrl: String = "",
    val thumbnailUrl: String = "",
    val ctaLabel: String = "",
    val targetUrl: String = "",
    val badgeLabel: String = "",
    val accentColorHex: String = "",
    val priority: Int = 0,
    val rotationSeconds: Int = DEFAULT_ROTATION_SECONDS,
    val active: Boolean = true,
    val startsAtMillis: Long = 0L,
    val endsAtMillis: Long = 0L
) {
    fun resolvedMediaType(): ExploreAdMediaType = ExploreAdMediaType.fromRaw(mediaType)

    fun safeTargetUrl(): String? = sanitizeHttpUrl(targetUrl)

    fun safeMediaUrl(): String? = sanitizeHttpUrl(mediaUrl)

    fun safeThumbnailUrl(): String? = sanitizeHttpUrl(thumbnailUrl)

    fun effectiveRotationMillis(): Long =
        rotationSeconds.coerceIn(MIN_ROTATION_SECONDS, MAX_ROTATION_SECONDS) * 1000L

    fun isWithinSchedule(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (startsAtMillis > 0L && nowMillis < startsAtMillis) return false
        if (endsAtMillis > 0L && nowMillis > endsAtMillis) return false
        return true
    }

    fun hasRenderableContent(): Boolean {
        return when (resolvedMediaType()) {
            ExploreAdMediaType.IMAGE -> safeMediaUrl() != null
            ExploreAdMediaType.VIDEO -> safeMediaUrl() != null
            ExploreAdMediaType.BANNER ->
                title.isNotBlank() ||
                    description.isNotBlank() ||
                    safeMediaUrl() != null ||
                    safeThumbnailUrl() != null
        }
    }

    fun isEligibleAt(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return id.isNotBlank() &&
            active &&
            isWithinSchedule(nowMillis) &&
            hasRenderableContent()
    }

    companion object {
        const val DEFAULT_ROTATION_SECONDS = 8
        const val MIN_ROTATION_SECONDS = 4
        const val MAX_ROTATION_SECONDS = 60

        /**
         * Strictly allows only http/https URLs so remote payloads can never trigger javascript:,
         * file:, content:, or arbitrary intent:// schemes.
         */
        fun sanitizeHttpUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val lower = trimmed.lowercase()
            if (!lower.startsWith("https://") && !lower.startsWith("http://")) return null
            return try {
                val uri = Uri.parse(trimmed)
                val scheme = uri.scheme?.lowercase()
                val host = uri.host
                if ((scheme == "https" || scheme == "http") && !host.isNullOrBlank()) trimmed else null
            } catch (_: Exception) {
                // Fallback for pure JVM tests where Uri.parse may behave differently
                if (trimmed.length > 10 && !trimmed.contains(" ")) trimmed else null
            }
        }
    }
}
