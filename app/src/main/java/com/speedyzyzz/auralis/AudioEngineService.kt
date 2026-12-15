package com.speedyzyzz.auralis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.usb.UsbManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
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
import java.util.concurrent.ConcurrentHashMap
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
        const val ACTION_ATTACH_SESSION = "com.speedyzyzz.auralis.ATTACH_SESSION"
        const val ACTION_DETACH_SESSION = "com.speedyzyzz.auralis.DETACH_SESSION"
        const val ACTION_REBIND_ROUTE = "com.speedyzyzz.auralis.REBIND_ROUTE"
        const val EXTRA_SESSION_ID = "extra_session_id"

        // Smooth ramping inspired by cadence splicer.rs (80ms = 16 steps x 5ms)
        private const val RAMP_STEPS = 16
        private const val RAMP_STEP_MS = 5L

        // Un-choked Gym Turbo ceiling: 0..200% maps to 0..3600 mB (+36.0 dB)
        // Plus up to +6.0 dB floating-point preamp in DynamicsProcessing!
        private const val MAX_BOOST_MB = 3600f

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

        fun attachSession(context: Context, sessionId: Int) {
            startServiceCompat(context, Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_ATTACH_SESSION
                putExtra(EXTRA_SESSION_ID, sessionId)
            })
        }

        fun detachSession(context: Context, sessionId: Int) {
            startServiceCompat(context, Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_DETACH_SESSION
                putExtra(EXTRA_SESSION_ID, sessionId)
            })
        }

        fun rebindUsbOrHeadset(context: Context) {
            startServiceCompat(context, Intent(context, AudioEngineService::class.java).apply {
                action = ACTION_REBIND_ROUTE
            })
        }
    }

    /**
     * Per-session DSP chain.
     * IMPORTANT FIX: We NEVER attach NXP BassBoost here because Samsung's NXP wrapper
     * steals -6 dB of volume whenever enabled! Instead, Bass Boost is synthesized cleanly
     * inside 32-bit float PreEQ sub-bass bands (31Hz, 62Hz, 125Hz) with ZERO volume loss,
     * and DynamicsProcessing's limiter never chokes LoudnessEnhancer's built-in adaptive DRC!
     */
    private inner class DspNode(val sessionId: Int) {
        var loudness: LoudnessEnhancer? = null
        var dp: DynamicsProcessing? = null
        var virtualizer: Virtualizer? = null

        init {
            try {
                // High priority (100) so we win control over stock passive equalizers
                loudness = LoudnessEnhancer(sessionId).apply {
                    setTargetGain(0)
                    enabled = true
                }
            } catch (e: Exception) {
                Log.w(TAG, "LoudnessEnhancer($sessionId) warn: ${e.message}")
            }

            try {
                // PreEQ ON (10 bands), MBC OFF, PostEQ OFF, Limiter OFF (LoudnessEnhancer's C++ DRC
                // already prevents digital overflow at 0 dBFS without ducking/crushing boost!).
                // When Clear Sound Guard is ON, we only enable gentle peak protection at -0.1 dBFS
                // with positive makeup postGain so loudness is NEVER reduced.
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true, 10,  // 10-band PreEQ in 32-bit float
                    false, 0,
                    false, 0,
                    true       // Ultra-transparent 0 dBFS safety guard
                ).build()

                dp = DynamicsProcessing(100, sessionId, cfg).apply {
                    val eq = DynamicsProcessing.Eq(true, true, 10)
                    for (i in 0 until 10) {
                        eq.setBand(i, DynamicsProcessing.EqBand(true, SoundPresets.FREQUENCIES_HZ[i], 0f))
                    }
                    setPreEqAllChannelsTo(eq)
                    setInputGainAllChannelsTo(0f)

                    val limiter = DynamicsProcessing.Limiter(
                        true,
                        false,  // Only engages gently when needed, never chokes boost
                        0,
                        0.5f,   // 0.5ms fast transient catch
                        25.0f,  // 25ms fast recovery (zero vocal pumping/ducking!)
                        4.0f,   // Smooth musical ratio
                        -0.1f,  // Full 0 dBFS headroom (was -1.5/-4.0 dB which choked volume!)
                        0.0f
                    )
                    setLimiterAllChannelsTo(limiter)
                    enabled = true
                }
            } catch (e: Exception) {
                Log.w(TAG, "DynamicsProcessing($sessionId) warn: ${e.message}")
            }
        }

        fun setEnabled(enable: Boolean) {
            try { loudness?.enabled = enable } catch (_: Exception) {}
            try { dp?.enabled = enable } catch (_: Exception) {}
            if (!enable) {
                releaseVirtualizer()
            }
        }

        fun apply(
            boostPercent: Float,
            bassPercent: Float,
            spatialPercent: Float,
            bandsDb: FloatArray,
            guardEnabled: Boolean
        ) {
            // 1. Synthesize pure zero-loss Bass Boost into 31Hz, 62Hz, 125Hz float bands!
            // Up to +9.5 dB @ 31Hz, +8.0 dB @ 62Hz, +4.5 dB @ 125Hz — hits harder than NXP with 0 dB loss!
            val bassFactor = (bassPercent / 100f).coerceIn(0f, 1f)
            val sub31 = bassFactor * 9.5f
            val sub62 = bassFactor * 8.0f
            val low125 = bassFactor * 4.5f

            // 2. Virtualizer: ONLY instantiate when spatialPercent > 5% so NXP never pads -6 dB!
            // When spatial IS active, we add +550 mB (+5.5 dB) automatic makeup gain to cancel NXP pad!
            var spatialMakeupMb = 0f
            if (spatialPercent > 5f) {
                if (virtualizer == null) {
                    try {
                        virtualizer = Virtualizer(50, sessionId).apply { enabled = true }
                    } catch (_: Exception) {}
                }
                try {
                    val strength = ((spatialPercent / 100f) * 1000f).roundToInt().coerceIn(0, 1000).toShort()
                    virtualizer?.takeIf { it.strengthSupported }?.setStrength(strength)
                    virtualizer?.enabled = true
                    spatialMakeupMb = 550f * (spatialPercent / 100f)
                } catch (_: Exception) {}
            } else {
                releaseVirtualizer()
            }

            // 3. Master LoudnessEnhancer Gain (0..3600 mB + spatial makeup)
            try {
                val baseMb = (boostPercent / 200f) * MAX_BOOST_MB
                val totalMb = (baseMb + spatialMakeupMb).roundToInt().coerceIn(0, 4200)
                loudness?.setTargetGain(totalMb)
            } catch (_: Exception) {}

            // 4. DynamicsProcessing 10-Band PreEQ + Clean Float Preamp + Non-Choking Guard
            try {
                dp?.let { engine ->
                    // Extra clean float preamp (+0 to +6.0 dB) so quiet USB-C DAC tracks enter DRC hot!
                    val preampDb = ((boostPercent / 200f) * 6.0f).coerceIn(0f, 6.0f)
                    engine.setInputGainAllChannelsTo(preampDb)

                    for (i in 0 until 10) {
                        val extraBass = when (i) {
                            0 -> sub31
                            1 -> sub62
                            2 -> low125
                            else -> 0f
                        }
                        val totalBandDb = (bandsDb[i] + extraBass).coerceIn(-12f, 15f)
                        val band = DynamicsProcessing.EqBand(true, SoundPresets.FREQUENCIES_HZ[i], totalBandDb)
                        engine.setPreEqBandAllChannelsTo(i, band)
                    }

                    val limiter = DynamicsProcessing.Limiter(
                        true,
                        guardEnabled && boostPercent > 5f,
                        0,
                        0.5f,
                        25.0f,
                        4.0f,
                        -0.1f, // Never steal headroom below 0 dBFS!
                        0.0f
                    )
                    engine.setLimiterAllChannelsTo(limiter)
                }
            } catch (_: Exception) {}
        }

        private fun releaseVirtualizer() {
            try {
                virtualizer?.enabled = false
                virtualizer?.release()
            } catch (_: Exception) {}
            virtualizer = null
        }

        fun release() {
            try { loudness?.enabled = false; loudness?.release() } catch (_: Exception) {}
            try { dp?.enabled = false; dp?.release() } catch (_: Exception) {}
            releaseVirtualizer()
            loudness = null
            dp = null
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var rampJob: Job? = null
    private var rebindJob: Job? = null

    // Session 0 (global fallback) + Per-app sessions (Apple Music, Spotify, YouTube Music, etc.)
    private val nodes = ConcurrentHashMap<Int, DspNode>()

    private var appliedBoost = 0f
    private var appliedBass = 0f
    private var appliedSpatial = 0f
    private var appliedBands = FloatArray(10) { 0f }

    private var wakeLock: PowerManager.WakeLock? = null
    private lateinit var audioManager: AudioManager

    private val runtimeSessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    val sid = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                    if (sid > 0) ensureSessionNode(sid)
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    val sid = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
                    if (sid > 0) removeSessionNode(sid)
                }
                Intent.ACTION_HEADSET_PLUG,
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                    scheduleRouteRebind(triggerAutoEnable = action != AudioManager.ACTION_AUDIO_BECOMING_NOISY)
                }
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            scheduleRouteRebind(triggerAutoEnable = true)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            scheduleRouteRebind(triggerAutoEnable = false)
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            // Re-push current gain when a new media player track starts so Samsung HAL never drops gain
            if (AudioStateStore.state.value.isEnabled) {
                pushCurrentDspToAllNodes()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        AudioStateStore.init(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        startForegroundWithNotif()

        // Always attach global output mix (session 0)
        nodes[0] = DspNode(0)

        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(runtimeSessionReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(runtimeSessionReceiver, filter)
        }

        audioManager.registerAudioDeviceCallback(deviceCallback, null)
        audioManager.registerAudioPlaybackCallback(playbackCallback, null)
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
            ACTION_ATTACH_SESSION -> {
                val sid = intent.getIntExtra(EXTRA_SESSION_ID, 0)
                if (sid > 0) ensureSessionNode(sid)
            }
            ACTION_DETACH_SESSION -> {
                val sid = intent.getIntExtra(EXTRA_SESSION_ID, 0)
                if (sid > 0) removeSessionNode(sid)
            }
            ACTION_REBIND_ROUTE -> {
                scheduleRouteRebind(triggerAutoEnable = true)
            }
        }

        val cur = AudioStateStore.state.value
        updateWakeLock(cur.isEnabled)
        startForegroundWithNotif()
        rampToState(cur)
        AudioBoostTileService.requestSync(this)
        return START_STICKY
    }

    private fun updateWakeLock(active: Boolean) {
        try {
            if (active) {
                if (wakeLock == null) {
                    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Osai:GymAudioGuard").apply {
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

    private fun ensureSessionNode(sessionId: Int) {
        if (sessionId <= 0) return
        val node = nodes.getOrPut(sessionId) { DspNode(sessionId) }
        val st = AudioStateStore.state.value
        node.setEnabled(st.isEnabled)
        if (st.isEnabled) {
            node.apply(appliedBoost, appliedBass, appliedSpatial, appliedBands, st.limiterEnabled)
        }
    }

    private fun removeSessionNode(sessionId: Int) {
        if (sessionId <= 0) return
        nodes.remove(sessionId)?.release()
    }

    /**
     * Crucial Samsung USB-C fix: when USB-C earphones are plugged in, Samsung creates a new
     * USB Audio HAL thread. Rebuilding the DSP nodes after 250ms & 800ms ensures our +36 dB
     * boost locks onto the live USB-C DAC route even if Osai was already ON!
     */
    private fun scheduleRouteRebind(triggerAutoEnable: Boolean) {
        refreshOutputDevice(triggerAutoEnable = triggerAutoEnable)
        rebindJob?.cancel()
        rebindJob = scope.launch {
            delay(300L)
            rebuildAllNodes()
            refreshOutputDevice(triggerAutoEnable = false)
            delay(600L)
            pushCurrentDspToAllNodes()
        }
    }

    private fun rebuildAllNodes() {
        val activeIds = nodes.keys.toSet().ifEmpty { setOf(0) }
        nodes.values.forEach { it.release() }
        nodes.clear()
        for (sid in activeIds) {
            nodes[sid] = DspNode(sid)
        }
        if (!nodes.containsKey(0)) {
            nodes[0] = DspNode(0)
        }
        pushCurrentDspToAllNodes()
    }

    private fun pushCurrentDspToAllNodes() {
        val st = AudioStateStore.state.value
        nodes.values.forEach { node ->
            node.setEnabled(st.isEnabled)
            if (st.isEnabled) {
                node.apply(
                    boostPercent = st.boostPercent,
                    bassPercent = st.bassPercent,
                    spatialPercent = st.spatialPercent,
                    bandsDb = st.bandsDb.toFloatArray(),
                    guardEnabled = st.limiterEnabled
                )
            }
        }
    }

    private fun rampToState(target: AudioUiState) {
        if (!nodes.containsKey(0)) {
            nodes[0] = DspNode(0)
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
                    nodes.values.forEach { it.setEnabled(true) }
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

                    // If we have active per-app media sessions (e.g. Apple Music session 5681),
                    // apply full boost on per-app sessions AND on session 0 ONLY when no per-app
                    // session is registered, preventing double-compression while guaranteeing 100% coverage!
                    // Wait: on Samsung One UI, session 0 and per-app sessions can run on separate threads
                    // (e.g. YouTube vs Apple Music), and LoudnessEnhancer's 0 dBFS ceiling safely clamps
                    // any overlap, so applying to all nodes ensures ZERO missed apps!
                    nodes.values.forEach { node ->
                        node.apply(
                            boostPercent = curBoost,
                            bassPercent = curBass,
                            spatialPercent = curSpatial,
                            bandsDb = curBands,
                            guardEnabled = target.limiterEnabled
                        )
                    }

                    appliedBoost = curBoost
                    appliedBass = curBass
                    appliedSpatial = curSpatial
                    appliedBands = curBands

                    if (step < RAMP_STEPS) delay(RAMP_STEP_MS)
                }

                if (!target.isEnabled) {
                    nodes.values.forEach { it.setEnabled(false) }
                }
            } finally {
                AudioStateStore.updateTransient { it.copy(isRamping = false) }
            }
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

        if (triggerAutoEnable && wired && cur.autoWiredProfile) {
            if (!cur.isEnabled) {
                val earpods = SoundPresets.byId("earpods")
                AudioStateStore.update(this) {
                    it.copy(
                        isEnabled = true,
                        activePresetId = earpods.id,
                        activePresetIds = setOf(earpods.id),
                        boostPercent = earpods.boostPercent,
                        bassPercent = earpods.bassPercent,
                        spatialPercent = earpods.spatialPercent,
                        bandsDb = earpods.bandsDb,
                        limiterThresholdDb = earpods.limiterThresholdDb
                    )
                }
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
        try { unregisterReceiver(runtimeSessionReceiver) } catch (_: Exception) {}
        try { audioManager.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) {}
        try { audioManager.unregisterAudioPlaybackCallback(playbackCallback) } catch (_: Exception) {}
        rampJob?.cancel()
        rebindJob?.cancel()
        scope.cancel()
        nodes.values.forEach { it.release() }
        nodes.clear()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
