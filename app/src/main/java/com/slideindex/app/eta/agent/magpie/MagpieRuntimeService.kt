package com.slideindex.app.eta.agent.magpie

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.slideindex.app.MainActivity
import com.slideindex.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 保持 Magpie 本机进程处于前台，避免应用进入缓存态后网关被系统冻结。
 * 页面退出不会结束正在下载安装的任务。
 */
class MagpieRuntimeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        enterForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        enterForeground()
        return when (intent?.action) {
            ACTION_INSTALL -> {
                scope.launch {
                    while (MagpieGatewayHost.isInstalling()) {
                        delay(INSTALL_POLL_INTERVAL_MS)
                    }
                    val snapshot = MagpieGatewayHost.refresh(applicationContext)
                    if (snapshot.runState != MagpieRunState.RUNNING_MANAGED) {
                        stopSelf()
                    }
                }
                START_NOT_STICKY
            }
            else -> {
                scope.launch {
                    val app = applicationContext
                    val snapshot = MagpieGatewayHost.refresh(app)
                    when {
                        snapshot.runState == MagpieRunState.RUNNING_MANAGED -> Unit
                        snapshot.runState == MagpieRunState.RUNNING_EXTERNAL -> stopSelf()
                        !snapshot.installed -> stopSelf()
                        else -> {
                            val result = MagpieGatewayHost.start(app)
                            if (result !is MagpieActionResult.Success) stopSelf()
                        }
                    }
                }
                START_STICKY
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun enterForeground() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_magpie)
            .setContentTitle(getString(R.string.magpie_title))
            .setContentText(getString(R.string.magpie_status_running))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.magpie_title),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
            description = getString(R.string.magpie_status_running)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "magpie_gateway"
        private const val NOTIFICATION_ID = 7311
        private const val ACTION_INSTALL = "com.slideindex.app.eta.action.MAGPIE_INSTALL"
        private const val INSTALL_POLL_INTERVAL_MS = 500L

        fun initialize(context: Context) {
            context.applicationContext
        }

        fun ensureStarted(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, MagpieRuntimeService::class.java),
                )
            }
        }

        fun startInstall(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, MagpieRuntimeService::class.java).setAction(ACTION_INSTALL),
                )
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MagpieRuntimeService::class.java))
            }
        }
    }
}
