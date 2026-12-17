package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsReport
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

private const val TAG = "VoiceCallManager"

enum class VoiceConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    FAILED,
}

data class LocalAudioState(
    val muted: Boolean = false,
    val speakerOn: Boolean = true,
    val peerConnected: Boolean = false,
    val connectionState: VoiceConnectionState = VoiceConnectionState.IDLE,
    val localAudioLevel: Float = 0f,
    val remoteAudioLevel: Float = 0f,
    val headsetConnected: Boolean = false,
    val usingBluetooth: Boolean = false,
) {
    val localSpeaking: Boolean get() = !muted && localAudioLevel > 0.04f
    val remoteSpeaking: Boolean get() = peerConnected && remoteAudioLevel > 0.04f
}

/**
 * Manages audio-only WebRTC peer connections with Firestore-backed SDP/ICE signaling.
 * Features session-ID guards against stale callbacks, transient ducking audio focus so
 * embedded video keeps playing while talking, Bluetooth/wired headset routing, and
 * periodic RTCStatsReport polling for real speaking-level feedback.
 */
class VoiceCallManager(private val appContext: Context) {

    private var factoryInitialized = false
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null

    private var onLocalIceCandidate: ((sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit)? = null
    private var onConnectionFailedCallback: (() -> Unit)? = null
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false
    private var remoteAnswerApplied = false
    private var failureReportedForSession = false
    private val addedCandidateKeys = mutableSetOf<String>()

    @Volatile
    private var activeSessionId: String? = null

    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { /* keep voice session steady */ }

    private var statsExecutor: ScheduledExecutorService? = null
    private var statsTask: ScheduledFuture<*>? = null

    private val _audioState = MutableStateFlow(LocalAudioState())
    val audioState: StateFlow<LocalAudioState> = _audioState.asStateFlow()

    @Synchronized
    private fun ensureFactory(): PeerConnectionFactory {
        peerConnectionFactory?.let { return it }
        if (!factoryInitialized) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions(),
            )
            factoryInitialized = true
        }
        val adm = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        audioDeviceModule = adm
        val factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .createPeerConnectionFactory()
        peerConnectionFactory = factory
        return factory
    }

    fun startOutgoingCall(
        sessionId: String,
        onIceCandidate: (sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit,
        onOfferCreated: (String) -> Unit,
        onError: (String) -> Unit,
        onConnectionFailed: () -> Unit = {},
    ) {
        var pc: PeerConnection? = null
        var initError: String? = null
        synchronized(this) {
            if (activeSessionId == sessionId && peerConnection != null) return
            closeSessionLocked()
            activeSessionId = sessionId
            onLocalIceCandidate = onIceCandidate
            onConnectionFailedCallback = onConnectionFailed
            remoteDescriptionSet = false
            remoteAnswerApplied = false
            failureReportedForSession = false
            addedCandidateKeys.clear()
            pendingRemoteCandidates.clear()

            try {
                requestVoiceAudioFocus()
                val routing = configureAudioRouting(preferSpeaker = !hasHeadsetAvailable())
                pc = createPeerConnectionLocked(sessionId, routing)
                if (pc == null) {
                    closeSessionLocked()
                    initError = "Ses bağlantısı oluşturulamadı."
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize outgoing call", e)
                closeSessionLocked()
                initError = e.localizedMessage ?: "Sesli arama başlatılamadı."
            }
        }

        val createdPc = pc
        if (createdPc == null) {
            onError(initError ?: "Ses bağlantısı oluşturulamadı.")
            return
        }

        try {
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
            }
            createdPc.createOffer(
                simpleSdpObserver(
                    onCreateSuccess = { sdp ->
                        if (!isCurrentSession(sessionId)) return@simpleSdpObserver
                        createdPc.setLocalDescription(
                            simpleSdpObserver(
                                onSetSuccess = {
                                    if (isCurrentSession(sessionId)) onOfferCreated(sdp.description)
                                },
                                onFailure = { err ->
                                    if (isCurrentSession(sessionId)) onError(err)
                                },
                            ),
                            sdp,
                        )
                    },
                    onFailure = { err ->
                        if (isCurrentSession(sessionId)) onError(err)
                    },
                ),
                constraints,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start outgoing call", e)
            closeSession()
            onError(e.localizedMessage ?: "Sesli arama başlatılamadı.")
        }
    }

    fun answerIncomingCall(
        sessionId: String,
        offerSdp: String,
        onIceCandidate: (sdpMid: String, sdpMLineIndex: Int, candidate: String) -> Unit,
        onAnswerCreated: (String) -> Unit,
        onError: (String) -> Unit,
        onConnectionFailed: () -> Unit = {},
    ) {
        var pc: PeerConnection? = null
        var initError: String? = null
        synchronized(this) {
            if (activeSessionId == sessionId && peerConnection != null) return
            closeSessionLocked()
            activeSessionId = sessionId
            onLocalIceCandidate = onIceCandidate
            onConnectionFailedCallback = onConnectionFailed
            remoteDescriptionSet = false
            remoteAnswerApplied = false
            failureReportedForSession = false
            addedCandidateKeys.clear()
            pendingRemoteCandidates.clear()

            try {
                requestVoiceAudioFocus()
                val routing = configureAudioRouting(preferSpeaker = !hasHeadsetAvailable())
                pc = createPeerConnectionLocked(sessionId, routing)
                if (pc == null) {
                    closeSessionLocked()
                    initError = "Ses bağlantısı oluşturulamadı."
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize incoming call", e)
                closeSessionLocked()
                initError = e.localizedMessage ?: "Arama yanıtlanamadı."
            }
        }

        val createdPc = pc
        if (createdPc == null) {
            onError(initError ?: "Ses bağlantısı oluşturulamadı.")
            return
        }

        try {
            val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
            createdPc.setRemoteDescription(
                simpleSdpObserver(
                    onSetSuccess = {
                        synchronized(this@VoiceCallManager) {
                            if (activeSessionId != sessionId) return@simpleSdpObserver
                            remoteDescriptionSet = true
                            flushPendingCandidatesLocked()
                        }
                        val constraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                        }
                        createdPc.createAnswer(
                            simpleSdpObserver(
                                onCreateSuccess = { answer ->
                                    if (!isCurrentSession(sessionId)) return@simpleSdpObserver
                                    createdPc.setLocalDescription(
                                        simpleSdpObserver(
                                            onSetSuccess = {
                                                if (isCurrentSession(sessionId)) onAnswerCreated(answer.description)
                                            },
                                            onFailure = { err ->
                                                if (isCurrentSession(sessionId)) onError(err)
                                            },
                                        ),
                                        answer,
                                    )
                                },
                                onFailure = { err ->
                                    if (isCurrentSession(sessionId)) onError(err)
                                },
                            ),
                            constraints,
                        )
                    },
                    onFailure = { err ->
                        if (isCurrentSession(sessionId)) onError(err)
                    },
                ),
                remoteOffer,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to answer incoming call", e)
            closeSession()
            onError(e.localizedMessage ?: "Arama yanıtlanamadı.")
        }
    }

    fun applyRemoteAnswer(sessionId: String, answerSdp: String) {
        val pc = synchronized(this) {
            if (activeSessionId != sessionId || remoteAnswerApplied || answerSdp.isBlank()) return
            remoteAnswerApplied = true
            peerConnection
        } ?: return

        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(
            simpleSdpObserver(
                onSetSuccess = {
                    synchronized(this@VoiceCallManager) {
                        if (activeSessionId != sessionId) return@simpleSdpObserver
                        remoteDescriptionSet = true
                        flushPendingCandidatesLocked()
                    }
                },
                onFailure = { err -> Log.w(TAG, "setRemoteDescription(answer) failed: $err") },
            ),
            remoteAnswer,
        )
    }

    @Synchronized
    fun addRemoteIceCandidate(
        sessionId: String,
        candidateId: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String,
    ) {
        if (activeSessionId != sessionId) return
        if (!addedCandidateKeys.add(candidateId)) return
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        if (remoteDescriptionSet) {
            peerConnection?.addIceCandidate(ice)
        } else {
            pendingRemoteCandidates.add(ice)
        }
    }

    @Synchronized
    fun toggleMute() {
        val nextMuted = !_audioState.value.muted
        localAudioTrack?.setEnabled(!nextMuted)
        _audioState.update {
            it.copy(
                muted = nextMuted,
                localAudioLevel = if (nextMuted) 0f else it.localAudioLevel,
            )
        }
    }

    @Synchronized
    fun toggleSpeaker() {
        val nextSpeaker = !_audioState.value.speakerOn
        val routing = configureAudioRouting(preferSpeaker = nextSpeaker)
        _audioState.update {
            it.copy(
                speakerOn = routing.speakerActive,
                headsetConnected = routing.headsetConnected,
                usingBluetooth = routing.usingBluetooth,
            )
        }
    }

    @Synchronized
    fun closeSession() {
        closeSessionLocked()
    }

    private fun closeSessionLocked() {
        activeSessionId = null
        onLocalIceCandidate = null
        onConnectionFailedCallback = null
        remoteDescriptionSet = false
        remoteAnswerApplied = false
        failureReportedForSession = false
        pendingRemoteCandidates.clear()
        addedCandidateKeys.clear()
        stopStatsPollingLocked()
        try {
            localAudioTrack?.setEnabled(false)
            localAudioTrack?.dispose()
        } catch (_: Exception) {
        }
        localAudioTrack = null
        try {
            audioSource?.dispose()
        } catch (_: Exception) {
        }
        audioSource = null
        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null
        resetAudioRouting()
        _audioState.value = LocalAudioState()
    }

    @Synchronized
    fun release() {
        closeSessionLocked()
        try {
            statsExecutor?.shutdownNow()
        } catch (_: Exception) {
        }
        statsExecutor = null
        try {
            peerConnectionFactory?.dispose()
        } catch (_: Exception) {
        }
        peerConnectionFactory = null
        try {
            audioDeviceModule?.release()
        } catch (_: Exception) {
        }
        audioDeviceModule = null
    }

    private fun isCurrentSession(sessionId: String): Boolean = activeSessionId == sessionId

    private data class RoutingResult(
        val speakerActive: Boolean,
        val headsetConnected: Boolean,
        val usingBluetooth: Boolean,
    )

    private fun createPeerConnectionLocked(
        sessionId: String,
        routing: RoutingResult,
    ): PeerConnection? {
        val factory = ensureFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
        )
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                var notifyFailure: (() -> Unit)? = null
                synchronized(this@VoiceCallManager) {
                    if (activeSessionId != sessionId) return
                    val mapped = when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED,
                        -> VoiceConnectionState.CONNECTED
                        PeerConnection.IceConnectionState.DISCONNECTED -> VoiceConnectionState.RECONNECTING
                        PeerConnection.IceConnectionState.FAILED -> VoiceConnectionState.FAILED
                        PeerConnection.IceConnectionState.CLOSED -> VoiceConnectionState.IDLE
                        else -> VoiceConnectionState.CONNECTING
                    }
                    val connected = mapped == VoiceConnectionState.CONNECTED
                    if (connected) {
                        startStatsPollingLocked(sessionId)
                    } else {
                        stopStatsPollingLocked()
                    }
                    _audioState.update {
                        it.copy(
                            peerConnected = connected,
                            connectionState = mapped,
                            localAudioLevel = if (connected) it.localAudioLevel else 0f,
                            remoteAudioLevel = if (connected) it.remoteAudioLevel else 0f,
                        )
                    }
                    if (mapped == VoiceConnectionState.FAILED && !failureReportedForSession) {
                        failureReportedForSession = true
                        notifyFailure = onConnectionFailedCallback
                    }
                }
                notifyFailure?.invoke()
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                val callback = synchronized(this@VoiceCallManager) {
                    if (activeSessionId != sessionId) null else onLocalIceCandidate
                } ?: return
                callback.invoke(
                    candidate.sdpMid ?: "0",
                    candidate.sdpMLineIndex,
                    candidate.sdp,
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) = Unit
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(channel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                if (!isCurrentSession(sessionId)) return
                (receiver?.track() as? AudioTrack)?.setEnabled(true)
            }
        }
        val pc = factory.createPeerConnection(config, observer) ?: return null
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        val source = factory.createAudioSource(audioConstraints)
        val track = factory.createAudioTrack("fistigim-local-audio", source)
        track.setEnabled(true)
        pc.addTrack(track, listOf("fistigim-stream"))
        audioSource = source
        localAudioTrack = track
        peerConnection = pc
        _audioState.value = LocalAudioState(
            muted = false,
            speakerOn = routing.speakerActive,
            peerConnected = false,
            connectionState = VoiceConnectionState.CONNECTING,
            headsetConnected = routing.headsetConnected,
            usingBluetooth = routing.usingBluetooth,
        )
        return pc
    }

    private fun startStatsPollingLocked(sessionId: String) {
        stopStatsPollingLocked()
        val executor = statsExecutor?.takeIf { !it.isShutdown }
            ?: Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "fistigim-voice-stats").apply { isDaemon = true }
            }.also { statsExecutor = it }
        statsTask = executor.scheduleWithFixedDelay(
            {
                val pc = synchronized(this) {
                    if (activeSessionId == sessionId) peerConnection else null
                } ?: return@scheduleWithFixedDelay
                try {
                    pc.getStats { report -> applyAudioStats(sessionId, report) }
                } catch (_: Exception) {
                }
            },
            250L,
            250L,
            TimeUnit.MILLISECONDS,
        )
    }

    private fun stopStatsPollingLocked() {
        try {
            statsTask?.cancel(false)
        } catch (_: Exception) {
        }
        statsTask = null
    }

    private fun applyAudioStats(sessionId: String, report: RTCStatsReport?) {
        if (!isCurrentSession(sessionId) || report == null) return
        var localLevel = 0f
        var remoteLevel = 0f
        for (stat in report.statsMap.values) {
            val kind = stat.members["kind"] as? String
            if (kind != "audio") continue
            val level = (stat.members["audioLevel"] as? Number)?.toFloat()?.coerceIn(0f, 1f) ?: continue
            when (stat.type) {
                "media-source" -> if (level > localLevel) localLevel = level
                "inbound-rtp" -> if (level > remoteLevel) remoteLevel = level
            }
        }
        _audioState.update { prev ->
            if (!isCurrentSession(sessionId) || !prev.peerConnected) prev
            else prev.copy(
                localAudioLevel = if (prev.muted) 0f else (prev.localAudioLevel * 0.45f + localLevel * 0.55f),
                remoteAudioLevel = prev.remoteAudioLevel * 0.45f + remoteLevel * 0.55f,
            )
        }
    }

    private fun flushPendingCandidatesLocked() {
        val pc = peerConnection ?: return
        pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
        pendingRemoteCandidates.clear()
    }

    private fun hasHeadsetAvailable(): Boolean {
        val am = audioManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.availableCommunicationDevices.any { isHeadsetType(it.type) }
        } else {
            @Suppress("DEPRECATION")
            am.isWiredHeadsetOn || am.isBluetoothScoOn || am.isBluetoothA2dpOn
        }
    }

    private fun isHeadsetType(type: Int): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET -> true
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && type == AudioDeviceInfo.TYPE_USB_HEADSET -> true
        type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
        type == AudioDeviceInfo.TYPE_WIRED_HEADSET -> true
        else -> false
    }

    @Suppress("DEPRECATION")
    private fun requestVoiceAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                am.requestAudioFocus(
                    audioFocusListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio focus request failed: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    private fun configureAudioRouting(preferSpeaker: Boolean): RoutingResult {
        val am = audioManager ?: return RoutingResult(preferSpeaker, false, false)
        return try {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = am.availableCommunicationDevices
                val headset = devices.firstOrNull { isHeadsetType(it.type) }
                val speaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                val earpiece = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                val chosen = when {
                    preferSpeaker && speaker != null -> speaker
                    headset != null -> headset
                    !preferSpeaker && earpiece != null -> earpiece
                    else -> null
                }
                if (chosen != null) {
                    am.setCommunicationDevice(chosen)
                } else {
                    am.clearCommunicationDevice()
                }
                val isBt = chosen != null && (
                    chosen.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        chosen.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    )
                RoutingResult(
                    speakerActive = chosen?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                    headsetConnected = headset != null,
                    usingBluetooth = isBt,
                )
            } else {
                val headset = am.isWiredHeadsetOn || am.isBluetoothScoOn
                val useSpeaker = preferSpeaker
                am.isSpeakerphoneOn = useSpeaker
                RoutingResult(
                    speakerActive = useSpeaker,
                    headsetConnected = headset,
                    usingBluetooth = !useSpeaker && am.isBluetoothScoOn,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing error: ${e.message}")
            RoutingResult(preferSpeaker, false, false)
        }
    }

    @Suppress("DEPRECATION")
    private fun resetAudioRouting() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                am.isSpeakerphoneOn = false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                am.abandonAudioFocus(audioFocusListener)
            }
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    private fun simpleSdpObserver(
        onCreateSuccess: (SessionDescription) -> Unit = {},
        onSetSuccess: () -> Unit = {},
        onFailure: (String) -> Unit = {},
    ): SdpObserver = object : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {
            if (sdp != null) onCreateSuccess(sdp) else onFailure("Boş SDP yanıtı")
        }

        override fun onSetSuccess() = onSetSuccess()
        override fun onCreateFailure(error: String?) = onFailure(error ?: "SDP oluşturulamadı")
        override fun onSetFailure(error: String?) = onFailure(error ?: "SDP uygulanamadı")
    }
}
