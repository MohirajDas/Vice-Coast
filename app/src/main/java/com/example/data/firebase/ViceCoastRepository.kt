package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.GraphicsSettings
import com.example.data.model.MissionRecord
import com.example.data.model.MultiplayerSession
import com.example.data.model.PlayerProfile
import com.example.data.model.RemotePlayerState
import com.example.data.model.VehicleType
import com.google.firebase.Firebase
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
import kotlin.random.Random

class ViceCoastRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeGamertag(raw: String?): String {
        val cleaned = raw?.trim()?.replace(Regex("[^a-zA-Z0-9_\\- ]"), "") ?: ""
        return when {
            cleaned.length >= 2 -> cleaned.take(24)
            else -> "ViceRunner"
        }
    }

    private fun sanitizeVehicle(raw: String): String = VehicleType.fromRaw(raw).name

    private fun sanitizeHex(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.matches(Regex("^#[0-9A-Fa-f]{6}$"))) trimmed.uppercase() else "#00E5FF"
    }

    fun observeProfile(userId: String): Flow<PlayerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        PlayerProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureProfileInitialized(defaultGamertag: String?): Result<PlayerProfile> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                val parsed = existing.toObject(
                    PlayerProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: PlayerProfile(id = uid, userId = uid)
                Result.success(parsed)
            } else {
                val tag = sanitizeGamertag(defaultGamertag ?: auth.currentUser?.displayName)
                val payload = mapOf(
                    "userId" to uid,
                    "gamertag" to tag,
                    "cash" to 5000L,
                    "reputation" to 0L,
                    "wantedPeak" to 0L,
                    "selectedVehicle" to VehicleType.VICE_GT.name,
                    "vehicleColorHex" to "#00E5FF",
                    "graphicsPreset" to "BALANCED",
                    "resolutionScale" to 0.85,
                    "shadowQuality" to 1L,
                    "drawDistance" to 185.0,
                    "lastDistrict" to "Ocean Drive",
                    "posX" to 0.0,
                    "posZ" to 24.0,
                    "missionsCompleted" to 0L,
                    "distanceDrivenKm" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await().toObject(
                    PlayerProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: PlayerProfile(id = uid, userId = uid, gamertag = tag)
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPlayerProgress(
        gamertag: String,
        cash: Long,
        reputation: Long,
        wantedPeak: Long,
        selectedVehicle: VehicleType,
        vehicleColorHex: String,
        graphics: GraphicsSettings,
        lastDistrict: String,
        posX: Double,
        posZ: Double,
        missionsCompleted: Long,
        distanceDrivenKm: Double
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val updates = mapOf(
                "gamertag" to sanitizeGamertag(gamertag),
                "cash" to cash.coerceIn(0L, 999_999_999L),
                "reputation" to reputation.coerceIn(0L, 999_999_999L),
                "wantedPeak" to wantedPeak.coerceIn(0L, 5L),
                "selectedVehicle" to sanitizeVehicle(selectedVehicle.name),
                "vehicleColorHex" to sanitizeHex(vehicleColorHex),
                "graphicsPreset" to graphics.preset.name,
                "resolutionScale" to graphics.resolutionScale.toDouble().coerceIn(0.5, 1.0),
                "shadowQuality" to graphics.shadowQuality.toLong().coerceIn(0L, 2L),
                "drawDistance" to graphics.drawDistance.toDouble().coerceIn(80.0, 320.0),
                "lastDistrict" to lastDistrict.trim().ifBlank { "Ocean Drive" }.take(40),
                "posX" to posX.coerceIn(-495.0, 495.0),
                "posZ" to posZ.coerceIn(-495.0, 495.0),
                "missionsCompleted" to missionsCompleted.coerceIn(0L, 100_000L),
                "distanceDrivenKm" to distanceDrivenKm.coerceIn(0.0, 1_000_000.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeMissions(userId: String): Flow<List<MissionRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user mission observation." }
        val path = "users/$uid/missions"
        emitAll(
            db.collection("users").document(uid).collection("missions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MissionRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordMissionCompletion(
        missionCode: String,
        title: String,
        elapsedMs: Long,
        rewardCash: Long
    ): Result<Unit> {
        var docPath = "users/unauthenticated/missions/$missionCode"
        return try {
            val uid = requireUserId()
            val safeCode = missionCode.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
            docPath = "users/$uid/missions/$safeCode"
            val docRef = db.collection("users").document(uid).collection("missions").document(safeCode)
            val snap = docRef.get().await()
            val safeElapsed = elapsedMs.coerceIn(1000L, 3_600_000L)
            val safeReward = rewardCash.coerceIn(0L, 1_000_000L)
            if (snap.exists()) {
                val prevBest = snap.getLong("bestTimeMs") ?: Long.MAX_VALUE
                val prevCompletions = snap.getLong("completions") ?: 0L
                val newBest = minOf(prevBest, safeElapsed)
                docRef.update(
                    mapOf(
                        "title" to title.take(60),
                        "bestTimeMs" to newBest,
                        "rewardCash" to safeReward,
                        "completions" to (prevCompletions + 1L).coerceAtMost(100_000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "missionCode" to safeCode,
                        "title" to title.take(60),
                        "bestTimeMs" to safeElapsed,
                        "rewardCash" to safeReward,
                        "completions" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeActiveSessions(): Flow<List<MultiplayerSession>> = flow {
        val uid = requireUserId()
        val path = "sessions"
        emitAll(
            db.collection("sessions")
                .whereEqualTo("status", "ACTIVE")
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MultiplayerSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createSession(
        title: String,
        district: String,
        hostGamertag: String,
        maxPlayers: Long = 8L
    ): Result<MultiplayerSession> {
        var docPath = "sessions"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("sessions").document()
            docPath = docRef.path
            val code = buildString {
                val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
                repeat(6) { append(chars[Random.nextInt(chars.length)]) }
            }
            val safeTitle = title.trim().ifBlank { "Vice Coast Freeroam" }.take(50)
            val safeDistrict = district.trim().ifBlank { "All Districts" }.take(40)
            val safeHost = sanitizeGamertag(hostGamertag)
            val safeMax = maxPlayers.coerceIn(2L, 16L)

            val payload = mapOf(
                "sessionCode" to code,
                "hostId" to uid,
                "hostName" to safeHost,
                "title" to safeTitle,
                "district" to safeDistrict,
                "status" to "ACTIVE",
                "maxPlayers" to safeMax,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            val session = MultiplayerSession(
                id = docRef.id,
                sessionCode = code,
                hostId = uid,
                hostName = safeHost,
                title = safeTitle,
                district = safeDistrict,
                status = "ACTIVE",
                maxPlayers = safeMax,
                memberUids = listOf(uid)
            )
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinSessionById(sessionId: String): Result<MultiplayerSession> {
        val docPath = "sessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID cannot be blank." }
            val docRef = db.collection("sessions").document(sessionId)
            val snap = docRef.get().await()
            val session = snap.toObject(
                MultiplayerSession::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: error("Session not found.")
            check(session.status == "ACTIVE") { "Session is already closed." }

            if (uid !in session.memberUids) {
                check(session.memberUids.size < session.maxPlayers) { "Session is full." }
                val updatedMembers = session.memberUids + uid
                docRef.update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(session.copy(memberUids = updatedMembers))
            } else {
                Result.success(session)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinSessionByCode(rawCode: String): Result<MultiplayerSession> {
        val code = rawCode.trim().uppercase()
        return try {
            requireUserId()
            require(code.matches(Regex("^[A-Z0-9]{6}$"))) { "Enter a valid 6-character room code." }
            val querySnap = db.collection("sessions")
                .whereEqualTo("sessionCode", code)
                .whereEqualTo("status", "ACTIVE")
                .limit(1)
                .get()
                .await()
            val doc = querySnap.documents.firstOrNull()
                ?: error("No active session found with code $code.")
            joinSessionById(doc.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "sessions")
            Result.failure(e)
        }
    }

    suspend fun leaveSession(sessionId: String): Result<Unit> {
        val docPath = "sessions/$sessionId"
        return try {
            val uid = requireUserId()
            if (sessionId.isBlank()) return Result.success(Unit)
            deletePlayerPresence(sessionId)
            val docRef = db.collection("sessions").document(sessionId)
            val snap = docRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val session = snap.toObject(MultiplayerSession::class.java) ?: return Result.success(Unit)
            if (session.status == "ACTIVE" && uid in session.memberUids) {
                if (session.hostId == uid && session.memberUids.size <= 1) {
                    docRef.update(
                        mapOf(
                            "status" to "CLOSED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    val remaining = session.memberUids.filter { it != uid }
                    docRef.update(
                        mapOf(
                            "memberUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeSessionDocument(sessionId: String): Flow<MultiplayerSession?> = flow {
        val uid = requireUserId()
        val path = "sessions/$sessionId"
        emitAll(
            db.collection("sessions").document(sessionId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        MultiplayerSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeSessionPlayers(sessionId: String, currentUserId: String): Flow<List<RemotePlayerState>> = flow {
        val uid = requireUserId()
        check(uid == currentUserId) { "Session user mismatch." }
        val path = "sessions/$sessionId/players"
        emitAll(
            db.collection("sessions").document(sessionId)
                .collection("players")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RemotePlayerState::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncPlayerPresence(
        sessionId: String,
        memberUids: List<String>,
        gamertag: String,
        vehicleType: VehicleType,
        vehicleColorHex: String,
        posX: Float,
        posY: Float,
        posZ: Float,
        headingRad: Float,
        speedMps: Float,
        wantedLevel: Int,
        inVehicle: Boolean
    ): Result<Unit> {
        var docPath = "sessions/$sessionId/players/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "sessions/$sessionId/players/$uid"
            val effectiveMembers = (if (uid in memberUids) memberUids else memberUids + uid)
                .distinct()
                .take(16)
            val docRef = db.collection("sessions").document(sessionId)
                .collection("players").document(uid)
            val snap = docRef.get().await()
            val safeTag = sanitizeGamertag(gamertag)
            val safeHex = sanitizeHex(vehicleColorHex)
            val safeX = posX.toDouble().coerceIn(-495.0, 495.0)
            val safeY = posY.toDouble().coerceIn(-18.0, 195.0)
            val safeZ = posZ.toDouble().coerceIn(-495.0, 495.0)
            val safeHeading = headingRad.toDouble().coerceIn(-99.0, 99.0)
            val safeSpeed = speedMps.toDouble().coerceIn(-99.0, 199.0)
            val safeWanted = wantedLevel.toLong().coerceIn(0L, 5L)

            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "gamertag" to safeTag,
                        "vehicleType" to vehicleType.name,
                        "vehicleColorHex" to safeHex,
                        "posX" to safeX,
                        "posY" to safeY,
                        "posZ" to safeZ,
                        "headingRad" to safeHeading,
                        "speedMps" to safeSpeed,
                        "wantedLevel" to safeWanted,
                        "inVehicle" to inVehicle,
                        "memberUids" to effectiveMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "sessionId" to sessionId,
                        "gamertag" to safeTag,
                        "vehicleType" to vehicleType.name,
                        "vehicleColorHex" to safeHex,
                        "posX" to safeX,
                        "posY" to safeY,
                        "posZ" to safeZ,
                        "headingRad" to safeHeading,
                        "speedMps" to safeSpeed,
                        "wantedLevel" to safeWanted,
                        "inVehicle" to inVehicle,
                        "memberUids" to effectiveMembers,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePlayerPresence(sessionId: String): Result<Unit> {
        var docPath = "sessions/$sessionId/players/unauthenticated"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            docPath = "sessions/$sessionId/players/$uid"
            db.collection("sessions").document(sessionId)
                .collection("players").document(uid)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
