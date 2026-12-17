package com.example.data

import java.net.URI
import java.net.URLDecoder
import java.util.Locale

data class ParsedVideoUrl(
    val canonicalUrl: String,
    val platform: VideoPlatform,
    val embedId: String? = null,
    val defaultTitle: String,
)

/**
 * Pure-JVM, locale-safe URL parser and validator for multi-platform synchronized watching.
 * Strictly enforces HTTPS and rejects private, loopback, link-local, CGNAT, and unsafe schemes.
 */
object VideoUrlParser {
    val youtubeIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")
    val vimeoIdRegex = Regex("^[0-9]{4,15}$")
    val dailymotionIdRegex = Regex("^[a-zA-Z0-9]{4,12}$")
    private val twitchChannelRegex = Regex("^[a-zA-Z0-9_]{3,25}$")
    private val twitchVideoRegex = Regex("^[0-9]{5,15}$")
    private val twitchClipRegex = Regex("^[a-zA-Z0-9_-]{5,120}$")

    private val reservedTwitchRoutes = setOf(
        "directory", "downloads", "jobs", "p", "settings", "subscriptions",
        "inventory", "wallet", "drops", "search", "videos", "following",
        "browse", "turbo", "login", "signup", "activate", "moderator",
        "popout", "embed", "u", "prime", "store", "creatorcamp",
    )

    private val directMediaExtensions = setOf(".mp4", ".webm", ".ogg", ".ogv", ".m4v", ".m3u8")

    private val blockedHosts = setOf("localhost", "127.0.0.1", "0.0.0.0", "::1", "169.254.169.254")

    fun parseAndValidate(rawInput: String): ParsedVideoUrl? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || trimmed.length > 980) return null
        if (trimmed.any { it.isISOControl() }) return null

        val normalized = when {
            trimmed.startsWith("https://", ignoreCase = true) -> "https://${trimmed.substring(8)}"
            trimmed.startsWith("http://", ignoreCase = true) -> return null
            trimmed.contains("://") -> return null
            trimmed.startsWith("javascript:", ignoreCase = true) -> return null
            trimmed.startsWith("data:", ignoreCase = true) -> return null
            trimmed.startsWith("file:", ignoreCase = true) -> return null
            trimmed.startsWith("content:", ignoreCase = true) -> return null
            trimmed.startsWith("blob:", ignoreCase = true) -> return null
            trimmed.startsWith("intent:", ignoreCase = true) -> return null
            else -> "https://$trimmed"
        }

        val parsed = try {
            URI(normalized)
        } catch (_: Exception) {
            return null
        }

        if (!"https".equals(parsed.scheme, ignoreCase = true)) return null
        if (parsed.rawUserInfo != null) return null
        val host = parsed.host?.lowercase(Locale.US) ?: return null
        if (isPrivateOrBlockedHost(host)) return null

        val rawPath = parsed.rawPath.orEmpty()
        val pathSegments = rawPath.split('/')
            .filter { it.isNotEmpty() }
            .map { decodeComponent(it) }
        val queryParams = parseQueryParams(parsed.rawQuery)

        // YouTube
        if (host == "youtu.be" || host.endsWith(".youtu.be") ||
            host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")
        ) {
            val videoId = extractYouTubeId(host, queryParams, pathSegments)
            if (videoId != null) {
                return ParsedVideoUrl(
                    canonicalUrl = "https://www.youtube.com/watch?v=$videoId",
                    platform = VideoPlatform.YOUTUBE,
                    embedId = videoId,
                    defaultTitle = "YouTube Videosu",
                )
            }
            return ParsedVideoUrl(
                canonicalUrl = normalized,
                platform = VideoPlatform.WEB,
                defaultTitle = "YouTube",
            )
        }

        // Vimeo
        if (host == "vimeo.com" || host.endsWith(".vimeo.com")) {
            val candidate = pathSegments.lastOrNull { vimeoIdRegex.matches(it) }
            if (candidate != null) {
                return ParsedVideoUrl(
                    canonicalUrl = "https://vimeo.com/$candidate",
                    platform = VideoPlatform.VIMEO,
                    embedId = candidate,
                    defaultTitle = "Vimeo Videosu",
                )
            }
        }

        // Dailymotion
        if (host == "dailymotion.com" || host.endsWith(".dailymotion.com") || host == "dai.ly") {
            val rawId = when {
                host == "dai.ly" -> pathSegments.firstOrNull()
                pathSegments.size >= 2 && pathSegments[0].equals("video", ignoreCase = true) -> pathSegments[1]
                pathSegments.size >= 3 && pathSegments[0].equals("embed", ignoreCase = true) &&
                    pathSegments[1].equals("video", ignoreCase = true) -> pathSegments[2]
                else -> queryParams["video"]
            }
            val cleanId = rawId?.substringBefore('_')
            if (cleanId != null && dailymotionIdRegex.matches(cleanId)) {
                return ParsedVideoUrl(
                    canonicalUrl = "https://www.dailymotion.com/video/$cleanId",
                    platform = VideoPlatform.DAILYMOTION,
                    embedId = cleanId,
                    defaultTitle = "Dailymotion Videosu",
                )
            }
        }

        // Twitch (clips, VODs, live channels)
        if (host == "clips.twitch.tv") {
            val slug = pathSegments.firstOrNull()
            if (slug != null && twitchClipRegex.matches(slug)) {
                return ParsedVideoUrl(
                    canonicalUrl = "https://clips.twitch.tv/$slug",
                    platform = VideoPlatform.TWITCH,
                    embedId = "clip:$slug",
                    defaultTitle = "Twitch Klibi",
                )
            }
        } else if (host == "twitch.tv" || host.endsWith(".twitch.tv")) {
            val first = pathSegments.getOrNull(0)
            val second = pathSegments.getOrNull(1)
            val third = pathSegments.getOrNull(2)
            when {
                first.equals("videos", ignoreCase = true) && second != null && twitchVideoRegex.matches(second) -> {
                    return ParsedVideoUrl(
                        canonicalUrl = "https://www.twitch.tv/videos/$second",
                        platform = VideoPlatform.TWITCH,
                        embedId = "video:$second",
                        defaultTitle = "Twitch Yayını",
                    )
                }
                first != null && second.equals("clip", ignoreCase = true) &&
                    third != null && twitchClipRegex.matches(third) -> {
                    return ParsedVideoUrl(
                        canonicalUrl = "https://clips.twitch.tv/$third",
                        platform = VideoPlatform.TWITCH,
                        embedId = "clip:$third",
                        defaultTitle = "Twitch Klibi",
                    )
                }
                first != null && pathSegments.size == 1 &&
                    twitchChannelRegex.matches(first) &&
                    first.lowercase(Locale.US) !in reservedTwitchRoutes -> {
                    val lower = first.lowercase(Locale.US)
                    return ParsedVideoUrl(
                        canonicalUrl = "https://www.twitch.tv/$lower",
                        platform = VideoPlatform.TWITCH,
                        embedId = "channel:$lower",
                        defaultTitle = "Twitch · $first",
                    )
                }
            }
        }

        // Direct HTTPS media files (MP4, WebM, OGG, M4V, HLS m3u8)
        val lowerPath = rawPath.lowercase(Locale.US)
        if (directMediaExtensions.any { lowerPath.endsWith(it) }) {
            val fileName = pathSegments.lastOrNull().orEmpty()
                .substringBeforeLast('.')
                .replace(Regex("[_\\-+]+"), " ")
                .trim()
                .take(60)
            return ParsedVideoUrl(
                canonicalUrl = normalized,
                platform = VideoPlatform.DIRECT,
                embedId = null,
                defaultTitle = fileName.ifBlank { "Doğrudan Video" },
            )
        }

        return ParsedVideoUrl(
            canonicalUrl = normalized,
            platform = VideoPlatform.WEB,
            defaultTitle = host.removePrefix("www.").removePrefix("m.")
                .replaceFirstChar { it.titlecase(Locale.US) },
        )
    }

    fun isSafeWebNavigation(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return false
        }
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        return !isPrivateOrBlockedHost(host)
    }

    fun extractYouTubeIdFromUrl(url: String): String? =
        parseAndValidate(url)?.takeIf { it.platform == VideoPlatform.YOUTUBE }?.embedId

    /**
     * Detects a launchable video/stream URL when the user browses a platform's mobile site.
     */
    fun extractSyncableVideoFromUrl(url: String): ParsedVideoUrl? =
        parseAndValidate(url)?.takeIf { it.platform.supportsPlaybackSync || it.platform == VideoPlatform.TWITCH }

    fun originFor(url: String): String? {
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return null
        }
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        val host = uri.host?.lowercase(Locale.US) ?: return null
        if (isPrivateOrBlockedHost(host)) return null
        val portSuffix = if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""
        return "https://$host$portSuffix"
    }

    fun embedUrlFor(parsed: ParsedVideoUrl): String = when (parsed.platform) {
        VideoPlatform.YOUTUBE -> "https://www.youtube.com/embed/${parsed.embedId}?enablejsapi=1&playsinline=1&rel=0"
        VideoPlatform.VIMEO -> "https://player.vimeo.com/video/${parsed.embedId}?dnt=1"
        VideoPlatform.DAILYMOTION -> "https://geo.dailymotion.com/player.html?video=${parsed.embedId}"
        VideoPlatform.TWITCH -> twitchEmbedUrl(parsed)
        VideoPlatform.DIRECT -> parsed.canonicalUrl
        VideoPlatform.WEB -> parsed.canonicalUrl
    }

    private fun twitchEmbedUrl(parsed: ParsedVideoUrl): String {
        val id = parsed.embedId ?: return parsed.canonicalUrl
        return when {
            id.startsWith("channel:") -> {
                val ch = id.removePrefix("channel:")
                "https://player.twitch.tv/?channel=$ch&parent=www.twitch.tv&muted=false"
            }
            id.startsWith("video:") -> {
                val vid = id.removePrefix("video:")
                "https://player.twitch.tv/?video=$vid&parent=www.twitch.tv&muted=false"
            }
            id.startsWith("clip:") -> {
                val slug = id.removePrefix("clip:")
                "https://clips.twitch.tv/embed?clip=$slug&parent=www.twitch.tv"
            }
            else -> parsed.canonicalUrl
        }
    }

    private fun extractYouTubeId(
        host: String,
        queryParams: Map<String, String>,
        segments: List<String>,
    ): String? {
        val raw = when {
            host == "youtu.be" || host.endsWith(".youtu.be") -> segments.firstOrNull()
            segments.firstOrNull().equals("watch", ignoreCase = true) -> queryParams["v"]
            segments.size >= 2 && segments[0].lowercase(Locale.US) in setOf("embed", "shorts", "live", "v") -> segments[1]
            else -> queryParams["v"]
        }
        return raw?.takeIf { youtubeIdRegex.matches(it) }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eqIdx = pair.indexOf('=')
            val rawKey = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            val rawVal = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
            val key = decodeComponent(rawKey)
            if (key.isNotEmpty() && !result.containsKey(key)) {
                result[key] = decodeComponent(rawVal)
            }
        }
        return result
    }

    private fun decodeComponent(raw: String): String = try {
        URLDecoder.decode(raw, "UTF-8")
    } catch (_: Exception) {
        raw
    }

    private fun isPrivateOrBlockedHost(host: String): Boolean {
        val clean = host.trim().removePrefix("[").removeSuffix("]")
        if (clean.isEmpty() || clean in blockedHosts || clean.endsWith(".local") || clean.endsWith(".internal")) return true
        if (clean.startsWith("10.") || clean.startsWith("192.168.") || clean.startsWith("127.") ||
            clean.startsWith("169.254.") || clean.startsWith("0.")
        ) {
            return true
        }
        if (clean.contains(':')) {
            return clean.startsWith("fe80:") ||
                clean.startsWith("fc") ||
                clean.startsWith("fd") ||
                clean.startsWith("::ffff:") ||
                clean == "::" ||
                clean == "::1"
        }
        if (clean.startsWith("172.")) {
            val second = clean.removePrefix("172.").substringBefore('.').toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        if (clean.startsWith("100.")) {
            val second = clean.removePrefix("100.").substringBefore('.').toIntOrNull()
            if (second != null && second in 64..127) return true
        }
        return !clean.contains('.')
    }
}
