package com.staticvish.motoconvoy.storage

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MotoConvoyDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "motoconvoy.db"
        const val DATABASE_VERSION = 1

        // Table: saved_routes
        const val TABLE_ROUTES = "saved_routes"
        const val COL_ROUTE_ID = "id"
        const val COL_ROUTE_NAME = "name"
        const val COL_ROUTE_SUBTITLE = "subtitle"
        const val COL_ROUTE_START_NAME = "start_name"
        const val COL_ROUTE_START_LAT = "start_lat"
        const val COL_ROUTE_START_LNG = "start_lng"
        const val COL_ROUTE_END_NAME = "end_name"
        const val COL_ROUTE_END_LAT = "end_lat"
        const val COL_ROUTE_END_LNG = "end_lng"
        const val COL_ROUTE_WAYPOINTS_JSON = "waypoints_json"
        const val COL_ROUTE_CREATED_AT = "created_at"

        // Table: ride_history
        const val TABLE_HISTORY = "ride_history"
        const val COL_HIST_ID = "id"
        const val COL_HIST_CODE = "session_code"
        const val COL_HIST_NAME = "session_name"
        const val COL_HIST_ROLE = "role_claimed"
        const val COL_HIST_ROUTE = "route_name"
        const val COL_HIST_JOINED_AT = "joined_at"
        const val COL_HIST_COMPLETED_AT = "completed_at"
        const val COL_HIST_MAX_SPREAD = "max_spread_meters"
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createRoutes = """
            CREATE TABLE $TABLE_ROUTES (
                $COL_ROUTE_ID TEXT PRIMARY KEY,
                $COL_ROUTE_NAME TEXT NOT NULL,
                $COL_ROUTE_SUBTITLE TEXT,
                $COL_ROUTE_START_NAME TEXT NOT NULL,
                $COL_ROUTE_START_LAT REAL NOT NULL,
                $COL_ROUTE_START_LNG REAL NOT NULL,
                $COL_ROUTE_END_NAME TEXT,
                $COL_ROUTE_END_LAT REAL,
                $COL_ROUTE_END_LNG REAL,
                $COL_ROUTE_WAYPOINTS_JSON TEXT,
                $COL_ROUTE_CREATED_AT INTEGER NOT NULL
            );
        """.trimIndent()

        val createHistory = """
            CREATE TABLE $TABLE_HISTORY (
                $COL_HIST_ID TEXT PRIMARY KEY,
                $COL_HIST_CODE TEXT NOT NULL,
                $COL_HIST_NAME TEXT NOT NULL,
                $COL_HIST_ROLE TEXT NOT NULL,
                $COL_HIST_ROUTE TEXT,
                $COL_HIST_JOINED_AT INTEGER NOT NULL,
                $COL_HIST_COMPLETED_AT INTEGER,
                $COL_HIST_MAX_SPREAD REAL
            );
        """.trimIndent()

        db.execSQL(createRoutes)
        db.execSQL(createHistory)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migration logic for future schema revisions
    }
}
