package com.fixvol.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.fixvol.app.R
import com.fixvol.app.audio.AudioCategory
import com.fixvol.app.audio.AudioRouteDetector
import com.fixvol.app.audio.PlaybackEvent
import com.fixvol.app.audio.PlaybackState
import com.fixvol.app.audio.PlaybackMonitor
import com.fixvol.app.core.EventCoordinator
import com.fixvol.app.core.NativeVolumeController
import com.fixvol.app.data.FixVolSettings
import com.fixvol.app.data.SettingsRepository
import com.fixvol.app.ui.MainActivity
import com.fixvol.app.ui.ScreenshotActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class PlaybackMonitorService : LifecycleService() {

    private lateinit var playbackMonitor: PlaybackMonitor
    private lateinit var nativeVolumeController: NativeVolumeController
    private lateinit var eventCoordinator: EventCoordinator
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var audioRouteDetector: AudioRouteDetector

    private var currentSettings: FixVolSettings = FixVolSettings()
    private var currentVolumeLevel: Int = 0
    private var currentMaxVolume: Int = 0
    private var isMuted: Boolean = false
    private var volumeReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "PlaybackMonitorService onCreate")
        _monitoringStatus.value = MonitoringStatus.STARTING

        nativeVolumeController = NativeVolumeController(this)
        eventCoordinator = EventCoordinator(nativeVolumeController)
        audioRouteDetector = AudioRouteDetector(this)
        playbackMonitor = PlaybackMonitor(this, audioRouteDetector)
        settingsRepository = SettingsRepository(this)

        createNotificationChannel()
        refreshCurrentVolume()

        val notification = createNotification()
        startForeground(NOTIFICATION_ID, notification)

        // Dynamic BroadcastReceiver for volume changes
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    refreshCurrentVolume()
                }
            }
        }
        volumeReceiver = receiver
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }

        // Monitor dynamic audio route changes
        audioRouteDetector.startMonitoring { oldRoute, newRoute ->
            Log.i(TAG, "Audio route changed from $oldRoute to $newRoute")
            eventCoordinator.processRouteTransition(newRoute)
        }

        // Observe settings changes
        settingsRepository.settingsFlow.onEach { settings ->
            currentSettings = settings
            eventCoordinator.cooldownMs = settings.cooldownMs
            eventCoordinator.triggerOnlyOnFirstPlay = settings.triggerOnlyOnFirstPlay
            if (!settings.enabled) {
                stopSelf()
            }
        }.launchIn(lifecycleScope)

        // Listen to playback events
        playbackMonitor.events.onEach { event ->
            eventCoordinator.processEvent(
                event = event,
                globalRules = currentSettings.globalRules,
                appRules = currentSettings.appRules
            )
        }.launchIn(lifecycleScope)

        _monitoringStatus.value = if (playbackMonitor.startMonitoring()) {
            MonitoringStatus.LISTENING
        } else {
            Log.w(TAG, "Automatic playback monitoring unavailable; manual controls retained")
            MonitoringStatus.UNAVAILABLE
        }
        updateNotification()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "PlaybackMonitorService onDestroy")
        volumeReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to unregister volume receiver", e)
            }
        }
        volumeReceiver = null
        audioRouteDetector.stopMonitoring()
        playbackMonitor.stopMonitoring()
        _monitoringStatus.value = MonitoringStatus.STOPPED
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            TRIGGER_VOLUME_ACTION -> {
                Log.d(TAG, "Notification tap triggered volume panel request")
                try {
                    eventCoordinator.processEvent(
                        event = PlaybackEvent(
                            id = "notification_tap",
                            packageName = "notification_tap",
                            uid = 0,
                            usage = null,
                            contentType = null,
                            category = AudioCategory.MEDIA,
                            state = PlaybackState.ACTIVE
                        ),
                        globalRules = currentSettings.globalRules,
                        appRules = currentSettings.appRules
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to trigger volume from notification", e)
                }
            }
            VOL_UP_ACTION -> {
                Log.d(TAG, "Notification Vol+ action triggered")
                val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                manager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                refreshCurrentVolume()
            }
            VOL_DOWN_ACTION -> {
                Log.d(TAG, "Notification Vol- action triggered")
                val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                manager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                refreshCurrentVolume()
            }
            MUTE_ACTION -> {
                Log.d(TAG, "Notification Mute action triggered")
                val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    manager?.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                } else {
                    val current = manager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                    if (current > 0) {
                        manager?.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                    } else {
                        manager?.setStreamVolume(AudioManager.STREAM_MUSIC, 1, AudioManager.FLAG_SHOW_UI)
                    }
                }
                refreshCurrentVolume()
            }
            SCREENSHOT_ACTION -> {
                Log.d(TAG, "Notification screenshot action triggered")
                try {
                    val intent = Intent(this, ScreenshotActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    startActivity(intent)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to launch screenshot activity", e)
                }
            }
            LOCK_SCREEN_ACTION -> {
                Log.d(TAG, "Notification lock screen action triggered")
                lockScreen()
            }
            POWER_MENU_ACTION -> {
                Log.d(TAG, "Notification power menu action triggered")
                openPowerMenu()
            }
            OPEN_APP_ACTION -> {
                Log.d(TAG, "Notification open app action triggered")
                openApp()
            }
        }
        return START_STICKY
    }

    private fun lockScreen() {
        // Try PowerManager.goToSleep (API 29+) first, via reflection since minSdk < 29
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (powerManager?.isInteractive == true) {
                    val goToSleep = PowerManager::class.java.getMethod("goToSleep", Long::class.java)
                    goToSleep.invoke(powerManager, SystemClock.uptimeMillis())
                    Log.d(TAG, "Screen locked via PowerManager.goToSleep")
                    return
                }
            } catch (e: Exception) {
                Log.w(TAG, "PowerManager.goToSleep failed, falling back", e)
            }
        }
        try {
            sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            Log.d(TAG, "Screen lock via ACTION_SCREEN_OFF broadcast fallback")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to lock screen", e)
        }
    }

    private fun openPowerMenu() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && powerManager?.isInteractive == true) {
                val devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                val adminComponent = ComponentName(this, DeviceAdminReceiver::class.java)
                if (devicePolicyManager?.isAdminActive(adminComponent) == true) {
                    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    startActivity(intent)
                    Log.d(TAG, "Opened power usage settings")
                } else {
                    Log.d(TAG, "Power menu not available without DeviceAdmin")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open power menu", e)
        }
    }

    private fun openApp() {
        try {
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)
            Log.d(TAG, "Opened main app")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open app", e)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FixVol Service Status",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Volume controls and automatic playback monitoring status"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FixVol")
            .setContentText(formatNotificationText(currentVolumeLevel, currentMaxVolume, isMuted, detailed = false))
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                R.drawable.ic_menu_music,
                "Vol +",
                createVolUpPendingIntent()
            )
            .addAction(
                R.drawable.ic_menu_music,
                "Vol -",
                createVolDownPendingIntent()
            )
            .addAction(
                android.R.drawable.ic_lock_silent_mode_off,
                "Mute",
                createMutePendingIntent()
            )
            .addAction(
                R.drawable.ic_menu_music,
                "Volume",
                createTriggerPendingIntent()
            )
            .addAction(
                R.drawable.ic_menu_camera,
                "Screenshot",
                createScreenshotPendingIntent()
            )
            .setContentIntent(createTriggerPendingIntent())
            .build()
    }

    private fun createVolUpPendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = VOL_UP_ACTION
        }
        return PendingIntent.getService(
            this,
            VOL_UP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createVolDownPendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = VOL_DOWN_ACTION
        }
        return PendingIntent.getService(
            this,
            VOL_DOWN_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createMutePendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = MUTE_ACTION
        }
        return PendingIntent.getService(
            this,
            MUTE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createTriggerPendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = TRIGGER_VOLUME_ACTION
        }
        return PendingIntent.getService(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createScreenshotPendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = SCREENSHOT_ACTION
        }
        return PendingIntent.getService(
            this,
            SCREENSHOT_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createLockScreenPendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = LOCK_SCREEN_ACTION
        }
        return PendingIntent.getService(
            this,
            LOCK_SCREEN_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createPowerMenuPendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = POWER_MENU_ACTION
        }
        return PendingIntent.getService(
            this,
            POWER_MENU_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createOpenAppPendingIntent(): PendingIntent {
        val intent = Intent(this, PlaybackMonitorService::class.java).apply {
            action = OPEN_APP_ACTION
        }
        return PendingIntent.getService(
            this,
            OPEN_APP_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun refreshCurrentVolume() {
        val manager = applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        currentVolumeLevel = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        currentMaxVolume = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        isMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            manager.isStreamMute(AudioManager.STREAM_MUSIC)
        } else {
            currentVolumeLevel == 0
        }
        updateNotification()
    }

    private fun updateNotification() {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FixVol")
            .setContentText(formatNotificationText(currentVolumeLevel, currentMaxVolume, isMuted, detailed = true, monitoring = _monitoringStatus.value))
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                R.drawable.ic_menu_music,
                "Vol +",
                createVolUpPendingIntent()
            )
            .addAction(
                R.drawable.ic_menu_music,
                "Vol -",
                createVolDownPendingIntent()
            )
            .addAction(
                android.R.drawable.ic_lock_silent_mode_off,
                "Mute",
                createMutePendingIntent()
            )
            .addAction(
                R.drawable.ic_menu_music,
                "Volume",
                createTriggerPendingIntent()
            )
            .addAction(
                R.drawable.ic_menu_camera,
                "Screenshot",
                createScreenshotPendingIntent()
            )
            .setContentIntent(createTriggerPendingIntent())
            .build()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    enum class MonitoringStatus { STOPPED, STARTING, LISTENING, UNAVAILABLE }

    companion object {
        private val _monitoringStatus = MutableStateFlow(MonitoringStatus.STOPPED)
        val monitoringStatus = _monitoringStatus.asStateFlow()
        private const val TAG = "PlaybackMonitorService"
        private const val CHANNEL_ID = "fixvol_monitoring_channel"
        private const val NOTIFICATION_ID = 1001

        const val TRIGGER_VOLUME_ACTION = "com.fixvol.app.ACTION_TRIGGER_VOLUME"
        const val VOL_UP_ACTION = "com.fixvol.app.ACTION_VOL_UP"
        const val VOL_DOWN_ACTION = "com.fixvol.app.ACTION_VOL_DOWN"
        const val MUTE_ACTION = "com.fixvol.app.ACTION_MUTE"

        // Aliases for compatibility
        const val ACTION_VOLUME_UP = VOL_UP_ACTION
        const val ACTION_VOLUME_DOWN = VOL_DOWN_ACTION
        const val ACTION_VOLUME_MUTE = MUTE_ACTION

        const val SCREENSHOT_ACTION = "com.fixvol.app.ACTION_SCREENSHOT"
        const val LOCK_SCREEN_ACTION = "com.fixvol.app.ACTION_LOCK_SCREEN"
        const val POWER_MENU_ACTION = "com.fixvol.app.ACTION_POWER_MENU"
        const val OPEN_APP_ACTION = "com.fixvol.app.ACTION_OPEN_APP"

        private const val VOL_UP_REQUEST_CODE = 10
        private const val VOL_DOWN_REQUEST_CODE = 11
        private const val MUTE_REQUEST_CODE = 12
        private const val SCREENSHOT_REQUEST_CODE = 2
        private const val LOCK_SCREEN_REQUEST_CODE = 3
        private const val POWER_MENU_REQUEST_CODE = 4
        private const val OPEN_APP_REQUEST_CODE = 5

        fun formatNotificationText(
            volume: Int, maxVolume: Int, isMuted: Boolean, detailed: Boolean = true,
            monitoring: MonitoringStatus = MonitoringStatus.LISTENING
        ): String {
            val volStr = if (isMuted) "Muted ($volume / $maxVolume)" else "$volume / $maxVolume"
            if (!detailed) return "Volume: $volStr"
            val status = when (monitoring) {
                MonitoringStatus.LISTENING -> "Playback callback registered"
                MonitoringStatus.STARTING -> "Starting automatic monitoring"
                MonitoringStatus.UNAVAILABLE -> "Automatic monitoring unavailable; manual controls retained"
                MonitoringStatus.STOPPED -> "Automatic monitoring stopped"
            }
            return "Volume: $volStr — $status"
        }

        fun startService(context: Context) {
            val intent = Intent(context, PlaybackMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, PlaybackMonitorService::class.java)
            context.stopService(intent)
        }
    }
}
