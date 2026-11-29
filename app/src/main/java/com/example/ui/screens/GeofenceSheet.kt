package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FamilyMember
import com.example.data.model.GeofenceZone
import com.example.data.model.ZoneType
import com.example.location.LocationAndTelemetryManager
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafeEmeraldContainer
import kotlin.math.roundToInt

@Composable
fun GeofenceSheet(
    geofences: List<GeofenceZone>,
    members: List<FamilyMember>,
    canEdit: Boolean,
    defaultLat: Double,
    defaultLng: Double,
    onPickOnMap: () -> Unit,
    onCreateGeofence: (String, Double, Double, Int, ZoneType, Boolean, Boolean) -> Unit,
    onToggleActive: (GeofenceZone) -> Unit,
    onDeleteGeofence: (GeofenceZone) -> Unit,
    modifier: Modifier = Modifier
) {
    var zoneName by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(ZoneType.SCHOOL) }
    var radiusMeters by remember { mutableFloatStateOf(250f) }
    var notifyEnter by remember { mutableStateOf(true) }
    var notifyExit by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = SafeEmerald,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "Geofencing & Zona Aman",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pantau keluar-masuk zona secara real-time dengan notifikasi instan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Existing Geofences
        if (geofences.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Belum ada zona aman geofencing. Tambahkan zona Rumah, Sekolah, atau Kantor di bawah.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            geofences.forEach { zone ->
                val insideMembers = members.filter { m ->
                    LocationAndTelemetryManager.haversineMeters(
                        m.latitude, m.longitude, zone.latitude, zone.longitude
                    ) <= zone.radiusMeters.toDouble()
                }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (zone.active) SafeEmeraldContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${zone.name} (${zone.parsedZoneType().label})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Radius ${zone.radiusMeters} m • ${"%.4f".format(zone.latitude)}, ${"%.4f".format(zone.longitude)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (canEdit) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = zone.active,
                                        onCheckedChange = { onToggleActive(zone) }
                                    )
                                    IconButton(onClick = { onDeleteGeofence(zone) }) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Hapus zona"
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (insideMembers.isEmpty()) "Saat ini tidak ada anggota di dalam zona"
                            else "Di dalam zona: ${insideMembers.joinToString { it.displayName }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (insideMembers.isNotEmpty()) SafeEmerald
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (canEdit) {
            HorizontalDivider()
            Text(
                text = "Tambah Zona Aman Baru",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = zoneName,
                onValueChange = { zoneName = it },
                label = { Text("Nama Zona (mis. Sekolah Anak, Rumah)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("geofence_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ZoneType.entries.forEach { zType ->
                    FilterChip(
                        selected = selectedType == zType,
                        onClick = { selectedType = zType },
                        label = { Text(zType.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Titik pusat: ${"%.5f".format(defaultLat)}, ${"%.5f".format(defaultLng)}",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onPickOnMap,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("pick_geofence_on_map_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Pilih di Peta")
                }
            }

            Column {
                Text(
                    text = "Radius Pengawasan: ${radiusMeters.roundToInt()} meter",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = radiusMeters,
                    onValueChange = { radiusMeters = it },
                    valueRange = 100f..2500f,
                    steps = 23
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notif saat masuk zona", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = notifyEnter, onCheckedChange = { notifyEnter = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notif saat keluar zona", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = notifyExit, onCheckedChange = { notifyExit = it })
            }

            Button(
                onClick = {
                    if (zoneName.isNotBlank()) {
                        onCreateGeofence(
                            zoneName,
                            defaultLat,
                            defaultLng,
                            radiusMeters.roundToInt(),
                            selectedType,
                            notifyEnter,
                            notifyExit
                        )
                        zoneName = ""
                    }
                },
                enabled = zoneName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_geofence_button")
            ) {
                Text("Simpan Zona Geofencing", fontWeight = FontWeight.SemiBold)
            }
        } else {
            Text(
                text = "Hanya Admin Utama atau anggota yang diberi izin dapat mengubah zona geofencing.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}
