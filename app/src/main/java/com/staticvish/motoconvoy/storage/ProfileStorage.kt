package com.staticvish.motoconvoy.storage

import android.content.Context
import com.staticvish.motoconvoy.domain.model.ConvoyRole
import java.util.UUID

data class RiderProfile(
    val riderId: String,
    val name: String,
    val bikeModel: String,
    val preferredRole: ConvoyRole
)

class ProfileStorage(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "motoconvoy_profile"
        private const val KEY_RIDER_ID = "rider_id"
        private const val KEY_RIDER_NAME = "rider_name"
        private const val KEY_BIKE_MODEL = "bike_model"
        private const val KEY_PREFERRED_ROLE = "preferred_role"
        private const val KEY_CONFIGURED = "is_configured"
    }

    fun isConfigured(): Boolean {
        return prefs.getBoolean(KEY_CONFIGURED, false) &&
                !prefs.getString(KEY_RIDER_NAME, null).isNullOrBlank()
    }

    fun getProfile(): RiderProfile {
        var riderId = prefs.getString(KEY_RIDER_ID, null)
        if (riderId.isNullOrBlank()) {
            riderId = UUID.randomUUID().toString().substring(0, 8)
            prefs.edit().putString(KEY_RIDER_ID, riderId).apply()
        }

        val name = prefs.getString(KEY_RIDER_NAME, "") ?: ""
        val bike = prefs.getString(KEY_BIKE_MODEL, "") ?: ""
        val roleStr = prefs.getString(KEY_PREFERRED_ROLE, ConvoyRole.LEAD.name) ?: ConvoyRole.LEAD.name
        val role = try {
            ConvoyRole.valueOf(roleStr)
        } catch (e: Exception) {
            ConvoyRole.LEAD
        }

        return RiderProfile(
            riderId = riderId,
            name = name,
            bikeModel = bike,
            preferredRole = role
        )
    }

    fun saveProfile(name: String, bikeModel: String, preferredRole: ConvoyRole): RiderProfile {
        var riderId = prefs.getString(KEY_RIDER_ID, null)
        if (riderId.isNullOrBlank()) {
            riderId = UUID.randomUUID().toString().substring(0, 8)
        }

        prefs.edit()
            .putString(KEY_RIDER_ID, riderId)
            .putString(KEY_RIDER_NAME, name.trim())
            .putString(KEY_BIKE_MODEL, bikeModel.trim())
            .putString(KEY_PREFERRED_ROLE, preferredRole.name)
            .putBoolean(KEY_CONFIGURED, true)
            .apply()

        return RiderProfile(
            riderId = riderId,
            name = name.trim(),
            bikeModel = bikeModel.trim(),
            preferredRole = preferredRole
        )
    }
}
