package com.example.ui.screens.premium

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.vip.VipCountdown
import com.example.data.vip.VipCountdownCalculator
import com.example.data.vip.VipOffer
import com.example.data.vip.VipPaymentRecord
import com.example.data.vip.VipPromoOfferState
import com.example.data.vip.VipRegionCurrency
import com.example.ui.theme.DarkPrimaryBackground
import com.example.ui.theme.VipDarkCardSurface
import com.example.ui.theme.VipDarkElevatedSurface
import com.example.ui.theme.VipGold
import com.example.ui.theme.VipGoldBorder
import com.example.ui.theme.VipGoldBright
import com.example.ui.theme.VipGoldDark
import com.example.ui.theme.VipGoldLight
import com.example.ui.theme.VipGoldSoftBg

@Composable
fun VipCrownBadge(
    label: String = "VIP",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.horizontalGradient(listOf(VipGoldDark, VipGold, VipGoldLight))
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_crown),
            contentDescription = label,
            tint = Color(0xFF0A1428),
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFF0A1428),
            letterSpacing = 0.5.sp
        )
    }
}

/**
 * Displays the real-time calendar-accurate VIP countdown in 3 separate units:
 * MONTHS | DAYS | HOURS
 * - Hides MONTHS when remaining time < 1 month.
 * - Shows HOURS clearly when remaining time < 1 day.
 * - Displays EXPIRED immediately when time has elapsed.
 * - Always shows the verified expiration date below.
 */
@Composable
fun VipCountdownTimerCard(
    countdown: VipCountdown,
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val isGolden = com.example.ui.theme.LocalIsGoldenTheme.current
    val cardBg = when {
        isGolden -> com.example.ui.theme.GoldenSecondaryBackground
        isDark -> VipDarkCardSurface
        else -> Color(0xFF0A1D3D)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (countdown.isExpired) Color(0xFFEF4444).copy(alpha = 0.65f) else VipGoldBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("vip_countdown_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_crown),
                    contentDescription = null,
                    tint = if (countdown.isExpired) Color(0xFFF87171) else VipGoldLight,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (countdown.isExpired) "VIP MEMBERSHIP EXPIRED" else "VIP TIME REMAINING",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = if (countdown.isExpired) Color(0xFFF87171) else VipGoldBright
                )
            }

            if (countdown.isExpired) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.18f))
                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                        .testTag("vip_countdown_expired_badge")
                ) {
                    Text(
                        text = "EXPIRED",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFFCA5A5),
                        letterSpacing = 1.5.sp
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (countdown.showMonths) {
                        CountdownUnitBox(
                            value = countdown.months.toString().padStart(2, '0'),
                            label = "MONTHS",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vip_countdown_months")
                        )
                    }
                    if (countdown.showDays) {
                        CountdownUnitBox(
                            value = countdown.days.toString().padStart(2, '0'),
                            label = "DAYS",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vip_countdown_days")
                        )
                    }
                    CountdownUnitBox(
                        value = countdown.hours.toString().padStart(2, '0'),
                        label = "HOURS",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vip_countdown_hours")
                    )
                }
            }

            Text(
                text = if (countdown.expiryEpochMs > 0L) {
                    if (countdown.isExpired) "Expired on ${countdown.formattedExpiryDate}"
                    else "Expires on ${countdown.formattedExpiryDate}"
                } else {
                    "No active VIP expiration date"
                },
                fontSize = 12.sp,
                color = Color(0xFFA5C5E8),
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("vip_countdown_expiry_date")
            )
        }
    }
}

@Composable
private fun CountdownUnitBox(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(VipDarkElevatedSurface)
            .border(1.dp, VipGoldBorder.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            color = VipGoldLight
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFA5C5E8),
            letterSpacing = 0.6.sp
        )
    }
}

/**
 * Completely separate promotional offer countdown timer.
 * Never activates or charges a paid VIP plan and never resets when closed/reopened.
 */
@Composable
fun VipPromoCountdownBanner(
    promoState: VipPromoOfferState?,
    nowMs: Long,
    onOpenPromo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isExpired = promoState?.isExpired == true
    val remainingText = if (promoState != null) {
        VipCountdownCalculator.formatPromoRemaining(nowMs, promoState.expiresAtMs)
    } else {
        "Tap to view"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isExpired) Color(0xFF1E293B).copy(alpha = 0.85f) else VipGoldSoftBg,
        border = BorderStroke(
            1.dp,
            if (isExpired) Color(0xFF64748B).copy(alpha = 0.4f) else VipGold.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenPromo)
            .testTag("vip_promo_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isExpired) Color(0xFF334155) else VipGold.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isExpired) Icons.Default.AccessTime else Icons.Default.LocalOffer,
                    contentDescription = null,
                    tint = if (isExpired) Color(0xFF94A3B8) else VipGoldLight,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isExpired) "Promotional Window Ended" else "Promotional Offer Timer",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isExpired) {
                        "Standard VIP Monthly, 6 Months & Yearly offers remain available."
                    } else {
                        "Independent timer — does not activate or charge any plan."
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isExpired) Color(0xFF475569) else VipDarkCardSurface,
                border = BorderStroke(1.dp, if (isExpired) Color.Transparent else VipGoldBorder)
            ) {
                Text(
                    text = remainingText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isExpired) Color.White else VipGoldLight,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .testTag("vip_promo_timer_text")
                )
            }
        }
    }
}

@Composable
fun VipOfferCard(
    offer: VipOffer,
    currency: VipRegionCurrency,
    isSelected: Boolean,
    isActiveCurrentOffer: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val cardBg = when {
        isSelected && isDark -> VipDarkElevatedSurface
        isSelected -> Color(0xFFFFFBEB)
        isDark -> VipDarkCardSurface
        else -> Color.White
    }
    val borderColor = when {
        isSelected -> VipGoldLight
        isActiveCurrentOffer -> Color(0xFF10B981)
        isDark -> Color(0xFF1E3A8A).copy(alpha = 0.65f)
        else -> Color(0xFFCBD5E1)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 4.dp else 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(if (isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .testTag("vip_offer_card_${offer.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isSelected) VipGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = offer.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isActiveCurrentOffer) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF10B981).copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF10B981),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${offer.durationMonths} month${if (offer.durationMonths > 1) "s" else ""} • All VIP tools & benefits",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = offer.formattedPrice(currency),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isDark) VipGoldLight else VipGoldDark
                    )
                    Text(
                        text = offer.formattedDualPrice(),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (offer.badgeLabel != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (offer == VipOffer.VIP_YEARLY) VipGold else Color(0xFF087CF0),
                    modifier = Modifier.padding(start = 32.dp)
                ) {
                    Text(
                        text = offer.badgeLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = if (offer == VipOffer.VIP_YEARLY) Color(0xFF0A1428) else Color.White,
                        letterSpacing = 0.5.sp,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("vip_offer_badge_${offer.id}")
                    )
                }
            }
        }
    }
}

@Composable
fun VipBenefitRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isUnlocked: Boolean,
    badge: String? = null,
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isDark) Color(0xFF0E1F3A).copy(alpha = 0.72f)
                else Color(0xFFF1F5F9)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(VipGold.copy(alpha = if (isUnlocked) 0.22f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDark) VipGoldLight else VipGoldDark,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = VipGoldSoftBg,
                        border = BorderStroke(1.dp, VipGoldBorder)
                    ) {
                        Text(
                            text = badge,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDark) VipGoldLight else VipGoldDark,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isUnlocked) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Unlocked",
                tint = Color(0xFF10B981),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun VipPaymentHistoryCard(
    records: List<VipPaymentRecord>,
    modifier: Modifier = Modifier
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) VipDarkCardSurface else Color.White,
        border = BorderStroke(1.dp, if (com.example.ui.theme.LocalIsGoldenTheme.current) com.example.ui.theme.GoldenDivider else if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.5f) else Color(0xFFE2E8F0)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("vip_payment_history_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Payment History",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (records.isEmpty()) {
                Text(
                    text = "No verified VIP payments recorded yet.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                records.take(10).forEach { item ->
                    val offerLabel = VipOffer.fromId(item.offerId)?.title ?: item.offerId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDark) VipDarkElevatedSurface else Color(0xFFF8FAFC))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = offerLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${VipCountdownCalculator.formatDate(item.purchasedAtMs)} • ${item.status}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = item.amountFormatted.ifBlank { item.currencyCode },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isDark) VipGoldLight else VipGoldDark
                        )
                    }
                }
            }
        }
    }
}
