package com.example.trafficjam.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.trafficjam.service.radio.RadioTranscriber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/**
 * Debug builds only: transcribes an audio file on the phone, to check the on-device recognizer.
 *   adb push test.m4a /sdcard/Android/data/com.example.trafficjam/files/test.m4a
 *   adb shell am broadcast -a com.example.trafficjam.DEBUG_TRANSCRIBE -p com.example.trafficjam --es file test.m4a
 * The result is written to logcat (tag DebugTranscribe).
 */
class DebugTranscribeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("file") ?: return
        val file = File(context.getExternalFilesDir(null), name)
        val language = intent.getStringExtra("language")?.let(Locale::forLanguageTag) ?: Locale.getDefault()
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                Log.i(TAG, "available=${RadioTranscriber.isAvailable(context)} file=${file.exists()}")
                val text = if (file.exists()) RadioTranscriber.transcribe(context, file.readBytes(), language) else null
                Log.i(TAG, "transcript=$text")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "DebugTranscribe"
    }
}
