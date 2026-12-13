package com.staticvish.motoconvoy.ui

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.staticvish.motoconvoy.domain.model.ConvoyRole
import com.staticvish.motoconvoy.domain.route.RouteWaypoint
import com.staticvish.motoconvoy.domain.telemetry.RiderTelemetry
import com.staticvish.motoconvoy.simulation.ConvoySnapshot
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun TacticalOsmMapView(
    snapshot: ConvoySnapshot,
    isPlanningMode: Boolean = false,
    plannedPoints: List<RouteWaypoint> = emptyList(),
    onMapTapped: (GeoPoint) -> Unit = {},
    onLocateMe: () -> Unit = {},
    onOpenRouteDialog: () -> Unit = {},
    onTogglePlanningMode: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var hasCenteredOnRider by remember { mutableStateOf(false) }
    val currentOnMapTapped by rememberUpdatedState(onMapTapped)
    val currentIsPlanningMode by rememberUpdatedState(isPlanningMode)

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    isTilesScaledToDpi = true
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)

                    // High-contrast dark tactical filter for OLED dark mode
                    val darkMatrix = ColorMatrix(
                        floatArrayOf(
                            -0.80f, 0f, 0f, 0f, 240f,
                            0f, -0.80f, 0f, 0f, 240f,
                            0f, 0f, -0.80f, 0f, 240f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(darkMatrix))

                    controller.setZoom(14.5)
                    val initialCenter = snapshot.leadRider?.takeIf { it.latitude != 0.0 && it.longitude != 0.0 }?.let { GeoPoint(it.latitude, it.longitude) }
                        ?: snapshot.currentRoute?.takeIf { it.startLat != 0.0 && it.startLng != 0.0 }?.let { GeoPoint(it.startLat, it.startLng) }
                        ?: GeoPoint(3.1390, 101.6869) // Sensible default: Kuala Lumpur
                    controller.setCenter(initialCenter)

                    // Tap event receiver for Interactive Route Planning
                    val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                            if (currentIsPlanningMode) {
                                currentOnMapTapped(p)
                                return true
                            }
                            return false
                        }

                        override fun longPressHelper(p: GeoPoint): Boolean = false
                    })
                    overlayManager.add(0, tapOverlay)

                    mapViewRef = this
                }
            },
            update = { mapView ->
                mapViewRef = mapView
                val lead = snapshot.leadRider
                if (lead != null && lead.latitude != 0.0 && lead.longitude != 0.0) {
                    val riderPoint = GeoPoint(lead.latitude, lead.longitude)
                    if (!hasCenteredOnRider) {
                        mapView.controller.setZoom(15.0)
                        mapView.controller.setCenter(riderPoint)
                        hasCenteredOnRider = true
                    } else if (lead.speedKmh > 5.0) {
                        mapView.controller.animateTo(riderPoint)
                    }
                } else if (!hasCenteredOnRider && snapshot.currentRoute != null) {
                    val route = snapshot.currentRoute
                    if (route != null && route.startLat != 0.0 && route.startLng != 0.0) {
                        mapView.controller.setZoom(14.0)
                        mapView.controller.setCenter(GeoPoint(route.startLat, route.startLng))
                        hasCenteredOnRider = true
                    }
                }
                updateMapOverlays(context, mapView, snapshot, isPlanningMode, plannedPoints)
            },
            modifier = Modifier.fillMaxSize()
        )

        // Floating Quick Tactical Actions on the Map
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .zIndex(10f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Locate Me Button (GPS)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFF0F172A).copy(alpha = 0.85f))
                    .clickable {
                        onLocateMe()
                        val lead = snapshot.leadRider
                        if (lead != null && lead.latitude != 0.0 && lead.longitude != 0.0) {
                            mapViewRef?.controller?.setZoom(15.5)
                            mapViewRef?.controller?.animateTo(GeoPoint(lead.latitude, lead.longitude))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Locate Me",
                    tint = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                    modifier = Modifier.size(18.dp)
                )
            }

            // Interactive Map Route Planning Toggle
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (isPlanningMode) androidx.compose.ui.graphics.Color(0xFF0284C7)
                        else androidx.compose.ui.graphics.Color(0xFF0F172A).copy(alpha = 0.85f)
                    )
                    .clickable { onTogglePlanningMode() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlanningMode) Icons.Default.Close else Icons.Default.EditLocationAlt,
                    contentDescription = if (isPlanningMode) "Exit Plan" else "Plan on Map",
                    tint = if (isPlanningMode) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFF34D399),
                    modifier = Modifier.size(18.dp)
                )
            }

            // Route Picker / Manager Button
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color(0xFF0F172A).copy(alpha = 0.85f))
                    .clickable { onOpenRouteDialog() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Map,
                    contentDescription = "Set Route",
                    tint = androidx.compose.ui.graphics.Color(0xFFF59E0B),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mapViewRef?.onDetach()
        }
    }
}

private fun updateMapOverlays(
    context: Context,
    mapView: MapView,
    snapshot: ConvoySnapshot,
    isPlanningMode: Boolean,
    plannedPoints: List<RouteWaypoint>
) {
    val overlaysToKeep = mapView.overlays.filter {
        it === mapView.overlayManager.tilesOverlay || it is MapEventsOverlay
    }
    mapView.overlays.clear()
    mapView.overlays.addAll(overlaysToKeep)

    // Option A: Interactive Planning Mode Overlays
    if (isPlanningMode) {
        if (plannedPoints.size >= 2) {
            val plannedPolyline = Polyline(mapView).apply {
                outlinePaint.color = Color.rgb(0, 229, 255) // Electric Cyan
                outlinePaint.strokeWidth = 9f
                outlinePaint.isAntiAlias = true
                setPoints(plannedPoints.map { GeoPoint(it.latitude, it.longitude) })
            }
            mapView.overlays.add(plannedPolyline)
        }

        plannedPoints.forEachIndexed { index, wp ->
            val marker = Marker(mapView).apply {
                position = GeoPoint(wp.latitude, wp.longitude)
                title = wp.name
                icon = when {
                    wp.isMeetup || index == 0 -> createMeetupMarkerIcon(context, "S")
                    wp.isRegroup || (index == plannedPoints.size - 1 && plannedPoints.size > 1 && wp.isRegroup) -> createRegroupMarkerIcon(context, "F")
                    else -> createWaypointMarkerIcon(context, "W$index")
                }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
            mapView.overlays.add(marker)
        }
        mapView.invalidate()
        return
    }

    // Normal Mode: Draw Saved / Active Route Polyline & Waypoints
    val waypoints = snapshot.currentRoute?.waypoints ?: emptyList()
    if (waypoints.isNotEmpty()) {
        val plannedRoutePolyline = Polyline(mapView).apply {
            outlinePaint.color = Color.rgb(245, 158, 11) // Amber route line
            outlinePaint.strokeWidth = 7f
            outlinePaint.isAntiAlias = true
            setPoints(waypoints.map { GeoPoint(it.latitude, it.longitude) })
        }
        mapView.overlays.add(plannedRoutePolyline)

        // Add Meetup and Regroup pins
        waypoints.forEachIndexed { index, wp ->
            if (wp.isMeetup || wp.isRegroup) {
                val wpMarker = Marker(mapView).apply {
                    position = GeoPoint(wp.latitude, wp.longitude)
                    title = wp.name
                    icon = if (wp.isMeetup) createMeetupMarkerIcon(context, "S") else createRegroupMarkerIcon(context, "F")
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                }
                mapView.overlays.add(wpMarker)
            } else {
                val wpMarker = Marker(mapView).apply {
                    position = GeoPoint(wp.latitude, wp.longitude)
                    title = wp.name
                    icon = createWaypointMarkerIcon(context, "W$index")
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                }
                mapView.overlays.add(wpMarker)
            }
        }
    }

    if (snapshot.riders.isEmpty()) return

    // Draw Convoy Formation Polyline
    if (snapshot.riders.size > 1) {
        val polyline = Polyline(mapView).apply {
            outlinePaint.color = Color.CYAN
            outlinePaint.strokeWidth = 6f
            outlinePaint.isAntiAlias = true
            val geoPoints = snapshot.riders.map { GeoPoint(it.latitude, it.longitude) }
            setPoints(geoPoints)
        }
        mapView.overlays.add(polyline)
    }

    // Draw Rider Tactical Markers
    snapshot.riders.forEach { rider ->
        val marker = Marker(mapView).apply {
            position = GeoPoint(rider.latitude, rider.longitude)
            title = "${rider.riderName} (${rider.role.title})"
            snippet = "${rider.bikeModel} • ${rider.speedKmh.toInt()} km/h"
            icon = createTacticalMarkerIcon(context, rider)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            rotation = rider.bearingDegrees.toFloat()
        }
        mapView.overlays.add(marker)
    }

    // Refresh Overlays Canvas
    mapView.invalidate()
}

private fun createMeetupMarkerIcon(context: Context, label: String = "S"): Drawable {
    val sizePx = 68
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { isAntiAlias = true }

    // Emerald Green Circle
    paint.color = Color.rgb(16, 185, 129)
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.42f, paint)

    // Dark Border
    paint.color = Color.rgb(15, 23, 42)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 5f
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.42f, paint)

    // Center text label
    paint.style = Paint.Style.FILL
    paint.color = Color.WHITE
    paint.textSize = 24f
    paint.isFakeBoldText = true
    paint.textAlign = Paint.Align.CENTER
    val yPos = (sizePx / 2f) - ((paint.descent() + paint.ascent()) / 2)
    canvas.drawText(label, sizePx / 2f, yPos, paint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createRegroupMarkerIcon(context: Context, label: String = "F"): Drawable {
    val sizePx = 68
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { isAntiAlias = true }

    // Coral Red Circle
    paint.color = Color.rgb(239, 68, 68)
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.42f, paint)

    // Dark Border
    paint.color = Color.rgb(15, 23, 42)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 5f
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.42f, paint)

    // Center text label
    paint.style = Paint.Style.FILL
    paint.color = Color.WHITE
    paint.textSize = 24f
    paint.isFakeBoldText = true
    paint.textAlign = Paint.Align.CENTER
    val yPos = (sizePx / 2f) - ((paint.descent() + paint.ascent()) / 2)
    canvas.drawText(label, sizePx / 2f, yPos, paint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createWaypointMarkerIcon(context: Context, label: String): Drawable {
    val sizePx = 64
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { isAntiAlias = true }

    // Amber / Gold Circle
    paint.color = Color.rgb(245, 158, 11)
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.40f, paint)

    // Dark Border
    paint.color = Color.rgb(15, 23, 42)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 5f
    canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx * 0.40f, paint)

    // Center text label
    paint.style = Paint.Style.FILL
    paint.color = Color.WHITE
    paint.textSize = 20f
    paint.isFakeBoldText = true
    paint.textAlign = Paint.Align.CENTER
    val yPos = (sizePx / 2f) - ((paint.descent() + paint.ascent()) / 2)
    canvas.drawText(label, sizePx / 2f, yPos, paint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createTacticalMarkerIcon(context: Context, rider: RiderTelemetry): Drawable {
    val sizePx = 80
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val roleColorInt = when (rider.role) {
        ConvoyRole.LEAD -> Color.rgb(245, 158, 11)        // Gold/Amber
        ConvoyRole.LEFT_FLANK -> Color.rgb(6, 182, 212)    // Cyan
        ConvoyRole.RIGHT_FLANK -> Color.rgb(59, 130, 246)  // Cobalt Blue
        ConvoyRole.SLIDER -> Color.rgb(168, 85, 247)       // Purple
        ConvoyRole.PACK -> Color.rgb(16, 185, 129)         // Emerald
        ConvoyRole.SWEEP -> Color.rgb(239, 68, 68)         // Crimson Red
    }

    val paint = Paint().apply {
        isAntiAlias = true
    }

    val center = sizePx / 2f

    // Emergency beacon pulse halo if SOS
    if (rider.isEmergency) {
        paint.color = Color.argb(120, 239, 68, 68)
        canvas.drawCircle(center, center, center * 0.95f, paint)
    }

    // Outer tactical ring
    paint.color = Color.BLACK
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 6f
    canvas.drawCircle(center, center, center * 0.70f, paint)

    // Filled role circle
    paint.style = Paint.Style.FILL
    paint.color = roleColorInt
    canvas.drawCircle(center, center, center * 0.65f, paint)

    // Heading direction arrow (triangle pointing forward)
    paint.color = Color.WHITE
    val path = Path().apply {
        moveTo(center, center - 18f)
        lineTo(center - 12f, center + 14f)
        lineTo(center, center + 6f)
        lineTo(center + 12f, center + 14f)
        close()
    }
    canvas.drawPath(path, paint)

    return BitmapDrawable(context.resources, bitmap)
}
