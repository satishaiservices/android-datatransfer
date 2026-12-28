package `in`.satishyadav.setulan.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import `in`.satishyadav.setulan.MainActivity
import `in`.satishyadav.setulan.R
import `in`.satishyadav.setulan.SetuLanApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground Service managing the persistent LAN sharing notification ("Sharing active • 04:59 left"),
 * "Stop" notification action, and dynamic WifiLock + partial WakeLock held strictly while
 * transfers are active so multi-GB files never drop when the screen turns off.
 */
class LanTransferService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserverJob: Job? = null

    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var locksHeld = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initLocks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as SetuLanApplication
        val controller = app.sessionController

        if (intent?.action == ACTION_STOP_SESSION) {
            releaseTransferLocks()
            controller.terminateSessionImmediately(stopServiceToo = false)
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val initialText = buildStatusText(
            formattedTime = controller.state.value.formattedAutoOff,
            activeCount = controller.state.value.totalActiveTransfers
        )
        startForegroundSafely(buildNotification(initialText))

        observeSessionState()
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stateObserverJob?.cancel()
        releaseTransferLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeSessionState() {
        if (stateObserverJob != null) return
        val controller = (application as SetuLanApplication).sessionController

        stateObserverJob = serviceScope.launch {
            controller.state
                .map { Triple(it.isSharing, it.formattedAutoOff, it.totalActiveTransfers) }
                .distinctUntilChanged()
                .collect { (isSharing, formattedTime, activeTransfers) ->
                    if (!isSharing) {
                        releaseTransferLocks()
                        stopSelfCleanly()
                        return@collect
                    }

                    // Hold WifiLock & partial WakeLock ONLY while transfers are active
                    if (activeTransfers > 0) {
                        acquireTransferLocks()
                    } else {
                        releaseTransferLocks()
                    }

                    val text = buildStatusText(formattedTime, activeTransfers)
                    updateNotification(text)
                }
        }
    }

    private fun buildStatusText(formattedTime: String, activeCount: Int): String = if (activeCount > 0) {
        "Transferring ($activeCount active) • $formattedTime left"
    } else {
        "Sharing active • $formattedTime left"
    }

    private fun startForegroundSafely(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, LanTransferService::class.java).apply {
            action = ACTION_STOP_SESSION
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("SetuLAN")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPendingIntent
            )
            .build()
    }

    private fun updateNotification(contentText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SetuLAN Active Transfers",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows active local Wi-Fi sharing status and Stop control."
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    @Suppress("DEPRECATION")
    private fun initLocks() {
        val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifiLock = wifiManager?.createWifiLock(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            },
            "SetuLAN:ActiveTransferWifiLock"
        )?.apply { setReferenceCounted(false) }

        val powerManager = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SetuLAN:ActiveTransferWakeLock"
        )?.apply { setReferenceCounted(false) }
    }

    private fun acquireTransferLocks() {
        if (locksHeld) return
        runCatching {
            if (wifiLock?.isHeld == false) wifiLock?.acquire()
            if (wakeLock?.isHeld == false) wakeLock?.acquire(MAX_WAKELOCK_MS)
            locksHeld = true
        }
    }

    private fun releaseTransferLocks() {
        if (!locksHeld) return
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        locksHeld = false
    }

    private fun stopSelfCleanly() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val CHANNEL_ID = "setulan_transfer_channel"
        const val NOTIFICATION_ID = 4107
        const val ACTION_START_SESSION = "in.satishyadav.setulan.action.START_SESSION"
        const val ACTION_STOP_SESSION = "in.satishyadav.setulan.action.STOP_SESSION"
        private const val MAX_WAKELOCK_MS = 60L * 60L * 1000L // 1 hour safety ceiling

        fun start(context: Context) {
            val intent = Intent(context, LanTransferService::class.java).apply {
                action = ACTION_START_SESSION
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, LanTransferService::class.java))
            }
        }
    }
}
