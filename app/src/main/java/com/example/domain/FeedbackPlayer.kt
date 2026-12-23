package com.example.domain

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class FeedbackPlayer(context: Context) {

    private val appContext = context.applicationContext
    private var toneGenerator: ToneGenerator? = null

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun triggerFeedback(hapticEnabled: Boolean, soundEnabled: Boolean, isGoalMilestone: Boolean = false) {
        if (hapticEnabled) {
            runCatching {
                val duration = if (isGoalMilestone) 75L else 28L
                val amplitude = if (isGoalMilestone) 180 else 95
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(duration)
                }
            }
        }
        if (soundEnabled) {
            runCatching {
                if (toneGenerator == null) {
                    toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 28)
                }
                val tone = if (isGoalMilestone) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP
                val duration = if (isGoalMilestone) 95 else 35
                toneGenerator?.startTone(tone, duration)
            }
        }
    }

    fun release() {
        runCatching {
            toneGenerator?.release()
            toneGenerator = null
        }
    }
}
