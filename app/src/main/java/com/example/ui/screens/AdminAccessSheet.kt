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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.FamilyGroup
import com.example.data.model.FamilyMember
import com.example.data.model.FamilyRole
import com.example.data.model.JoinRequest
import com.example.ui.components.roleAccentColor
import com.example.ui.theme.CobaltContainer
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.SafeEmeraldContainer

@Composable
fun AdminAccessSheet(
    family: FamilyGroup,
    isAdmin: Boolean,
    members: List<FamilyMember>,
    joinRequests: List<JoinRequest>,
    onInviteByEmail: (String, FamilyRole) -> Unit,
    onApproveRequest: (JoinRequest) -> Unit,
    onRejectRequest: (JoinRequest) -> Unit,
    onUpdateAccess: (FamilyMember, FamilyRole, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onRemoveMember: (FamilyMember) -> Unit,
    onUpdateMeetUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var inviteEmail by remember { mutableStateOf("") }
    var inviteRole by remember { mutableStateOf(FamilyRole.IBU) }
    var meetUrlDraft by remember(family.meetUrl) { mutableStateOf(family.meetUrl) }
    var copiedBanner by remember { mutableStateOf(false) }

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
                imageVector = Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = CobaltPrimary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "Kontrol Akses Admin Utama",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Admin: ${family.adminEmail}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Family Invite Code Card
        Card(
            colors = CardDefaults.cardColors(containerColor = CobaltContainer.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Kode Undangan Keluarga",
                        style = MaterialTheme.typography.labelMedium,
                        color = CobaltPrimary
                    )
                    Text(
                        text = family.inviteCode,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = CobaltPrimary
                    )
                    if (copiedBanner) {
                        Text(
                            text = "Kode disalin ke papan klip!",
                            style = MaterialTheme.typography.labelSmall,
                            color = SafeEmerald
                        )
                    }
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(family.inviteCode))
                        copiedBanner = true
                    },
                    modifier = Modifier.testTag("copy_invite_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Salin kode keluarga",
                        tint = CobaltPrimary
                    )
                }
            }
        }

        if (isAdmin) {
            // Invite Family Member via Gmail
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PersonAdd, null, tint = SafeEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Undang Anggota via Akun Gmail",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = inviteEmail,
                        onValueChange = { inviteEmail = it },
                        label = { Text("Email Gmail (Ibu / Bapak / Anak)") },
                        placeholder = { Text("contoh: ibu.keluarga@gmail.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_invite_email_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(FamilyRole.IBU, FamilyRole.BAPAK, FamilyRole.ANAK).forEach { role ->
                            FilterChip(
                                selected = inviteRole == role,
                                onClick = { inviteRole = role },
                                label = { Text(role.label) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (inviteEmail.isNotBlank()) {
                                onInviteByEmail(inviteEmail, inviteRole)
                                inviteEmail = ""
                            }
                        },
                        enabled = inviteEmail.contains("@"),
                        colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_send_invite_button")
                    ) {
                        Text("Kirim Undangan Gmail", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Pending Join Requests
            if (joinRequests.isNotEmpty()) {
                Text(
                    text = "Permintaan Gabung Menunggu Persetujuan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CobaltPrimary
                )
                joinRequests.forEach { req ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SafeEmeraldContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${req.displayName} (${FamilyRole.fromRaw(req.requestedRole).label})",
                                fontWeight = FontWeight.Bold
                            )
                            Text(text = req.email, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApproveRequest(req) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SafeEmerald),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Setujui")
                                }
                                OutlinedButton(
                                    onClick = { onRejectRequest(req) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Tolak")
                                }
                            }
                        }
                    }
                }
            }

            // Family Google Meet Room Link Config
            OutlinedTextField(
                value = meetUrlDraft,
                onValueChange = { meetUrlDraft = it },
                label = { Text("Tautan Google Meet Tetap Keluarga") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { onUpdateMeetUrl(meetUrlDraft) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Tautan Google Meet")
            }
        }

        HorizontalDivider()
        Text(
            text = "Izin & Peran Anggota Keluarga (${members.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        members.forEach { member ->
            val role = member.parsedRole()
            val accent = roleAccentColor(role)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = member.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = accent.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = role.label,
                                        color = accent,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = member.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isAdmin && member.uid != family.adminUid) {
                            IconButton(onClick = { onRemoveMember(member) }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Hapus anggota"
                                )
                            }
                        }
                    }

                    if (isAdmin && member.uid != family.adminUid) {
                        // Role Assignment
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(FamilyRole.IBU, FamilyRole.BAPAK, FamilyRole.ANAK).forEach { r ->
                                FilterChip(
                                    selected = role == r,
                                    onClick = {
                                        onUpdateAccess(
                                            member, r, member.activeMember,
                                            member.canShareLocation, member.canSendChat,
                                            member.canStartMeet, member.canEditGeofences
                                        )
                                    },
                                    label = { Text(r.label) }
                                )
                            }
                        }

                        PermissionToggleRow(
                            label = "Akses Anggota Aktif",
                            checked = member.activeMember,
                            onCheckedChange = {
                                onUpdateAccess(
                                    member, role, it, member.canShareLocation,
                                    member.canSendChat, member.canStartMeet, member.canEditGeofences
                                )
                            }
                        )
                        PermissionToggleRow(
                            label = "Izinkan Bagikan Lokasi Live",
                            checked = member.canShareLocation,
                            onCheckedChange = {
                                onUpdateAccess(
                                    member, role, member.activeMember, it,
                                    member.canSendChat, member.canStartMeet, member.canEditGeofences
                                )
                            }
                        )
                        PermissionToggleRow(
                            label = "Izinkan Kirim Chat",
                            checked = member.canSendChat,
                            onCheckedChange = {
                                onUpdateAccess(
                                    member, role, member.activeMember, member.canShareLocation,
                                    it, member.canStartMeet, member.canEditGeofences
                                )
                            }
                        )
                        PermissionToggleRow(
                            label = "Izinkan Mulai Google Meet",
                            checked = member.canStartMeet,
                            onCheckedChange = {
                                onUpdateAccess(
                                    member, role, member.activeMember, member.canShareLocation,
                                    member.canSendChat, it, member.canEditGeofences
                                )
                            }
                        )
                        PermissionToggleRow(
                            label = "Izinkan Kelola Geofencing",
                            checked = member.canEditGeofences,
                            onCheckedChange = {
                                onUpdateAccess(
                                    member, role, member.activeMember, member.canShareLocation,
                                    member.canSendChat, member.canStartMeet, it
                                )
                            }
                        )
                    } else {
                        Text(
                            text = if (member.uid == family.adminUid) "Admin Utama memiliki kontrol penuh."
                            else "Akses: ${if (member.activeMember) "Aktif" else "Ditangguhkan"} • Lokasi: ${if (member.canShareLocation) "Ya" else "Tidak"} • Chat: ${if (member.canSendChat) "Ya" else "Tidak"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PermissionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
