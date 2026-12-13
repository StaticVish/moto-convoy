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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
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
import com.staticvish.motoconvoy.domain.route.RideRoutePreset
import com.staticvish.motoconvoy.domain.session.RideSession
import com.staticvish.motoconvoy.domain.telemetry.ConvoySpreadStatus
import com.staticvish.motoconvoy.domain.telemetry.RiderTelemetry
import com.staticvish.motoconvoy.domain.telemetry.SpatialCalculator
import com.staticvish.motoconvoy.location.LocationHelper
import com.staticvish.motoconvoy.simulation.ConvoySimulator
import com.staticvish.motoconvoy.simulation.ConvoySnapshot
import kotlinx.coroutines.delay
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
    val snapshot by simulator.snapshot.collectAsState()
    var isSimulating by remember { mutableStateOf(false) } // Default: Real Clean Mode
    var isDemoMode by remember { mutableStateOf(false) }
    var displayMode by remember { mutableStateOf(DisplayMode.MAP) }
    var showSessionDialog by remember { mutableStateOf(false) }
    var showRouteDialog by remember { mutableStateOf(false) }
    var initialDialogTab by remember { mutableIntStateOf(0) }

    // Active Session & User Profile State
    var sessionName by remember { mutableStateOf("Karak & Genting Sempah") }
    var sessionCode by remember { mutableStateOf("KL-8924") }
    var myName by remember { mutableStateOf("Vish") }
    var myBike by remember { mutableStateOf("Tiger 900 Rally Pro") }
    var myRole by remember { mutableStateOf(ConvoyRole.LEAD) }
    var selectedRoute by remember { mutableStateOf(RideRoutePreset.MALAYSIAN_TWISTIES.first()) }

    // Helper to lock onto phone GPS location
    fun locateDevice(updateRouteName: Boolean = false) {
        locationHelper.requestSingleUpdate { loc ->
            val routeToUse = if (updateRouteName) {
                RideRoutePreset.createCustomRoute(
                    name = "Current Location Ride",
                    startName = "My GPS Position",
                    startLat = loc.latitude,
                    startLng = loc.longitude
                )
            } else {
                selectedRoute.copy(startLat = loc.latitude, startLng = loc.longitude)
            }
            selectedRoute = routeToUse
            if (updateRouteName) {
                sessionName = routeToUse.name
            }
            val user = RiderTelemetry(
                riderId = "vish",
                riderName = myName,
                bikeModel = myBike,
                role = myRole,
                latitude = loc.latitude,
                longitude = loc.longitude,
                speedKmh = (loc.speed * 3.6).toDouble(),
                bearingDegrees = if (loc.hasBearing()) loc.bearing.toDouble() else selectedRoute.initialHeading,
                timestampMs = loc.time
            )
            simulator.updateRealUser(user, routeToUse)
        }
    }

    // Auto-locate device GPS on clean startup if available
    LaunchedEffect(Unit) {
        val lastLoc = locationHelper.getLastKnownLocation()
        if (lastLoc != null) {
            val liveRoute = RideRoutePreset.createCustomRoute(
                name = "Kuala Lumpur Ride",
                startName = "Current Location (KL)",
                startLat = lastLoc.latitude,
                startLng = lastLoc.longitude
            )
            selectedRoute = liveRoute
            sessionName = liveRoute.name
            val user = RiderTelemetry(
                riderId = "vish",
                riderName = myName,
                bikeModel = myBike,
                role = myRole,
                latitude = lastLoc.latitude,
                longitude = lastLoc.longitude,
                speedKmh = 0.0,
                bearingDegrees = 0.0,
                timestampMs = lastLoc.time
            )
            simulator.updateRealUser(user, liveRoute)
        }
    }

    // Handle deep linked code
    LaunchedEffect(initialJoinCode) {
        if (!initialJoinCode.isNullOrBlank()) {
            sessionCode = initialJoinCode.uppercase()
            initialDialogTab = 1 // Switch directly to Join tab
            showSessionDialog = true
        }
    }

    val activeSession = remember(sessionCode, sessionName) {
        RideSession(
            sessionCode = sessionCode,
            sessionName = sessionName,
            hostRiderId = "vish"
        )
    }

    // Update real user in clean mode
    LaunchedEffect(myName, myBike, myRole, isDemoMode, selectedRoute) {
        if (!isDemoMode) {
            val user = RiderTelemetry(
                riderId = "vish",
                riderName = myName,
                bikeModel = myBike,
                role = myRole,
                latitude = selectedRoute.startLat,
                longitude = selectedRoute.startLng,
                speedKmh = 0.0,
                bearingDegrees = selectedRoute.initialHeading,
                timestampMs = System.currentTimeMillis()
            )
            simulator.updateRealUser(user, selectedRoute)
        }
    }

    // Simulation loop (only active during Demo Mode)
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
                    Text(
                        text = "🗺️",
                        fontSize = 11.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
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

        // Demo Sandbox Route Selector Strip (Visible only in Demo Mode)
        AnimatedVisibility(visible = isDemoMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B))
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🧪 DEMO ROUTES (4 TEST LOOPS):",
                        color = Color(0xFFFDE68A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap to load",
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RideRoutePreset.MALAYSIAN_TWISTIES.forEach { route ->
                        val isSelected = selectedRoute.id == route.id
                        Surface(
                            color = if (isSelected) Color(0xFFD97706) else Color(0xFF334155),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.clickable {
                                selectedRoute = route
                                sessionName = route.name
                                simulator.setRoutePreset(route)
                            }
                        ) {
                            Text(
                                text = route.name,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Black else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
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
                    onLocateMe = { locateDevice(updateRouteName = false) },
                    onOpenRouteDialog = { showRouteDialog = true }
                )
            } else {
                TacticalRadarCanvas(snapshot = snapshot)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Action Buttons Row: Context-sensitive (Clean Real Mode vs Demo Mode)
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
                text = "Route: ${selectedRoute.name}",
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

    // Set Ride Route Dialog (Presets + Live Device GPS + Custom)
    if (showRouteDialog) {
        SetRouteDialog(
            currentRoute = selectedRoute,
            onDismiss = { showRouteDialog = false },
            onRouteSelected = { newRoute ->
                selectedRoute = newRoute
                sessionName = newRoute.name
                simulator.setRoutePreset(newRoute)
                showRouteDialog = false
            },
            onUseCurrentGps = {
                locateDevice(updateRouteName = true)
                showRouteDialog = false
            }
        )
    }

    // Comprehensive Multi-Ride Group & Session Manager Dialog
    if (showSessionDialog) {
        SessionManagerDialog(
            initialTab = initialDialogTab,
            currentSessionName = sessionName,
            currentSessionCode = sessionCode,
            currentRiderName = myName,
            currentBikeModel = myBike,
            currentRole = myRole,
            onDismiss = { showSessionDialog = false },
            onSessionUpdated = { newName, newCode, rider, bike, role, route ->
                sessionName = newName
                sessionCode = newCode
                myName = rider
                myBike = bike
                myRole = role
                route?.let {
                    selectedRoute = it
                    simulator.setRoutePreset(it)
                }
                showSessionDialog = false
            }
        )
    }
}

@Composable
fun SetRouteDialog(
    currentRoute: RideRoutePreset,
    onDismiss: () -> Unit,
    onRouteSelected: (RideRoutePreset) -> Unit,
    onUseCurrentGps: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    // Custom Route inputs
    var customName by remember { mutableStateOf("Sunday Weekend Run") }
    var customStart by remember { mutableStateOf("Petronas Solaris Besraya") }
    var customEnd by remember { mutableStateOf("Lemang Tok Ki (Bentong)") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Set Ride Route",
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
                        text = { Text("TWISTIES", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("LIVE GPS", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("CUSTOM", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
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
                    Text(
                        text = "Curated Malaysian Twisty Routes:",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    RideRoutePreset.MALAYSIAN_TWISTIES.forEach { route ->
                        val isSelected = currentRoute.id == route.id
                        Surface(
                            color = if (isSelected) Color(0xFF0369A1) else Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRouteSelected(route) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = route.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = route.subtitle,
                                        color = Color(0xFF38BDF8),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "🟢 Meetup: ${route.startLocationName}",
                                    color = Color(0xFF34D399),
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "🏁 Regroup: ${route.endLocationName}",
                                    color = Color(0xFFF87171),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                } else if (selectedTab == 1) {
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
                            text = "Set Starting Point to Phone GPS",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Centers the map and formation directly on where your phone is located right now in Kuala Lumpur / Selangor.",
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
                            Text("Lock Onto Current GPS Location", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    // Custom Route
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Ride Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customStart,
                        onValueChange = { customStart = it },
                        label = { Text("Start / Meetup Location") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customEnd,
                        onValueChange = { customEnd = it },
                        label = { Text("Regroup / Finish Location") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            val custom = RideRoutePreset.createCustomRoute(
                                name = customName,
                                startName = customStart,
                                startLat = 3.1082, // defaults around KL
                                startLng = 101.6772,
                                endName = customEnd,
                                endLat = 3.5220,
                                endLng = 101.9080
                            )
                            onRouteSelected(custom)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Apply Custom Route", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.Gray)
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
    currentRiderName: String,
    currentBikeModel: String,
    currentRole: ConvoyRole,
    onDismiss: () -> Unit,
    onSessionUpdated: (sessionName: String, sessionCode: String, riderName: String, bikeModel: String, role: ConvoyRole, route: RideRoutePreset?) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }

    // Create Tab State
    var createName by remember { mutableStateOf(currentSessionName) }
    var createCode by remember { mutableStateOf(RideSession.generateSessionCode("KL")) }
    var createRider by remember { mutableStateOf(currentRiderName) }
    var createBike by remember { mutableStateOf(currentBikeModel) }
    var createRole by remember { mutableStateOf(ConvoyRole.LEAD) }
    var selectedPreset by remember { mutableStateOf<RideRoutePreset?>(RideRoutePreset.MALAYSIAN_TWISTIES.first()) }

    // Join Tab State
    var joinCode by remember { mutableStateOf(currentSessionCode) }
    var joinRider by remember { mutableStateOf(currentRiderName) }
    var joinBike by remember { mutableStateOf(currentBikeModel) }
    var joinRole by remember { mutableStateOf(ConvoyRole.PACK) }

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
                        text = { Text("CREATE RIDE", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("JOIN GROUP", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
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
                    Text(
                        text = "Quick Select Route Preset:",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RideRoutePreset.MALAYSIAN_TWISTIES.forEach { preset ->
                            val isSel = selectedPreset?.id == preset.id
                            Surface(
                                color = if (isSel) Color(0xFF0284C7) else Color(0xFF334155),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.clickable {
                                    selectedPreset = preset
                                    createName = preset.name
                                }
                            ) {
                                Text(
                                    text = preset.name,
                                    fontSize = 10.sp,
                                    color = Color.White,
                                    fontWeight = if (isSel) FontWeight.Black else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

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
                            onClick = { createCode = RideSession.generateSessionCode("KL") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("🎲 New Code", fontSize = 11.sp, color = Color.White)
                        }
                    }
                    OutlinedTextField(
                        value = createRider,
                        onValueChange = { createRider = it },
                        label = { Text("Your Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = createBike,
                        onValueChange = { createBike = it },
                        label = { Text("Bike Model") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    Text(
                        text = "Claim Role: Road Lead (Host)",
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                } else {
                    // Join Existing Session
                    OutlinedTextField(
                        value = joinCode,
                        onValueChange = { joinCode = it.uppercase() },
                        label = { Text("Ride Code (e.g. KL-8924)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = joinRider,
                        onValueChange = { joinRider = it },
                        label = { Text("Your Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = joinBike,
                        onValueChange = { joinBike = it },
                        label = { Text("Bike Model") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true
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
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedTab == 0) {
                        onSessionUpdated(createName, createCode, createRider, createBike, createRole, selectedPreset)
                    } else {
                        onSessionUpdated("Group $joinCode", joinCode, joinRider, joinBike, joinRole, null)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text(if (selectedTab == 0) "Create & Start" else "Join Convoy", color = Color.White)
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
                        text = "🚨 SOS BEACON: SWEEP (DENNIS) ASSISTANCE REQUIRED",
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

        // Plot riders relative to Lead (Lead at top center)
        snapshot.riders.forEach { rider ->
            val dist = SpatialCalculator.haversineDistanceMeters(lead.latitude, lead.longitude, rider.latitude, rider.longitude)
            val bearing = SpatialCalculator.calculateBearing(lead.latitude, lead.longitude, rider.latitude, rider.longitude)

            // Convert to radar polar coordinates
            val radarScale = size.height * 0.35f / 2500f // 2.5km radar scope
            val r = (dist * radarScale).toFloat().coerceAtMost(size.height * 0.42f)
            val rad = Math.toRadians(bearing - 90.0) // Adjust for canvas coordinates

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

            // Draw rider blip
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
