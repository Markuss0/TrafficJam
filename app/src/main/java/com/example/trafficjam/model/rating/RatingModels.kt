package com.example.trafficjam.model.rating

/** Thumbs of other drivers; `percent` and `badge` only from ten ratings on. */
data class RatingSummary(
    val up: Int,
    val down: Int,
    val percent: Int? = null,
    val memberSince: String,
    /** "trusted", "warning" or null. */
    val badge: String? = null,
    val myRating: Int? = null,
    val canRate: Boolean = false
)

data class RatingResponse(val rating: RatingSummary)

/** Every rating needs a comment of 10 to 200 characters; only the admin reads it. */
data class RateRequest(val value: Int, val reason: String? = null, val comment: String)

const val MIN_RATING_COMMENT = 10
const val MAX_RATING_COMMENT = 200

data class ReceivedDownRating(val id: String, val createdAt: String, val disputed: Boolean)

data class ReceivedDownsResponse(val ratings: List<ReceivedDownRating>)

/** For the admin: only numbers and facts about the contact, never chat content. */
data class RatingForReview(
    val id: String,
    val raterName: String,
    val ratedName: String,
    val value: Int,
    val reason: String? = null,
    val comment: String,
    val createdAt: String,
    val disputed: Boolean,
    val messages: Int,
    val sharedGroups: Int,
    val games: Int,
    val flags: List<String>
)

data class RatingsForReviewResponse(val ratings: List<RatingForReview>)

val RATING_REASONS = listOf("unfriendly", "spam", "false_reports", "harassment", "other")
