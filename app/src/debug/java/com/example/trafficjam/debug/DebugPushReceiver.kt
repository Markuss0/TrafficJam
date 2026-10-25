package com.example.trafficjam.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.trafficjam.service.push.MessageNotifications
import com.example.trafficjam.service.push.PushPayload

/**
 * Debug builds only: simulates a push without Firebase, e.g.
 * adb shell am broadcast -a com.example.trafficjam.DEBUG_PUSH -p com.example.trafficjam
 *   --es type new_message --es conversationId <id> --es senderUsername Lena --es body Hallo
 */
class DebugPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val extras = intent.extras ?: return
        val data = extras.keySet().mapNotNull { key -> extras.getString(key)?.let { key to it } }.toMap()
        PushPayload.parse(data)?.let { MessageNotifications.show(context, it) }
    }
}
