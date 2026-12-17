package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ParsedVideoUrl
import com.example.data.VideoPlatform
import com.example.data.VideoUrlParser
import com.example.data.WatchState
import com.example.media.PlatformPlayerHtml
import com.example.media.SyncHealth
import com.example.media.WatchSyncEngine
import com.example.ui.theme.LocalFistigimColors
import kotlinx.coroutines.delay
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

private class BridgeTokenHolder {
    @Volatile
    var token: String = ""

    fun matches(candidate: String?): Boolean {
        val expected = token
        if (expected.isEmpty() || candidate.isNullOrEmpty()) return false
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.UTF_8),
            candidate.toByteArray(StandardCharsets.UTF_8),
        )
    }
}

private fun generateBridgeToken(): String {
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { String.format(Locale.US, "%02x", it) }
}

private class PlayerJsBridge(
    private val mainHandler: Handler,
    private val tokenHolder: BridgeTokenHolder,
    private val onReady: () -> Unit,
    private val onProgress: (Long, Long, Boolean) -> Unit,
    private val onStateChanged: (Boolean, Long, Boolean) -> Unit,
    private val onRateChanged: (Double) -> Unit,
    private val onEnded: () -> Unit,
    private val onError: (Int) -> Unit,
) {
    @JavascriptInterface
    fun onReady(token: String) {
        if (!tokenHolder.matches(token)) return
        mainHandler.post { onReady.invoke() }
    }

    @JavascriptInterface
    fun onProgress(token: String, positionMs: Long, durationMs: Long, buffering: Boolean) {
        if (!tokenHolder.matches(token)) return
        val safePos = positionMs.coerceIn(0L, WatchSyncEngine.MAX_POSITION_MS)
        val safeDur = durationMs.coerceIn(0L, WatchSyncEngine.MAX_POSITION_MS)
        mainHandler.post { onProgress.invoke(safePos, safeDur, buffering) }
    }

    @JavascriptInterface
    fun onStateChanged(token: String, playing: Boolean, positionMs: Long, buffering: Boolean) {
        if (!tokenHolder.matches(token)) return
        val safePos = positionMs.coerceIn(0L, WatchSyncEngine.MAX_POSITION_MS)
        mainHandler.post { onStateChanged.invoke(playing, safePos, buffering) }
    }

    @JavascriptInterface
    fun onRateChanged(token: String, rate: Double) {
        if (!tokenHolder.matches(token)) return
        val safeRate = WatchSyncEngine.clampRate(rate)
        mainHandler.post { onRateChanged.invoke(safeRate) }
    }

    @JavascriptInterface
    fun onEnded(token: String) {
        if (!tokenHolder.matches(token)) return
        mainHandler.post { onEnded.invoke() }
    }

    @JavascriptInterface
    fun onPlayerError(token: String, code: Int) {
        if (!tokenHolder.matches(token)) return
        mainHandler.post { onError.invoke(code) }
    }
}

/**
 * Sandboxed, HTTPS-only multi-platform video player supporting synchronized playback via a
 * token-authenticated JS bridge for YouTube, Vimeo, Dailymotion, and direct HTML5 media,
 * plus safe web browsing for Twitch and other HTTPS streaming sites with SPA video detection
 * and seamless fullscreen dialog transfer preserving the live WebView instance.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WatchVideoPlayer(
    watchState: WatchState,
    clockOffsetMs: Long,
    syncNonce: Int,
    isFullscreen: Boolean,
    onExitFullscreen: () -> Unit,
    volume: Float,
    muted: Boolean,
    canControl: Boolean,
    countdownSeconds: Int?,
    onTelemetry: (positionMs: Long, durationMs: Long, buffering: Boolean, health: SyncHealth) -> Unit,
    onUserStateChanged: (playing: Boolean, positionMs: Long, buffering: Boolean) -> Unit,
    onUserRateChanged: (Double) -> Unit,
    onVideoEnded: () -> Unit,
    onDetectedBrowsedVideo: (ParsedVideoUrl?) -> Unit,
    onOpenExternal: (String) -> Unit,
    fullscreenOverlay: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ext = LocalFistigimColors.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val tokenHolder = remember { BridgeTokenHolder() }

    val latestOnTelemetry by rememberUpdatedState(onTelemetry)
    val latestOnStateChanged by rememberUpdatedState(onUserStateChanged)
    val latestOnRateChanged by rememberUpdatedState(onUserRateChanged)
    val latestOnEnded by rememberUpdatedState(onVideoEnded)
    val latestOnDetected by rememberUpdatedState(onDetectedBrowsedVideo)
    val latestWatchState by rememberUpdatedState(watchState)
    val latestClockOffset by rememberUpdatedState(clockOffsetMs)
    val latestCanControl by rememberUpdatedState(canControl)

    var playerReady by remember { mutableStateOf(false) }
    var loadedKey by remember { mutableStateOf("") }
    var embedErrorCode by remember { mutableIntStateOf(0) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var forceWebFallback by remember(watchState.videoUrl) { mutableStateOf(false) }
    val latestForceWeb by rememberUpdatedState(forceWebFallback)

    var localPosMs by remember { mutableLongStateOf(0L) }
    var localDurMs by remember { mutableLongStateOf(0L) }
    var localPlaying by remember { mutableStateOf(false) }
    var localRate by remember { mutableDoubleStateOf(1.0) }
    var localBuffering by remember { mutableStateOf(false) }
    var lastAppliedRevision by remember { mutableLongStateOf(-1L) }
    var localReSyncTrigger by remember { mutableIntStateOf(0) }
    var lastHandledSyncNonce by remember { mutableIntStateOf(syncNonce) }
    var lastHandledReSyncTrigger by remember { mutableIntStateOf(0) }

    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportMultipleWindows(false)

            addJavascriptInterface(
                PlayerJsBridge(
                    mainHandler = mainHandler,
                    tokenHolder = tokenHolder,
                    onReady = {
                        playerReady = true
                        embedErrorCode = 0
                    },
                    onProgress = { pos, dur, buffering ->
                        localPosMs = pos
                        if (dur > 0L) localDurMs = dur
                        localBuffering = buffering
                        val ws = latestWatchState
                        val eval = WatchSyncEngine.evaluateSync(
                            videoUrl = ws.videoUrl,
                            supportsPlaybackSync = VideoPlatform.fromKey(ws.platform).supportsPlaybackSync && !latestForceWeb,
                            remotePlaying = ws.playing,
                            remoteBuffering = ws.buffering,
                            remotePositionMs = ws.positionMs,
                            remoteDurationMs = if (ws.durationMs > 0L) ws.durationMs else dur,
                            remotePlaybackRate = ws.playbackRate,
                            remoteRevision = ws.revision,
                            remoteUpdatedAtMs = ws.updatedAt?.toDate()?.time ?: 0L,
                            localPositionMs = pos,
                            localPlaying = localPlaying,
                            localRate = localRate,
                            localBuffering = buffering,
                            serverNowMs = WatchSyncEngine.estimateServerNowMs(System.currentTimeMillis(), latestClockOffset),
                            forceSync = false,
                            lastAppliedRevision = lastAppliedRevision,
                        )
                        latestOnTelemetry(pos, dur, buffering, eval.health)
                    },
                    onStateChanged = { playing, pos, buffering ->
                        localPlaying = playing
                        localPosMs = pos
                        localBuffering = buffering
                        if (latestCanControl) {
                            latestOnStateChanged(playing, pos, buffering)
                        } else {
                            // Host lock enabled: gently restore partner back to authoritative room state
                            localReSyncTrigger += 1
                        }
                    },
                    onRateChanged = { rate ->
                        localRate = rate
                        if (latestCanControl) {
                            latestOnRateChanged(rate)
                        } else {
                            localReSyncTrigger += 1
                        }
                    },
                    onEnded = {
                        localPlaying = false
                        if (latestCanControl) {
                            latestOnEnded()
                        }
                    },
                    onError = { code ->
                        embedErrorCode = code
                        if (code in setOf(101, 150, 153, 403, 504)) {
                            val plat = VideoPlatform.fromKey(latestWatchState.platform)
                            if (plat != VideoPlatform.DIRECT) {
                                forceWebFallback = true
                            }
                        }
                    },
                ),
                "AndroidPlayer",
            )

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url?.toString()
                    return !VideoUrlParser.isSafeWebNavigation(target)
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    if (latestWatchState.platform != VideoPlatform.WEB.key || latestForceWeb) return
                    val safeUrl = url?.takeIf { VideoUrlParser.isSafeWebNavigation(it) } ?: run {
                        latestOnDetected(null)
                        return
                    }
                    val detected = VideoUrlParser.extractSyncableVideoFromUrl(safeUrl)
                    if (detected != null && detected.canonicalUrl != latestWatchState.videoUrl) {
                        latestOnDetected(detected)
                    } else {
                        latestOnDetected(null)
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = view
                    customViewCallback = callback
                }

                override fun onHideCustomView() {
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customViewCallback = null
                }
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            tokenHolder.token = ""
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = null
            customViewCallback = null
            webView.stopLoading()
            webView.destroy()
        }
    }

    val parsed = remember(watchState.videoUrl) { VideoUrlParser.parseAndValidate(watchState.videoUrl) }
    val usesSyncedBridge = parsed != null && parsed.platform.supportsPlaybackSync && !forceWebFallback

    fun applyCommand(shouldPlay: Boolean, targetMs: Long, rate: Double, forceSeek: Boolean) {
        val safeMs = targetMs.coerceIn(0L, WatchSyncEngine.MAX_POSITION_MS)
        val safeRate = String.format(Locale.US, "%.2f", WatchSyncEngine.clampRate(rate))
        localPlaying = shouldPlay
        localRate = WatchSyncEngine.clampRate(rate)
        webView.evaluateJavascript(
            "window.applyRemoteSync && applyRemoteSync($shouldPlay, $safeMs, $safeRate, $forceSeek);",
            null,
        )
    }

    // Load video document or external URL whenever canonical URL or fallback changes
    LaunchedEffect(parsed?.canonicalUrl, forceWebFallback) {
        if (parsed == null) {
            tokenHolder.token = ""
            latestOnDetected(null)
            return@LaunchedEffect
        }
        val key = "${parsed.canonicalUrl}|$forceWebFallback"
        if (loadedKey == key) return@LaunchedEffect
        loadedKey = key
        embedErrorCode = 0
        playerReady = false
        localPosMs = watchState.positionMs
        localDurMs = watchState.durationMs
        localPlaying = watchState.playing
        localRate = WatchSyncEngine.clampRate(watchState.playbackRate)
        localBuffering = false
        lastAppliedRevision = -1L
        latestOnDetected(null)

        val serverNow = WatchSyncEngine.estimateServerNowMs(System.currentTimeMillis(), clockOffsetMs)
        val startMs = WatchSyncEngine.projectPositionMs(
            positionMs = watchState.positionMs,
            durationMs = watchState.durationMs,
            playing = watchState.playing,
            playbackRate = watchState.playbackRate,
            updatedAtMs = watchState.updatedAt?.toDate()?.time ?: 0L,
            serverNowMs = serverNow,
        )

        val freshToken = if (usesSyncedBridge) generateBridgeToken() else ""
        val document = if (usesSyncedBridge) {
            PlatformPlayerHtml.buildPlayerDocument(
                parsed = parsed,
                startSeconds = (startMs / 1_000L).toInt(),
                bridgeToken = freshToken,
            )
        } else {
            null
        }

        if (document != null) {
            tokenHolder.token = freshToken
            webView.loadDataWithBaseURL(document.baseUrl, document.html, "text/html", "UTF-8", null)
        } else {
            // Invalidate bridge token so third-party external sites can never invoke AndroidPlayer
            tokenHolder.token = ""
            val targetUrl = if (forceWebFallback) parsed.canonicalUrl else VideoUrlParser.embedUrlFor(parsed)
            if (VideoUrlParser.isSafeWebNavigation(targetUrl)) {
                webView.loadUrl(targetUrl)
            }
            latestOnTelemetry(0L, 0L, false, SyncHealth.MANUAL)
        }
    }

    // Apply synchronized commands whenever remote state, readiness, or manual sync trigger updates
    LaunchedEffect(
        usesSyncedBridge,
        playerReady,
        watchState.playing,
        watchState.positionMs,
        watchState.playbackRate,
        watchState.revision,
        watchState.updatedAt,
        syncNonce,
        localReSyncTrigger,
    ) {
        if (!usesSyncedBridge || !playerReady) return@LaunchedEffect
        val serverNow = WatchSyncEngine.estimateServerNowMs(System.currentTimeMillis(), clockOffsetMs)
        val force = syncNonce != lastHandledSyncNonce ||
            localReSyncTrigger != lastHandledReSyncTrigger ||
            lastAppliedRevision < 0L
        lastHandledSyncNonce = syncNonce
        lastHandledReSyncTrigger = localReSyncTrigger
        val eval = WatchSyncEngine.evaluateSync(
            videoUrl = watchState.videoUrl,
            supportsPlaybackSync = true,
            remotePlaying = watchState.playing,
            remoteBuffering = watchState.buffering,
            remotePositionMs = watchState.positionMs,
            remoteDurationMs = if (watchState.durationMs > 0L) watchState.durationMs else localDurMs,
            remotePlaybackRate = watchState.playbackRate,
            remoteRevision = watchState.revision,
            remoteUpdatedAtMs = watchState.updatedAt?.toDate()?.time ?: 0L,
            localPositionMs = localPosMs,
            localPlaying = localPlaying,
            localRate = localRate,
            localBuffering = localBuffering,
            serverNowMs = serverNow,
            forceSync = force,
            lastAppliedRevision = lastAppliedRevision,
        )
        val cmd = eval.command
        if (cmd != null) {
            lastAppliedRevision = cmd.revision
            applyCommand(cmd.shouldPlay, cmd.targetPositionMs, cmd.playbackRate, cmd.shouldSeek)
        }
        latestOnTelemetry(localPosMs, localDurMs, localBuffering, eval.health)
    }

    // Periodic gentle drift check while playing (catches silent buffering or network jitter)
    LaunchedEffect(usesSyncedBridge, playerReady, watchState.playing) {
        if (!usesSyncedBridge || !playerReady || !watchState.playing) return@LaunchedEffect
        while (true) {
            delay(2_800L)
            val ws = latestWatchState
            val serverNow = WatchSyncEngine.estimateServerNowMs(System.currentTimeMillis(), latestClockOffset)
            val eval = WatchSyncEngine.evaluateSync(
                videoUrl = ws.videoUrl,
                supportsPlaybackSync = true,
                remotePlaying = ws.playing,
                remoteBuffering = ws.buffering,
                remotePositionMs = ws.positionMs,
                remoteDurationMs = if (ws.durationMs > 0L) ws.durationMs else localDurMs,
                remotePlaybackRate = ws.playbackRate,
                remoteRevision = ws.revision,
                remoteUpdatedAtMs = ws.updatedAt?.toDate()?.time ?: 0L,
                localPositionMs = localPosMs,
                localPlaying = localPlaying,
                localRate = localRate,
                localBuffering = localBuffering,
                serverNowMs = serverNow,
                forceSync = false,
                lastAppliedRevision = lastAppliedRevision,
            )
            if (eval.command != null && eval.command.shouldSeek) {
                lastAppliedRevision = eval.command.revision
                applyCommand(
                    eval.command.shouldPlay,
                    eval.command.targetPositionMs,
                    eval.command.playbackRate,
                    true,
                )
            }
            latestOnTelemetry(localPosMs, localDurMs, localBuffering, eval.health)
        }
    }

    // Sync local player volume/mute (independent of partner, great during voice calls)
    LaunchedEffect(usesSyncedBridge, playerReady, volume, muted) {
        if (!usesSyncedBridge || !playerReady) return@LaunchedEffect
        val safeVol = String.format(Locale.US, "%.2f", volume.coerceIn(0f, 1f))
        webView.evaluateJavascript("window.setPlayerVolume && setPlayerVolume($safeVol, $muted);", null)
    }

    // Inline video container (hands off the live WebView cleanly while fullscreen dialog is active)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ext.cinemaScrim),
    ) {
        if (!isFullscreen) {
            DetachingWebViewHost(webView = webView)
            CountdownOverlay(countdownSeconds = countdownSeconds)
            if (embedErrorCode != 0 && !forceWebFallback) {
                EmbedErrorOverlay(onOpenExternal = { onOpenExternal(watchState.videoUrl) })
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ext.cinemaScrim),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.watch_fullscreen_active),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.onCinemaScrim.copy(alpha = 0.78f),
                )
            }
        }
    }

    // Seamless app-controlled fullscreen dialog preserving playback without reloading
    if (isFullscreen) {
        Dialog(
            onDismissRequest = onExitFullscreen,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            BackHandler(onBack = onExitFullscreen)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ext.cinemaScrim)
                    .testTag("watch_fullscreen_dialog"),
            ) {
                DetachingWebViewHost(webView = webView)
                CountdownOverlay(countdownSeconds = countdownSeconds)
                if (embedErrorCode != 0 && !forceWebFallback) {
                    EmbedErrorOverlay(onOpenExternal = { onOpenExternal(watchState.videoUrl) })
                }
                fullscreenOverlay()
            }
        }
    }

    // HTML5 WebChromeClient fullscreen view (for embedded platform fullscreen buttons)
    val customView = customFullscreenView
    if (customView != null) {
        Dialog(
            onDismissRequest = {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            BackHandler {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ext.cinemaScrim),
            ) {
                AndroidView(
                    factory = {
                        (customView.parent as? ViewGroup)?.removeView(customView)
                        customView
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun DetachingWebViewHost(webView: WebView) {
    AndroidView(
        factory = {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun BoxScope.CountdownOverlay(countdownSeconds: Int?) {
    if (countdownSeconds == null || countdownSeconds <= 0) return
    val ext = LocalFistigimColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ext.cinemaScrim.copy(alpha = 0.72f))
            .testTag("watch_countdown_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(
                targetState = countdownSeconds,
                transitionSpec = { (scaleIn(initialScale = 1.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) },
                label = "countdown_number",
            ) { number ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                    shadowElevation = 12.dp,
                    modifier = Modifier.size(88.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = number.toString(),
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 44.sp,
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.watch_countdown_label),
                style = MaterialTheme.typography.labelLarge,
                color = ext.onCinemaScrim,
            )
        }
    }
}

@Composable
private fun EmbedErrorOverlay(onOpenExternal: () -> Unit) {
    val ext = LocalFistigimColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ext.cinemaScrim.copy(alpha = 0.9f))
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.watch_embed_fallback_title),
            style = MaterialTheme.typography.titleSmall,
            color = ext.onCinemaScrim,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onOpenExternal,
            modifier = Modifier
                .height(48.dp)
                .testTag("watch_embed_open_external"),
        ) {
            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.watch_open_external))
        }
    }
}
