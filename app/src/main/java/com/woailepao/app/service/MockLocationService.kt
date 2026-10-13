package com.woailepao.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.woailepao.app.MainActivity

/**
 * Android 前台定位保活与通知交互服务。
 * 严格服从 SimulationController 单一 Actor 调度，携带代次标识 (generationId) 进行握手与生命周期回调，
 * 杜绝旧服务实例迟到回调污染新会话状态。
 */
class MockLocationService : Service() {

    companion object {
        const val CHANNEL_ID = "woailepao_location_service"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.woailepao.app.action.START"
        const val ACTION_PAUSE = "com.woailepao.app.action.PAUSE"
        const val ACTION_RESUME = "com.woailepao.app.action.RESUME"
        const val ACTION_STOP = "com.woailepao.app.action.STOP"

        const val EXTRA_GENERATION_ID = "com.woailepao.app.extra.GENERATION_ID"

        fun updateNotificationContent(context: Context, title: String, content: String) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val notification = buildNotification(context, title, content)
            notificationManager?.notify(NOTIFICATION_ID, notification)
        }

        fun cancelNotification(context: Context) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.cancel(NOTIFICATION_ID)
        }

        private fun buildNotification(context: Context, title: String, content: String): Notification {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val pauseIntent = Intent(context, MockLocationService::class.java).apply { action = ACTION_PAUSE }
            val pausePendingIntent = PendingIntent.getService(
                context,
                1,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val resumeIntent = Intent(context, MockLocationService::class.java).apply { action = ACTION_RESUME }
            val resumePendingIntent = PendingIntent.getService(
                context,
                2,
                resumeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val stopIntent = Intent(context, MockLocationService::class.java).apply { action = ACTION_STOP }
            val stopPendingIntent = PendingIntent.getService(
                context,
                3,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val controller = SimulationController.getInstance(context)
            val isPaused = controller.state.value.executionState == ExecutionState.PAUSED

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(content)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentIntent(contentPendingIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)

            if (isPaused) {
                builder.addAction(android.R.drawable.ic_media_play, "继续", resumePendingIntent)
            } else {
                builder.addAction(android.R.drawable.ic_media_pause, "暂停", pausePendingIntent)
            }
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "停止", stopPendingIntent)

            return builder.build()
        }
    }

    private val binder = LocalBinder()
    private var wakeLock: PowerManager.WakeLock? = null
    private var isForegroundActive = false
    private var serviceGenerationId: Long = -1L

    inner class LocalBinder : Binder() {
        fun getService(): MockLocationService = this@MockLocationService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = SimulationController.getInstance(this)
        when (intent?.action) {
            ACTION_START -> {
                val genId = intent.getLongExtra(EXTRA_GENERATION_ID, -1L)
                val resolvedGenId = if (genId > 0L) genId else controller.activeGenerationId
                serviceGenerationId = resolvedGenId
                startForegroundInternal(resolvedGenId)
            }
            ACTION_PAUSE -> {
                controller.pause(this)
            }
            ACTION_RESUME -> {
                controller.resume(this)
            }
            ACTION_STOP -> {
                controller.stop(this)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundInternal(generationId: Long) {
        if (!isForegroundActive) {
            val notification = buildNotification(this, "我爱乐跑：准备就绪", "正在初始化系统测试定位环境...")
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundActive = true

                val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "woailepao:mock_loc_wakelock")?.apply {
                    acquire(120 * 60 * 1000L)
                }
                SimulationController.getInstance(this).onServiceForegroundActive(generationId)
            } catch (e: Exception) {
                isForegroundActive = false
                SimulationController.getInstance(this).onServiceStartFailed(
                    "前台服务启动异常: ${e.message}",
                    generationId
                )
                stopSelf()
            }
        } else {
            SimulationController.getInstance(this).onServiceForegroundActive(generationId)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "我爱乐跑定位模拟服务",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "展示当前跑步模拟进度与系统定位注入状态，支持双向快捷控制"
        }
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        notificationManager?.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        super.onDestroy()
        val genId = serviceGenerationId
        SimulationController.getInstance(this).onServiceKilled(genId)

        wakeLock?.let {
            if (it.isHeld) {
                it.release()
            }
        }
        wakeLock = null
        isForegroundActive = false
    }
}
