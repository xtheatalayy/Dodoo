package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID

class FistigimRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private val secureRandom = SecureRandom()

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Firestore erişimi için Google ile giriş yapılmalıdır.")

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = unwrapFirestoreError(error)
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- Real-time Observations ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Kullanıcı oturumu uyuşmuyor." }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .logFirestoreErrors(uid, OperationType.GET, path),
        )
    }

    fun observeCoupleRoom(coupleId: String): Flow<CoupleRoom?> = flow {
        val uid = requireUserId()
        require(coupleId.isNotBlank()) { "Oda kimliği boş olamaz." }
        val path = "couples/$coupleId"
        emitAll(
            db.collection("couples").document(coupleId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CoupleRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .logFirestoreErrors(uid, OperationType.GET, path),
        )
    }

    fun observeMemberState(coupleId: String, memberUid: String): Flow<MemberState?> = flow {
        val uid = requireUserId()
        require(coupleId.isNotBlank() && memberUid.isNotBlank())
        val path = "couples/$coupleId/members/$memberUid"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("members").document(memberUid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(MemberState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .logFirestoreErrors(uid, OperationType.GET, path),
        )
    }

    fun observeWatchState(coupleId: String): Flow<WatchState?> = flow {
        val uid = requireUserId()
        require(coupleId.isNotBlank())
        val path = "couples/$coupleId/state/watch"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("state").document("watch")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(WatchState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .logFirestoreErrors(uid, OperationType.GET, path),
        )
    }

    fun observeCallState(coupleId: String): Flow<CallState?> = flow {
        val uid = requireUserId()
        require(coupleId.isNotBlank())
        val path = "couples/$coupleId/state/call"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("state").document("call")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CallState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .logFirestoreErrors(uid, OperationType.GET, path),
        )
    }

    fun observeMessages(coupleId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "couples/$coupleId/messages"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("messages")
                .whereArrayContains("memberUids", userId)
                .limit(150)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    fun observeReactions(coupleId: String, userId: String): Flow<List<ReactionBurst>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "couples/$coupleId/reactions"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("reactions")
                .whereArrayContains("memberUids", userId)
                .limit(40)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ReactionBurst::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    fun observeMoodHistory(coupleId: String, userId: String): Flow<List<MoodEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "couples/$coupleId/mood_history"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("mood_history")
                .whereArrayContains("memberUids", userId)
                .limit(40)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MoodEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    fun observeWatchQueue(coupleId: String, userId: String): Flow<List<WatchQueueItem>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "couples/$coupleId/watch_queue"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("watch_queue")
                .whereArrayContains("memberUids", userId)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WatchQueueItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    fun observeIceCandidates(coupleId: String, userId: String): Flow<List<IceCandidateModel>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "couples/$coupleId/ice_candidates"
        emitAll(
            db.collection("couples").document(coupleId)
                .collection("ice_candidates")
                .whereArrayContains("memberUids", userId)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IceCandidateModel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    // --- Mutations (all Result<T>, rethrow CancellationException) ---

    suspend fun createCoupleRoom(
        displayName: String,
        avatarChoice: AvatarChoice,
    ): Result<String> {
        var path = "couples"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(40)
            require(cleanName.isNotEmpty()) { "Lütfen görünecek ismini yaz." }

            val coupleRef = db.collection("couples").document()
            val coupleId = coupleRef.id
            path = coupleRef.path

            val inviteCode = generateUniqueInviteCode()
            val inviteRef = db.collection("invites").document(inviteCode)
            val userRef = db.collection("users").document(uid)
            val memberRef = coupleRef.collection("members").document(uid)
            val watchRef = coupleRef.collection("state").document("watch")
            val callRef = coupleRef.collection("state").document("call")

            val userExists = userRef.get().await().exists()
            val batch = db.batch()

            batch.set(
                coupleRef,
                mapOf(
                    "creatorId" to uid,
                    "roomName" to "Fıstığım",
                    "inviteCode" to inviteCode,
                    "memberUids" to listOf(uid),
                    "memberCount" to 1,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )

            batch.set(
                inviteRef,
                mapOf(
                    "coupleId" to coupleId,
                    "creatorId" to uid,
                    "creatorName" to cleanName,
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )

            batch.set(memberRef, initialMemberPayload(uid, cleanName, avatarChoice))

            batch.set(
                watchRef,
                mapOf(
                    "docType" to "watch",
                    "videoUrl" to "",
                    "videoTitle" to "",
                    "platform" to VideoPlatform.YOUTUBE.key,
                    "playing" to false,
                    "buffering" to false,
                    "positionMs" to 0L,
                    "durationMs" to 0L,
                    "playbackRate" to 1.0,
                    "revision" to 0L,
                    "hostOnlyControl" to false,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )

            batch.set(
                callRef,
                mapOf(
                    "docType" to "call",
                    "callSessionId" to "",
                    "callerId" to "",
                    "status" to "idle",
                    "offerSdp" to "",
                    "answerSdp" to "",
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )

            if (userExists) {
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to cleanName,
                        "avatarChoice" to avatarChoice.key,
                        "coupleId" to coupleId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "avatarChoice" to avatarChoice.key,
                        "coupleId" to coupleId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            batch.commit().await()
            Result.success(coupleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinCoupleByCode(
        rawCode: String,
        displayName: String,
        avatarChoice: AvatarChoice,
    ): Result<String> {
        val code = rawCode.trim().uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }
        var path = "invites/$code"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(40)
            require(cleanName.isNotEmpty()) { "Lütfen görünecek ismini yaz." }
            require(code.length == 8 && code.matches(Regex("^[A-Z0-9]{8}$"))) {
                "Davet kodu 8 harf veya rakamdan oluşmalıdır."
            }

            val inviteRef = db.collection("invites").document(code)
            val inviteSnap = inviteRef.get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Bu davet kodu bulunamadı. Lütfen kodu kontrol et."))
            }
            val status = inviteSnap.getString("status") ?: ""
            val creatorId = inviteSnap.getString("creatorId") ?: ""
            val coupleId = inviteSnap.getString("coupleId") ?: ""
            if (creatorId == uid) {
                return Result.failure(IllegalArgumentException("Kendi oluşturduğun davet koduna katılamazsın."))
            }
            if (status != "open" || coupleId.isBlank()) {
                return Result.failure(IllegalArgumentException("Bu davet kodu daha önce kullanılmış."))
            }

            val coupleRef = db.collection("couples").document(coupleId)
            path = coupleRef.path
            val memberRef = coupleRef.collection("members").document(uid)
            val userRef = db.collection("users").document(uid)
            val userExists = userRef.get().await().exists()

            val batch = db.batch()
            batch.update(
                inviteRef,
                mapOf(
                    "status" to "claimed",
                    "claimedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                coupleRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "memberCount" to 2,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.set(memberRef, initialMemberPayload(uid, cleanName, avatarChoice))
            if (userExists) {
                batch.update(
                    userRef,
                    mapOf(
                        "displayName" to cleanName,
                        "avatarChoice" to avatarChoice.key,
                        "coupleId" to coupleId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            } else {
                batch.set(
                    userRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "avatarChoice" to avatarChoice.key,
                        "coupleId" to coupleId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }

            batch.commit().await()
            Result.success(coupleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveCoupleRoom(room: CoupleRoom): Result<Unit> {
        val path = "couples/${room.id}"
        return try {
            val uid = requireUserId()
            require(room.id.isNotBlank())
            val coupleRef = db.collection("couples").document(room.id)
            val userRef = db.collection("users").document(uid)
            val memberRef = coupleRef.collection("members").document(uid)
            val inviteRef = room.inviteCode.takeIf { it.length == 8 }
                ?.let { db.collection("invites").document(it) }

            val batch = db.batch()
            if (room.memberCount <= 1L || room.memberUids.size <= 1) {
                batch.delete(memberRef)
                if (inviteRef != null) {
                    batch.delete(inviteRef)
                }
                batch.delete(coupleRef)
            } else {
                batch.delete(memberRef)
                batch.update(
                    coupleRef,
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "memberCount" to 1,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                if (inviteRef != null) {
                    batch.update(
                        inviteRef,
                        mapOf(
                            "status" to "open",
                            "claimedBy" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
            batch.update(
                userRef,
                mapOf(
                    "coupleId" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearBrokenCouplePointer(): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "coupleId" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        coupleId: String,
        displayName: String,
        avatarChoice: AvatarChoice,
    ): Result<Unit> {
        val path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(40)
            require(cleanName.isNotEmpty()) { "İsim boş bırakılamaz." }
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "avatarChoice" to avatarChoice.key,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            if (coupleId.isNotBlank()) {
                batch.update(
                    db.collection("couples").document(coupleId).collection("members").document(uid),
                    mapOf(
                        "displayName" to cleanName,
                        "avatarChoice" to avatarChoice.key,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(coupleId: String, online: Boolean, stopLocation: Boolean = false): Result<Unit> {
        val path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank())
            val payload = mutableMapOf<String, Any>(
                "online" to online,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!online) {
                payload["typing"] = false
            }
            if (stopLocation) {
                payload["sharingLocation"] = false
            }
            db.collection("couples").document(coupleId)
                .collection("members").document(uid)
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTyping(coupleId: String, typing: Boolean): Result<Unit> {
        val path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank())
            db.collection("couples").document(coupleId)
                .collection("members").document(uid)
                .update(
                    mapOf(
                        "typing" to typing,
                        "typingUpdatedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMood(
        coupleId: String,
        memberUids: List<String>,
        mood: MoodOption,
        intensity: Int,
        note: String,
    ): Result<Unit> {
        val path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank() && uid in memberUids)
            val safeIntensity = intensity.coerceIn(1, 5)
            val cleanNote = note.trim().take(140)
            val batch = db.batch()
            val memberRef = db.collection("couples").document(coupleId).collection("members").document(uid)
            batch.update(
                memberRef,
                mapOf(
                    "moodKey" to mood.key,
                    "moodIntensity" to safeIntensity,
                    "moodNote" to cleanNote,
                    "moodUpdatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            val historyRef = db.collection("couples").document(coupleId).collection("mood_history").document()
            batch.set(
                historyRef,
                mapOf(
                    "memberUids" to memberUids.distinct().take(2),
                    "senderId" to uid,
                    "moodKey" to mood.key,
                    "intensity" to safeIntensity,
                    "note" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLocation(
        coupleId: String,
        sharing: Boolean,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
    ): Result<Unit> {
        val path = "couples/$coupleId/members"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank())
            val safeLat = latitude.coerceIn(-90.0, 90.0)
            val safeLng = longitude.coerceIn(-180.0, 180.0)
            val safeAcc = accuracyMeters.coerceIn(0.0, 100000.0)
            db.collection("couples").document(coupleId)
                .collection("members").document(uid)
                .update(
                    mapOf(
                        "sharingLocation" to sharing,
                        "latitude" to safeLat,
                        "longitude" to safeLng,
                        "accuracyMeters" to safeAcc,
                        "locationUpdatedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWatchState(
        coupleId: String,
        videoUrl: String,
        videoTitle: String,
        platform: VideoPlatform,
        playing: Boolean,
        positionMs: Long,
        durationMs: Long? = null,
        playbackRate: Double? = null,
        buffering: Boolean? = null,
        hostOnlyControl: Boolean? = null,
        startCountdown: Boolean = false,
        clearCountdown: Boolean = false,
    ): Result<Unit> {
        val path = "couples/$coupleId/state/watch"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank())
            val cleanUrl = videoUrl.trim().take(1000)
            require(cleanUrl.isEmpty() || cleanUrl.startsWith("https://")) {
                "Yalnızca güvenli HTTPS bağlantıları kullanılabilir."
            }
            val cleanTitle = videoTitle.trim().take(160)
            val safePos = positionMs.coerceIn(0L, 86_400_000L)
            val payload = mutableMapOf<String, Any>(
                "videoUrl" to cleanUrl,
                "videoTitle" to cleanTitle,
                "platform" to platform.key,
                "playing" to playing,
                "positionMs" to safePos,
                "revision" to FieldValue.increment(1L),
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (durationMs != null) {
                payload["durationMs"] = durationMs.coerceIn(0L, 86_400_000L)
            }
            if (playbackRate != null) {
                val safeRate = if (playbackRate.isNaN() || playbackRate.isInfinite()) 1.0
                else playbackRate.coerceIn(0.25, 2.0)
                payload["playbackRate"] = safeRate
            }
            if (buffering != null) {
                payload["buffering"] = buffering
            }
            // Only send hostOnlyControl when explicitly toggled (non-creators cannot touch this key)
            if (hostOnlyControl != null) {
                payload["hostOnlyControl"] = hostOnlyControl
            }
            when {
                startCountdown -> payload["countdownStartedAt"] = FieldValue.serverTimestamp()
                clearCountdown -> payload["countdownStartedAt"] = FieldValue.delete()
            }
            db.collection("couples").document(coupleId)
                .collection("state").document("watch")
                .update(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addToWatchQueue(
        coupleId: String,
        memberUids: List<String>,
        videoUrl: String,
        videoTitle: String,
        platform: VideoPlatform,
    ): Result<Unit> {
        val path = "couples/$coupleId/watch_queue"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank() && uid in memberUids)
            val cleanUrl = videoUrl.trim().take(1000)
            require(cleanUrl.startsWith("https://")) {
                "Yalnızca güvenli HTTPS bağlantıları sıraya eklenebilir."
            }
            val cleanTitle = videoTitle.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Video başlığı boş olamaz." }
            db.collection("couples").document(coupleId)
                .collection("watch_queue")
                .document()
                .set(
                    mapOf(
                        "memberUids" to memberUids.distinct().take(2),
                        "addedBy" to uid,
                        "videoUrl" to cleanUrl,
                        "videoTitle" to cleanTitle,
                        "platform" to platform.key,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchQueue(coupleId: String, itemId: String): Result<Unit> {
        val path = "couples/$coupleId/watch_queue/$itemId"
        return try {
            requireUserId()
            require(coupleId.isNotBlank() && itemId.isNotBlank())
            db.collection("couples").document(coupleId)
                .collection("watch_queue").document(itemId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        coupleId: String,
        memberUids: List<String>,
        text: String,
        kind: String = "text",
        moodKey: String = "",
    ): Result<Unit> {
        val path = "couples/$coupleId/messages"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank() && uid in memberUids)
            val cleanText = text.trim().take(1000)
            require(cleanText.isNotEmpty()) { "Mesaj boş olamaz." }
            val safeKind = if (kind in setOf("text", "emotion", "system")) kind else "text"
            val seed = ((secureRandom.nextDouble() * 2.0) - 1.0).coerceIn(-1.0, 1.0)
            db.collection("couples").document(coupleId)
                .collection("messages")
                .document()
                .set(
                    mapOf(
                        "memberUids" to memberUids.distinct().take(2),
                        "senderId" to uid,
                        "text" to cleanText,
                        "kind" to safeKind,
                        "moodKey" to moodKey.take(32),
                        "depthSeed" to seed,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(coupleId: String, messageId: String): Result<Unit> {
        val path = "couples/$coupleId/messages/$messageId"
        return try {
            requireUserId()
            require(coupleId.isNotBlank() && messageId.isNotBlank())
            db.collection("couples").document(coupleId)
                .collection("messages").document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendReaction(
        coupleId: String,
        memberUids: List<String>,
        reaction: ReactionOption,
    ): Result<Unit> {
        val path = "couples/$coupleId/reactions"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank() && uid in memberUids)
            db.collection("couples").document(coupleId)
                .collection("reactions")
                .document()
                .set(
                    mapOf(
                        "memberUids" to memberUids.distinct().take(2),
                        "senderId" to uid,
                        "reactionKey" to reaction.key,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallState(
        coupleId: String,
        callSessionId: String,
        callerId: String,
        status: String,
        offerSdp: String,
        answerSdp: String,
    ): Result<Unit> {
        val path = "couples/$coupleId/state/call"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank())
            require(status in setOf("idle", "ringing", "connected", "ended"))
            db.collection("couples").document(coupleId)
                .collection("state").document("call")
                .update(
                    mapOf(
                        "callSessionId" to callSessionId.take(64),
                        "callerId" to callerId.take(128),
                        "status" to status,
                        "offerSdp" to offerSdp.take(25000),
                        "answerSdp" to answerSdp.take(25000),
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addIceCandidate(
        coupleId: String,
        memberUids: List<String>,
        callSessionId: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String,
    ): Result<Unit> {
        val path = "couples/$coupleId/ice_candidates"
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank() && uid in memberUids)
            db.collection("couples").document(coupleId)
                .collection("ice_candidates")
                .document()
                .set(
                    mapOf(
                        "memberUids" to memberUids.distinct().take(2),
                        "senderId" to uid,
                        "callSessionId" to callSessionId.take(64),
                        "sdpMid" to sdpMid.take(64),
                        "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 16),
                        "candidate" to candidate.take(1000),
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearIceCandidates(
        coupleId: String,
        userId: String,
        sessionId: String? = null,
        excludeSessionId: String? = null,
    ): Result<Unit> {
        val path = "couples/$coupleId/ice_candidates"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val snap = db.collection("couples").document(coupleId)
                .collection("ice_candidates")
                .whereArrayContains("memberUids", userId)
                .limit(100)
                .get()
                .await()
            val toDelete = snap.documents.filter { doc ->
                val docSession = doc.getString("callSessionId").orEmpty()
                when {
                    sessionId != null -> docSession == sessionId
                    excludeSessionId != null -> docSession != excludeSessionId
                    else -> true
                }
            }
            for (chunk in toDelete.chunked(40)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun backfillMemberUidsForCollection(
        coupleId: String,
        collectionName: String,
        docIds: List<String>,
        fullMemberUids: List<String>,
    ): Result<Unit> {
        if (docIds.isEmpty() || fullMemberUids.size != 2) return Result.success(Unit)
        val path = "couples/$coupleId/$collectionName"
        return try {
            requireUserId()
            val batch = db.batch()
            docIds.take(40).forEach { docId ->
                val ref = db.collection("couples").document(coupleId)
                    .collection(collectionName).document(docId)
                batch.update(ref, mapOf("memberUids" to fullMemberUids))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun newCallSessionId(): String = UUID.randomUUID().toString().replace("-", "").take(24)

    private fun initialMemberPayload(
        uid: String,
        displayName: String,
        avatarChoice: AvatarChoice,
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "displayName" to displayName,
        "avatarChoice" to avatarChoice.key,
        "moodKey" to MoodOption.LOVE.key,
        "moodIntensity" to 4,
        "moodNote" to "",
        "sharingLocation" to false,
        "latitude" to 0.0,
        "longitude" to 0.0,
        "accuracyMeters" to 0.0,
        "online" to true,
        "typing" to false,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    private suspend fun generateUniqueInviteCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        repeat(6) {
            val code = buildString(8) {
                repeat(8) {
                    append(alphabet[secureRandom.nextInt(alphabet.length)])
                }
            }
            val available = try {
                !db.collection("invites").document(code).get().await().exists()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (available) return code
        }
        return UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US).take(8)
    }
}
