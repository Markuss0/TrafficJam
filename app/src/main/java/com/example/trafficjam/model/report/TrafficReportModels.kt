package com.example.trafficjam.model.report

import com.example.trafficjam.R
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color

/** Kinds of traffic reports with their tile and map icon look. */
enum class TrafficReportType(val apiValue: String, @StringRes val labelRes: Int, val emoji: String, val color: Color) {
    ACCIDENT("accident", R.string.report_type_accident, "💥", Color(0xFFD92D20)),
    HAZARD("hazard", R.string.report_type_hazard, "⚠️", Color(0xFFF08C00)),
    ROADWORKS("roadworks", R.string.report_type_roadworks, "🚧", Color(0xFFE8590C)),
    POLICE("police", R.string.report_type_police, "👮", Color(0xFF1971C2)),
    JAM("jam", R.string.report_type_jam, "🚦", Color(0xFFC2255C)),
    OTHER("other", R.string.report_type_other, "❗", Color(0xFF667085));

    companion object {
        fun fromApiValue(value: String?): TrafficReportType = entries.firstOrNull { it.apiValue == value } ?: OTHER
    }
}

/** A traffic report as the server shows it to this driver. The position is coarse (about 100 m). */
data class TrafficReport(
    val id: String,
    val type: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Int? = null,
    val text: String? = null,
    val hasPhoto: Boolean = false,
    val reporterUsername: String,
    val mine: Boolean = false,
    val createdAt: String,
    val expiresAt: String,
    val distanceMeters: Int? = null,
    val sameDirection: Boolean = true,
    val confirmations: Int = 0,
    val goneVotes: Int = 0,
    /** "still_there", "gone" or null. */
    val myVote: String? = null
) {
    val reportType: TrafficReportType get() = TrafficReportType.fromApiValue(type)
}

data class TrafficReportsResponse(val reports: List<TrafficReport>)

data class TrafficReportResponse(val report: TrafficReport?)

/** Without latitude/longitude the server uses the reporter's own position. */
data class CreateTrafficReportRequest(
    val type: String,
    val text: String?,
    val latitude: Double? = null,
    val longitude: Double? = null
)

/** Spoken answers of one report, oldest first; the server finds the type (AI or keywords). */
data class VoiceReportRequest(val turns: List<String>)

/** "created" with the stored report, or "unclear" with an optional follow-up question to read out. */
data class VoiceReportResponse(
    val status: String,
    val report: TrafficReport? = null,
    val question: String? = null,
    val language: String? = null
)

data class TrafficReportVoteRequest(val vote: String)

data class TrafficReportAbuseRequest(val reason: String)

/** Points and badges for reports other drivers confirmed. */
data class DriverStats(val points: Int, val confirmedReports: Int, val badges: List<String>)
