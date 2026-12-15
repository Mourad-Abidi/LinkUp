package com.example.tasks

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.example.data.model.TaskNotificationSound

object TaskSoundPlayer {

    @Volatile
    private var activePlayer: MediaPlayer? = null

    fun soundUri(context: Context, sound: TaskNotificationSound): Uri? {
        if (sound.rawResId == 0) return null
        return Uri.parse("android.resource://${context.applicationContext.packageName}/${sound.rawResId}")
    }

    fun playSound(context: Context, sound: TaskNotificationSound): Boolean {
        if (sound == TaskNotificationSound.SILENT || sound.rawResId == 0) return false
        val appContext = context.applicationContext
        val uri = soundUri(appContext, sound) ?: return false
        return runCatching {
            stopCurrent()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(appContext, uri)
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (activePlayer === mp) {
                        activePlayer = null
                    }
                }
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (activePlayer === mp) {
                        activePlayer = null
                    }
                    true
                }
                prepare()
                start()
            }
            activePlayer = player
            true
        }.getOrDefault(false)
    }

    fun playCompletionSound(context: Context): Boolean {
        val settings = TaskNotificationPrefs.getSettings(context)
        if (!settings.completionSoundEnabled) return false
        return playSound(context, settings.completionSound)
    }

    fun stopCurrent() {
        val current = activePlayer ?: return
        activePlayer = null
        runCatching {
            if (current.isPlaying) {
                current.stop()
            }
        }
        runCatching { current.release() }
    }
}
