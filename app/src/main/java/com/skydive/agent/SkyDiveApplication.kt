package com.skydive.agent

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SkyDiveApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return

        val agentChannel = NotificationChannel(
            CHANNEL_AGENT_SESSION,
            getString(R.string.notification_channel_agent),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_agent_desc)
            setShowBadge(false)
        }

        val captureChannel = NotificationChannel(
            CHANNEL_SCREEN_CAPTURE,
            getString(R.string.notification_channel_capture),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_capture_desc)
            setShowBadge(false)
        }

        nm.createNotificationChannel(agentChannel)
        nm.createNotificationChannel(captureChannel)
    }

    companion object {
        const val CHANNEL_AGENT_SESSION = "skydive_agent_session"
        const val CHANNEL_SCREEN_CAPTURE = "skydive_screen_capture"
    }
}
