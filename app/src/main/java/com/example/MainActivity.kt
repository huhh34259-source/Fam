package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.firebase.FamilyRepository
import com.example.data.model.EmailInvite
import com.example.data.model.FamilyGroup
import com.example.data.model.UiState
import com.example.location.LocationAndTelemetryManager
import com.example.notifications.FamilyNotificationHelper
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FamilyOnboardingScreen
import com.example.ui.screens.HubDashboardScreen
import com.example.ui.theme.HubKeluargaTheme
import com.example.ui.viewmodel.HubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FamilyNotificationHelper.ensureChannel(this)
        setContent {
            HubKeluargaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedHubContent(user = user)
        }
    }
}

@Composable
private fun AuthenticatedHubContent(user: FirebaseUser) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: HubViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repository = FamilyRepository(db)
                val locationManager = LocationAndTelemetryManager(app)
                HubViewModel(
                    repository = repository,
                    locationManager = locationManager,
                    currentUserId = user.uid,
                    currentUserEmail = user.email ?: "${user.uid}@gmail.com",
                    currentUserName = user.displayName ?: (user.email?.substringBefore("@") ?: "Anggota"),
                    currentUserPhotoUrl = user.photoUrl?.toString(),
                    onShowSystemNotification = { notifId, title, body ->
                        FamilyNotificationHelper.showFamilyNotification(appContext, notifId, title, body)
                    }
                )
            }
        }
    )

    val permissionsToRequest = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val locGranted = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        viewModel.onLocationPermissionResult(locGranted)
    }

    LaunchedEffect(user.uid) {
        permissionLauncher.launch(permissionsToRequest)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val familiesState by viewModel.myFamiliesState.collectAsStateWithLifecycle()
    val activeFamily by viewModel.activeFamily.collectAsStateWithLifecycle()
    val pendingInvitesState by viewModel.pendingInvitesState.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val geofencesState by viewModel.geofencesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val joinRequestsState by viewModel.joinRequestsState.collectAsStateWithLifecycle()

    val pendingInvites: List<EmailInvite> =
        (pendingInvitesState as? UiState.Success)?.data.orEmpty()

    val performSignOut: () -> Unit = {
        signOut(credentialManager = credentialManager, scope = scope)
    }

    when (val famState = familiesState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Menghubungkan ke Hub Keluarga...")
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Gagal memuat data keluarga",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = famState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = performSignOut) {
                        Text("Keluar & Coba Lagi")
                    }
                }
            }
        }

        is UiState.Success<List<FamilyGroup>> -> {
            val currentFamily = activeFamily
            if (currentFamily == null) {
                FamilyOnboardingScreen(
                    userEmail = viewModel.currentUserEmail,
                    userName = viewModel.currentUserName,
                    pendingInvites = pendingInvites,
                    isBusy = uiState.isBusy,
                    statusBanner = uiState.statusBanner,
                    errorBanner = uiState.errorBanner,
                    onCreateFamily = viewModel::createFamily,
                    onAcceptEmailInvite = viewModel::acceptEmailInvite,
                    onRequestJoinByCode = viewModel::requestJoinByCode,
                    onSignOut = performSignOut
                )
            } else {
                HubDashboardScreen(
                    uiState = uiState,
                    family = currentFamily,
                    currentUserId = viewModel.currentUserId,
                    currentUserEmail = viewModel.currentUserEmail,
                    currentUserPhotoUrl = viewModel.currentUserPhotoUrl,
                    membersState = membersState,
                    geofencesState = geofencesState,
                    messagesState = messagesState,
                    alertsState = alertsState,
                    joinRequestsState = joinRequestsState,
                    onRequestLocationPermission = { permissionLauncher.launch(permissionsToRequest) },
                    onMapStyleChange = viewModel::setMapStyle,
                    onZoomIn = viewModel::zoomIn,
                    onZoomOut = viewModel::zoomOut,
                    onRecenter = viewModel::recenterOnSelectedOrSelf,
                    onToggleFullscreen = viewModel::toggleFullscreenMap,
                    onPanByLatLng = viewModel::panMapBy,
                    onSelectMember = viewModel::selectMember,
                    onRefreshLocation = viewModel::refreshSelectedOrMyLocation,
                    onPingMember = viewModel::pingMember,
                    onToggleMyLiveSharing = viewModel::toggleMyLiveSharing,
                    onOpenSheet = viewModel::openSheet,
                    onCloseSheet = viewModel::closeSheet,
                    onPickCoordinate = viewModel::onMapCoordinatePicked,
                    onCancelPick = viewModel::cancelPickGeofenceOnMap,
                    onStartPickGeofence = viewModel::startPickGeofenceOnMap,
                    onSendMessage = viewModel::sendChatMessage,
                    onShareLocationInChat = viewModel::shareLocationInChat,
                    onShareGoogleMeet = { viewModel.shareGoogleMeetInvite() },
                    onUpdateMeetUrl = viewModel::updateFamilyMeetUrl,
                    onCreateGeofence = viewModel::createGeofence,
                    onToggleGeofenceActive = viewModel::toggleGeofenceActive,
                    onDeleteGeofence = viewModel::deleteGeofence,
                    onInviteByEmail = viewModel::inviteMemberByEmail,
                    onApproveJoinRequest = viewModel::approveJoinRequest,
                    onRejectJoinRequest = viewModel::rejectJoinRequest,
                    onUpdateAccessControl = viewModel::updateMemberAccessControl,
                    onRemoveMember = viewModel::removeMember,
                    onFocusCoordinate = viewModel::focusCoordinate,
                    onClearBanners = viewModel::clearBanners,
                    onSignOut = performSignOut
                )
            }
        }
    }
}
