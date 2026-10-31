package com.example.trafficjam.model.moderation

/** A reported driver with all open reports about them (admin view). */
data class ReportedCase(
    val userId: String,
    val username: String,
    val openReports: Int,
    val strikes: Int,
    val mutedUntil: String?,
    val bannedAt: String?,
    val reports: List<ReportedCaseEntry>
)

data class ReportedCaseEntry(
    val id: String,
    val reporterName: String,
    val reason: String,
    val details: String?,
    val context: String?,
    val createdAt: String
)

data class ReportedCasesResponse(val cases: List<ReportedCase>)

/** "dismissed", "strike" or "ban". */
data class ResolveCaseRequest(val resolution: String)

/** Live notice after a strike: step "warning", "mute_1h", "mute_24h" or "review". */
data class ModerationNotice(val strikes: Int, val step: String, val mutedUntil: String?)

/** Test accounts (address "@trafficjam.test", never an admin) and what belongs to them. */
data class TestDataSummary(
    val accounts: Int,
    val usernames: List<String>,
    val reports: Int,
    val chats: Int,
    val groupMessages: Int,
    val groups: Int
)

data class TestDataResponse(val summary: TestDataSummary)
