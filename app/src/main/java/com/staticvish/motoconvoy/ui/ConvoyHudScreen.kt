package com.staticvish.motoconvoy.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.staticvish.motoconvoy.domain.model.ConvoyRole
import com.staticvish.motoconvoy.domain.route.GoogleMapsLinkParser
import com.staticvish.motoconvoy.domain.route.PlanningPinType
import com.staticvish.motoconvoy.domain.route.RideRoute
import com.staticvish.motoconvoy.domain.route.RouteWaypoint
import com.staticvish.motoconvoy.domain.session.RideSession
import com.staticvish.motoconvoy.domain.telemetry.ConvoySpreadStatus
import com.staticvish.motoconvoy.domain.telemetry.RiderTelemetry
import com.staticvish.motoconvoy.domain.telemetry.SpatialCalculator
import com.staticvish.motoconvoy.location.LocationHelper
import com.staticvish.motoconvoy.simulation.ConvoySimulator
import com.staticvish.motoconvoy.simulation.ConvoySnapshot
import com.staticvish.motoconvoy.storage.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

enum class DisplayMode {
    MAP,
    RADAR
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConvoyHudScreen(
    initialJoinCode: String? = null,
    simulator: ConvoySimulator = remember { ConvoySimulator() }
) {
    val context = LocalContext.current
    val locationHelper = remember { LocationHelper(context) }
    val profileStorage = remember { ProfileStorage(context) }
    val routeStorage = remember { RouteStorage(context) }
    val historyStorage = remember { RideHistoryStorage(context) }

    val snapshot by simulator.snapshot.collectAsState()
    var isSimulating by remember { mutableStateOf(false) }
    var isDemoMode by remember { mutableStateOf(false) }
    var displayMode by remember { mutableStateOf(DisplayMode.MAP) }

    // Dialog Visibilities
    var showSessionDialog by remember { mutableStateOf(false) }
    var showRouteDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(!profileStorage.isConfigured()) }
    var initialDialogTab by remember { mutableIntStateOf(0) }

    // Persistent Profile State
    var riderProfile by remember { mutableStateOf(profileStorage.getProfile()) }

    // Persistent Routes & History
    var savedRoutes by remember { mutableStateOf(routeStorage.getAllRoutes()) }
    var rideHistory by remember { mutableStateOf(historyStorage.getAllHistory()) }

    // Current Session & Route State
    var sessionName by remember { mutableStateOf("Live Convoy Ride") }
    var sessionCode by remember { mutableStateOf(RideSession.generateSessionCode("MOTO")) }
    var selectedRoute by remember { mutableStateOf<RideRoute?>(null) }
    var currentDeviceLat by remember { mutableDoubleStateOf(0.0) }
    var currentDeviceLng by remember { mutableDoubleStateOf(0.0) }

    // Option A: Interactive Tap-on-Map Route Planning State
    var isPlanningMode by remember { mutableStateOf(false) }
    var activePinType by remember { mutableStateOf(PlanningPinType.START) }
    var plannedPoints by remember { mutableStateOf<List<RouteWaypoint>>(emptyList()) }
    var showSaveRouteDialog by remember { mutableStateOf(false) }

    // Helper to sync device GPS location
    fun updateWithGpsFix(lat: Double, lng: Double, speed: Float = 0f, bearing: Float = 0f, time: Long = System.currentTimeMillis()) {
        currentDeviceLat = lat
        currentDeviceLng = lng

        if (selectedRoute == null) {
            val defaultRoute = RideRoute.createRoute(
                name = "Live Location Ride",
                startName = "Device Position",
                startLat = lat,
                startLng = lng
            )
            selectedRoute = defaultRoute
            sessionName = defaultRoute.name
        }

        val user = RiderTelemetry(
            riderId = riderProfile.riderId,
            riderName = riderProfile.name.ifBlank { "Rider" },
            bikeModel = riderProfile.bikeModel.ifBlank { "Motorcycle" },
            role = riderProfile.preferredRole,
            latitude = lat,
            longitude = lng,
            speedKmh = (speed * 3.6).toDouble(),
            bearingDegrees = bearing.toDouble(),
            timestampMs = time
        )
        simulator.updateRealUser(user, selectedRoute)
    }

    // Auto-query device GPS hardware on startup (Zero hardcoded fallback coordinates)
    LaunchedEffect(Unit) {
        val lastKnown = locationHelper.getLastKnownLocation()
        if (lastKnown != null) {
            updateWithGpsFix(lastKnown.latitude, lastKnown.longitude, lastKnown.speed, lastKnown.bearing, lastKnown.time)
        }
        locationHelper.requestSingleUpdate { loc ->
            updateWithGpsFix(loc.latitude, loc.longitude, loc.speed, loc.bearing, loc.time)
        }
    }

    // Deep Linking Handler
    LaunchedEffect(initialJoinCode) {
        if (!initialJoinCode.isNullOrBlank()) {
            sessionCode = initialJoinCode.uppercase()
            initialDialogTab = 1
            showSessionDialog = true
        }
    }

    val activeSession = remember(sessionCode, sessionName, riderProfile.riderId) {
        RideSession(
            sessionCode = sessionCode,
            sessionName = sessionName,
            hostRiderId = riderProfile.riderId
        )
    }

    // Update real user in clean mode when profile changes
    LaunchedEffect(riderProfile, isDemoMode, selectedRoute) {
        if (!isDemoMode && currentDeviceLat != 0.0) {
            val user = RiderTelemetry(
                riderId = riderProfile.riderId,
                riderName = riderProfile.name.ifBlank { "Rider" },
                bikeModel = riderProfile.bikeModel.ifBlank { "Motorcycle" },
                role = riderProfile.preferredRole,
                latitude = selectedRoute?.startLat ?: currentDeviceLat,
                longitude = selectedRoute?.startLng ?: currentDeviceLng,
                speedKmh = 0.0,
                bearingDegrees = selectedRoute?.initialHeading ?: 0.0,
                timestampMs = System.currentTimeMillis()
            )
            simulator.updateRealUser(user, selectedRoute)
        }
    }

    // Demo Simulation loop
    LaunchedEffect(isSimulating, isDemoMode) {
        while (isSimulating && isDemoMode) {
            delay(1500)
            simulator.tick()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17))
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        // App Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).clickable { showRouteDialog = true }) {
                Text(
                    text = "MOTO CONVOY RADAR v1.0",
                    color = Color(0xFF38BDF8),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$sessionCode • $sessionName",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "🗺️", fontSize = 11.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Profile Edit Icon
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E293B))
                        .clickable { showProfileDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Profile",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                }

                // View Mode Switcher: MAP vs RADAR
                Surface(
                    color = if (displayMode == DisplayMode.MAP) Color(0xFF0284C7) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { displayMode = DisplayMode.MAP }
                ) {
                    Text(
                        text = "MAP",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    color = if (displayMode == DisplayMode.RADAR) Color(0xFF0284C7) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { displayMode = DisplayMode.RADAR }
                ) {
                    Text(
                        text = "RADAR",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                // Interactive Route Planning Toggle in Header
                Surface(
                    color = if (isPlanningMode) Color(0xFF0284C7) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable {
                        isPlanningMode = !isPlanningMode
                        if (isPlanningMode) {
                            displayMode = DisplayMode.MAP
                            plannedPoints = emptyList()
                            activePinType = PlanningPinType.START
                        }
                    }
                ) {
                    Text(
                        text = if (isPlanningMode) "✕ EXIT" else "📍 PLAN",
                        color = if (isPlanningMode) Color.White else Color(0xFF34D399),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    color = if (isDemoMode) Color(0xFFD97706) else Color(0xFF065F46),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable {
                        isDemoMode = !isDemoMode
                        isSimulating = isDemoMode
                        simulator.setDemoMode(isDemoMode, selectedRoute)
                    }
                ) {
                    Text(
                        text = if (isDemoMode) "🧪 DEMO" else "● LIVE",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Demo Sandbox Banner (Visible only in Demo Mode)
        AnimatedVisibility(visible = isDemoMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B))
                    .padding(8.dp)
            ) {
                Text(
                    text = "🧪 DEMO SANDBOX MODE (Simulated Convoy)",
                    color = Color(0xFFFDE68A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Generates neutral tactical formations anchored to your active location.",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Top Tactical HUD Bar OR Interactive Route Planning Bar
        if (isPlanningMode) {
            RoutePlanningBar(
                activePinType = activePinType,
                onPinTypeSelected = { activePinType = it },
                pointsCount = plannedPoints.size,
                totalDistanceMeters = SpatialCalculator.calculatePolylineDistanceMeters(
                    plannedPoints.map { Pair(it.latitude, it.longitude) }
                ),
                onUseCurrentGps = {
                    locationHelper.requestSingleUpdate { loc ->
                        val startWp = RouteWaypoint(
                            name = "Start (${String.format(Locale.US, "%.3f, %.3f", loc.latitude, loc.longitude)})",
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            isMeetup = true
                        )
                        plannedPoints = if (plannedPoints.isNotEmpty() && plannedPoints[0].isMeetup) {
                            listOf(startWp) + plannedPoints.drop(1)
                        } else {
                            listOf(startWp) + plannedPoints
                        }
                        activePinType = PlanningPinType.WAYPOINT
                    }
                },
                onUndo = {
                    if (plannedPoints.isNotEmpty()) {
                        plannedPoints = plannedPoints.dropLast(1)
                    }
                },
                onSave = {
                    if (plannedPoints.size >= 2) {
                        showSaveRouteDialog = true
                    }
                },
                onCancel = {
                    isPlanningMode = false
                    plannedPoints = emptyList()
                }
            )
        } else {
            TacticalHudBar(snapshot = snapshot, isDemoMode = isDemoMode)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Main Visual Area: OSM Map vs Tactical Radar Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF111827))
                .border(1.dp, Color(0xFF1F2937), RoundedCornerShape(16.dp))
        ) {
            if (displayMode == DisplayMode.MAP) {
                TacticalOsmMapView(
                    snapshot = snapshot,
                    isPlanningMode = isPlanningMode,
                    plannedPoints = plannedPoints,
                    onMapTapped = { p ->
                        if (isPlanningMode) {
                            val lat = p.latitude
                            val lng = p.longitude
                            when (activePinType) {
                                PlanningPinType.START -> {
                                    val startWp = RouteWaypoint(
                                        name = "Start (${String.format(Locale.US, "%.3f, %.3f", lat, lng)})",
                                        latitude = lat,
                                        longitude = lng,
                                        isMeetup = true
                                    )
                                    plannedPoints = if (plannedPoints.isNotEmpty() && plannedPoints[0].isMeetup) {
                                        listOf(startWp) + plannedPoints.drop(1)
                                    } else {
                                        listOf(startWp) + plannedPoints
                                    }
                                    activePinType = PlanningPinType.WAYPOINT
                                }
                                PlanningPinType.WAYPOINT -> {
                                    val idx = plannedPoints.count { !it.isMeetup && !it.isRegroup } + 1
                                    val wp = RouteWaypoint(
                                        name = "Waypoint $idx",
                                        latitude = lat,
                                        longitude = lng
                                    )
                                    plannedPoints = if (plannedPoints.isNotEmpty() && plannedPoints.last().isRegroup) {
                                        plannedPoints.dropLast(1) + wp + plannedPoints.last()
                                    } else {
                                        plannedPoints + wp
                                    }
                                }
                                PlanningPinType.FINISH -> {
                                    val finishWp = RouteWaypoint(
                                        name = "Finish (${String.format(Locale.US, "%.3f, %.3f", lat, lng)})",
                                        latitude = lat,
                                        longitude = lng,
                                        isRegroup = true
                                    )
                                    plannedPoints = if (plannedPoints.isNotEmpty() && plannedPoints.last().isRegroup) {
                                        plannedPoints.dropLast(1) + finishWp
                                    } else {
                                        plannedPoints + finishWp
                                    }
                                }
                            }
                        }
                    },
                    onLocateMe = {
                        locationHelper.requestSingleUpdate { loc ->
                            updateWithGpsFix(loc.latitude, loc.longitude, loc.speed, loc.bearing, loc.time)
                        }
                    },
                    onOpenRouteDialog = { showRouteDialog = true },
                    onTogglePlanningMode = {
                        isPlanningMode = !isPlanningMode
                        if (isPlanningMode) {
                            displayMode = DisplayMode.MAP
                            plannedPoints = emptyList()
                            activePinType = PlanningPinType.START
                        }
                    }
                )
            } else {
                TacticalRadarCanvas(snapshot = snapshot)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Action Buttons Row: Context-sensitive
        if (isPlanningMode) {
            // Interactive Planning Bottom Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        locationHelper.requestSingleUpdate { loc ->
                            val startWp = RouteWaypoint(
                                name = "Start (${String.format(Locale.US, "%.3f, %.3f", loc.latitude, loc.longitude)})",
                                latitude = loc.latitude,
                                longitude = loc.longitude,
                                isMeetup = true
                            )
                            plannedPoints = if (plannedPoints.isNotEmpty() && plannedPoints[0].isMeetup) {
                                listOf(startWp) + plannedPoints.drop(1)
                            } else {
                                listOf(startWp) + plannedPoints
                            }
                            activePinType = PlanningPinType.WAYPOINT
                        }
                    },
                    modifier = Modifier.weight(1.05f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("My GPS", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = Color.White)
                }

                Button(
                    onClick = {
                        if (plannedPoints.isNotEmpty()) {
                            plannedPoints = plannedPoints.dropLast(1)
                        }
                    },
                    enabled = plannedPoints.isNotEmpty(),
                    modifier = Modifier.weight(0.95f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Undo, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Undo", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = Color.White)
                }

                Button(
                    onClick = { showSaveRouteDialog = true },
                    enabled = plannedPoints.size >= 2,
                    modifier = Modifier.weight(1.05f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Save", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = Color.White)
                }

                Button(
                    onClick = {
                        isPlanningMode = false
                        plannedPoints = emptyList()
                    },
                    modifier = Modifier.weight(0.95f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Exit", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = Color.White)
                }
            }
        } else if (!isDemoMode) {
            // Real Ride Mode Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        initialDialogTab = 0
                        showSessionDialog = true
                    },
                    modifier = Modifier.weight(1.05f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Create", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = {
                        isPlanningMode = true
                        displayMode = DisplayMode.MAP
                        plannedPoints = emptyList()
                        activePinType = PlanningPinType.START
                    },
                    modifier = Modifier.weight(1f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.EditLocationAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Plan", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = {
                        initialDialogTab = 1
                        showSessionDialog = true
                    },
                    modifier = Modifier.weight(0.95f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Login, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Join", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = {
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_SUBJECT, "Join Convoy $sessionName")
                            putExtra(Intent.EXTRA_TEXT, activeSession.generateInviteMessage())
                            type = "text/plain"
                        }
                        val shareChooser = Intent.createChooser(sendIntent, "Share Ride Invite")
                        context.startActivity(shareChooser)
                    },
                    modifier = Modifier.weight(0.95f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Share", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = {
                        isDemoMode = true
                        isSimulating = true
                        simulator.setDemoMode(true, selectedRoute)
                    },
                    modifier = Modifier.weight(0.95f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Demo", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }
            }
        } else {
            // Demo Sandbox Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { isSimulating = !isSimulating },
                    modifier = Modifier.weight(1f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (isSimulating) "Pause" else "Resume", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = { simulator.toggleStretchedPack() },
                    modifier = Modifier.weight(1.05f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (snapshot.spreadStatus == ConvoySpreadStatus.STRETCHED) Color(0xFFB45309) else Color(0xFF1E293B)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Stretch", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = { simulator.toggleEmergencySos() },
                    modifier = Modifier.weight(0.95f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (snapshot.isEmergencyActive) Color(0xFFDC2626) else Color(0xFF1E293B)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("SOS", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = {
                        isDemoMode = false
                        isSimulating = false
                        simulator.setDemoMode(false, selectedRoute)
                    },
                    modifier = Modifier.weight(1f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF475569)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Exit", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isDemoMode) "DEMO CONVOY ROSTER (${snapshot.riders.size})" else "ACTIVE RIDERS (${snapshot.riders.size})",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Text(
                text = "Route: ${selectedRoute?.name ?: "Current Location"}",
                color = Color(0xFF38BDF8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { showRouteDialog = true }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Roster of active riders
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(snapshot.riders, key = { it.riderId }) { rider ->
                RiderRosterItem(rider = rider, leadRider = snapshot.leadRider)
            }
        }
    }

    // First Launch / Profile Setup Dialog
    if (showProfileDialog) {
        RiderProfileDialog(
            currentProfile = riderProfile,
            onDismiss = {
                if (profileStorage.isConfigured()) showProfileDialog = false
            },
            onSaveProfile = { name, bike, role ->
                val updated = profileStorage.saveProfile(name, bike, role)
                riderProfile = updated
                showProfileDialog = false
            }
        )
    }

    // Set Ride Route Dialog (Saved SQLite Routes + Dynamic Plan Creator + Live GPS)
    if (showRouteDialog) {
        SetRouteDialog(
            currentRoute = selectedRoute,
            savedRoutes = savedRoutes,
            currentLat = currentDeviceLat,
            currentLng = currentDeviceLng,
            onDismiss = { showRouteDialog = false },
            onStartPlanOnMap = {
                showRouteDialog = false
                isPlanningMode = true
                displayMode = DisplayMode.MAP
                plannedPoints = emptyList()
                activePinType = PlanningPinType.START
            },
            onRouteSelected = { newRoute ->
                selectedRoute = newRoute
                sessionName = newRoute.name
                simulator.setRoutePreset(newRoute)
                showRouteDialog = false
            },
            onSaveNewRoute = { newRoute ->
                routeStorage.insertRoute(newRoute)
                savedRoutes = routeStorage.getAllRoutes()
                selectedRoute = newRoute
                sessionName = newRoute.name
                simulator.setRoutePreset(newRoute)
                showRouteDialog = false
            },
            onDeleteRoute = { routeId ->
                routeStorage.deleteRoute(routeId)
                savedRoutes = routeStorage.getAllRoutes()
            },
            onUseCurrentGps = {
                locationHelper.requestSingleUpdate { loc ->
                    updateWithGpsFix(loc.latitude, loc.longitude, loc.speed, loc.bearing, loc.time)
                }
                showRouteDialog = false
            }
        )
    }

    // Option A: Save Planned Route Dialog
    if (showSaveRouteDialog) {
        SavePlannedRouteDialog(
            plannedPoints = plannedPoints,
            totalDistanceMeters = SpatialCalculator.calculatePolylineDistanceMeters(
                plannedPoints.map { Pair(it.latitude, it.longitude) }
            ),
            onDismiss = { showSaveRouteDialog = false },
            onConfirmSave = { name, startName, endName ->
                val startPt = plannedPoints.firstOrNull()
                val endPt = plannedPoints.lastOrNull()
                val newRoute = RideRoute(
                    id = "route-${System.currentTimeMillis()}",
                    name = name,
                    subtitle = "User Planned Route",
                    startLocationName = startName,
                    endLocationName = endName,
                    startLat = startPt?.latitude ?: currentDeviceLat,
                    startLng = startPt?.longitude ?: currentDeviceLng,
                    endLat = endPt?.latitude ?: (startPt?.latitude ?: currentDeviceLat),
                    endLng = endPt?.longitude ?: (startPt?.longitude ?: currentDeviceLng),
                    description = "Interactive planned route with ${plannedPoints.size} waypoints",
                    waypoints = plannedPoints,
                    createdAtMs = System.currentTimeMillis()
                )
                routeStorage.insertRoute(newRoute)
                savedRoutes = routeStorage.getAllRoutes()
                selectedRoute = newRoute
                sessionName = newRoute.name
                simulator.setRoutePreset(newRoute)
                showSaveRouteDialog = false
                isPlanningMode = false
                plannedPoints = emptyList()
            }
        )
    }

    // Session Manager & History Dialog
    if (showSessionDialog) {
        SessionManagerDialog(
            initialTab = initialDialogTab,
            currentSessionName = sessionName,
            currentSessionCode = sessionCode,
            currentRiderProfile = riderProfile,
            savedRoutes = savedRoutes,
            rideHistory = rideHistory,
            onDismiss = { showSessionDialog = false },
            onSessionUpdated = { newName, newCode, role, route ->
                sessionName = newName
                sessionCode = newCode
                route?.let {
                    selectedRoute = it
                    simulator.setRoutePreset(it)
                }
                // Record into SQLite ride history
                historyStorage.recordRide(
                    RideHistoryRecord(
                        sessionCode = newCode,
                        sessionName = newName,
                        roleClaimed = role.name,
                        routeName = route?.name ?: "Live Location Ride"
                    )
                )
                rideHistory = historyStorage.getAllHistory()
                showSessionDialog = false
            }
        )
    }
}

@Composable
fun RiderProfileDialog(
    currentProfile: RiderProfile,
    onDismiss: () -> Unit,
    onSaveProfile: (name: String, bikeModel: String, role: ConvoyRole) -> Unit
) {
    var name by remember { mutableStateOf(currentProfile.name) }
    var bike by remember { mutableStateOf(currentProfile.bikeModel) }
    var role by remember { mutableStateOf(currentProfile.preferredRole) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Rider Profile Setup",
                color = Color(0xFF38BDF8),
                fontWeight = FontWeight.Black,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Saved locally on your device for all future convoy rides.",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rider Name / Handle") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true
                )
                OutlinedTextField(
                    value = bike,
                    onValueChange = { bike = it },
                    label = { Text("Motorcycle Make & Model") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true
                )
                Text(
                    text = "Default Convoy Role:",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(ConvoyRole.LEAD, ConvoyRole.SWEEP, ConvoyRole.PACK).forEach { r ->
                        val isSel = role == r
                        Surface(
                            color = if (isSel) Color(0xFF0284C7) else Color(0xFF1E293B),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.clickable { role = r }
                        ) {
                            Text(
                                text = r.title.split("/").first().trim(),
                                fontSize = 10.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && bike.isNotBlank()) {
                        onSaveProfile(name, bike, role)
                    }
                },
                enabled = name.isNotBlank() && bike.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("Save Profile", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Color(0xFF1E293B)
    )
}

@Composable
fun SetRouteDialog(
    currentRoute: RideRoute?,
    savedRoutes: List<RideRoute>,
    currentLat: Double = 0.0,
    currentLng: Double = 0.0,
    onDismiss: () -> Unit,
    onStartPlanOnMap: () -> Unit,
    onRouteSelected: (RideRoute) -> Unit,
    onSaveNewRoute: (RideRoute) -> Unit,
    onDeleteRoute: (String) -> Unit,
    onUseCurrentGps: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    // Plan New Route form
    var newRouteName by remember { mutableStateOf("") }
    var startLocationName by remember { mutableStateOf("") }
    var destinationLocationName by remember { mutableStateOf("") }

    // Google Maps Link Importer State
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    var gmapsUrl by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Manage Ride Routes",
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = Color(0xFF38BDF8),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("SAVED", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("PLAN", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("GMAPS", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text("GPS", fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedTab == 0) {
                    // Saved Routes from SQLite
                    if (savedRoutes.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No saved routes yet.",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap 'PLAN NEW' to create your first route.",
                                color = Color(0xFF64748B),
                                fontSize = 11.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(savedRoutes, key = { it.id }) { route ->
                                val isSelected = currentRoute?.id == route.id
                                Surface(
                                    color = if (isSelected) Color(0xFF0369A1) else Color(0xFF1E293B),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().clickable { onRouteSelected(route) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = route.name,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = "🟢 ${route.startLocationName}",
                                                color = Color(0xFF34D399),
                                                fontSize = 11.sp
                                            )
                                            if (route.endLocationName.isNotBlank()) {
                                                Text(
                                                    text = "🏁 ${route.endLocationName}",
                                                    color = Color(0xFFF87171),
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteRoute(route.id) }) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Delete",
                                                tint = Color(0xFFEF4444),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (selectedTab == 1) {
                    // Option A: Interactive Plan on Map Action
                    Button(
                        onClick = onStartPlanOnMap,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Icon(Icons.Default.EditLocationAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("📍 PLAN ON MAP (Option A)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Text(
                        text = "Tap Start, Waypoints & Finish pins directly on the map with live distance tracking.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider(color = Color(0xFF334155), modifier = Modifier.padding(vertical = 4.dp))

                    // Plan New Route form
                    OutlinedTextField(
                        value = newRouteName,
                        onValueChange = { newRouteName = it },
                        label = { Text("Route Name (e.g. Sunday Morning Twisties)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = startLocationName,
                        onValueChange = { startLocationName = it },
                        label = { Text("Meetup / Start Point Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = destinationLocationName,
                        onValueChange = { destinationLocationName = it },
                        label = { Text("Regroup / Finish Point Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (newRouteName.isNotBlank() && startLocationName.isNotBlank()) {
                                val created = RideRoute.createRoute(
                                    name = newRouteName.trim(),
                                    startName = startLocationName.trim(),
                                    startLat = currentRoute?.startLat ?: 0.0,
                                    startLng = currentRoute?.startLng ?: 0.0,
                                    endName = destinationLocationName.trim(),
                                    endLat = currentRoute?.endLat ?: 0.0,
                                    endLng = currentRoute?.endLng ?: 0.0
                                )
                                onSaveNewRoute(created)
                            }
                        },
                        enabled = newRouteName.isNotBlank() && startLocationName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save & Apply Route", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else if (selectedTab == 2) {
                    // Google Maps Link Importer
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "🔗 Google Maps Link Importer",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Paste any directions or location share link from Google Maps (supports maps.app.goo.gl, goo.gl, and google.com/maps/dir/ links).",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )

                        OutlinedTextField(
                            value = gmapsUrl,
                            onValueChange = {
                                gmapsUrl = it
                                importError = null
                            },
                            label = { Text("Google Maps Link") },
                            placeholder = { Text("https://maps.app.goo.gl/...", color = Color.Gray, fontSize = 11.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            trailingIcon = {
                                TextButton(
                                    onClick = {
                                        val clip = clipboardManager.getText()?.text ?: ""
                                        if (clip.isNotBlank()) {
                                            gmapsUrl = clip
                                            importError = null
                                        }
                                    }
                                ) {
                                    Text("PASTE", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 2
                        )

                        if (importError != null) {
                            Text(
                                text = importError ?: "",
                                color = Color(0xFFEF4444),
                                fontSize = 11.sp
                            )
                        }

                        Button(
                            onClick = {
                                if (gmapsUrl.isNotBlank()) {
                                    isImporting = true
                                    importError = null
                                    coroutineScope.launch(Dispatchers.IO) {
                                        val parsed = GoogleMapsLinkParser.parseUrlWithRedirect(gmapsUrl)
                                        withContext(Dispatchers.Main) {
                                            isImporting = false
                                            if (parsed != null) {
                                                val sLat = parsed.startLat ?: currentLat
                                                val sLng = parsed.startLng ?: currentLng
                                                val fLat = parsed.finishLat ?: sLat
                                                val fLng = parsed.finishLng ?: sLng

                                                val finalWaypoints = if (parsed.waypoints.size >= 2) {
                                                    parsed.waypoints
                                                } else if (parsed.finishLat != null) {
                                                    listOf(
                                                        RouteWaypoint(
                                                            name = parsed.startName.ifBlank { "Live GPS Start" },
                                                            latitude = sLat,
                                                            longitude = sLng,
                                                            isMeetup = true
                                                        ),
                                                        RouteWaypoint(
                                                            name = parsed.finishName.ifBlank { "Destination" },
                                                            latitude = fLat,
                                                            longitude = fLng,
                                                            isRegroup = true
                                                        )
                                                    )
                                                } else {
                                                    emptyList()
                                                }

                                                val route = RideRoute.createRoute(
                                                    name = parsed.routeName.ifBlank { "Google Maps Ride" },
                                                    startName = parsed.startName.ifBlank { "Start" },
                                                    startLat = sLat,
                                                    startLng = sLng,
                                                    endName = parsed.finishName.ifBlank { "Destination" },
                                                    endLat = fLat,
                                                    endLng = fLng,
                                                    waypoints = finalWaypoints
                                                )
                                                onSaveNewRoute(route)
                                            } else {
                                                importError = "Could not parse route coordinates from link. Ensure it is a valid Google Maps link."
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = gmapsUrl.isNotBlank() && !isImporting,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            if (isImporting) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Decoding Route...", color = Color.White, fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import & Apply Route", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    // Live Device GPS Lock
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "Physical Device GPS Anchor",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Centers the map and sets the convoy assembly point directly where your phone is located right now.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Button(
                            onClick = onUseCurrentGps,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Center on Device GPS", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
            }
        },
        containerColor = Color(0xFF1E293B)
    )
}

@Composable
fun SessionManagerDialog(
    initialTab: Int = 0,
    currentSessionName: String,
    currentSessionCode: String,
    currentRiderProfile: RiderProfile,
    savedRoutes: List<RideRoute>,
    rideHistory: List<RideHistoryRecord>,
    onDismiss: () -> Unit,
    onSessionUpdated: (sessionName: String, sessionCode: String, role: ConvoyRole, route: RideRoute?) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }

    // Create Tab State
    var createName by remember { mutableStateOf(currentSessionName) }
    var createCode by remember { mutableStateOf(RideSession.generateSessionCode("MOTO")) }
    var createRole by remember { mutableStateOf(currentRiderProfile.preferredRole) }
    var selectedRoute by remember { mutableStateOf<RideRoute?>(savedRoutes.firstOrNull()) }

    // Join Tab State
    var joinCode by remember { mutableStateOf(currentSessionCode) }
    var joinRole by remember { mutableStateOf(ConvoyRole.PACK) }

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Convoy Ride Groups",
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = Color(0xFF38BDF8),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("CREATE", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("JOIN", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("HISTORY", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedTab == 0) {
                    // Create New Session
                    OutlinedTextField(
                        value = createName,
                        onValueChange = { createName = it },
                        label = { Text("Ride Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Code: $createCode",
                            color = Color(0xFF34D399),
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 15.sp
                        )
                        Button(
                            onClick = { createCode = RideSession.generateSessionCode("MOTO") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("🎲 New Code", fontSize = 11.sp, color = Color.White)
                        }
                    }
                    Text(
                        text = "Host Rider: ${currentRiderProfile.name.ifBlank { "Unset" }} • ${currentRiderProfile.bikeModel.ifBlank { "Unset" }}",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Claim Role: ${createRole.title}",
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                } else if (selectedTab == 1) {
                    // Join Existing Session
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase() },
                        label = { Text("Ride Code (e.g. MOTO-8924)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    Text(
                        text = "Joining as: ${currentRiderProfile.name.ifBlank { "Rider" }} • ${currentRiderProfile.bikeModel.ifBlank { "Motorcycle" }}",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    // Role Selection Chips
                    Text(
                        text = "Select Your Role:",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(ConvoyRole.SWEEP, ConvoyRole.LEFT_FLANK, ConvoyRole.PACK).forEach { role ->
                            Surface(
                                color = if (joinRole == role) Color(0xFF0284C7) else Color(0xFF1E293B),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.clickable { joinRole = role }
                            ) {
                                Text(
                                    text = role.name,
                                    fontSize = 10.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                } else {
                    // History Tab
                    if (rideHistory.isEmpty()) {
                        Text(
                            text = "No convoy rides logged yet.",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(rideHistory, key = { it.id }) { rec ->
                                Surface(
                                    color = Color(0xFF1E293B),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = rec.sessionName,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = rec.sessionCode,
                                                color = Color(0xFF38BDF8),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Text(
                                            text = "Role: ${rec.roleClaimed} • ${dateFormat.format(Date(rec.joinedAtMs))}",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (selectedTab != 2) {
                Button(
                    onClick = {
                        if (selectedTab == 0) {
                            onSessionUpdated(createName, createCode, createRole, selectedRoute)
                        } else {
                            onSessionUpdated("Group $joinCode", joinCode, joinRole, null)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text(if (selectedTab == 0) "Create & Start" else "Join Convoy", color = Color.White)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Done", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.Gray)
            }
        },
        containerColor = Color(0xFF1E293B)
    )
}

@Composable
fun TacticalHudBar(snapshot: ConvoySnapshot, isDemoMode: Boolean = false) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Safety Status Alert
            AnimatedVisibility(
                visible = snapshot.isEmergencyActive,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    color = Color(0xFF7F1D1D),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "🚨 SOS BEACON: SWEEP ASSISTANCE REQUIRED",
                        color = Color(0xFFFECACA),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            if (snapshot.spreadStatus == ConvoySpreadStatus.STRETCHED && !snapshot.isEmergencyActive) {
                Surface(
                    color = Color(0xFF78350F),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "⚠️ CONVOY STRETCHED: SPREAD EXCEEDS 2.0 KM",
                        color = Color(0xFFFDE68A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Lead Status
                Column {
                    Text("ROAD LEAD", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = snapshot.leadRider?.riderName ?: "Awaiting",
                        color = Color(0xFFF59E0B),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "${snapshot.leadRider?.speedKmh?.toInt() ?: 0} km/h",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp
                    )
                }

                // Total Convoy Spread
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PACK SPREAD", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (!isDemoMode && snapshot.riders.size <= 1) "SOLO / ASSEMBLE" else SpatialCalculator.formatDistanceDelta(snapshot.convoySpreadMeters).replace("+", ""),
                        color = if (snapshot.spreadStatus == ConvoySpreadStatus.STRETCHED) Color(0xFFEF4444) else Color(0xFF10B981),
                        fontSize = if (!isDemoMode && snapshot.riders.size <= 1) 13.sp else 18.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = if (!isDemoMode && snapshot.riders.size <= 1) "Awaiting Pack" else snapshot.spreadStatus.name,
                        color = if (snapshot.spreadStatus == ConvoySpreadStatus.STRETCHED) Color(0xFFF87171) else Color(0xFF34D399),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Sweep Status
                Column(horizontalAlignment = Alignment.End) {
                    Text("TAIL SWEEP", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = snapshot.sweepRider?.riderName ?: if (!isDemoMode) "Unclaimed" else "N/A",
                        color = Color(0xFFEF4444),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "${snapshot.sweepRider?.speedKmh?.toInt() ?: 0} km/h",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun TacticalRadarCanvas(
    snapshot: ConvoySnapshot,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f

        // Draw radar concentric rings
        drawCircle(color = Color(0xFF1F2937), radius = size.height * 0.42f, style = Stroke(width = 1f))
        drawCircle(color = Color(0xFF1F2937), radius = size.height * 0.25f, style = Stroke(width = 1f))
        drawLine(color = Color(0xFF1F2937), start = Offset(centerX, 0f), end = Offset(centerX, size.height), strokeWidth = 1f)
        drawLine(color = Color(0xFF1F2937), start = Offset(0f, centerY), end = Offset(size.width, centerY), strokeWidth = 1f)

        val lead = snapshot.leadRider ?: return@Canvas

        // Plot riders relative to Lead
        snapshot.riders.forEach { rider ->
            val dist = SpatialCalculator.haversineDistanceMeters(lead.latitude, lead.longitude, rider.latitude, rider.longitude)
            val bearing = SpatialCalculator.calculateBearing(lead.latitude, lead.longitude, rider.latitude, rider.longitude)

            val radarScale = size.height * 0.35f / 2500f
            val r = (dist * radarScale).toFloat().coerceAtMost(size.height * 0.42f)
            val rad = Math.toRadians(bearing - 90.0)

            val px = (centerX + r * cos(rad)).toFloat()
            val py = (centerY + r * sin(rad)).toFloat()

            val roleColor = when (rider.role) {
                ConvoyRole.LEAD -> Color(0xFFF59E0B)
                ConvoyRole.LEFT_FLANK -> Color(0xFF06B6D4)
                ConvoyRole.RIGHT_FLANK -> Color(0xFF3B82F6)
                ConvoyRole.SLIDER -> Color(0xFFA855F7)
                ConvoyRole.PACK -> Color(0xFF10B981)
                ConvoyRole.SWEEP -> Color(0xFFEF4444)
            }

            if (rider.isEmergency) {
                drawCircle(color = Color(0xFFEF4444).copy(alpha = 0.4f), radius = 16f, center = Offset(px, py))
            }
            drawCircle(color = roleColor, radius = 7f, center = Offset(px, py))
        }
    }
}

@Composable
fun RiderRosterItem(
    rider: RiderTelemetry,
    leadRider: RiderTelemetry?
) {
    val roleColor = when (rider.role) {
        ConvoyRole.LEAD -> Color(0xFFF59E0B)
        ConvoyRole.LEFT_FLANK -> Color(0xFF06B6D4)
        ConvoyRole.RIGHT_FLANK -> Color(0xFF3B82F6)
        ConvoyRole.SLIDER -> Color(0xFFA855F7)
        ConvoyRole.PACK -> Color(0xFF10B981)
        ConvoyRole.SWEEP -> Color(0xFFEF4444)
    }

    val gapText = if (leadRider != null && rider.riderId != leadRider.riderId) {
        val dist = SpatialCalculator.haversineDistanceMeters(leadRider.latitude, leadRider.longitude, rider.latitude, rider.longitude)
        SpatialCalculator.formatDistanceDelta(-dist)
    } else {
        "LEAD"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF111827))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(roleColor)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "${rider.riderName} • ${rider.bikeModel}",
                    color = Color(0xFFF1F5F9),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${rider.role.title} • ${rider.speedKmh.toInt()} km/h",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp
                )
            }
        }

        Surface(
            color = Color(0xFF1E293B),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = gapText,
                color = roleColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun RoutePlanningBar(
    activePinType: PlanningPinType,
    onPinTypeSelected: (PlanningPinType) -> Unit,
    pointsCount: Int,
    totalDistanceMeters: Double,
    onUseCurrentGps: () -> Unit,
    onUndo: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val distKm = totalDistanceMeters / 1000.0

    Surface(
        color = Color(0xFF0F172A),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, Color(0xFF0284C7)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📍 TAP MAP TO PLACE PINS",
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )

                Text(
                    text = "${String.format(Locale.US, "%.1f km", distKm)} • $pointsCount pts",
                    color = Color(0xFF34D399),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Pin Type Selector Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // START Pin selector
                Surface(
                    color = if (activePinType == PlanningPinType.START) Color(0xFF10B981) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f).clickable { onPinTypeSelected(PlanningPinType.START) }
                ) {
                    Text(
                        text = "🟢 START",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }

                // WAYPOINT Pin selector
                Surface(
                    color = if (activePinType == PlanningPinType.WAYPOINT) Color(0xFFF59E0B) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f).clickable { onPinTypeSelected(PlanningPinType.WAYPOINT) }
                ) {
                    Text(
                        text = "🟡 WAYPOINT",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }

                // FINISH Pin selector
                Surface(
                    color = if (activePinType == PlanningPinType.FINISH) Color(0xFFEF4444) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.weight(1f).clickable { onPinTypeSelected(PlanningPinType.FINISH) }
                ) {
                    Text(
                        text = "🏁 FINISH",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SavePlannedRouteDialog(
    plannedPoints: List<RouteWaypoint>,
    totalDistanceMeters: Double,
    onDismiss: () -> Unit,
    onConfirmSave: (routeName: String, startName: String, endName: String) -> Unit
) {
    val defaultStart = plannedPoints.firstOrNull { it.isMeetup }?.name ?: "Assembly Point"
    val defaultEnd = plannedPoints.lastOrNull { it.isRegroup }?.name ?: "Regroup Destination"

    var routeName by remember { mutableStateOf("Planned Route - ${plannedPoints.size} Points") }
    var startName by remember { mutableStateOf(defaultStart) }
    var endName by remember { mutableStateOf(defaultEnd) }

    val distKm = totalDistanceMeters / 1000.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Save Planned Route",
                color = Color(0xFF38BDF8),
                fontWeight = FontWeight.Black,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Total Distance: ${String.format(Locale.US, "%.1f km", distKm)} • ${plannedPoints.size} waypoints",
                    color = Color(0xFF34D399),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )

                OutlinedTextField(
                    value = routeName,
                    onValueChange = { routeName = it },
                    label = { Text("Route Name (e.g. Karak to Bentong Loop)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true
                )

                OutlinedTextField(
                    value = startName,
                    onValueChange = { startName = it },
                    label = { Text("Start / Meetup Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true
                )

                OutlinedTextField(
                    value = endName,
                    onValueChange = { endName = it },
                    label = { Text("Destination / Regroup Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (routeName.isNotBlank()) {
                        onConfirmSave(routeName.trim(), startName.trim(), endName.trim())
                    }
                },
                enabled = routeName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("Save to SQLite & Apply", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.Gray)
            }
        },
        containerColor = Color(0xFF1E293B)
    )
}
