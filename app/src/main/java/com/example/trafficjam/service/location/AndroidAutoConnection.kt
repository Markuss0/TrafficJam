package com.example.trafficjam.service.location

import android.content.Context
import android.net.Uri

/**
 * Whether the phone is connected to Android Auto. Reads the same content provider as
 * androidx.car.app.connection.CarConnection (provided by the Android Auto app), so no extra
 * library is needed.
 */
object AndroidAutoConnection {
    private val URI = Uri.parse("content://androidx.car.app.connection")
    private const val COLUMN = "CarConnectionState"
    private const val NOT_CONNECTED = 0

    fun isConnected(context: Context): Boolean = try {
        context.contentResolver.query(URI, arrayOf(COLUMN), null, null, null)?.use { cursor ->
            cursor.moveToFirst() && cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN)) != NOT_CONNECTED
        } ?: false
    } catch (_: Exception) {
        // Android Auto not installed or provider not reachable.
        false
    }
}
