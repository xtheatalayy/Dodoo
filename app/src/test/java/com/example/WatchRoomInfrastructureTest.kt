package com.example

import com.example.data.VideoPlatform
import com.example.data.VideoUrlParser
import com.example.media.PlatformPlayerHtml
import com.example.media.SyncHealth
import com.example.media.WatchSyncEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class WatchRoomInfrastructureTest {
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        // Exercise Turkish dotted/dotless-I locale safety on every parser/formatter test
        Locale.setDefault(Locale("tr", "TR"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    // --- VideoUrlParser ---

    @Test
    fun parsesYouTubeVariants() {
        val watch = VideoUrlParser.parseAndValidate("https://www.YOUTUBE.com/watch?v=aqz-KE-bpKQ&t=12")
        assertNotNull(watch)
        assertEquals(VideoPlatform.YOUTUBE, watch!!.platform)
        assertEquals("aqz-KE-bpKQ", watch.embedId)
        assertEquals("https://www.youtube.com/watch?v=aqz-KE-bpKQ", watch.canonicalUrl)

        val short = VideoUrlParser.parseAndValidate("youtu.be/eRsGyueVLvQ")
        assertEquals("eRsGyueVLvQ", short?.embedId)

        val shorts = VideoUrlParser.parseAndValidate("https://m.youtube.com/shorts/aqz-KE-bpKQ")
        assertEquals("aqz-KE-bpKQ", shorts?.embedId)

        val live = VideoUrlParser.parseAndValidate("https://www.youtube.com/live/aqz-KE-bpKQ?feature=share")
        assertEquals("aqz-KE-bpKQ", live?.embedId)
    }

    @Test
    fun parsesVimeoDailymotionTwitchAndDirectMedia() {
        val vimeo = VideoUrlParser.parseAndValidate("https://vimeo.com/1084537")
        assertEquals(VideoPlatform.VIMEO, vimeo?.platform)
        assertEquals("1084537", vimeo?.embedId)
        assertTrue(vimeo!!.platform.supportsPlaybackSync)

        val dm = VideoUrlParser.parseAndValidate("https://dai.ly/x8abcde")
        assertEquals(VideoPlatform.DAILYMOTION, dm?.platform)
        assertEquals("x8abcde", dm?.embedId)

        val dmFull = VideoUrlParser.parseAndValidate("https://www.dailymotion.com/video/x8abcde_sample-title")
        assertEquals("x8abcde", dmFull?.embedId)

        val twitchCh = VideoUrlParser.parseAndValidate("https://www.twitch.tv/ESL_CS")
        assertEquals(VideoPlatform.TWITCH, twitchCh?.platform)
        assertEquals("channel:esl_cs", twitchCh?.embedId)

        val twitchVod = VideoUrlParser.parseAndValidate("https://www.twitch.tv/videos/123456789")
        assertEquals(VideoPlatform.TWITCH, twitchVod?.platform)
        assertEquals("video:123456789", twitchVod?.embedId)

        val twitchClip = VideoUrlParser.parseAndValidate("https://clips.twitch.tv/AwesomeClipSlug123")
        assertEquals(VideoPlatform.TWITCH, twitchClip?.platform)
        assertEquals("clip:AwesomeClipSlug123", twitchClip?.embedId)

        val twitchBrowse = VideoUrlParser.parseAndValidate("https://www.twitch.tv/directory")
        assertEquals(VideoPlatform.WEB, twitchBrowse?.platform)

        val mp4 = VideoUrlParser.parseAndValidate("https://cdn.example.com/videos/Tears_of_Steel.mp4?token=abc")
        assertEquals(VideoPlatform.DIRECT, mp4?.platform)
        assertEquals("Tears of Steel", mp4?.defaultTitle)
        assertTrue(mp4!!.platform.supportsPlaybackSync)

        val hls = VideoUrlParser.parseAndValidate("https://stream.example.com/live/master.M3U8")
        assertEquals(VideoPlatform.DIRECT, hls?.platform)
    }

    @Test
    fun blocksInsecureSchemesPrivateHostsAndAllowsPublicFdFcDomains() {
        assertNull(VideoUrlParser.parseAndValidate("http://example.com/video.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("javascript:alert(1)"))
        assertNull(VideoUrlParser.parseAndValidate("data:text/html,<script>alert(1)</script>"))
        assertNull(VideoUrlParser.parseAndValidate("file:///etc/passwd"))
        assertNull(VideoUrlParser.parseAndValidate("https://localhost/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://127.0.0.1/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://10.0.0.5/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://172.16.0.1/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://192.168.1.1/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://100.64.0.1/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://[::1]/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://[fc00::1]/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://[::ffff:127.0.0.1]/movie.mp4"))
        assertNull(VideoUrlParser.parseAndValidate("https://user:pass@example.com/movie.mp4"))

        // Public hostnames starting with "fc"/"fd" must NOT be falsely blocked as IPv6 ULA
        assertNotNull(VideoUrlParser.parseAndValidate("https://fcdn.com/clip.mp4"))
        assertNotNull(VideoUrlParser.parseAndValidate("https://fd-media.example.org/watch"))
        assertTrue(VideoUrlParser.isSafeWebNavigation("https://fcdn.com/clip.mp4"))
        assertFalse(VideoUrlParser.isSafeWebNavigation("https://169.254.169.254/latest/meta-data"))
    }

    @Test
    fun extractsSyncableVideoOnlyOnVideoPages() {
        assertNull(VideoUrlParser.extractSyncableVideoFromUrl("https://m.youtube.com/"))
        assertEquals(
            VideoPlatform.YOUTUBE,
            VideoUrlParser.extractSyncableVideoFromUrl("https://m.youtube.com/watch?v=aqz-KE-bpKQ")?.platform,
        )
        assertEquals(
            VideoPlatform.VIMEO,
            VideoUrlParser.extractSyncableVideoFromUrl("https://vimeo.com/1084537")?.platform,
        )
    }

    // --- PlatformPlayerHtml ---

    @Test
    fun buildsTokenAuthenticatedHtmlAndEscapesDirectUrl() {
        val token = "0123456789abcdef0123456789abcdef"
        val yt = VideoUrlParser.parseAndValidate("https://youtu.be/aqz-KE-bpKQ")!!
        val ytDoc = PlatformPlayerHtml.buildPlayerDocument(yt, startSeconds = 15, bridgeToken = token)
        assertNotNull(ytDoc)
        assertEquals("https://www.youtube.com", ytDoc!!.baseUrl)
        assertTrue(ytDoc.html.contains(token))
        assertTrue(ytDoc.html.contains("videoId: 'aqz-KE-bpKQ'"))

        val direct = VideoUrlParser.parseAndValidate("https://fcdn.com/a'b.mp4?x=1&y=2")!!
        val directDoc = PlatformPlayerHtml.buildPlayerDocument(direct, startSeconds = 0, bridgeToken = token)
        assertNotNull(directDoc)
        assertEquals("https://fcdn.com", directDoc!!.baseUrl)
        assertTrue(directDoc.html.contains("&#39;"))
        assertTrue(directDoc.html.contains("&amp;"))

        val twitch = VideoUrlParser.parseAndValidate("https://www.twitch.tv/esl_cs")!!
        assertNull(PlatformPlayerHtml.buildPlayerDocument(twitch, 0, token))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMalformedBridgeToken() {
        val yt = VideoUrlParser.parseAndValidate("https://youtu.be/aqz-KE-bpKQ")!!
        PlatformPlayerHtml.buildPlayerDocument(yt, 0, "not-valid-';alert(1)//")
    }

    // --- WatchSyncEngine ---

    @Test
    fun projectsPositionWithPlaybackRateAndClampsToDuration() {
        val paused = WatchSyncEngine.projectPositionMs(
            positionMs = 10_000L,
            durationMs = 60_000L,
            playing = false,
            playbackRate = 1.5,
            updatedAtMs = 1_000L,
            serverNowMs = 11_000L,
        )
        assertEquals(10_000L, paused)

        val playingFast = WatchSyncEngine.projectPositionMs(
            positionMs = 10_000L,
            durationMs = 60_000L,
            playing = true,
            playbackRate = 1.5,
            updatedAtMs = 1_000L,
            serverNowMs = 11_000L,
        )
        assertEquals(25_000L, playingFast)

        val clamped = WatchSyncEngine.projectPositionMs(
            positionMs = 55_000L,
            durationMs = 60_000L,
            playing = true,
            playbackRate = 2.0,
            updatedAtMs = 1_000L,
            serverNowMs = 20_000L,
        )
        assertEquals(60_000L, clamped)
    }

    @Test
    fun evaluatesSyncDriftRateAndStateCommands() {
        // In-sync within threshold -> no corrective command
        val inSync = WatchSyncEngine.evaluateSync(
            videoUrl = "https://youtu.be/aqz-KE-bpKQ",
            supportsPlaybackSync = true,
            remotePlaying = true,
            remoteBuffering = false,
            remotePositionMs = 20_000L,
            remoteDurationMs = 120_000L,
            remotePlaybackRate = 1.0,
            remoteRevision = 5L,
            remoteUpdatedAtMs = 10_000L,
            localPositionMs = 22_400L,
            localPlaying = true,
            localRate = 1.0,
            localBuffering = false,
            serverNowMs = 12_000L,
            forceSync = false,
            lastAppliedRevision = 5L,
        )
        assertNull(inSync.command)
        assertEquals(SyncHealth.SYNCED, inSync.health)

        // Drifted beyond threshold -> seek command
        val drifted = WatchSyncEngine.evaluateSync(
            videoUrl = "https://youtu.be/aqz-KE-bpKQ",
            supportsPlaybackSync = true,
            remotePlaying = true,
            remoteBuffering = false,
            remotePositionMs = 20_000L,
            remoteDurationMs = 120_000L,
            remotePlaybackRate = 1.0,
            remoteRevision = 5L,
            remoteUpdatedAtMs = 10_000L,
            localPositionMs = 15_000L,
            localPlaying = true,
            localRate = 1.0,
            localBuffering = false,
            serverNowMs = 12_000L,
            forceSync = false,
            lastAppliedRevision = 5L,
        )
        assertNotNull(drifted.command)
        assertTrue(drifted.command!!.shouldSeek)
        assertEquals(22_000L, drifted.command!!.targetPositionMs)
        assertEquals(SyncHealth.SYNCING, drifted.health)

        // Rate change without big drift -> command without seek
        val rateChange = WatchSyncEngine.evaluateSync(
            videoUrl = "https://youtu.be/aqz-KE-bpKQ",
            supportsPlaybackSync = true,
            remotePlaying = true,
            remoteBuffering = false,
            remotePositionMs = 20_000L,
            remoteDurationMs = 120_000L,
            remotePlaybackRate = 1.5,
            remoteRevision = 6L,
            remoteUpdatedAtMs = 10_000L,
            localPositionMs = 20_000L,
            localPlaying = true,
            localRate = 1.0,
            localBuffering = false,
            serverNowMs = 10_000L,
            forceSync = false,
            lastAppliedRevision = 5L,
        )
        assertNotNull(rateChange.command)
        assertFalse(rateChange.command!!.shouldSeek)
        assertEquals(1.5, rateChange.command!!.playbackRate, 0.001)
    }

    @Test
    fun smoothsClockOffsetAndCalculatesCountdownAndTimestamps() {
        // Local writes never disturb offset
        assertEquals(500L, WatchSyncEngine.updateClockOffset(500L, 10_000L, 8_000L, fromLocalWrite = true))
        // Small noise ignored from 0
        assertEquals(0L, WatchSyncEngine.updateClockOffset(0L, 10_200L, 10_000L, fromLocalWrite = false))
        // Large offset blended conservatively & clamped
        val initial = WatchSyncEngine.updateClockOffset(0L, 14_000L, 10_000L, fromLocalWrite = false)
        assertEquals(2_000L, initial)
        val clamped = WatchSyncEngine.updateClockOffset(0L, 900_000L, 10_000L, fromLocalWrite = false)
        assertEquals(15_000L, clamped)

        val c3 = WatchSyncEngine.countdownRemaining(10_000L, 10_100L)
        assertTrue(c3.active)
        assertEquals(3, c3.remainingSeconds)
        val c1 = WatchSyncEngine.countdownRemaining(10_000L, 12_600L)
        assertTrue(c1.active)
        assertEquals(1, c1.remainingSeconds)
        val done = WatchSyncEngine.countdownRemaining(10_000L, 13_050L)
        assertFalse(done.active)

        assertEquals("00:00", WatchSyncEngine.formatTimestamp(0L))
        assertEquals("05:09", WatchSyncEngine.formatTimestamp(309_000L))
        assertEquals("1:02:03", WatchSyncEngine.formatTimestamp(3_723_000L))
    }
}
