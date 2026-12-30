package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class FlixoraRepository(
    private val db: FirebaseFirestore
) {
    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")
    }

    private fun isCurrentUserAdmin(): Boolean {
        val u = auth.currentUser ?: return false
        return isVerifiedAdminEmail(u.email, u.isEmailVerified)
    }

    private fun logStreamErrorIfActive(uid: String, error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, op, path)
        }
    }

    // --- User Profile Streams ---
    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { error ->
                logStreamErrorIfActive(uid, error, OperationType.GET, "users/$uid")
                throw error
            }

    fun observeAllMembers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "users")
                    throw error
                }
        )
    }

    // --- Atomic Case-Insensitive Username Check & Profile Save ---
    suspend fun isUsernameAvailable(username: String, currentUid: String): Result<Boolean> {
        val lower = username.trim().lowercase(Locale.US)
        if (!Regex("^[a-z0-9._]{3,30}$").matches(lower)) {
            return Result.success(false)
        }
        return try {
            requireUserId()
            val doc = db.collection("usernames").document(lower).get().await()
            val available = !doc.exists() || doc.getString("uid") == currentUid
            Result.success(available)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "usernames/$lower")
            Result.failure(e)
        }
    }

    suspend fun createProfile(
        fullName: String,
        username: String,
        profilePic: String,
        bio: String,
        instagramLink: String,
        telegramLink: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanName = fullName.trim()
        val cleanUser = username.trim()
        val userLower = cleanUser.lowercase(Locale.US)
        val cleanBio = bio.trim()
        val cleanIg = instagramLink.trim()
        val cleanTg = telegramLink.trim()

        if (cleanName.isBlank() || cleanName.length > 80) {
            return Result.failure(IllegalArgumentException("Full name must be 1–80 characters."))
        }
        if (!Regex("^[a-zA-Z0-9._]{3,30}$").matches(cleanUser)) {
            return Result.failure(IllegalArgumentException("Username must be 3–30 chars (letters, numbers, . or _)."))
        }
        if (!isValidHttpUrl(cleanIg) || !isValidHttpUrl(cleanTg)) {
            return Result.failure(IllegalArgumentException("Social links must start with https:// or http://"))
        }
        if (cleanBio.length > 300) {
            return Result.failure(IllegalArgumentException("Bio must be 300 characters or fewer."))
        }

        val role = if (isCurrentUserAdmin()) "admin" else "user"
        return try {
            val claimRef = db.collection("usernames").document(userLower)
            val existingClaim = claimRef.get().await()
            if (existingClaim.exists() && existingClaim.getString("uid") != uid) {
                return Result.failure(IllegalStateException("That @username is already taken. Try another."))
            }

            val batch = db.batch()
            if (!existingClaim.exists()) {
                batch.set(
                    claimRef,
                    mapOf(
                        "uid" to uid,
                        "usernameLower" to userLower,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val userRef = db.collection("users").document(uid)
            val userData = mapOf(
                "uid" to uid,
                "fullName" to cleanName,
                "username" to cleanUser,
                "usernameLower" to userLower,
                "profilePic" to profilePic.trim(),
                "bio" to cleanBio,
                "instagramLink" to cleanIg,
                "telegramLink" to cleanTg,
                "blocked" to false,
                "role" to role,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(userRef, userData)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid")
            val msg = if (e.message?.contains("PERMISSION_DENIED", true) == true) {
                "Username may already be taken or you lack permission."
            } else e.localizedMessage ?: "Failed to create profile."
            Result.failure(Exception(msg, e))
        }
    }

    suspend fun updateProfile(
        existingProfile: UserProfile,
        fullName: String,
        username: String,
        profilePic: String,
        bio: String,
        instagramLink: String,
        telegramLink: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanName = fullName.trim()
        val cleanUser = username.trim()
        val newLower = cleanUser.lowercase(Locale.US)
        val oldLower = existingProfile.usernameLower.ifBlank { existingProfile.username.lowercase(Locale.US) }
        val cleanBio = bio.trim()
        val cleanIg = instagramLink.trim()
        val cleanTg = telegramLink.trim()

        if (cleanName.isBlank() || cleanName.length > 80) {
            return Result.failure(IllegalArgumentException("Full name must be 1–80 characters."))
        }
        if (!Regex("^[a-zA-Z0-9._]{3,30}$").matches(cleanUser)) {
            return Result.failure(IllegalArgumentException("Username must be 3–30 chars (letters, numbers, . or _)."))
        }
        if (!isValidHttpUrl(cleanIg) || !isValidHttpUrl(cleanTg)) {
            return Result.failure(IllegalArgumentException("Social links must start with https:// or http://"))
        }
        if (cleanBio.length > 300) {
            return Result.failure(IllegalArgumentException("Bio must be 300 characters or fewer."))
        }

        return try {
            val batch = db.batch()
            if (newLower != oldLower) {
                val newClaimRef = db.collection("usernames").document(newLower)
                val existingClaim = newClaimRef.get().await()
                if (existingClaim.exists() && existingClaim.getString("uid") != uid) {
                    return Result.failure(IllegalStateException("That @username is already taken."))
                }
                if (!existingClaim.exists()) {
                    batch.set(
                        newClaimRef,
                        mapOf(
                            "uid" to uid,
                            "usernameLower" to newLower,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (oldLower.isNotBlank()) {
                    batch.delete(db.collection("usernames").document(oldLower))
                }
            }
            val userRef = db.collection("users").document(existingProfile.uid.ifBlank { uid })
            batch.update(
                userRef,
                mapOf(
                    "fullName" to cleanName,
                    "username" to cleanUser,
                    "usernameLower" to newLower,
                    "profilePic" to profilePic.trim(),
                    "bio" to cleanBio,
                    "instagramLink" to cleanIg,
                    "telegramLink" to cleanTg,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setMemberBlocked(targetUid: String, blocked: Boolean): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "You do not have permission for this action." }
            db.collection("users").document(targetUid)
                .update(
                    mapOf(
                        "blocked" to blocked,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun updateMemberContentPermissions(
        targetUid: String,
        canUpload: Boolean,
        canEdit: Boolean,
        canDelete: Boolean
    ): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Only the authorized owner can manage member permissions." }
            db.collection("users").document(targetUid)
                .update(
                    mapOf(
                        "canUploadContent" to canUpload,
                        "canEditContent" to canEdit,
                        "canDeleteContent" to canDelete,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    fun observeContentAuditLogs(): Flow<List<ContentAuditLog>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("contentAuditLogs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ContentAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "contentAuditLogs")
                    throw error
                }
        )
    }

    private fun appendAuditLog(
        batch: com.google.firebase.firestore.WriteBatch,
        actorUid: String,
        actorProfile: UserProfile?,
        action: String,
        targetType: String,
        targetId: String,
        targetTitle: String,
        summary: String,
        changes: List<String>
    ) {
        val logRef = db.collection("contentAuditLogs").document()
        val actorRole = if (isCurrentUserAdmin()) "owner" else "editor"
        val cleanName = actorProfile?.fullName?.trim()?.ifBlank { "Member" } ?: "Member"
        val cleanUsername = actorProfile?.username?.trim().orEmpty().take(40)
        val logData = mapOf(
            "actorUid" to actorUid,
            "actorName" to cleanName.take(80),
            "actorUsername" to cleanUsername,
            "actorAvatar" to (actorProfile?.profilePic.orEmpty()),
            "actorRole" to actorRole,
            "action" to action,
            "targetType" to targetType,
            "targetId" to targetId,
            "targetTitle" to targetTitle.ifBlank { "Untitled" }.take(180),
            "summary" to summary.ifBlank { "$action $targetType" }.take(500),
            "changes" to changes.take(20),
            "createdAt" to FieldValue.serverTimestamp()
        )
        batch.set(logRef, logData)
    }

    private fun buildContentDiff(
        previous: MediaContent?,
        title: String,
        type: String,
        posterUrl: String,
        bannerUrl: String,
        description: String,
        releaseYear: Long,
        genre: String,
        duration: String,
        category: String,
        streamUrl: String,
        downloadUrl: String,
        downloadLinks: Map<String, String>,
        featured: Boolean,
        trending: Boolean,
        popular: Boolean
    ): List<String> {
        if (previous == null) {
            val parts = mutableListOf<String>()
            parts.add("Type: ${ContentTypes.displayLabel(type)} • Category: $category")
            if (streamUrl.isNotBlank()) parts.add("Stream URL: added")
            if (downloadLinks.isNotEmpty()) {
                parts.add("Downloads: ${downloadLinks.keys.joinToString(", ")}")
            } else if (downloadUrl.isNotBlank()) {
                parts.add("Download URL: added")
            }
            if (duration.isNotBlank()) parts.add("Duration: $duration")
            return parts
        }
        val diffs = mutableListOf<String>()
        if (previous.title != title) diffs.add("Title: \"${previous.title}\" → \"$title\"")
        if (previous.type != type) diffs.add("Type: ${ContentTypes.displayLabel(previous.type)} → ${ContentTypes.displayLabel(type)}")
        if (previous.category != category) diffs.add("Category: ${previous.category} → $category")
        if (previous.releaseYear != releaseYear) diffs.add("Year: ${previous.releaseYear} → $releaseYear")
        if (previous.genre != genre) diffs.add("Genre: \"${previous.genre}\" → \"$genre\"")
        if (previous.duration != duration) diffs.add("Duration: \"${previous.duration}\" → \"$duration\"")
        if (previous.posterUrl != posterUrl) diffs.add("Poster URL: updated")
        if (previous.bannerUrl != bannerUrl) diffs.add("Banner URL: updated")
        if (previous.streamUrl != streamUrl) diffs.add(if (streamUrl.isBlank()) "Stream URL: removed" else if (previous.streamUrl.isBlank()) "Stream URL: added" else "Stream URL: updated")
        if (previous.downloadUrl != downloadUrl) diffs.add(if (downloadUrl.isBlank()) "Default Download: removed" else if (previous.downloadUrl.isBlank()) "Default Download: added" else "Default Download: updated")
        DownloadQualities.ALL.forEach { q ->
            val oldQ = previous.downloadLinks[q]?.trim().orEmpty()
            val newQ = downloadLinks[q]?.trim().orEmpty()
            if (oldQ != newQ) {
                diffs.add(
                    when {
                        newQ.isBlank() -> "$q Download: removed"
                        oldQ.isBlank() -> "$q Download: added"
                        else -> "$q Download: updated"
                    }
                )
            }
        }
        if (previous.description != description) diffs.add("Description: updated")
        if (previous.featured != featured) diffs.add("Featured: ${if (previous.featured) "Yes" else "No"} → ${if (featured) "Yes" else "No"}")
        if (previous.trending != trending) diffs.add("Trending: ${if (previous.trending) "Yes" else "No"} → ${if (trending) "Yes" else "No"}")
        if (previous.popular != popular) diffs.add("Popular: ${if (previous.popular) "Yes" else "No"} → ${if (popular) "Yes" else "No"}")
        return diffs
    }

    private fun buildEpisodeDiff(
        previous: Episode?,
        seasonNumber: Long,
        episodeNumber: Long,
        episodeTitle: String,
        episodePoster: String,
        episodeDescription: String,
        streamUrl: String,
        downloadUrl: String,
        downloadLinks: Map<String, String>,
        duration: String
    ): List<String> {
        if (previous == null) {
            val parts = mutableListOf("Season $seasonNumber • Episode $episodeNumber")
            if (streamUrl.isNotBlank()) parts.add("Stream URL: added")
            if (downloadLinks.isNotEmpty()) {
                parts.add("Downloads: ${downloadLinks.keys.joinToString(", ")}")
            } else if (downloadUrl.isNotBlank()) {
                parts.add("Download URL: added")
            }
            if (duration.isNotBlank()) parts.add("Duration: $duration")
            return parts
        }
        val diffs = mutableListOf<String>()
        if (previous.seasonNumber != seasonNumber) diffs.add("Season: ${previous.seasonNumber} → $seasonNumber")
        if (previous.episodeNumber != episodeNumber) diffs.add("Episode #: ${previous.episodeNumber} → $episodeNumber")
        if (previous.episodeTitle != episodeTitle) diffs.add("Title: \"${previous.episodeTitle}\" → \"$episodeTitle\"")
        if (previous.duration != duration) diffs.add("Duration: \"${previous.duration}\" → \"$duration\"")
        if (previous.episodePoster != episodePoster) diffs.add("Poster URL: updated")
        if (previous.episodeDescription != episodeDescription) diffs.add("Description: updated")
        if (previous.streamUrl != streamUrl) diffs.add(if (streamUrl.isBlank()) "Stream URL: removed" else if (previous.streamUrl.isBlank()) "Stream URL: added" else "Stream URL: updated")
        if (previous.downloadUrl != downloadUrl) diffs.add(if (downloadUrl.isBlank()) "Default Download: removed" else if (previous.downloadUrl.isBlank()) "Default Download: added" else "Default Download: updated")
        DownloadQualities.ALL.forEach { q ->
            val oldQ = previous.downloadLinks[q]?.trim().orEmpty()
            val newQ = downloadLinks[q]?.trim().orEmpty()
            if (oldQ != newQ) {
                diffs.add(
                    when {
                        newQ.isBlank() -> "$q Download: removed"
                        oldQ.isBlank() -> "$q Download: added"
                        else -> "$q Download: updated"
                    }
                )
            }
        }
        return diffs
    }

    suspend fun deleteMemberAccount(member: UserProfile): Result<Unit> {
        val targetUid = member.uid.ifBlank { member.docId }
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "You do not have permission for this action." }
            val batch = db.batch()
            if (member.usernameLower.isNotBlank()) {
                batch.delete(db.collection("usernames").document(member.usernameLower))
            }
            batch.delete(db.collection("users").document(targetUid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$targetUid")
            Result.failure(e)
        }
    }

    // --- Catalog Content ---
    fun observeContent(): Flow<List<MediaContent>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("content")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MediaContent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "content")
                    throw error
                }
        )
    }

    suspend fun saveContent(
        existingId: String?,
        title: String,
        type: String,
        posterUrl: String,
        bannerUrl: String,
        description: String,
        releaseYear: Long,
        genre: String,
        duration: String,
        category: String,
        streamUrl: String,
        downloadUrl: String,
        downloadLinks: Map<String, String> = emptyMap(),
        featured: Boolean,
        trending: Boolean,
        popular: Boolean,
        actorProfile: UserProfile? = null,
        previousContent: MediaContent? = null
    ): Result<String> {
        val cleanTitle = title.trim()
        val cleanPoster = posterUrl.trim()
        val cleanBanner = bannerUrl.trim()
        val cleanDesc = description.trim()
        val cleanGenre = genre.trim()
        val cleanDuration = duration.trim()
        val cleanStream = streamUrl.trim()
        val cleanDownloadLinks = sanitizeDownloadLinks(downloadLinks)
        val cleanDownload = downloadUrl.trim().ifBlank { cleanDownloadLinks.values.lastOrNull().orEmpty() }
        val cleanCategory = if (category in ContentCategories.ALL) category else ContentCategories.OTHER_CONTENT

        if (cleanTitle.isBlank() || cleanTitle.length > 150) {
            return Result.failure(IllegalArgumentException("Title must be 1–150 characters."))
        }
        if (cleanGenre.isBlank() || cleanGenre.length > 100) {
            return Result.failure(IllegalArgumentException("Genre is required (max 100 chars)."))
        }
        if (releaseYear !in 1900L..2100L) {
            return Result.failure(IllegalArgumentException("Release year must be between 1900 and 2100."))
        }
        val allDownloadUrlsValid = cleanDownloadLinks.values.all { isValidHttpUrl(it) }
        if (!isValidHttpUrl(cleanPoster) || !isValidHttpUrl(cleanBanner) ||
            !isValidHttpUrl(cleanStream) || !isValidHttpUrl(cleanDownload) ||
            !allDownloadUrlsValid
        ) {
            return Result.failure(IllegalArgumentException("All URLs must start with https:// or http:// (or be empty)."))
        }

        return try {
            val uid = requireUserId()
            val isCreate = existingId.isNullOrBlank()
            val hasPerm = isCurrentUserAdmin() || if (isCreate) {
                actorProfile?.canUploadContent == true
            } else {
                actorProfile?.canEditContent == true
            }
            check(hasPerm) { "You do not have permission to ${if (isCreate) "upload" else "edit"} content." }

            val docRef = if (isCreate) {
                db.collection("content").document()
            } else {
                db.collection("content").document(existingId!!)
            }

            val diffLines = buildContentDiff(
                previous = if (isCreate) null else previousContent,
                title = cleanTitle,
                type = type,
                posterUrl = cleanPoster,
                bannerUrl = cleanBanner,
                description = cleanDesc.take(3000),
                releaseYear = releaseYear,
                genre = cleanGenre,
                duration = cleanDuration.take(50),
                category = cleanCategory,
                streamUrl = cleanStream,
                downloadUrl = cleanDownload,
                downloadLinks = cleanDownloadLinks,
                featured = featured,
                trending = trending,
                popular = popular
            )
            val summary = if (isCreate) {
                "Uploaded new ${ContentTypes.displayLabel(type)} in $cleanCategory"
            } else if (diffLines.isEmpty()) {
                "Saved ${ContentTypes.displayLabel(type)} (no field changes)"
            } else {
                "Updated ${diffLines.size} field${if (diffLines.size == 1) "" else "s"}"
            }

            val batch = db.batch()
            if (isCreate) {
                val payload = mapOf(
                    "title" to cleanTitle,
                    "type" to type,
                    "posterUrl" to cleanPoster,
                    "bannerUrl" to cleanBanner,
                    "description" to cleanDesc.take(3000),
                    "releaseYear" to releaseYear,
                    "genre" to cleanGenre,
                    "duration" to cleanDuration.take(50),
                    "category" to cleanCategory,
                    "streamUrl" to cleanStream,
                    "downloadUrl" to cleanDownload,
                    "downloadLinks" to cleanDownloadLinks,
                    "featured" to featured,
                    "trending" to trending,
                    "popular" to popular,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(docRef, payload)
            } else {
                val updates = mapOf(
                    "title" to cleanTitle,
                    "type" to type,
                    "posterUrl" to cleanPoster,
                    "bannerUrl" to cleanBanner,
                    "description" to cleanDesc.take(3000),
                    "releaseYear" to releaseYear,
                    "genre" to cleanGenre,
                    "duration" to cleanDuration.take(50),
                    "category" to cleanCategory,
                    "streamUrl" to cleanStream,
                    "downloadUrl" to cleanDownload,
                    "downloadLinks" to cleanDownloadLinks,
                    "featured" to featured,
                    "trending" to trending,
                    "popular" to popular,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.update(docRef, updates)
            }
            appendAuditLog(
                batch = batch,
                actorUid = uid,
                actorProfile = actorProfile,
                action = if (isCreate) "upload" else "edit",
                targetType = "content",
                targetId = docRef.id,
                targetTitle = cleanTitle,
                summary = summary,
                changes = diffLines
            )
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, "content/${existingId ?: "new"}")
            Result.failure(e)
        }
    }

    suspend fun deleteContent(
        contentId: String,
        targetTitle: String = "",
        actorProfile: UserProfile? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(isCurrentUserAdmin() || actorProfile?.canDeleteContent == true) {
                "You do not have permission to delete content."
            }
            // Clean up child seasons & episodes first in batches
            val seasonsSnap = db.collection("seasons").whereEqualTo("contentId", contentId).get().await()
            val episodesSnap = db.collection("episodes").whereEqualTo("contentId", contentId).get().await()
            val batch = db.batch()
            seasonsSnap.documents.forEach { batch.delete(it.reference) }
            episodesSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(db.collection("content").document(contentId))
            appendAuditLog(
                batch = batch,
                actorUid = uid,
                actorProfile = actorProfile,
                action = "delete",
                targetType = "content",
                targetId = contentId,
                targetTitle = targetTitle.ifBlank { contentId },
                summary = "Deleted title (${seasonsSnap.size()} season${if (seasonsSnap.size() == 1) "" else "s"}, ${episodesSnap.size()} ep${if (episodesSnap.size() == 1) "" else "s"})",
                changes = listOf("Removed title and linked seasons/episodes")
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "content/$contentId")
            Result.failure(e)
        }
    }

    // --- Seasons & Episodes ---
    fun observeAllSeasons(): Flow<List<Season>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("seasons")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Season::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.seasonNumber }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "seasons")
                    throw error
                }
        )
    }

    fun observeAllEpisodes(): Flow<List<Episode>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("episodes")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Episode::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "episodes")
                    throw error
                }
        )
    }

    suspend fun addSeason(
        contentId: String,
        seasonNumber: Long,
        seasonTitle: String = "",
        parentTitle: String = "",
        actorProfile: UserProfile? = null
    ): Result<String> {
        if (seasonNumber !in 1L..200L) {
            return Result.failure(IllegalArgumentException("Season number must be between 1 and 200."))
        }
        return try {
            val uid = requireUserId()
            check(isCurrentUserAdmin() || actorProfile?.canUploadContent == true) {
                "You do not have permission to add seasons."
            }
            val label = seasonTitle.trim().ifBlank { "Season $seasonNumber" }.take(120)
            val docRef = db.collection("seasons").document()
            val batch = db.batch()
            batch.set(
                docRef,
                mapOf(
                    "contentId" to contentId,
                    "seasonNumber" to seasonNumber,
                    "seasonTitle" to label,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            appendAuditLog(
                batch = batch,
                actorUid = uid,
                actorProfile = actorProfile,
                action = "upload",
                targetType = "season",
                targetId = docRef.id,
                targetTitle = if (parentTitle.isNotBlank()) "$parentTitle • $label" else label,
                summary = "Added $label",
                changes = listOf("Season #$seasonNumber created")
            )
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "seasons")
            Result.failure(e)
        }
    }

    suspend fun deleteSeason(
        seasonId: String,
        targetTitle: String = "",
        actorProfile: UserProfile? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(isCurrentUserAdmin() || actorProfile?.canDeleteContent == true) {
                "You do not have permission to delete seasons."
            }
            val epSnap = db.collection("episodes").whereEqualTo("seasonId", seasonId).get().await()
            val batch = db.batch()
            epSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(db.collection("seasons").document(seasonId))
            appendAuditLog(
                batch = batch,
                actorUid = uid,
                actorProfile = actorProfile,
                action = "delete",
                targetType = "season",
                targetId = seasonId,
                targetTitle = targetTitle.ifBlank { "Season" },
                summary = "Deleted season (${epSnap.size()} ep${if (epSnap.size() == 1) "" else "s"})",
                changes = listOf("Removed season and linked episodes")
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "seasons/$seasonId")
            Result.failure(e)
        }
    }

    suspend fun saveEpisode(
        existingId: String?,
        contentId: String,
        seasonId: String,
        seasonNumber: Long,
        episodeNumber: Long,
        episodeTitle: String,
        episodePoster: String,
        episodeDescription: String,
        streamUrl: String,
        downloadUrl: String,
        downloadLinks: Map<String, String> = emptyMap(),
        duration: String,
        parentTitle: String = "",
        actorProfile: UserProfile? = null,
        previousEpisode: Episode? = null
    ): Result<String> {
        val cleanTitle = episodeTitle.trim()
        val cleanStream = streamUrl.trim()
        val cleanDownloadLinks = sanitizeDownloadLinks(downloadLinks)
        val cleanDownload = downloadUrl.trim().ifBlank { cleanDownloadLinks.values.lastOrNull().orEmpty() }
        val cleanPoster = episodePoster.trim()
        val cleanDesc = episodeDescription.trim()
        val cleanDuration = duration.trim()

        if (cleanTitle.isBlank() || cleanTitle.length > 150) {
            return Result.failure(IllegalArgumentException("Episode title must be 1–150 characters."))
        }
        if (seasonNumber !in 1L..200L) {
            return Result.failure(IllegalArgumentException("Season number must be 1–200."))
        }
        if (episodeNumber !in 1L..5000L) {
            return Result.failure(IllegalArgumentException("Episode number must be 1–5000."))
        }
        val allDownloadUrlsValid = cleanDownloadLinks.values.all { isValidHttpUrl(it) }
        if (!isValidHttpUrl(cleanStream) || !isValidHttpUrl(cleanDownload) ||
            !isValidHttpUrl(cleanPoster) || !allDownloadUrlsValid
        ) {
            return Result.failure(IllegalArgumentException("URLs must start with https:// or http:// (or be empty)."))
        }

        return try {
            val uid = requireUserId()
            val isCreate = existingId.isNullOrBlank()
            val hasPerm = isCurrentUserAdmin() || if (isCreate) {
                actorProfile?.canUploadContent == true
            } else {
                actorProfile?.canEditContent == true
            }
            check(hasPerm) { "You do not have permission to ${if (isCreate) "upload" else "edit"} episodes." }

            // Auto-create season doc if user typed a season number with no existing seasonId
            var resolvedSeasonId = seasonId
            if (resolvedSeasonId.isBlank()) {
                val existingSeason = db.collection("seasons")
                    .whereEqualTo("contentId", contentId)
                    .get().await()
                    .documents.firstOrNull { (it.getLong("seasonNumber") ?: 0L) == seasonNumber }
                resolvedSeasonId = existingSeason?.id ?: run {
                    val sRef = db.collection("seasons").document()
                    sRef.set(
                        mapOf(
                            "contentId" to contentId,
                            "seasonNumber" to seasonNumber,
                            "seasonTitle" to "Season $seasonNumber",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    sRef.id
                }
            }

            val docRef = if (isCreate) {
                db.collection("episodes").document()
            } else {
                db.collection("episodes").document(existingId!!)
            }

            val diffLines = buildEpisodeDiff(
                previous = if (isCreate) null else previousEpisode,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = cleanTitle,
                episodePoster = cleanPoster,
                episodeDescription = cleanDesc.take(2000),
                streamUrl = cleanStream,
                downloadUrl = cleanDownload,
                downloadLinks = cleanDownloadLinks,
                duration = cleanDuration.take(50)
            )
            val fullEpTitle = if (parentTitle.isNotBlank()) {
                "$parentTitle • S$seasonNumber E$episodeNumber: $cleanTitle"
            } else {
                "S$seasonNumber E$episodeNumber: $cleanTitle"
            }
            val summary = if (isCreate) {
                "Uploaded episode S$seasonNumber E$episodeNumber"
            } else if (diffLines.isEmpty()) {
                "Saved episode (no field changes)"
            } else {
                "Updated ${diffLines.size} field${if (diffLines.size == 1) "" else "s"}"
            }

            val batch = db.batch()
            if (isCreate) {
                batch.set(
                    docRef,
                    mapOf(
                        "contentId" to contentId,
                        "seasonId" to resolvedSeasonId,
                        "seasonNumber" to seasonNumber,
                        "episodeNumber" to episodeNumber,
                        "episodeTitle" to cleanTitle,
                        "episodePoster" to cleanPoster,
                        "episodeDescription" to cleanDesc.take(2000),
                        "streamUrl" to cleanStream,
                        "downloadUrl" to cleanDownload,
                        "downloadLinks" to cleanDownloadLinks,
                        "duration" to cleanDuration.take(50),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "seasonId" to resolvedSeasonId,
                        "seasonNumber" to seasonNumber,
                        "episodeNumber" to episodeNumber,
                        "episodeTitle" to cleanTitle,
                        "episodePoster" to cleanPoster,
                        "episodeDescription" to cleanDesc.take(2000),
                        "streamUrl" to cleanStream,
                        "downloadUrl" to cleanDownload,
                        "downloadLinks" to cleanDownloadLinks,
                        "duration" to cleanDuration.take(50),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            appendAuditLog(
                batch = batch,
                actorUid = uid,
                actorProfile = actorProfile,
                action = if (isCreate) "upload" else "edit",
                targetType = "episode",
                targetId = docRef.id,
                targetTitle = fullEpTitle,
                summary = summary,
                changes = diffLines
            )
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, "episodes/${existingId ?: "new"}")
            Result.failure(e)
        }
    }

    suspend fun deleteEpisode(
        episodeId: String,
        targetTitle: String = "",
        actorProfile: UserProfile? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(isCurrentUserAdmin() || actorProfile?.canDeleteContent == true) {
                "You do not have permission to delete episodes."
            }
            val batch = db.batch()
            batch.delete(db.collection("episodes").document(episodeId))
            appendAuditLog(
                batch = batch,
                actorUid = uid,
                actorProfile = actorProfile,
                action = "delete",
                targetType = "episode",
                targetId = episodeId,
                targetTitle = targetTitle.ifBlank { episodeId },
                summary = "Deleted episode",
                changes = listOf("Removed episode from catalog")
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "episodes/$episodeId")
            Result.failure(e)
        }
    }

    // --- Social Settings ---
    fun observeSocialSettings(): Flow<SocialSettings> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("settings").document("social")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(SocialSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: SocialSettings()
                    } else SocialSettings()
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, "settings/social")
                    throw error
                }
        )
    }

    suspend fun updateSocialSettings(instagramLink: String, telegramLink: String): Result<Unit> {
        val cleanIg = instagramLink.trim()
        val cleanTg = telegramLink.trim()
        if (!isValidHttpUrl(cleanIg) || !isValidHttpUrl(cleanTg)) {
            return Result.failure(IllegalArgumentException("Links must start with https:// or http:// (or be empty)."))
        }
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "You do not have permission for this action." }
            db.collection("settings").document("social")
                .set(
                    mapOf(
                        "instagramLink" to cleanIg,
                        "telegramLink" to cleanTg,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "settings/social")
            Result.failure(e)
        }
    }

    // --- Watch Progress (Continue Watching) ---
    fun observeWatchProgress(uid: String): Flow<List<WatchProgress>> =
        db.collection("users").document(uid).collection("watchProgress")
            .snapshots()
            .map { snap ->
                snap.toObjects(WatchProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                logStreamErrorIfActive(uid, error, OperationType.LIST, "users/$uid/watchProgress")
                throw error
            }

    suspend fun saveWatchProgress(
        contentId: String,
        title: String,
        posterUrl: String,
        type: String,
        episodeId: String,
        episodeLabel: String,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        return try {
            db.collection("users").document(uid).collection("watchProgress").document(contentId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "title" to title.take(150),
                        "posterUrl" to posterUrl.take(1000),
                        "type" to type,
                        "episodeId" to episodeId.take(128),
                        "episodeLabel" to episodeLabel.take(80),
                        "positionMs" to positionMs.coerceAtLeast(0L),
                        "durationMs" to durationMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/watchProgress/$contentId")
            Result.failure(e)
        }
    }

    // --- Personal Member-to-Member Blocking ---
    fun observeBlockedUsers(uid: String): Flow<List<BlockedUser>> =
        db.collection("users").document(uid).collection("blockedUsers")
            .snapshots()
            .map { snap ->
                snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                logStreamErrorIfActive(uid, error, OperationType.LIST, "users/$uid/blockedUsers")
                throw error
            }

    fun observeIsBlockedByMember(otherUid: String, myUid: String): Flow<Boolean> =
        db.collection("users").document(otherUid).collection("blockedUsers").document(myUid)
            .snapshots()
            .map { snap -> snap.exists() }
            .catch { error ->
                logStreamErrorIfActive(myUid, error, OperationType.GET, "users/$otherUid/blockedUsers/$myUid")
                emit(false)
            }

    suspend fun blockMember(target: UserProfile): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val targetUid = target.uid.ifBlank { target.docId }
        if (targetUid.isBlank() || targetUid == myUid) {
            return Result.failure(IllegalArgumentException("Cannot block this member."))
        }
        return try {
            db.collection("users").document(myUid).collection("blockedUsers").document(targetUid)
                .set(
                    mapOf(
                        "blockedUid" to targetUid,
                        "blockedName" to target.fullName.ifBlank { "Member" }.take(80),
                        "blockedUsername" to target.username.ifBlank { "member" }.take(40),
                        "blockedAvatar" to target.profilePic,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$myUid/blockedUsers/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun unblockMember(targetUid: String): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        return try {
            db.collection("users").document(myUid).collection("blockedUsers").document(targetUid)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$myUid/blockedUsers/$targetUid")
            Result.failure(e)
        }
    }

    // --- 1-to-1 Direct Chats ---
    fun observeDirectChats(uid: String): Flow<List<DirectChat>> =
        db.collection("directChats")
            .whereArrayContains("participants", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DirectChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logStreamErrorIfActive(uid, error, OperationType.LIST, "directChats")
                throw error
            }

    fun observeDirectMessages(myUid: String, otherUid: String): Flow<List<DirectMessage>> {
        val chatId = buildDirectChatId(myUid, otherUid)
        return db.collection("directChats").document(chatId).collection("messages")
            .whereArrayContains("participants", myUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DirectMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                logStreamErrorIfActive(myUid, error, OperationType.LIST, "directChats/$chatId/messages")
                throw error
            }
    }

    suspend fun sendDirectMessage(
        myProfile: UserProfile,
        otherUid: String,
        text: String
    ): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanText = text.trim()
        if (cleanText.isEmpty() || cleanText.length > 1000) {
            return Result.failure(IllegalArgumentException("Message must be 1–1000 characters."))
        }
        if (otherUid.isBlank() || otherUid == myUid) {
            return Result.failure(IllegalArgumentException("Invalid recipient."))
        }
        val chatId = buildDirectChatId(myUid, otherUid)
        val participants = sortedParticipantPair(myUid, otherUid)
        return try {
            val chatRef = db.collection("directChats").document(chatId)
            val existingChat = chatRef.get().await()
            val msgRef = chatRef.collection("messages").document()
            val batch = db.batch()
            if (!existingChat.exists()) {
                batch.set(
                    chatRef,
                    mapOf(
                        "participants" to participants,
                        "lastMessage" to cleanText,
                        "lastSenderId" to myUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    chatRef,
                    mapOf(
                        "lastMessage" to cleanText,
                        "lastSenderId" to myUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chatId,
                    "participants" to participants,
                    "senderId" to myUid,
                    "senderName" to myProfile.fullName.ifBlank { "Member" }.take(80),
                    "senderAvatar" to myProfile.profilePic,
                    "receiverId" to otherUid,
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "directChats/$chatId/messages")
            val msg = if (e.message?.contains("PERMISSION_DENIED", true) == true) {
                "Message could not be sent because one of you has blocked the other."
            } else e.localizedMessage ?: "Failed to send message."
            Result.failure(Exception(msg, e))
        }
    }

    suspend fun deleteDirectMessage(otherUid: String, messageId: String): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val chatId = buildDirectChatId(myUid, otherUid)
        return try {
            db.collection("directChats").document(chatId).collection("messages").document(messageId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "directChats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    // --- Shared Community Group Chat (All members included; Leader = hbpoint9@gmail.com) ---
    fun observeCommunityGroup(): Flow<CommunityGroup> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("communityGroup").document("main")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CommunityGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: CommunityGroup()
                    } else CommunityGroup()
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.GET, "communityGroup/main")
                    throw error
                }
        )
    }

    suspend fun updateCommunityGroup(
        name: String,
        description: String,
        announcement: String
    ): Result<Unit> {
        val cleanName = name.trim().ifBlank { "FLIXORA Community" }.take(80)
        val cleanDesc = description.trim().take(500)
        val cleanAnnouncement = announcement.trim().take(500)
        return try {
            val uid = requireUserId()
            check(isCurrentUserAdmin()) { "Only the Group Leader can update group settings." }
            db.collection("communityGroup").document("main")
                .set(
                    mapOf(
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "announcement" to cleanAnnouncement,
                        "leaderEmail" to ADMIN_EMAIL,
                        "leaderUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "communityGroup/main")
            Result.failure(e)
        }
    }

    fun observeGroupMessages(): Flow<List<GroupMessage>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("communityGroup").document("main").collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(GroupMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    logStreamErrorIfActive(uid, error, OperationType.LIST, "communityGroup/main/messages")
                    throw error
                }
        )
    }

    suspend fun sendGroupMessage(myProfile: UserProfile, text: String): Result<Unit> {
        val myUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanText = text.trim()
        if (cleanText.isEmpty() || cleanText.length > 1000) {
            return Result.failure(IllegalArgumentException("Message must be 1–1000 characters."))
        }
        val senderRole = if (isCurrentUserAdmin()) "admin" else "user"
        return try {
            db.collection("communityGroup").document("main").collection("messages").document()
                .set(
                    mapOf(
                        "senderId" to myUid,
                        "senderName" to myProfile.fullName.ifBlank { "Member" }.take(80),
                        "senderUsername" to myProfile.username.take(40),
                        "senderAvatar" to myProfile.profilePic,
                        "senderRole" to senderRole,
                        "text" to cleanText,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "communityGroup/main/messages")
            Result.failure(e)
        }
    }

    suspend fun deleteGroupMessage(messageId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("communityGroup").document("main").collection("messages").document(messageId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "communityGroup/main/messages/$messageId")
            Result.failure(e)
        }
    }
}
