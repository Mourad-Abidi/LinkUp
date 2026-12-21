package com.example.ui.screens.intro

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AppSettings
import com.example.ui.components.BackgroundAtmosphere
import com.example.ui.components.GlassmorphicBadge
import com.example.ui.components.OnboardingAmbientOverlay
import com.example.ui.components.glassmorphicSurface
import com.example.ui.theme.DarkPrimaryBackground
import com.example.util.LocalAppPreferences
import com.example.util.LocaleHelper
import com.example.util.pressScaleAnimation
import com.example.util.rememberReducedMotion

@Composable
fun LanguageSelectionOnboardingScreen(
    selectedLanguageTag: String,
    onSelectLanguage: (String) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit
) {
    val isDark = com.example.ui.theme.LocalIsDarkTheme.current
    val prefs = LocalAppPreferences.current
    val primaryAccent = prefs.accentColor
    val secondaryAccent = MaterialTheme.colorScheme.secondary
    val reducedMotion = rememberReducedMotion()

    val normalizedSelected = remember(selectedLanguageTag) {
        LocaleHelper.normalizeLanguageTag(selectedLanguageTag)
    }
    var searchQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filteredLanguages = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            AppSettings.SUPPORTED_LANGUAGES
        } else {
            AppSettings.SUPPORTED_LANGUAGES.filter { (code, nativeName, englishName) ->
                nativeName.contains(q, ignoreCase = true) ||
                    englishName.contains(q, ignoreCase = true) ||
                    code.contains(q, ignoreCase = true)
            }
        }
    }

    val density = LocalDensity.current
    val slideOffsetPx = remember(density) { with(density) { 12.dp.toPx() } }
    val headerReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            headerReveal.snapTo(1f)
        } else {
            headerReveal.animateTo(1f, tween(durationMillis = 250, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("language_selection_onboarding_screen")
    ) {
        // Exact LinkUp application background & atmosphere
        BackgroundAtmosphere()
        OnboardingAmbientOverlay(accentColor = primaryAccent, isDark = isDark)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val backInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onBack,
                    interactionSource = backInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .pressScaleAnimation(backInteraction, reducedMotion)
                        .testTag("onboarding_language_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                GlassmorphicBadge(
                    text = stringResource(R.string.lang_onboarding_step_badge),
                    badgeColor = primaryAccent,
                    isDark = isDark,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = headerReveal.value
                    translationY = (1f - headerReveal.value) * slideOffsetPx
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(primaryAccent, secondaryAccent)
                                )
                            )
                            .border(
                                1.dp,
                                Color.White.copy(alpha = if (isDark) 0.25f else 0.55f),
                                RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.lang_onboarding_title),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            letterSpacing = (-0.4).sp
                        )
                        Text(
                            text = stringResource(R.string.lang_onboarding_default_hint),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryAccent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.lang_onboarding_subtitle),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.lang_search_hint), fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.action_search),
                            tint = primaryAccent
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = stringResource(R.string.action_close)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = primaryAccent,
                        unfocusedBorderColor = if (com.example.ui.theme.LocalIsGoldenTheme.current) {
                            com.example.ui.theme.GoldenDivider
                        } else if (isDark) {
                            Color(0xFF1E3A8A).copy(alpha = 0.55f)
                        } else {
                            Color.White.copy(alpha = 0.85f)
                        },
                        focusedContainerColor = if (com.example.ui.theme.LocalIsGoldenTheme.current) {
                            com.example.ui.theme.GoldenElevatedSurface.copy(alpha = if (prefs.frostedGlassEnabled) 0.88f else 0.96f)
                        } else if (isDark) {
                            Color(0xFF0E2A4C).copy(alpha = if (prefs.frostedGlassEnabled) 0.72f else 0.94f)
                        } else {
                            Color.White.copy(alpha = if (prefs.frostedGlassEnabled) 0.45f else 0.92f)
                        },
                        unfocusedContainerColor = if (com.example.ui.theme.LocalIsGoldenTheme.current) {
                            com.example.ui.theme.GoldenSurface.copy(alpha = if (prefs.frostedGlassEnabled) 0.84f else 0.94f)
                        } else if (isDark) {
                            Color(0xFF0E2A4C).copy(alpha = if (prefs.frostedGlassEnabled) 0.58f else 0.90f)
                        } else {
                            Color.White.copy(alpha = if (prefs.frostedGlassEnabled) 0.35f else 0.88f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_language_search_input")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("onboarding_language_list"),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filteredLanguages,
                    key = { it.first }
                ) { (code, nativeName, englishName) ->
                    val isSelected = normalizedSelected.equals(code, ignoreCase = true)
                    val optionInteraction = remember { MutableInteractionSource() }
                    val targetContainerColor = if (isSelected) {
                        primaryAccent.copy(alpha = if (isDark) 0.25f else 0.18f)
                    } else if (com.example.ui.theme.LocalIsGoldenTheme.current) {
                        com.example.ui.theme.GoldenSurface.copy(alpha = if (prefs.frostedGlassEnabled) 0.86f else 0.95f)
                    } else if (isDark) {
                        Color(0xFF0E2A4C).copy(alpha = if (prefs.frostedGlassEnabled) 0.65f else 0.94f)
                    } else {
                        Color.White.copy(alpha = if (prefs.frostedGlassEnabled) 0.32f else 0.92f)
                    }
                    val targetBorderColor = if (isSelected) {
                        primaryAccent
                    } else if (com.example.ui.theme.LocalIsGoldenTheme.current) {
                        com.example.ui.theme.GoldenDivider
                    } else if (isDark) {
                        Color(0xFF1E3A8A).copy(alpha = 0.5f)
                    } else {
                        Color.White.copy(alpha = 0.85f)
                    }

                    val containerColor by animateColorAsState(
                        targetValue = targetContainerColor,
                        animationSpec = if (reducedMotion) snap() else tween(160),
                        label = "lang_card_bg_$code"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = targetBorderColor,
                        animationSpec = if (reducedMotion) snap() else tween(160),
                        label = "lang_card_border_$code"
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = containerColor,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = borderColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .pressScaleAnimation(optionInteraction, reducedMotion, pressedScale = 0.985f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = optionInteraction,
                                indication = null
                            ) { onSelectLanguage(code) }
                            .testTag("onboarding_lang_option_$code")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = nativeName,
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSelected) primaryAccent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!nativeName.equals(englishName, ignoreCase = true)) {
                                    Text(
                                        text = englishName,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = nativeName,
                                    tint = if (isSelected) primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val continueInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = onContinue,
                interactionSource = continueInteraction,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = primaryAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .pressScaleAnimation(continueInteraction, reducedMotion)
                    .testTag("onboarding_language_continue_btn")
            ) {
                Text(
                    text = stringResource(R.string.action_continue),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}
