package com.biplov.kaihatch.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.biplov.kaihatch.MainActivity
import com.biplov.kaihatch.R
import com.biplov.kaihatch.model.AppAccentPalette
import com.biplov.kaihatch.ui.theme.notificationColor

class HatchNotificationCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == HatchNotificationHelper.ACTION_CANCEL_TASK) {
            val isExtractingNow = ArchiveJobRunner.isExtractionActive() ||
                ArchiveJobRunner.extractionProgress.value.status.isActiveSession
            if (isExtractingNow) {
                // Never bypass Stop confirmation for active extraction (especially destructive Hatch Mode):
                // request Stop confirmation in-app and bring MainActivity to foreground with the dialog open.
                HatchNotificationHelper.onStopConfirmationRequested?.invoke()
                try {
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        action = HatchNotificationHelper.ACTION_CONFIRM_STOP_FROM_NOTIFICATION
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    context.startActivity(openIntent)
                } catch (_: Throwable) {
                }
            } else {
                HatchNotificationHelper.onCancelRequested?.invoke()
                HatchNotificationHelper.cancelProgressNotification(context)
            }
        }
    }
}

/**
 * Foreground Service + Partial WakeLock that keeps KaiHatch in Android's top/foreground
 * cgroup scheduling bucket when the user switches apps or turns off the screen.
 * Prevents the OS from pinning decompression threads to efficiency cores or throttling
 * FUSE / blkio disk throughput down to 100–500 KB/s in the background.
 */
class HatchForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_FOREGROUND) {
            releaseWakeLock()
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Throwable) {
            }
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        val notification = HatchNotificationHelper.buildStartingNotification(
            context = this,
            title = intent?.getStringExtra(EXTRA_TITLE),
            line = intent?.getStringExtra(EXTRA_SUBTITLE)
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    HatchNotificationHelper.NOTIFICATION_PROGRESS_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(HatchNotificationHelper.NOTIFICATION_PROGRESS_ID, notification)
            }
        } catch (_: Throwable) {
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "KaiHatch::ArchiveEngineWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(30 * 60 * 1000L) // 30-minute safety ceiling
            }
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) it.release()
            }
            wakeLock = null
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ACTION_START_FOREGROUND = "com.biplov.kaihatch.ACTION_START_FOREGROUND"
        const val ACTION_STOP_FOREGROUND = "com.biplov.kaihatch.ACTION_STOP_FOREGROUND"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
    }
}

/**
 * Shows the app's own icon in the accent color. From Android 17, notifications show the home screen icon instead,
 * unless the app asks for this one. The key is Notification.EXTRA_PREFER_SMALL_ICON, added in API 37.
 */
internal fun NotificationCompat.Builder.setAppIcon(): NotificationCompat.Builder =
    setSmallIcon(R.drawable.ic_stat_notify)
        .addExtras(Bundle().apply { putBoolean("android.app.preferSmallIcon", true) })

object HatchNotificationHelper {

    const val ACTION_CANCEL_TASK = "com.biplov.kaihatch.ACTION_CANCEL_TASK"
    const val ACTION_CONFIRM_STOP_FROM_NOTIFICATION = "com.biplov.kaihatch.ACTION_CONFIRM_STOP_EXTRACTION"

    private const val CHANNEL_LIVE_PROGRESS_ID = "kaihatch_live_progress_channel"
    private const val CHANNEL_COMPLETION_ID = "kaihatch_completion_channel"

    const val NOTIFICATION_PROGRESS_ID = 2001
    private const val NOTIFICATION_COMPLETION_ID = 2002

    @Volatile
    var onCancelRequested: (() -> Unit)? = null

    @Volatile
    var onStopConfirmationRequested: (() -> Unit)? = null

    @Volatile
    private var lastUpdateTimestamp: Long = 0L

    @Volatile
    private var channelsCreated: Boolean = false

    @Volatile
    private var isForegroundServiceRunning: Boolean = false

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun ensureChannels(context: Context, forceUpdate: Boolean = false) {
        if (channelsCreated && !forceUpdate) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val locContext = LanguageHelper.wrapContext(context)

            val progressChannel = NotificationChannel(
                CHANNEL_LIVE_PROGRESS_ID,
                locContext.getString(R.string.notif_channel_progress_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = locContext.getString(R.string.notif_channel_progress_desc)
                setShowBadge(true)
            }

            val completionChannel = NotificationChannel(
                CHANNEL_COMPLETION_ID,
                locContext.getString(R.string.notif_channel_completion_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = locContext.getString(R.string.notif_channel_completion_desc)
            }

            manager.createNotificationChannel(progressChannel)
            manager.createNotificationChannel(completionChannel)
        }
        channelsCreated = true
    }

    fun startForegroundExecution(context: Context, title: String, subtitle: String) {
        ensureChannels(context)
        if (isForegroundServiceRunning) return
        isForegroundServiceRunning = true
        try {
            val serviceIntent = Intent(context, HatchForegroundService::class.java).apply {
                action = HatchForegroundService.ACTION_START_FOREGROUND
                putExtra(HatchForegroundService.EXTRA_TITLE, title)
                putExtra(HatchForegroundService.EXTRA_SUBTITLE, subtitle)
            }
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Throwable) {
            try {
                context.startService(Intent(context, HatchForegroundService::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    fun stopForegroundExecution(context: Context) {
        if (!isForegroundServiceRunning) return
        isForegroundServiceRunning = false
        try {
            context.stopService(Intent(context, HatchForegroundService::class.java))
        } catch (_: Throwable) {
        }
    }

    /**
     * Fast pre-check so callers can skip string formatting and coroutine dispatch when throttled.
     */
    fun shouldDispatchLiveUpdate(forceUpdate: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        if (!forceUpdate && (now - lastUpdateTimestamp) < 600L) {
            return false
        }
        lastUpdateTimestamp = now
        return true
    }

    /** Shown until the first real progress arrives. */
    fun buildStartingNotification(context: Context, title: String?, line: String?): Notification {
        val locContext = LanguageHelper.wrapContext(context)
        return buildProgressNotification(
            locContext,
            ArchiveNotificationText(
                title = title ?: locContext.getString(R.string.notif_working_title),
                line = line ?: locContext.getString(R.string.notif_preparing),
                indeterminate = true
            )
        )
    }

    internal fun buildProgressNotification(context: Context, text: ArchiveNotificationText): Notification {
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val permille = (text.fraction.coerceIn(0f, 1f) * 1000f).toInt()

        fun base() = NotificationCompat.Builder(context, CHANNEL_LIVE_PROGRESS_ID)
            .setAppIcon()
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setColor(accentColor(context))
            .setProgress(1000, permille, text.indeterminate)

        // The lock screen shows this one when the phone is set to hide sensitive content.
        val withoutFileNames = base()
            .setContentTitle(context.getString(R.string.notif_working_title))
            .setContentText(text.percent)
            .build()

        val builder = base()
            .setContentTitle(text.title)
            .setContentText(text.line)
            .setShortCriticalText(if (text.indeterminate || text.percent.isEmpty()) "…" else text.percent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(withoutFileNames)
            .setColorized(false)
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)

        if (text.percent.isNotEmpty()) builder.setSubText(text.percent)
        if (text.detail.isNotEmpty()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText("${text.line}\n${text.detail}"))
        }
        return builder.build()
    }

    /** The accent chosen in the app, so notifications match it. */
    fun accentColor(context: Context): Int {
        val saved = context.getSharedPreferences("kaihatch_settings", Context.MODE_PRIVATE)
            .getString("accent_palette", null)
        val palette = AppAccentPalette.entries.firstOrNull { it.name == saved } ?: AppAccentPalette.OCEAN
        return palette.notificationColor(context)
    }

    @SuppressLint("MissingPermission")
    internal fun showLiveProgressNotification(
        context: Context,
        text: ArchiveNotificationText,
        forceUpdate: Boolean = false,
        alreadyThrottled: Boolean = false
    ) {
        if (!alreadyThrottled && !shouldDispatchLiveUpdate(forceUpdate)) {
            return
        }

        if (!isForegroundServiceRunning) {
            startForegroundExecution(context, text.title, text.line)
        }

        if (!hasNotificationPermission(context)) return

        val notification = buildProgressNotification(context, text)

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_PROGRESS_ID, notification)
        } catch (_: Exception) {
        }
    }

    @Volatile
    internal var notificationEventObserverForTest: ((event: String, title: String, message: String) -> Unit)? = null

    @SuppressLint("MissingPermission")
    internal fun showCompletionNotification(context: Context, text: ArchiveNotificationText) {
        cancelProgressNotification(context)
        notificationEventObserverForTest?.invoke("completed", text.title, text.line)
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETION_ID)
            .setAppIcon()
            .setContentTitle(text.title)
            .setContentText(text.line)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setColor(accentColor(context))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_COMPLETION_ID, notification)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    internal fun showErrorNotification(context: Context, text: ArchiveNotificationText) {
        cancelProgressNotification(context)
        cancelCompletionNotification(context)
        notificationEventObserverForTest?.invoke("error", text.title, text.line)
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETION_ID)
            .setAppIcon()
            .setContentTitle(text.title)
            .setContentText(text.line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.line))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setColor(0xFFEF4444.toInt())
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_COMPLETION_ID, notification)
        } catch (_: Exception) {
        }
    }

    fun cancelCompletionNotification(context: Context) {
        notificationEventObserverForTest?.invoke("cancel_completion", "", "")
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_COMPLETION_ID)
        } catch (_: Exception) {
        }
    }

    fun cancelProgressNotification(context: Context) {
        notificationEventObserverForTest?.invoke("cancel_progress", "", "")
        stopForegroundExecution(context)
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_PROGRESS_ID)
        } catch (_: Exception) {
        }
    }
}
