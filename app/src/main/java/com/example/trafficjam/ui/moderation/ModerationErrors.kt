package com.example.trafficjam.ui.moderation

import org.json.JSONObject
import retrofit2.HttpException

/** Server answer for a send that moderation stopped. */
data class ModerationRejection(val code: String, val mutedUntil: String?)

/**
 * Reads `{ code, mutedUntil }` from an error response: "muted" (403), "message_blocked" (422) or
 * "banned" (403). Null for every other error, e.g. a 403 because of a block.
 */
fun moderationRejection(error: Throwable): ModerationRejection? {
    val http = error as? HttpException ?: return null
    if (http.code() != 403 && http.code() != 422) return null
    val body = runCatching { http.response()?.errorBody()?.string() }.getOrNull() ?: return null
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
    val code = json.optString("code").takeIf { it in setOf("muted", "message_blocked", "banned") } ?: return null
    return ModerationRejection(code, if (json.isNull("mutedUntil")) null else json.optString("mutedUntil"))
}

/** Text for the snackbar. */
fun moderationRejectionText(rejection: ModerationRejection): String = when (rejection.code) {
    "message_blocked" -> "Nicht gesendet: Die Nachricht enthält Beleidigungen. Das zählt als Verwarnung."
    "banned" -> "Dein Konto ist gesperrt."
    else -> moderationNoticeText("mute", rejection.mutedUntil)
}
