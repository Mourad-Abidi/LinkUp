package com.example.data.vip

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Calendar-accurate VIP countdown & renewal calculator.
 * Handles 28/29/30/31-day months and leap years properly (never assumes fixed 30-day months).
 * Works across all API levels supported by LinkUp (minSdk 24+).
 */
object VipCountdownCalculator {
    private const val MS_PER_HOUR = 60L * 60L * 1000L

    /**
     * Adds exact calendar months to [baseEpochMs], clamping the day of month cleanly
     * (e.g., Jan 31 + 1 month -> Feb 28 or Feb 29 in a leap year).
     */
    fun addCalendarMonths(
        baseEpochMs: Long,
        monthsToAdd: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (monthsToAdd <= 0) return baseEpochMs
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = baseEpochMs
            add(Calendar.MONTH, monthsToAdd)
        }
        return cal.timeInMillis
    }

    /**
     * Calculates renewal expiration:
     * - If renewing BEFORE expiration ([existingExpiryMs] > [verifiedNowMs]), extends from [existingExpiryMs].
     * - If renewing AFTER expiration or fresh activation, starts from [verifiedNowMs].
     */
    fun calculateRenewalExpiry(
        existingExpiryMs: Long,
        verifiedNowMs: Long,
        monthsToAdd: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val base = if (existingExpiryMs > verifiedNowMs) existingExpiryMs else verifiedNowMs
        return addCalendarMonths(base, monthsToAdd, timeZone)
    }

    /**
     * Computes remaining calendar MONTHS | DAYS | HOURS between [nowEpochMs] and [expiryEpochMs].
     */
    fun calculateCountdown(
        nowEpochMs: Long,
        expiryEpochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.getDefault()
    ): VipCountdown {
        val formattedDate = formatDate(expiryEpochMs, timeZone, locale)
        if (expiryEpochMs <= 0L || nowEpochMs >= expiryEpochMs) {
            return VipCountdown(
                months = 0,
                days = 0,
                hours = 0,
                isExpired = true,
                expiryEpochMs = expiryEpochMs,
                formattedExpiryDate = formattedDate
            )
        }

        val cursor = Calendar.getInstance(timeZone).apply { timeInMillis = nowEpochMs }
        val target = Calendar.getInstance(timeZone).apply { timeInMillis = expiryEpochMs }

        var months = 0
        while (true) {
            val next = (cursor.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            if (next.timeInMillis <= target.timeInMillis) {
                cursor.timeInMillis = next.timeInMillis
                months++
            } else {
                break
            }
        }

        var days = 0
        while (true) {
            val next = (cursor.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
            if (next.timeInMillis <= target.timeInMillis) {
                cursor.timeInMillis = next.timeInMillis
                days++
            } else {
                break
            }
        }

        val remainingMs = (target.timeInMillis - cursor.timeInMillis).coerceAtLeast(0L)
        val hours = (remainingMs / MS_PER_HOUR).toInt()

        return VipCountdown(
            months = months,
            days = days,
            hours = hours,
            isExpired = false,
            expiryEpochMs = expiryEpochMs,
            formattedExpiryDate = formattedDate
        )
    }

    /**
     * Formats promotional timer remaining time as HH:MM:SS (or DDd HHh MMm when >= 24h).
     */
    fun formatPromoRemaining(nowEpochMs: Long, promoExpiryMs: Long): String {
        val diff = promoExpiryMs - nowEpochMs
        if (diff <= 0L) return "Expired"
        val totalSeconds = diff / 1000L
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (days > 0L) {
            String.format(Locale.US, "%dd %02dh %02dm", days, hours, minutes)
        } else {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        }
    }

    fun formatDate(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        if (epochMs <= 0L) return "—"
        val sdf = SimpleDateFormat("MMM dd, yyyy", locale).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(epochMs))
    }

    fun formatDateTime(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        if (epochMs <= 0L) return "—"
        val sdf = SimpleDateFormat("MMM dd, yyyy • HH:mm", locale).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(epochMs))
    }
}
