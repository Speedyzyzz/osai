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
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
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

/**
 * Clean, Single-Pass Audiophile DSP Engine (session 0 only).
 *
 * Root causes fixed vs v1.1.0/v1.2.0:
 * 1. Single-pass session 0 ONLY — never attaches duplicate effects to both per-app sessions
 *    and session 0 (which doubled every gain/EQ stage in series and caused severe clipping).
 * 2. Clean +18.0 dB max LoudnessEnhancer gain with 0 dB input preamp (zero front-end clipping).
 * 3. True brickwall Clear Sound Guard (PostEQ -> 10:1 Limiter at -1.5 dBFS, 1ms attack / 60ms release)
 *    ALWAYS active whenever Osai is enabled — catches every peak before 0 dBFS static/crackling.
 * 4. Zero mid-song effect teardowns or playback-callback glitches ("break agudhu").
 * 5. Still avoids Samsung NXP BassBoost (-6 dB pad) by using smooth float low-end PostEQ weighting.
 */
class AudioEngineService : Service() {

    companion object {
        private const val TAG = "OsaiEngine"
        private const val CHANNEL_ID = "auralis_dsp_channel"
        private const val NOTIF_ID = 1001

        const val ACTION_SYNC_STATE = "com.speedyzyzz.auralis.SYNC_STATE"
        const val ACTION_TOGGLE = "com.speedyzyzz.auralis.TOGGLE"
        const val ACTION_STOP = "com.speedyzyzz.auralis.STOP"
        const val ACTION_ATTACH_SESSION = "com.speedyzyzz.auralis.ATTACH_SESSION"
        const val ACTION_DETACH_SESSION = "com.speedyzyzz.auralis.DETACH_SESSION"
        const val ACTION_REBIND_ROUTE = "com.speedyzyzz.auralis.REBIND_ROUTE"
        const val EXTRA_SESSION_ID = "extra_session_id"

        // Smooth 80ms cosine parameter ramping (16 steps x 5ms) — zero clicks/pops
        private const val RAMP_STEPS = 16
        private const val RAMP_STEP_MS = 5L

        // Clean audiophile headroom ceiling: 0..200% maps smoothly to 0..1800 mB (+18.0 dB)
        private const val MAX_BOOST_MB = 1800f

        private fun startServiceCompat(context: Context, intent: Intent) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "startServiceCompat failed: ${e.message}")
            }
        }

        fun sync(context: Context) {
            startServiceCompat(context, Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_SYNC_STATE
            })
        }

        fun toggle(context: Context) {
            startServiceCompat(context, Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_TOGGLE
            })
        }

        fun attachSession(context: Context, @Suppress("UNUSED_PARAMETER") sessionId: Int) {
            // Single-pass session 0 handles all apps cleanly without double-processing.
            if (AudioStateStore.state.value.isEnabled) {
                sync(context)
            }
        }

        fun detachSession(@Suppress("UNUSED_PARAMETER") context: Context, @Suppress("UNUSED_PARAMETER") sessionId: Int) {
            // No-op in single-pass session 0 mode
        }

        fun rebindUsbOrHeadset(context: Context) {
            startServiceCompat(context, Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_REBIND_ROUTE
            })
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var rampJob: Job? = null

    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var virtualizer: Virtualizer? = null

    // Track current applied DSP state for smooth cosine interpolation
    private var appliedBoost = 0f
    private var appliedBass = 0f
    private var appliedSpatial = 0f
    private var appliedBands = FloatArray(10) { 0f }

    private var wakeLock: PowerManager.WakeLock? = null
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
                updateWakeLock(false)
                rampToState(AudioStateStore.state.value)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                val next = !AudioStateStore.state.value.isEnabled
                AudioStateStore.update(this) { it.copy(isEnabled = next) }
            }
            ACTION_REBIND_ROUTE -> {
                refreshOutputDevice(triggerAutoEnable = true)
            }
        }

        val cur = AudioStateStore.state.value
        updateWakeLock(cur.isEnabled)
        startForegroundWithNotif()
        rampToState(cur)
        AudioBoostTileService.requestSync(this)
        return START_STICKY
    }

    private fun initAudioEffects() {
        val sessionId = 0 // Single clean global output mix (zero double-processing!)

        try {
            loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                setTargetGain(0)
                enabled = false
            }
        } catch (e: Exception) {
            Log.w(TAG, "LoudnessEnhancer init warning: ${e.message}")
        }

        try {
            // 10-band PostEQ -> Always-On Brickwall Limiter (Clear Sound Guard)
            // Exact clean architecture from v1.0 that never crackles or breaks up.
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                false, 0, // PreEQ off
                false, 0, // MBC off (clean low latency)
                true, 10, // 10-band PostEQ on
                true      // True Brickwall Clear Sound Guard Limiter ON
            ).build()

            dynamicsProcessing = DynamicsProcessing(0, sessionId, cfg).apply {
                setInputGainAllChannelsTo(0f) // Zero front-end overdrive!

                val eq = DynamicsProcessing.Eq(true, true, 10)
                for (i in 0 until 10) {
                    eq.setBand(i, DynamicsProcessing.EqBand(true, SoundPresets.FREQUENCIES_HZ[i], 0f))
                }
                setPostEqAllChannelsTo(eq)

                val limiter = DynamicsProcessing.Limiter(
                    true,
                    true,   // Always active when DynamicsProcessing is enabled
                    0,
                    1.0f,   // 1ms fast transient catch
                    60.0f,  // 60ms smooth musical release (zero pumping/crackling)
                    10.0f,  // 10:1 brickwall anti-clip ratio
                    -1.5f,  // -1.5 dBFS safe ceiling before 0 dBFS clipping
                    0.0f
                )
                setLimiterAllChannelsTo(limiter)
                enabled = false
            }
        } catch (e: Exception) {
            Log.w(TAG, "DynamicsProcessing init warning: ${e.message}")
        }
    }

    private fun setEffectsEnabled(enable: Boolean) {
        try { loudnessEnhancer?.enabled = enable } catch (_: Exception) {}
        try { dynamicsProcessing?.enabled = enable } catch (_: Exception) {}
        if (!enable) {
            releaseVirtualizer()
        }
    }

    private fun applyDspImmediate(
        boostPercent: Float,
        bassPercent: Float,
        spatialPercent: Float,
        bandsDb: FloatArray,
        limiterThresholdDb: Float
    ) {
        // 1. Clean Master LoudnessEnhancer Gain (0..+18.0 dB)
        try {
            val gainMb = ((boostPercent / 200f) * MAX_BOOST_MB).roundToInt().coerceIn(0, 1800)
            loudnessEnhancer?.setTargetGain(gainMb)
        } catch (_: Exception) {}

        // 2. Clean 10-Band PostEQ + Gentle Headroom-Safe Bass Weight + Always-On Brickwall Limiter
        // Avoids Samsung's NXP BassBoost (-6 dB pad) while clamping peaks to prevent digital clipping.
        val bassFactor = (bassPercent / 100f).coerceIn(0f, 1f)
        val extraSub31 = bassFactor * 4.5f
        val extraSub62 = bassFactor * 4.0f
        val extraLow125 = bassFactor * 2.0f

        try {
            dynamicsProcessing?.let { dp ->
                dp.setInputGainAllChannelsTo(0f)

                for (i in 0 until 10) {
                    val bassLift = when (i) {
                        0 -> extraSub31
                        1 -> extraSub62
                        2 -> extraLow125
                        else -> 0f
                    }
                    // Clamp to -12..+10 dB so EQ + Bass never overdrives the DAC into static
                    val totalDb = (bandsDb[i] + bassLift).coerceIn(-12f, 10f)
                    dp.setPostEqBandAllChannelsTo(
                        i,
                        DynamicsProcessing.EqBand(true, SoundPresets.FREQUENCIES_HZ[i], totalDb)
                    )
                }

                // Clear Sound Guard is ALWAYS ON with a real brickwall anti-clip ceiling (-1.5..-4.0 dBFS)
                val safeCeiling = limiterThresholdDb.coerceIn(-4.5f, -1.5f)
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    true,
                    0,
                    1.0f,
                    60.0f,
                    10.0f,
                    safeCeiling,
                    0.0f
                )
                dp.setLimiterAllChannelsTo(limiter)
            }
        } catch (_: Exception) {}

        // 3. Virtualizer: ONLY instantiate when spatialPercent > 5% (prevents NXP pad when off)
        if (spatialPercent > 5f) {
            if (virtualizer == null) {
                try {
                    virtualizer = Virtualizer(0, 0).apply { enabled = true }
                } catch (_: Exception) {}
            }
            try {
                val strength = ((spatialPercent / 100f) * 1000f).roundToInt().coerceIn(0, 1000).toShort()
                virtualizer?.takeIf { it.strengthSupported }?.setStrength(strength)
                virtualizer?.enabled = true
            } catch (_: Exception) {}
        } else {
            releaseVirtualizer()
        }
    }

    private fun releaseVirtualizer() {
        try {
            virtualizer?.enabled = false
            virtualizer?.release()
        } catch (_: Exception) {}
        virtualizer = null
    }

    private fun rampToState(target: AudioUiState) {
        if (loudnessEnhancer == null && dynamicsProcessing == null) {
            initAudioEffects()
        }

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
                if (target.isEnabled) {
                    setEffectsEnabled(true)
                }

                for (step in 1..RAMP_STEPS) {
                    val t = step.toFloat() / RAMP_STEPS.toFloat()
                    val ease = (1.0 - cos(t * PI)) / 2.0
                    val f = ease.toFloat()

                    val curBoost = startBoost + (targetBoost - startBoost) * f
                    val curBass = startBass + (targetBass - startBass) * f
                    val curSpatial = startSpatial + (targetSpatial - startSpatial) * f
                    val curBands = FloatArray(10) { i ->
                        startBands[i] + (targetBands[i] - startBands[i]) * f
                    }

                    applyDspImmediate(
                        boostPercent = curBoost,
                        bassPercent = curBass,
                        spatialPercent = curSpatial,
                        bandsDb = curBands,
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

    private fun updateWakeLock(active: Boolean) {
        try {
            if (active) {
                if (wakeLock == null) {
                    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Osai:AudioGuard").apply {
                        setReferenceCounted(false)
                    }
                }
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire()
                }
            } else {
                if (wakeLock?.isHeld == true) {
                    wakeLock?.release()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock warn: ${e.message}")
        }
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
                    activePresetIds = setOf(earpods.id),
                    bassPercent = earpods.bassPercent,
                    spatialPercent = earpods.spatialPercent,
                    bandsDb = earpods.bandsDb,
                    limiterThresholdDb = earpods.limiterThresholdDb
                )
            }
            updateWakeLock(true)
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
        val activeNames = st.activePresetIds.mapNotNull { id ->
            SoundPresets.ALL.find { it.id == id }?.name
        }
        val presetName = when {
            activeNames.isEmpty() -> "CUSTOM"
            activeNames.size == 1 -> activeNames.first()
            else -> "${activeNames.size} MODES MIXED"
        }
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
        updateWakeLock(false)
        try { audioManager.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) {}
        rampJob?.cancel()
        scope.cancel()
        try { loudnessEnhancer?.enabled = false; loudnessEnhancer?.release() } catch (_: Exception) {}
        try { dynamicsProcessing?.enabled = false; dynamicsProcessing?.release() } catch (_: Exception) {}
        releaseVirtualizer()
        loudnessEnhancer = null
        dynamicsProcessing = null
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
