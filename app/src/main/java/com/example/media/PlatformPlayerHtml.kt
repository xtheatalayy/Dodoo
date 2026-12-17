package com.example.media

import com.example.data.ParsedVideoUrl
import com.example.data.VideoPlatform
import com.example.data.VideoUrlParser
import java.util.Locale

data class PlayerDocument(
    val baseUrl: String,
    val html: String,
)

/**
 * Generates minimal, token-authenticated embedded player HTML documents for YouTube,
 * Vimeo, Dailymotion, and direct HTTPS HTML5 media. Every call into `window.AndroidPlayer`
 * passes the per-load hex [bridgeToken] so untrusted pages cannot invoke native callbacks.
 */
object PlatformPlayerHtml {
    private val tokenRegex = Regex("^[a-f0-9]{16,64}$")

    fun buildPlayerDocument(
        parsed: ParsedVideoUrl,
        startSeconds: Int,
        bridgeToken: String,
    ): PlayerDocument? {
        require(tokenRegex.matches(bridgeToken)) { "Invalid player bridge token" }
        val safeStart = startSeconds.coerceIn(0, 86_400)
        return when (parsed.platform) {
            VideoPlatform.YOUTUBE -> {
                val id = parsed.embedId ?: return null
                if (!VideoUrlParser.youtubeIdRegex.matches(id)) return null
                PlayerDocument(
                    baseUrl = "https://www.youtube.com",
                    html = buildYouTubeHtml(id, safeStart, bridgeToken),
                )
            }
            VideoPlatform.VIMEO -> {
                val id = parsed.embedId ?: return null
                if (!VideoUrlParser.vimeoIdRegex.matches(id)) return null
                PlayerDocument(
                    baseUrl = "https://player.vimeo.com",
                    html = buildVimeoHtml(id, safeStart, bridgeToken),
                )
            }
            VideoPlatform.DAILYMOTION -> {
                val id = parsed.embedId ?: return null
                if (!VideoUrlParser.dailymotionIdRegex.matches(id)) return null
                PlayerDocument(
                    baseUrl = "https://geo.dailymotion.com",
                    html = buildDailymotionHtml(id, safeStart, bridgeToken),
                )
            }
            VideoPlatform.DIRECT -> {
                if (!VideoUrlParser.isSafeWebNavigation(parsed.canonicalUrl)) return null
                val origin = VideoUrlParser.originFor(parsed.canonicalUrl) ?: return null
                PlayerDocument(
                    baseUrl = origin,
                    html = buildDirectHtml(parsed.canonicalUrl, safeStart, bridgeToken),
                )
            }
            VideoPlatform.TWITCH, VideoPlatform.WEB -> null
        }
    }

    private fun sharedStyles(): String = """
        html, body {
          margin: 0; padding: 0; width: 100%; height: 100%;
          background: #0E080C; overflow: hidden;
        }
        #player, video, iframe {
          width: 100%; height: 100%; border: 0; display: block;
          background: #0E080C;
        }
    """.trimIndent()

    private fun sharedBridgeHelpers(token: String): String = """
        var TOKEN = '$token';
        var suppressUntil = 0;
        var isReady = false;
        var lastPlayingState = null;
        var lastReportedRate = 1.0;
        var pendingSync = null;
        var pendingVol = null;
        function clampRate(r) {
          var n = Number(r);
          if (!isFinite(n)) return 1.0;
          return Math.max(0.25, Math.min(2.0, n));
        }
        function emitReady() {
          if (isReady) return;
          isReady = true;
          if (window.AndroidPlayer) { window.AndroidPlayer.onReady(TOKEN); }
          if (pendingVol) { window.setPlayerVolume(pendingVol[0], pendingVol[1]); pendingVol = null; }
          if (pendingSync) {
            var s = pendingSync; pendingSync = null;
            window.applyRemoteSync(s[0], s[1], s[2], s[3]);
          }
        }
        function emitProgress(posMs, durMs, buffering) {
          if (window.AndroidPlayer) {
            window.AndroidPlayer.onProgress(TOKEN, Math.max(0, Math.floor(posMs || 0)), Math.max(0, Math.floor(durMs || 0)), !!buffering);
          }
        }
        function emitState(playing, posMs, buffering) {
          if (Date.now() < suppressUntil) return;
          if (lastPlayingState === playing && !buffering) return;
          lastPlayingState = playing;
          if (window.AndroidPlayer) {
            window.AndroidPlayer.onStateChanged(TOKEN, !!playing, Math.max(0, Math.floor(posMs || 0)), !!buffering);
          }
        }
        function emitRate(rate) {
          if (Date.now() < suppressUntil) return;
          var r = clampRate(rate);
          if (Math.abs(r - lastReportedRate) < 0.04) return;
          lastReportedRate = r;
          if (window.AndroidPlayer) { window.AndroidPlayer.onRateChanged(TOKEN, r); }
        }
        function emitEnded() {
          if (Date.now() < suppressUntil) return;
          lastPlayingState = false;
          if (window.AndroidPlayer) { window.AndroidPlayer.onEnded(TOKEN); }
        }
        function emitError(code) {
          if (window.AndroidPlayer) { window.AndroidPlayer.onPlayerError(TOKEN, code || 0); }
        }
        setTimeout(function() {
          if (!isReady) { emitError(504); }
        }, 9000);
    """.trimIndent()

    private fun buildYouTubeHtml(videoId: String, startSeconds: Int, token: String): String = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <style>${sharedStyles()}</style>
        </head>
        <body>
          <div id="player"></div>
          <script>${sharedBridgeHelpers(token)}</script>
          <script src="https://www.youtube.com/iframe_api" onerror="emitError(504)"></script>
          <script>
            var player = null;
            var buffering = false;
            function onYouTubeIframeAPIReady() {
              player = new YT.Player('player', {
                width: '100%',
                height: '100%',
                videoId: '$videoId',
                playerVars: {
                  playsinline: 1,
                  rel: 0,
                  modestbranding: 1,
                  enablejsapi: 1,
                  start: $startSeconds,
                  origin: 'https://www.youtube.com'
                },
                events: {
                  onReady: function() {
                    emitReady();
                    setInterval(function() {
                      if (!player || typeof player.getCurrentTime !== 'function') return;
                      var pos = (player.getCurrentTime() || 0) * 1000;
                      var dur = (typeof player.getDuration === 'function' ? (player.getDuration() || 0) : 0) * 1000;
                      emitProgress(pos, dur, buffering);
                    }, 900);
                  },
                  onStateChange: function(e) {
                    var st = e.data;
                    var pos = (player && player.getCurrentTime ? (player.getCurrentTime() || 0) : 0) * 1000;
                    var dur = (player && player.getDuration ? (player.getDuration() || 0) : 0) * 1000;
                    if (st === 3) {
                      buffering = true;
                      emitProgress(pos, dur, true);
                    } else if (st === 1) {
                      buffering = false;
                      emitState(true, pos, false);
                    } else if (st === 2) {
                      buffering = false;
                      emitState(false, pos, false);
                    } else if (st === 0) {
                      buffering = false;
                      emitEnded();
                    }
                  },
                  onPlaybackRateChange: function(e) {
                    emitRate(e.data);
                  },
                  onError: function(e) {
                    emitError(e.data || 0);
                  }
                }
              });
            }
            window.applyRemoteSync = function(shouldPlay, targetMs, rate, forceSeek) {
              if (!isReady || !player || typeof player.seekTo !== 'function') {
                pendingSync = [shouldPlay, targetMs, rate, forceSeek];
                return;
              }
              suppressUntil = Date.now() + 1500;
              var safeRate = clampRate(rate);
              if (typeof player.setPlaybackRate === 'function') {
                var curRate = typeof player.getPlaybackRate === 'function' ? (player.getPlaybackRate() || 1) : 1;
                if (Math.abs(curRate - safeRate) > 0.04) {
                  try { player.setPlaybackRate(safeRate); } catch (e) {}
                }
              }
              lastReportedRate = safeRate;
              var targetSec = Math.max(0, targetMs / 1000);
              var curSec = player.getCurrentTime ? (player.getCurrentTime() || 0) : 0;
              if (forceSeek || Math.abs(curSec - targetSec) > 1.6) {
                try { player.seekTo(targetSec, true); } catch (e) {}
              }
              lastPlayingState = !!shouldPlay;
              if (shouldPlay) {
                try { player.playVideo(); } catch (e) {}
              } else {
                try { player.pauseVideo(); } catch (e) {}
              }
            };
            window.setPlayerVolume = function(vol, muted) {
              if (!isReady || !player || typeof player.setVolume !== 'function') {
                pendingVol = [vol, muted];
                return;
              }
              var pct = Math.max(0, Math.min(100, Math.round((Number(vol) || 0) * 100)));
              try {
                player.setVolume(pct);
                if (muted) { player.mute(); } else { player.unMute(); }
              } catch (e) {}
            };
          </script>
        </body>
        </html>
    """.trimIndent()

    private fun buildVimeoHtml(videoId: String, startSeconds: Int, token: String): String = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <style>${sharedStyles()}</style>
        </head>
        <body>
          <div id="player"></div>
          <script>${sharedBridgeHelpers(token)}</script>
          <script src="https://player.vimeo.com/api/player.js" onerror="emitError(504)"></script>
          <script>
            var player = null;
            var cachedPosMs = ${startSeconds * 1000};
            var cachedDurMs = 0;
            var buffering = false;
            try {
              player = new Vimeo.Player('player', {
                id: $videoId,
                dnt: true,
                playsinline: true,
                responsive: false
              });
              player.ready().then(function() {
                if ($startSeconds > 0) {
                  player.setCurrentTime($startSeconds).catch(function() {});
                }
                player.getDuration().then(function(d) { cachedDurMs = (d || 0) * 1000; }).catch(function() {});
                emitReady();
              }).catch(function() { emitError(403); });
              player.on('timeupdate', function(d) {
                cachedPosMs = (d.seconds || 0) * 1000;
                if (d.duration) cachedDurMs = d.duration * 1000;
                emitProgress(cachedPosMs, cachedDurMs, buffering);
              });
              player.on('play', function(d) {
                buffering = false;
                if (d && d.seconds != null) cachedPosMs = d.seconds * 1000;
                emitState(true, cachedPosMs, false);
              });
              player.on('pause', function(d) {
                buffering = false;
                if (d && d.seconds != null) cachedPosMs = d.seconds * 1000;
                emitState(false, cachedPosMs, false);
              });
              player.on('bufferstart', function() {
                buffering = true;
                emitProgress(cachedPosMs, cachedDurMs, true);
              });
              player.on('bufferend', function() {
                buffering = false;
                emitProgress(cachedPosMs, cachedDurMs, false);
              });
              player.on('seeked', function(d) {
                if (d && d.seconds != null) cachedPosMs = d.seconds * 1000;
                if (Date.now() >= suppressUntil && lastPlayingState !== null) {
                  if (window.AndroidPlayer) {
                    window.AndroidPlayer.onStateChanged(TOKEN, !!lastPlayingState, Math.floor(cachedPosMs), false);
                  }
                }
              });
              player.on('playbackratechange', function(d) {
                if (d && d.playbackRate != null) emitRate(d.playbackRate);
              });
              player.on('ended', function() {
                buffering = false;
                emitEnded();
              });
              player.on('error', function() { emitError(403); });
            } catch (e) {
              emitError(500);
            }
            window.applyRemoteSync = function(shouldPlay, targetMs, rate, forceSeek) {
              if (!isReady || !player) {
                pendingSync = [shouldPlay, targetMs, rate, forceSeek];
                return;
              }
              suppressUntil = Date.now() + 1500;
              var safeRate = clampRate(rate);
              lastReportedRate = safeRate;
              player.setPlaybackRate(safeRate).catch(function() {});
              var targetSec = Math.max(0, targetMs / 1000);
              if (forceSeek || Math.abs((cachedPosMs / 1000) - targetSec) > 1.6) {
                player.setCurrentTime(targetSec).catch(function() {});
              }
              lastPlayingState = !!shouldPlay;
              if (shouldPlay) {
                player.play().catch(function() {});
              } else {
                player.pause().catch(function() {});
              }
            };
            window.setPlayerVolume = function(vol, muted) {
              if (!isReady || !player) {
                pendingVol = [vol, muted];
                return;
              }
              var v = muted ? 0 : Math.max(0, Math.min(1, Number(vol) || 0));
              player.setVolume(v).catch(function() {});
            };
          </script>
        </body>
        </html>
    """.trimIndent()

    private fun buildDailymotionHtml(videoId: String, startSeconds: Int, token: String): String = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <style>${sharedStyles()}</style>
        </head>
        <body>
          <div id="player"></div>
          <script>${sharedBridgeHelpers(token)}</script>
          <script src="https://geo.dailymotion.com/libs/player.js" onerror="emitError(504)"></script>
          <script>
            var player = null;
            var cachedPosMs = ${startSeconds * 1000};
            var cachedDurMs = 0;
            var buffering = false;
            if (window.dailymotion && typeof window.dailymotion.createPlayer === 'function') {
              window.dailymotion.createPlayer('player', {
                video: '$videoId',
                params: { startTime: $startSeconds }
              }).then(function(p) {
                player = p;
                p.on(dailymotion.events.VIDEO_TIMECHANGE, function(s) {
                  cachedPosMs = (s.videoTime || 0) * 1000;
                  if (s.videoDuration) cachedDurMs = s.videoDuration * 1000;
                  emitProgress(cachedPosMs, cachedDurMs, buffering);
                });
                p.on(dailymotion.events.VIDEO_DURATIONCHANGE, function(s) {
                  if (s.videoDuration) cachedDurMs = s.videoDuration * 1000;
                });
                p.on(dailymotion.events.VIDEO_PLAYING, function(s) {
                  buffering = false;
                  cachedPosMs = (s.videoTime || 0) * 1000;
                  emitState(true, cachedPosMs, false);
                });
                p.on(dailymotion.events.VIDEO_PAUSE, function(s) {
                  buffering = false;
                  cachedPosMs = (s.videoTime || 0) * 1000;
                  emitState(false, cachedPosMs, false);
                });
                p.on(dailymotion.events.VIDEO_BUFFERING, function(s) {
                  buffering = !!s.videoIsBuffering;
                  emitProgress(cachedPosMs, cachedDurMs, buffering);
                });
                p.on(dailymotion.events.VIDEO_END, function() {
                  buffering = false;
                  emitEnded();
                });
                p.on(dailymotion.events.PLAYER_ERROR, function() { emitError(403); });
                emitReady();
              }).catch(function() { emitError(403); });
            } else {
              emitError(504);
            }
            window.applyRemoteSync = function(shouldPlay, targetMs, rate, forceSeek) {
              if (!isReady || !player) {
                pendingSync = [shouldPlay, targetMs, rate, forceSeek];
                return;
              }
              suppressUntil = Date.now() + 1500;
              var safeRate = clampRate(rate);
              lastReportedRate = safeRate;
              if (typeof player.setPlaybackSpeed === 'function') {
                try { player.setPlaybackSpeed(safeRate); } catch (e) {}
              }
              var targetSec = Math.max(0, targetMs / 1000);
              if (forceSeek || Math.abs((cachedPosMs / 1000) - targetSec) > 1.6) {
                try { player.seek(targetSec); } catch (e) {}
              }
              lastPlayingState = !!shouldPlay;
              if (shouldPlay) {
                try { player.play(); } catch (e) {}
              } else {
                try { player.pause(); } catch (e) {}
              }
            };
            window.setPlayerVolume = function(vol, muted) {
              if (!isReady || !player) {
                pendingVol = [vol, muted];
                return;
              }
              var v = Math.max(0, Math.min(1, Number(vol) || 0));
              try {
                if (typeof player.setVolume === 'function') player.setVolume(v);
                if (typeof player.setMute === 'function') player.setMute(!!muted);
              } catch (e) {}
            };
          </script>
        </body>
        </html>
    """.trimIndent()

    private fun buildDirectHtml(mediaUrl: String, startSeconds: Int, token: String): String {
        val safeAttrUrl = escapeHtmlAttr(mediaUrl)
        val mimeHint = when {
            mediaUrl.lowercase(Locale.US).substringBefore('?').endsWith(".webm") -> "video/webm"
            mediaUrl.lowercase(Locale.US).substringBefore('?').endsWith(".ogg") ||
                mediaUrl.lowercase(Locale.US).substringBefore('?').endsWith(".ogv") -> "video/ogg"
            mediaUrl.lowercase(Locale.US).substringBefore('?').endsWith(".m3u8") -> "application/vnd.apple.mpegurl"
            else -> "video/mp4"
        }
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
              <style>${sharedStyles()}</style>
            </head>
            <body>
              <video id="player" controls playsinline preload="metadata" onerror="emitError(404)">
                <source src="$safeAttrUrl" type="$mimeHint" onerror="emitError(404)">
              </video>
              <script>${sharedBridgeHelpers(token)}</script>
              <script>
                var video = document.getElementById('player');
                var buffering = false;
                video.addEventListener('loadedmetadata', function() {
                  if ($startSeconds > 0 && isFinite(video.duration) && $startSeconds < video.duration) {
                    try { video.currentTime = $startSeconds; } catch (e) {}
                  }
                  emitProgress((video.currentTime || 0) * 1000, isFinite(video.duration) ? video.duration * 1000 : 0, false);
                  emitReady();
                });
                video.addEventListener('canplay', function() {
                  buffering = false;
                  emitReady();
                });
                video.addEventListener('timeupdate', function() {
                  emitProgress((video.currentTime || 0) * 1000, isFinite(video.duration) ? video.duration * 1000 : 0, buffering);
                });
                video.addEventListener('play', function() {
                  buffering = false;
                  emitState(true, (video.currentTime || 0) * 1000, false);
                });
                video.addEventListener('pause', function() {
                  if (!video.ended) {
                    buffering = false;
                    emitState(false, (video.currentTime || 0) * 1000, false);
                  }
                });
                video.addEventListener('waiting', function() {
                  buffering = true;
                  emitProgress((video.currentTime || 0) * 1000, isFinite(video.duration) ? video.duration * 1000 : 0, true);
                });
                video.addEventListener('playing', function() {
                  buffering = false;
                  emitProgress((video.currentTime || 0) * 1000, isFinite(video.duration) ? video.duration * 1000 : 0, false);
                });
                video.addEventListener('seeked', function() {
                  if (Date.now() >= suppressUntil) {
                    if (window.AndroidPlayer) {
                      window.AndroidPlayer.onStateChanged(TOKEN, !video.paused, Math.floor((video.currentTime || 0) * 1000), false);
                    }
                  }
                });
                video.addEventListener('ratechange', function() {
                  emitRate(video.playbackRate);
                });
                video.addEventListener('ended', function() {
                  buffering = false;
                  emitEnded();
                });
                video.addEventListener('error', function() { emitError(404); });
                window.applyRemoteSync = function(shouldPlay, targetMs, rate, forceSeek) {
                  if (!isReady) {
                    pendingSync = [shouldPlay, targetMs, rate, forceSeek];
                    return;
                  }
                  suppressUntil = Date.now() + 1500;
                  var safeRate = clampRate(rate);
                  lastReportedRate = safeRate;
                  try { video.playbackRate = safeRate; } catch (e) {}
                  var targetSec = Math.max(0, targetMs / 1000);
                  if (forceSeek || Math.abs((video.currentTime || 0) - targetSec) > 1.6) {
                    try { video.currentTime = targetSec; } catch (e) {}
                  }
                  lastPlayingState = !!shouldPlay;
                  if (shouldPlay) {
                    var pr = video.play();
                    if (pr && pr.catch) pr.catch(function() {});
                  } else {
                    video.pause();
                  }
                };
                window.setPlayerVolume = function(vol, muted) {
                  if (!video) return;
                  video.volume = Math.max(0, Math.min(1, Number(vol) || 0));
                  video.muted = !!muted;
                };
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtmlAttr(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }
}
