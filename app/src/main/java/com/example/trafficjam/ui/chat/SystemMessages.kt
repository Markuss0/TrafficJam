package com.example.trafficjam.ui.chat

import android.content.res.Resources
import com.example.trafficjam.R
import com.example.trafficjam.model.chat.GameType
import com.example.trafficjam.model.report.TrafficReportType

/**
 * Text of a server system message in the app language. The server sends a code with arguments;
 * unknown codes (or messages from before codes existed) fall back to the stored German `body`.
 */
fun systemMessageText(resources: Resources, code: String?, args: Map<String, String>?, body: String): String {
    val values = args.orEmpty()
    val name = values["name"].orEmpty()
    return when (code) {
        "jam_joined" -> resources.getString(R.string.sys_jam_joined, name)
        "jam_left" -> resources.getString(R.string.sys_jam_left, name)
        "jam_auto_added" -> resources.getString(R.string.sys_jam_auto_added, name)
        "jam_report" -> {
            val type = resources.getString(TrafficReportType.fromApiValue(values["type"]).labelRes)
            val text = values["text"]
            if (text.isNullOrBlank()) resources.getString(R.string.sys_jam_report, name, type)
            else resources.getString(R.string.sys_jam_report_text, name, type, text)
        }
        "jam_bet" -> resources.getString(R.string.sys_jam_bet, name, values["minutes"].orEmpty())
        "jam_bet_result" -> resources.getString(R.string.sys_jam_bet_result, name, values["minutes"].orEmpty(), values["actual"].orEmpty())
        "jam_slf_started" -> resources.getString(R.string.sys_jam_slf_started, name, values["letter"].orEmpty())
        "jam_slf_result" -> resources.getString(R.string.sys_jam_slf_result, values["letter"].orEmpty(), values["scores"].orEmpty())
        "jam_clearing" -> resources.getString(R.string.jam_clearing)
        "jam_clearing_report" -> resources.getString(R.string.sys_jam_clearing_report, name)
        "game_won", "game_draw" -> {
            val game = GameType.entries.firstOrNull { it.apiValue == values["game"] }?.let { resources.getString(it.labelRes) }
                ?: return body
            val score = values["score"].orEmpty()
            if (code == "game_won") {
                val winner = values["winner"].orEmpty()
                val loser = values["loser"].orEmpty()
                if (score.isEmpty()) resources.getString(R.string.sys_game_won, game, winner, loser)
                else resources.getString(R.string.sys_game_won_score, game, winner, loser, score)
            } else {
                if (score.isEmpty()) resources.getString(R.string.sys_game_draw, game)
                else resources.getString(R.string.sys_game_draw_score, game, score)
            }
        }
        else -> body
    }
}
