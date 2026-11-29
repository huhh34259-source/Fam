package com.example.ui.viewmodel

import android.location.Location
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FamilyRepository
import com.example.data.model.AlertType
import com.example.data.model.EmailInvite
import com.example.data.model.FamilyAlert
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyMember
import com.example.data.model.FamilyMessage
import com.example.data.model.FamilyRole
import com.example.data.model.GeofenceZone
import com.example.data.model.JoinRequest
import com.example.data.model.MessageType
import com.example.data.model.UiState
import com.example.data.model.ZoneType
import com.example.location.LocationAndTelemetryManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MapStyleMode { PETA, SATELIT }

enum class HubSheetDestination {
    NONE,
    CHAT_MEET,
    GEOFENCE,
    ADMIN_ACCESS,
    ALERTS_LOG
}

data class HubMapUiState(
    val mapStyle: MapStyleMode = MapStyleMode.PETA,
    val zoom: Float = 15.5f,
    val centerLat: Double = -6.5971,
    val centerLng: Double = 106.8060,
    val isFullscreenMap: Boolean = false,
    val isPickingGeofenceLocation: Boolean = false,
    val pickedGeoLat: Double? = null,
    val pickedGeoLng: Double? = null,
    val selectedMemberUid: String? = null,
    val activeSheet: HubSheetDestination = HubSheetDestination.NONE,
    val hasLocationPermission: Boolean = false,
    val isBusy: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class HubViewModel(
    private val repository: FamilyRepository,
    private val locationManager: LocationAndTelemetryManager,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserName: String,
    val currentUserPhotoUrl: String?,
    private val onShowSystemNotification: (Int, String, String) -> Unit
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HubMapUiState(
            hasLocationPermission = locationManager.hasLocationPermission()
        )
    )
    val uiState: StateFlow<HubMapUiState> = _uiState.asStateFlow()

    private val _selectedFamilyId = MutableStateFlow<String?>(null)

    private fun <T> Flow<T>.toUiStateFlow(
        label: String,
        initial: UiState<T> = UiState.Loading
    ): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Gagal memuat $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = initial
            )

    val myFamiliesState: StateFlow<UiState<List<FamilyGroup>>> =
        repository.observeMyFamilies(currentUserId)
            .toUiStateFlow("keluarga")

    val pendingInvitesState: StateFlow<UiState<List<EmailInvite>>> =
        repository.observePendingEmailInvites(currentUserId, currentUserEmail)
            .toUiStateFlow("undangan", UiState.Success(emptyList()))

    val activeFamily: StateFlow<FamilyGroup?> =
        combine(myFamiliesState, _selectedFamilyId) { familiesUi, preferredId ->
            val list = (familiesUi as? UiState.Success)?.data.orEmpty()
            list.firstOrNull { it.id == preferredId } ?: list.firstOrNull()
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val membersState: StateFlow<UiState<List<FamilyMember>>> =
        activeFamily.flatMapLatest { fam ->
            if (fam == null) flowOf(emptyList())
            else repository.observeMembers(fam.id, currentUserId)
        }.toUiStateFlow("anggota keluarga")

    val geofencesState: StateFlow<UiState<List<GeofenceZone>>> =
        activeFamily.flatMapLatest { fam ->
            if (fam == null) flowOf(emptyList())
            else repository.observeGeofences(fam.id, currentUserId)
        }.toUiStateFlow("geofence", UiState.Success(emptyList()))

    val messagesState: StateFlow<UiState<List<FamilyMessage>>> =
        activeFamily.flatMapLatest { fam ->
            if (fam == null) flowOf(emptyList())
            else repository.observeMessages(fam.id, currentUserId)
        }.toUiStateFlow("pesan", UiState.Success(emptyList()))

    val alertsState: StateFlow<UiState<List<FamilyAlert>>> =
        activeFamily.flatMapLatest { fam ->
            if (fam == null) flowOf(emptyList())
            else repository.observeAlerts(fam.id, currentUserId)
        }.toUiStateFlow("notifikasi", UiState.Success(emptyList()))

    val joinRequestsState: StateFlow<UiState<List<JoinRequest>>> =
        activeFamily.flatMapLatest { fam ->
            if (fam != null && fam.adminUid == currentUserId) {
                repository.observeJoinRequestsForAdmin(fam.id, currentUserId)
            } else {
                flowOf(emptyList())
            }
        }.toUiStateFlow("permintaan gabung", UiState.Success(emptyList()))

    private var locationTrackingJob: Job? = null
    private var lastSyncedMemberUids: List<String> = emptyList()
    private var insideGeofenceIds: Set<String> = emptySet()
    private var geofenceBaselineReady = false
    private var seenAlertIds: MutableSet<String> = mutableSetOf()
    private var alertsBaselineReady = false
    private var seenMessageIds: MutableSet<String> = mutableSetOf()
    private var messagesBaselineReady = false
    private var lastDeviceLocation: Location? = null

    init {
        viewModelScope.launch {
            repository.upsertUserProfile(
                email = currentUserEmail,
                displayName = currentUserName,
                photoUrl = currentUserPhotoUrl
            )
        }
        observeSideEffects()
        if (locationManager.hasLocationPermission()) {
            startLiveLocationUpdates()
        }
    }

    private fun observeSideEffects() {
        // 1. Auto-select first member and handle ping requests
        viewModelScope.launch {
            membersState.collect { state ->
                val members = (state as? UiState.Success)?.data.orEmpty()
                if (members.isNotEmpty()) {
                    val currentSelected = _uiState.value.selectedMemberUid
                    val selected = members.firstOrNull { it.uid == currentSelected }
                        ?: members.firstOrNull { it.uid == currentUserId }
                        ?: members.first()
                    if (currentSelected == null) {
                        _uiState.update {
                            it.copy(
                                selectedMemberUid = selected.uid,
                                centerLat = selected.latitude,
                                centerLng = selected.longitude
                            )
                        }
                    }

                    val me = members.firstOrNull { it.uid == currentUserId }
                    if (me != null && me.pingRequested) {
                        locationManager.playAlertRingtoneAndVibrate()
                        onShowSystemNotification(
                            1001,
                            "Panggilan Notif Keluarga",
                            "${me.pingSenderName.ifBlank { "Keluarga" }} membunyikan perangkat Anda."
                        )
                        val fam = activeFamily.value
                        if (fam != null) {
                            repository.acknowledgePing(fam.id)
                        }
                    }
                }
            }
        }

        // 2. If Admin Utama detects new memberUids in family, sync subcollections
        viewModelScope.launch {
            activeFamily.collect { fam ->
                if (fam != null && fam.adminUid == currentUserId) {
                    if (fam.memberUids != lastSyncedMemberUids) {
                        lastSyncedMemberUids = fam.memberUids
                        repository.syncMembershipMetadata(fam.id, fam.memberUids, fam.invitedEmails)
                    }
                }
            }
        }

        // 3. Real-time system notifications for incoming Alerts
        viewModelScope.launch {
            alertsState.collect { state ->
                val alerts = (state as? UiState.Success)?.data ?: return@collect
                if (!alertsBaselineReady) {
                    seenAlertIds.addAll(alerts.map { it.id })
                    alertsBaselineReady = true
                } else {
                    alerts.filter { it.id.isNotBlank() && it.id !in seenAlertIds }.forEach { alert ->
                        seenAlertIds.add(alert.id)
                        if (alert.actorUid != currentUserId ||
                            alert.parsedType() == AlertType.GEOFENCE_ENTER ||
                            alert.parsedType() == AlertType.GEOFENCE_EXIT
                        ) {
                            onShowSystemNotification(
                                alert.id.hashCode(),
                                alert.title,
                                alert.body
                            )
                        }
                    }
                }
            }
        }

        // 4. Real-time system notifications for incoming Chat & Google Meet invites
        viewModelScope.launch {
            messagesState.collect { state ->
                val msgs = (state as? UiState.Success)?.data ?: return@collect
                if (!messagesBaselineReady) {
                    seenMessageIds.addAll(msgs.map { it.id })
                    messagesBaselineReady = true
                } else {
                    msgs.filter { it.id.isNotBlank() && it.id !in seenMessageIds }.forEach { msg ->
                        seenMessageIds.add(msg.id)
                        if (msg.senderUid != currentUserId) {
                            val title = if (msg.parsedType() == MessageType.MEET_INVITE) {
                                "Undangan Google Meet dari ${msg.senderName}"
                            } else {
                                "Pesan dari ${msg.senderName}"
                            }
                            onShowSystemNotification(msg.id.hashCode(), title, msg.text)
                        }
                    }
                }
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            startLiveLocationUpdates()
        } else {
            _uiState.update {
                it.copy(errorBanner = "Izin lokasi GPS diperlukan agar lokasi Anda tampil secara live.")
            }
        }
    }

    fun startLiveLocationUpdates() {
        if (!locationManager.hasLocationPermission()) return
        if (locationTrackingJob?.isActive == true) return
        locationTrackingJob = viewModelScope.launch {
            locationManager.observeLiveLocations(intervalMs = 6000L).collect { location ->
                lastDeviceLocation = location
                pushLocationToFirestore(location)
            }
        }
    }

    fun refreshSelectedOrMyLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val loc = locationManager.fetchSingleLocation()
            if (loc != null) {
                lastDeviceLocation = loc
                pushLocationToFirestore(loc)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        centerLat = loc.latitude,
                        centerLng = loc.longitude,
                        statusBanner = "Lokasi GPS berhasil diperbarui secara langsung."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusBanner = "Memuat sinkronisasi lokasi terbaru..."
                    )
                }
            }
        }
    }

    private suspend fun pushLocationToFirestore(location: Location) {
        val fam = activeFamily.value ?: return
        val members = (membersState.value as? UiState.Success)?.data.orEmpty()
        val me = members.firstOrNull { it.uid == currentUserId }
        if (me != null && (!me.activeMember || !me.canShareLocation || !me.liveSharing)) return

        val geofences = (geofencesState.value as? UiState.Success)?.data.orEmpty()
        val zoneName = LocationAndTelemetryManager.matchingZoneName(
            location.latitude,
            location.longitude,
            geofences
        )
        val snap = locationManager.buildTelemetrySnapshot(location)

        repository.updateMemberLiveLocation(
            familyId = fam.id,
            latitude = snap.latitude,
            longitude = snap.longitude,
            accuracyMeters = snap.accuracyMeters,
            batteryPercent = snap.batteryPercent,
            networkLabel = snap.networkLabel,
            deviceModel = snap.deviceModel,
            currentZoneName = zoneName,
            liveSharing = me?.liveSharing ?: true
        )

        evaluateGeofenceTransitions(fam, me?.displayName ?: currentUserName, location, geofences)
    }

    private suspend fun evaluateGeofenceTransitions(
        family: FamilyGroup,
        actorName: String,
        location: Location,
        geofences: List<GeofenceZone>
    ) {
        val activeZones = geofences.filter { it.active }
        val currentInside = activeZones.filter { zone ->
            LocationAndTelemetryManager.haversineMeters(
                location.latitude,
                location.longitude,
                zone.latitude,
                zone.longitude
            ) <= zone.radiusMeters.toDouble()
        }.map { it.id }.toSet()

        if (!geofenceBaselineReady) {
            insideGeofenceIds = currentInside
            geofenceBaselineReady = true
            return
        }

        val entered = currentInside - insideGeofenceIds
        val exited = insideGeofenceIds - currentInside
        insideGeofenceIds = currentInside

        entered.forEach { zoneId ->
            val zone = activeZones.firstOrNull { it.id == zoneId } ?: return@forEach
            if (zone.notifyOnEnter) {
                repository.recordAlert(
                    family = family,
                    actorName = actorName,
                    title = "$actorName tiba di ${zone.name}",
                    body = "$actorName memasuki zona aman ${zone.name} (${zone.parsedZoneType().label}).",
                    alertType = AlertType.GEOFENCE_ENTER,
                    zoneName = zone.name
                )
            }
        }

        exited.forEach { zoneId ->
            val zone = activeZones.firstOrNull { it.id == zoneId } ?: return@forEach
            if (zone.notifyOnExit) {
                repository.recordAlert(
                    family = family,
                    actorName = actorName,
                    title = "$actorName keluar dari ${zone.name}",
                    body = "$actorName meninggalkan zona aman ${zone.name}. Periksa lokasi live sekarang.",
                    alertType = AlertType.GEOFENCE_EXIT,
                    zoneName = zone.name
                )
            }
        }
    }

    // --- MAP CONTROLS ---

    fun setMapStyle(mode: MapStyleMode) {
        _uiState.update { it.copy(mapStyle = mode) }
    }

    fun zoomIn() {
        _uiState.update { it.copy(zoom = (it.zoom + 1f).coerceAtMost(18.5f)) }
    }

    fun zoomOut() {
        _uiState.update { it.copy(zoom = (it.zoom - 1f).coerceAtLeast(10f)) }
    }

    fun panMapBy(dLat: Double, dLng: Double) {
        _uiState.update {
            it.copy(
                centerLat = (it.centerLat + dLat).coerceIn(-85.0, 85.0),
                centerLng = (it.centerLng + dLng).coerceIn(-180.0, 180.0)
            )
        }
    }

    fun toggleFullscreenMap() {
        _uiState.update { it.copy(isFullscreenMap = !it.isFullscreenMap) }
    }

    fun selectMember(member: FamilyMember) {
        _uiState.update {
            it.copy(
                selectedMemberUid = member.uid,
                centerLat = member.latitude,
                centerLng = member.longitude
            )
        }
    }

    fun recenterOnSelectedOrSelf() {
        val members = (membersState.value as? UiState.Success)?.data.orEmpty()
        val selected = members.firstOrNull { it.uid == _uiState.value.selectedMemberUid }
        val loc = lastDeviceLocation
        val lat = selected?.latitude ?: loc?.latitude ?: _uiState.value.centerLat
        val lng = selected?.longitude ?: loc?.longitude ?: _uiState.value.centerLng
        _uiState.update { it.copy(centerLat = lat, centerLng = lng, zoom = 16f) }
    }

    fun focusCoordinate(lat: Double, lng: Double) {
        _uiState.update {
            it.copy(
                centerLat = lat,
                centerLng = lng,
                zoom = 16.5f,
                activeSheet = HubSheetDestination.NONE
            )
        }
    }

    fun openSheet(destination: HubSheetDestination) {
        _uiState.update { it.copy(activeSheet = destination, isPickingGeofenceLocation = false) }
    }

    fun closeSheet() {
        _uiState.update { it.copy(activeSheet = HubSheetDestination.NONE) }
    }

    fun startPickGeofenceOnMap() {
        _uiState.update {
            it.copy(
                activeSheet = HubSheetDestination.NONE,
                isPickingGeofenceLocation = true,
                statusBanner = "Ketuk titik di peta untuk memilih pusat Zona Aman."
            )
        }
    }

    fun onMapCoordinatePicked(lat: Double, lng: Double) {
        if (!_uiState.value.isPickingGeofenceLocation) return
        _uiState.update {
            it.copy(
                isPickingGeofenceLocation = false,
                pickedGeoLat = lat,
                pickedGeoLng = lng,
                activeSheet = HubSheetDestination.GEOFENCE
            )
        }
    }

    fun cancelPickGeofenceOnMap() {
        _uiState.update {
            it.copy(isPickingGeofenceLocation = false, activeSheet = HubSheetDestination.GEOFENCE)
        }
    }

    fun clearBanners() {
        _uiState.update { it.copy(statusBanner = null, errorBanner = null) }
    }

    // --- FAMILY ONBOARDING & ADMIN ACTIONS ---

    fun createFamily(familyName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            val loc = lastDeviceLocation ?: locationManager.fetchSingleLocation()
            val lat = loc?.latitude ?: -6.5971
            val lng = loc?.longitude ?: 106.8060
            val result = repository.createFamily(
                familyName = familyName,
                adminName = currentUserName,
                adminEmail = currentUserEmail,
                photoUrl = currentUserPhotoUrl,
                deviceModel = locationManager.readDeviceModel(),
                latitude = lat,
                longitude = lng,
                batteryPercent = locationManager.readBatteryPercent(),
                networkLabel = locationManager.readNetworkLabel()
            )
            result.onSuccess { familyId ->
                _selectedFamilyId.value = familyId
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        centerLat = lat,
                        centerLng = lng,
                        statusBanner = "Grup keluarga berhasil dibuat. Anda adalah Admin Utama."
                    )
                }
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, errorBanner = e.message) }
            }
        }
    }

    fun acceptEmailInvite(invite: EmailInvite) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            val loc = lastDeviceLocation ?: locationManager.fetchSingleLocation()
            val result = repository.acceptEmailInvite(
                invite = invite,
                displayName = currentUserName,
                email = currentUserEmail,
                photoUrl = currentUserPhotoUrl,
                deviceModel = locationManager.readDeviceModel(),
                latitude = loc?.latitude ?: -6.5971,
                longitude = loc?.longitude ?: 106.8060,
                batteryPercent = locationManager.readBatteryPercent(),
                networkLabel = locationManager.readNetworkLabel()
            )
            result.onSuccess { familyId ->
                _selectedFamilyId.value = familyId
                _uiState.update {
                    it.copy(isBusy = false, statusBanner = "Berhasil bergabung ke ${invite.familyName}.")
                }
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, errorBanner = e.message) }
            }
        }
    }

    fun requestJoinByCode(inviteCode: String, role: FamilyRole) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            val result = repository.requestJoinByCode(
                inviteCode = inviteCode,
                requestedRole = role,
                displayName = currentUserName,
                email = currentUserEmail
            )
            result.onSuccess { familyName ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusBanner = "Permintaan gabung ke $familyName terkirim. Menunggu persetujuan Admin Utama."
                    )
                }
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, errorBanner = e.message) }
            }
        }
    }

    fun inviteMemberByEmail(email: String, role: FamilyRole) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.inviteMemberByEmail(fam, currentUserName, email, role)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusBanner = "Undangan Gmail terkirim ke $email (${role.label})."
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = e.message) }
                }
        }
    }

    fun approveJoinRequest(request: JoinRequest) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            repository.approveJoinRequest(fam, request)
                .onSuccess {
                    _uiState.update {
                        it.copy(isBusy = false, statusBanner = "${request.displayName} disetujui bergabung.")
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isBusy = false, errorBanner = e.message) }
                }
        }
    }

    fun rejectJoinRequest(request: JoinRequest) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            repository.rejectJoinRequest(fam.id, request.requesterUid)
        }
    }

    fun updateMemberAccessControl(
        member: FamilyMember,
        role: FamilyRole,
        activeMember: Boolean,
        canShareLocation: Boolean,
        canSendChat: Boolean,
        canStartMeet: Boolean,
        canEditGeofences: Boolean
    ) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            repository.updateMemberAccessControl(
                familyId = fam.id,
                memberUid = member.uid,
                role = role,
                activeMember = activeMember,
                canShareLocation = canShareLocation,
                canSendChat = canSendChat,
                canStartMeet = canStartMeet,
                canEditGeofences = canEditGeofences
            ).onSuccess {
                _uiState.update {
                    it.copy(statusBanner = "Kontrol akses ${member.displayName} diperbarui.")
                }
            }.onFailure { e ->
                _uiState.update { it.copy(errorBanner = e.message) }
            }
        }
    }

    fun removeMember(member: FamilyMember) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            repository.removeMember(fam, member.uid)
                .onSuccess {
                    _uiState.update {
                        it.copy(statusBanner = "${member.displayName} dihapus dari grup keluarga.")
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(errorBanner = e.message) }
                }
        }
    }

    fun toggleMyLiveSharing() {
        val fam = activeFamily.value ?: return
        val members = (membersState.value as? UiState.Success)?.data.orEmpty()
        val me = members.firstOrNull { it.uid == currentUserId } ?: return
        if (!me.canShareLocation) {
            _uiState.update { it.copy(errorBanner = "Admin Utama menonaktifkan izin berbagi lokasi Anda.") }
            return
        }
        viewModelScope.launch {
            val next = !me.liveSharing
            val loc = lastDeviceLocation
            repository.updateMemberLiveLocation(
                familyId = fam.id,
                latitude = loc?.latitude ?: me.latitude,
                longitude = loc?.longitude ?: me.longitude,
                accuracyMeters = loc?.accuracy?.toDouble() ?: me.accuracyMeters,
                batteryPercent = locationManager.readBatteryPercent(),
                networkLabel = locationManager.readNetworkLabel(),
                deviceModel = locationManager.readDeviceModel(),
                currentZoneName = me.currentZoneName,
                liveSharing = next
            )
            _uiState.update {
                it.copy(statusBanner = if (next) "Berbagi lokasi live diaktifkan." else "Berbagi lokasi live dijeda.")
            }
        }
    }

    fun pingMember(member: FamilyMember) {
        val fam = activeFamily.value ?: return
        val members = (membersState.value as? UiState.Success)?.data.orEmpty()
        val me = members.firstOrNull { it.uid == currentUserId }
        val senderName = me?.displayName ?: currentUserName
        viewModelScope.launch {
            if (member.uid == currentUserId) {
                locationManager.playAlertRingtoneAndVibrate()
                repository.recordAlert(
                    family = fam,
                    actorName = senderName,
                    title = "Peringatan Darurat dari $senderName",
                    body = "$senderName mengirim sinyal notifikasi darurat ke seluruh keluarga.",
                    alertType = AlertType.SOS,
                    zoneName = member.currentZoneName.takeIf { it.isNotBlank() }
                ).onSuccess {
                    _uiState.update { it.copy(statusBanner = "Notifikasi darurat dikirim ke seluruh keluarga.") }
                }
            } else {
                repository.triggerMemberPing(fam, member, senderName)
                    .onSuccess {
                        _uiState.update {
                            it.copy(statusBanner = "Notifikasi & suara ping dikirim ke ${member.displayName}.")
                        }
                    }
                    .onFailure { e ->
                        _uiState.update { it.copy(errorBanner = e.message) }
                    }
            }
        }
    }

    // --- GEOFENCES ---

    fun createGeofence(
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        zoneType: ZoneType,
        notifyOnEnter: Boolean,
        notifyOnExit: Boolean
    ) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorBanner = null) }
            repository.createGeofence(
                family = fam,
                name = name,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                zoneType = zoneType,
                notifyOnEnter = notifyOnEnter,
                notifyOnExit = notifyOnExit
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        pickedGeoLat = null,
                        pickedGeoLng = null,
                        statusBanner = "Zona aman \"$name\" ($radiusMeters m) aktif."
                    )
                }
            }.onFailure { e ->
                _uiState.update { it.copy(isBusy = false, errorBanner = e.message) }
            }
        }
    }

    fun toggleGeofenceActive(zone: GeofenceZone) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            repository.toggleGeofenceActive(fam.id, zone.id, !zone.active)
        }
    }

    fun deleteGeofence(zone: GeofenceZone) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            repository.deleteGeofence(fam.id, zone.id)
        }
    }

    // --- CHAT & GOOGLE MEET ---

    fun sendChatMessage(text: String) {
        val fam = activeFamily.value ?: return
        val members = (membersState.value as? UiState.Success)?.data.orEmpty()
        val me = members.firstOrNull { it.uid == currentUserId }
        if (me != null && !me.canSendChat) {
            _uiState.update { it.copy(errorBanner = "Admin Utama membatasi akses kirim chat Anda.") }
            return
        }
        viewModelScope.launch {
            repository.sendMessage(
                family = fam,
                senderName = me?.displayName ?: currentUserName,
                senderRole = me?.parsedRole() ?: FamilyRole.ANAK,
                text = text,
                messageType = MessageType.TEXT
            ).onFailure { e ->
                _uiState.update { it.copy(errorBanner = e.message) }
            }
        }
    }

    fun shareLocationInChat() {
        val fam = activeFamily.value ?: return
        val members = (membersState.value as? UiState.Success)?.data.orEmpty()
        val me = members.firstOrNull { it.uid == currentUserId }
        val lat = lastDeviceLocation?.latitude ?: me?.latitude ?: _uiState.value.centerLat
        val lng = lastDeviceLocation?.longitude ?: me?.longitude ?: _uiState.value.centerLng
        val zone = me?.currentZoneName?.takeIf { it.isNotBlank() } ?: "Lokasi Live"
        viewModelScope.launch {
            repository.sendMessage(
                family = fam,
                senderName = me?.displayName ?: currentUserName,
                senderRole = me?.parsedRole() ?: FamilyRole.ANAK,
                text = "Saya membagikan lokasi live saat ini ($zone): ${"%.5f".format(lat)}, ${"%.5f".format(lng)}",
                messageType = MessageType.LOCATION_PIN,
                latitude = lat,
                longitude = lng
            )
        }
    }

    fun shareGoogleMeetInvite(customUrl: String? = null) {
        val fam = activeFamily.value ?: return
        val members = (membersState.value as? UiState.Success)?.data.orEmpty()
        val me = members.firstOrNull { it.uid == currentUserId }
        if (me != null && !me.canStartMeet) {
            _uiState.update { it.copy(errorBanner = "Admin Utama membatasi akses Google Meet Anda.") }
            return
        }
        val meetUrl = customUrl?.trim()?.takeIf { it.startsWith("https://meet.google.com/") }
            ?: fam.meetUrl.ifBlank { "https://meet.google.com/new" }
        viewModelScope.launch {
            repository.sendMessage(
                family = fam,
                senderName = me?.displayName ?: currentUserName,
                senderRole = me?.parsedRole() ?: FamilyRole.ANAK,
                text = "Panggilan video Google Meet keluarga dimulai. Ketuk untuk bergabung bersama!",
                messageType = MessageType.MEET_INVITE,
                meetUrl = meetUrl
            ).onSuccess {
                _uiState.update { it.copy(statusBanner = "Undangan Google Meet dikirim ke chat keluarga.") }
            }
        }
    }

    fun updateFamilyMeetUrl(meetUrl: String) {
        val fam = activeFamily.value ?: return
        viewModelScope.launch {
            repository.updateFamilyMeetUrl(fam.id, meetUrl)
                .onSuccess {
                    _uiState.update { it.copy(statusBanner = "Tautan Google Meet keluarga diperbarui.") }
                }
        }
    }

    private companion object {
        const val TAG = "HubVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
