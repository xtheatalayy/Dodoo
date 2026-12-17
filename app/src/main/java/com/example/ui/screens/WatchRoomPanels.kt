package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarChoice
import com.example.data.CallState
import com.example.data.ChatMessage
import com.example.data.CuratedVideoPicks
import com.example.data.MemberState
import com.example.data.MoodOption
import com.example.data.VideoPlatform
import com.example.data.VideoUrlParser
import com.example.data.WatchQueueItem
import com.example.media.LocalAudioState
import com.example.media.VoiceConnectionState
import com.example.media.WatchSyncEngine
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.formatClockTime
import com.example.ui.components.formatDuration
import com.example.ui.components.moodIcon
import com.example.ui.theme.LocalFistigimColors
import com.example.ui.theme.moodAccentColor

/**
 * Inline voice call dock embedded directly in the Watch Room with real-time speaking glow,
 * headset/Bluetooth routing indicator, and 48dp accessible controls.
 */
@Composable
fun WatchVoiceBar(
    currentUserId: String,
    partnerName: String,
    partnerAvatar: AvatarChoice,
    partnerOnline: Boolean,
    callState: CallState?,
    audioState: LocalAudioState,
    callDurationSeconds: Long,
    onStartCall: () -> Unit,
    onAcceptCall: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalFistigimColors.current
    val isRinging = callState?.status == "ringing"
    val isConnected = callState?.status == "connected"
    val isIncoming = isRinging && callState != null && callState.callerId != currentUserId
    val isActive = isRinging || isConnected

    val speakingGlow by animateFloatAsState(
        targetValue = when {
            audioState.remoteSpeaking -> (0.45f + audioState.remoteAudioLevel).coerceIn(0.45f, 1f)
            audioState.localSpeaking -> (0.35f + audioState.localAudioLevel * 0.8f).coerceIn(0.35f, 0.85f)
            isActive -> 0.4f
            else -> 0.18f
        },
        animationSpec = tween(180),
        label = "voice_bar_glow",
    )

    val borderColor = when {
        audioState.connectionState == VoiceConnectionState.FAILED -> ext.callEnd
        audioState.connectionState == VoiceConnectionState.RECONNECTING -> MaterialTheme.colorScheme.secondary
        isConnected -> ext.online.copy(alpha = speakingGlow)
        isRinging -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("watch_voice_bar"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (audioState.remoteSpeaking) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .border(2.dp, ext.online.copy(alpha = speakingGlow), CircleShape),
                    )
                }
                PartnerAvatar(
                    avatarChoice = partnerAvatar,
                    size = 38.dp,
                    borderColor = if (isConnected) ext.online else MaterialTheme.colorScheme.secondary,
                    borderWidth = if (audioState.remoteSpeaking) 2.dp else 1.2.dp,
                    online = partnerOnline,
                    contentDescription = partnerName,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = partnerName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val headsetTag = if (audioState.headsetConnected && !audioState.speakerOn) {
                    " · ${stringResource(R.string.watch_voice_headset)}"
                } else {
                    ""
                }
                val statusText = when {
                    isIncoming -> stringResource(R.string.call_ringing_in)
                    isRinging -> stringResource(R.string.call_ringing_out)
                    isConnected && audioState.connectionState == VoiceConnectionState.RECONNECTING ->
                        stringResource(R.string.call_reconnecting)
                    isConnected && audioState.connectionState == VoiceConnectionState.FAILED ->
                        stringResource(R.string.call_failed)
                    isConnected && audioState.peerConnected ->
                        "${formatDuration(callDurationSeconds)}$headsetTag"
                    isConnected ->
                        "${stringResource(R.string.call_connecting)} · ${formatDuration(callDurationSeconds)}"
                    else -> stringResource(R.string.watch_voice_idle_hint)
                }
                val statusColor = when {
                    isConnected && audioState.connectionState == VoiceConnectionState.FAILED -> ext.callEnd
                    isConnected && audioState.connectionState == VoiceConnectionState.RECONNECTING -> MaterialTheme.colorScheme.secondary
                    isConnected -> ext.online
                    isRinging -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when {
                isIncoming -> {
                    IconButton(
                        onClick = onEndCall,
                        modifier = Modifier.testTag("watch_voice_decline"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ext.callEnd),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.call_decline),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onAcceptCall,
                        modifier = Modifier.testTag("watch_voice_accept"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ext.online),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Call,
                                contentDescription = stringResource(R.string.call_accept),
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
                isActive -> {
                    IconButton(
                        onClick = onToggleMute,
                        modifier = Modifier.testTag("watch_voice_mute"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        audioState.muted -> ext.callEnd.copy(alpha = 0.22f)
                                        audioState.localSpeaking -> ext.online.copy(alpha = 0.22f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (audioState.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = stringResource(
                                    if (audioState.muted) R.string.call_unmute else R.string.call_mute,
                                ),
                                tint = if (audioState.muted) ext.callEnd else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleSpeaker,
                        modifier = Modifier.testTag("watch_voice_speaker"),
                    ) {
                        val routeIcon = when {
                            audioState.usingBluetooth -> Icons.Rounded.BluetoothAudio
                            audioState.headsetConnected && !audioState.speakerOn -> Icons.Rounded.Headset
                            audioState.speakerOn -> Icons.Rounded.VolumeUp
                            else -> Icons.Rounded.VolumeDown
                        }
                        Icon(
                            imageVector = routeIcon,
                            contentDescription = stringResource(R.string.call_speaker),
                            tint = if (audioState.speakerOn || audioState.headsetConnected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(
                        onClick = onEndCall,
                        modifier = Modifier.testTag("watch_voice_hangup"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ext.callEnd),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.call_hangup),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
                else -> {
                    Button(
                        onClick = onStartCall,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("watch_voice_call_button"),
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.call_start), maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Scrollable live room chat with system event pills, emotion cards, typing indicator,
 * video timestamp insertion, and long-press deletion for own messages.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WatchChatPanel(
    currentUserId: String,
    myMember: MemberState?,
    partnerMember: MemberState?,
    partnerName: String,
    partnerTyping: Boolean,
    messages: List<ChatMessage>,
    hasSyncedVideo: Boolean,
    currentPositionMs: Long,
    onDraftChanged: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onOpenFullChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by remember { mutableStateOf("") }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val myName = myMember?.displayName?.ifBlank { stringResource(R.string.room_me_default) }
        ?: stringResource(R.string.room_me_default)
    val myAvatar = AvatarChoice.fromKey(myMember?.avatarChoice)
    val partnerAvatar = AvatarChoice.fromKey(
        partnerMember?.avatarChoice
            ?: if (myAvatar == AvatarChoice.PARTNER_A) AvatarChoice.PARTNER_B.key else AvatarChoice.PARTNER_A.key,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.watch_mini_chat),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(
                onClick = onOpenFullChat,
                modifier = Modifier.testTag("watch_open_full_chat_button"),
            ) {
                Text(stringResource(R.string.watch_open_full_chat))
            }
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.watch_mini_chat_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = messages,
                    key = { index, msg -> msg.id.ifBlank { "wmsg_$index" } },
                ) { _, msg ->
                    if (msg.kind == "system") {
                        WatchSystemEventPill(text = msg.text)
                    } else {
                        val isMine = msg.senderId == currentUserId
                        val senderName = if (isMine) myName else partnerName
                        val senderAvatar = if (isMine) myAvatar else partnerAvatar
                        val rowModifier = if (isMine && msg.id.isNotBlank()) {
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { pendingDeleteId = msg.id },
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        }
                        Row(modifier = rowModifier, verticalAlignment = Alignment.Top) {
                            PartnerAvatar(
                                avatarChoice = senderAvatar,
                                size = 28.dp,
                                borderWidth = 1.dp,
                                borderColor = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                contentDescription = senderName,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = senderName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = formatClockTime(msg.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    )
                                }
                                if (msg.kind == "emotion") {
                                    val mood = MoodOption.fromKey(msg.moodKey)
                                    val accent = moodAccentColor(mood.key)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = accent.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                                        modifier = Modifier.padding(top = 3.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = moodIcon(mood.key),
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "${mood.label} · ${mood.shortHint}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = partnerTyping,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            TypingIndicatorLine(partnerName = partnerName)
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasSyncedVideo) {
                IconButton(
                    onClick = {
                        val stamp = "[${WatchSyncEngine.formatTimestamp(currentPositionMs)}] "
                        val next = (draft + stamp).take(1000)
                        draft = next
                        onDraftChanged(next.isNotBlank())
                    },
                    modifier = Modifier.testTag("watch_insert_timestamp"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = stringResource(R.string.watch_insert_timestamp_cd),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = {
                    if (it.length <= 1000) {
                        draft = it
                        onDraftChanged(it.isNotBlank())
                    }
                },
                placeholder = { Text(stringResource(R.string.chat_input_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("watch_mini_chat_input"),
            )
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSendMessage(draft)
                        draft = ""
                        onDraftChanged(false)
                    }
                },
                enabled = draft.isNotBlank(),
                modifier = Modifier.testTag("watch_mini_chat_send"),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.chat_send),
                            tint = if (draft.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDeleteId
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.chat_delete_title)) },
            text = { Text(stringResource(R.string.chat_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMessage(deleteTarget)
                        pendingDeleteId = null
                    },
                    modifier = Modifier.testTag("confirm_delete_message"),
                ) {
                    Text(stringResource(R.string.chat_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text(stringResource(R.string.room_cancel))
                }
            },
        )
    }
}

@Composable
fun WatchSystemEventPill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun TypingIndicatorLine(partnerName: String, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "typing_alpha",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha)),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.chat_typing_format, partnerName),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
        )
    }
}

/**
 * Shared watch queue panel supporting instant playback, auto-advance ordering, and removal.
 */
@Composable
fun WatchQueuePanel(
    queue: List<WatchQueueItem>,
    canControl: Boolean,
    onAddClick: () -> Unit,
    onPlayItem: (WatchQueueItem) -> Unit,
    onRemoveItem: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.watch_queue_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(
                onClick = onAddClick,
                modifier = Modifier.testTag("watch_queue_add_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.watch_add_to_queue))
            }
        }

        if (queue.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.watch_queue_empty_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.watch_queue_empty_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(queue, key = { idx, item -> item.id.ifBlank { "q_$idx" } }) { index, item ->
                    val platform = VideoPlatform.fromKey(item.platform)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watch_queue_item_$index"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.videoTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = platform.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { onPlayItem(item) },
                                enabled = canControl,
                                modifier = Modifier.testTag("watch_queue_play_$index"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.watch_queue_play_now_cd),
                                    tint = if (canControl) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                )
                            }
                            IconButton(
                                onClick = { onRemoveItem(item.id) },
                                modifier = Modifier.testTag("watch_queue_remove_$index"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.watch_queue_remove_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Quick platform shortcuts and curated open-license video picks with Play & Add-to-Queue actions.
 */
@Composable
fun WatchDiscoverPanel(
    canControl: Boolean,
    onPlayUrl: (String, String) -> Unit,
    onQueueUrl: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val platformShortcuts = remember {
        listOf(
            "YouTube" to "https://m.youtube.com",
            "Vimeo" to "https://vimeo.com",
            "Dailymotion" to "https://www.dailymotion.com",
            "Twitch" to "https://www.twitch.tv",
        )
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.watch_popular_platforms),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                platformShortcuts.forEachIndexed { idx, (label, site) ->
                    OutlinedButton(
                        onClick = { onPlayUrl(site, label) },
                        enabled = canControl,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("discover_platform_$idx"),
                    ) {
                        Text(label, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.watch_quick_picks),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        itemsIndexed(CuratedVideoPicks, key = { _, pick -> pick.url }) { index, pick ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_pick_$index")
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(enabled = canControl) { onPlayUrl(pick.url, pick.title) },
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pick.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = pick.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (pick.platform != VideoPlatform.WEB) {
                        IconButton(
                            onClick = { onQueueUrl(pick.url, pick.title) },
                            modifier = Modifier.testTag("quick_pick_queue_$index"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = stringResource(R.string.watch_add_to_queue),
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * URL entry dialog with clipboard paste, live platform detection pill, and Play/Queue actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoUrlDialog(
    initialUrl: String,
    initialTitle: String,
    canControl: Boolean,
    onDismiss: () -> Unit,
    onPlayNow: (String, String) -> Boolean,
    onAddToQueue: (String, String) -> Boolean,
) {
    val context = LocalContext.current
    val ext = LocalFistigimColors.current
    var url by remember { mutableStateOf(initialUrl) }
    var title by remember { mutableStateOf(initialTitle) }
    var invalid by remember { mutableStateOf(false) }

    val detected = remember(url) {
        if (url.isBlank()) null else VideoUrlParser.parseAndValidate(url)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.watch_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it.take(1000)
                        invalid = false
                    },
                    label = { Text(stringResource(R.string.watch_url_label)) },
                    placeholder = { Text(stringResource(R.string.watch_url_placeholder)) },
                    isError = invalid,
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                if (!pasted.isNullOrBlank()) {
                                    url = pasted.take(1000)
                                    invalid = false
                                }
                            },
                            modifier = Modifier.testTag("video_url_paste_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = stringResource(R.string.watch_paste_url),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_url_input"),
                )

                if (detected != null) {
                    val syncLabel = if (detected.platform.supportsPlaybackSync) "Tam Senkron" else "Birlikte Aç"
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (detected.platform.supportsPlaybackSync) {
                            ext.online.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        },
                    ) {
                        Text(
                            text = "${detected.platform.label} · $syncLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (detected.platform.supportsPlaybackSync) ext.online else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                if (invalid) {
                    Text(
                        text = stringResource(R.string.watch_invalid_url),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 160) title = it },
                    label = { Text(stringResource(R.string.watch_video_title_label)) },
                    placeholder = { Text(stringResource(R.string.watch_video_title_placeholder)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("video_title_input"),
                )

                Text(
                    text = stringResource(R.string.watch_platform_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    listOf(
                        "YouTube" to "https://m.youtube.com",
                        "Vimeo" to "https://vimeo.com",
                        "Dailymotion" to "https://www.dailymotion.com",
                        "Twitch" to "https://www.twitch.tv",
                    ).forEach { (label, site) ->
                        OutlinedButton(
                            onClick = {
                                url = site
                                if (title.isBlank()) title = label
                                invalid = false
                            },
                            colors = ButtonDefaults.outlinedButtonColors(),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text(label, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (!onAddToQueue(url, title)) {
                            invalid = true
                        }
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("video_url_queue_button"),
                ) {
                    Text(stringResource(R.string.watch_add_to_queue), maxLines = 1)
                }
                Button(
                    onClick = {
                        if (!onPlayNow(url, title)) {
                            invalid = true
                        }
                    },
                    enabled = canControl,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("video_url_submit_button"),
                ) {
                    Text(stringResource(R.string.watch_start_together), maxLines = 1)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.room_cancel))
            }
        },
    )
}
