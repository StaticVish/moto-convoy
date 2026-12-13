package com.staticvish.motoconvoy.simulation

import com.staticvish.motoconvoy.domain.model.ConvoyRole
import com.staticvish.motoconvoy.domain.route.RideRoute
import com.staticvish.motoconvoy.domain.telemetry.ConvoySpreadStatus
import com.staticvish.motoconvoy.domain.telemetry.RiderTelemetry
import com.staticvish.motoconvoy.domain.telemetry.SpatialCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.cos
import kotlin.math.sin

data class ConvoySnapshot(
    val riders: List<RiderTelemetry>,
    val leadRider: RiderTelemetry?,
    val sweepRider: RiderTelemetry?,
    val convoySpreadMeters: Double,
    val spreadStatus: ConvoySpreadStatus,
    val isEmergencyActive: Boolean,
    val isDemoMode: Boolean = false,
    val currentRoute: RideRoute? = null
)

class ConvoySimulator(initialRoute: RideRoute? = null) {

    private var activeRoute: RideRoute? = initialRoute
    private var baseLat: Double = initialRoute?.startLat ?: 0.0
    private var baseLng: Double = initialRoute?.startLng ?: 0.0
    private var currentHeading: Double = initialRoute?.initialHeading ?: 0.0
    private var step = 0
    private var isStretchedMode = false
    private var emergencyRiderId: String? = null
    private var isDemoActive = false
    private var currentUser: RiderTelemetry? = null

    private val _snapshot = MutableStateFlow(createCleanSnapshot())
    val snapshot: StateFlow<ConvoySnapshot> = _snapshot.asStateFlow()

    fun setDemoMode(enabled: Boolean, route: RideRoute? = activeRoute) {
        isDemoActive = enabled
        activeRoute = route
        route?.let {
            baseLat = it.startLat
            baseLng = it.startLng
            currentHeading = it.initialHeading
        }
        step = 0
        isStretchedMode = false
        emergencyRiderId = null
        _snapshot.value = if (enabled) createDemoSnapshot() else createCleanSnapshot()
    }

    fun setRoutePreset(route: RideRoute) {
        activeRoute = route
        baseLat = route.startLat
        baseLng = route.startLng
        currentHeading = route.initialHeading
        step = 0
        if (isDemoActive) {
            _snapshot.value = createDemoSnapshot()
        } else {
            val user = currentUser?.copy(
                latitude = route.startLat,
                longitude = route.startLng,
                bearingDegrees = route.initialHeading
            )
            user?.let { currentUser = it }
            _snapshot.value = createCleanSnapshot(user)
        }
    }

    fun updateRealUser(rider: RiderTelemetry, route: RideRoute? = null) {
        currentUser = rider
        route?.let {
            activeRoute = it
            baseLat = it.startLat
            baseLng = it.startLng
        }
        if (!isDemoActive) {
            _snapshot.value = createCleanSnapshot(rider)
        }
    }

    private fun createCleanSnapshot(user: RiderTelemetry? = currentUser): ConvoySnapshot {
        val ridersList = if (user != null) listOf(user) else emptyList()
        return ConvoySnapshot(
            riders = ridersList,
            leadRider = if (user?.role == ConvoyRole.LEAD) user else ridersList.firstOrNull(),
            sweepRider = if (user?.role == ConvoyRole.SWEEP) user else null,
            convoySpreadMeters = 0.0,
            spreadStatus = ConvoySpreadStatus.NORMAL,
            isEmergencyActive = false,
            isDemoMode = false,
            currentRoute = activeRoute
        )
    }

    private fun createDemoSnapshot(): ConvoySnapshot {
        val now = System.currentTimeMillis()
        val spacing = if (isStretchedMode) 0.006 else 0.0018

        val lead = currentUser?.copy(
            latitude = baseLat,
            longitude = baseLng,
            speedKmh = 86.0,
            bearingDegrees = currentHeading,
            timestampMs = now
        ) ?: RiderTelemetry("d_lead", "Lead Marshal", "Lead Bike", ConvoyRole.LEAD, baseLat, baseLng, 86.0, currentHeading, now)

        val riders = listOf(
            lead,
            RiderTelemetry("d_flank_l", "Flank Alpha", "Marshal Bike A", ConvoyRole.LEFT_FLANK, baseLat - spacing * 0.7, baseLng + 0.0004, 85.0, currentHeading, now),
            RiderTelemetry("d_flank_r", "Flank Bravo", "Marshal Bike B", ConvoyRole.RIGHT_FLANK, baseLat - spacing * 1.4, baseLng - 0.0004, 84.8, currentHeading, now),
            RiderTelemetry("d_slider", "Mid Slider", "Support Bike", ConvoyRole.SLIDER, baseLat - spacing * 2.2, baseLng, 83.2, currentHeading, now),
            RiderTelemetry("d_sweep", "Tail Sweep", "Sweep Bike", ConvoyRole.SWEEP, baseLat - spacing * 3.2, baseLng, 81.5, currentHeading, now, isEmergency = emergencyRiderId == "d_sweep")
        )

        val sweep = riders.firstOrNull { it.role == ConvoyRole.SWEEP }

        val spreadMeters = if (lead != null && sweep != null) {
            SpatialCalculator.haversineDistanceMeters(lead.latitude, lead.longitude, sweep.latitude, sweep.longitude)
        } else {
            0.0
        }

        val status = SpatialCalculator.evaluateConvoySpread(spreadMeters, thresholdMeters = 2000.0)

        return ConvoySnapshot(
            riders = riders,
            leadRider = lead,
            sweepRider = sweep,
            convoySpreadMeters = spreadMeters,
            spreadStatus = status,
            isEmergencyActive = emergencyRiderId != null,
            isDemoMode = true,
            currentRoute = activeRoute
        )
    }

    fun tick() {
        if (!isDemoActive) return

        step++
        val deltaAngle = sin(step * 0.15) * 8.0
        currentHeading = (currentHeading + deltaAngle + 360.0) % 360.0

        val speedMs = 23.0
        val distanceTraveledMeters = speedMs * 1.5
        val metersPerDegreeLat = 111_000.0
        val metersPerDegreeLng = 111_000.0 * cos(Math.toRadians(baseLat))

        val rad = Math.toRadians(currentHeading)
        baseLat += (cos(rad) * distanceTraveledMeters) / metersPerDegreeLat
        baseLng += (sin(rad) * distanceTraveledMeters) / metersPerDegreeLng

        _snapshot.value = createDemoSnapshot()
    }

    fun toggleStretchedPack() {
        if (!isDemoActive) return
        isStretchedMode = !isStretchedMode
        _snapshot.value = createDemoSnapshot()
    }

    fun toggleEmergencySos() {
        if (!isDemoActive) return
        emergencyRiderId = if (emergencyRiderId == null) "d_sweep" else null
        _snapshot.value = createDemoSnapshot()
    }
}
