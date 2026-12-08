package com.example.itv.infrastructure.sleep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * BroadcastReceiver triggered from notification action or notification tap
 * to immediately stop ASMR sound playback without opening the app.
 */
class AsmrStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AsmrAudioPlayer.ACTION_STOP_ASMR) return
        val player = AsmrAudioPlayer.getInstance(context)
        if (player.isPlaying()) {
            player.stop()
            Toast.makeText(
                context,
                com.example.itv.presentation.components.ItvFeedbackCopy.SLEEP_SOUND_STOPPED,
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
