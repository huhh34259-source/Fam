package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.FamilyMember
import com.example.data.model.FamilyRole
import com.example.data.model.GeofenceZone
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.RoleAdminColor
import com.example.ui.theme.RoleAnakColor
import com.example.ui.theme.RoleBapakColor
import com.example.ui.theme.RoleIbuColor
import com.example.ui.theme.SafeEmerald
import com.example.ui.viewmodel.MapStyleMode
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private const val TILE_SIZE_PX = 256.0

@Composable
fun FamilyMapView(
    centerLat: Double,
    centerLng: Double,
    zoom: Float,
    mapStyle: MapStyleMode,
    members: List<FamilyMember>,
    geofences: List<GeofenceZone>,
    selectedMemberUid: String?,
    isFullscreen: Boolean,
    isPickingGeofence: Boolean,
    onMapStyleChange: (MapStyleMode) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackClick: () -> Unit,
    onPanByLatLng: (Double, Double) -> Unit,
    onMemberClick: (FamilyMember) -> Unit,
    onPickCoordinate: (Double, Double) -> Unit,
    onCancelPick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pin_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val intZoom = zoom.roundToInt().coerceIn(2, 18)
    val zoomScaleFactor = 2.0.pow((zoom - intZoom).toDouble())

    BoxWithConstraints(
        modifier = modifier
            .background(
                if (mapStyle == MapStyleMode.PETA) Color(0xFFEAECEF) else Color(0xFF1A252E)
            )
            .clip(RoundedCornerShape(0.dp))
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        val centerWorld = latLngToWorldPx(centerLat, centerLng, zoom.toDouble())

        // Base vector street grid fallback + real online map tiles (Carto Voyager / Esri Satelit)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(zoom, centerLat, centerLng, isPickingGeofence) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val worldSize = TILE_SIZE_PX * 2.0.pow(zoom.toDouble())
                        val newWorldX = (centerWorld.x - dragAmount.x).coerceIn(0.0, worldSize)
                        val newWorldY = (centerWorld.y - dragAmount.y).coerceIn(0.0, worldSize)
                        val (newLat, newLng) = worldPxToLatLng(newWorldX, newWorldY, zoom.toDouble())
                        onPanByLatLng(newLat - centerLat, newLng - centerLng)
                    }
                }
                .pointerInput(zoom, centerLat, centerLng, isPickingGeofence) {
                    detectTapGestures { tapOffset ->
                        if (isPickingGeofence) {
                            val targetWorldX = centerWorld.x + (tapOffset.x - widthPx / 2f)
                            val targetWorldY = centerWorld.y + (tapOffset.y - heightPx / 2f)
                            val (pickedLat, pickedLng) = worldPxToLatLng(
                                targetWorldX,
                                targetWorldY,
                                zoom.toDouble()
                            )
                            onPickCoordinate(pickedLat, pickedLng)
                        }
                    }
                }
        ) {
            // 1. Crisp Google Maps-style vector fallback canvas (instant zero-flicker street grid)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val bgColor = if (mapStyle == MapStyleMode.PETA) Color(0xFFF3F4F6) else Color(0xFF1F2D36)
                val roadMain = if (mapStyle == MapStyleMode.PETA) Color(0xFFFFFFFF) else Color(0xFF334756)
                val roadArtery = if (mapStyle == MapStyleMode.PETA) Color(0xFF9EB5D7) else Color(0xFF456278)
                val parkColor = if (mapStyle == MapStyleMode.PETA) Color(0xFFD9EEDF) else Color(0xFF1E3B2F)
                drawRect(bgColor)

                val gridSpacing = (120f * zoomScaleFactor.toFloat()).coerceIn(64f, 220f)
                val shiftX = (-(centerWorld.x % gridSpacing)).toFloat()
                val shiftY = (-(centerWorld.y % gridSpacing)).toFloat()

                // Subtle park blocks
                var px = shiftX
                var colIdx = 0
                while (px < size.width) {
                    if (colIdx % 3 == 0) {
                        drawRect(
                            color = parkColor.copy(alpha = 0.55f),
                            topLeft = Offset(px + 8f, shiftY + gridSpacing * 0.2f),
                            size = androidx.compose.ui.geometry.Size(gridSpacing * 0.6f, gridSpacing * 0.5f)
                        )
                    }
                    px += gridSpacing
                    colIdx++
                }

                // Secondary streets
                var x = shiftX
                while (x < size.width) {
                    drawLine(roadMain, Offset(x, 0f), Offset(x, size.height), strokeWidth = 5f)
                    x += gridSpacing
                }
                var y = shiftY
                while (y < size.height) {
                    drawLine(roadMain, Offset(0f, y), Offset(size.width, y), strokeWidth = 5f)
                    y += gridSpacing
                }

                // Primary arterial diagonal road (resembling Jl. Raya Bogor in Hub Pencari)
                drawLine(
                    color = roadArtery,
                    start = Offset(size.width * 0.15f, 0f),
                    end = Offset(size.width * 0.78f, size.height),
                    strokeWidth = 14f
                )
            }

            // 2. Real Slippy Map Tiles (CartoDB Voyager for Peta / Esri World Imagery for Satelit)
            val intCenterWorld = latLngToWorldPx(centerLat, centerLng, intZoom.toDouble())
            val centerTileX = floor(intCenterWorld.x / TILE_SIZE_PX).toInt()
            val centerTileY = floor(intCenterWorld.y / TILE_SIZE_PX).toInt()
            val maxTileIndex = (1 shl intZoom) - 1
            val scaledTilePx = (TILE_SIZE_PX * zoomScaleFactor).toFloat()

            val tilesXRadius = (widthPx / (2f * scaledTilePx)).toInt() + 1
            val tilesYRadius = (heightPx / (2f * scaledTilePx)).toInt() + 1

            for (dx in -tilesXRadius..tilesXRadius) {
                for (dy in -tilesYRadius..tilesYRadius) {
                    val tx = ((centerTileX + dx) % (maxTileIndex + 1) + (maxTileIndex + 1)) % (maxTileIndex + 1)
                    val ty = centerTileY + dy
                    if (ty in 0..maxTileIndex) {
                        val tileOriginX = (centerTileX + dx) * TILE_SIZE_PX * zoomScaleFactor
                        val tileOriginY = ty * TILE_SIZE_PX * zoomScaleFactor
                        val screenLeft = (widthPx / 2f + (tileOriginX - centerWorld.x)).roundToInt()
                        val screenTop = (heightPx / 2f + (tileOriginY - centerWorld.y)).roundToInt()
                        val tileUrl = if (mapStyle == MapStyleMode.PETA) {
                            "https://a.basemaps.cartocdn.com/rastertiles/voyager/$intZoom/$tx/$ty.png"
                        } else {
                            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$intZoom/$ty/$tx"
                        }
                        val tileDp = with(density) { (scaledTilePx + 1f).toDp() }
                        AsyncImage(
                            model = tileUrl,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .offset { IntOffset(screenLeft, screenTop) }
                                .size(tileDp)
                        )
                    }
                }
            }

            // 3. Geofence Safe-Zone Circles Overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val metersPerPx = metersPerPixel(centerLat, zoom.toDouble())
                geofences.filter { it.active }.forEach { zone ->
                    val zWorld = latLngToWorldPx(zone.latitude, zone.longitude, zoom.toDouble())
                    val sx = (widthPx / 2f + (zWorld.x - centerWorld.x)).toFloat()
                    val sy = (heightPx / 2f + (zWorld.y - centerWorld.y)).toFloat()
                    val radiusPx = (zone.radiusMeters / metersPerPx).toFloat().coerceIn(24f, 900f)

                    drawCircle(
                        color = SafeEmerald.copy(alpha = 0.16f),
                        radius = radiusPx,
                        center = Offset(sx, sy)
                    )
                    drawCircle(
                        color = SafeEmerald.copy(alpha = 0.8f),
                        radius = radiusPx,
                        center = Offset(sx, sy),
                        style = Stroke(
                            width = 3.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        )
                    )
                }

                // Selected member outer cobalt pulse halo (matching Google Hub Pencari!)
                members.firstOrNull { it.uid == selectedMemberUid }?.let { sel ->
                    val sWorld = latLngToWorldPx(sel.latitude, sel.longitude, zoom.toDouble())
                    val sx = (widthPx / 2f + (sWorld.x - centerWorld.x)).toFloat()
                    val sy = (heightPx / 2f + (sWorld.y - centerWorld.y)).toFloat()
                    drawCircle(
                        color = CobaltPrimary.copy(alpha = 0.22f),
                        radius = 44f * pulseScale,
                        center = Offset(sx, sy)
                    )
                }
            }

            // 4. Geofence Zone Labels
            geofences.filter { it.active }.forEach { zone ->
                val zWorld = latLngToWorldPx(zone.latitude, zone.longitude, zoom.toDouble())
                val sx = (widthPx / 2f + (zWorld.x - centerWorld.x)).roundToInt()
                val sy = (heightPx / 2f + (zWorld.y - centerWorld.y)).roundToInt()
                Surface(
                    color = SafeEmerald.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.offset { IntOffset(sx - 44, sy - 64) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = zone.name,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 5. Family Member Location Pins (matching centered pin aesthetic in screenshot)
            members.forEach { member ->
                val mWorld = latLngToWorldPx(member.latitude, member.longitude, zoom.toDouble())
                val sx = (widthPx / 2f + (mWorld.x - centerWorld.x)).roundToInt()
                val sy = (heightPx / 2f + (mWorld.y - centerWorld.y)).roundToInt()
                val isSelected = member.uid == selectedMemberUid
                val roleColor = roleAccentColor(member.parsedRole())

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset { IntOffset(sx - 56, sy - 72) }
                        .clickable { onMemberClick(member) }
                ) {
                    Surface(
                        color = if (isSelected) CobaltPrimary else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = "${member.parsedRole().label} • ${member.displayName.split(" ").firstOrNull() ?: member.displayName}",
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isSelected) 48.dp else 38.dp)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(
                                width = if (isSelected) 3.dp else 2.dp,
                                color = if (isSelected) CobaltPrimary else roleColor,
                                shape = CircleShape
                            )
                    ) {
                        if (!member.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = member.photoUrl,
                                contentDescription = member.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(2.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(roleColor.copy(alpha = 0.18f))
                            ) {
                                Text(
                                    text = member.displayName.take(1).uppercase(),
                                    color = roleColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isSelected) 17.sp else 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- FLOATING MAP CHROME (Matching Google Hub Pencari screenshot!) ---

        // Top-Left floating Back & Settings circular pills
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("map_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Pusat anggota"
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("map_admin_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Kontrol Akses Admin"
                    )
                }
            }
        }

        // Top-Right Fullscreen button + "Peta | Satelit" segmented toggle (just like screenshot!)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp
            ) {
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .size(42.dp)
                        .testTag("map_fullscreen_button")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        contentDescription = "Layar penuh peta"
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val petaSelected = mapStyle == MapStyleMode.PETA
                    Box(
                        modifier = Modifier
                            .clickable { onMapStyleChange(MapStyleMode.PETA) }
                            .background(
                                if (petaSelected) CobaltPrimary.copy(alpha = 0.12f) else Color.Transparent
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("map_mode_peta")
                    ) {
                        Text(
                            text = stringResource(R.string.map_mode_peta),
                            fontSize = 13.sp,
                            fontWeight = if (petaSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (petaSelected) CobaltPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    val satelitSelected = mapStyle == MapStyleMode.SATELIT
                    Box(
                        modifier = Modifier
                            .clickable { onMapStyleChange(MapStyleMode.SATELIT) }
                            .background(
                                if (satelitSelected) CobaltPrimary.copy(alpha = 0.12f) else Color.Transparent
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("map_mode_satelit")
                    ) {
                        Text(
                            text = stringResource(R.string.map_mode_satelit),
                            fontSize = 13.sp,
                            fontWeight = if (satelitSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (satelitSelected) CobaltPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Bottom-Right Recenter & Stacked + / - Zoom Pill (matching screenshot!)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp
            ) {
                IconButton(
                    onClick = onRecenter,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("map_recenter_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = "Pusatkan lokasi",
                        tint = CobaltPrimary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 4.dp
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onZoomIn,
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("map_zoom_in")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Perbesar peta"
                        )
                    }
                    HorizontalDivider(modifier = Modifier.width(30.dp))
                    IconButton(
                        onClick = onZoomOut,
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("map_zoom_out")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Perkecil peta"
                        )
                    }
                }
            }
        }

        // Geofence coordinate picker banner if active
        if (isPickingGeofence) {
            Surface(
                color = SafeEmerald,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .clickable { onCancelPick() }
            ) {
                Text(
                    text = "Ketuk peta untuk pilih zona aman • Batal",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

fun roleAccentColor(role: FamilyRole): Color = when (role) {
    FamilyRole.ADMIN -> RoleAdminColor
    FamilyRole.IBU -> RoleIbuColor
    FamilyRole.BAPAK -> RoleBapakColor
    FamilyRole.ANAK -> RoleAnakColor
}

private data class WorldPoint(val x: Double, val y: Double)

private fun latLngToWorldPx(lat: Double, lng: Double, zoom: Double): WorldPoint {
    val worldSize = TILE_SIZE_PX * 2.0.pow(zoom)
    val x = (lng + 180.0) / 360.0 * worldSize
    val clampedLat = lat.coerceIn(-85.0511, 85.0511)
    val latRad = Math.toRadians(clampedLat)
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * worldSize
    return WorldPoint(x, y)
}

private fun worldPxToLatLng(worldX: Double, worldY: Double, zoom: Double): Pair<Double, Double> {
    val worldSize = TILE_SIZE_PX * 2.0.pow(zoom)
    val lng = (worldX / worldSize) * 360.0 - 180.0
    val n = PI - 2.0 * PI * (worldY / worldSize)
    val lat = Math.toDegrees(atan(sinh(n)))
    return lat.coerceIn(-85.0, 85.0) to lng.coerceIn(-180.0, 180.0)
}

private fun metersPerPixel(lat: Double, zoom: Double): Double {
    return 156543.03392 * cos(Math.toRadians(lat)) / 2.0.pow(zoom)
}
