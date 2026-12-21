package com.example.data.ads

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Dynamic remote advertisement repository backed by Firebase Firestore (`/advertisements`)
 * with local SharedPreferences caching and graceful fallback when offline or unavailable.
 *
 * - Read-only from clients: remote ads are updated in Firestore without requiring an app update.
 * - Zero network usage for VIP members (listener is detached while VIP is active).
 * - Never injects hardcoded/fake ads: if no eligible remote or cached ads exist, emits an empty list
 *   so the Explore Advertisement Widget hides completely.
 */
class ExploreAdRepository internal constructor(
    context: Context,
    private val firestoreProvider: () -> FirebaseFirestore? = {
        runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    },
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _ads = MutableStateFlow<List<ExploreAd>>(emptyList())
    val ads: StateFlow<List<ExploreAd>> = _ads.asStateFlow()

    private val _failedAdIds = MutableStateFlow<Set<String>>(emptySet())
    val failedAdIds: StateFlow<Set<String>> = _failedAdIds.asStateFlow()

    private var listenerRegistration: ListenerRegistration? = null
    private var isObserving = false

    init {
        hydrateFromCache()
    }

    fun startObserving(isVip: Boolean) {
        if (isVip) {
            stopObserving()
            return
        }
        hydrateFromCache()
        if (isObserving) return
        val db = firestoreProvider() ?: return
        isObserving = true
        try {
            listenerRegistration = db.collection(COLLECTION_NAME)
                .whereEqualTo("active", true)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, COLLECTION_NAME)
                        // Keep any still-valid cached ads; if cache is empty widget stays hidden.
                        pruneExpiredFromState()
                        return@addSnapshotListener
                    }
                    val now = clock()
                    val parsed = snapshot?.documents
                        ?.mapNotNull { parseDocument(it) }
                        ?.filter { it.isEligibleAt(now) }
                        ?.sortedWith(compareBy<ExploreAd> { it.priority }.thenBy { it.id })
                        .orEmpty()

                    applyRemoteAds(parsed, now)
                }
        } catch (e: Exception) {
            isObserving = false
            Log.w(TAG, "Unable to attach advertisements listener: ${e.message}")
            pruneExpiredFromState()
        }
    }

    fun stopObserving() {
        runCatching { listenerRegistration?.remove() }
        listenerRegistration = null
        isObserving = false
    }

    fun markAdUnavailable(adId: String) {
        if (adId.isBlank()) return
        val updated = _failedAdIds.value + adId
        _failedAdIds.value = updated
    }

    fun clearFailedAds() {
        _failedAdIds.value = emptySet()
    }

    fun getAvailableAds(nowMillis: Long = clock()): List<ExploreAd> {
        val failed = _failedAdIds.value
        return _ads.value.filter { it.id !in failed && it.isEligibleAt(nowMillis) }
    }

    internal fun applyRemoteAds(remoteAds: List<ExploreAd>, nowMillis: Long = clock()) {
        val eligible = remoteAds
            .filter { it.isEligibleAt(nowMillis) }
            .sortedWith(compareBy<ExploreAd> { it.priority }.thenBy { it.id })
        val previousIds = _ads.value.map { it.id }.toSet()
        val nextIds = eligible.map { it.id }.toSet()
        _ads.value = eligible
        if (previousIds != nextIds) {
            // Reset failure state for newly added or updated ad sets
            _failedAdIds.value = _failedAdIds.value.intersect(nextIds)
        }
        saveCache(eligible, nowMillis)
    }

    private fun pruneExpiredFromState() {
        val now = clock()
        val filtered = _ads.value.filter { it.isEligibleAt(now) }
        if (filtered.size != _ads.value.size) {
            _ads.value = filtered
        }
    }

    private fun hydrateFromCache() {
        val now = clock()
        val cachedAt = prefs.getLong(KEY_CACHED_AT_MS, 0L)
        val rawJson = prefs.getString(KEY_CACHED_ADS_JSON, null)
        if (rawJson.isNullOrBlank() || cachedAt <= 0L || (now - cachedAt) > cacheTtlMs) {
            return
        }
        val restored = deserializeAds(rawJson)
            .filter { it.isEligibleAt(now) }
            .sortedWith(compareBy<ExploreAd> { it.priority }.thenBy { it.id })
        if (_ads.value.isEmpty() && restored.isNotEmpty()) {
            _ads.value = restored
        } else if (restored.isEmpty() && _ads.value.isNotEmpty()) {
            pruneExpiredFromState()
        }
    }

    private fun saveCache(items: List<ExploreAd>, nowMillis: Long) {
        runCatching {
            prefs.edit()
                .putString(KEY_CACHED_ADS_JSON, serializeAds(items))
                .putLong(KEY_CACHED_AT_MS, nowMillis)
                .apply()
        }
    }

    private fun parseDocument(doc: DocumentSnapshot): ExploreAd? {
        return runCatching {
            val data = doc.data ?: return null
            val startsAt = extractMillis(data["startsAtMillis"] ?: data["startsAt"])
            val endsAt = extractMillis(data["endsAtMillis"] ?: data["endsAt"])
            ExploreAd(
                id = doc.id,
                mediaType = (data["mediaType"] as? String).orEmpty().ifBlank { "banner" },
                title = (data["title"] as? String).orEmpty().trim().take(MAX_TITLE_LEN),
                description = (data["description"] as? String).orEmpty().trim().take(MAX_DESC_LEN),
                mediaUrl = (data["mediaUrl"] as? String).orEmpty().trim(),
                thumbnailUrl = (data["thumbnailUrl"] as? String).orEmpty().trim(),
                ctaLabel = (data["ctaLabel"] as? String).orEmpty().trim().take(MAX_CTA_LEN),
                targetUrl = (data["targetUrl"] as? String).orEmpty().trim(),
                badgeLabel = (data["badgeLabel"] as? String).orEmpty().trim().take(MAX_BADGE_LEN),
                accentColorHex = (data["accentColorHex"] as? String).orEmpty().trim(),
                priority = (data["priority"] as? Number)?.toInt() ?: 0,
                rotationSeconds = ((data["rotationSeconds"] as? Number)?.toInt()
                    ?: ExploreAd.DEFAULT_ROTATION_SECONDS)
                    .coerceIn(ExploreAd.MIN_ROTATION_SECONDS, ExploreAd.MAX_ROTATION_SECONDS),
                active = data["active"] as? Boolean ?: false,
                startsAtMillis = startsAt,
                endsAtMillis = endsAt
            )
        }.getOrNull()
    }

    private fun extractMillis(raw: Any?): Long {
        return when (raw) {
            is Timestamp -> raw.toDate().time
            is Number -> raw.toLong().coerceAtLeast(0L)
            else -> 0L
        }
    }

    companion object {
        private const val TAG = "ExploreAdRepository"
        const val COLLECTION_NAME = "advertisements"
        private const val PREFS_NAME = "linkup_explore_ads_cache_v1"
        private const val KEY_CACHED_ADS_JSON = "cached_ads_json"
        private const val KEY_CACHED_AT_MS = "cached_at_ms"
        const val DEFAULT_CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours

        private const val MAX_TITLE_LEN = 100
        private const val MAX_DESC_LEN = 220
        private const val MAX_CTA_LEN = 32
        private const val MAX_BADGE_LEN = 20

        @Volatile
        private var INSTANCE: ExploreAdRepository? = null

        fun getInstance(context: Context): ExploreAdRepository {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && existing.appContext === appCtx) {
                return existing
            }
            return synchronized(this) {
                val cur = INSTANCE
                if (cur != null && cur.appContext === appCtx) {
                    cur
                } else {
                    ExploreAdRepository(appCtx).also { INSTANCE = it }
                }
            }
        }

        internal fun serializeAds(items: List<ExploreAd>): String {
            val arr = JSONArray()
            items.forEach { ad ->
                arr.put(
                    JSONObject().apply {
                        put("id", ad.id)
                        put("mediaType", ad.mediaType)
                        put("title", ad.title)
                        put("description", ad.description)
                        put("mediaUrl", ad.mediaUrl)
                        put("thumbnailUrl", ad.thumbnailUrl)
                        put("ctaLabel", ad.ctaLabel)
                        put("targetUrl", ad.targetUrl)
                        put("badgeLabel", ad.badgeLabel)
                        put("accentColorHex", ad.accentColorHex)
                        put("priority", ad.priority)
                        put("rotationSeconds", ad.rotationSeconds)
                        put("active", ad.active)
                        put("startsAtMillis", ad.startsAtMillis)
                        put("endsAtMillis", ad.endsAtMillis)
                    }
                )
            }
            return arr.toString()
        }

        internal fun deserializeAds(raw: String): List<ExploreAd> {
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(
                            ExploreAd(
                                id = obj.optString("id"),
                                mediaType = obj.optString("mediaType", "banner"),
                                title = obj.optString("title"),
                                description = obj.optString("description"),
                                mediaUrl = obj.optString("mediaUrl"),
                                thumbnailUrl = obj.optString("thumbnailUrl"),
                                ctaLabel = obj.optString("ctaLabel"),
                                targetUrl = obj.optString("targetUrl"),
                                badgeLabel = obj.optString("badgeLabel"),
                                accentColorHex = obj.optString("accentColorHex"),
                                priority = obj.optInt("priority", 0),
                                rotationSeconds = obj.optInt(
                                    "rotationSeconds",
                                    ExploreAd.DEFAULT_ROTATION_SECONDS
                                ),
                                active = obj.optBoolean("active", false),
                                startsAtMillis = obj.optLong("startsAtMillis", 0L),
                                endsAtMillis = obj.optLong("endsAtMillis", 0L)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
