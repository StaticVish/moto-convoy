package com.staticvish.motoconvoy.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import com.staticvish.motoconvoy.domain.route.RideRoute
import com.staticvish.motoconvoy.domain.session.RideSession
import com.staticvish.motoconvoy.domain.telemetry.ConvoySpreadStatus
import com.staticvish.motoconvoy.domain.telemetry.RiderTelemetry
import com.staticvish.motoconvoy.domain.telemetry.SpatialCalculator
import com.staticvish.motoconvoy.location.LocationHelper
import com.staticvish.motoconvoy.simulation.ConvoySimulator
import com.staticvish.motoconvoy.simulation.ConvoySnapshot
import com.staticvish.motoconvoy.storage.*
import kotlinx.coroutines.delay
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

        // Top Tactical HUD Bar
        TacticalHudBar(snapshot = snapshot, isDemoMode = isDemoMode)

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
                    onLocateMe = {
                        locationHelper.requestSingleUpdate { loc ->
                            updateWithGpsFix(loc.latitude, loc.longitude, loc.speed, loc.bearing, loc.time)
                        }
                    },
                    onOpenRouteDialog = { showRouteDialog = true }
                )
            } else {
                TacticalRadarCanvas(snapshot = snapshot)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Action Buttons Row: Context-sensitive
        if (!isDemoMode) {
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
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Create", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = {
                        initialDialogTab = 1
                        showSessionDialog = true
                    },
                    modifier = Modifier.weight(0.95f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Login, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Join", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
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
                    modifier = Modifier.weight(1f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Share", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                }

                Button(
                    onClick = {
                        isDemoMode = true
                        isSimulating = true
                        simulator.setDemoMode(true, selectedRoute)
                    },
                    modifier = Modifier.weight(1f).height(42.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Science, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Demo", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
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
            onDismiss = { showRouteDialog = false },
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
    onDismiss: () -> Unit,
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
                        text = { Text("SAVED", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("PLAN NEW", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("LIVE GPS", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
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
