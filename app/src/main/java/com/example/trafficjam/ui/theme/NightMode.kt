package com.example.trafficjam.ui.theme

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Night mode in the evening: dark between sunset and sunrise at the phone's last known position,
 * or between 19:00 and 07:00 when no position is known. The system's dark mode always wins.
 */
@Composable
fun rememberIsNight(): Boolean {
    val context = LocalContext.current
    var night by remember { mutableStateOf(isNight(ZonedDateTime.now(), lastKnownPosition(context))) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            night = isNight(ZonedDateTime.now(), lastKnownPosition(context))
        }
    }
    return night
}

/** Latitude and longitude, or null without permission or position. */
private fun lastKnownPosition(context: Context): Pair<Double, Double>? = runCatching {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) !=
        PackageManager.PERMISSION_GRANTED
    ) return null
    val manager = context.getSystemService(LocationManager::class.java)
    manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
        ?.let { it.latitude to it.longitude }
}.getOrNull()

fun isNight(now: ZonedDateTime, position: Pair<Double, Double>?): Boolean {
    val (sunrise, sunset) = position?.let { sunTimes(now.toLocalDate(), it.first, it.second, now.zone) }
        ?: (now.withHour(7).withMinute(0) to now.withHour(19).withMinute(0))
    return now.isBefore(sunrise) || !now.isBefore(sunset)
}

/**
 * Sunrise and sunset (standard NOAA approximation, a few minutes exact). Polar day or night
 * falls back to fixed times.
 */
fun sunTimes(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): Pair<ZonedDateTime, ZonedDateTime>? {
    val dayOfYear = date.dayOfYear
    val gamma = 2 * Math.PI / 365 * (dayOfYear - 1)
    val equationOfTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
        0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
    val declination = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) - 0.006758 * cos(2 * gamma) +
        0.000907 * sin(2 * gamma) - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
    val lat = Math.toRadians(latitude)
    val cosHourAngle = cos(Math.toRadians(90.833)) / (cos(lat) * cos(declination)) - tan(lat) * tan(declination)
    if (cosHourAngle !in -1.0..1.0) return null
    val hourAngle = Math.toDegrees(acos(cosHourAngle))
    val sunriseUtcMinutes = 720 - 4 * (longitude + hourAngle) - equationOfTime
    val sunsetUtcMinutes = 720 - 4 * (longitude - hourAngle) - equationOfTime
    val midnightUtc = date.atStartOfDay(ZoneId.of("UTC"))
    fun at(minutes: Double) = midnightUtc.plusSeconds((minutes * 60).toLong()).withZoneSameInstant(zone)
    return at(sunriseUtcMinutes) to at(sunsetUtcMinutes)
}


/** "Darstellung" in the Me tab: automatic (sunset/sunrise, default), always day or always night. */
enum class ThemeMode { AUTO, DAY, NIGHT }

/** The chosen mode, kept on the phone so it survives restarts. */
object ThemeSetting {
    private const val PREFS = "trafficjam_display"
    private const val KEY = "theme_mode"
    private val state = kotlinx.coroutines.flow.MutableStateFlow<ThemeMode?>(null)

    fun mode(context: Context): kotlinx.coroutines.flow.StateFlow<ThemeMode?> {
        if (state.value == null) {
            val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            state.value = ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.AUTO
        }
        return state
    }

    fun set(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
        state.value = mode
    }
}

/** Dark colours and map: by the chosen mode; "automatic" follows the system's dark mode and the sun. */
@Composable
fun rememberDarkTheme(): Boolean {
    val context = LocalContext.current
    val mode by ThemeSetting.mode(context.applicationContext).collectAsState()
    val night = rememberIsNight()
    val system = androidx.compose.foundation.isSystemInDarkTheme()
    return when (mode) {
        ThemeMode.DAY -> false
        ThemeMode.NIGHT -> true
        else -> system || night
    }
}
