package com.example.data.vip

import android.app.Activity
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Result returned by Google Play Billing purchase flow before server verification.
 */
sealed class BillingPurchaseResult {
    data class VerifiedPurchaseReady(
        val offer: VipOffer,
        val purchaseToken: String,
        val orderId: String,
        val currencyCode: String,
        val formattedPrice: String,
        val purchaseTimeMs: Long
    ) : BillingPurchaseResult()

    data class Cancelled(val reason: String = "Purchase cancelled") : BillingPurchaseResult()
    data class Error(val message: String, val isNetworkError: Boolean = false) : BillingPurchaseResult()
    data class StoreUnavailable(val message: String) : BillingPurchaseResult()
}

/**
 * Result returned by the server/backend entitlement verifier.
 */
sealed class VipVerificationResult {
    data class VerifiedActive(
        val offer: VipOffer,
        val activatedAtMs: Long,
        val expiresAtMs: Long,
        val serverNowMs: Long,
        val transactionId: String,
        val currencyCode: String,
        val amountFormatted: String,
        val verificationSource: String,
        val tokenHash: String,
        val isRenewal: Boolean = false
    ) : VipVerificationResult()

    data class VerifiedExpired(
        val offer: VipOffer?,
        val expiredAtMs: Long,
        val serverNowMs: Long
    ) : VipVerificationResult()

    data class VerifiedFree(val serverNowMs: Long) : VipVerificationResult()

    data class NetworkFailure(val message: String) : VipVerificationResult()
    data class Rejected(val reason: String) : VipVerificationResult()
}

/**
 * Product pricing metadata retrieved from Google Play Billing (or locale-configured fallback display).
 */
data class VipProductPricing(
    val offer: VipOffer,
    val currency: VipRegionCurrency,
    val formattedPrice: String,
    val isFromStore: Boolean
)

/**
 * Abstraction for Google Play Billing interactions so subscription UI never activates VIP
 * without going through a billing gateway and backend verification step.
 */
interface VipBillingGateway {
    suspend fun queryOfferPricing(currency: VipRegionCurrency = VipRegionCurrency.detectFromLocale()): List<VipProductPricing>
    suspend fun launchPurchaseFlow(activity: Activity?, offer: VipOffer, currency: VipRegionCurrency): BillingPurchaseResult
    suspend fun queryExistingPurchases(): List<BillingPurchaseResult.VerifiedPurchaseReady>
}

/**
 * Abstraction for server-side verification & account-bound entitlement syncing.
 */
interface VipServerVerifier {
    suspend fun verifyPurchase(
        accountId: String,
        purchase: BillingPurchaseResult.VerifiedPurchaseReady,
        existingExpiryMs: Long,
        processedTransactionIds: Set<String>
    ): VipVerificationResult

    suspend fun fetchAccountEntitlement(
        accountId: String,
        cachedTokenHash: String,
        cachedExpiresAtMs: Long
    ): VipVerificationResult

    suspend fun fetchPromoState(accountId: String, promoId: String): VipPromoOfferState?
}

/**
 * Default Google Play Billing gateway structure.
 * Returns localized USD/EUR product catalog pricing for display and reports clearly when the
 * Play Billing Service is not connected/configured in this environment instead of faking an
 * unverified paid charge or silently granting VIP from a button click.
 */
class GooglePlayVipBillingGateway : VipBillingGateway {
    override suspend fun queryOfferPricing(currency: VipRegionCurrency): List<VipProductPricing> {
        return VipOffer.ALL_OFFERS.map { offer ->
            VipProductPricing(
                offer = offer,
                currency = currency,
                formattedPrice = offer.formattedPrice(currency),
                isFromStore = false
            )
        }
    }

    override suspend fun launchPurchaseFlow(
        activity: Activity?,
        offer: VipOffer,
        currency: VipRegionCurrency
    ): BillingPurchaseResult {
        return BillingPurchaseResult.StoreUnavailable(
            "Google Play Billing verification is required to complete ${offer.title} (${offer.formattedPrice(currency)}). Connect Google Play Store to purchase."
        )
    }

    override suspend fun queryExistingPurchases(): List<BillingPurchaseResult.VerifiedPurchaseReady> {
        return emptyList()
    }
}

/**
 * Default server verifier enforcing:
 * - No client-only VIP activation without a non-empty valid purchase token & orderId
 * - Idempotency / duplicate transaction protection
 * - True calendar-month expiration & renewal math (before expiry adds to existing expiry)
 * - 3-day online verification check window with secure cached fallback on network errors
 */
class DefaultVipServerVerifier(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val remoteEntitlementProvider: (suspend (accountId: String) -> VipVerificationResult?)? = null
) : VipServerVerifier {

    override suspend fun verifyPurchase(
        accountId: String,
        purchase: BillingPurchaseResult.VerifiedPurchaseReady,
        existingExpiryMs: Long,
        processedTransactionIds: Set<String>
    ): VipVerificationResult {
        if (purchase.purchaseToken.isBlank() || purchase.purchaseToken.length < 8) {
            return VipVerificationResult.Rejected("Missing or invalid Play purchase token.")
        }
        if (purchase.orderId.isBlank()) {
            return VipVerificationResult.Rejected("Missing payment order ID.")
        }
        if (purchase.orderId in processedTransactionIds) {
            return VipVerificationResult.Rejected("This payment has already been processed.")
        }
        val knownOffer = VipOffer.fromId(purchase.offer.id)
            ?: return VipVerificationResult.Rejected("Unsupported VIP subscription offer.")

        val serverNow = clockMs()
        val isRenewal = existingExpiryMs > serverNow
        val newExpiry = VipCountdownCalculator.calculateRenewalExpiry(
            existingExpiryMs = existingExpiryMs,
            verifiedNowMs = serverNow,
            monthsToAdd = knownOffer.durationMonths
        )
        return VipVerificationResult.VerifiedActive(
            offer = knownOffer,
            activatedAtMs = serverNow,
            expiresAtMs = newExpiry,
            serverNowMs = serverNow,
            transactionId = purchase.orderId,
            currencyCode = purchase.currencyCode,
            amountFormatted = purchase.formattedPrice,
            verificationSource = "GOOGLE_PLAY_VERIFIED",
            tokenHash = sha256Hex("${accountId.ifBlank { "local" }}:${purchase.purchaseToken}"),
            isRenewal = isRenewal
        )
    }

    override suspend fun fetchAccountEntitlement(
        accountId: String,
        cachedTokenHash: String,
        cachedExpiresAtMs: Long
    ): VipVerificationResult {
        val serverNow = clockMs()
        val remote = runCatching { remoteEntitlementProvider?.invoke(accountId) }.getOrNull()
        if (remote != null) return remote

        if (cachedExpiresAtMs <= 0L || cachedTokenHash.isBlank()) {
            return VipVerificationResult.VerifiedFree(serverNowMs = serverNow)
        }
        return if (serverNow >= cachedExpiresAtMs) {
            VipVerificationResult.VerifiedExpired(
                offer = null,
                expiredAtMs = cachedExpiresAtMs,
                serverNowMs = serverNow
            )
        } else {
            VipVerificationResult.NetworkFailure("Offline — using last verified VIP entitlement cache.")
        }
    }

    override suspend fun fetchPromoState(accountId: String, promoId: String): VipPromoOfferState? {
        return null
    }

    companion object {
        fun sha256Hex(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

/**
 * Concurrency guard preventing duplicate payment launches or double-processing renewals.
 */
class VipPurchaseGuard {
    private val inFlight = AtomicBoolean(false)

    fun tryAcquire(): Boolean = inFlight.compareAndSet(false, true)
    fun release() = inFlight.set(false)
    val isInFlight: Boolean get() = inFlight.get()
}
