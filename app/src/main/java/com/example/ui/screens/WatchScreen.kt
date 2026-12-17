package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarChoice
import com.example.data.CallState
import com.example.data.ChatMessage
import com.example.data.MemberState
import com.example.data.ParsedVideoUrl
import com.example.data.ReactionOption
import com.example.data.VideoPlatform
import com.example.data.VideoUrlParser
import com.example.data.WatchQueueItem
import com.example.data.WatchState
import com.example.media.LocalAudioState
import com.example.media.SyncHealth
import com.example.media.WatchSyncEngine
import com.example.ui.components.InteractiveReactionChip
import com.example.ui.components.reactionIcon
import com.example.ui.theme.LocalFistigimColors
import com.example.ui.theme.reactionAccentColor
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

private enum class WatchPanelTab { CHAT, QUEUE, DISCOVER }

private val PlaybackSpeedOptions = listOf(0.75, 1.0, 1.25, 1.5, 2.0)

@Composable
fun WatchScreen(
    currentUserId: String,
    isCreator: Boolean,
    watchState: WatchState?,
    watchQueue: List<WatchQueueItem>,
    clockOffsetMs: Long,
    myMember: MemberState?,
    partnerMember: MemberState?,
    partnerTyping: Boolean,
    messages: List<ChatMessage>,
    callState: CallState?,
    audioState: LocalAudioState,
    callDurationSeconds: Long,
    onSetVideo: (String, String) -> Boolean,
    onAddToQueue: (String, String) -> Boolean,
    onPlayQueueItem: (WatchQueueItem) -> Unit,
    onRemoveQueueItem: (String) -> Unit,
    onPlayNextInQueue: () -> Unit,
    onReportProgress: (Long, Long) -> Unit,
    onSyncPlayback: (Boolean, Long, Boolean) -> Unit,
    onSetPlaybackRate: (Double) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onToggleHostLock: () -> Unit,
    onStartCountdown: () -> Unit,
    onSendReaction: (ReactionOption) -> Unit,
    onDraftChanged: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onStartVoiceCall: () -> Unit,
    onAcceptVoiceCall: () -> Unit,
    onEndVoiceCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onOpenFullChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current

    val activeWatch = watchState ?: WatchState()
    val hasVideo = activeWatch.videoUrl.isNotBlank()
    val platform = VideoPlatform.fromKey(activeWatch.platform)
    val canControl = !activeWatch.hostOnlyControl || isCreator
    val inCall = callState?.status == "ringing" || callState?.status == "connected"

    var showVideoDialog by remember { mutableStateOf(false) }
    var dialogPrefillCurrent by remember { mutableStateOf(false) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var activePanel by rememberSaveable { mutableStateOf(WatchPanelTab.CHAT) }
    var localPositionMs by remember { mutableLongStateOf(activeWatch.positionMs) }
    var localDurationMs by remember { mutableLongStateOf(activeWatch.durationMs) }
    var syncHealth by remember { mutableStateOf(SyncHealth.IDLE) }
    var syncNonce by remember { mutableIntStateOf(0) }
    var videoVolume by remember { mutableFloatStateOf(0.85f) }
    var videoMuted by remember { mutableStateOf(false) }
    var showVolumeSlider by remember { mutableStateOf(false) }
    var detectedBrowsedVideo by remember { mutableStateOf<ParsedVideoUrl?>(null) }
    var countdownSeconds by remember { mutableStateOf<Int?>(null) }
    var lastSeenMessageCount by remember { mutableIntStateOf(messages.size) }

    // Keep screen awake while actively watching a video
    DisposableEffect(view, hasVideo, activeWatch.playing) {
        view.keepScreenOn = hasVideo && activeWatch.playing
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(activeWatch.videoUrl) {
        localPositionMs = activeWatch.positionMs
        localDurationMs = activeWatch.durationMs
        detectedBrowsedVideo = null
        if (!hasVideo) {
            isFullscreen = false
            syncHealth = SyncHealth.IDLE
        }
    }

    LaunchedEffect(activeWatch.positionMs, activeWatch.playing) {
        if (!activeWatch.playing || abs(localPositionMs - activeWatch.positionMs) > 2_000L) {
            localPositionMs = activeWatch.positionMs
        }
    }

    LaunchedEffect(activeWatch.durationMs) {
        if (activeWatch.durationMs > 0L) localDurationMs = activeWatch.durationMs
    }

    LaunchedEffect(activePanel, messages.size) {
        if (activePanel == WatchPanelTab.CHAT) {
            lastSeenMessageCount = messages.size
        }
    }
    val hasUnreadChat = activePanel != WatchPanelTab.CHAT && messages.size > lastSeenMessageCount

    // Reactive 3-2-1 shared countdown timer
    LaunchedEffect(activeWatch.countdownStartedAt, clockOffsetMs) {
        val startedMs = activeWatch.countdownStartedAt?.toDate()?.time
        if (startedMs == null) {
            countdownSeconds = null
            return@LaunchedEffect
        }
        while (true) {
            val serverNow = WatchSyncEngine.estimateServerNowMs(System.currentTimeMillis(), clockOffsetMs)
            val info = WatchSyncEngine.countdownRemaining(startedMs, serverNow)
            if (!info.active) {
                countdownSeconds = null
                break
            }
            countdownSeconds = info.remainingSeconds
            delay(180L)
        }
    }

    fun openExternalSafe(url: String) {
        if (VideoUrlParser.isSafeWebNavigation(url)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    val myAvatar = AvatarChoice.fromKey(myMember?.avatarChoice)
    val partnerAvatar = AvatarChoice.fromKey(
        partnerMember?.avatarChoice
            ?: if (myAvatar == AvatarChoice.PARTNER_A) AvatarChoice.PARTNER_B.key else AvatarChoice.PARTNER_A.key,
    )
    val partnerName = partnerMember?.displayName?.ifBlank { stringResource(R.string.room_partner_default) }
        ?: stringResource(R.string.room_partner_default)

    val stageContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VideoStageCard(
                watchState = activeWatch,
                hasVideo = hasVideo,
                platform = platform,
                isCreator = isCreator,
                canControl = canControl,
                clockOffsetMs = clockOffsetMs,
                syncNonce = syncNonce,
                syncHealth = syncHealth,
                isFullscreen = isFullscreen,
                localPositionMs = localPositionMs,
                displayDurationMs = if (localDurationMs > 0L) localDurationMs else activeWatch.durationMs,
                videoVolume = videoVolume,
                videoMuted = videoMuted,
                showVolumeSlider = showVolumeSlider,
                hasNextInQueue = watchQueue.isNotEmpty(),
                countdownSeconds = countdownSeconds,
                inCall = inCall,
                callMuted = audioState.muted,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                onTelemetry = { pos, dur, _, health ->
                    localPositionMs = pos
                    if (dur > 0L) localDurationMs = dur
                    syncHealth = health
                    onReportProgress(pos, dur)
                },
                onUserStateChanged = { playing, pos, buffering ->
                    localPositionMs = pos
                    onSyncPlayback(playing, pos, buffering)
                },
                onUserRateChanged = onSetPlaybackRate,
                onVideoEnded = onPlayNextInQueue,
                onDetectedBrowsedVideo = { detectedBrowsedVideo = it },
                onOpenExternal = ::openExternalSafe,
                onSeekTo = { pos ->
                    localPositionMs = pos
                    onSyncPlayback(activeWatch.playing, pos, false)
                },
                onSeekRelative = onSeekRelative,
                onTogglePlayPause = { onSyncPlayback(!activeWatch.playing, localPositionMs, false) },
                onPlayNext = onPlayNextInQueue,
                onManualSync = {
                    syncNonce += 1
                    if (canControl && platform.supportsPlaybackSync) {
                        onSyncPlayback(activeWatch.playing, localPositionMs, false)
                    }
                },
                onStartCountdown = onStartCountdown,
                onToggleHostLock = onToggleHostLock,
                onToggleVolumeSlider = { showVolumeSlider = !showVolumeSlider },
                onToggleVideoMute = { videoMuted = !videoMuted },
                onVolumeChange = {
                    videoVolume = it
                    if (it > 0f && videoMuted) videoMuted = false
                },
                onOpenUrlDialog = {
                    dialogPrefillCurrent = hasVideo
                    showVideoDialog = true
                },
                onSendReaction = onSendReaction,
                onToggleCallMute = onToggleMute,
            )

            // 1-tap banner when a syncable YouTube/Vimeo/Dailymotion/Twitch video is found while browsing
            val detected = detectedBrowsedVideo
            AnimatedVisibility(visible = detected != null, enter = fadeIn(), exit = fadeOut()) {
                if (detected != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watch_detected_video_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.watch_detected_banner_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = detected.defaultTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    onSetVideo(detected.canonicalUrl, detected.defaultTitle)
                                    detectedBrowsedVideo = null
                                },
                                enabled = canControl,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("watch_detected_launch_button"),
                            ) {
                                Text(stringResource(R.string.watch_detected_banner_action))
                            }
                        }
                    }
                }
            }

            // Inline WebRTC voice dock with speaking glow
            WatchVoiceBar(
                currentUserId = currentUserId,
                partnerName = partnerName,
                partnerAvatar = partnerAvatar,
                partnerOnline = partnerMember?.online == true,
                callState = callState,
                audioState = audioState,
                callDurationSeconds = callDurationSeconds,
                onStartCall = onStartVoiceCall,
                onAcceptCall = onAcceptVoiceCall,
                onEndCall = onEndVoiceCall,
                onToggleMute = onToggleMute,
                onToggleSpeaker = onToggleSpeaker,
            )

            // Instant emotion burst strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReactionOption.entries.forEach { reaction ->
                    InteractiveReactionChip(
                        reaction = reaction,
                        onClick = { onSendReaction(reaction) },
                    )
                }
            }
        }
    }

    val panelCard: @Composable (Modifier) -> Unit = { panelModifier ->
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = panelModifier,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PanelTabChip(
                        selected = activePanel == WatchPanelTab.CHAT,
                        icon = Icons.Rounded.Forum,
                        label = stringResource(R.string.watch_tab_chat),
                        showDot = hasUnreadChat,
                        tag = "watch_tab_chat",
                        onClick = { activePanel = WatchPanelTab.CHAT },
                        modifier = Modifier.weight(1f),
                    )
                    val queueLabel = if (watchQueue.isNotEmpty()) {
                        "${stringResource(R.string.watch_tab_queue)} (${watchQueue.size})"
                    } else {
                        stringResource(R.string.watch_tab_queue)
                    }
                    PanelTabChip(
                        selected = activePanel == WatchPanelTab.QUEUE,
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        label = queueLabel,
                        showDot = false,
                        tag = "watch_tab_queue",
                        onClick = { activePanel = WatchPanelTab.QUEUE },
                        modifier = Modifier.weight(1f),
                    )
                    PanelTabChip(
                        selected = activePanel == WatchPanelTab.DISCOVER,
                        icon = Icons.Rounded.Explore,
                        label = stringResource(R.string.watch_tab_discover),
                        showDot = false,
                        tag = "watch_tab_discover",
                        onClick = { activePanel = WatchPanelTab.DISCOVER },
                        modifier = Modifier.weight(1f),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activePanel) {
                        WatchPanelTab.CHAT -> WatchChatPanel(
                            currentUserId = currentUserId,
                            myMember = myMember,
                            partnerMember = partnerMember,
                            partnerName = partnerName,
                            partnerTyping = partnerTyping,
                            messages = messages,
                            hasSyncedVideo = hasVideo && platform.supportsPlaybackSync,
                            currentPositionMs = localPositionMs,
                            onDraftChanged = onDraftChanged,
                            onSendMessage = onSendMessage,
                            onDeleteMessage = onDeleteMessage,
                            onOpenFullChat = onOpenFullChat,
                        )
                        WatchPanelTab.QUEUE -> WatchQueuePanel(
                            queue = watchQueue,
                            canControl = canControl,
                            onAddClick = {
                                dialogPrefillCurrent = false
                                showVideoDialog = true
                            },
                            onPlayItem = onPlayQueueItem,
                            onRemoveItem = onRemoveQueueItem,
                        )
                        WatchPanelTab.DISCOVER -> WatchDiscoverPanel(
                            canControl = canControl,
                            onPlayUrl = { url, title -> onSetVideo(url, title) },
                            onQueueUrl = { url, title -> onAddToQueue(url, title) },
                        )
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        if (isExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                ) {
                    stageContent()
                }
                panelCard(
                    Modifier
                        .weight(0.9f)
                        .fillMaxHeight(),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                stageContent()
                panelCard(
                    Modifier
                        .fillMaxWidth()
                        .height(400.dp),
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (showVideoDialog) {
        VideoUrlDialog(
            initialUrl = if (dialogPrefillCurrent) activeWatch.videoUrl else "",
            initialTitle = if (dialogPrefillCurrent) activeWatch.videoTitle else "",
            canControl = canControl,
            onDismiss = { showVideoDialog = false },
            onPlayNow = { url, title ->
                val ok = onSetVideo(url, title)
                if (ok) showVideoDialog = false
                ok
            },
            onAddToQueue = { url, title ->
                val ok = onAddToQueue(url, title)
                if (ok) {
                    showVideoDialog = false
                    activePanel = WatchPanelTab.QUEUE
                }
                ok
            },
        )
    }
}

@Composable
private fun VideoStageCard(
    watchState: WatchState,
    hasVideo: Boolean,
    platform: VideoPlatform,
    isCreator: Boolean,
    canControl: Boolean,
    clockOffsetMs: Long,
    syncNonce: Int,
    syncHealth: SyncHealth,
    isFullscreen: Boolean,
    localPositionMs: Long,
    displayDurationMs: Long,
    videoVolume: Float,
    videoMuted: Boolean,
    showVolumeSlider: Boolean,
    hasNextInQueue: Boolean,
    countdownSeconds: Int?,
    inCall: Boolean,
    callMuted: Boolean,
    onToggleFullscreen: () -> Unit,
    onTelemetry: (Long, Long, Boolean, SyncHealth) -> Unit,
    onUserStateChanged: (Boolean, Long, Boolean) -> Unit,
    onUserRateChanged: (Double) -> Unit,
    onVideoEnded: () -> Unit,
    onDetectedBrowsedVideo: (ParsedVideoUrl?) -> Unit,
    onOpenExternal: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onManualSync: () -> Unit,
    onStartCountdown: () -> Unit,
    onToggleHostLock: () -> Unit,
    onToggleVolumeSlider: () -> Unit,
    onToggleVideoMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenUrlDialog: () -> Unit,
    onSendReaction: (ReactionOption) -> Unit,
    onToggleCallMute: () -> Unit,
) {
    val ext = LocalFistigimColors.current
    var showSpeedMenu by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableLongStateOf(0L) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(ext.cinemaScrim),
            ) {
                if (hasVideo) {
                    WatchVideoPlayer(
                        watchState = watchState,
                        clockOffsetMs = clockOffsetMs,
                        syncNonce = syncNonce,
                        isFullscreen = isFullscreen,
                        onExitFullscreen = onToggleFullscreen,
                        volume = videoVolume,
                        muted = videoMuted,
                        canControl = canControl,
                        countdownSeconds = countdownSeconds,
                        onTelemetry = onTelemetry,
                        onUserStateChanged = onUserStateChanged,
                        onUserRateChanged = onUserRateChanged,
                        onVideoEnded = onVideoEnded,
                        onDetectedBrowsedVideo = onDetectedBrowsedVideo,
                        onOpenExternal = onOpenExternal,
                        fullscreenOverlay = {
                            FullscreenControlsOverlay(
                                title = watchState.videoTitle,
                                playing = watchState.playing,
                                supportsSync = platform.supportsPlaybackSync,
                                canControl = canControl,
                                inCall = inCall,
                                callMuted = callMuted,
                                videoMuted = videoMuted,
                                onExit = onToggleFullscreen,
                                onTogglePlayPause = onTogglePlayPause,
                                onToggleCallMute = onToggleCallMute,
                                onToggleVideoMute = onToggleVideoMute,
                                onSendReaction = onSendReaction,
                            )
                        },
                    )
                    if (!isFullscreen) {
                        IconButton(
                            onClick = onToggleFullscreen,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .testTag("watch_fullscreen_button"),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ext.cinemaScrim.copy(alpha = 0.65f),
                                modifier = Modifier.size(36.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = stringResource(R.string.watch_fullscreen),
                                        tint = ext.onCinemaScrim,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    EmptyCinemaStage()
                }
            }

            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                // Status badge + Title + URL Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val badgeText = when {
                                !hasVideo -> "Özel Sinema Odası"
                                !platform.supportsPlaybackSync -> "${platform.label} · ${stringResource(R.string.watch_sync_manual)}"
                                syncHealth == SyncHealth.BUFFERING -> "${platform.label} · ${stringResource(R.string.watch_sync_buffering)}"
                                syncHealth == SyncHealth.SYNCING -> "${platform.label} · ${stringResource(R.string.watch_sync_syncing)}"
                                syncHealth == SyncHealth.DRIFTING -> "${platform.label} · ${stringResource(R.string.watch_sync_drifting)}"
                                watchState.playing -> "${platform.label} · ${stringResource(R.string.watch_sync_synced)}"
                                else -> "${platform.label} · ${stringResource(R.string.watch_sync_paused)}"
                            }
                            val badgeColor = when {
                                !hasVideo -> MaterialTheme.colorScheme.onSurfaceVariant
                                syncHealth == SyncHealth.DRIFTING -> ext.callEnd
                                syncHealth == SyncHealth.BUFFERING || syncHealth == SyncHealth.SYNCING -> MaterialTheme.colorScheme.secondary
                                watchState.playing && platform.supportsPlaybackSync -> ext.online
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeColor.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                            if (watchState.hostOnlyControl) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(11.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = stringResource(R.string.watch_host_locked_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = watchState.videoTitle.ifBlank { stringResource(R.string.watch_title) },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onOpenUrlDialog,
                        modifier = Modifier.testTag("watch_change_video_button"),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = stringResource(
                                        if (hasVideo) R.string.watch_change_video else R.string.watch_pick_video,
                                    ),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                if (hasVideo && platform.supportsPlaybackSync) {
                    Spacer(Modifier.height(4.dp))
                    val shownPosMs = if (isScrubbing) scrubMs else localPositionMs
                    if (displayDurationMs > 0L) {
                        val sliderFraction = (shownPosMs.toFloat() / displayDurationMs.toFloat()).coerceIn(0f, 1f)
                        Slider(
                            value = sliderFraction,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubMs = (frac * displayDurationMs).toLong().coerceIn(0L, displayDurationMs)
                            },
                            onValueChangeFinished = {
                                val target = scrubMs
                                isScrubbing = false
                                if (canControl) onSeekTo(target)
                            },
                            enabled = canControl,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("watch_timeline_slider"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = WatchSyncEngine.formatTimestamp(shownPosMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        if (displayDurationMs > 0L) {
                            Text(
                                text = WatchSyncEngine.formatTimestamp(displayDurationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    // Primary transport row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { onSeekRelative(-10_000L) },
                            enabled = canControl,
                            modifier = Modifier.testTag("watch_rewind_button"),
                        ) {
                            Icon(Icons.Rounded.Replay10, contentDescription = stringResource(R.string.watch_rewind))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onTogglePlayPause,
                            enabled = canControl,
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("watch_play_pause_button"),
                        ) {
                            Icon(
                                imageVector = if (watchState.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(
                                    if (watchState.playing) R.string.watch_pause else R.string.watch_play,
                                ),
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = { onSeekRelative(10_000L) },
                            enabled = canControl,
                            modifier = Modifier.testTag("watch_forward_button"),
                        ) {
                            Icon(Icons.Rounded.Forward10, contentDescription = stringResource(R.string.watch_forward))
                        }
                        IconButton(
                            onClick = onPlayNext,
                            enabled = canControl && hasNextInQueue,
                            modifier = Modifier.testTag("watch_next_button"),
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.watch_next))
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    // Utility row: Speed, Volume, Host Lock, 3-2-1, Sync, External
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            val rateLabel = String.format(Locale.US, "%.2f", WatchSyncEngine.clampRate(watchState.playbackRate))
                                .trimEnd('0')
                                .trimEnd('.') + "x"
                            OutlinedButton(
                                onClick = { showSpeedMenu = true },
                                enabled = canControl,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("watch_speed_button"),
                            ) {
                                Icon(Icons.Rounded.Speed, contentDescription = stringResource(R.string.watch_speed_cd), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(rateLabel, style = MaterialTheme.typography.labelMedium)
                            }
                            DropdownMenu(
                                expanded = showSpeedMenu,
                                onDismissRequest = { showSpeedMenu = false },
                            ) {
                                PlaybackSpeedOptions.forEach { speed ->
                                    val label = String.format(Locale.US, "%.2f", speed)
                                        .trimEnd('0')
                                        .trimEnd('.') + "x"
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                fontWeight = if (abs(watchState.playbackRate - speed) < 0.02) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            showSpeedMenu = false
                                            onUserRateChanged(speed)
                                        },
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onStartCountdown,
                            enabled = canControl,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("watch_countdown_button"),
                        ) {
                            Icon(Icons.Rounded.Timer, contentDescription = stringResource(R.string.watch_countdown_cd), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.watch_countdown_button), style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = onManualSync,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("watch_sync_button"),
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.watch_sync_now), style = MaterialTheme.typography.labelMedium)
                        }

                        IconButton(
                            onClick = onToggleVolumeSlider,
                            modifier = Modifier.testTag("watch_volume_toggle"),
                        ) {
                            Icon(
                                imageVector = if (videoMuted || videoVolume <= 0.01f) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.watch_volume_cd),
                                tint = if (showVolumeSlider) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (isCreator) {
                            IconButton(
                                onClick = onToggleHostLock,
                                modifier = Modifier.testTag("watch_host_lock_button"),
                            ) {
                                Icon(
                                    imageVector = if (watchState.hostOnlyControl) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = stringResource(
                                        if (watchState.hostOnlyControl) R.string.watch_host_lock_on else R.string.watch_host_lock_off,
                                    ),
                                    tint = if (watchState.hostOnlyControl) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        IconButton(
                            onClick = { onOpenExternal(watchState.videoUrl) },
                            modifier = Modifier.testTag("watch_open_external_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = stringResource(R.string.watch_open_external),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    AnimatedVisibility(visible = showVolumeSlider) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onToggleVideoMute) {
                                Icon(
                                    imageVector = if (videoMuted || videoVolume <= 0.01f) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = stringResource(R.string.watch_volume_cd),
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            Slider(
                                value = if (videoMuted) 0f else videoVolume,
                                onValueChange = onVolumeChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("watch_volume_slider"),
                            )
                        }
                    }
                } else {
                    if (hasVideo) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.watch_web_sync_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onOpenUrlDialog,
                            enabled = canControl || !hasVideo,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("watch_pick_video_button"),
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(if (hasVideo) R.string.watch_change_video else R.string.watch_pick_video),
                                maxLines = 1,
                            )
                        }
                        if (hasVideo) {
                            OutlinedButton(
                                onClick = onStartCountdown,
                                enabled = canControl,
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("watch_countdown_button"),
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = stringResource(R.string.watch_countdown_cd), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.watch_countdown_button))
                            }
                            if (isCreator) {
                                IconButton(
                                    onClick = onToggleHostLock,
                                    modifier = Modifier.testTag("watch_host_lock_button"),
                                ) {
                                    Icon(
                                        imageVector = if (watchState.hostOnlyControl) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                        contentDescription = stringResource(
                                            if (watchState.hostOnlyControl) R.string.watch_host_lock_on else R.string.watch_host_lock_off,
                                        ),
                                        tint = if (watchState.hostOnlyControl) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onOpenExternal(watchState.videoUrl) },
                                modifier = Modifier.testTag("watch_open_external_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInBrowser,
                                    contentDescription = stringResource(R.string.watch_open_external),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.EmptyCinemaStage() {
    val ext = LocalFistigimColors.current
    Image(
        painter = painterResource(id = R.drawable.couple_banner),
        contentDescription = stringResource(R.string.cd_couple_portrait),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        ext.cinemaScrim.copy(alpha = 0.45f),
                        ext.cinemaScrim.copy(alpha = 0.88f),
                    ),
                ),
            ),
    )
    Column(
        modifier = Modifier
            .align(Alignment.Center)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.watch_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = ext.onCinemaScrim,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.watch_empty_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = ext.onCinemaScrim.copy(alpha = 0.84f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BoxScope.FullscreenControlsOverlay(
    title: String,
    playing: Boolean,
    supportsSync: Boolean,
    canControl: Boolean,
    inCall: Boolean,
    callMuted: Boolean,
    videoMuted: Boolean,
    onExit: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleCallMute: () -> Unit,
    onToggleVideoMute: () -> Unit,
    onSendReaction: (ReactionOption) -> Unit,
) {
    val ext = LocalFistigimColors.current
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(visible, playing) {
        if (visible && playing) {
            delay(4_000L)
            visible = false
        }
    }

    // Subtle always-available top-right tap region so overlay can always be restored without blocking WebView controls
    if (!visible) {
        IconButton(
            onClick = { visible = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(8.dp)
                .testTag("watch_fs_show_controls"),
        ) {
            Surface(
                shape = CircleShape,
                color = ext.cinemaScrim.copy(alpha = 0.55f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = stringResource(R.string.watch_exit_fullscreen),
                        tint = ext.onCinemaScrim,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(ext.cinemaScrim.copy(alpha = 0.85f), ext.cinemaScrim.copy(alpha = 0f))),
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { visible = false },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title.ifBlank { stringResource(R.string.watch_title) },
                style = MaterialTheme.typography.titleSmall,
                color = ext.onCinemaScrim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onExit,
                modifier = Modifier.testTag("watch_exit_fullscreen_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FullscreenExit,
                    contentDescription = stringResource(R.string.watch_exit_fullscreen),
                    tint = ext.onCinemaScrim,
                )
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(ext.cinemaScrim.copy(alpha = 0f), ext.cinemaScrim.copy(alpha = 0.88f))),
                )
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (supportsSync && canControl) {
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (playing) R.string.watch_pause else R.string.watch_play),
                            tint = ext.onCinemaScrim,
                        )
                    }
                }
                if (supportsSync) {
                    IconButton(onClick = onToggleVideoMute) {
                        Icon(
                            imageVector = if (videoMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = stringResource(R.string.watch_volume_cd),
                            tint = ext.onCinemaScrim,
                        )
                    }
                }
                if (inCall) {
                    IconButton(onClick = onToggleCallMute) {
                        Icon(
                            imageVector = if (callMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = stringResource(if (callMuted) R.string.call_unmute else R.string.call_mute),
                            tint = if (callMuted) ext.callEnd else ext.online,
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf(ReactionOption.HEART, ReactionOption.LAUGH, ReactionOption.HUG).forEach { reaction ->
                    IconButton(onClick = { onSendReaction(reaction) }) {
                        Icon(
                            imageVector = reactionIcon(reaction.key),
                            contentDescription = reaction.label,
                            tint = reactionAccentColor(reaction.key),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelTabChip(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    showDot: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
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
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showDot) {
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}
