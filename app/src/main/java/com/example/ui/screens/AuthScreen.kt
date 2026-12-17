package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.data.AvatarChoice
import com.example.ui.components.AvatarChoicePicker
import com.example.ui.theme.LocalFistigimColors

private enum class AuthTab { GOOGLE, GUEST }

/**
 * Monochrome black-and-white responsive login page styled for both web-style wide viewports
 * (split two-column editorial layout) and compact mobile screens, with Google Sign-In and
 * zero-account Guest entry tabs.
 */
@Composable
fun AuthScreen(
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: (displayName: String, avatar: AvatarChoice) -> Unit,
    modifier: Modifier = Modifier,
    allowAutoSignIn: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val defaultGuestName = stringResource(R.string.auth_guest_name_default)

    var selectedTab by rememberSaveable { mutableStateOf(AuthTab.GOOGLE) }
    var guestName by rememberSaveable { mutableStateOf("") }
    var guestAvatarKey by rememberSaveable { mutableStateOf(AvatarChoice.PARTNER_A.key) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val guestAvatar = AvatarChoice.fromKey(guestAvatarKey)

    // Silent auto sign-in for previously authorized accounts (single GetGoogleIdOption per request)
    LaunchedEffect(allowAutoSignIn) {
        if (!allowAutoSignIn) return@LaunchedEffect
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope,
        )
    }

    fun launchGoogleSignIn() {
        errorMessage = null
        isLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            scope = scope,
            onAuthCancelled = { isLoading = false },
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            AuthWebHeaderBar(
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding(),
            ) {
                val isWide = maxWidth >= 720.dp

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1160.dp)
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonochromeHeroPanel(
                            expanded = true,
                            modifier = Modifier
                                .weight(1.05f)
                                .fillMaxHeight(),
                        )
                        Box(
                            modifier = Modifier
                                .weight(0.95f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.Center,
                        ) {
                            AuthLoginCard(
                                selectedTab = selectedTab,
                                isLoading = isLoading,
                                errorMessage = errorMessage,
                                guestName = guestName,
                                guestAvatar = guestAvatar,
                                onSelectTab = {
                                    selectedTab = it
                                    errorMessage = null
                                },
                                onGoogleSignIn = ::launchGoogleSignIn,
                                onGuestNameChange = { raw ->
                                    val cleaned = raw.filterNot { it.isISOControl() }
                                    if (cleaned.length <= 40) guestName = cleaned
                                },
                                onSelectAvatar = { guestAvatarKey = it.key },
                                onContinueAsGuest = {
                                    val resolved = guestName.trim().ifBlank { defaultGuestName }
                                    onContinueAsGuest(resolved, guestAvatar)
                                },
                                modifier = Modifier.widthIn(max = 440.dp),
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        MonochromeHeroPanel(
                            expanded = false,
                            modifier = Modifier
                                .widthIn(max = 500.dp)
                                .fillMaxWidth()
                                .height(228.dp),
                        )

                        AuthLoginCard(
                            selectedTab = selectedTab,
                            isLoading = isLoading,
                            errorMessage = errorMessage,
                            guestName = guestName,
                            guestAvatar = guestAvatar,
                            onSelectTab = {
                                selectedTab = it
                                errorMessage = null
                            },
                            onGoogleSignIn = ::launchGoogleSignIn,
                            onGuestNameChange = { raw ->
                                val cleaned = raw.filterNot { it.isISOControl() }
                                if (cleaned.length <= 40) guestName = cleaned
                            },
                            onSelectAvatar = { guestAvatarKey = it.key },
                            onContinueAsGuest = {
                                val resolved = guestName.trim().ifBlank { defaultGuestName }
                                onContinueAsGuest(resolved, guestAvatar)
                            },
                            modifier = Modifier.widthIn(max = 500.dp),
                        )

                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthWebHeaderBar(
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "F",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.auth_web_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        val toggleCd = stringResource(if (darkTheme) R.string.auth_theme_to_light else R.string.auth_theme_to_dark)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClickLabel = toggleCd) { onToggleTheme(!darkTheme) }
                .testTag("auth_theme_toggle"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = toggleCd,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(if (darkTheme) R.string.auth_theme_light_short else R.string.auth_theme_dark_short),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonochromeHeroPanel(
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val ext = LocalFistigimColors.current
    val scrim = ext.cinemaScrim
    val onScrim = ext.onCinemaScrim
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = scrim,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 4.dp,
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.couple_portrait),
                contentDescription = stringResource(R.string.cd_couple_portrait),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                colorFilter = grayscaleFilter,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to scrim.copy(alpha = 0.28f),
                            0.38f to Color.Transparent,
                            0.72f to scrim.copy(alpha = 0.80f),
                            1.0f to scrim.copy(alpha = 0.96f),
                        ),
                    ),
            )

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = scrim.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, onScrim.copy(alpha = 0.32f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.auth_couple_tag),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = onScrim,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(if (expanded) 24.dp else 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = if (expanded) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineMedium,
                    color = onScrim,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.auth_subtitle),
                    style = if (expanded) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall,
                    color = onScrim.copy(alpha = 0.84f),
                    maxLines = if (expanded) 3 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (expanded) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MonochromeFeaturePill(Icons.Rounded.Movie, stringResource(R.string.auth_pill_watch), onScrim)
                        MonochromeFeaturePill(Icons.Rounded.Forum, stringResource(R.string.auth_pill_chat), onScrim)
                        MonochromeFeaturePill(Icons.Rounded.Favorite, stringResource(R.string.auth_pill_live), onScrim)
                    }
                }
            }
        }
    }
}

@Composable
private fun MonochromeFeaturePill(icon: ImageVector, label: String, onScrim: Color) {
    val scrim = LocalFistigimColors.current.cinemaScrim
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = scrim.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, onScrim.copy(alpha = 0.28f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = onScrim,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = onScrim,
            )
        }
    }
}

@Composable
private fun AuthLoginCard(
    selectedTab: AuthTab,
    isLoading: Boolean,
    errorMessage: String?,
    guestName: String,
    guestAvatar: AvatarChoice,
    onSelectTab: (AuthTab) -> Unit,
    onGoogleSignIn: () -> Unit,
    onGuestNameChange: (String) -> Unit,
    onSelectAvatar: (AvatarChoice) -> Unit,
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.auth_welcome_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.auth_welcome_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(16.dp))

            AuthModeTabs(
                selected = selectedTab,
                enabled = !isLoading,
                onSelect = onSelectTab,
            )

            Spacer(Modifier.height(18.dp))

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "auth_tab_content",
            ) { tab ->
                when (tab) {
                    AuthTab.GOOGLE -> GoogleSignInTabContent(
                        isLoading = isLoading,
                        errorMessage = errorMessage,
                        onSignInClick = onGoogleSignIn,
                    )

                    AuthTab.GUEST -> GuestSignInTabContent(
                        guestName = guestName,
                        onGuestNameChange = onGuestNameChange,
                        selectedAvatar = guestAvatar,
                        onSelectAvatar = onSelectAvatar,
                        onContinue = onContinueAsGuest,
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthModeTabs(
    selected: AuthTab,
    enabled: Boolean,
    onSelect: (AuthTab) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AuthTabPill(
                label = stringResource(R.string.auth_tab_google),
                icon = Icons.Rounded.AccountCircle,
                selected = selected == AuthTab.GOOGLE,
                enabled = enabled,
                onClick = { onSelect(AuthTab.GOOGLE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("auth_tab_google"),
            )
            AuthTabPill(
                label = stringResource(R.string.auth_tab_guest),
                icon = Icons.Rounded.PersonOutline,
                selected = selected == AuthTab.GUEST,
                enabled = enabled,
                onClick = { onSelect(AuthTab.GUEST) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("auth_tab_guest"),
            )
        }
    }
}

@Composable
private fun AuthTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        Color.Transparent
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GoogleSignInTabContent(
    isLoading: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.auth_google_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (!errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = onSignInClick,
            enabled = !isLoading,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("google_sign_in_button"),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.5.dp,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.auth_signing_in),
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_sign_in_google),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.auth_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun GuestSignInTabContent(
    guestName: String,
    onGuestNameChange: (String) -> Unit,
    selectedAvatar: AvatarChoice,
    onSelectAvatar: (AvatarChoice) -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.auth_guest_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = guestName,
            onValueChange = onGuestNameChange,
            label = { Text(stringResource(R.string.auth_guest_name_label)) },
            placeholder = { Text(stringResource(R.string.auth_guest_name_default)) },
            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("guest_name_input"),
        )

        Spacer(Modifier.height(12.dp))

        AvatarChoicePicker(
            selected = selectedAvatar,
            onSelect = onSelectAvatar,
        )

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = onContinue,
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("guest_sign_in_button"),
        ) {
            Text(
                text = stringResource(R.string.auth_guest_continue),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.auth_guest_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
