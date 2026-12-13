package com.staticvish.motoconvoy.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper

class LocationHelper(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    @SuppressLint("MissingPermission")
    fun getLastKnownLocation(): Location? {
        val fused = try { locationManager.getLastKnownLocation("fused") } catch (e: Exception) { null }
        val gps = try { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) } catch (e: Exception) { null }
        val net = try { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } catch (e: Exception) { null }
        val passive = try { locationManager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER) } catch (e: Exception) { null }

        return listOfNotNull(fused, gps, net, passive).maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    fun requestSingleUpdate(onLocationResult: (Location) -> Unit) {
        val last = getLastKnownLocation()
        if (last != null) {
            onLocationResult(last)
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLocationResult(location)
                try {
                    locationManager.removeUpdates(this)
                } catch (e: Exception) {}
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        try {
            if (locationManager.isProviderEnabled("fused")) {
                locationManager.requestLocationUpdates(
                    "fused",
                    1000L,
                    5f,
                    listener,
                    Looper.getMainLooper()
                )
            } else if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    5f,
                    listener,
                    Looper.getMainLooper()
                )
            } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    1000L,
                    5f,
                    listener,
                    Looper.getMainLooper()
                )
            }
        } catch (e: Exception) {
            // Handled gracefully if permission denied or provider disabled
        }
    }
}
