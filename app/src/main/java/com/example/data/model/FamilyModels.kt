package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class FamilyRole(val label: String) {
    ADMIN("Admin Utama"),
    IBU("Ibu"),
    BAPAK("Bapak"),
    ANAK("Anak");

    companion object {
        fun fromRaw(raw: String?): FamilyRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANAK
    }
}

enum class ZoneType(val label: String) {
    HOME("Rumah"),
    SCHOOL("Sekolah"),
    WORK("Kantor"),
    SAFE_ZONE("Zona Aman");

    companion object {
        fun fromRaw(raw: String?): ZoneType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SAFE_ZONE
    }
}

enum class MessageType {
    TEXT,
    MEET_INVITE,
    LOCATION_PIN,
    ALERT_PING;

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

enum class AlertType {
    GEOFENCE_ENTER,
    GEOFENCE_EXIT,
    PING_SOUND,
    SOS,
    SYSTEM;

    companion object {
        fun fromRaw(raw: String?): AlertType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val activeFamilyId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val inviteCode: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val memberUids: List<String> = emptyList(),
    val invitedEmails: List<String> = emptyList(),
    val meetUrl: String = "https://meet.google.com/new",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyInviteLookup(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val adminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmailInvite(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val invitedEmail: String = "",
    val assignedRole: String = FamilyRole.IBU.name,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyMember(
    @DocumentId val id: String = "",
    val uid: String = "",
    val familyId: String = "",
    val adminUid: String = "",
    val memberUids: List<String> = emptyList(),
    val invitedEmails: List<String> = emptyList(),
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val role: String = FamilyRole.ANAK.name,
    val deviceModel: String = "Android",
    val latitude: Double = -6.5971,
    val longitude: Double = 106.8060,
    val accuracyMeters: Double = 15.0,
    val batteryPercent: Long = 100L,
    val networkLabel: String = "4G",
    val liveSharing: Boolean = true,
    val activeMember: Boolean = true,
    val canShareLocation: Boolean = true,
    val canSendChat: Boolean = true,
    val canStartMeet: Boolean = true,
    val canEditGeofences: Boolean = false,
    val currentZoneName: String = "",
    val pingRequested: Boolean = false,
    val pingSenderName: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedRole(): FamilyRole = FamilyRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class JoinRequest(
    @DocumentId val id: String = "",
    val requesterUid: String = "",
    val familyId: String = "",
    val adminUid: String = "",
    val email: String = "",
    val displayName: String = "",
    val requestedRole: String = FamilyRole.ANAK.name,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeofenceZone(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val adminUid: String = "",
    val createdByUid: String = "",
    val memberUids: List<String> = emptyList(),
    val invitedEmails: List<String> = emptyList(),
    val name: String = "",
    val latitude: Double = -6.5971,
    val longitude: Double = 106.8060,
    val radiusMeters: Long = 250L,
    val zoneType: String = ZoneType.HOME.name,
    val active: Boolean = true,
    val notifyOnEnter: Boolean = true,
    val notifyOnExit: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedZoneType(): ZoneType = ZoneType.fromRaw(zoneType)
}

@Keep
@IgnoreExtraProperties
data class FamilyMessage(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = FamilyRole.ANAK.name,
    val memberUids: List<String> = emptyList(),
    val invitedEmails: List<String> = emptyList(),
    val text: String = "",
    val messageType: String = MessageType.TEXT.name,
    val meetUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): MessageType = MessageType.fromRaw(messageType)
    fun parsedSenderRole(): FamilyRole = FamilyRole.fromRaw(senderRole)
}

@Keep
@IgnoreExtraProperties
data class FamilyAlert(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val memberUids: List<String> = emptyList(),
    val invitedEmails: List<String> = emptyList(),
    val title: String = "",
    val body: String = "",
    val alertType: String = AlertType.SYSTEM.name,
    val zoneName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): AlertType = AlertType.fromRaw(alertType)
}
