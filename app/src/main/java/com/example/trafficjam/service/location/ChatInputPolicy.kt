package com.example.trafficjam.service.location

/**
 * Decides whether the chat text field may be used. Typing is only offered while the car is not
 * moving, or when the user has confirmed that they are a passenger.
 */
object ChatInputPolicy {
    /**
     * Location updates stop arriving when the car stands still (minimum distance filter), so a
     * "driving" signal older than this is treated as stationary.
     */
    const val DRIVING_SIGNAL_VALID_MILLIS = 30_000L

    fun canType(passengerConfirmed: Boolean, lastDrivingAtMillis: Long?, nowMillis: Long): Boolean =
        passengerConfirmed || !isMoving(lastDrivingAtMillis, nowMillis)

    fun isMoving(lastDrivingAtMillis: Long?, nowMillis: Long): Boolean =
        lastDrivingAtMillis != null && nowMillis - lastDrivingAtMillis < DRIVING_SIGNAL_VALID_MILLIS
}
