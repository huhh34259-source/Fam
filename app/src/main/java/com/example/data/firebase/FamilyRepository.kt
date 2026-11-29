package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AlertType
import com.example.data.model.EmailInvite
import com.example.data.model.FamilyAlert
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyInviteLookup
import com.example.data.model.FamilyMember
import com.example.data.model.FamilyMessage
import com.example.data.model.FamilyRole
import com.example.data.model.GeofenceZone
import com.example.data.model.JoinRequest
import com.example.data.model.MessageType
import com.example.data.model.UserProfile
import com.example.data.model.ZoneType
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
import java.util.Locale

class FamilyRepository(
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
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google sebelum mengakses Firestore.")

    private fun <T> Flow<T>.handleListenerErrors(
        operationType: OperationType,
        path: String,
        expectedUid: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- REALTIME OBSERVERS ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleListenerErrors(OperationType.GET, path, userId)
        )
    }

    fun observeMyFamilies(userId: String): Flow<List<FamilyGroup>> = flow {
        require(userId.isNotBlank())
        val path = "families"
        emitAll(
            db.collection("families")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FamilyGroup::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleListenerErrors(OperationType.LIST, path, userId)
        )
    }

    fun observePendingEmailInvites(userId: String, email: String): Flow<List<EmailInvite>> = flow {
        val cleanEmail = email.trim().lowercase(Locale.US)
        if (cleanEmail.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "email_invites"
        emitAll(
            db.collection("email_invites")
                .whereEqualTo("invitedEmail", cleanEmail)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        EmailInvite::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.status == "PENDING" }
                }
                .handleListenerErrors(OperationType.LIST, path, userId)
        )
    }

    fun observeMembers(familyId: String, userId: String): Flow<List<FamilyMember>> = flow {
        require(familyId.isNotBlank() && userId.isNotBlank())
        val path = "families/$familyId/members"
        emitAll(
            db.collection("families").document(familyId).collection("members")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FamilyMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { member ->
                        when (member.parsedRole()) {
                            FamilyRole.ADMIN -> 0
                            FamilyRole.IBU -> 1
                            FamilyRole.BAPAK -> 2
                            FamilyRole.ANAK -> 3
                        }
                    }
                }
                .handleListenerErrors(OperationType.LIST, path, userId)
        )
    }

    fun observeGeofences(familyId: String, userId: String): Flow<List<GeofenceZone>> = flow {
        require(familyId.isNotBlank() && userId.isNotBlank())
        val path = "families/$familyId/geofences"
        emitAll(
            db.collection("families").document(familyId).collection("geofences")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        GeofenceZone::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleListenerErrors(OperationType.LIST, path, userId)
        )
    }

    fun observeMessages(familyId: String, userId: String): Flow<List<FamilyMessage>> = flow {
        require(familyId.isNotBlank() && userId.isNotBlank())
        val path = "families/$familyId/messages"
        emitAll(
            db.collection("families").document(familyId).collection("messages")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FamilyMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleListenerErrors(OperationType.LIST, path, userId)
        )
    }

    fun observeAlerts(familyId: String, userId: String): Flow<List<FamilyAlert>> = flow {
        require(familyId.isNotBlank() && userId.isNotBlank())
        val path = "families/$familyId/alerts"
        emitAll(
            db.collection("families").document(familyId).collection("alerts")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        FamilyAlert::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleListenerErrors(OperationType.LIST, path, userId)
        )
    }

    fun observeJoinRequestsForAdmin(familyId: String, adminUid: String): Flow<List<JoinRequest>> = flow {
        require(familyId.isNotBlank() && adminUid.isNotBlank())
        val path = "families/$familyId/join_requests"
        emitAll(
            db.collection("families").document(familyId).collection("join_requests")
                .whereEqualTo("adminUid", adminUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        JoinRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.status == "PENDING" }
                }
                .handleListenerErrors(OperationType.LIST, path, adminUid)
        )
    }

    // --- MUTATIONS ---

    suspend fun upsertUserProfile(
        email: String,
        displayName: String,
        photoUrl: String?,
        activeFamilyId: String? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val existing = ref.get().await()
            val safeName = displayName.trim().ifBlank { "Anggota Keluarga" }.take(80)
            val safeEmail = email.trim().lowercase(Locale.US).ifBlank { "$uid@gmail.com" }.take(120)
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!photoUrl.isNullOrBlank()) updates["photoUrl"] = photoUrl.take(500)
                if (!activeFamilyId.isNullOrBlank()) updates["activeFamilyId"] = activeFamilyId.take(128)
                ref.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "photoUrl" to photoUrl?.take(500)?.takeIf { it.isNotBlank() },
                    "activeFamilyId" to activeFamilyId?.take(128)?.takeIf { it.isNotBlank() },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createFamily(
        familyName: String,
        adminName: String,
        adminEmail: String,
        photoUrl: String?,
        deviceModel: String,
        latitude: Double,
        longitude: Double,
        batteryPercent: Int,
        networkLabel: String
    ): Result<String> {
        var path = "families"
        return try {
            val uid = requireUserId()
            val cleanName = familyName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Nama keluarga tidak boleh kosong." }

            val familyRef = db.collection("families").document()
            val familyId = familyRef.id
            path = familyRef.path
            val inviteCode = generateInviteCode()
            val safeEmail = adminEmail.trim().lowercase(Locale.US).take(120)
            val safeAdminName = adminName.trim().ifBlank { "Admin Utama" }.take(80)

            val familyPayload = mapOf(
                "name" to cleanName,
                "inviteCode" to inviteCode,
                "adminUid" to uid,
                "adminEmail" to safeEmail,
                "memberUids" to listOf(uid),
                "invitedEmails" to emptyList<String>(),
                "meetUrl" to "https://meet.google.com/new",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            familyRef.set(familyPayload).await()

            val inviteRef = db.collection("family_invites").document(inviteCode)
            inviteRef.set(
                mapOf(
                    "familyId" to familyId,
                    "familyName" to cleanName,
                    "adminUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val memberRef = familyRef.collection("members").document(uid)
            val memberPayload = mapOf(
                "uid" to uid,
                "familyId" to familyId,
                "adminUid" to uid,
                "memberUids" to listOf(uid),
                "invitedEmails" to emptyList<String>(),
                "displayName" to safeAdminName,
                "email" to safeEmail,
                "photoUrl" to photoUrl?.take(500)?.takeIf { it.isNotBlank() },
                "role" to FamilyRole.ADMIN.name,
                "deviceModel" to deviceModel.ifBlank { "Android" }.take(80),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "accuracyMeters" to 10.0,
                "batteryPercent" to batteryPercent.coerceIn(0, 100),
                "networkLabel" to networkLabel.ifBlank { "4G" }.take(30),
                "liveSharing" to true,
                "activeMember" to true,
                "canShareLocation" to true,
                "canSendChat" to true,
                "canStartMeet" to true,
                "canEditGeofences" to true,
                "currentZoneName" to "Rumah",
                "pingRequested" to false,
                "pingSenderName" to "",
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            memberRef.set(memberPayload).await()

            // Create initial Home safe-zone geofence centered at admin's starting position
            val geofenceRef = familyRef.collection("geofences").document()
            geofenceRef.set(
                mapOf(
                    "familyId" to familyId,
                    "adminUid" to uid,
                    "createdByUid" to uid,
                    "memberUids" to listOf(uid),
                    "invitedEmails" to emptyList<String>(),
                    "name" to "Rumah",
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "radiusMeters" to 250,
                    "zoneType" to ZoneType.HOME.name,
                    "active" to true,
                    "notifyOnEnter" to true,
                    "notifyOnExit" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            upsertUserProfile(safeEmail, safeAdminName, photoUrl, familyId)
            Result.success(familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptEmailInvite(
        invite: EmailInvite,
        displayName: String,
        email: String,
        photoUrl: String?,
        deviceModel: String,
        latitude: Double,
        longitude: Double,
        batteryPercent: Int,
        networkLabel: String
    ): Result<String> {
        var path = "families/${invite.familyId}"
        return try {
            val uid = requireUserId()
            val famRef = db.collection("families").document(invite.familyId)
            path = famRef.path
            val famSnap = famRef.get().await()
            val family = famSnap.toObject(FamilyGroup::class.java)
                ?: throw IllegalStateException("Grup keluarga tidak ditemukan.")

            val updatedUids = (family.memberUids + uid).distinct().take(20)
            famRef.update(
                mapOf(
                    "memberUids" to updatedUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Update existing member docs by ID so newly joined member can list all members immediately
            for (existingUid in family.memberUids) {
                val mRef = famRef.collection("members").document(existingUid)
                runCatching {
                    val mSnap = mRef.get().await()
                    val existingMemberUids = (mSnap.get("memberUids") as? List<*>)
                        ?.mapNotNull { it as? String } ?: family.memberUids
                    if (uid !in existingMemberUids) {
                        mRef.update(
                            mapOf(
                                "memberUids" to (existingMemberUids + uid).distinct(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            val role = FamilyRole.fromRaw(invite.assignedRole).let {
                if (it == FamilyRole.ADMIN) FamilyRole.IBU else it
            }
            val safeName = displayName.trim().ifBlank { role.label }.take(80)
            val safeEmail = email.trim().lowercase(Locale.US).take(120)

            famRef.collection("members").document(uid).set(
                mapOf(
                    "uid" to uid,
                    "familyId" to invite.familyId,
                    "adminUid" to family.adminUid,
                    "memberUids" to updatedUids,
                    "invitedEmails" to family.invitedEmails,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to photoUrl?.take(500)?.takeIf { it.isNotBlank() },
                    "role" to role.name,
                    "deviceModel" to deviceModel.ifBlank { "Android" }.take(80),
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to 12.0,
                    "batteryPercent" to batteryPercent.coerceIn(0, 100),
                    "networkLabel" to networkLabel.ifBlank { "4G" }.take(30),
                    "liveSharing" to true,
                    "activeMember" to true,
                    "canShareLocation" to true,
                    "canSendChat" to true,
                    "canStartMeet" to true,
                    "canEditGeofences" to false,
                    "currentZoneName" to "",
                    "pingRequested" to false,
                    "pingSenderName" to "",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()

            if (invite.id.isNotBlank()) {
                db.collection("email_invites").document(invite.id).update(
                    mapOf(
                        "status" to "ACCEPTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            upsertUserProfile(safeEmail, safeName, photoUrl, invite.familyId)
            Result.success(invite.familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun requestJoinByCode(
        inviteCode: String,
        requestedRole: FamilyRole,
        displayName: String,
        email: String
    ): Result<String> {
        val code = inviteCode.trim().uppercase(Locale.US)
        var path = "family_invites/$code"
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^[A-Z0-9]{4,16}$"))) {
                "Kode keluarga harus berupa 4-16 huruf/angka."
            }
            val lookupSnap = db.collection("family_invites").document(code).get().await()
            val lookup = lookupSnap.toObject(FamilyInviteLookup::class.java)
                ?: throw IllegalArgumentException("Kode keluarga '$code' tidak ditemukan.")

            val safeRole = if (requestedRole == FamilyRole.ADMIN) FamilyRole.ANAK else requestedRole
            val reqRef = db.collection("families").document(lookup.familyId)
                .collection("join_requests").document(uid)
            path = reqRef.path
            reqRef.set(
                mapOf(
                    "requesterUid" to uid,
                    "familyId" to lookup.familyId,
                    "adminUid" to lookup.adminUid,
                    "email" to email.trim().lowercase(Locale.US).take(120),
                    "displayName" to displayName.trim().ifBlank { safeRole.label }.take(80),
                    "requestedRole" to safeRole.name,
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(lookup.familyName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun inviteMemberByEmail(
        family: FamilyGroup,
        adminName: String,
        targetEmail: String,
        role: FamilyRole
    ): Result<Unit> {
        var path = "families/${family.id}"
        return try {
            val uid = requireUserId()
            check(uid == family.adminUid) { "Hanya Admin Utama yang dapat mengundang anggota." }
            val cleanEmail = targetEmail.trim().lowercase(Locale.US)
            require(cleanEmail.contains("@") && cleanEmail.length in 5..120) {
                "Masukkan alamat email Gmail yang valid."
            }
            val safeRole = if (role == FamilyRole.ADMIN) FamilyRole.IBU else role
            val updatedEmails = (family.invitedEmails + cleanEmail).distinct().take(20)

            val famRef = db.collection("families").document(family.id)
            famRef.update(
                mapOf(
                    "invitedEmails" to updatedEmails,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val inviteId = "${family.id}_${cleanEmail.replace(Regex("[^a-z0-9]"), "_")}".take(120)
            path = "email_invites/$inviteId"
            db.collection("email_invites").document(inviteId).set(
                mapOf(
                    "familyId" to family.id,
                    "familyName" to family.name,
                    "adminUid" to uid,
                    "adminName" to adminName.trim().ifBlank { "Admin Utama" }.take(80),
                    "invitedEmail" to cleanEmail,
                    "assignedRole" to safeRole.name,
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Propagate invitedEmails to members & geofences
            syncMembershipMetadata(family.id, family.memberUids, updatedEmails)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun approveJoinRequest(
        family: FamilyGroup,
        request: JoinRequest
    ): Result<Unit> {
        var path = "families/${family.id}/join_requests/${request.requesterUid}"
        return try {
            val uid = requireUserId()
            check(uid == family.adminUid) { "Hanya Admin Utama yang dapat menyetujui permintaan." }
            val famRef = db.collection("families").document(family.id)
            val updatedUids = (family.memberUids + request.requesterUid).distinct().take(20)

            famRef.update(
                mapOf(
                    "memberUids" to updatedUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            famRef.collection("join_requests").document(request.requesterUid).update(
                mapOf(
                    "status" to "APPROVED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val role = FamilyRole.fromRaw(request.requestedRole).let {
                if (it == FamilyRole.ADMIN) FamilyRole.ANAK else it
            }
            val adminSnap = famRef.collection("members").document(uid).get().await()
            val baseLat = adminSnap.getDouble("latitude") ?: -6.5971
            val baseLng = adminSnap.getDouble("longitude") ?: 106.8060

            path = "families/${family.id}/members/${request.requesterUid}"
            famRef.collection("members").document(request.requesterUid).set(
                mapOf(
                    "uid" to request.requesterUid,
                    "familyId" to family.id,
                    "adminUid" to uid,
                    "memberUids" to updatedUids,
                    "invitedEmails" to family.invitedEmails,
                    "displayName" to request.displayName.take(80),
                    "email" to request.email.take(120),
                    "role" to role.name,
                    "deviceModel" to "Android",
                    "latitude" to baseLat,
                    "longitude" to baseLng,
                    "accuracyMeters" to 25.0,
                    "batteryPercent" to 100,
                    "networkLabel" to "4G",
                    "liveSharing" to true,
                    "activeMember" to true,
                    "canShareLocation" to true,
                    "canSendChat" to true,
                    "canStartMeet" to true,
                    "canEditGeofences" to false,
                    "currentZoneName" to "",
                    "pingRequested" to false,
                    "pingSenderName" to "",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            syncMembershipMetadata(family.id, updatedUids, family.invitedEmails)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectJoinRequest(familyId: String, requesterUid: String): Result<Unit> {
        val path = "families/$familyId/join_requests/$requesterUid"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("join_requests").document(requesterUid)
                .update(
                    mapOf(
                        "status" to "REJECTED",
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

    suspend fun syncMembershipMetadata(
        familyId: String,
        memberUids: List<String>,
        invitedEmails: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val famRef = db.collection("families").document(familyId)
        return try {
            val batch = db.batch()
            val membersSnap = famRef.collection("members")
                .whereArrayContains("memberUids", uid).get().await()
            for (doc in membersSnap.documents) {
                batch.update(
                    doc.reference,
                    mapOf(
                        "memberUids" to memberUids,
                        "invitedEmails" to invitedEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val geoSnap = famRef.collection("geofences")
                .whereArrayContains("memberUids", uid).get().await()
            for (doc in geoSnap.documents) {
                batch.update(
                    doc.reference,
                    mapOf(
                        "memberUids" to memberUids,
                        "invitedEmails" to invitedEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val msgSnap = famRef.collection("messages")
                .whereArrayContains("memberUids", uid).get().await()
            for (doc in msgSnap.documents) {
                batch.update(
                    doc.reference,
                    mapOf(
                        "memberUids" to memberUids,
                        "invitedEmails" to invitedEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val alertSnap = famRef.collection("alerts")
                .whereArrayContains("memberUids", uid).get().await()
            for (doc in alertSnap.documents) {
                batch.update(
                    doc.reference,
                    mapOf(
                        "memberUids" to memberUids,
                        "invitedEmails" to invitedEmails,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "families/$familyId")
            Result.failure(e)
        }
    }

    suspend fun updateMemberLiveLocation(
        familyId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        batteryPercent: Int,
        networkLabel: String,
        deviceModel: String,
        currentZoneName: String,
        liveSharing: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Belum login."))
        val path = "families/$familyId/members/$uid"
        return try {
            db.collection("families").document(familyId)
                .collection("members").document(uid)
                .update(
                    mapOf(
                        "latitude" to latitude.coerceIn(-90.0, 90.0),
                        "longitude" to longitude.coerceIn(-180.0, 180.0),
                        "accuracyMeters" to accuracyMeters.coerceIn(0.0, 50000.0),
                        "batteryPercent" to batteryPercent.coerceIn(0, 100),
                        "networkLabel" to networkLabel.ifBlank { "4G" }.take(30),
                        "deviceModel" to deviceModel.ifBlank { "Android" }.take(80),
                        "currentZoneName" to currentZoneName.take(80),
                        "liveSharing" to liveSharing,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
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

    suspend fun updateMemberAccessControl(
        familyId: String,
        memberUid: String,
        role: FamilyRole,
        activeMember: Boolean,
        canShareLocation: Boolean,
        canSendChat: Boolean,
        canStartMeet: Boolean,
        canEditGeofences: Boolean
    ): Result<Unit> {
        val path = "families/$familyId/members/$memberUid"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("members").document(memberUid)
                .update(
                    mapOf(
                        "role" to role.name,
                        "activeMember" to activeMember,
                        "canShareLocation" to canShareLocation,
                        "canSendChat" to canSendChat,
                        "canStartMeet" to canStartMeet,
                        "canEditGeofences" to canEditGeofences,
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

    suspend fun removeMember(family: FamilyGroup, memberUid: String): Result<Unit> {
        val path = "families/${family.id}/members/$memberUid"
        return try {
            val uid = requireUserId()
            check(uid == family.adminUid && memberUid != family.adminUid) {
                "Tidak dapat menghapus Admin Utama."
            }
            val updatedUids = family.memberUids.filterNot { it == memberUid }
            val famRef = db.collection("families").document(family.id)
            famRef.update(
                mapOf(
                    "memberUids" to updatedUids,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            famRef.collection("members").document(memberUid).delete().await()
            syncMembershipMetadata(family.id, updatedUids, family.invitedEmails)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun triggerMemberPing(
        family: FamilyGroup,
        targetMember: FamilyMember,
        senderName: String
    ): Result<Unit> {
        val path = "families/${family.id}/members/${targetMember.uid}"
        return try {
            val uid = requireUserId()
            val safeSender = senderName.trim().ifBlank { "Keluarga" }.take(80)
            db.collection("families").document(family.id)
                .collection("members").document(targetMember.uid)
                .update(
                    mapOf(
                        "pingRequested" to true,
                        "pingSenderName" to safeSender,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            recordAlert(
                family = family,
                actorName = safeSender,
                title = "Panggilan Notif ke ${targetMember.displayName}",
                body = "$safeSender membunyikan notifikasi ping untuk ${targetMember.displayName}.",
                alertType = AlertType.PING_SOUND,
                zoneName = targetMember.currentZoneName.takeIf { it.isNotBlank() }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgePing(familyId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "families/$familyId/members/$uid"
        return try {
            db.collection("families").document(familyId)
                .collection("members").document(uid)
                .update(
                    mapOf(
                        "pingRequested" to false,
                        "pingSenderName" to "",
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

    suspend fun createGeofence(
        family: FamilyGroup,
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        zoneType: ZoneType,
        notifyOnEnter: Boolean,
        notifyOnExit: Boolean
    ): Result<Unit> {
        var path = "families/${family.id}/geofences"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Nama zona wajib diisi." }
            val ref = db.collection("families").document(family.id).collection("geofences").document()
            path = ref.path
            ref.set(
                mapOf(
                    "familyId" to family.id,
                    "adminUid" to family.adminUid,
                    "createdByUid" to uid,
                    "memberUids" to family.memberUids,
                    "invitedEmails" to family.invitedEmails,
                    "name" to cleanName,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "radiusMeters" to radiusMeters.coerceIn(50, 10000),
                    "zoneType" to zoneType.name,
                    "active" to true,
                    "notifyOnEnter" to notifyOnEnter,
                    "notifyOnExit" to notifyOnExit,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleGeofenceActive(
        familyId: String,
        geofenceId: String,
        active: Boolean
    ): Result<Unit> {
        val path = "families/$familyId/geofences/$geofenceId"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("geofences").document(geofenceId)
                .update(
                    mapOf(
                        "active" to active,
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

    suspend fun deleteGeofence(familyId: String, geofenceId: String): Result<Unit> {
        val path = "families/$familyId/geofences/$geofenceId"
        return try {
            requireUserId()
            db.collection("families").document(familyId)
                .collection("geofences").document(geofenceId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        family: FamilyGroup,
        senderName: String,
        senderRole: FamilyRole,
        text: String,
        messageType: MessageType = MessageType.TEXT,
        meetUrl: String? = null,
        latitude: Double? = null,
        longitude: Double? = null
    ): Result<Unit> {
        var path = "families/${family.id}/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(1000)
            require(cleanText.isNotEmpty()) { "Pesan tidak boleh kosong." }
            val ref = db.collection("families").document(family.id).collection("messages").document()
            path = ref.path
            val payload = mapOf(
                "familyId" to family.id,
                "senderUid" to uid,
                "senderName" to senderName.trim().ifBlank { senderRole.label }.take(80),
                "senderRole" to senderRole.name,
                "memberUids" to family.memberUids,
                "invitedEmails" to family.invitedEmails,
                "text" to cleanText,
                "messageType" to messageType.name,
                "meetUrl" to meetUrl?.trim()?.take(300)?.takeIf { it.isNotBlank() },
                "latitude" to latitude?.coerceIn(-90.0, 90.0),
                "longitude" to longitude?.coerceIn(-180.0, 180.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordAlert(
        family: FamilyGroup,
        actorName: String,
        title: String,
        body: String,
        alertType: AlertType,
        zoneName: String? = null
    ): Result<Unit> {
        var path = "families/${family.id}/alerts"
        return try {
            val uid = requireUserId()
            val ref = db.collection("families").document(family.id).collection("alerts").document()
            path = ref.path
            val payload = mapOf(
                "familyId" to family.id,
                "actorUid" to uid,
                "actorName" to actorName.trim().ifBlank { "Anggota" }.take(80),
                "memberUids" to family.memberUids,
                "invitedEmails" to family.invitedEmails,
                "title" to title.trim().ifBlank { "Notifikasi" }.take(120),
                "body" to body.trim().ifBlank { "Pembaruan status keluarga" }.take(300),
                "alertType" to alertType.name,
                "zoneName" to zoneName?.trim()?.take(80)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateFamilyMeetUrl(familyId: String, meetUrl: String): Result<Unit> {
        val path = "families/$familyId"
        return try {
            requireUserId()
            val cleanUrl = meetUrl.trim().ifBlank { "https://meet.google.com/new" }.take(300)
            db.collection("families").document(familyId).update(
                mapOf(
                    "meetUrl" to cleanUrl,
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

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }
}
