package com.example.trafficjam.service.location

import android.content.Context
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import com.example.trafficjam.BuildConfig
import com.example.trafficjam.service.api.AuthApiClient
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.auth.EncryptedSessionStore
import com.example.trafficjam.service.push.MessageNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * Feeds the positions of the map and of the "Online gehen" service into the jam warning. Jams are
 * only loaded while driving fast. With the app open the warning shows on screen, otherwise as a
 * notification with sound.
 */
object JamAheadMonitor {
    private const val PREFERENCES = "jam-warning"
    private const val KEY_ENABLED = "enabled"
    private const val REFRESH_MILLIS = 30_000L
    private const val TONE_MILLIS = 700

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tracker = JamAheadTracker()
    private val mutableWarnings = MutableSharedFlow<JamAheadWarning>(extraBufferCapacity = 4)
    val warnings: SharedFlow<JamAheadWarning> = mutableWarnings

    @Volatile var appVisible = false
    @Volatile private var targets: List<JamAheadTarget> = emptyList()
    @Volatile private var lastRefreshMillis = 0L
    private var repository: AuthRepository? = null

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun onLocation(context: Context, location: Location) {
        if (!location.hasBearing() || !location.hasSpeed()) return
        if (location.speed <= JamAhead.MIN_SPEED_METERS_PER_SECOND || !isEnabled(context)) return
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        if (now - lastRefreshMillis >= REFRESH_MILLIS) {
            lastRefreshMillis = now
            scope.launch {
                runCatching { loadTargets(appContext) }.onSuccess {
                    targets = it
                    evaluate(appContext, location)
                }
            }
        } else {
            evaluate(appContext, location)
        }
    }

    @Synchronized
    private fun evaluate(context: Context, location: Location) {
        val warning = tracker.check(
            location.latitude, location.longitude, location.speed, location.bearing.toDouble(), targets
        ) ?: return
        if (appVisible) {
            playTone()
            mutableWarnings.tryEmit(warning)
        } else {
            MessageNotifications.showJamAhead(context, warning.distanceMeters)
        }
    }

    private suspend fun loadTargets(context: Context): List<JamAheadTarget> {
        val remote = repository ?: AuthRepository(
            AuthApiClient.create(BuildConfig.API_BASE_URL),
            EncryptedSessionStore(context)
        ).also { repository = it }
        val groups = remote.getJamGroups()
            // Whoever is in the group already knows about this jam.
            .filter { !it.isMember && !it.isOver }
            .map { group ->
                val path = group.path.filter { it.size == 2 }.map { it[0] to it[1] }
                JamAheadTarget("group:${group.id}", path + (group.centerLatitude to group.centerLongitude), group.bearingDegrees)
            }
        val reports = remote.getTrafficReports()
            .filter { it.type == "jam" && !it.mine }
            .map { JamAheadTarget("report:${it.id}", listOf(it.latitude to it.longitude), it.bearingDegrees?.toDouble()) }
        return groups + reports
    }

    private fun playTone() {
        scope.launch {
            runCatching {
                val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, ToneGenerator.MAX_VOLUME)
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, TONE_MILLIS)
                delay(TONE_MILLIS.toLong())
                tone.release()
            }
        }
    }
}
