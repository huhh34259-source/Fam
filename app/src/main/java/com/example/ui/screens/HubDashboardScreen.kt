package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.FamilyAlert
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyMember
import com.example.data.model.FamilyMessage
import com.example.data.model.FamilyRole
import com.example.data.model.GeofenceZone
import com.example.data.model.JoinRequest
import com.example.data.model.UiState
import com.example.data.model.ZoneType
import com.example.ui.components.FamilyMapView
import com.example.ui.components.roleAccentColor
import com.example.ui.theme.AmberWarningContainer
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafeEmeraldContainer
import com.example.ui.viewmodel.HubMapUiState
import com.example.ui.viewmodel.HubSheetDestination
import com.example.ui.viewmodel.MapStyleMode
import com.google.firebase.Timestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubDashboardScreen(
    uiState: HubMapUiState,
    family: FamilyGroup,
    currentUserId: String,
    currentUserEmail: String,
    currentUserPhotoUrl: String?,
    membersState: UiState<List<FamilyMember>>,
    geofencesState: UiState<List<GeofenceZone>>,
    messagesState: UiState<List<FamilyMessage>>,
    alertsState: UiState<List<FamilyAlert>>,
    joinRequestsState: UiState<List<JoinRequest>>,
    onRequestLocationPermission: () -> Unit,
    onMapStyleChange: (MapStyleMode) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPanByLatLng: (Double, Double) -> Unit,
    onSelectMember: (FamilyMember) -> Unit,
    onRefreshLocation: () -> Unit,
    onPingMember: (FamilyMember) -> Unit,
    onToggleMyLiveSharing: () -> Unit,
    onOpenSheet: (HubSheetDestination) -> Unit,
    onCloseSheet: () -> Unit,
    onPickCoordinate: (Double, Double) -> Unit,
    onCancelPick: () -> Unit,
    onStartPickGeofence: () -> Unit,
    onSendMessage: (String) -> Unit,
    onShareLocationInChat: () -> Unit,
    onShareGoogleMeet: () -> Unit,
    onUpdateMeetUrl: (String) -> Unit,
    onCreateGeofence: (String, Double, Double, Int, ZoneType, Boolean, Boolean) -> Unit,
    onToggleGeofenceActive: (GeofenceZone) -> Unit,
    onDeleteGeofence: (GeofenceZone) -> Unit,
    onInviteByEmail: (String, FamilyRole) -> Unit,
    onApproveJoinRequest: (JoinRequest) -> Unit,
    onRejectJoinRequest: (JoinRequest) -> Unit,
    onUpdateAccessControl: (FamilyMember, FamilyRole, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onRemoveMember: (FamilyMember) -> Unit,
    onFocusCoordinate: (Double, Double) -> Unit,
    onClearBanners: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val geofences = (geofencesState as? UiState.Success)?.data.orEmpty()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
    val joinRequests = (joinRequestsState as? UiState.Success)?.data.orEmpty()

    val selectedMember = members.firstOrNull { it.uid == uiState.selectedMemberUid }
        ?: members.firstOrNull { it.uid == currentUserId }
        ?: members.firstOrNull()
    val me = members.firstOrNull { it.uid == currentUserId }
    val isAdmin = family.adminUid == currentUserId
    var showAccountMenu by remember { mutableStateOf(false) }

    BackHandler(
        enabled = uiState.activeSheet != HubSheetDestination.NONE ||
            uiState.isFullscreenMap ||
            uiState.isPickingGeofenceLocation
    ) {
        when {
            uiState.activeSheet != HubSheetDestination.NONE -> onCloseSheet()
            uiState.isPickingGeofenceLocation -> onCancelPick()
            uiState.isFullscreenMap -> onToggleFullscreen()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        // --- GOOGLE HUB PENCARI STYLE TOP APP BAR ---
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Hub",
                        color = CobaltPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Keluarga",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = if (isAdmin) CobaltContainer else SafeEmeraldContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (isAdmin) "Admin" else (me?.parsedRole()?.label ?: "Anggota"),
                            color = if (isAdmin) CobaltPrimary else SafeEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Alerts Bell
                    IconButton(
                        onClick = { onOpenSheet(HubSheetDestination.ALERTS_LOG) },
                        modifier = Modifier.testTag("header_alerts_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (alerts.isNotEmpty()) {
                                    Badge { Text(alerts.size.coerceAtMost(99).toString()) }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Notifikasi keluarga"
                            )
                        }
                    }

                    // Profile Avatar + Account / Sign-Out Dropdown
                    Box {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(CobaltPrimary)
                                .clickable { showAccountMenu = true }
                                .testTag("header_account_avatar")
                        ) {
                            if (!currentUserPhotoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = currentUserPhotoUrl,
                                    contentDescription = currentUserEmail,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = currentUserEmail.take(1).uppercase(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(family.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            currentUserEmail,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {}
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (me?.liveSharing == true) "Jeda Lokasi Live Saya"
                                        else "Aktifkan Lokasi Live Saya"
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.GpsFixed, null) },
                                onClick = {
                                    showAccountMenu = false
                                    onToggleMyLiveSharing()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Keluar Akun Google") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                                onClick = {
                                    showAccountMenu = false
                                    onSignOut()
                                }
                            )
                        }
                    }
                }
            }
        }

        // --- LIVE MAP UPPER AREA (Matches screenshot proportions) ---
        val mapFraction = if (uiState.isFullscreenMap) 1f else 0.44f
        FamilyMapView(
            centerLat = uiState.centerLat,
            centerLng = uiState.centerLng,
            zoom = uiState.zoom,
            mapStyle = uiState.mapStyle,
            members = members,
            geofences = geofences,
            selectedMemberUid = selectedMember?.uid,
            isFullscreen = uiState.isFullscreenMap,
            isPickingGeofence = uiState.isPickingGeofenceLocation,
            onMapStyleChange = onMapStyleChange,
            onZoomIn = onZoomIn,
            onZoomOut = onZoomOut,
            onRecenter = onRecenter,
            onToggleFullscreen = onToggleFullscreen,
            onOpenSettings = { onOpenSheet(HubSheetDestination.ADMIN_ACCESS) },
            onBackClick = { onRecenter() },
            onPanByLatLng = onPanByLatLng,
            onMemberClick = onSelectMember,
            onPickCoordinate = onPickCoordinate,
            onCancelPick = onCancelPick,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (uiState.isFullscreenMap) Modifier.weight(1f)
                    else Modifier.fillMaxHeight(mapFraction)
                )
        )

        // --- BOTTOM SHEET PANEL (Matches Google Hub Pencari card + action list!) ---
        if (!uiState.isFullscreenMap) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(top = 12.dp, bottom = 16.dp)
                ) {
                    // Permission or Status/Error Banners
                    AnimatedVisibility(visible = !uiState.hasLocationPermission) {
                        Surface(
                            color = AmberWarningContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { onRequestLocationPermission() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Aktifkan izin GPS agar lokasi Anda tampil live",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF7A4F01),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRequestLocationPermission) {
                                    Text("Izinkan")
                                }
                            }
                        }
                    }

                    if (!uiState.statusBanner.isNullOrBlank()) {
                        Surface(
                            color = SafeEmeraldContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { onClearBanners() }
                        ) {
                            Text(
                                text = uiState.statusBanner,
                                color = SafeEmerald,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (!uiState.errorBanner.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { onClearBanners() }
                        ) {
                            Text(
                                text = uiState.errorBanner,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Horizontal Family Members Selector (Ibu, Bapak, Anak, Admin)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(members, key = { it.uid }) { member ->
                            val isSelected = member.uid == selectedMember?.uid
                            val accent = roleAccentColor(member.parsedRole())
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (isSelected) CobaltContainer else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .border(
                                        width = if (isSelected) 1.5.dp else 0.dp,
                                        color = if (isSelected) CobaltPrimary else Color.Transparent,
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                    .clickable { onSelectMember(member) }
                                    .testTag("member_chip_${member.uid}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (member.activeMember && member.liveSharing) SafeEmerald
                                                else Color.Gray
                                            )
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${member.parsedRole().label}: ${member.displayName.split(" ").firstOrNull() ?: member.displayName}",
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) CobaltPrimary else accent
                                    )
                                }
                            }
                        }

                        if (isAdmin) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = SafeEmeraldContainer,
                                    modifier = Modifier
                                        .clickable { onOpenSheet(HubSheetDestination.ADMIN_ACCESS) }
                                        .testTag("add_family_member_chip")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            tint = SafeEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Undang Ibu/Bpk/Anak",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SafeEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Selected Member Card (Directly inspired by "vivo 1919" card in screenshot!)
                    if (selectedMember != null) {
                        SelectedMemberHeroCard(
                            member = selectedMember,
                            isBusy = uiState.isBusy,
                            onRefresh = onRefreshLocation,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    } else if (membersState is UiState.Loading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )

                    // --- ACTION ROWS (Mirroring "Putar suara", "Tandai hilang", etc. in screenshot!) ---
                    HubActionRow(
                        icon = Icons.Default.GraphicEq,
                        title = stringResource(R.string.action_ping_sound),
                        subtitle = if (selectedMember != null && selectedMember.uid != currentUserId) {
                            "Bunyikan notifikasi di perangkat ${selectedMember.displayName}"
                        } else {
                            "Kirim peringatan & bunyi darurat ke seluruh keluarga"
                        },
                        onClick = { selectedMember?.let(onPingMember) },
                        testTag = "action_ping_sound"
                    )

                    HubActionRow(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        title = stringResource(R.string.action_chat),
                        subtitle = if (messages.isEmpty()) {
                            "Mulai chat real-time dengan Ibu, Bapak & Anak"
                        } else {
                            "${messages.size} pesan • Terakhir dari ${messages.last().senderName}"
                        },
                        onClick = { onOpenSheet(HubSheetDestination.CHAT_MEET) },
                        testTag = "action_chat"
                    )

                    HubActionRow(
                        icon = Icons.Default.Videocam,
                        title = stringResource(R.string.action_meet),
                        subtitle = "Panggilan video langsung via Google Meet & bagikan tautan",
                        onClick = {
                            val meetUrl = family.meetUrl.ifBlank { "https://meet.google.com/new" }
                            onShareGoogleMeet()
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(meetUrl))
                                context.startActivity(intent)
                            }
                        },
                        testTag = "action_google_meet"
                    )

                    HubActionRow(
                        icon = Icons.Default.Shield,
                        title = stringResource(R.string.action_geofence),
                        subtitle = "${geofences.count { it.active }} zona aman aktif • ${selectedMember?.currentZoneName?.ifBlank { "Memantau GPS" } ?: "Memantau GPS"}",
                        onClick = { onOpenSheet(HubSheetDestination.GEOFENCE) },
                        testTag = "action_geofence"
                    )

                    HubActionRow(
                        icon = Icons.Default.AdminPanelSettings,
                        title = stringResource(R.string.action_admin_access),
                        subtitle = if (isAdmin) {
                            val pendingText = if (joinRequests.isNotEmpty()) " • ${joinRequests.size} permintaan baru" else ""
                            "Kode: ${family.inviteCode} • Kelola izin & peran anggota$pendingText"
                        } else {
                            "Dikelola oleh Admin Utama (${family.adminEmail})"
                        },
                        onClick = { onOpenSheet(HubSheetDestination.ADMIN_ACCESS) },
                        testTag = "action_admin_access"
                    )
                }
            }
        }
    }

    // --- MODAL BOTTOM SHEETS FOR CHAT+MEET, GEOFENCING, ADMIN ACCESS, ALERTS ---
    if (uiState.activeSheet != HubSheetDestination.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onCloseSheet,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            when (uiState.activeSheet) {
                HubSheetDestination.CHAT_MEET -> {
                    ChatAndMeetSheet(
                        family = family,
                        currentUserId = currentUserId,
                        canSendChat = me?.canSendChat ?: true,
                        canStartMeet = me?.canStartMeet ?: true,
                        messages = messages,
                        onSendMessage = onSendMessage,
                        onShareLocation = onShareLocationInChat,
                        onShareGoogleMeet = onShareGoogleMeet,
                        onFocusCoordinate = onFocusCoordinate,
                        onLaunchMeetUrl = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    )
                }

                HubSheetDestination.GEOFENCE -> {
                    GeofenceSheet(
                        geofences = geofences,
                        members = members,
                        canEdit = isAdmin || (me?.canEditGeofences == true),
                        defaultLat = uiState.pickedGeoLat ?: selectedMember?.latitude ?: uiState.centerLat,
                        defaultLng = uiState.pickedGeoLng ?: selectedMember?.longitude ?: uiState.centerLng,
                        onPickOnMap = onStartPickGeofence,
                        onCreateGeofence = onCreateGeofence,
                        onToggleActive = onToggleGeofenceActive,
                        onDeleteGeofence = onDeleteGeofence
                    )
                }

                HubSheetDestination.ADMIN_ACCESS -> {
                    AdminAccessSheet(
                        family = family,
                        isAdmin = isAdmin,
                        members = members,
                        joinRequests = joinRequests,
                        onInviteByEmail = onInviteByEmail,
                        onApproveRequest = onApproveJoinRequest,
                        onRejectRequest = onRejectJoinRequest,
                        onUpdateAccess = onUpdateAccessControl,
                        onRemoveMember = onRemoveMember,
                        onUpdateMeetUrl = onUpdateMeetUrl
                    )
                }

                HubSheetDestination.ALERTS_LOG -> {
                    AlertsLogSheet(alerts = alerts)
                }

                HubSheetDestination.NONE -> {}
            }
        }
    }
}

@Composable
private fun SelectedMemberHeroCard(
    member: FamilyMember,
    isBusy: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val role = member.parsedRole()
    val roleColor = roleAccentColor(role)
    val relativeSeen = remember(member.lastSeenAt) {
        formatRelativeTime(member.lastSeenAt)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Rounded square device/member preview card (mirrors phone preview thumbnail in screenshot)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (!member.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = member.photoUrl,
                        contentDescription = member.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Smartphone,
                        contentDescription = member.deviceModel,
                        tint = roleColor,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = member.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = roleColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = role.label,
                        color = roleColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = "${member.deviceModel} • $relativeSeen",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SignalCellularAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = member.networkLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (member.batteryPercent >= 80) Icons.Default.BatteryChargingFull
                        else Icons.Default.BatteryStd,
                        contentDescription = null,
                        tint = if (member.batteryPercent <= 20) MaterialTheme.colorScheme.error else SafeEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${member.batteryPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (member.currentZoneName.isNotBlank()) {
                    Text(
                        text = "• ${member.currentZoneName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SafeEmerald,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(
            onClick = onRefresh,
            enabled = !isBusy,
            modifier = Modifier.testTag("refresh_location_button")
        ) {
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Segarkan lokasi live"
                )
            }
        }
    }
}

@Composable
private fun HubActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatRelativeTime(ts: Timestamp?): String {
    if (ts == null) return "Terakhir dilihat baru saja"
    val diff = System.currentTimeMillis() - ts.toDate().time
    if (diff < 60_000L) return "Terakhir dilihat baru saja"
    return DateUtils.getRelativeTimeSpanString(
        ts.toDate().time,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS
    ).toString()
}
