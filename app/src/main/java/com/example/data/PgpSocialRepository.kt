package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.AgeBracket
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.CreatorEarningEvent
import com.example.model.CreatorPublicProfile
import com.example.model.FollowConnection
import com.example.model.PayoutProvider
import com.example.model.PayoutRequest
import com.example.model.PostStatus
import com.example.model.SocialPost
import com.example.model.UserBlock
import com.example.model.UserPrivateProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class PgpSocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun deterministicChatId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    private fun <T> Flow<T>.handleFirestoreStreamErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- 1. USER PROFILE & VERIFICATION ---

    fun observePrivateProfile(userId: String): Flow<UserPrivateProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile stream." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserPrivateProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleFirestoreStreamErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun saveVerifiedProfile(
        displayName: String,
        handle: String,
        phoneE164: String,
        city: String,
        omangLast4: String,
        ageBracket: AgeBracket,
        guardianConsent: Boolean,
        guardianPhone: String?,
        dataProtectionConsent: Boolean,
        yellowBadge: Boolean,
        faceSignatureSummary: String,
        avatarBase64: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val userPath = "users/$uid"
        val creatorPath = "creators/$uid"
        return try {
            require(displayName.trim().length in 2..50) { "Name must be 2–50 characters." }
            require(handle.trim().length in 2..32) { "Handle must be 2–32 characters." }
            require(Regex("^\\+267[0-9]{7,8}$").matches(phoneE164.trim())) {
                "Enter a valid Botswana +267 number."
            }
            require(Regex("^[0-9]{4}$").matches(omangLast4.trim())) {
                "Enter the last 4 digits of your Omang ID."
            }
            require(dataProtectionConsent) { "Botswana Data Protection consent is required." }
            if (ageBracket == AgeBracket.AGE_16_17) {
                require(guardianConsent) { "Guardian consent is required for ages 16–17." }
            }

            val existingUserSnap = db.collection("users").document(uid).get().await()
            val existingCreatorSnap = db.collection("creators").document(uid).get().await()

            val batch = db.batch()
            val safeAvatar = avatarBase64?.takeIf { it.length <= 280_000 }
            val safeGuardianPhone = guardianPhone?.trim()?.takeIf { it.isNotBlank() }
            val safeCity = city.trim().let { if (it.length < 2) "Gaborone" else it.take(40) }

            if (!existingUserSnap.exists()) {
                val userMap = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "phoneE164" to phoneE164.trim(),
                    "city" to safeCity,
                    "omangLast4" to omangLast4.trim(),
                    "ageBracket" to ageBracket.name,
                    "guardianConsent" to guardianConsent,
                    "guardianPhone" to safeGuardianPhone,
                    "dataProtectionConsent" to dataProtectionConsent,
                    "yellowBadge" to yellowBadge,
                    "faceSignatureSummary" to faceSignatureSummary.take(550),
                    "avatarBase64" to safeAvatar,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(db.collection("users").document(uid), userMap)
            } else {
                val updateMap = mapOf(
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "phoneE164" to phoneE164.trim(),
                    "city" to safeCity,
                    "omangLast4" to omangLast4.trim(),
                    "ageBracket" to ageBracket.name,
                    "guardianConsent" to guardianConsent,
                    "guardianPhone" to safeGuardianPhone,
                    "dataProtectionConsent" to dataProtectionConsent,
                    "yellowBadge" to yellowBadge,
                    "faceSignatureSummary" to faceSignatureSummary.take(550),
                    "avatarBase64" to safeAvatar,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(db.collection("users").document(uid), updateMap)
            }

            if (!existingCreatorSnap.exists()) {
                val creatorMap = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "city" to safeCity,
                    "yellowBadge" to yellowBadge,
                    "discoverable" to true,
                    "avatarBase64" to safeAvatar,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(db.collection("creators").document(uid), creatorMap)
            } else {
                val creatorUpdate = mapOf(
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "city" to safeCity,
                    "yellowBadge" to yellowBadge,
                    "discoverable" to true,
                    "avatarBase64" to safeAvatar,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(db.collection("creators").document(uid), creatorUpdate)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$userPath | $creatorPath")
            Result.failure(e)
        }
    }

    // --- 2. EQUAL-OPPORTUNITY DISCOVERY FEED & POSTS ---

    fun observePublishedPosts(): Flow<List<SocialPost>> = flow {
        val uid = requireUserId()
        val path = "posts"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", PostStatus.PUBLISHED.name)
                .whereEqualTo("moderationPassed", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun publishVerifiedPost(
        profile: UserPrivateProfile,
        caption: String,
        mediaType: String,
        groupVideoRuleEnabled: Boolean,
        faceMatchScore: Int,
        faceMatchNote: String,
        mediaFrameBase64: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("posts").document()
        return try {
            require(profile.yellowBadge) { "Yellow PGP Badge verification is required to publish." }
            require(caption.trim().length in 1..400) { "Caption must be 1–400 characters." }
            require(mediaFrameBase64.length in 10..440_000) { "Captured image payload out of size bounds." }

            val payload = mapOf(
                "creatorId" to uid,
                "creatorName" to profile.displayName,
                "creatorHandle" to profile.handle,
                "creatorBadge" to profile.yellowBadge,
                "creatorAvatarBase64" to profile.avatarBase64?.takeIf { it.length <= 280_000 },
                "city" to profile.city,
                "caption" to caption.trim(),
                "mediaType" to mediaType,
                "groupVideoRuleEnabled" to groupVideoRuleEnabled,
                "faceMatchScore" to faceMatchScore.coerceIn(0, 100),
                "faceMatchNote" to faceMatchNote.take(280).ifBlank { "Verified live camera capture" },
                "moderationPassed" to true,
                "status" to PostStatus.PUBLISHED.name,
                "mediaFrameBase64" to mediaFrameBase64,
                "viewCount" to 0,
                "baselineTarget" to 100,
                "verifiedLikeCount" to 0,
                "roundRobinSeed" to (System.currentTimeMillis() % 1000).toInt(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordFeedImpression(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.collection("posts").document(postId).update(
                mapOf(
                    "viewCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PgpRepo", "Impression update skipped for $postId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun hideOwnPost(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.collection("posts").document(postId).update(
                mapOf(
                    "status" to PostStatus.HIDDEN.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 3. VERIFIED LIKES & ANTI-FARM EARNINGS LEDGER ---

    suspend fun likePostWithAntiFarm(
        post: SocialPost,
        likerProfile: UserPrivateProfile
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!likerProfile.yellowBadge) {
            return Result.failure(IllegalStateException("Only Yellow-Badged verified accounts can cast paid likes."))
        }
        val likeDocRef = db.collection("posts").document(post.id).collection("likes").document(uid)
        return try {
            val existingLike = likeDocRef.get().await()
            if (existingLike.exists()) {
                return Result.success(false)
            }

            val dateKey = todayKey()
            var creditedPula = false
            val batch = db.batch()
            batch.set(
                likeDocRef,
                mapOf(
                    "postId" to post.id,
                    "likerId" to uid,
                    "creatorId" to post.creatorId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("posts").document(post.id),
                mapOf(
                    "verifiedLikeCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Anti-farm protection: cannot earn from liking own post, and max 2 paid likes per liker-creator pair/day
            if (post.creatorId != uid) {
                val existingEvents = db.collection("creatorEarningEvents")
                    .whereEqualTo("likerId", uid)
                    .whereEqualTo("creatorId", post.creatorId)
                    .whereEqualTo("dateKey", dateKey)
                    .get()
                    .await()
                val usedIndices = existingEvents.documents.mapNotNull {
                    it.getLong("pairIndex")?.toInt()
                }.toSet()
                val targetPairIndex = when {
                    1 !in usedIndices -> 1
                    2 !in usedIndices -> 2
                    else -> null
                }
                if (targetPairIndex != null) {
                    val eventId = "${dateKey}_${post.creatorId}_${uid}_$targetPairIndex"
                    batch.set(
                        db.collection("creatorEarningEvents").document(eventId),
                        mapOf(
                            "creatorId" to post.creatorId,
                            "likerId" to uid,
                            "postId" to post.id,
                            "dateKey" to dateKey,
                            "pairIndex" to targetPairIndex,
                            "amountThebe" to 10,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    creditedPula = true
                }
            }

            batch.commit().await()
            Result.success(creditedPula)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, likeDocRef.path)
            Result.failure(e)
        }
    }

    fun observeCreatorEarnings(creatorId: String): Flow<List<CreatorEarningEvent>> = flow {
        val uid = requireUserId()
        check(uid == creatorId) { "Refusing cross-user earnings stream." }
        val path = "creatorEarningEvents"
        emitAll(
            db.collection(path)
                .whereEqualTo("creatorId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CreatorEarningEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observePayoutRequests(userId: String): Flow<List<PayoutRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user payout stream." }
        val path = "users/$uid/payoutRequests"
        emitAll(
            db.collection("users").document(uid).collection("payoutRequests")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun submitPayoutRequest(
        profile: UserPrivateProfile,
        provider: PayoutProvider,
        destinationPhone: String,
        amountThebe: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reqRef = db.collection("users").document(uid).collection("payoutRequests").document()
        return try {
            require(profile.yellowBadge) { "Yellow PGP Badge verification required for payouts." }
            require(amountThebe >= 2000) { "Minimum withdrawal is P20.00." }
            require(amountThebe <= 100_000) { "Request exceeds single-transfer limit." }
            require(Regex("^\\+267[0-9]{7,8}$").matches(destinationPhone.trim())) {
                "Enter a valid Botswana +267 mobile money number."
            }
            val guardianApproved = if (profile.ageBracket == AgeBracket.AGE_16_17.name) {
                profile.guardianConsent
            } else true
            require(guardianApproved) { "Guardian-linked payout consent is required for ages 16–17." }

            reqRef.set(
                mapOf(
                    "userId" to uid,
                    "provider" to provider.name,
                    "destinationPhone" to destinationPhone.trim(),
                    "amountThebe" to amountThebe,
                    "guardianApproved" to guardianApproved,
                    "status" to "PENDING_SETTLEMENT",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, reqRef.path)
            Result.failure(e)
        }
    }

    // --- 4. PERMANENT FOLLOW + INSTANT ICEBREAKER CHAT ---

    fun observeMyFollows(userId: String): Flow<List<FollowConnection>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user follows stream." }
        val path = "follows"
        emitAll(
            db.collection(path)
                .whereEqualTo("followerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FollowConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun permanentFollowWithIcebreaker(
        myProfile: UserPrivateProfile,
        targetId: String,
        targetName: String,
        targetHandle: String,
        targetBadge: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid == targetId) return Result.failure(IllegalArgumentException("Cannot follow yourself."))
        val followId = "${uid}_$targetId"
        val chatId = deterministicChatId(uid, targetId)

        return try {
            val existingFollows = db.collection("follows")
                .whereEqualTo("followerId", uid)
                .whereEqualTo("targetId", targetId)
                .get()
                .await()
            if (!existingFollows.isEmpty) {
                return Result.success(chatId)
            }

            val icebreakerText = "You two are now connected! Say Dumela and introduce yourself."
            val batch = db.batch()
            batch.set(
                db.collection("follows").document(followId),
                mapOf(
                    "followerId" to uid,
                    "targetId" to targetId,
                    "targetName" to targetName.take(50),
                    "targetHandle" to targetHandle.take(32),
                    "targetBadge" to targetBadge,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val existingChats = db.collection("chats")
                .whereArrayContains("participantUids", uid)
                .get()
                .await()
            val chatExists = existingChats.documents.any { it.id == chatId }
            val sortedParticipants = listOf(uid, targetId).sorted()
            val sortedNames = if (sortedParticipants[0] == uid) {
                listOf(myProfile.displayName, targetName)
            } else {
                listOf(targetName, myProfile.displayName)
            }

            if (!chatExists) {
                batch.set(
                    db.collection("chats").document(chatId),
                    mapOf(
                        "participantUids" to sortedParticipants,
                        "participantNames" to sortedNames,
                        "lastMessage" to icebreakerText,
                        "blockedBy" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val iceMsgId = "ice_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                batch.set(
                    db.collection("chats").document(chatId).collection("messages").document(iceMsgId),
                    mapOf(
                        "chatId" to chatId,
                        "participantUids" to sortedParticipants,
                        "senderId" to "SYSTEM",
                        "senderName" to "PGP Social",
                        "text" to icebreakerText,
                        "systemMessage" to true,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "follows/$followId")
            Result.failure(e)
        }
    }

    fun observeMyChats(userId: String): Flow<List<ChatRoom>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user chats stream." }
        val path = "chats"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeChatMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user messages stream." }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun sendChatMessage(
        chat: ChatRoom,
        senderName: String,
        text: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanText = text.trim()
        if (cleanText.isEmpty() || cleanText.length > 500) {
            return Result.failure(IllegalArgumentException("Message must be 1–500 characters."))
        }
        val msgRef = db.collection("chats").document(chat.id).collection("messages").document()
        return try {
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chat.id,
                    "participantUids" to chat.participantUids,
                    "senderId" to uid,
                    "senderName" to senderName.take(50),
                    "text" to cleanText,
                    "systemMessage" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("chats").document(chat.id),
                mapOf(
                    "lastMessage" to cleanText.take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    // --- 5. BLOCK & REPORT SAFETY SUITE ---

    fun observeMyBlocks(userId: String): Flow<List<UserBlock>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user blocks stream." }
        val path = "blocks"
        emitAll(
            db.collection(path)
                .whereEqualTo("blockerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserBlock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun blockAndReportUser(
        targetUserId: String,
        postId: String?,
        category: String,
        details: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid == targetUserId) return Result.failure(IllegalArgumentException("Cannot block yourself."))
        val blockId = "${uid}_$targetUserId"
        val chatId = deterministicChatId(uid, targetUserId)
        val reportRef = db.collection("reports").document()

        return try {
            val existingBlocks = db.collection("blocks")
                .whereEqualTo("blockerId", uid)
                .whereEqualTo("blockedId", targetUserId)
                .get()
                .await()
            val existingChats = db.collection("chats")
                .whereArrayContains("participantUids", uid)
                .get()
                .await()
            val chatDoc = existingChats.documents.firstOrNull { it.id == chatId }
            val batch = db.batch()
            if (existingBlocks.isEmpty) {
                batch.set(
                    db.collection("blocks").document(blockId),
                    mapOf(
                        "blockerId" to uid,
                        "blockedId" to targetUserId,
                        "reason" to category.take(200),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                reportRef,
                mapOf(
                    "reporterId" to uid,
                    "targetUserId" to targetUserId,
                    "postId" to postId?.takeIf { it.isNotBlank() },
                    "category" to category.take(60),
                    "details" to details.trim().ifBlank { category }.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )
            if (chatDoc != null) {
                val currentBlockedBy = (chatDoc.get("blockedBy") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.toMutableSet() ?: mutableSetOf()
                currentBlockedBy.add(uid)
                batch.update(
                    db.collection("chats").document(chatId),
                    mapOf(
                        "blockedBy" to currentBlockedBy.toList().take(2),
                        "lastMessage" to "Conversation severed by safety block.",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "blocks/$blockId")
            Result.failure(e)
        }
    }
}
