package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveBurstBanner
import com.example.data.AvatarChoice
import com.example.data.CallState
import com.example.data.ChatMessage
import com.example.data.CoupleRoom
import com.example.data.FistigimRepository
import com.example.data.IceCandidateModel
import com.example.data.MemberState
import com.example.data.MoodEntry
import com.example.data.MoodOption
import com.example.data.ReactionOption
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VideoPlatform
import com.example.data.VideoUrlParser
import com.example.data.WatchQueueItem
import com.example.data.WatchState
import com.example.data.unwrapFirestoreError
import com.example.media.LocalAudioState
import com.example.media.LocationFix
import com.example.media.LocationTracker
import com.example.media.VoiceCallManager
import com.example.media.WatchSyncEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "FistigimVM"
private const val OUTGOING_RING_TIMEOUT_MS = 45_000L
private const val TYPING_IDLE_CLEAR_MS = 3_000L
private const val TYPING_STALE_WINDOW_MS = 8_000L

@OptIn(ExperimentalCoroutinesApi::class)
class FistigimViewModel(
    private val repository: FistigimRepository,
    private val voiceCallManager: VoiceCallManager,
    private val locationTracker: LocationTracker,
    val currentUserId: String,
    val initialDisplayName: String,
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _pairingBusy = MutableStateFlow(false)
    val pairingBusy: StateFlow<Boolean> = _pairingBusy.asStateFlow()

    private val _pairingError = MutableStateFlow<String?>(null)
    val pairingError: StateFlow<String?> = _pairingError.asStateFlow()

    private val _activeBurst = MutableStateFlow<ActiveBurstBanner?>(null)
    val activeBurst: StateFlow<ActiveBurstBanner?> = _activeBurst.asStateFlow()

    private val _callDurationSeconds = MutableStateFlow(0L)
    val callDurationSeconds: StateFlow<Long> = _callDurationSeconds.asStateFlow()

    private val _clockOffsetMs = MutableStateFlow(0L)
    val clockOffsetMs: StateFlow<Long> = _clockOffsetMs.asStateFlow()

    private val _sharingLocationLocally = MutableStateFlow(false)
    val sharingLocationLocally: StateFlow<Boolean> = _sharingLocationLocally.asStateFlow()

    private val _lastLocalFix = MutableStateFlow<LocationFix?>(null)
    val lastLocalFix: StateFlow<LocationFix?> = _lastLocalFix.asStateFlow()

    val audioState: StateFlow<LocalAudioState> = voiceCallManager.audioState

    private val seenReactionIds = mutableSetOf<String>()
    private var initialReactionsLoaded = false
    private var burstDismissJob: Job? = null
    private var callTimerJob: Job? = null
    private var outgoingRingTimeoutJob: Job? = null
    private var typingIdleJob: Job? = null
    private var countdownLaunchJob: Job? = null
    private var lastSyncedCallSessionId: String? = null
    private var lastKnownWatchPosMs: Long = 0L
    private var lastKnownWatchDurationMs: Long = 0L
    private var persistedDurationForUrl: String = ""
    private var lastSentTyping: Boolean = false
    private var lastTypingWriteMs: Long = 0L

    private fun <T> Flow<T>.toSafeUiState(initial: UiState<T> = UiState.Loading, label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing $label", root)
                emit(UiState.Error(root.localizedMessage ?: "Veri yüklenemedi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = initial,
            )

    private fun <T> Flow<T>.toSafeState(initial: T, label: String): StateFlow<T> =
        catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Stream error ($label)", firestoreError ?: error)
            emit(initial)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = initial,
        )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toSafeUiState(label = "profile")

    private val coupleIdFlow: Flow<String> = profileState
        .map { (it as? UiState.Success)?.data?.coupleId.orEmpty() }
        .distinctUntilChanged()

    val coupleRoomState: StateFlow<UiState<CoupleRoom?>> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(null)
            else repository.observeCoupleRoom(coupleId)
        }
        .toSafeUiState(label = "coupleRoom")

    val coupleRoom: StateFlow<CoupleRoom?> = coupleRoomState
        .map { (it as? UiState.Success)?.data }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val myMember: StateFlow<MemberState?> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(null)
            else repository.observeMemberState(coupleId, currentUserId)
        }
        .toSafeState(null, "myMember")

    val partnerMember: StateFlow<MemberState?> = coupleRoom
        .map { room ->
            val partnerUid = room?.partnerUidFor(currentUserId)
            if (room != null && !partnerUid.isNullOrBlank()) room.id to partnerUid else null
        }
        .distinctUntilChanged()
        .flatMapLatest { pair ->
            if (pair == null) flowOf(null)
            else repository.observeMemberState(pair.first, pair.second)
        }
        .toSafeState(null, "partnerMember")

    val partnerTyping: StateFlow<Boolean> = partnerMember
        .map { member ->
            if (member == null || !member.online || !member.typing) null
            else (member.typingUpdatedAt?.toDate()?.time ?: System.currentTimeMillis())
        }
        .distinctUntilChanged()
        .flatMapLatest { updatedMs ->
            if (updatedMs == null) {
                flowOf(false)
            } else {
                flow {
                    val remaining = (TYPING_STALE_WINDOW_MS - (System.currentTimeMillis() - updatedMs))
                        .coerceIn(0L, TYPING_STALE_WINDOW_MS)
                    if (remaining > 0L) {
                        emit(true)
                        delay(remaining)
                    }
                    emit(false)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val watchState: StateFlow<WatchState?> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(null)
            else repository.observeWatchState(coupleId)
        }
        .toSafeState(null, "watchState")

    val watchQueue: StateFlow<List<WatchQueueItem>> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeWatchQueue(coupleId, currentUserId)
        }
        .toSafeState(emptyList(), "watchQueue")

    val callState: StateFlow<CallState?> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(null)
            else repository.observeCallState(coupleId)
        }
        .toSafeState(null, "callState")

    val messages: StateFlow<List<ChatMessage>> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeMessages(coupleId, currentUserId)
        }
        .toSafeState(emptyList(), "messages")

    val moodHistory: StateFlow<List<MoodEntry>> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeMoodHistory(coupleId, currentUserId)
        }
        .toSafeState(emptyList(), "moodHistory")

    private val iceCandidates: StateFlow<List<IceCandidateModel>> = coupleIdFlow
        .flatMapLatest { coupleId ->
            if (coupleId.isBlank()) flowOf(emptyList())
            else repository.observeIceCandidates(coupleId, currentUserId)
        }
        .toSafeState(emptyList(), "iceCandidates")

    init {
        observeIncomingReactions()
        observeCallSignaling()
        observePartnerJoinBackfill()
        observePresenceSync()
        observeWatchClockOffset()
    }

    private fun observePresenceSync() {
        viewModelScope.launch {
            coupleIdFlow.collect { coupleId ->
                lastSentTyping = false
                typingIdleJob?.cancel()
                if (coupleId.isNotBlank()) {
                    repository.updatePresence(coupleId, online = true)
                }
            }
        }
    }

    private fun observeWatchClockOffset() {
        viewModelScope.launch {
            watchState.collect { state ->
                val updatedAtMs = state?.updatedAt?.toDate()?.time ?: return@collect
                val fromLocal = state.updatedBy.isBlank() || state.updatedBy == currentUserId
                _clockOffsetMs.value = WatchSyncEngine.updateClockOffset(
                    previousOffsetMs = _clockOffsetMs.value,
                    remoteUpdatedAtMs = updatedAtMs,
                    localReceiveMs = System.currentTimeMillis(),
                    fromLocalWrite = fromLocal,
                )
            }
        }
    }

    private fun observePartnerJoinBackfill() {
        viewModelScope.launch {
            combine(
                coupleRoom,
                messages.map { list ->
                    list.filter { it.senderId == currentUserId && it.memberUids.size < 2 && it.id.isNotBlank() }
                        .map { it.id }
                }.distinctUntilChanged(),
                moodHistory.map { list ->
                    list.filter { it.senderId == currentUserId && it.memberUids.size < 2 && it.id.isNotBlank() }
                        .map { it.id }
                }.distinctUntilChanged(),
                watchQueue.map { list ->
                    list.filter { it.addedBy == currentUserId && it.memberUids.size < 2 && it.id.isNotBlank() }
                        .map { it.id }
                }.distinctUntilChanged(),
            ) { room, staleMessages, staleMoods, staleQueue ->
                BackfillSnapshot(room, staleMessages, staleMoods, staleQueue)
            }.collect { snap ->
                val room = snap.room ?: return@collect
                if (room.memberUids.size != 2) return@collect
                if (snap.staleMessages.isNotEmpty()) {
                    repository.backfillMemberUidsForCollection(room.id, "messages", snap.staleMessages, room.memberUids)
                }
                if (snap.staleMoods.isNotEmpty()) {
                    repository.backfillMemberUidsForCollection(room.id, "mood_history", snap.staleMoods, room.memberUids)
                }
                if (snap.staleQueue.isNotEmpty()) {
                    repository.backfillMemberUidsForCollection(room.id, "watch_queue", snap.staleQueue, room.memberUids)
                }
            }
        }
    }

    private data class BackfillSnapshot(
        val room: CoupleRoom?,
        val staleMessages: List<String>,
        val staleMoods: List<String>,
        val staleQueue: List<String>,
    )

    private fun observeIncomingReactions() {
        viewModelScope.launch {
            coupleIdFlow.flatMapLatest { coupleId ->
                seenReactionIds.clear()
                initialReactionsLoaded = false
                if (coupleId.isBlank()) flowOf(emptyList())
                else repository.observeReactions(coupleId, currentUserId)
                    .catch { error ->
                        if (unwrapFirestoreError(error) == null && error is CancellationException) throw error
                        emit(emptyList())
                    }
            }.collect { list ->
                if (!initialReactionsLoaded) {
                    list.forEach { seenReactionIds.add(it.id) }
                    initialReactionsLoaded = true
                    return@collect
                }
                val newest = list.lastOrNull { it.id.isNotBlank() && seenReactionIds.add(it.id) }
                if (newest != null) {
                    val fromMe = newest.senderId == currentUserId
                    val senderName = if (fromMe) myDisplayName() else partnerDisplayName()
                    triggerLocalBurst(
                        ActiveBurstBanner(
                            id = newest.id,
                            reaction = ReactionOption.fromKey(newest.reactionKey),
                            senderName = senderName,
                            fromMe = fromMe,
                        ),
                    )
                }
            }
        }
    }

    private fun observeCallSignaling() {
        viewModelScope.launch {
            callState.collect { state ->
                if (state == null) return@collect
                when (state.status) {
                    "connected" -> {
                        outgoingRingTimeoutJob?.cancel()
                        outgoingRingTimeoutJob = null
                        if (state.callerId == currentUserId && state.answerSdp.isNotBlank()) {
                            voiceCallManager.applyRemoteAnswer(state.callSessionId, state.answerSdp)
                        }
                        if (lastSyncedCallSessionId != state.callSessionId) {
                            lastSyncedCallSessionId = state.callSessionId
                            startCallTimer()
                        }
                    }
                    "idle", "ended" -> {
                        outgoingRingTimeoutJob?.cancel()
                        outgoingRingTimeoutJob = null
                        if (lastSyncedCallSessionId != null || callTimerJob != null) {
                            stopCallTimer()
                            lastSyncedCallSessionId = null
                        }
                        voiceCallManager.closeSession()
                    }
                }
            }
        }
        viewModelScope.launch {
            iceCandidates.collect { list ->
                val activeCall = callState.value ?: return@collect
                if (activeCall.status != "ringing" && activeCall.status != "connected") return@collect
                replayRemoteIceCandidates(activeCall.callSessionId, list)
            }
        }
    }

    private fun replayRemoteIceCandidates(sessionId: String, list: List<IceCandidateModel>) {
        list.filter {
            it.callSessionId == sessionId &&
                it.senderId != currentUserId &&
                it.id.isNotBlank()
        }.forEach { item ->
            voiceCallManager.addRemoteIceCandidate(
                sessionId = item.callSessionId,
                candidateId = item.id,
                sdpMid = item.sdpMid,
                sdpMLineIndex = item.sdpMLineIndex.toInt(),
                candidate = item.candidate,
            )
        }
    }

    private fun triggerLocalBurst(banner: ActiveBurstBanner) {
        burstDismissJob?.cancel()
        _activeBurst.value = banner
        burstDismissJob = viewModelScope.launch {
            delay(2_900L)
            if (_activeBurst.value?.id == banner.id) {
                _activeBurst.value = null
            }
        }
    }

    private fun startCallTimer() {
        callTimerJob?.cancel()
        _callDurationSeconds.value = 0L
        callTimerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                _callDurationSeconds.value += 1L
            }
        }
    }

    private fun stopCallTimer() {
        callTimerJob?.cancel()
        callTimerJob = null
        _callDurationSeconds.value = 0L
    }

    private fun myDisplayName(): String =
        myMember.value?.displayName?.ifBlank { "Sen" } ?: "Sen"

    private fun partnerDisplayName(): String =
        partnerMember.value?.displayName?.ifBlank { "Fıstığım" } ?: "Fıstığım"

    private fun canControlWatch(): Boolean {
        val room = coupleRoom.value ?: return false
        val current = watchState.value ?: return true
        return !current.hostOnlyControl || room.creatorId == currentUserId
    }

    private fun postSystemEvent(room: CoupleRoom, text: String) {
        viewModelScope.launch {
            repository.sendMessage(
                coupleId = room.id,
                memberUids = room.memberUids,
                text = text.take(1000),
                kind = "system",
            )
        }
    }

    // --- User Actions ---

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun createRoom(displayName: String, avatarChoice: AvatarChoice) {
        viewModelScope.launch {
            _pairingBusy.value = true
            _pairingError.value = null
            repository.createCoupleRoom(displayName, avatarChoice)
                .onFailure { _pairingError.value = it.localizedMessage ?: "Oda oluşturulamadı." }
            _pairingBusy.value = false
        }
    }

    fun joinRoom(code: String, displayName: String, avatarChoice: AvatarChoice) {
        viewModelScope.launch {
            _pairingBusy.value = true
            _pairingError.value = null
            repository.joinCoupleByCode(code, displayName, avatarChoice)
                .onFailure { _pairingError.value = it.localizedMessage ?: "Odaya katılınamadı." }
            _pairingBusy.value = false
        }
    }

    fun resetBrokenCouplePointer() {
        viewModelScope.launch {
            stopLocationSharing()
            voiceCallManager.closeSession()
            repository.clearBrokenCouplePointer()
        }
    }

    fun updateProfile(displayName: String, avatarChoice: AvatarChoice) {
        val room = coupleRoom.value ?: return
        viewModelScope.launch {
            repository.updateProfile(room.id, displayName, avatarChoice)
                .onSuccess { showMessage("Profilin güncellendi") }
                .onFailure { showMessage(it.localizedMessage ?: "Profil güncellenemedi.") }
        }
    }

    fun leaveRoom() {
        val room = coupleRoom.value ?: return
        viewModelScope.launch {
            clearTypingState(room.id)
            stopLocationSharing()
            endVoiceCallSuspend(logSummary = false)
            repository.leaveCoupleRoom(room)
                .onFailure { showMessage(it.localizedMessage ?: "Odadan ayrılınamadı.") }
        }
    }

    suspend fun cleanupBeforeSignOut() {
        typingIdleJob?.cancel()
        countdownLaunchJob?.cancel()
        lastSentTyping = false
        locationTracker.stop()
        _sharingLocationLocally.value = false
        endVoiceCallSuspend(logSummary = false)
        val roomId = coupleRoom.value?.id
        if (!roomId.isNullOrBlank()) {
            repository.updatePresence(roomId, online = false, stopLocation = true)
        }
        voiceCallManager.closeSession()
    }

    fun setAppForeground(inForeground: Boolean) {
        val roomId = coupleRoom.value?.id ?: return
        viewModelScope.launch {
            if (!inForeground) {
                typingIdleJob?.cancel()
                lastSentTyping = false
            }
            if (!inForeground && _sharingLocationLocally.value) {
                locationTracker.stop()
                _sharingLocationLocally.value = false
                repository.updatePresence(roomId, online = false, stopLocation = true)
            } else {
                repository.updatePresence(roomId, online = inForeground, stopLocation = false)
            }
        }
    }

    // --- Watch Together & Queue ---

    fun setVideo(rawUrl: String, customTitle: String): Boolean {
        val room = coupleRoom.value ?: return false
        val parsed = VideoUrlParser.parseAndValidate(rawUrl) ?: return false
        if (!canControlWatch()) {
            showMessage("Kontroller şu an oda sahibi tarafından kilitli.")
            return true
        }
        val title = customTitle.trim().ifBlank { parsed.defaultTitle }.take(160)
        countdownLaunchJob?.cancel()
        lastKnownWatchPosMs = 0L
        lastKnownWatchDurationMs = 0L
        persistedDurationForUrl = ""
        viewModelScope.launch {
            repository.updateWatchState(
                coupleId = room.id,
                videoUrl = parsed.canonicalUrl,
                videoTitle = title,
                platform = parsed.platform,
                playing = true,
                positionMs = 0L,
                durationMs = 0L,
                playbackRate = 1.0,
                buffering = false,
                clearCountdown = true,
            ).onSuccess {
                postSystemEvent(room, "${myDisplayName()} yeni video açtı: $title")
            }.onFailure {
                showMessage("Video paylaşılamadı.")
            }
        }
        return true
    }

    fun addToQueue(rawUrl: String, customTitle: String): Boolean {
        val room = coupleRoom.value ?: return false
        val parsed = VideoUrlParser.parseAndValidate(rawUrl) ?: return false
        val title = customTitle.trim().ifBlank { parsed.defaultTitle }.take(160)
        viewModelScope.launch {
            repository.addToWatchQueue(
                coupleId = room.id,
                memberUids = room.memberUids,
                videoUrl = parsed.canonicalUrl,
                videoTitle = title,
                platform = parsed.platform,
            ).onSuccess {
                showMessage("Video izleme sırasına eklendi")
            }.onFailure {
                showMessage("Video sıraya eklenemedi.")
            }
        }
        return true
    }

    fun playQueueItem(item: WatchQueueItem) {
        val room = coupleRoom.value ?: return
        if (!canControlWatch()) {
            showMessage("Kontroller şu an oda sahibi tarafından kilitli.")
            return
        }
        val ok = setVideo(item.videoUrl, item.videoTitle)
        if (ok && item.id.isNotBlank()) {
            viewModelScope.launch {
                repository.removeFromWatchQueue(room.id, item.id)
            }
        }
    }

    fun removeQueueItem(itemId: String) {
        val room = coupleRoom.value ?: return
        if (itemId.isBlank()) return
        viewModelScope.launch {
            repository.removeFromWatchQueue(room.id, itemId)
                .onFailure { showMessage("Video sıradan kaldırılamadı.") }
        }
    }

    fun playNextInQueue() {
        val next = watchQueue.value.firstOrNull() ?: return
        playQueueItem(next)
    }

    fun reportLocalWatchProgress(positionMs: Long, durationMs: Long = 0L) {
        if (positionMs >= 0L) lastKnownWatchPosMs = positionMs
        if (durationMs > 0L) {
            lastKnownWatchDurationMs = durationMs
            val room = coupleRoom.value
            val current = watchState.value
            if (room != null && current != null && current.videoUrl.isNotBlank() &&
                current.durationMs == 0L && persistedDurationForUrl != current.videoUrl &&
                canControlWatch()
            ) {
                persistedDurationForUrl = current.videoUrl
                viewModelScope.launch {
                    repository.updateWatchState(
                        coupleId = room.id,
                        videoUrl = current.videoUrl,
                        videoTitle = current.videoTitle,
                        platform = VideoPlatform.fromKey(current.platform),
                        playing = current.playing,
                        positionMs = lastKnownWatchPosMs,
                        durationMs = durationMs,
                        playbackRate = current.playbackRate,
                    )
                }
            }
        }
    }

    fun syncPlayback(
        playing: Boolean,
        positionMs: Long = lastKnownWatchPosMs,
        buffering: Boolean = false,
    ) {
        val room = coupleRoom.value ?: return
        val current = watchState.value ?: return
        if (current.videoUrl.isBlank()) return
        if (!canControlWatch()) {
            showMessage("Kontroller şu an oda sahibi tarafından kilitli.")
            return
        }
        val safePos = positionMs.coerceIn(0L, WatchSyncEngine.MAX_POSITION_MS)
        lastKnownWatchPosMs = safePos
        val knownDur = if (lastKnownWatchDurationMs > 0L) lastKnownWatchDurationMs else current.durationMs
        viewModelScope.launch {
            repository.updateWatchState(
                coupleId = room.id,
                videoUrl = current.videoUrl,
                videoTitle = current.videoTitle,
                platform = VideoPlatform.fromKey(current.platform),
                playing = playing,
                positionMs = safePos,
                durationMs = knownDur.takeIf { it > 0L },
                playbackRate = current.playbackRate,
                buffering = buffering,
                clearCountdown = !playing,
            )
        }
    }

    fun setPlaybackRate(rate: Double) {
        val room = coupleRoom.value ?: return
        val current = watchState.value ?: return
        if (current.videoUrl.isBlank()) return
        if (!canControlWatch()) {
            showMessage("Kontroller şu an oda sahibi tarafından kilitli.")
            return
        }
        val safeRate = WatchSyncEngine.clampRate(rate)
        val knownDur = if (lastKnownWatchDurationMs > 0L) lastKnownWatchDurationMs else current.durationMs
        viewModelScope.launch {
            repository.updateWatchState(
                coupleId = room.id,
                videoUrl = current.videoUrl,
                videoTitle = current.videoTitle,
                platform = VideoPlatform.fromKey(current.platform),
                playing = current.playing,
                positionMs = lastKnownWatchPosMs.coerceAtLeast(0L),
                durationMs = knownDur.takeIf { it > 0L },
                playbackRate = safeRate,
            )
        }
    }

    fun seekRelative(deltaMs: Long) {
        val current = watchState.value ?: return
        val base = if (lastKnownWatchPosMs > 0L) lastKnownWatchPosMs else current.positionMs
        val maxPos = lastKnownWatchDurationMs.takeIf { it > 0L }
            ?: current.durationMs.takeIf { it > 0L }
            ?: WatchSyncEngine.MAX_POSITION_MS
        syncPlayback(current.playing, (base + deltaMs).coerceIn(0L, maxPos))
    }

    fun toggleHostOnlyControl() {
        val room = coupleRoom.value ?: return
        if (room.creatorId != currentUserId) {
            showMessage("Bu ayarı yalnızca oda sahibi değiştirebilir.")
            return
        }
        val current = watchState.value ?: return
        val nextLocked = !current.hostOnlyControl
        viewModelScope.launch {
            repository.updateWatchState(
                coupleId = room.id,
                videoUrl = current.videoUrl,
                videoTitle = current.videoTitle,
                platform = VideoPlatform.fromKey(current.platform),
                playing = current.playing,
                positionMs = lastKnownWatchPosMs.coerceAtLeast(current.positionMs),
                hostOnlyControl = nextLocked,
            ).onSuccess {
                val note = if (nextLocked) {
                    "Oda sahibi oynatma kontrollerini kilitledi."
                } else {
                    "Oynatma kontrolleri her iki kişiye açıldı."
                }
                showMessage(note)
                postSystemEvent(room, note)
            }
        }
    }

    fun startSyncCountdown() {
        val room = coupleRoom.value ?: return
        val current = watchState.value ?: return
        if (current.videoUrl.isBlank()) return
        if (!canControlWatch()) {
            showMessage("Kontroller şu an oda sahibi tarafından kilitli.")
            return
        }
        val platform = VideoPlatform.fromKey(current.platform)
        val anchorPos = lastKnownWatchPosMs.coerceAtLeast(0L)
        countdownLaunchJob?.cancel()
        viewModelScope.launch {
            repository.updateWatchState(
                coupleId = room.id,
                videoUrl = current.videoUrl,
                videoTitle = current.videoTitle,
                platform = platform,
                playing = if (platform.supportsPlaybackSync) false else current.playing,
                positionMs = anchorPos,
                startCountdown = true,
            )
            if (platform.supportsPlaybackSync) {
                countdownLaunchJob = viewModelScope.launch {
                    delay(3_000L)
                    val latest = watchState.value ?: return@launch
                    if (latest.videoUrl == current.videoUrl && canControlWatch()) {
                        repository.updateWatchState(
                            coupleId = room.id,
                            videoUrl = latest.videoUrl,
                            videoTitle = latest.videoTitle,
                            platform = platform,
                            playing = true,
                            positionMs = anchorPos,
                            clearCountdown = true,
                        )
                    }
                }
            }
        }
    }

    // --- 3D Chat, Typing & Reactions ---

    fun onChatDraftChanged(hasText: Boolean) {
        val roomId = coupleRoom.value?.id ?: return
        if (!hasText) {
            typingIdleJob?.cancel()
            if (lastSentTyping) {
                lastSentTyping = false
                viewModelScope.launch { repository.updateTyping(roomId, false) }
            }
            return
        }
        val now = System.currentTimeMillis()
        if (!lastSentTyping || now - lastTypingWriteMs > 4_000L) {
            lastSentTyping = true
            lastTypingWriteMs = now
            viewModelScope.launch { repository.updateTyping(roomId, true) }
        }
        typingIdleJob?.cancel()
        typingIdleJob = viewModelScope.launch {
            delay(TYPING_IDLE_CLEAR_MS)
            if (lastSentTyping) {
                lastSentTyping = false
                repository.updateTyping(roomId, false)
            }
        }
    }

    private suspend fun clearTypingState(roomId: String) {
        typingIdleJob?.cancel()
        if (lastSentTyping) {
            lastSentTyping = false
            repository.updateTyping(roomId, false)
        }
    }

    fun sendChatMessage(text: String) {
        val room = coupleRoom.value ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        typingIdleJob?.cancel()
        val wasTyping = lastSentTyping
        lastSentTyping = false
        viewModelScope.launch {
            if (wasTyping) repository.updateTyping(room.id, false)
            repository.sendMessage(room.id, room.memberUids, trimmed, kind = "text")
                .onFailure { showMessage(it.localizedMessage ?: "Mesaj gönderilemedi.") }
        }
    }

    fun deleteChatMessage(messageId: String) {
        val room = coupleRoom.value ?: return
        if (messageId.isBlank()) return
        viewModelScope.launch {
            repository.deleteMessage(room.id, messageId)
                .onFailure { showMessage("Mesaj silinemedi.") }
        }
    }

    fun sendEmotionCard(mood: MoodOption) {
        val room = coupleRoom.value ?: return
        viewModelScope.launch {
            repository.sendMessage(
                coupleId = room.id,
                memberUids = room.memberUids,
                text = "${mood.label} — ${mood.shortHint}",
                kind = "emotion",
                moodKey = mood.key,
            ).onFailure { showMessage("Duygu kartı gönderilemedi.") }
        }
    }

    fun sendReaction(reaction: ReactionOption) {
        val room = coupleRoom.value ?: return
        viewModelScope.launch {
            repository.sendReaction(room.id, room.memberUids, reaction)
                .onFailure { showMessage("Tepki gönderilemedi.") }
        }
    }

    // --- Mood Panel ---

    fun shareMood(mood: MoodOption, intensity: Int, note: String) {
        val room = coupleRoom.value ?: return
        viewModelScope.launch {
            repository.updateMood(room.id, room.memberUids, mood, intensity, note)
                .onSuccess { showMessage("Duygun sevgiline iletildi") }
                .onFailure { showMessage(it.localizedMessage ?: "Duygu paylaşılamadı.") }
        }
    }

    // --- Voice Call (WebRTC + Firestore signaling) ---

    fun startVoiceCall() {
        val room = coupleRoom.value ?: return
        if (room.memberUids.size < 2) {
            showMessage("Sesli arama için önce partnerinin odaya katılması gerekiyor.")
            return
        }
        val current = callState.value
        if (current != null && (current.status == "ringing" || current.status == "connected")) {
            return
        }
        val sessionId = repository.newCallSessionId()
        viewModelScope.launch {
            repository.clearIceCandidates(room.id, currentUserId, excludeSessionId = sessionId)
        }
        voiceCallManager.startOutgoingCall(
            sessionId = sessionId,
            onIceCandidate = { sdpMid, index, candidate ->
                viewModelScope.launch {
                    repository.addIceCandidate(room.id, room.memberUids, sessionId, sdpMid, index, candidate)
                }
            },
            onOfferCreated = { offerSdp ->
                viewModelScope.launch {
                    repository.updateCallState(
                        coupleId = room.id,
                        callSessionId = sessionId,
                        callerId = currentUserId,
                        status = "ringing",
                        offerSdp = offerSdp,
                        answerSdp = "",
                    ).onSuccess {
                        outgoingRingTimeoutJob?.cancel()
                        outgoingRingTimeoutJob = viewModelScope.launch {
                            delay(OUTGOING_RING_TIMEOUT_MS)
                            val latest = callState.value
                            if (latest?.callSessionId == sessionId && latest.status == "ringing") {
                                showMessage("Partnerin şu an yanıt veremedi.")
                                endVoiceCallSuspend(logSummary = false)
                            }
                        }
                    }.onFailure {
                        voiceCallManager.closeSession()
                        showMessage("Arama başlatılamadı.")
                    }
                }
            },
            onError = { err -> showMessage(err) },
            onConnectionFailed = {
                showMessage("Ses bağlantısı ağ nedeniyle kesildi. Lütfen tekrar dene.")
            },
        )
    }

    fun acceptVoiceCall() {
        val room = coupleRoom.value ?: return
        val incoming = callState.value ?: return
        if (incoming.status != "ringing" || incoming.offerSdp.isBlank()) return
        val sessionId = incoming.callSessionId
        outgoingRingTimeoutJob?.cancel()
        voiceCallManager.answerIncomingCall(
            sessionId = sessionId,
            offerSdp = incoming.offerSdp,
            onIceCandidate = { sdpMid, index, candidate ->
                viewModelScope.launch {
                    repository.addIceCandidate(room.id, room.memberUids, sessionId, sdpMid, index, candidate)
                }
            },
            onAnswerCreated = { answerSdp ->
                viewModelScope.launch {
                    repository.updateCallState(
                        coupleId = room.id,
                        callSessionId = sessionId,
                        callerId = incoming.callerId,
                        status = "connected",
                        offerSdp = incoming.offerSdp,
                        answerSdp = answerSdp,
                    ).onFailure {
                        voiceCallManager.closeSession()
                        showMessage("Arama yanıtlanamadı.")
                    }
                }
            },
            onError = { err -> showMessage(err) },
            onConnectionFailed = {
                showMessage("Ses bağlantısı ağ nedeniyle kesildi. Lütfen tekrar dene.")
            },
        )
        // Replay any ICE candidates that arrived before the callee tapped Accept
        replayRemoteIceCandidates(sessionId, iceCandidates.value)
    }

    fun endVoiceCall() {
        viewModelScope.launch {
            endVoiceCallSuspend(logSummary = true)
        }
    }

    private suspend fun endVoiceCallSuspend(logSummary: Boolean) {
        val room = coupleRoom.value
        val active = callState.value
        val elapsedSec = _callDurationSeconds.value
        val wasConnected = active?.status == "connected" && elapsedSec >= 2L
        outgoingRingTimeoutJob?.cancel()
        outgoingRingTimeoutJob = null
        stopCallTimer()
        lastSyncedCallSessionId = null
        voiceCallManager.closeSession()
        if (room != null && active != null && (active.status == "ringing" || active.status == "connected")) {
            repository.updateCallState(
                coupleId = room.id,
                callSessionId = active.callSessionId,
                callerId = active.callerId,
                status = "ended",
                offerSdp = "",
                answerSdp = "",
            )
            if (active.callSessionId.isNotBlank()) {
                repository.clearIceCandidates(room.id, currentUserId, sessionId = active.callSessionId)
            }
            if (logSummary && wasConnected) {
                val formatted = WatchSyncEngine.formatTimestamp(elapsedSec * 1_000L)
                repository.sendMessage(
                    coupleId = room.id,
                    memberUids = room.memberUids,
                    text = "Sesli görüşme sona erdi · $formatted",
                    kind = "system",
                )
            }
        }
    }

    fun toggleMute() = voiceCallManager.toggleMute()

    fun toggleSpeaker() = voiceCallManager.toggleSpeaker()

    // --- Live Location (Foreground Opt-In) ---

    fun startLocationSharing() {
        val room = coupleRoom.value ?: return
        _sharingLocationLocally.value = true
        locationTracker.start(
            onFix = { fix ->
                _lastLocalFix.value = fix
                viewModelScope.launch {
                    repository.updateLocation(
                        coupleId = room.id,
                        sharing = true,
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        accuracyMeters = fix.accuracyMeters,
                    )
                }
            },
            onError = { err ->
                _sharingLocationLocally.value = false
                showMessage(err)
            },
        )
    }

    fun stopLocationSharing() {
        locationTracker.stop()
        _sharingLocationLocally.value = false
        val room = coupleRoom.value ?: return
        val last = _lastLocalFix.value
        viewModelScope.launch {
            repository.updateLocation(
                coupleId = room.id,
                sharing = false,
                latitude = last?.latitude ?: myMember.value?.latitude ?: 0.0,
                longitude = last?.longitude ?: myMember.value?.longitude ?: 0.0,
                accuracyMeters = last?.accuracyMeters ?: 0.0,
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        typingIdleJob?.cancel()
        outgoingRingTimeoutJob?.cancel()
        countdownLaunchJob?.cancel()
        locationTracker.stop()
        voiceCallManager.release()
    }
}
