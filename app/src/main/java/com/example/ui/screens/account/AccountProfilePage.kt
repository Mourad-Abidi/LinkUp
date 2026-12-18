package com.example.ui.screens.account

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firebase.signOutFirebase
import com.example.data.local.VaultManager
import com.example.data.model.FileCategory
import com.example.data.model.StorageDevice
import com.example.ui.components.FirebaseCloudSyncCard
import com.example.ui.components.GlassmorphicBadge
import com.example.ui.screens.toolpages.ToolPageLayout
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.LocalAppPreferences
import kotlinx.coroutines.delay

@Composable
fun AccountProfilePage(
    vaultManager: VaultManager,
    storageDevices: List<StorageDevice>,
    categoryBreakdown: Map<FileCategory, Long> = emptyMap(),
    onCleanCache: () -> Unit = {},
    onOpenStorageAnalyzer: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    authManager: com.example.data.local.AuthManager? = null,
    onOpenLogin: () -> Unit = {},
    onOpenSignUp: () -> Unit = {},
    onLogout: () -> Unit = {},
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    twoFactorEnabled: Boolean = true,
    onToggleTwoFactor: (Boolean) -> Unit = {},
    connectedExternalCount: Int = 0
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background == DarkPrimaryBackground
    val primaryColor = LocalAppPreferences.current.accentColor

    BackHandler { onBack() }

    val user = authManager?.currentUser?.collectAsState()?.value
    val guestLabel = stringResource(R.string.settings_guest_user)
    var fullName by remember(user, guestLabel) { mutableStateOf(user?.fullName ?: guestLabel) }
    val email = user?.email ?: stringResource(R.string.account_not_signed_in)
    var username by remember(user) { mutableStateOf(user?.username ?: "guest") }
    val dateJoined = user?.dateJoined ?: stringResource(R.string.account_not_registered)
    val displayAccountId = user?.formattedAccountId()
    val exactAccountId = user?.exactNumericAccountId()
    var accountIdCopiedVisible by remember { mutableStateOf(false) }
    var isEditingProfile by remember { mutableStateOf(false) }

    var currentSelectedPlan by remember { mutableStateOf(vaultManager.getSelectedPlanId()) }
    var activeDeviceSlots by remember { mutableStateOf(vaultManager.getDeviceSlotCount()) }
    var isTimeOfferActive by remember { mutableStateOf(vaultManager.isTimeOfferActive()) }
    var activeOfferId by remember { mutableStateOf(vaultManager.getActiveOfferId()) }
    var remainingFormatted by remember { mutableStateOf(vaultManager.getOfferRemainingFormatted()) }
    var renewalFormatted by remember { mutableStateOf(vaultManager.getFormattedExpiryDate()) }

    var isPremiumActive by remember { mutableStateOf(vaultManager.isPremiumActive()) }
    var isExpired by remember { mutableStateOf(vaultManager.isSubscriptionExpired()) }

    val refreshAccountSubState = {
        isPremiumActive = vaultManager.isPremiumActive()
        isExpired = vaultManager.isSubscriptionExpired()
        isTimeOfferActive = vaultManager.isTimeOfferActive()
        activeOfferId = vaultManager.getActiveOfferId()
        currentSelectedPlan = vaultManager.getSelectedPlanId()
        activeDeviceSlots = vaultManager.getDeviceSlotCount()
        remainingFormatted = vaultManager.getOfferRemainingFormatted()
        renewalFormatted = vaultManager.getFormattedExpiryDate()
    }

    // Storage calculation from actual StorageDevice
    val primaryDevice = storageDevices.firstOrNull()
    val totalBytes = primaryDevice?.totalBytes ?: 0L
    val freeBytes = primaryDevice?.freeBytes ?: 0L
    val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
    val usedPercent = if (totalBytes > 0) ((usedBytes.toFloat() / totalBytes.toFloat()) * 100).toInt() else 0

    ToolPageLayout(
        title = stringResource(R.string.subpage_account_title),
        subtitle = stringResource(R.string.account_subtitle),
        icon = Icons.Default.Person,
        iconBg = Color(0xFF0284C7),
        onBack = onBack
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("account_profile_page"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // 1. PROFILE HERO CARD
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDark) Color(0xFF0F1E36).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.95f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.5f) else Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Avatar Box
                            Box(
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, primaryColor, CircleShape)
                                    .clickable { onShowMessage(context.getString(R.string.account_avatar_picker_msg)) },
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = R.drawable.img_pic_mountain,
                                    contentDescription = stringResource(R.string.topbar_avatar_desc),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = fullName,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (user != null) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = stringResource(R.string.account_verified_desc),
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = email,
                                    fontSize = 12.sp,
                                    color = primaryColor,
                                    fontWeight = FontWeight.Medium
                                )

                                Text(
                                    text = if (user != null) {
                                        stringResource(R.string.account_handle_fmt, username)
                                    } else {
                                        guestLabel
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (isPremiumActive) Color(0xFF10B981).copy(alpha = 0.15f)
                                                else Color(0xFF0284C7).copy(alpha = 0.15f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isPremiumActive) stringResource(R.string.account_pro_active) else stringResource(R.string.account_free_tier),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPremiumActive) Color(0xFF10B981) else Color(0xFF0284C7)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))

                                    Text(
                                        text = if (user != null) stringResource(R.string.account_joined_date, dateJoined) else stringResource(R.string.account_sign_in_or_create),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (user != null) {
                                OutlinedButton(
                                    onClick = { isEditingProfile = !isEditingProfile },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (isEditingProfile) stringResource(R.string.action_done) else stringResource(R.string.action_edit), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = onOpenLogin,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("account_profile_header_signin_button")
                                ) {
                                    Text(stringResource(R.string.settings_sign_in), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Inline Profile Edit Fields
                        if (isEditingProfile) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(primaryColor.copy(alpha = 0.06f))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = fullName,
                                    onValueChange = { fullName = it },
                                    label = { Text(stringResource(R.string.account_full_name), fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = { Text(stringResource(R.string.account_username), fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                Button(
                                    onClick = {
                                        val res = authManager?.updateProfile(fullName, username)
                                        if (res == null || res.isSuccess) {
                                            isEditingProfile = false
                                            onShowMessage(context.getString(R.string.account_profile_updated))
                                        } else {
                                            onShowMessage(res.exceptionOrNull()?.message ?: context.getString(R.string.account_profile_update_failed))
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.account_save_changes), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Account ID Section (6-digit padded display; copies exact numerical ID)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(primaryColor.copy(alpha = 0.08f))
                                .border(1.dp, primaryColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("account_id_section"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.account_id_label),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = displayAccountId ?: stringResource(R.string.account_id_unavailable),
                                    fontSize = if (displayAccountId != null) 18.sp else 12.sp,
                                    fontWeight = if (displayAccountId != null) FontWeight.ExtraBold else FontWeight.Medium,
                                    fontFamily = if (displayAccountId != null) FontFamily.Monospace else FontFamily.Default,
                                    letterSpacing = if (displayAccountId != null) 2.sp else 0.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("account_id_value")
                                )
                                if (accountIdCopiedVisible) {
                                    Text(
                                        text = stringResource(R.string.account_id_copied_msg),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF10B981),
                                        modifier = Modifier.testTag("account_id_copied_feedback")
                                    )
                                }
                            }

                            if (exactAccountId != null) {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Account ID", exactAccountId))
                                        val msg = context.getString(R.string.account_id_copied_msg)
                                        accountIdCopiedVisible = true
                                        onShowMessage(msg)
                                        coroutineScope.launch {
                                            delay(2500L)
                                            accountIdCopiedVisible = false
                                        }
                                    },
                                    modifier = Modifier.testTag("account_id_copy_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = stringResource(R.string.account_id_copy_desc),
                                        tint = primaryColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // 4 Mini Key Metrics
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AccountMetricItem(stringResource(R.string.account_metric_joined), dateJoined)
                            AccountMetricItem(stringResource(R.string.account_metric_account), if (user != null) stringResource(R.string.account_metric_verified) else stringResource(R.string.account_metric_guest))
                            AccountMetricItem(stringResource(R.string.account_metric_security), if (twoFactorEnabled) stringResource(R.string.account_metric_2fa_active) else stringResource(R.string.account_metric_2fa_off))
                            AccountMetricItem(stringResource(R.string.account_metric_storage), stringResource(R.string.account_metric_sources, storageDevices.size + connectedExternalCount))
                        }
                    }
                }
            }

            // 2. SUBSCRIPTION & PREMIUM SITUATIONS CARD
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDark) Color(0xFF0F1E36).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.95f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isPremiumActive) Color(0xFF2563EB).copy(alpha = 0.6f) else Color(0xFFE2E8F0),
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF7C3AED)))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Diamond, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(stringResource(R.string.account_sub_status), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (isExpired) stringResource(R.string.account_expired_plan) else if (isPremiumActive) stringResource(R.string.account_pro_suite) else stringResource(R.string.account_free_plan),
                                        fontSize = 11.sp,
                                        color = if (isPremiumActive) Color(0xFF10B981) else primaryColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (isExpired) Color(0xFFF59E0B)
                                        else if (isPremiumActive) Color(0xFF10B981)
                                        else Color(0xFF0284C7)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = if (isExpired) stringResource(R.string.account_badge_expired) else if (isPremiumActive) stringResource(R.string.account_badge_active) else stringResource(R.string.account_badge_free),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        }

                        // Subscription Situation Details
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(primaryColor.copy(alpha = 0.05f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // 7 Days Free Trial Highlight Banner
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isTimeOfferActive) Color(0xFF10B981).copy(alpha = 0.12f)
                                        else Color(0xFFF59E0B).copy(alpha = 0.12f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isTimeOfferActive) Color(0xFF10B981).copy(alpha = 0.3f)
                                        else Color(0xFFF59E0B).copy(alpha = 0.3f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        if (isTimeOfferActive) Icons.Default.CheckCircle else Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = if (isTimeOfferActive) Color(0xFF10B981) else Color(0xFFF59E0B),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isTimeOfferActive)
                                            stringResource(R.string.account_trial_active_fmt, remainingFormatted)
                                        else
                                            stringResource(R.string.account_offer_expired_reopened),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTimeOfferActive) Color(0xFF10B981) else Color(0xFFF59E0B)
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.account_current_active_plan), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(vaultManager.getSelectedPlanTitle(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.account_sub_price), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(vaultManager.getSelectedPlanPrice(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = primaryColor)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.account_time_remaining), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = remainingFormatted,
                                    fontSize = 11.sp,
                                    color = if (isTimeOfferActive) Color(0xFF10B981) else Color(0xFFF59E0B),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.account_next_expiry), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(renewalFormatted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.account_other_offers_status), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (isTimeOfferActive) stringResource(R.string.account_locked_until_expiry) else stringResource(R.string.account_reopened_available),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTimeOfferActive) Color(0xFFF59E0B) else Color(0xFF10B981)
                                )
                            }
                        }

                        // Subscription Plans Selection Cards
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.account_subscription_plans), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (isTimeOfferActive) stringResource(R.string.account_active_offer_running) else stringResource(R.string.account_offers_reopened),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isTimeOfferActive) primaryColor else Color(0xFF10B981)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Plan 1: 1 Month for $4.99
                            val isP1Active = isTimeOfferActive && (activeOfferId == "PLAN_1_MONTH")
                            val isP1Locked = isTimeOfferActive && (activeOfferId != "PLAN_1_MONTH")
                            ProfilePlanOptionCard(
                                title = stringResource(R.string.account_plan_1m_title),
                                price = "$4.99",
                                duration = stringResource(R.string.account_plan_1m_desc),
                                trialNote = stringResource(R.string.account_first_7_days_free),
                                savingsBadge = null,
                                isSelected = currentSelectedPlan == "PLAN_1_MONTH",
                                isCurrentActive = isP1Active,
                                isLocked = isP1Locked,
                                lockNotice = stringResource(R.string.account_unavailable_until_expiry),
                                onClick = {
                                    if (isP1Locked) {
                                        onShowMessage(context.getString(R.string.account_other_offers_locked_msg))
                                    } else if (!isTimeOfferActive) {
                                        vaultManager.activateOffer("PLAN_1_MONTH")
                                        refreshAccountSubState()
                                        onShowMessage(context.getString(R.string.account_plan_1m_activated))
                                    } else {
                                        onShowMessage(context.getString(R.string.account_plan_1m_active_msg, remainingFormatted))
                                    }
                                }
                            )

                            // Plan 2: 2 Months + 1 Free Month for $9.99
                            val isP2Active = isTimeOfferActive && (activeOfferId == "PLAN_3_MONTHS")
                            val isP2Locked = isTimeOfferActive && (activeOfferId != "PLAN_3_MONTHS")
                            ProfilePlanOptionCard(
                                title = stringResource(R.string.account_plan_3m_title),
                                price = "$9.99",
                                duration = stringResource(R.string.account_plan_3m_desc),
                                trialNote = stringResource(R.string.account_first_7_days_free),
                                savingsBadge = stringResource(R.string.account_plan_3m_badge),
                                isSelected = currentSelectedPlan == "PLAN_3_MONTHS",
                                isCurrentActive = isP2Active,
                                isLocked = isP2Locked,
                                lockNotice = stringResource(R.string.account_unavailable_until_expiry),
                                onClick = {
                                    if (isP2Locked) {
                                        onShowMessage(context.getString(R.string.account_other_offers_locked_msg))
                                    } else if (!isTimeOfferActive) {
                                        vaultManager.activateOffer("PLAN_3_MONTHS")
                                        refreshAccountSubState()
                                        onShowMessage(context.getString(R.string.account_plan_3m_activated))
                                    } else {
                                        onShowMessage(context.getString(R.string.account_plan_3m_active_msg, remainingFormatted))
                                    }
                                }
                            )

                            // Plan 3: 6 Months for $19.99
                            val isP3Active = isTimeOfferActive && (activeOfferId == "PLAN_6_MONTHS")
                            val isP3Locked = isTimeOfferActive && (activeOfferId != "PLAN_6_MONTHS")
                            ProfilePlanOptionCard(
                                title = stringResource(R.string.account_plan_6m_title),
                                price = "$19.99",
                                duration = stringResource(R.string.account_plan_6m_desc),
                                trialNote = stringResource(R.string.account_first_7_days_free),
                                savingsBadge = stringResource(R.string.account_plan_6m_badge),
                                isSelected = currentSelectedPlan == "PLAN_6_MONTHS",
                                isCurrentActive = isP3Active,
                                isLocked = isP3Locked,
                                lockNotice = stringResource(R.string.account_unavailable_until_expiry),
                                onClick = {
                                    if (isP3Locked) {
                                        onShowMessage(context.getString(R.string.account_other_offers_locked_msg))
                                    } else if (!isTimeOfferActive) {
                                        vaultManager.activateOffer("PLAN_6_MONTHS")
                                        refreshAccountSubState()
                                        onShowMessage(context.getString(R.string.account_plan_6m_activated))
                                    } else {
                                        onShowMessage(context.getString(R.string.account_plan_6m_active_msg, remainingFormatted))
                                    }
                                }
                            )

                            // Plan 4: 1 Year for $39.99
                            val isP4Active = isTimeOfferActive && (activeOfferId == "PLAN_1_YEAR")
                            val isP4Locked = isTimeOfferActive && (activeOfferId != "PLAN_1_YEAR")
                            ProfilePlanOptionCard(
                                title = stringResource(R.string.account_plan_1y_title),
                                price = "$39.99",
                                duration = stringResource(R.string.account_plan_1y_desc),
                                trialNote = stringResource(R.string.account_first_7_days_free),
                                savingsBadge = stringResource(R.string.account_plan_1y_badge),
                                isSelected = currentSelectedPlan == "PLAN_1_YEAR",
                                isCurrentActive = isP4Active,
                                isLocked = isP4Locked,
                                lockNotice = stringResource(R.string.account_unavailable_until_expiry),
                                onClick = {
                                    if (isP4Locked) {
                                        onShowMessage(context.getString(R.string.account_other_offers_locked_msg))
                                    } else if (!isTimeOfferActive) {
                                        vaultManager.activateOffer("PLAN_1_YEAR")
                                        refreshAccountSubState()
                                        onShowMessage(context.getString(R.string.account_plan_1y_activated))
                                    } else {
                                        onShowMessage(context.getString(R.string.account_plan_1y_active_msg, remainingFormatted))
                                    }
                                }
                            )

                            // Special Offer: Multi-Device (THE EXCEPTION: ALWAYS AVAILABLE)
                            ProfilePlanOptionCard(
                                title = stringResource(R.string.account_plan_multi_title),
                                price = "$24.99",
                                duration = stringResource(R.string.account_plan_multi_desc),
                                trialNote = stringResource(R.string.account_plan_multi_note),
                                savingsBadge = stringResource(R.string.account_plan_multi_badge),
                                isSelected = currentSelectedPlan == "PLAN_MULTI_DEVICE",
                                isCurrentActive = false,
                                isLocked = false,
                                lockNotice = null,
                                onClick = {
                                    currentSelectedPlan = "PLAN_MULTI_DEVICE"
                                    vaultManager.addDeviceSlot()
                                    refreshAccountSubState()
                                    onShowMessage(context.getString(R.string.account_plan_multi_msg, vaultManager.getDeviceSlotCount()))
                                }
                            )
                        }

                        // Premium Situations & Unlocked Capabilities
                        Text(stringResource(R.string.account_active_premium_features), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PremiumSituationRow(stringResource(R.string.account_feat_scan), stringResource(R.string.account_feat_scan_desc), isPremiumActive)
                            PremiumSituationRow(stringResource(R.string.account_feat_vault), stringResource(R.string.account_feat_vault_desc), isPremiumActive)
                            PremiumSituationRow(stringResource(R.string.account_feat_remote), stringResource(R.string.account_feat_remote_desc), isPremiumActive)
                            PremiumSituationRow(stringResource(R.string.account_feat_studio), stringResource(R.string.account_feat_studio_desc), isPremiumActive)
                            PremiumSituationRow(stringResource(R.string.account_feat_blocknote), stringResource(R.string.account_feat_blocknote_desc), isPremiumActive)
                        }

                        Button(
                            onClick = onOpenPremium,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.Diamond, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.account_open_pro_page), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2B. FIREBASE CLOUD BACKUP & SYNC CARD
            item {
                FirebaseCloudSyncCard(
                    displayName = fullName,
                    email = user?.email ?: "",
                    accountNumber = user?.accountNumber ?: 0L,
                    storageUsedBytes = usedBytes,
                    onShowMessage = onShowMessage
                )
            }

            // 3. GENERAL STORAGE ANALYSIS CARD
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDark) Color(0xFF0F1E36).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.95f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.5f) else Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0EA5E9).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PieChart, contentDescription = null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(stringResource(R.string.account_general_storage_analysis), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(stringResource(R.string.account_internal_disk_dist), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            Text(stringResource(R.string.account_used_percent, usedPercent), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = primaryColor)
                        }

                        // Progress Bar
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.account_bytes_used, StorageDevice.formatBytes(usedBytes)), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(R.string.account_bytes_total_free, StorageDevice.formatBytes(totalBytes), StorageDevice.formatBytes(freeBytes)),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (usedPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = primaryColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                        }

                        val imgBytes = categoryBreakdown[FileCategory.IMAGES] ?: 0L
                        val vidBytes = categoryBreakdown[FileCategory.VIDEOS] ?: 0L
                        val audBytes = categoryBreakdown[FileCategory.AUDIO] ?: 0L
                        val docBytes = (categoryBreakdown[FileCategory.DOCUMENTS] ?: 0L) + (categoryBreakdown[FileCategory.PDF] ?: 0L)
                        val arcBytes = categoryBreakdown[FileCategory.ARCHIVES] ?: 0L
                        val appOtherBytes = (categoryBreakdown[FileCategory.APK] ?: 0L) +
                            (categoryBreakdown[FileCategory.APPLICATIONS] ?: 0L) +
                            (categoryBreakdown[FileCategory.DOWNLOADS] ?: 0L) +
                            (categoryBreakdown[FileCategory.OTHER] ?: 0L)
                        val barTotal = (imgBytes + vidBytes + audBytes + docBytes + arcBytes + appOtherBytes).coerceAtLeast(1L).toFloat()

                        // Visual multi-color category bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        ) {
                            Box(modifier = Modifier.weight((imgBytes / barTotal).coerceAtLeast(0.02f)).fillMaxSize().background(Color(0xFF10B981))) // Photos
                            Box(modifier = Modifier.weight((vidBytes / barTotal).coerceAtLeast(0.02f)).fillMaxSize().background(Color(0xFF8B5CF6))) // Videos
                            Box(modifier = Modifier.weight((audBytes / barTotal).coerceAtLeast(0.02f)).fillMaxSize().background(Color(0xFFF97316))) // Music
                            Box(modifier = Modifier.weight((docBytes / barTotal).coerceAtLeast(0.02f)).fillMaxSize().background(Color(0xFFEF4444))) // Docs
                            Box(modifier = Modifier.weight((arcBytes / barTotal).coerceAtLeast(0.02f)).fillMaxSize().background(Color(0xFF0284C7))) // Archives
                            Box(modifier = Modifier.weight((appOtherBytes / barTotal).coerceAtLeast(0.02f)).fillMaxSize().background(Color(0xFF64748B))) // Other
                        }

                        // Category items breakdown
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StorageCategoryItem(stringResource(R.string.account_cat_photos), StorageDevice.formatBytes(imgBytes), Color(0xFF10B981), Icons.Default.Image)
                            StorageCategoryItem(stringResource(R.string.account_cat_videos), StorageDevice.formatBytes(vidBytes), Color(0xFF8B5CF6), Icons.Default.VideoLibrary)
                            StorageCategoryItem(stringResource(R.string.account_cat_music), StorageDevice.formatBytes(audBytes), Color(0xFFF97316), Icons.Default.MusicNote)
                            StorageCategoryItem(stringResource(R.string.account_cat_docs), StorageDevice.formatBytes(docBytes), Color(0xFFEF4444), Icons.Default.PictureAsPdf)
                            StorageCategoryItem(stringResource(R.string.account_cat_archives), StorageDevice.formatBytes(arcBytes), Color(0xFF0284C7), Icons.Default.FolderZip)
                            StorageCategoryItem(stringResource(R.string.account_cat_other), StorageDevice.formatBytes(appOtherBytes), Color(0xFF64748B), Icons.Default.Storage)
                        }

                        // Mounted & External Storage Summary (live stats)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF2563EB).copy(alpha = 0.08f))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Cloud, contentDescription = null, tint = primaryColor, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.account_storage_ext_conn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    stringResource(R.string.account_storage_ext_summary, storageDevices.size, connectedExternalCount),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 4. SECURITY & LINKED DEVICES CARD
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDark) Color(0xFF0F1E36).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.95f)
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (isDark) Color(0xFF1E3A8A).copy(alpha = 0.5f) else Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(stringResource(R.string.account_security_devices), fontSize = 13.sp, fontWeight = FontWeight.Bold)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.account_two_factor), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(stringResource(R.string.account_two_factor_desc), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = twoFactorEnabled,
                                onCheckedChange = { enabled ->
                                    onToggleTwoFactor(enabled)
                                    onShowMessage(if (enabled) context.getString(R.string.account_2fa_enabled_msg) else context.getString(R.string.account_2fa_disabled_msg))
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = primaryColor, checkedTrackColor = primaryColor.copy(alpha = 0.4f))
                            )
                        }

                        // Multi-device Offer & device slots ($24.99 per device)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF8B5CF6).copy(alpha = 0.08f))
                                .border(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.account_multi_device_license), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8B5CF6))
                                Text(
                                    stringResource(R.string.account_multi_device_slots, activeDeviceSlots),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    vaultManager.addDeviceSlot()
                                    activeDeviceSlots = vaultManager.getDeviceSlotCount()
                                    onShowMessage(context.getString(R.string.account_added_device_slot_msg, activeDeviceSlots))
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.account_add_price_btn), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Current Physical Device (Real Hardware Metadata)
                        val fallbackAndroidDevice = stringResource(R.string.account_android_device)
                        val deviceName = remember(fallbackAndroidDevice) {
                            val mfg = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
                            val mdl = Build.MODEL.orEmpty()
                            if (mdl.startsWith(mfg, ignoreCase = true)) mdl else "$mfg $mdl".trim().ifBlank { fallbackAndroidDevice }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinkedDeviceRow(
                                stringResource(R.string.account_this_device_fmt, deviceName),
                                stringResource(R.string.account_device_details_fmt, Build.VERSION.RELEASE, Build.VERSION.SDK_INT, activeDeviceSlots),
                                true
                            )
                        }

                        if (user != null) {
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        signOutFirebase(context, coroutineScope)
                                        authManager?.logout()
                                        onLogout()
                                        onShowMessage(context.getString(R.string.account_logged_out_success))
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_profile_logout_button")
                            ) {
                                Text(stringResource(R.string.settings_logout), fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = onOpenLogin,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("account_profile_signin_button")
                            ) {
                                Text(stringResource(R.string.settings_sign_in), fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountMetricItem(label: String, value: String) {
    Column {
        Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PremiumSituationRow(title: String, desc: String, isUnlocked: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isUnlocked) Icons.Default.CheckCircle else Icons.Default.Lock,
            contentDescription = null,
            tint = if (isUnlocked) Color(0xFF10B981) else Color(0xFFF59E0B),
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(desc, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = if (isUnlocked) stringResource(R.string.account_unlocked_badge) else stringResource(R.string.explore_locked_badge),
            fontSize = 8.sp,
            fontWeight = FontWeight.Black,
            color = if (isUnlocked) Color(0xFF10B981) else Color(0xFFF59E0B)
        )
    }
}

@Composable
private fun StorageCategoryItem(title: String, size: String, color: Color, icon: ImageVector) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(color.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text(size, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun LinkedDeviceRow(name: String, details: String, isCurrent: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(details, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF10B981).copy(alpha = 0.15f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(stringResource(R.string.lang_current_badge), fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
            }
        }
    }
}

@Composable
private fun ProfilePlanOptionCard(
    title: String,
    price: String,
    duration: String,
    trialNote: String,
    savingsBadge: String?,
    isSelected: Boolean,
    isCurrentActive: Boolean = false,
    isLocked: Boolean = false,
    lockNotice: String? = null,
    onClick: () -> Unit
) {
    val isMultiDevice = savingsBadge == stringResource(R.string.account_plan_multi_badge) ||
        savingsBadge?.contains("MULTI-DEVICE", ignoreCase = true) == true
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentActive) Color(0xFF10B981).copy(alpha = 0.14f)
            else if (isLocked) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
            else if (isSelected) Color(0xFF2563EB).copy(alpha = 0.12f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isLocked) 0.55f else 1.0f)
            .clickable { onClick() }
            .border(
                width = if (isCurrentActive) 2.dp else if (isSelected) 1.5.dp else 1.dp,
                color = if (isCurrentActive) Color(0xFF10B981)
                else if (isLocked) MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                else if (isSelected) Color(0xFF2563EB)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .border(
                                2.dp,
                                if (isCurrentActive) Color(0xFF10B981)
                                else if (isLocked) Color.Gray.copy(alpha = 0.4f)
                                else Color(0xFF2563EB),
                                CircleShape
                            )
                            .background(
                                if (isCurrentActive) Color(0xFF10B981)
                                else if (isSelected && !isLocked) Color(0xFF2563EB)
                                else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCurrentActive || (isSelected && !isLocked)) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        } else if (isLocked) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(10.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (isCurrentActive) Color(0xFF10B981)
                        else if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        else if (isSelected) Color(0xFF2563EB)
                        else MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = price,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = if (isCurrentActive) Color(0xFF10B981)
                    else if (isLocked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    else if (isSelected) Color(0xFF2563EB)
                    else MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(duration, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (savingsBadge != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isMultiDevice) Color(0xFF8B5CF6) else Color(0xFF10B981))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(savingsBadge, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            if (isCurrentActive) {
                Text(
                    text = stringResource(R.string.account_current_active_offer_fmt, trialNote),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF10B981),
                    modifier = Modifier.padding(top = 2.dp)
                )
            } else if (isLocked) {
                Text(
                    text = "• ${lockNotice ?: stringResource(R.string.account_unavailable_until_expiry)}",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF59E0B),
                    modifier = Modifier.padding(top = 2.dp)
                )
            } else {
                Text(
                    text = "• $trialNote",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMultiDevice) Color(0xFF8B5CF6) else Color(0xFF10B981),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}
