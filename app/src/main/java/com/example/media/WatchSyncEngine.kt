package com.example.media

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

enum class SyncHealth {
    IDLE,
    SYNCED,
    DRIFTING,
    SYNCING,
    BUFFERING,
    MANUAL,
}

data class PlaybackCommand(
    val shouldPlay: Boolean,
    val targetPositionMs: Long,
    val playbackRate: Double,
    val shouldSeek: Boolean,
    val revision: Long,
)

data class SyncEvaluation(
    val command: PlaybackCommand?,
    val health: SyncHealth,
    val driftMs: Long,
    val projectedPositionMs: Long,
)

data class CountdownInfo(
    val remainingSeconds: Int,
    val active: Boolean,
)

/**
 * Pure-Kotlin synchronization state machine for dual-device watch-together playback.
 * Handles bounded server clock-offset estimation, playback-rate projection, drift detection,
 * revision tracking, 3-2-1 shared countdowns, and locale-safe timestamp formatting.
 */
object WatchSyncEngine {
    const val MIN_RATE = 0.25
    const val MAX_RATE = 2.0
    const val MAX_POSITION_MS = 86_400_000L
    const val MAX_PROJECTION_ELAPSED_MS = 7_200_000L
    const val MAX_CLOCK_OFFSET_MS = 30_000L
    const val DEFAULT_DRIFT_THRESHOLD_MS = 1_600L

    fun clampRate(rate: Double): Double =
        if (rate.isNaN() || rate.isInfinite()) 1.0 else rate.coerceIn(MIN_RATE, MAX_RATE)

    fun estimateServerNowMs(localNowMs: Long, serverOffsetMs: Long): Long =
        localNowMs + serverOffsetMs.coerceIn(-MAX_CLOCK_OFFSET_MS, MAX_CLOCK_OFFSET_MS)

    /**
     * Conservatively smooths local-vs-server clock offset from partner server timestamps
     * so jitter or latency spikes do not cause jumps.
     */
    fun updateClockOffset(
        previousOffsetMs: Long,
        remoteUpdatedAtMs: Long,
        localReceiveMs: Long,
        fromLocalWrite: Boolean,
    ): Long {
        if (fromLocalWrite || remoteUpdatedAtMs <= 0L || localReceiveMs <= 0L) {
            return previousOffsetMs
        }
        val sample = (remoteUpdatedAtMs - localReceiveMs).coerceIn(-MAX_CLOCK_OFFSET_MS, MAX_CLOCK_OFFSET_MS)
        if (previousOffsetMs == 0L) {
            return if (abs(sample) > 350L) (sample * 0.5).roundToLong() else 0L
        }
        return (previousOffsetMs * 0.75 + sample * 0.25)
            .roundToLong()
            .coerceIn(-MAX_CLOCK_OFFSET_MS, MAX_CLOCK_OFFSET_MS)
    }

    /**
     * Projects the authoritative timeline position forward when playing, scaled by playback rate.
     */
    fun projectPositionMs(
        positionMs: Long,
        durationMs: Long,
        playing: Boolean,
        playbackRate: Double,
        updatedAtMs: Long,
        serverNowMs: Long,
    ): Long {
        val safeBase = positionMs.coerceIn(0L, MAX_POSITION_MS)
        val projected = if (!playing || updatedAtMs <= 0L) {
            safeBase
        } else {
            val elapsed = (serverNowMs - updatedAtMs).coerceIn(0L, MAX_PROJECTION_ELAPSED_MS)
            val rate = clampRate(playbackRate)
            (safeBase + (elapsed * rate).roundToLong()).coerceIn(0L, MAX_POSITION_MS)
        }
        val safeDuration = durationMs.coerceIn(0L, MAX_POSITION_MS)
        return if (safeDuration > 0L) projected.coerceAtMost(safeDuration) else projected
    }

    /**
     * Evaluates local playback against the authoritative shared room state and returns
     * an optional corrective [PlaybackCommand] plus the current [SyncHealth] badge state.
     */
    fun evaluateSync(
        videoUrl: String,
        supportsPlaybackSync: Boolean,
        remotePlaying: Boolean,
        remoteBuffering: Boolean,
        remotePositionMs: Long,
        remoteDurationMs: Long,
        remotePlaybackRate: Double,
        remoteRevision: Long,
        remoteUpdatedAtMs: Long,
        localPositionMs: Long,
        localPlaying: Boolean,
        localRate: Double,
        localBuffering: Boolean,
        serverNowMs: Long,
        forceSync: Boolean,
        lastAppliedRevision: Long,
        driftThresholdMs: Long = DEFAULT_DRIFT_THRESHOLD_MS,
    ): SyncEvaluation {
        if (videoUrl.isBlank()) {
            return SyncEvaluation(command = null, health = SyncHealth.IDLE, driftMs = 0L, projectedPositionMs = 0L)
        }
        if (!supportsPlaybackSync) {
            return SyncEvaluation(command = null, health = SyncHealth.MANUAL, driftMs = 0L, projectedPositionMs = 0L)
        }

        val safeRate = clampRate(remotePlaybackRate)
        val projected = projectPositionMs(
            positionMs = remotePositionMs,
            durationMs = remoteDurationMs,
            playing = remotePlaying,
            playbackRate = safeRate,
            updatedAtMs = remoteUpdatedAtMs,
            serverNowMs = serverNowMs,
        )
        val drift = abs(localPositionMs.coerceAtLeast(0L) - projected)
        val threshold = driftThresholdMs.coerceAtLeast(400L)
        val stateMismatch = localPlaying != remotePlaying
        val rateMismatch = abs(clampRate(localRate) - safeRate) > 0.04
        val revisionAdvanced = remoteRevision > 0L && remoteRevision != lastAppliedRevision
        val shouldSeek = forceSync || drift > threshold || (revisionAdvanced && drift > 850L)
        val needsCommand = forceSync || stateMismatch || rateMismatch || shouldSeek

        return if (needsCommand) {
            SyncEvaluation(
                command = PlaybackCommand(
                    shouldPlay = remotePlaying,
                    targetPositionMs = projected,
                    playbackRate = safeRate,
                    shouldSeek = shouldSeek,
                    revision = remoteRevision,
                ),
                health = if (localBuffering) SyncHealth.BUFFERING else SyncHealth.SYNCING,
                driftMs = drift,
                projectedPositionMs = projected,
            )
        } else if (localBuffering || remoteBuffering) {
            SyncEvaluation(
                command = null,
                health = SyncHealth.BUFFERING,
                driftMs = drift,
                projectedPositionMs = projected,
            )
        } else if (drift > threshold) {
            SyncEvaluation(
                command = null,
                health = SyncHealth.DRIFTING,
                driftMs = drift,
                projectedPositionMs = projected,
            )
        } else {
            SyncEvaluation(
                command = null,
                health = SyncHealth.SYNCED,
                driftMs = drift,
                projectedPositionMs = projected,
            )
        }
    }

    /**
     * Computes remaining seconds for the shared 3-2-1 start countdown (useful for manual platforms).
     */
    fun countdownRemaining(
        countdownStartedAtMs: Long?,
        serverNowMs: Long,
        totalSeconds: Int = 3,
    ): CountdownInfo {
        if (countdownStartedAtMs == null || countdownStartedAtMs <= 0L || totalSeconds <= 0) {
            return CountdownInfo(remainingSeconds = 0, active = false)
        }
        val elapsedMs = serverNowMs - countdownStartedAtMs
        val totalMs = totalSeconds * 1_000L
        if (elapsedMs < -2_500L || elapsedMs >= totalMs) {
            return CountdownInfo(remainingSeconds = 0, active = false)
        }
        val remainingMs = (totalMs - elapsedMs.coerceAtLeast(0L)).coerceAtLeast(1L)
        val remainingSec = ceil(remainingMs / 1_000.0).toInt().coerceIn(1, totalSeconds)
        return CountdownInfo(remainingSeconds = remainingSec, active = true)
    }

    fun formatTimestamp(ms: Long): String {
        val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
