package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val ADMIN_EMAIL = "hbpoint9@gmail.com"

object ContentCategories {
    const val MOVIES = "Movies"
    const val ANIME = "Anime"
    const val WEB_SERIES = "Web Series"
    const val BOLLYWOOD = "Bollywood"
    const val HOLLYWOOD = "Hollywood"
    const val SOUTH_INDIAN = "South Indian"
    const val KOREAN_SERIES = "Korean Series"
    const val ANIMATED_MOVIES = "Animated Movies"
    const val OTHER_CONTENT = "Other Content"

    val ALL = listOf(
        MOVIES,
        ANIME,
        WEB_SERIES,
        BOLLYWOOD,
        HOLLYWOOD,
        SOUTH_INDIAN,
        KOREAN_SERIES,
        ANIMATED_MOVIES,
        OTHER_CONTENT
    )
}

object ContentTypes {
    const val MOVIE = "movie"
    const val ANIME = "anime"
    const val WEB_SERIES = "web_series"

    fun displayLabel(type: String): String = when (type) {
        ANIME -> "Anime"
        WEB_SERIES -> "Web Series"
        else -> "Movie"
    }
}

object DownloadQualities {
    const val Q360P = "360p"
    const val Q480P = "480p"
    const val Q720P = "720p"
    const val Q1080P = "1080p"
    const val Q4K = "4K"

    val ALL = listOf(Q360P, Q480P, Q720P, Q1080P, Q4K)
}

data class DownloadQualityOption(
    val quality: String,
    val url: String
)

fun sanitizeDownloadLinks(links: Map<String, String>): Map<String, String> {
    val cleaned = LinkedHashMap<String, String>()
    DownloadQualities.ALL.forEach { quality ->
        val url = links[quality]?.trim().orEmpty()
        if (url.isNotBlank()) cleaned[quality] = url
    }
    return cleaned
}

fun resolveDownloadOptions(
    downloadUrl: String,
    downloadLinks: Map<String, String>
): List<DownloadQualityOption> {
    val ordered = DownloadQualities.ALL.mapNotNull { quality ->
        val url = downloadLinks[quality]?.trim().orEmpty()
        if (url.isNotBlank()) DownloadQualityOption(quality, url) else null
    }
    if (ordered.isNotEmpty()) return ordered
    val fallback = downloadUrl.trim()
    return if (fallback.isNotBlank()) {
        listOf(DownloadQualityOption("Standard", fallback))
    } else emptyList()
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val docId: String = "",
    val uid: String = "",
    val fullName: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val profilePic: String = "",
    val bio: String = "",
    val instagramLink: String = "",
    val telegramLink: String = "",
    val blocked: Boolean = false,
    val role: String = "user",
    val canUploadContent: Boolean = false,
    val canEditContent: Boolean = false,
    val canDeleteContent: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @get:Exclude
    val hasContentAccess: Boolean
        get() = canUploadContent || canEditContent || canDeleteContent

    @get:Exclude
    val permissionSummary: String
        get() {
            val perms = mutableListOf<String>()
            if (canUploadContent) perms.add("Upload")
            if (canEditContent) perms.add("Edit")
            if (canDeleteContent) perms.add("Delete")
            return perms.joinToString(" • ")
        }
}

@Keep
@IgnoreExtraProperties
data class MediaContent(
    @DocumentId val contentId: String = "",
    val title: String = "",
    val type: String = ContentTypes.MOVIE,
    val posterUrl: String = "",
    val bannerUrl: String = "",
    val description: String = "",
    val releaseYear: Long = 2025L,
    val genre: String = "",
    val duration: String = "",
    val category: String = ContentCategories.MOVIES,
    val streamUrl: String = "",
    val downloadUrl: String = "",
    val downloadLinks: Map<String, String> = emptyMap(),
    val featured: Boolean = false,
    val trending: Boolean = false,
    val popular: Boolean = false,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Season(
    @DocumentId val seasonId: String = "",
    val contentId: String = "",
    val seasonNumber: Long = 1L,
    val seasonTitle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Episode(
    @DocumentId val episodeId: String = "",
    val contentId: String = "",
    val seasonId: String = "",
    val seasonNumber: Long = 1L,
    val episodeNumber: Long = 1L,
    val episodeTitle: String = "",
    val episodePoster: String = "",
    val episodeDescription: String = "",
    val streamUrl: String = "",
    val downloadUrl: String = "",
    val downloadLinks: Map<String, String> = emptyMap(),
    val duration: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialSettings(
    val instagramLink: String = "",
    val telegramLink: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchProgress(
    @DocumentId val contentId: String = "",
    val userId: String = "",
    val title: String = "",
    val posterUrl: String = "",
    val type: String = ContentTypes.MOVIE,
    val episodeId: String = "",
    val episodeLabel: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DownloadStatus(
    val isDownloading: Boolean = false,
    val progressPercent: Int = 0,
    val isCompleted: Boolean = false,
    val failed: Boolean = false,
    val message: String = ""
)

fun buildDirectChatId(uidA: String, uidB: String): String {
    val pair = listOf(uidA.trim(), uidB.trim()).sorted()
    return "${pair[0]}_${pair[1]}"
}

fun sortedParticipantPair(uidA: String, uidB: String): List<String> =
    listOf(uidA.trim(), uidB.trim()).sorted()

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val docId: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    val blockedUsername: String = "",
    val blockedAvatar: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectChat(
    @DocumentId val chatId: String = "",
    val participants: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectMessage(
    @DocumentId val messageId: String = "",
    val chatId: String = "",
    val participants: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatar: String = "",
    val receiverId: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityGroup(
    val name: String = "FLIXORA Community",
    val description: String = "Official group for every FLIXORA member. Discuss movies, anime & web series!",
    val announcement: String = "Welcome to FLIXORA Community! Be respectful and enjoy.",
    val leaderEmail: String = ADMIN_EMAIL,
    val leaderUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupMessage(
    @DocumentId val messageId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderUsername: String = "",
    val senderAvatar: String = "",
    val senderRole: String = "user",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContentAuditLog(
    @DocumentId val logId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorUsername: String = "",
    val actorAvatar: String = "",
    val actorRole: String = "editor",
    val action: String = "edit",
    val targetType: String = "content",
    val targetId: String = "",
    val targetTitle: String = "",
    val summary: String = "",
    val changes: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)
