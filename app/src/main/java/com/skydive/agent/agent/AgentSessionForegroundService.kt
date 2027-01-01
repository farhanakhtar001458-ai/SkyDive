package com.skydive.agent.agent

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.skydive.agent.MainActivity
import com.skydive.agent.R
import com.skydive.agent.SkyDiveApplication
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Visible indicator notification shown ONLY while a user-initiated agent task is actively running,
 * giving the user an immediate Stop control even when SkyDive is in the background.
 */
@AndroidEntryPoint
class AgentSessionForegroundService : Service() {

    @Inject
    lateinit var orchestrator: AgentOrchestrator

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            orchestrator.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TASK_TITLE)?.take(60) ?: "Executing task"
        val notification = buildNotification(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(taskTitle: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, AgentSessionForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, SkyDiveApplication.CHANNEL_AGENT_SESSION)
            .setSmallIcon(R.drawable.ic_notification_skydive)
            .setContentTitle("SkyDive is active")
            .setContentText(taskTitle)
            .setOngoing(true)
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.notification_stop_action), stopIntent)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 2041
        const val ACTION_START = "com.skydive.agent.action.START_AGENT_INDICATOR"
        const val ACTION_STOP = "com.skydive.agent.action.STOP_AGENT_INDICATOR"
        private const val EXTRA_TASK_TITLE = "task_title"

        fun createStartIntent(context: Context, title: String): Intent =
            Intent(context, AgentSessionForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TASK_TITLE, title)
            }
    }
}
