package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.auth.onGoogleSignInClicked
import com.example.data.ActiveBurstBanner
import com.example.data.AvatarChoice
import com.example.data.ChatMessage
import com.example.data.CoupleRoom
import com.example.data.MainTab
import com.example.data.MemberState
import com.example.data.MoodEntry
import com.example.data.ReactionOption
import com.example.data.VideoPlatform
import com.example.data.VideoUrlParser
import com.example.data.WatchQueueItem
import com.example.data.WatchState
import com.example.media.LocalAudioState
import com.example.media.LocationFix
import com.example.media.LocationTracker
import com.example.media.WatchSyncEngine
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.ReactionBurstOverlay
import com.example.ui.components.RoomSettingsSheet
import com.example.ui.components.SakuraTwilightBackdrop
import com.example.ui.screens.Chat3DScreen
import com.example.ui.screens.LocationScreen
import com.example.ui.screens.MoodScreen
import com.example.ui.screens.WatchScreen
import com.google.firebase.Timestamp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.math.abs

private const val GUEST_USER_ID = "local_guest"
private const val GUEST_MAX_QUEUE = 50
private const val GUEST_MAX_MESSAGES = 120
private const val GUEST_MAX_MOODS = 40

// Purely in-memory display timestamp; GuestFistigimApp never reads or writes Firestore.
private fun localNowTimestamp(): Timestamp = Timestamp(Date())

/**
 * Ephemeral, strictly device-local workspace for users who enter via the Guest tab without an
 * account. Never initializes Firestore, anonymous Firebase Auth, or WebRTC signaling; partner
 * pairing, live sync, and voice calling remain gated behind Google Sign-In.
 */
@Composable
fun GuestFistigimApp(
    initialDisplayName: String,
    initialAvatar: AvatarChoice,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onProfileChanged: (String, AvatarChoice) -> Unit,
    onExitGuest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val locationTracker = remember(context) { LocationTracker(context.applicationContext) }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.WATCH) }
    var showSettings by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    var nextId by remember { mutableLongStateOf(1L) }

    var myMember by remember {
        mutableStateOf(
            MemberState(
                id = GUEST_USER_ID,
                userId = GUEST_USER_ID,
                displayName = initialDisplayName,
                avatarChoice = initialAvatar.key,
                online = true,
                createdAt = localNowTimestamp(),
                updatedAt = localNowTimestamp(),
            ),
        )
    }
    var watchState by remember { mutableStateOf(WatchState(updatedBy = GUEST_USER_ID)) }
    var watchQueue by remember { mutableStateOf<List<WatchQueueItem>>(emptyList()) }
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var moodHistory by remember { mutableStateOf<List<MoodEntry>>(emptyList()) }
    var activeBurst by remember { mutableStateOf<ActiveBurstBanner?>(null) }
    var sharingLocation by remember { mutableStateOf(false) }
    var lastLocalFix by remember { mutableStateOf<LocationFix?>(null) }

    var lastKnownPosMs by remember { mutableLongStateOf(0L) }
    var lastKnownDurationMs by remember { mutableLongStateOf(0L) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var burstJob by remember { mutableStateOf<Job?>(null) }

    fun allocateId(prefix: String): String = "${prefix}_${nextId++}"

    fun showInfo(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun triggerGoogleSignIn() {
        if (signingIn) return
        signingIn = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { signingIn = false },
            onAuthError = { msg ->
                signingIn = false
                showInfo(msg)
            },
            scope = scope,
            onAuthCancelled = { signingIn = false },
        )
    }

    fun promptGoogleForVoiceCall() {
        val message = context.getString(R.string.guest_call_requires_google)
        val actionLabel = context.getString(R.string.guest_sign_in_action)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                triggerGoogleSignIn()
            }
        }
    }

    fun stopLocalLocation() {
        locationTracker.stop()
        sharingLocation = false
        myMember = myMember.copy(sharingLocation = false, updatedAt = localNowTimestamp())
    }

    fun startLocalLocation() {
        sharingLocation = true
        locationTracker.start(
            onFix = { fix ->
                lastLocalFix = fix
                myMember = myMember.copy(
                    sharingLocation = true,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    accuracyMeters = fix.accuracyMeters,
                    locationUpdatedAt = localNowTimestamp(),
                    updatedAt = localNowTimestamp(),
                )
            },
            onError = { err ->
                stopLocalLocation()
                showInfo(err)
            },
        )
    }

    // Keep guest GPS strictly foreground-only and release on exit
    DisposableEffect(lifecycleOwner, locationTracker) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && sharingLocation) {
                stopLocalLocation()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            locationTracker.stop()
        }
    }

    BackHandler(enabled = selectedTab != MainTab.WATCH) {
        selectedTab = MainTab.WATCH
    }
    BackHandler(enabled = selectedTab == MainTab.WATCH) {
        onExitGuest()
    }

    fun appendMessage(text: String, kind: String = "text", moodKey: String = "") {
        val id = allocateId("gm")
        val seed = (abs(id.hashCode()) % 100) / 100.0
        val entry = ChatMessage(
            id = id,
            memberUids = listOf(GUEST_USER_ID),
            senderId = GUEST_USER_ID,
            text = text,
            kind = kind,
            moodKey = moodKey,
            depthSeed = seed,
            createdAt = localNowTimestamp(),
        )
        messages = (messages + entry).takeLast(GUEST_MAX_MESSAGES)
    }

    fun setLocalVideo(rawUrl: String, customTitle: String): Boolean {
        val parsed = VideoUrlParser.parseAndValidate(rawUrl)
        if (parsed == null) {
            showInfo(context.getString(R.string.watch_invalid_url))
            return false
        }
        countdownJob?.cancel()
        val title = customTitle.trim().take(120).ifBlank { parsed.defaultTitle }
        lastKnownPosMs = 0L
        lastKnownDurationMs = 0L
        watchState = watchState.copy(
            videoUrl = parsed.canonicalUrl,
            videoTitle = title,
            platform = parsed.platform.key,
            playing = parsed.platform.supportsPlaybackSync,
            buffering = false,
            positionMs = 0L,
            durationMs = 0L,
            revision = watchState.revision + 1L,
            countdownStartedAt = null,
            updatedBy = GUEST_USER_ID,
            updatedAt = localNowTimestamp(),
        )
        appendMessage("$title açıldı", kind = "system")
        return true
    }

    fun addLocalQueueItem(rawUrl: String, customTitle: String): Boolean {
        val parsed = VideoUrlParser.parseAndValidate(rawUrl)
        if (parsed == null) {
            showInfo(context.getString(R.string.watch_invalid_url))
            return false
        }
        val title = customTitle.trim().take(120).ifBlank { parsed.defaultTitle }
        val item = WatchQueueItem(
            id = allocateId("gq"),
            memberUids = listOf(GUEST_USER_ID),
            addedBy = GUEST_USER_ID,
            videoUrl = parsed.canonicalUrl,
            videoTitle = title,
            platform = parsed.platform.key,
            createdAt = localNowTimestamp(),
        )
        watchQueue = (watchQueue + item).take(GUEST_MAX_QUEUE)
        showInfo(context.getString(R.string.watch_queue_added))
        return true
    }

    fun syncLocalPlayback(playing: Boolean, positionMs: Long, buffering: Boolean) {
        val clamped = positionMs.coerceIn(0L, WatchSyncEngine.MAX_POSITION_MS)
        lastKnownPosMs = clamped
        watchState = watchState.copy(
            playing = playing,
            positionMs = clamped,
            buffering = buffering,
            countdownStartedAt = null,
            revision = watchState.revision + 1L,
            updatedBy = GUEST_USER_ID,
            updatedAt = localNowTimestamp(),
        )
    }

    fun triggerReaction(reaction: ReactionOption) {
        burstJob?.cancel()
        activeBurst = ActiveBurstBanner(
            id = allocateId("gr"),
            reaction = reaction,
            senderName = myMember.displayName,
            fromMe = true,
        )
        burstJob = scope.launch {
            delay(2_700L)
            activeBurst = null
        }
    }

    val roomTitle = stringResource(R.string.guest_room_title)
    val guestRoom = remember(roomTitle) {
        CoupleRoom(
            id = "guest_local",
            creatorId = GUEST_USER_ID,
            roomName = roomTitle,
            inviteCode = "",
            memberUids = listOf(GUEST_USER_ID),
            memberCount = 1L,
        )
    }
    val myAvatar = AvatarChoice.fromKey(myMember.avatarChoice)

    val navItems = listOf(
        Triple(MainTab.WATCH, stringResource(R.string.tab_watch), Icons.Rounded.Movie to Icons.Outlined.Movie),
        Triple(MainTab.CHAT, stringResource(R.string.tab_chat), Icons.Rounded.Forum to Icons.Outlined.Forum),
        Triple(MainTab.MOOD, stringResource(R.string.tab_mood), Icons.Rounded.Favorite to Icons.Outlined.FavoriteBorder),
        Triple(MainTab.LOCATION, stringResource(R.string.tab_location), Icons.Rounded.LocationOn to Icons.Outlined.LocationOn),
    )

    Box(modifier = Modifier.fillMaxSize()) {
        SakuraTwilightBackdrop()

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 8.dp,
                        ) {
                            navItems.forEach { (tab, label, icons) ->
                                val selected = tab == selectedTab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) icons.first else icons.second,
                                            contentDescription = label,
                                        )
                                    },
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}"),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding(),
                        ) {
                            Spacer(Modifier.height(16.dp))
                            navItems.forEach { (tab, label, icons) ->
                                val selected = tab == selectedTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectedTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) icons.first else icons.second,
                                            contentDescription = label,
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_tab_${tab.route}"),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GuestTopBar(
                            displayName = myMember.displayName,
                            myAvatar = myAvatar,
                            onOpenSettings = { showSettings = true },
                        )

                        GuestModeBanner(
                            signingIn = signingIn,
                            onSignInClick = ::triggerGoogleSignIn,
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            when (selectedTab) {
                                MainTab.WATCH -> WatchScreen(
                                    currentUserId = GUEST_USER_ID,
                                    isCreator = true,
                                    watchState = watchState,
                                    watchQueue = watchQueue,
                                    clockOffsetMs = 0L,
                                    myMember = myMember,
                                    partnerMember = null,
                                    partnerTyping = false,
                                    messages = messages,
                                    callState = null,
                                    audioState = LocalAudioState(),
                                    callDurationSeconds = 0L,
                                    onSetVideo = ::setLocalVideo,
                                    onAddToQueue = ::addLocalQueueItem,
                                    onPlayQueueItem = { item ->
                                        watchQueue = watchQueue.filterNot { it.id == item.id }
                                        setLocalVideo(item.videoUrl, item.videoTitle)
                                    },
                                    onRemoveQueueItem = { id ->
                                        watchQueue = watchQueue.filterNot { it.id == id }
                                    },
                                    onPlayNextInQueue = {
                                        val next = watchQueue.firstOrNull()
                                        if (next != null) {
                                            watchQueue = watchQueue.drop(1)
                                            setLocalVideo(next.videoUrl, next.videoTitle)
                                        }
                                    },
                                    onReportProgress = { pos, dur ->
                                        lastKnownPosMs = pos.coerceAtLeast(0L)
                                        if (dur > 0L) {
                                            lastKnownDurationMs = dur
                                            if (watchState.durationMs != dur) {
                                                watchState = watchState.copy(durationMs = dur)
                                            }
                                        }
                                    },
                                    onSyncPlayback = ::syncLocalPlayback,
                                    onSetPlaybackRate = { rate ->
                                        val clamped = WatchSyncEngine.clampRate(rate)
                                        val now = System.currentTimeMillis()
                                        val currentPos = WatchSyncEngine.projectPositionMs(
                                            positionMs = watchState.positionMs,
                                            durationMs = watchState.durationMs.coerceAtLeast(lastKnownDurationMs),
                                            playing = watchState.playing,
                                            playbackRate = watchState.playbackRate,
                                            updatedAtMs = watchState.updatedAt?.toDate()?.time ?: now,
                                            serverNowMs = now,
                                        )
                                        lastKnownPosMs = currentPos
                                        watchState = watchState.copy(
                                            playbackRate = clamped,
                                            positionMs = currentPos,
                                            revision = watchState.revision + 1L,
                                            updatedAt = localNowTimestamp(),
                                        )
                                    },
                                    onSeekRelative = { deltaMs ->
                                        val now = System.currentTimeMillis()
                                        val dur = watchState.durationMs.coerceAtLeast(lastKnownDurationMs)
                                        val base = if (watchState.playing) {
                                            WatchSyncEngine.projectPositionMs(
                                                positionMs = watchState.positionMs,
                                                durationMs = dur,
                                                playing = true,
                                                playbackRate = watchState.playbackRate,
                                                updatedAtMs = watchState.updatedAt?.toDate()?.time ?: now,
                                                serverNowMs = now,
                                            )
                                        } else {
                                            lastKnownPosMs.coerceAtLeast(watchState.positionMs)
                                        }
                                        val maxPos = if (dur > 0L) dur else WatchSyncEngine.MAX_POSITION_MS
                                        syncLocalPlayback(watchState.playing, (base + deltaMs).coerceIn(0L, maxPos), false)
                                    },
                                    onToggleHostLock = {
                                        watchState = watchState.copy(
                                            hostOnlyControl = !watchState.hostOnlyControl,
                                            updatedAt = localNowTimestamp(),
                                        )
                                    },
                                    onStartCountdown = {
                                        countdownJob?.cancel()
                                        watchState = watchState.copy(
                                            playing = false,
                                            countdownStartedAt = localNowTimestamp(),
                                            revision = watchState.revision + 1L,
                                            updatedAt = localNowTimestamp(),
                                        )
                                        countdownJob = scope.launch {
                                            delay(3_000L)
                                            val supportsSync = VideoPlatform.fromKey(watchState.platform).supportsPlaybackSync
                                            watchState = watchState.copy(
                                                playing = supportsSync,
                                                countdownStartedAt = null,
                                                revision = watchState.revision + 1L,
                                                updatedAt = localNowTimestamp(),
                                            )
                                        }
                                    },
                                    onSendReaction = ::triggerReaction,
                                    onDraftChanged = {},
                                    onSendMessage = { raw ->
                                        val clean = raw.trim().take(500)
                                        if (clean.isNotEmpty()) appendMessage(clean)
                                    },
                                    onDeleteMessage = { id ->
                                        messages = messages.filterNot { it.id == id && it.senderId == GUEST_USER_ID }
                                    },
                                    onStartVoiceCall = ::promptGoogleForVoiceCall,
                                    onAcceptVoiceCall = ::promptGoogleForVoiceCall,
                                    onEndVoiceCall = {},
                                    onToggleMute = {},
                                    onToggleSpeaker = {},
                                    onOpenFullChat = { selectedTab = MainTab.CHAT },
                                )

                                MainTab.CHAT -> Chat3DScreen(
                                    currentUserId = GUEST_USER_ID,
                                    myMember = myMember,
                                    partnerMember = null,
                                    messages = messages,
                                    callState = null,
                                    audioState = LocalAudioState(),
                                    callDurationSeconds = 0L,
                                    onSendMessage = { raw ->
                                        val clean = raw.trim().take(500)
                                        if (clean.isNotEmpty()) appendMessage(clean)
                                    },
                                    onSendEmotionCard = { mood ->
                                        appendMessage(mood.shortHint, kind = "emotion", moodKey = mood.key)
                                    },
                                    onStartVoiceCall = ::promptGoogleForVoiceCall,
                                    onAcceptVoiceCall = ::promptGoogleForVoiceCall,
                                    onEndVoiceCall = {},
                                    onToggleMute = {},
                                    onToggleSpeaker = {},
                                    partnerTyping = false,
                                    onDraftChanged = {},
                                    onDeleteMessage = { id ->
                                        messages = messages.filterNot { it.id == id && it.senderId == GUEST_USER_ID }
                                    },
                                )

                                MainTab.MOOD -> MoodScreen(
                                    currentUserId = GUEST_USER_ID,
                                    myMember = myMember,
                                    partnerMember = null,
                                    moodHistory = moodHistory,
                                    onShareMood = { mood, intensity, note ->
                                        val safeIntensity = intensity.toLong().coerceIn(1L, 5L)
                                        val safeNote = note.trim().take(240)
                                        val now = localNowTimestamp()
                                        myMember = myMember.copy(
                                            moodKey = mood.key,
                                            moodIntensity = safeIntensity,
                                            moodNote = safeNote,
                                            moodUpdatedAt = now,
                                            updatedAt = now,
                                        )
                                        val entry = MoodEntry(
                                            id = allocateId("gmd"),
                                            memberUids = listOf(GUEST_USER_ID),
                                            senderId = GUEST_USER_ID,
                                            moodKey = mood.key,
                                            intensity = safeIntensity,
                                            note = safeNote,
                                            createdAt = now,
                                        )
                                        moodHistory = (listOf(entry) + moodHistory).take(GUEST_MAX_MOODS)
                                        showInfo("${mood.label} kaydedildi")
                                    },
                                    onSendReaction = ::triggerReaction,
                                )

                                MainTab.LOCATION -> LocationScreen(
                                    myMember = myMember,
                                    partnerMember = null,
                                    sharingLocally = sharingLocation,
                                    lastLocalFix = lastLocalFix,
                                    onStartSharing = ::startLocalLocation,
                                    onStopSharing = ::stopLocalLocation,
                                    isGuest = true,
                                )
                            }
                        }
                    }
                }
            }
        }

        ReactionBurstOverlay(burst = activeBurst)
    }

    if (showSettings) {
        RoomSettingsSheet(
            room = guestRoom,
            myMember = myMember,
            partnerMember = null,
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
            onCopyCode = {},
            onSaveProfile = { name, avatar ->
                val cleanName = name.filterNot { it.isISOControl() }.trim().take(40)
                if (cleanName.isNotEmpty()) {
                    myMember = myMember.copy(
                        displayName = cleanName,
                        avatarChoice = avatar.key,
                        updatedAt = localNowTimestamp(),
                    )
                    onProfileChanged(cleanName, avatar)
                }
            },
            onLeaveRoom = {},
            onSignOut = onExitGuest,
            onDismiss = { showSettings = false },
            isGuest = true,
            onSignInWithGoogle = ::triggerGoogleSignIn,
        )
    }
}

@Composable
private fun GuestTopBar(
    displayName: String,
    myAvatar: AvatarChoice,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$displayName · ${stringResource(R.string.guest_status_subtitle)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
            modifier = Modifier.testTag("topbar_guest_badge"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.guest_badge),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        Spacer(Modifier.width(4.dp))

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("topbar_settings_button"),
        ) {
            PartnerAvatar(
                avatarChoice = myAvatar,
                size = 36.dp,
                borderColor = MaterialTheme.colorScheme.secondary,
                borderWidth = 1.5.dp,
                contentDescription = stringResource(R.string.cd_open_settings),
            )
        }
    }
}

@Composable
private fun GuestModeBanner(
    signingIn: Boolean,
    onSignInClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.guest_banner_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onSignInClick,
                enabled = !signingIn,
                modifier = Modifier.testTag("guest_banner_google_sign_in"),
            ) {
                if (signingIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.guest_banner_action),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
