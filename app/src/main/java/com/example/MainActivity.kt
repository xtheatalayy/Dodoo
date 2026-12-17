package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Button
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutSafely
import com.example.data.AvatarChoice
import com.example.data.CoupleRoom
import com.example.data.FistigimRepository
import com.example.data.MainTab
import com.example.data.UiState
import com.example.media.LocationTracker
import com.example.media.VoiceCallManager
import com.example.ui.FistigimViewModel
import com.example.ui.GuestFistigimApp
import com.example.ui.components.ActiveCallBanner
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.ReactionBurstOverlay
import com.example.ui.components.RoomSettingsSheet
import com.example.ui.components.SakuraTwilightBackdrop
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.Chat3DScreen
import com.example.ui.screens.LocationScreen
import com.example.ui.screens.MoodScreen
import com.example.ui.screens.PairingScreen
import com.example.ui.screens.WatchScreen
import com.example.ui.theme.FistigimTheme
import com.example.ui.theme.LocalFistigimColors
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        setContent {
            var darkTheme by rememberSaveable { mutableStateOf(true) }
            DisposableEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                onDispose {}
            }
            FistigimTheme(darkTheme = darkTheme) {
                FistigimAppRoot(
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = it },
                )
            }
        }
    }
}

@Composable
private fun FistigimAppRoot(
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    auth: FirebaseAuth = Firebase.auth,
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var guestDisplayName by rememberSaveable { mutableStateOf<String?>(null) }
    var guestAvatarKey by rememberSaveable { mutableStateOf(AvatarChoice.PARTNER_A.key) }
    var skipAutoSignIn by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(user?.uid) {
        if (user != null) {
            guestDisplayName = null
            skipAutoSignIn = false
        }
    }

    if (user == null) {
        val activeGuestName = guestDisplayName
        if (activeGuestName != null) {
            key("guest") {
                GuestFistigimApp(
                    initialDisplayName = activeGuestName,
                    initialAvatar = AvatarChoice.fromKey(guestAvatarKey),
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onProfileChanged = { updatedName, updatedAvatar ->
                        guestDisplayName = updatedName
                        guestAvatarKey = updatedAvatar.key
                    },
                    onExitGuest = {
                        skipAutoSignIn = true
                        guestDisplayName = null
                    },
                )
            }
        } else {
            AuthScreen(
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
                allowAutoSignIn = !skipAutoSignIn,
                onAuthSuccess = { skipAutoSignIn = false },
                onContinueAsGuest = { name, avatar ->
                    guestDisplayName = name
                    guestAvatarKey = avatar.key
                },
            )
        }
    } else {
        key(user.uid) {
            AuthenticatedFistigimApp(
                currentUserId = user.uid,
                initialDisplayName = user.displayName?.trim().orEmpty(),
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme,
                onSignedOut = { skipAutoSignIn = true },
            )
        }
    }
}

@Composable
private fun AuthenticatedFistigimApp(
    currentUserId: String,
    initialDisplayName: String,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val viewModel: FistigimViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FistigimViewModel(
                    repository = FistigimRepository(db),
                    voiceCallManager = VoiceCallManager(app.applicationContext),
                    locationTracker = LocationTracker(app.applicationContext),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                )
            }
        },
    )

    // Keep foreground presence accurate and stop foreground-only location sharing on ON_STOP
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val coupleRoomState by viewModel.coupleRoomState.collectAsStateWithLifecycle()
    val pairingBusy by viewModel.pairingBusy.collectAsStateWithLifecycle()
    val pairingError by viewModel.pairingError.collectAsStateWithLifecycle()

    fun performSignOut() {
        onSignedOut()
        signOutSafely(
            credentialManager = credentialManager,
            scope = scope,
            beforeSignOut = { viewModel.cleanupBeforeSignOut() },
        )
    }

    when (val profile = profileState) {
        UiState.Loading -> FullscreenLoading()
        is UiState.Error -> FullscreenError(
            message = profile.message,
            actionLabel = stringResource(R.string.room_sign_out),
            onAction = ::performSignOut,
        )
        is UiState.Success -> {
            val userProfile = profile.data
            if (userProfile == null || userProfile.coupleId.isBlank()) {
                PairingScreen(
                    initialName = userProfile?.displayName?.ifBlank { initialDisplayName } ?: initialDisplayName,
                    initialAvatar = AvatarChoice.fromKey(userProfile?.avatarChoice),
                    busy = pairingBusy,
                    errorMessage = pairingError,
                    onCreateRoom = { name, avatar -> viewModel.createRoom(name, avatar) },
                    onJoinRoom = { code, name, avatar -> viewModel.joinRoom(code, name, avatar) },
                    onSignOut = ::performSignOut,
                )
            } else {
                when (val roomResult = coupleRoomState) {
                    UiState.Loading -> FullscreenLoading()
                    is UiState.Error -> FullscreenError(
                        message = "Oda bilgisine ulaşılamadı. Yeni bir oda kurabilir veya başka bir koda katılabilirsin.",
                        actionLabel = "Eşleştirme Ekranına Dön",
                        onAction = { viewModel.resetBrokenCouplePointer() },
                        secondaryLabel = stringResource(R.string.room_sign_out),
                        onSecondary = ::performSignOut,
                    )
                    is UiState.Success -> {
                        val room = roomResult.data
                        if (room == null) {
                            PairingScreen(
                                initialName = userProfile.displayName.ifBlank { initialDisplayName },
                                initialAvatar = AvatarChoice.fromKey(userProfile.avatarChoice),
                                busy = pairingBusy,
                                errorMessage = pairingError,
                                onCreateRoom = { name, avatar -> viewModel.createRoom(name, avatar) },
                                onJoinRoom = { code, name, avatar -> viewModel.joinRoom(code, name, avatar) },
                                onSignOut = ::performSignOut,
                            )
                        } else {
                            FistigimMainShell(
                                room = room,
                                viewModel = viewModel,
                                darkTheme = darkTheme,
                                onToggleTheme = onToggleTheme,
                                onSignOut = ::performSignOut,
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class PendingCallAction { START, ACCEPT }

@Composable
private fun FistigimMainShell(
    room: CoupleRoom,
    viewModel: FistigimViewModel,
    darkTheme: Boolean,
    onToggleTheme: (Boolean) -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.WATCH) }
    var showSettings by remember { mutableStateOf(false) }
    var pendingCallAction by remember { mutableStateOf<PendingCallAction?>(null) }

    val myMember by viewModel.myMember.collectAsStateWithLifecycle()
    val partnerMember by viewModel.partnerMember.collectAsStateWithLifecycle()
    val watchState by viewModel.watchState.collectAsStateWithLifecycle()
    val watchQueue by viewModel.watchQueue.collectAsStateWithLifecycle()
    val clockOffsetMs by viewModel.clockOffsetMs.collectAsStateWithLifecycle()
    val partnerTyping by viewModel.partnerTyping.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val moodHistory by viewModel.moodHistory.collectAsStateWithLifecycle()
    val activeBurst by viewModel.activeBurst.collectAsStateWithLifecycle()
    val audioState by viewModel.audioState.collectAsStateWithLifecycle()
    val callDuration by viewModel.callDurationSeconds.collectAsStateWithLifecycle()
    val sharingLocation by viewModel.sharingLocationLocally.collectAsStateWithLifecycle()
    val lastLocalFix by viewModel.lastLocalFix.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeStatusMessage()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingCallAction
        pendingCallAction = null
        if (granted) {
            when (action) {
                PendingCallAction.START -> viewModel.startVoiceCall()
                PendingCallAction.ACCEPT -> viewModel.acceptVoiceCall()
                null -> Unit
            }
        } else {
            viewModel.showMessage(context.getString(R.string.call_mic_needed))
        }
    }

    fun requestCallAction(action: PendingCallAction) {
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            if (action == PendingCallAction.START) viewModel.startVoiceCall() else viewModel.acceptVoiceCall()
        } else {
            pendingCallAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun copyInviteCode(code: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Fıstığım Davet Kodu", code))
        viewModel.showMessage(context.getString(R.string.room_code_copied))
    }

    // Custom tab state back handling: return to Watch home tab first
    BackHandler(enabled = selectedTab != MainTab.WATCH) {
        selectedTab = MainTab.WATCH
    }

    val myAvatar = AvatarChoice.fromKey(myMember?.avatarChoice)
    val partnerAvatar = AvatarChoice.fromKey(
        partnerMember?.avatarChoice ?: if (myAvatar == AvatarChoice.PARTNER_A) AvatarChoice.PARTNER_B.key else AvatarChoice.PARTNER_A.key,
    )
    val partnerName = partnerMember?.displayName?.ifBlank { stringResource(R.string.room_partner_default) }
        ?: stringResource(R.string.room_partner_default)
    val isCreator = room.creatorId == viewModel.currentUserId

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
                        // Top Brand & Partner Bar
                        FistigimTopBar(
                            room = room,
                            myAvatar = myAvatar,
                            partnerName = partnerName,
                            partnerConnected = partnerMember != null,
                            partnerOnline = partnerMember?.online == true,
                            onCopyCode = { copyInviteCode(room.inviteCode) },
                            onOpenSettings = { showSettings = true },
                        )

                        // Persistent active/incoming voice call banner (hidden on Watch & Chat3D unless incoming call is ringing)
                        val isIncomingRinging = callState?.callerId != viewModel.currentUserId && callState?.status == "ringing"
                        if ((selectedTab != MainTab.CHAT && selectedTab != MainTab.WATCH) || isIncomingRinging) {
                            ActiveCallBanner(
                                callState = callState,
                                currentUserId = viewModel.currentUserId,
                                partnerName = partnerName,
                                partnerAvatar = partnerAvatar,
                                audioState = audioState,
                                durationSeconds = callDuration,
                                onAccept = { requestCallAction(PendingCallAction.ACCEPT) },
                                onDeclineOrHangup = { viewModel.endVoiceCall() },
                                onToggleMute = { viewModel.toggleMute() },
                                onToggleSpeaker = { viewModel.toggleSpeaker() },
                            )
                        }

                        // Active tab content
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            when (selectedTab) {
                                MainTab.WATCH -> WatchScreen(
                                    currentUserId = viewModel.currentUserId,
                                    isCreator = isCreator,
                                    watchState = watchState,
                                    watchQueue = watchQueue,
                                    clockOffsetMs = clockOffsetMs,
                                    myMember = myMember,
                                    partnerMember = partnerMember,
                                    partnerTyping = partnerTyping,
                                    messages = messages,
                                    callState = callState,
                                    audioState = audioState,
                                    callDurationSeconds = callDuration,
                                    onSetVideo = { url, title -> viewModel.setVideo(url, title) },
                                    onAddToQueue = { url, title -> viewModel.addToQueue(url, title) },
                                    onPlayQueueItem = { viewModel.playQueueItem(it) },
                                    onRemoveQueueItem = { viewModel.removeQueueItem(it) },
                                    onPlayNextInQueue = { viewModel.playNextInQueue() },
                                    onReportProgress = { pos, dur -> viewModel.reportLocalWatchProgress(pos, dur) },
                                    onSyncPlayback = { playing, pos, buffering -> viewModel.syncPlayback(playing, pos, buffering) },
                                    onSetPlaybackRate = { viewModel.setPlaybackRate(it) },
                                    onSeekRelative = { viewModel.seekRelative(it) },
                                    onToggleHostLock = { viewModel.toggleHostOnlyControl() },
                                    onStartCountdown = { viewModel.startSyncCountdown() },
                                    onSendReaction = { viewModel.sendReaction(it) },
                                    onDraftChanged = { viewModel.onChatDraftChanged(it) },
                                    onSendMessage = { viewModel.sendChatMessage(it) },
                                    onDeleteMessage = { viewModel.deleteChatMessage(it) },
                                    onStartVoiceCall = { requestCallAction(PendingCallAction.START) },
                                    onAcceptVoiceCall = { requestCallAction(PendingCallAction.ACCEPT) },
                                    onEndVoiceCall = { viewModel.endVoiceCall() },
                                    onToggleMute = { viewModel.toggleMute() },
                                    onToggleSpeaker = { viewModel.toggleSpeaker() },
                                    onOpenFullChat = { selectedTab = MainTab.CHAT },
                                )

                                MainTab.CHAT -> Chat3DScreen(
                                    currentUserId = viewModel.currentUserId,
                                    myMember = myMember,
                                    partnerMember = partnerMember,
                                    messages = messages,
                                    callState = callState,
                                    audioState = audioState,
                                    callDurationSeconds = callDuration,
                                    onSendMessage = { viewModel.sendChatMessage(it) },
                                    onSendEmotionCard = { viewModel.sendEmotionCard(it) },
                                    onStartVoiceCall = { requestCallAction(PendingCallAction.START) },
                                    onAcceptVoiceCall = { requestCallAction(PendingCallAction.ACCEPT) },
                                    onEndVoiceCall = { viewModel.endVoiceCall() },
                                    onToggleMute = { viewModel.toggleMute() },
                                    onToggleSpeaker = { viewModel.toggleSpeaker() },
                                    partnerTyping = partnerTyping,
                                    onDraftChanged = { viewModel.onChatDraftChanged(it) },
                                    onDeleteMessage = { viewModel.deleteChatMessage(it) },
                                )

                                MainTab.MOOD -> MoodScreen(
                                    currentUserId = viewModel.currentUserId,
                                    myMember = myMember,
                                    partnerMember = partnerMember,
                                    moodHistory = moodHistory,
                                    onShareMood = { mood, intensity, note ->
                                        viewModel.shareMood(mood, intensity, note)
                                    },
                                    onSendReaction = { viewModel.sendReaction(it) },
                                )

                                MainTab.LOCATION -> LocationScreen(
                                    myMember = myMember,
                                    partnerMember = partnerMember,
                                    sharingLocally = sharingLocation,
                                    lastLocalFix = lastLocalFix,
                                    onStartSharing = { viewModel.startLocationSharing() },
                                    onStopSharing = { viewModel.stopLocationSharing() },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Global instant emotion reaction burst overlay across all tabs
        ReactionBurstOverlay(burst = activeBurst)
    }

    if (showSettings) {
        RoomSettingsSheet(
            room = room,
            myMember = myMember,
            partnerMember = partnerMember,
            darkTheme = darkTheme,
            onToggleTheme = onToggleTheme,
            onCopyCode = ::copyInviteCode,
            onSaveProfile = { name, avatar -> viewModel.updateProfile(name, avatar) },
            onLeaveRoom = { viewModel.leaveRoom() },
            onSignOut = onSignOut,
            onDismiss = { showSettings = false },
        )
    }
}

@Composable
private fun FistigimTopBar(
    room: CoupleRoom,
    myAvatar: AvatarChoice,
    partnerName: String,
    partnerConnected: Boolean,
    partnerOnline: Boolean,
    onCopyCode: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val ext = LocalFistigimColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = room.roomName.ifBlank { stringResource(R.string.app_name) },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (partnerConnected) {
                val statusLabel = if (partnerOnline) {
                    "$partnerName · ${stringResource(R.string.room_partner_connected)}"
                } else {
                    "$partnerName · ${stringResource(R.string.room_partner_offline)}"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (partnerOnline) ext.online else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        if (!partnerConnected) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("topbar_copy_invite_pill")
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onCopyCode),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = room.inviteCode,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.room_copy_code),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
        }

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
private fun FullscreenLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        SakuraTwilightBackdrop()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.loading_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FullscreenError(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        SakuraTwilightBackdrop()
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction, modifier = Modifier.height(48.dp)) {
                Text(actionLabel)
            }
            if (secondaryLabel != null && onSecondary != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onSecondary) {
                    Text(secondaryLabel)
                }
            }
        }
    }
}
