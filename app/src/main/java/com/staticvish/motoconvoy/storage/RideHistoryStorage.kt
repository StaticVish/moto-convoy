package com.staticvish.motoconvoy.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.util.UUID

data class RideHistoryRecord(
    val id: String = UUID.randomUUID().toString(),
    val sessionCode: String,
    val sessionName: String,
    val roleClaimed: String,
    val routeName: String,
    val joinedAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long? = null,
    val maxSpreadMeters: Double = 0.0
)

class RideHistoryStorage(context: Context) {
    private val dbHelper = MotoConvoyDatabaseHelper(context)

    fun recordRide(record: RideHistoryRecord) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(MotoConvoyDatabaseHelper.COL_HIST_ID, record.id)
            put(MotoConvoyDatabaseHelper.COL_HIST_CODE, record.sessionCode)
            put(MotoConvoyDatabaseHelper.COL_HIST_NAME, record.sessionName)
            put(MotoConvoyDatabaseHelper.COL_HIST_ROLE, record.roleClaimed)
            put(MotoConvoyDatabaseHelper.COL_HIST_ROUTE, record.routeName)
            put(MotoConvoyDatabaseHelper.COL_HIST_JOINED_AT, record.joinedAtMs)
            record.completedAtMs?.let { put(MotoConvoyDatabaseHelper.COL_HIST_COMPLETED_AT, it) }
            put(MotoConvoyDatabaseHelper.COL_HIST_MAX_SPREAD, record.maxSpreadMeters)
        }
        db.insertWithOnConflict(
            MotoConvoyDatabaseHelper.TABLE_HISTORY,
            null,
            values,
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getAllHistory(): List<RideHistoryRecord> {
        val db = dbHelper.readableDatabase
        val history = mutableListOf<RideHistoryRecord>()

        val cursor: Cursor = db.query(
            MotoConvoyDatabaseHelper.TABLE_HISTORY,
            null,
            null,
            null,
            null,
            null,
            "${MotoConvoyDatabaseHelper.COL_HIST_JOINED_AT} DESC"
        )

        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_ID))
                val code = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_CODE))
                val name = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_NAME))
                val role = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_ROLE))
                val route = c.getString(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_ROUTE)) ?: ""
                val joinedAt = c.getLong(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_JOINED_AT))
                val completedAt = if (c.isNull(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_COMPLETED_AT))) {
                    null
                } else {
                    c.getLong(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_COMPLETED_AT))
                }
                val maxSpread = c.getDouble(c.getColumnIndexOrThrow(MotoConvoyDatabaseHelper.COL_HIST_MAX_SPREAD))

                history.add(
                    RideHistoryRecord(
                        id = id,
                        sessionCode = code,
                        sessionName = name,
                        roleClaimed = role,
                        routeName = route,
                        joinedAtMs = joinedAt,
                        completedAtMs = completedAt,
                        maxSpreadMeters = maxSpread
                    )
                )
            }
        }
        return history
    }
}
