package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarChoice
import com.example.data.CallState
import com.example.data.ChatMessage
import com.example.data.MemberState
import com.example.data.MoodOption
import com.example.media.LocalAudioState
import com.example.media.VoiceConnectionState
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.formatClockTime
import com.example.ui.components.formatDuration
import com.example.ui.components.moodIcon
import com.example.ui.theme.LocalFistigimColors
import com.example.ui.theme.moodAccentColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun Chat3DScreen(
    currentUserId: String,
    myMember: MemberState?,
    partnerMember: MemberState?,
    messages: List<ChatMessage>,
    callState: CallState?,
    audioState: LocalAudioState,
    callDurationSeconds: Long,
    onSendMessage: (String) -> Unit,
    onSendEmotionCard: (MoodOption) -> Unit,
    onStartVoiceCall: () -> Unit,
    onAcceptVoiceCall: () -> Unit,
    onEndVoiceCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier,
    partnerTyping: Boolean = false,
    onDraftChanged: (Boolean) -> Unit = {},
    onDeleteMessage: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var is3DMode by remember { mutableStateOf(true) }
    var sensorEnabled by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    var dragTiltX by remember { mutableFloatStateOf(10f) }
    var dragTiltY by remember { mutableFloatStateOf(0f) }
    var sensorTiltX by remember { mutableFloatStateOf(0f) }
    var sensorTiltY by remember { mutableFloatStateOf(0f) }

    // Optional real hardware tilt sensor (gravity / accelerometer) for spatial parallax
    DisposableEffect(context, sensorEnabled, is3DMode) {
        if (!sensorEnabled || !is3DMode) {
            sensorTiltX = 0f
            sensorTiltY = 0f
            return@DisposableEffect onDispose {}
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val values = event?.values ?: return
                val targetY = (values[0] * -2.2f).coerceIn(-16f, 16f)
                val targetX = ((values[1] - 5.5f) * 1.8f).coerceIn(-14f, 18f)
                sensorTiltY = sensorTiltY * 0.82f + targetY * 0.18f
                sensorTiltX = sensorTiltX * 0.82f + targetX * 0.18f
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { manager.unregisterListener(listener) }
    }

    val targetX = if (is3DMode) (dragTiltX + sensorTiltX).coerceIn(-18f, 22f) else 0f
    val targetY = if (is3DMode) (dragTiltY + sensorTiltY).coerceIn(-22f, 22f) else 0f

    val tiltX by animateFloatAsState(
        targetValue = targetX,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
        label = "stage_tilt_x",
    )
    val tiltY by animateFloatAsState(
        targetValue = targetY,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.78f),
        label = "stage_tilt_y",
    )

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickMoods = remember {
        listOf(
            MoodOption.LOVE,
            MoodOption.MISS,
            MoodOption.HUG,
            MoodOption.HAPPY,
            MoodOption.MOVIE,
            MoodOption.EXCITED,
        )
    }

    val myName = myMember?.displayName?.ifBlank { stringResource(R.string.room_me_default) }
        ?: stringResource(R.string.room_me_default)
    val partnerName = partnerMember?.displayName?.ifBlank { stringResource(R.string.room_partner_default) }
        ?: stringResource(R.string.room_partner_default)
    val myAvatar = AvatarChoice.fromKey(myMember?.avatarChoice)
    val partnerAvatar = AvatarChoice.fromKey(
        partnerMember?.avatarChoice ?: if (myAvatar == AvatarChoice.PARTNER_A) AvatarChoice.PARTNER_B.key else AvatarChoice.PARTNER_A.key,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .imePadding()
            .padding(horizontal = 16.dp),
    ) {
        // Header toggles: 3B Sahne / Klasik + Motion sensor
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModePill(
                    selected = is3DMode,
                    icon = Icons.Rounded.ViewInAr,
                    label = stringResource(R.string.chat_mode_3d),
                    tag = "chat_mode_3d_button",
                    onClick = { is3DMode = true },
                )
                ModePill(
                    selected = !is3DMode,
                    icon = Icons.Rounded.ViewAgenda,
                    label = stringResource(R.string.chat_mode_flat),
                    tag = "chat_mode_flat_button",
                    onClick = { is3DMode = false },
                )
            }
            if (is3DMode) {
                ModePill(
                    selected = sensorEnabled,
                    icon = Icons.Rounded.ScreenRotation,
                    label = stringResource(if (sensorEnabled) R.string.chat_sensor_on else R.string.chat_sensor_off),
                    tag = "chat_sensor_toggle_button",
                    onClick = { sensorEnabled = !sensorEnabled },
                )
            }
        }

        // Interactive 3D Spatial Voice & Presence Stage
        SpatialVoiceDeck3D(
            is3DMode = is3DMode,
            tiltX = tiltX,
            tiltY = tiltY,
            currentUserId = currentUserId,
            myName = myName,
            myAvatar = myAvatar,
            myMood = MoodOption.fromKey(myMember?.moodKey),
            partnerName = partnerName,
            partnerAvatar = partnerAvatar,
            partnerConnected = partnerMember != null,
            partnerOnline = partnerMember?.online == true,
            partnerMood = MoodOption.fromKey(partnerMember?.moodKey),
            callState = callState,
            audioState = audioState,
            callDurationSeconds = callDurationSeconds,
            onDragTilt = { dx, dy ->
                if (is3DMode) {
                    dragTiltY = (dragTiltY + dx * 0.14f).coerceIn(-20f, 20f)
                    dragTiltX = (dragTiltX - dy * 0.12f).coerceIn(-12f, 22f)
                }
            },
            onDragRelease = {
                dragTiltX = 10f
                dragTiltY = 0f
            },
            onStartVoiceCall = onStartVoiceCall,
            onAcceptVoiceCall = onAcceptVoiceCall,
            onEndVoiceCall = onEndVoiceCall,
            onToggleMute = onToggleMute,
            onToggleSpeaker = onToggleSpeaker,
        )

        Spacer(Modifier.height(10.dp))

        // Depth-layered 3D message stream
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.size(64.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.chat_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.chat_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(is3DMode) {
                            if (!is3DMode) return@pointerInput
                            detectDragGestures(
                                onDragEnd = {
                                    dragTiltX = 10f
                                    dragTiltY = 0f
                                },
                                onDragCancel = {
                                    dragTiltX = 10f
                                    dragTiltY = 0f
                                },
                                onDrag = { _, dragAmount ->
                                    dragTiltY = (dragTiltY + dragAmount.x * 0.08f).coerceIn(-16f, 16f)
                                },
                            )
                        },
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        items = messages,
                        key = { index, msg -> msg.id.ifBlank { "tmp_$index" } },
                    ) { index, msg ->
                        val isMine = msg.senderId == currentUserId
                        val depthFactor by remember(listState, index, is3DMode) {
                            derivedStateOf {
                                if (!is3DMode) return@derivedStateOf 0f
                                val layout = listState.layoutInfo
                                val info = layout.visibleItemsInfo.firstOrNull { it.index == index }
                                    ?: return@derivedStateOf 0f
                                val viewportMid = (layout.viewportStartOffset + layout.viewportEndOffset) * 0.58f
                                val itemMid = info.offset + info.size * 0.5f
                                val halfSpan = ((layout.viewportEndOffset - layout.viewportStartOffset) * 0.5f)
                                    .coerceAtLeast(1f)
                                ((itemMid - viewportMid) / halfSpan).coerceIn(-1.2f, 1.2f)
                            }
                        }

                        if (msg.kind == "system") {
                            WatchSystemEventPill(text = msg.text)
                        } else {
                            MessageBubble3D(
                                message = msg,
                                isMine = isMine,
                                avatar = if (isMine) myAvatar else partnerAvatar,
                                senderName = if (isMine) myName else partnerName,
                                is3DMode = is3DMode,
                                stageTiltY = tiltY,
                                depthFactor = depthFactor,
                                onLongClick = if (isMine && msg.id.isNotBlank()) {
                                    { pendingDeleteId = msg.id }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }

        // Quick 3D emotion sticker strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            quickMoods.forEach { mood ->
                val accent = moodAccentColor(mood.key)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_emotion_chip_${mood.key}")
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSendEmotionCard(mood) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = moodIcon(mood.key),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = mood.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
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

        // Message composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = {
                    if (it.length <= 1000) {
                        draft = it
                        onDraftChanged(it.isNotBlank())
                    }
                },
                placeholder = { Text(stringResource(R.string.chat_input_placeholder)) },
                maxLines = 3,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input"),
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSendMessage(draft)
                        draft = ""
                        onDraftChanged(false)
                    }
                },
                enabled = draft.isNotBlank(),
                modifier = Modifier.testTag("chat_send_button"),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (draft.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.size(46.dp),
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
                            modifier = Modifier.size(20.dp),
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
                    modifier = Modifier.testTag("chat_confirm_delete_message"),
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
private fun ModePill(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SpatialVoiceDeck3D(
    is3DMode: Boolean,
    tiltX: Float,
    tiltY: Float,
    currentUserId: String,
    myName: String,
    myAvatar: AvatarChoice,
    myMood: MoodOption,
    partnerName: String,
    partnerAvatar: AvatarChoice,
    partnerConnected: Boolean,
    partnerOnline: Boolean,
    partnerMood: MoodOption,
    callState: CallState?,
    audioState: LocalAudioState,
    callDurationSeconds: Long,
    onDragTilt: (Float, Float) -> Unit,
    onDragRelease: () -> Unit,
    onStartVoiceCall: () -> Unit,
    onAcceptVoiceCall: () -> Unit,
    onEndVoiceCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
) {
    val ext = LocalFistigimColors.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outline

    val isRinging = callState?.status == "ringing"
    val isConnected = callState?.status == "connected"
    val isIncoming = isRinging && callState != null && callState.callerId != currentUserId

    val infinite = rememberInfiniteTransition(label = "voice_wave")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(if (isConnected) 1_100 else 2_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "voice_ripple",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .pointerInput(is3DMode) {
                detectDragGestures(
                    onDragEnd = onDragRelease,
                    onDragCancel = onDragRelease,
                    onDrag = { _, dragAmount -> onDragTilt(dragAmount.x, dragAmount.y) },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // Tilted 3D stage deck
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            border = BorderStroke(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    listOf(
                        primary.copy(alpha = 0.65f),
                        secondary.copy(alpha = 0.55f),
                        outline.copy(alpha = 0.4f),
                    ),
                ),
            ),
            shadowElevation = if (is3DMode) 16.dp else 4.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationX = if (is3DMode) tiltX else 0f
                    rotationY = if (is3DMode) tiltY else 0f
                    cameraDistance = 16f * density
                },
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Perspective 3D grid floor & animated glowing wave bridge
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val horizonY = size.height * 0.48f
                    val centerX = size.width * 0.5f

                    // Ambient stage spotlights
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(primary.copy(alpha = 0.25f), Color.Transparent),
                            center = Offset(size.width * 0.22f, size.height * 0.46f),
                            radius = size.width * 0.34f,
                        ),
                        center = Offset(size.width * 0.22f, size.height * 0.46f),
                        radius = size.width * 0.34f,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(secondary.copy(alpha = 0.24f), Color.Transparent),
                            center = Offset(size.width * 0.78f, size.height * 0.46f),
                            radius = size.width * 0.34f,
                        ),
                        center = Offset(size.width * 0.78f, size.height * 0.46f),
                        radius = size.width * 0.34f,
                    )

                    if (is3DMode) {
                        // Horizontal perspective grid lines
                        val rows = 5
                        for (r in 0..rows) {
                            val t = r.toFloat() / rows
                            val y = horizonY + (size.height - horizonY) * (t * t)
                            drawLine(
                                color = outline.copy(alpha = 0.16f + t * 0.22f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1f * density,
                            )
                        }
                        // Converging radial grid lines
                        for (c in -4..4) {
                            val topX = centerX + c * size.width * 0.08f
                            val bottomX = centerX + c * size.width * 0.23f
                            drawLine(
                                color = outline.copy(alpha = 0.24f),
                                start = Offset(topX, horizonY),
                                end = Offset(bottomX, size.height),
                                strokeWidth = 1f * density,
                            )
                        }
                    }

                    // Audio-reactive 3D tilted ellipses under pedestals when calling
                    val leftCenter = Offset(size.width * 0.22f, size.height * 0.50f)
                    val rightCenter = Offset(size.width * 0.78f, size.height * 0.50f)
                    if (isConnected || isRinging) {
                        for (ring in 0..2) {
                            val p = (ripple + ring * 0.33f) % 1f
                            val rx = (28f + p * 44f) * density
                            val ry = (11f + p * 18f) * density
                            val a = ((1f - p) * 0.65f).coerceIn(0f, 1f)
                            val ringColor = if (isConnected) ext.online else primary
                            drawOval(
                                color = ringColor.copy(alpha = a),
                                topLeft = Offset(leftCenter.x - rx, leftCenter.y + 18f * density - ry),
                                size = androidx.compose.ui.geometry.Size(rx * 2, ry * 2),
                                style = Stroke(width = 1.8f * density),
                            )
                            drawOval(
                                color = ringColor.copy(alpha = a),
                                topLeft = Offset(rightCenter.x - rx, rightCenter.y + 18f * density - ry),
                                size = androidx.compose.ui.geometry.Size(rx * 2, ry * 2),
                                style = Stroke(width = 1.8f * density),
                            )
                        }
                    }

                    // Glowing voice wave bridge connecting the two avatars
                    val bridgeStart = size.width * 0.30f
                    val bridgeEnd = size.width * 0.70f
                    val midY = size.height * 0.43f
                    val voiceBoost = (audioState.localAudioLevel + audioState.remoteAudioLevel).coerceIn(0f, 1.4f)
                    val amplitude = when {
                        isConnected && audioState.peerConnected -> (9f + voiceBoost * 16f) * density
                        isConnected -> 8f * density
                        isRinging -> 8f * density
                        partnerOnline -> 4.5f * density
                        else -> 2f * density
                    }
                    val path = Path()
                    val steps = 36
                    for (s in 0..steps) {
                        val f = s.toFloat() / steps
                        val x = bridgeStart + (bridgeEnd - bridgeStart) * f
                        val envelope = sin(f * PI).toFloat()
                        val y = midY + sin(f * 3f * PI + wavePhase).toFloat() * amplitude * envelope
                        if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        brush = Brush.horizontalGradient(
                            if (isConnected) listOf(primary, ext.online, secondary)
                            else listOf(primary, secondary),
                        ),
                        style = Stroke(width = (if (isConnected) 3f else 2f) * density),
                    )
                }

                // Floating parallax avatar pedestals
                val parallaxX = if (is3DMode) (tiltY * 1.1f).roundToInt() else 0
                val parallaxY = if (is3DMode) ((10f - tiltX) * 0.9f).roundToInt() else 0

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp, start = 20.dp, end = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    AvatarPedestal3D(
                        name = myName,
                        avatar = myAvatar,
                        mood = myMood,
                        online = true,
                        parallaxOffset = IntOffset(parallaxX, parallaxY),
                        accent = primary,
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        val badgeText = when {
                            isIncoming -> stringResource(R.string.call_ringing_in)
                            isRinging -> stringResource(R.string.call_ringing_out)
                            isConnected && audioState.connectionState == VoiceConnectionState.RECONNECTING ->
                                stringResource(R.string.call_reconnecting)
                            isConnected && audioState.connectionState == VoiceConnectionState.FAILED ->
                                stringResource(R.string.call_failed)
                            isConnected && !audioState.peerConnected ->
                                stringResource(R.string.call_connecting)
                            isConnected -> formatDuration(callDurationSeconds)
                            partnerOnline -> stringResource(R.string.room_partner_connected)
                            partnerConnected -> stringResource(R.string.room_partner_offline)
                            else -> "Bekleniyor"
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                            border = BorderStroke(
                                1.dp,
                                if (isConnected) ext.online else outline.copy(alpha = 0.5f),
                            ),
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isConnected || partnerOnline) ext.online else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    AvatarPedestal3D(
                        name = partnerName,
                        avatar = partnerAvatar,
                        mood = partnerMood,
                        online = partnerOnline,
                        parallaxOffset = IntOffset(-parallaxX, parallaxY),
                        accent = secondary,
                        dimmed = !partnerConnected,
                    )
                }

                // Bottom edge voice call action bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when {
                        isIncoming -> {
                            Button(
                                onClick = onEndVoiceCall,
                                colors = ButtonDefaults.buttonColors(containerColor = ext.callEnd),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("stage_decline_call"),
                            ) {
                                Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.call_decline))
                            }
                            Spacer(Modifier.width(12.dp))
                            Button(
                                onClick = onAcceptVoiceCall,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ext.online,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("stage_accept_call"),
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.call_accept))
                            }
                        }

                        isRinging || isConnected -> {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier.testTag("stage_toggle_mute"),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (audioState.muted) ext.callEnd.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (audioState.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                            contentDescription = stringResource(if (audioState.muted) R.string.call_unmute else R.string.call_mute),
                                            tint = if (audioState.muted) ext.callEnd else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Button(
                                onClick = onEndVoiceCall,
                                colors = ButtonDefaults.buttonColors(containerColor = ext.callEnd),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("stage_hangup_call"),
                            ) {
                                Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.call_hangup))
                            }
                            Spacer(Modifier.width(12.dp))
                            IconButton(
                                onClick = onToggleSpeaker,
                                modifier = Modifier.testTag("stage_toggle_speaker"),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (audioState.speakerOn) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (audioState.speakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeDown,
                                            contentDescription = stringResource(R.string.call_speaker),
                                            tint = if (audioState.speakerOn) secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            Button(
                                onClick = onStartVoiceCall,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("stage_start_voice_call"),
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.call_start))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarPedestal3D(
    name: String,
    avatar: AvatarChoice,
    mood: MoodOption,
    online: Boolean,
    parallaxOffset: IntOffset,
    accent: Color,
    dimmed: Boolean = false,
) {
    val moodColor = moodAccentColor(mood.key)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .offset { parallaxOffset }
            .graphicsLayer { alpha = if (dimmed) 0.55f else 1f },
    ) {
        // Elevated floating mood chip
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = moodColor.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, moodColor.copy(alpha = 0.65f)),
            modifier = Modifier.offset { IntOffset(parallaxOffset.x / 2, -4) },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = moodIcon(mood.key),
                    contentDescription = null,
                    tint = moodColor,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = mood.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        PartnerAvatar(
            avatarChoice = avatar,
            size = 64.dp,
            borderColor = accent,
            borderWidth = 2.5.dp,
            online = online,
            contentDescription = name,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble3D(
    message: ChatMessage,
    isMine: Boolean,
    avatar: AvatarChoice,
    senderName: String,
    is3DMode: Boolean,
    stageTiltY: Float,
    depthFactor: Float,
    onLongClick: (() -> Unit)? = null,
) {
    val isEmotion = message.kind == "emotion"
    val mood = MoodOption.fromKey(message.moodKey)
    val emotionAccent = moodAccentColor(mood.key)
    val dist = abs(depthFactor).coerceIn(0f, 1.2f)
    val scale = if (is3DMode) (1f - dist * 0.055f).coerceIn(0.92f, 1f) else 1f
    val rotY = if (is3DMode) {
        val baseAngle = if (isMine) -5.5f else 5.5f
        (baseAngle + stageTiltY * 0.45f + message.depthSeed.toFloat() * 2.5f).coerceIn(-16f, 16f)
    } else 0f
    val rotX = if (is3DMode) (depthFactor * -6.5f).coerceIn(-10f, 10f) else 0f
    val bubbleAlpha = if (is3DMode) (1f - dist * 0.14f).coerceIn(0.8f, 1f) else 1f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.scaleX = scale
                this.scaleY = scale
                this.rotationY = rotY
                this.rotationX = rotX
                this.alpha = bubbleAlpha
                this.cameraDistance = 14f * density
            },
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!isMine) {
            PartnerAvatar(
                avatarChoice = avatar,
                size = 32.dp,
                borderColor = MaterialTheme.colorScheme.secondary,
                borderWidth = 1.5.dp,
                contentDescription = senderName,
            )
            Spacer(Modifier.width(8.dp))
        }

        val bubbleShape = RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = if (isMine) 20.dp else 6.dp,
            bottomEnd = if (isMine) 6.dp else 20.dp,
        )

        val containerBrush = when {
            isEmotion -> Brush.linearGradient(
                listOf(emotionAccent.copy(alpha = 0.34f), MaterialTheme.colorScheme.surfaceContainerHigh),
            )
            isMine -> Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                ),
            )
            else -> Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ),
            )
        }

        val borderColor = when {
            isEmotion -> emotionAccent.copy(alpha = 0.72f)
            isMine -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        }

        val bubbleModifier = Modifier
            .widthIn(max = 285.dp)
            .clip(bubbleShape)
            .background(containerBrush)
            .let { base ->
                if (onLongClick != null) {
                    base.combinedClickable(onClick = {}, onLongClick = onLongClick)
                } else {
                    base
                }
            }

        Surface(
            shape = bubbleShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = if (is3DMode) 8.dp else 1.dp,
            modifier = bubbleModifier,
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (isEmotion) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = emotionAccent.copy(alpha = 0.28f),
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = moodIcon(mood.key),
                                    contentDescription = null,
                                    tint = emotionAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = mood.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = mood.shortHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatClockTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }

        if (isMine) {
            Spacer(Modifier.width(8.dp))
            PartnerAvatar(
                avatarChoice = avatar,
                size = 32.dp,
                borderColor = MaterialTheme.colorScheme.primary,
                borderWidth = 1.5.dp,
                contentDescription = senderName,
            )
        }
    }
}
