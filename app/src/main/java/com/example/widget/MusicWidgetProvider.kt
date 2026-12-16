package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.example.data.music.MusicPlaybackHolder
import com.example.music.MusicPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MusicWidgetProvider : AppWidgetProvider() {

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val controller = MusicPlaybackHolder.getController(context)
        MusicWidgetUpdater.updateAppWidgets(context, appWidgetManager, appWidgetIds, controller.state.value)

        if (controller.state.value.allTracks.isEmpty()) {
            val pendingResult = try {
                goAsync()
            } catch (_: Throwable) {
                null
            }
            receiverScope.launch {
                try {
                    controller.ensureLibraryLoadedFromStorage()
                    MusicWidgetUpdater.updateAppWidgets(
                        context,
                        appWidgetManager,
                        appWidgetIds,
                        controller.state.value
                    )
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val controller = MusicPlaybackHolder.getController(context)
        MusicWidgetUpdater.updateAppWidgets(context, appWidgetManager, intArrayOf(appWidgetId), controller.state.value)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == ACTION_QUICKBOOT_POWERON ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_CONFIGURATION_CHANGED
        ) {
            val controller = MusicPlaybackHolder.getController(context)
            MusicWidgetUpdater.updateAllWidgets(context, controller.state.value)
            super.onReceive(context, intent)
            return
        }
        if (action == MusicWidgetUpdater.ACTION_PLAY_PAUSE ||
            action == MusicWidgetUpdater.ACTION_NEXT ||
            action == MusicWidgetUpdater.ACTION_PREVIOUS
        ) {
            val pendingResult = try {
                goAsync()
            } catch (_: Throwable) {
                null
            }
            receiverScope.launch {
                try {
                    val controller = MusicPlaybackHolder.getController(context)
                    if (controller.state.value.allTracks.isEmpty()) {
                        controller.ensureLibraryLoadedFromStorage()
                    }
                    when (action) {
                        MusicWidgetUpdater.ACTION_PLAY_PAUSE -> controller.togglePlayPause()
                        MusicWidgetUpdater.ACTION_NEXT -> controller.skipNext()
                        MusicWidgetUpdater.ACTION_PREVIOUS -> controller.skipPrevious()
                    }
                    val updatedState = controller.state.value
                    MusicWidgetUpdater.updateAllWidgets(context, updatedState)
                    if (updatedState.isPlaying) {
                        MusicPlaybackService.startOrUpdate(context)
                    } else {
                        MusicPlaybackService.stop(context)
                    }
                } finally {
                    pendingResult?.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
