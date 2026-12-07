package com.speedyzyzz.auralis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

class AudioEngineService : Service() {

    companion object {
        private const val TAG = "AuralisEngine"
        private const val CHANNEL_ID = "auralis_dsp_channel"
        private const val NOTIF_ID = 1001
        const val ACTION_SYNC_STATE = "com.speedyzyzz.auralis.SYNC_STATE"
        const val ACTION_TOGGLE = "com.speedyzyzz.auralis.TOGGLE"
        const val ACTION_STOP = "com.speedyzyzz.auralis.STOP"

        // Smooth ramping inspired by cadence splicer.rs (80ms = 16 steps x 5ms)
        private const val RAMP_STEPS = 16
        private const val RAMP_STEP_MS = 5L
        private const val MAX_BOOST_MB = 1800f // +18.0 dB max clean boost

        fun sync(context: Context) {
            val intent = Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_SYNC_STATE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun toggle(context: Context) {
            val intent = Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_TOGGLE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var rampJob: Job? = null

    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    // Track current applied DSP state for smooth cosine interpolation
    private var appliedBoost = 0f
    private var appliedBass = 0f
    private var appliedSpatial = 0f
    private var appliedBands = FloatArray(10) { 0f }

    private lateinit var audioManager: AudioManager
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshOutputDevice(triggerAutoEnable = true)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshOutputDevice(triggerAutoEnable = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        AudioStateStore.init(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        startForegroundWithNotif()
        initAudioEffects()
        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        refreshOutputDevice(triggerAutoEnable = false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AudioStateStore.init(this)
        when (intent?.action) {
            ACTION_STOP -> {
                AudioStateStore.update(this) { it.copy(isEnabled = false) }
                rampToState(AudioStateStore.state.value)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                val next = !AudioStateStore.state.value.isEnabled
                AudioStateStore.update(this) { it.copy(isEnabled = next) }
            }
        }
        startForegroundWithNotif()
        rampToState(AudioStateStore.state.value)
        AudioBoostTileService.requestSync(this)
        return START_STICKY
    }

    private fun initAudioEffects() {
        val sessionId = 0 // Global output mix
        try {
            loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                setTargetGain(0)
                enabled = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "LoudnessEnhancer init warning: ${e.message}")
        }

        try {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                false, 0, // PreEQ off
                false, 0, // MBC off (use PostEQ + Limiter for clean low latency)
                true, 10, // 10-band PostEQ on
                true      // Hard Anti-Clipping Limiter on
            ).build()

            dynamicsProcessing = DynamicsProcessing(0, sessionId, cfg).apply {
                val eq = DynamicsProcessing.Eq(true, true, 10)
                for (i in 0 until 10) {
                    val band = DynamicsProcessing.EqBand(true, SoundPresets.FREQUENCIES_HZ[i], 0f)
                    eq.setBand(i, band)
                }
                setPostEqAllChannelsTo(eq)

                val limiter = DynamicsProcessing.Limiter(
                    true,
                    true,
                    0,
                    1.0f,   // attackTime ms (ultra fast)
                    60.0f,  // releaseTime ms (smooth)
                    10.0f,  // ratio (brickwall anti-clip)
                    -1.5f,  // threshold dB
                    0.0f    // postGain dB
                )
                setLimiterAllChannelsTo(limiter)
                enabled = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "DynamicsProcessing init warning: ${e.message}")
        }

        try {
            bassBoost = BassBoost(0, sessionId).apply {
                if (strengthSupported) setStrength(0)
                enabled = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "BassBoost init warning: ${e.message}")
        }

        try {
            virtualizer = Virtualizer(0, sessionId).apply {
                if (strengthSupported) setStrength(0)
                enabled = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Virtualizer init warning: ${e.message}")
        }
    }

    private fun rampToState(target: AudioUiState) {
        val targetBoost = if (target.isEnabled) target.boostPercent else 0f
        val targetBass = if (target.isEnabled) target.bassPercent else 0f
        val targetSpatial = if (target.isEnabled) target.spatialPercent else 0f
        val targetBands = if (target.isEnabled) target.bandsDb.toFloatArray() else FloatArray(10) { 0f }

        val startBoost = appliedBoost
        val startBass = appliedBass
        val startSpatial = appliedSpatial
        val startBands = appliedBands.copyOf()

        rampJob?.cancel()
        rampJob = scope.launch {
            AudioStateStore.updateTransient { it.copy(isRamping = true) }
            try {
                // Ensure effects are enabled before ramping up
                if (target.isEnabled) {
                    setEffectsEnabled(true)
                }

                for (step in 1..RAMP_STEPS) {
                    val t = step.toFloat() / RAMP_STEPS.toFloat()
                    // Smooth half-cosine ease-in-out curve (click-free DSP splice)
                    val ease = (1.0 - cos(t * PI)) / 2.0
                    val f = ease.toFloat()

                    val curBoost = startBoost + (targetBoost - startBoost) * f
                    val curBass = startBass + (targetBass - startBass) * f
                    val curSpatial = startSpatial + (targetSpatial - startSpatial) * f
                    val curBands = FloatArray(10) { i ->
                        startBands[i] + (targetBands[i] - startBands[i]) * f
                    }

                    applyInstantDsp(
                        boostPercent = curBoost,
                        bassPercent = curBass,
                        spatialPercent = curSpatial,
                        bandsDb = curBands,
                        limiterEnabled = target.limiterEnabled,
                        limiterThresholdDb = target.limiterThresholdDb
                    )

                    appliedBoost = curBoost
                    appliedBass = curBass
                    appliedSpatial = curSpatial
                    appliedBands = curBands

                    if (step < RAMP_STEPS) delay(RAMP_STEP_MS)
                }

                if (!target.isEnabled) {
                    setEffectsEnabled(false)
                }
            } finally {
                AudioStateStore.updateTransient { it.copy(isRamping = false) }
            }
        }
    }

    private fun setEffectsEnabled(enabled: Boolean) {
        try { loudnessEnhancer?.enabled = enabled } catch (_: Exception) {}
        try { dynamicsProcessing?.enabled = enabled } catch (_: Exception) {}
        try { bassBoost?.enabled = enabled } catch (_: Exception) {}
        try { virtualizer?.enabled = enabled } catch (_: Exception) {}
    }

    private fun applyInstantDsp(
        boostPercent: Float,
        bassPercent: Float,
        spatialPercent: Float,
        bandsDb: FloatArray,
        limiterEnabled: Boolean,
        limiterThresholdDb: Float
    ) {
        try {
            val gainMb = ((boostPercent / 200f) * MAX_BOOST_MB).roundToInt().coerceIn(0, MAX_BOOST_MB.toInt())
            loudnessEnhancer?.setTargetGain(gainMb)
        } catch (_: Exception) {}

        try {
            dynamicsProcessing?.let { dp ->
                for (i in 0 until 10) {
                    val band = DynamicsProcessing.EqBand(true, SoundPresets.FREQUENCIES_HZ[i], bandsDb[i].coerceIn(-12f, 12f))
                    dp.setPostEqBandAllChannelsTo(i, band)
                }
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    limiterEnabled,
                    0,
                    1.0f,
                    60.0f,
                    10.0f,
                    limiterThresholdDb,
                    0.0f
                )
                dp.setLimiterAllChannelsTo(limiter)
            }
        } catch (_: Exception) {}

        try {
            val bassStrength = ((bassPercent / 100f) * 1000f).roundToInt().coerceIn(0, 1000).toShort()
            bassBoost?.takeIf { it.strengthSupported }?.setStrength(bassStrength)
        } catch (_: Exception) {}

        try {
            val spatialStrength = ((spatialPercent / 100f) * 1000f).roundToInt().coerceIn(0, 1000).toShort()
            virtualizer?.takeIf { it.strengthSupported }?.setStrength(spatialStrength)
        } catch (_: Exception) {}
    }

    private fun refreshOutputDevice(triggerAutoEnable: Boolean) {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        var wired = false
        var label = "PHONE SPEAKER"

        for (dev in outputs) {
            when (dev.type) {
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> {
                    wired = true
                    label = "USB-C WIRED EARPHONES"
                    break
                }
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> {
                    wired = true
                    label = "WIRED EARPHONES"
                    break
                }
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET -> {
                    label = "BLUETOOTH AUDIO"
                }
            }
        }

        val cur = AudioStateStore.state.value
        AudioStateStore.updateTransient {
            it.copy(outputDeviceLabel = label, isWiredConnected = wired)
        }

        if (triggerAutoEnable && wired && cur.autoWiredProfile && !cur.isEnabled) {
            val earpods = SoundPresets.byId("earpods")
            AudioStateStore.update(this) {
                it.copy(
                    isEnabled = true,
                    activePresetId = earpods.id,
                    boostPercent = earpods.boostPercent,
                    bassPercent = earpods.bassPercent,
                    spatialPercent = earpods.spatialPercent,
                    bandsDb = earpods.bandsDb,
                    limiterThresholdDb = earpods.limiterThresholdDb
                )
            }
            startForegroundWithNotif()
            rampToState(AudioStateStore.state.value)
            AudioBoostTileService.requestSync(this)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Osai Audio Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active audio boost and equalizer status"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val st = AudioStateStore.state.value
        val presetName = SoundPresets.ALL.find { it.id == st.activePresetId }?.name ?: "CUSTOM"
        val statusText = if (st.isEnabled) {
            "$presetName • +${st.boostPercent.roundToInt()}% GAIN • ${st.outputDeviceLabel}"
        } else {
            "STANDBY • ${st.outputDeviceLabel}"
        }

        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleIntent = PendingIntent.getService(
            this, 1,
            Intent(this, AudioEngineService::class.java).apply { action = ACTION_TOGGLE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_boost)
            .setContentTitle(if (st.isEnabled) "OSAI ACTIVE" else "OSAI PAUSED")
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(st.isEnabled)
            .setSilent(true)
            .addAction(0, if (st.isEnabled) "PAUSE" else "ENABLE", toggleIntent)
            .build()
    }

    private fun startForegroundWithNotif() {
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { audioManager.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) {}
        rampJob?.cancel()
        scope.cancel()
        try { loudnessEnhancer?.release() } catch (_: Exception) {}
        try { dynamicsProcessing?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
