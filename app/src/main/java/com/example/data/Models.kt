package com.example.data

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MainTab(val route: String) {
    WATCH("watch"),
    CHAT("chat"),
    MOOD("mood"),
    LOCATION("location"),
}

enum class AvatarChoice(val key: String, @DrawableRes val drawableRes: Int) {
    PARTNER_A("partner_a", R.drawable.avatar_partner_a),
    PARTNER_B("partner_b", R.drawable.avatar_partner_b),
    COUPLE("couple", R.drawable.couple_banner);

    companion object {
        fun fromKey(raw: String?): AvatarChoice =
            entries.firstOrNull { it.key == raw } ?: PARTNER_A
    }
}

enum class MoodOption(val key: String, val label: String, val shortHint: String) {
    LOVE("asik", "Aşık", "Kalbim seninle"),
    MISS("ozledim", "Özledim", "Yanımda olsan keşke"),
    HAPPY("mutlu", "Mutlu", "Keyfim yerinde"),
    CALM("huzurlu", "Huzurlu", "Sakin ve rahat"),
    EXCITED("heyecanli", "Heyecanlı", "İçim kıpır kıpır"),
    HUG("sarilmak", "Sarılmak", "Sıkıca sarıl bana"),
    MOVIE("film_modu", "Film Modu", "Birlikte izleyelim"),
    TIRED("yorgun", "Yorgun", "Biraz dinleniyorum"),
    SAD("uzgun", "Üzgün", "Moralim düşük"),
    ANGRY("kizgin", "Kırgın", "Konuşalım mı");

    companion object {
        fun fromKey(raw: String?): MoodOption =
            entries.firstOrNull { it.key == raw } ?: LOVE
    }
}

enum class ReactionOption(val key: String, val label: String, val burstMessage: String) {
    HEART("heart", "Kalp", "sana kalp gönderdi"),
    HUG("hug", "Sarıl", "sana sıkıca sarıldı"),
    KISS("kiss", "Öpücük", "sana öpücük yolladı"),
    MISS("miss", "Özledim", "seni çok özledi"),
    LAUGH("laugh", "Gülümse", "seni görünce gülümsedi"),
    MOVIE("movie", "Film", "hadi birlikte izleyelim diyor");

    companion object {
        fun fromKey(raw: String?): ReactionOption =
            entries.firstOrNull { it.key == raw } ?: HEART
    }
}

enum class VideoPlatform(
    val key: String,
    val label: String,
    val supportsPlaybackSync: Boolean,
) {
    YOUTUBE("youtube", "YouTube", true),
    VIMEO("vimeo", "Vimeo", true),
    DAILYMOTION("dailymotion", "Dailymotion", true),
    TWITCH("twitch", "Twitch", false),
    DIRECT("direct", "Doğrudan Video", true),
    WEB("web", "Web / Diğer", false);

    companion object {
        fun fromKey(raw: String?): VideoPlatform =
            entries.firstOrNull { it.key == raw } ?: YOUTUBE
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarChoice: String = AvatarChoice.PARTNER_A.key,
    val coupleId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CoupleRoom(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val roomName: String = "Fıstığım",
    val inviteCode: String = "",
    val memberUids: List<String> = emptyList(),
    val memberCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun partnerUidFor(myUid: String): String? = memberUids.firstOrNull { it != myUid }
}

@Keep
@IgnoreExtraProperties
data class MemberState(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarChoice: String = AvatarChoice.PARTNER_A.key,
    val moodKey: String = MoodOption.LOVE.key,
    val moodIntensity: Long = 4L,
    val moodNote: String = "",
    @ServerTimestamp val moodUpdatedAt: Timestamp? = null,
    val sharingLocation: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    @ServerTimestamp val locationUpdatedAt: Timestamp? = null,
    val online: Boolean = false,
    val typing: Boolean = false,
    @ServerTimestamp val typingUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WatchState(
    @DocumentId val id: String = "",
    val docType: String = "watch",
    val videoUrl: String = "",
    val videoTitle: String = "",
    val platform: String = VideoPlatform.YOUTUBE.key,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackRate: Double = 1.0,
    val revision: Long = 0L,
    val hostOnlyControl: Boolean = false,
    @ServerTimestamp val countdownStartedAt: Timestamp? = null,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WatchQueueItem(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val addedBy: String = "",
    val videoUrl: String = "",
    val videoTitle: String = "",
    val platform: String = VideoPlatform.YOUTUBE.key,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CallState(
    @DocumentId val id: String = "",
    val docType: String = "call",
    val callSessionId: String = "",
    val callerId: String = "",
    val status: String = "idle",
    val offerSdp: String = "",
    val answerSdp: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val text: String = "",
    val kind: String = "text",
    val moodKey: String = "",
    val depthSeed: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReactionBurst(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val reactionKey: String = ReactionOption.HEART.key,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MoodEntry(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val moodKey: String = MoodOption.LOVE.key,
    val intensity: Long = 4L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class IceCandidateModel(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val callSessionId: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class ActiveBurstBanner(
    val id: String,
    val reaction: ReactionOption,
    val senderName: String,
    val fromMe: Boolean,
)

data class QuickVideoPick(
    val title: String,
    val subtitle: String,
    val url: String,
    val platform: VideoPlatform,
)

val CuratedVideoPicks = listOf(
    QuickVideoPick(
        title = "YouTube'da Göz At",
        subtitle = "Video seç, otomatik senkronize başlat",
        url = "https://m.youtube.com",
        platform = VideoPlatform.WEB,
    ),
    QuickVideoPick(
        title = "Big Buck Bunny (4K Kısa Film)",
        subtitle = "Blender Açık Film · YouTube · Tam Senkron",
        url = "https://www.youtube.com/watch?v=aqz-KE-bpKQ",
        platform = VideoPlatform.YOUTUBE,
    ),
    QuickVideoPick(
        title = "Sintel (Animasyon Kısa Film)",
        subtitle = "Blender Açık Film · YouTube · Tam Senkron",
        url = "https://www.youtube.com/watch?v=eRsGyueVLvQ",
        platform = VideoPlatform.YOUTUBE,
    ),
    QuickVideoPick(
        title = "Vimeo Örnek Kısa Film",
        subtitle = "Staff Pick · Vimeo · Tam Senkron",
        url = "https://vimeo.com/1084537",
        platform = VideoPlatform.VIMEO,
    ),
    QuickVideoPick(
        title = "Tears of Steel (Bilim Kurgu)",
        subtitle = "Blender Açık Film · Doğrudan MP4 · Tam Senkron",
        url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
        platform = VideoPlatform.DIRECT,
    ),
    QuickVideoPick(
        title = "Dailymotion'da Göz At",
        subtitle = "Video seç, birlikte izle",
        url = "https://www.dailymotion.com",
        platform = VideoPlatform.WEB,
    ),
)
