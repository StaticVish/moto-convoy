package com.staticvish.motoconvoy.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.staticvish.motoconvoy.domain.route.RideRoute
import com.staticvish.motoconvoy.domain.route.RouteWaypoint
import org.json.JSONArray
import org.json.JSONObject

class RouteStorage(context: Context) {
    private val dbHelper = MotoConvoyDatabaseHelper(context)

    fun insertRoute(route: RideRoute) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(MotoConvoyDatabaseHelper.COL_ROUTE_ID, route.id)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_NAME, route.name)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_SUBTITLE, route.subtitle)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_START_NAME, route.startLocationName)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_START_LAT, route.startLat)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_START_LNG, route.startLng)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_END_NAME, route.endLocationName)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_END_LAT, route.endLat)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_END_LNG, route.endLng)
            put(MotoConvoyDatabaseHelper.COL_ROUTE_WAYPOINTS_JSON, serializeWaypoints(route.waypoints))
            put(MotoConvoyDatabaseHelper.COL_ROUTE_CREATED_AT, route.createdAtMs)
        }
        db.insertWithOnConflict(
            MotoConvoyDatabaseHelper.TABLE_ROUTES,
            null,
            values,
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getAllRoutes(): List<RideRoute> {
        val db = dbHelper.readableDatabase
        val routes = mutableListOf<RideRoute>()

        val cursor: Cursor = db.query(
            MotoConvoyDatabaseHelper.TABLE_ROUTES,
            null,
            null,
            null,
            null,
            null,
            "${MotoConvoyDatabaseHelper.COL_ROUTE_CREATED_AT} DESC"
        )

        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_ID))
                val name = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_NAME))
                val subtitle = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_SUBTITLE)) ?: ""
                val startName = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_START_NAME))
                val startLat = c.getDouble(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_START_LAT))
                val startLng = c.getDouble(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_START_LNG))
                val endName = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_END_NAME)) ?: ""
                val endLat = c.getDouble(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_END_LAT))
                val endLng = c.getDouble(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_END_LNG))
                val waypointsJson = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_WAYPOINTS_JSON))
                val createdAt = c.getLong(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_ROUTE_CREATED_AT))

                routes.add(
                    RideRoute(
                        id = id,
                        name = name,
                        subtitle = subtitle,
                        startLocationName = startName,
                        endLocationName = endName,
                        startLat = startLat,
                        startLng = startLng,
                        endLat = endLat,
                        endLng = endLng,
                        initialHeading = 0.0,
                        description = subtitle,
                        waypoints = deserializeWaypoints(waypointsJson),
                        createdAtMs = createdAt
                    )
                )
            }
        }
        return routes
    }

    fun deleteRoute(routeId: String) {
        val db = dbHelper.writableDatabase
        db.delete(
            MotoConvoyDatabaseHelper.TABLE_ROUTES,
            "${MotoConvoyDatabaseHelper.COL_ROUTE_ID} = ?",
            arrayOf(routeId)
        )
    }

    private fun serializeWaypoints(waypoints: List<RouteWaypoint>): String {
        val arr = JSONArray()
        for (wp in waypoints) {
            val obj = JSONObject().apply {
                put("name", wp.name)
                put("lat", wp.latitude)
                put("lng", wp.longitude)
                put("isMeetup", wp.isMeetup)
                put("isRegroup", wp.isRegroup)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun deserializeWaypoints(jsonStr: String?): List<RouteWaypoint> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        val list = mutableListOf<RouteWaypoint>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    RouteWaypoint(
                        name = obj.getString("name"),
                        latitude = obj.getDouble("lat"),
                        longitude = obj.getDouble("lng"),
                        isMeetup = obj.optBoolean("isMeetup", false),
                        isRegroup = obj.optBoolean("isRegroup", false)
                    )
                )
            }
        } catch (e: Exception) {
            // graceful parse
        }
        return list
    }
}
