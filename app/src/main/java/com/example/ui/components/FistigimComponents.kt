package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ActiveBurstBanner
import com.example.data.AvatarChoice
import com.example.data.CallState
import com.example.data.CoupleRoom
import com.example.data.MemberState
import com.example.data.MoodOption
import com.example.data.ReactionOption
import com.example.media.LocalAudioState
import com.example.media.VoiceConnectionState
import com.example.ui.theme.LocalFistigimColors
import com.example.ui.theme.reactionAccentColor
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

fun moodIcon(moodKey: String): ImageVector = when (moodKey) {
    MoodOption.LOVE.key -> Icons.Rounded.Favorite
    MoodOption.MISS.key -> Icons.Rounded.NightsStay
    MoodOption.HAPPY.key -> Icons.Rounded.SentimentVerySatisfied
    MoodOption.CALM.key -> Icons.Rounded.Spa
    MoodOption.EXCITED.key -> Icons.Rounded.Bolt
    MoodOption.HUG.key -> Icons.Rounded.VolunteerActivism
    MoodOption.MOVIE.key -> Icons.Rounded.Movie
    MoodOption.TIRED.key -> Icons.Rounded.Bedtime
    MoodOption.SAD.key -> Icons.Rounded.SentimentDissatisfied
    MoodOption.ANGRY.key -> Icons.Rounded.LocalFireDepartment
    else -> Icons.Rounded.Favorite
}

fun reactionIcon(reactionKey: String): ImageVector = when (reactionKey) {
    ReactionOption.HEART.key -> Icons.Rounded.Favorite
    ReactionOption.HUG.key -> Icons.Rounded.VolunteerActivism
    ReactionOption.KISS.key -> Icons.Rounded.AutoAwesome
    ReactionOption.MISS.key -> Icons.Rounded.NightsStay
    ReactionOption.LAUGH.key -> Icons.Rounded.SentimentVerySatisfied
    ReactionOption.MOVIE.key -> Icons.Rounded.Movie
    else -> Icons.Rounded.Favorite
}

fun formatDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val mins = safe / 60L
    val secs = safe % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

fun formatClockTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Şimdi"
    return SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(date)
}

fun formatRelativeTime(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Az önce"
    val diffSec = ((System.currentTimeMillis() - date.time) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 45 -> "Az önce"
        diffSec < 3600 -> "${diffSec / 60} dk önce"
        diffSec < 86400 -> "${diffSec / 3600} sa önce"
        else -> SimpleDateFormat("d MMM, HH:mm", Locale("tr", "TR")).format(Date(date.time))
    }
}

/**
 * Ambient golden-hour twilight backdrop with soft radial glows and gently drifting sakura petals.
 */
@Composable
fun SakuraTwilightBackdrop(
    modifier: Modifier = Modifier,
    showPetals: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val ext = LocalFistigimColors.current
    val transition = rememberInfiniteTransition(label = "sakura_drift")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "petal_phase",
    )

    val bg = colors.background
    val glowSakura = ext.glowSakura
    val glowAmber = ext.glowAmber
    val alphaScale = if (ext.isDark) 0.42f else 0.30f

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(color = bg)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(glowSakura.copy(alpha = 0.14f * alphaScale), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.08f),
                        radius = size.maxDimension * 0.58f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(glowAmber.copy(alpha = 0.12f * alphaScale), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.22f),
                        radius = size.maxDimension * 0.52f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(glowSakura.copy(alpha = 0.08f * alphaScale), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.92f),
                        radius = size.maxDimension * 0.55f,
                    ),
                )
            },
    ) {
        if (showPetals) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val petalSeeds = listOf(0.12f, 0.29f, 0.47f, 0.66f, 0.83f, 0.36f, 0.74f)
                petalSeeds.forEachIndexed { index, seed ->
                    val progress = (drift + index * 0.143f) % 1f
                    val sway = sin((progress * 2f * PI + index).toDouble()).toFloat() * size.width * 0.05f
                    val x = (seed * size.width + sway).coerceIn(0f, size.width)
                    val y = progress * (size.height + 80f) - 40f
                    val petalSize = (9f + (index % 3) * 4f) * density
                    val angle = progress * 240f + index * 47f
                    val alpha = (0.10f + (index % 2) * 0.06f) * alphaScale
                    rotate(degrees = angle, pivot = Offset(x, y)) {
                        drawOval(
                            color = glowSakura.copy(alpha = alpha),
                            topLeft = Offset(x - petalSize / 2f, y - petalSize * 0.3f),
                            size = Size(petalSize, petalSize * 0.6f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PartnerAvatar(
    avatarChoice: AvatarChoice,
    size: Dp,
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.primary,
    borderWidth: Dp = 2.dp,
    online: Boolean? = null,
    contentDescription: String? = stringResource(R.string.cd_partner_avatar),
) {
    val ext = LocalFistigimColors.current
    Box(modifier = modifier.size(size)) {
        Image(
            painter = painterResource(id = avatarChoice.drawableRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .border(borderWidth, borderColor, CircleShape),
        )
        if (online != null) {
            val dotSize = (size.value * 0.28f).coerceIn(10f, 16f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(
                        if (online) ext.online else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    ),
            )
        }
    }
}

@Composable
fun AvatarChoicePicker(
    selected: AvatarChoice,
    onSelect: (AvatarChoice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = mapOf(
        AvatarChoice.PARTNER_A to stringResource(R.string.pairing_avatar_a),
        AvatarChoice.PARTNER_B to stringResource(R.string.pairing_avatar_b),
        AvatarChoice.COUPLE to stringResource(R.string.pairing_avatar_couple),
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AvatarChoice.entries.forEach { choice ->
            val isSelected = choice == selected
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("avatar_choice_${choice.key}")
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onSelect(choice) },
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PartnerAvatar(
                        avatarChoice = choice,
                        size = 56.dp,
                        borderColor = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                        borderWidth = if (isSelected) 2.5.dp else 1.dp,
                        contentDescription = labels[choice],
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = labels[choice].orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Full-screen non-blocking particle burst + glowing floating toast whenever a reaction arrives.
 */
@Composable
fun ReactionBurstOverlay(
    burst: ActiveBurstBanner?,
    modifier: Modifier = Modifier,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(burst?.id) {
        if (burst != null) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2_600, easing = FastOutSlowInEasing),
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (burst != null) {
            val accent = reactionAccentColor(burst.reaction.key)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = progress.value
                val count = 18
                for (i in 0 until count) {
                    val fraction = i.toFloat() / count
                    val spreadX = 0.08f + fraction * 0.84f
                    val delayOffset = (i % 4) * 0.08f
                    val localP = ((p - delayOffset) / (1f - delayOffset)).coerceIn(0f, 1f)
                    if (localP <= 0f) continue
                    val wobble = sin((localP * 4f * PI + i).toDouble()).toFloat() * 34f
                    val cx = size.width * spreadX + wobble
                    val cy = size.height * (0.86f - localP * 0.72f)
                    val radius = (8f + (i % 4) * 4.5f) * density * (1f - localP * 0.35f)
                    val alpha = ((1f - localP) * 0.85f).coerceIn(0f, 1f)
                    drawCircle(
                        color = accent.copy(alpha = alpha * 0.35f),
                        radius = radius * 1.9f,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = accent.copy(alpha = alpha),
                        radius = radius,
                        center = Offset(cx, cy),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = burst != null,
            enter = fadeIn(tween(220)) + slideInVertically { -it / 2 },
            exit = fadeOut(tween(300)) + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 72.dp, start = 24.dp, end = 24.dp),
        ) {
            if (burst != null) {
                val accent = reactionAccentColor(burst.reaction.key)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.8f)),
                    shadowElevation = 10.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = reactionIcon(burst.reaction.key),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        val line = if (burst.fromMe) {
                            "${burst.reaction.label} gönderildi"
                        } else {
                            "${burst.senderName} ${burst.reaction.burstMessage}"
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Persistent top call banner so the couple can keep talking across Watch Together, Mood, and Map.
 */
@Composable
fun ActiveCallBanner(
    callState: CallState?,
    currentUserId: String,
    partnerName: String,
    partnerAvatar: AvatarChoice,
    audioState: LocalAudioState,
    durationSeconds: Long,
    onAccept: () -> Unit,
    onDeclineOrHangup: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRinging = callState?.status == "ringing"
    val isConnected = callState?.status == "connected"
    val isIncoming = isRinging && callState != null && callState.callerId != currentUserId
    val visible = isRinging || isConnected
    val ext = LocalFistigimColors.current

    val pulseTransition = rememberInfiniteTransition(label = "call_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "call_alpha",
    )

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            border = BorderStroke(
                width = 1.5.dp,
                color = (if (isConnected) ext.online else MaterialTheme.colorScheme.primary).copy(alpha = pulse),
            ),
            shadowElevation = 8.dp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PartnerAvatar(
                    avatarChoice = partnerAvatar,
                    size = 42.dp,
                    borderColor = if (isConnected) ext.online else MaterialTheme.colorScheme.primary,
                    contentDescription = partnerName,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partnerName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = when {
                        isIncoming -> stringResource(R.string.call_ringing_in)
                        isRinging -> stringResource(R.string.call_ringing_out)
                        audioState.connectionState == VoiceConnectionState.RECONNECTING ->
                            stringResource(R.string.call_reconnecting)
                        audioState.connectionState == VoiceConnectionState.FAILED ->
                            stringResource(R.string.call_failed)
                        audioState.peerConnected -> "${stringResource(R.string.call_connected)} · ${formatDuration(durationSeconds)}"
                        else -> "${stringResource(R.string.call_connecting)} · ${formatDuration(durationSeconds)}"
                    }
                    val subtitleColor = when {
                        isConnected && audioState.connectionState == VoiceConnectionState.FAILED -> ext.callEnd
                        isConnected && audioState.connectionState == VoiceConnectionState.RECONNECTING -> MaterialTheme.colorScheme.secondary
                        isConnected -> ext.online
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                    )
                }

                if (isIncoming) {
                    IconButton(
                        onClick = onDeclineOrHangup,
                        modifier = Modifier.testTag("banner_decline_call"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ext.callEnd),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.call_decline),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onAccept,
                        modifier = Modifier.testTag("banner_accept_call"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ext.online),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = stringResource(R.string.call_accept),
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                } else {
                    if (isConnected) {
                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier.testTag("banner_toggle_mute"),
                        ) {
                            Icon(
                                imageVector = if (audioState.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = stringResource(if (audioState.muted) R.string.call_unmute else R.string.call_mute),
                                tint = if (audioState.muted) ext.callEnd else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(
                            onClick = onToggleSpeaker,
                            modifier = Modifier.testTag("banner_toggle_speaker"),
                        ) {
                            Icon(
                                imageVector = if (audioState.speakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown,
                                contentDescription = stringResource(R.string.call_speaker),
                                tint = if (audioState.speakerOn) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDeclineOrHangup,
                        modifier = Modifier.testTag("banner_hangup_call"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ext.callEnd),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.call_hangup),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomSettingsSheet(
    room: CoupleRoom,
    myMember: MemberState?,
    partnerMember: MemberState?,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onCopyCode: (String) -> Unit,
    onSaveProfile: (String, AvatarChoice) -> Unit,
    onLeaveRoom: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
    isGuest: Boolean = false,
    onSignInWithGoogle: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(myMember?.displayName) { mutableStateOf(myMember?.displayName.orEmpty()) }
    var avatar by remember(myMember?.avatarChoice) { mutableStateOf(AvatarChoice.fromKey(myMember?.avatarChoice)) }
    var confirmLeave by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.room_settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (isGuest) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.guest_settings_card_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.guest_settings_card_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (onSignInWithGoogle != null) {
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    onDismiss()
                                    onSignInWithGoogle()
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_guest_google_sign_in"),
                            ) {
                                Text(stringResource(R.string.auth_sign_in_google))
                            }
                        }
                    }
                }
            } else {
                // Invite code card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.room_invite_section),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = room.inviteCode,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    letterSpacing = 3.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            val statusText = if (partnerMember != null) {
                                "${partnerMember.displayName} odada bağlı"
                            } else {
                                stringResource(R.string.room_invite_hint)
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onCopyCode(room.inviteCode) },
                            modifier = Modifier.testTag("settings_copy_code"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.cd_copy),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Profile edit
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 40) name = it },
                label = { Text(stringResource(R.string.pairing_name_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_name_input"),
            )

            Text(
                text = stringResource(R.string.pairing_avatar_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AvatarChoicePicker(selected = avatar, onSelect = { avatar = it })

            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSaveProfile(name, avatar)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_save_profile"),
            ) {
                Text(stringResource(R.string.room_save_profile))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Theme switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.room_theme_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.room_theme_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = darkTheme,
                    onCheckedChange = onToggleTheme,
                    modifier = Modifier.testTag("settings_theme_switch"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!isGuest) {
                    OutlinedButton(
                        onClick = { confirmLeave = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_leave_room"),
                    ) {
                        Text(stringResource(R.string.room_leave_button), maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("settings_sign_out"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (isGuest) R.string.guest_exit_button else R.string.room_sign_out),
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.room_leave_confirm_title)) },
            text = { Text(stringResource(R.string.room_leave_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeave = false
                        onDismiss()
                        onLeaveRoom()
                    },
                    modifier = Modifier.testTag("confirm_leave_room_button"),
                ) {
                    Text(stringResource(R.string.room_confirm_leave), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) {
                    Text(stringResource(R.string.room_cancel))
                }
            },
        )
    }
}

@Composable
fun InteractiveReactionChip(
    reaction: ReactionOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = reactionAccentColor(reaction.key)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.48f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("reaction_chip_${reaction.key}")
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = reactionIcon(reaction.key),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = reaction.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
