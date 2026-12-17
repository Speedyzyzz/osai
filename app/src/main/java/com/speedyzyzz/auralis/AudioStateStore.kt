package com.speedyzyzz.auralis

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.max
import kotlin.math.min

data class AudioUiState(
    val isEnabled: Boolean = false,
    val activePresetId: String = "earpods",
    val activePresetIds: Set<String> = setOf("earpods"),
    val boostPercent: Float = 75f,
    val bassPercent: Float = 45f,
    val spatialPercent: Float = 20f,
    val bandsDb: List<Float> = SoundPresets.byId("earpods").bandsDb,
    val limiterEnabled: Boolean = true,
    val limiterThresholdDb: Float = -1.2f,
    val autoWiredProfile: Boolean = true,
    val outputDeviceLabel: String = "PHONE SPEAKER",
    val isWiredConnected: Boolean = false,
    val isRamping: Boolean = false
)

object AudioStateStore {
    private const val PREFS_NAME = "auralis_prefs"
    private val _state = MutableStateFlow(AudioUiState())
    val state: StateFlow<AudioUiState> = _state.asStateFlow()

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("v120_safe_vol_migrated", false)) {
            prefs.edit()
                .putBoolean("v120_safe_vol_migrated", true)
                .putFloat("boost", prefs.getFloat("boost", 25f).coerceAtMost(60f))
                .apply()
        }
        val presetId = prefs.getString("preset_id", "earpods") ?: "earpods"
        val presetIdsStr = prefs.getString("preset_ids", presetId) ?: presetId
        val presetIds = presetIdsStr.split(",").filter { it.isNotBlank() }.toSet().ifEmpty { setOf("earpods") }
        val defaultPreset = SoundPresets.byId(presetId)
        val bandsStr = prefs.getString("bands_db", null)
        val bands = bandsStr?.split(",")?.mapNotNull { it.toFloatOrNull() }
            ?.takeIf { it.size == 10 } ?: defaultPreset.bandsDb

        _state.value = AudioUiState(
            isEnabled = prefs.getBoolean("enabled", false),
            activePresetId = presetId,
            activePresetIds = presetIds,
            boostPercent = prefs.getFloat("boost", defaultPreset.boostPercent),
            bassPercent = prefs.getFloat("bass", defaultPreset.bassPercent),
            spatialPercent = prefs.getFloat("spatial", defaultPreset.spatialPercent),
            bandsDb = bands,
            limiterEnabled = true, // Clear Sound Guard is always ON under the hood
            limiterThresholdDb = prefs.getFloat("limiter_db", defaultPreset.limiterThresholdDb),
            autoWiredProfile = prefs.getBoolean("auto_wired", true)
        )
    }

    /**
     * Toggle a preset inside the active mix (supports combining 2+ modes smoothly).
     */
    fun togglePresetInMix(context: Context, presetId: String) {
        update(context) { cur ->
            val nextSet = cur.activePresetIds.toMutableSet()
            if (presetId == "flat") {
                nextSet.clear()
                nextSet.add("flat")
            } else {
                nextSet.remove("flat")
                if (nextSet.contains(presetId)) {
                    nextSet.remove(presetId)
                } else {
                    nextSet.add(presetId)
                }
            }

            // If user tapped the last active mode again, turn the effect OFF cleanly
            if (nextSet.isEmpty()) {
                return@update cur.copy(
                    isEnabled = false,
                    activePresetId = "none",
                    activePresetIds = emptySet(),
                    bassPercent = 0f,
                    spatialPercent = 0f,
                    bandsDb = List(10) { 0f }
                )
            }

            val presets = nextSet.mapNotNull { id -> SoundPresets.ALL.find { it.id == id } }
                .ifEmpty { listOf(SoundPresets.byId("flat")) }

            // Blend EQ bands (smart sum/average clamped to -12..+12 dB so complementary modes stack cleanly)
            val blendedBands = List(10) { bandIdx ->
                val vals = presets.map { it.bandsDb[bandIdx] }
                val avg = vals.average().toFloat()
                val peak = if (avg >= 0f) vals.maxOrNull() ?: 0f else vals.minOrNull() ?: 0f
                ((avg * 0.55f) + (peak * 0.45f)).coerceIn(-12f, 12f)
            }

            // VOLUME-SAFE MODE SWITCHING: never jump or increase boostPercent when switching modes!
            // Sound modes only sculpt EQ, Bass, 3D Spatial, and Guard ceiling; Gain stays user-controlled.
            val blendedBass = presets.maxOf { it.bassPercent }.coerceIn(0f, 100f)
            val blendedSpatial = presets.maxOf { it.spatialPercent }.coerceIn(0f, 100f)
            val safestLimiter = presets.minOf { it.limiterThresholdDb }

            cur.copy(
                isEnabled = true,
                activePresetId = if (presets.size == 1) presets.first().id else "mix",
                activePresetIds = presets.map { it.id }.toSet(),
                boostPercent = if (presetId == "flat") 0f else cur.boostPercent,
                bassPercent = blendedBass,
                spatialPercent = blendedSpatial,
                bandsDb = blendedBands,
                limiterThresholdDb = safestLimiter
            )
        }
    }

    fun applyQuickMix(context: Context, ids: List<String>) {
        val presets = ids.mapNotNull { id -> SoundPresets.ALL.find { it.id == id } }
        if (presets.isEmpty()) return
        update(context) { cur ->
            val blendedBands = List(10) { bandIdx ->
                val vals = presets.map { it.bandsDb[bandIdx] }
                val avg = vals.average().toFloat()
                val peak = if (avg >= 0f) vals.maxOrNull() ?: 0f else vals.minOrNull() ?: 0f
                ((avg * 0.55f) + (peak * 0.45f)).coerceIn(-12f, 12f)
            }
            // VOLUME-SAFE: never jump boostPercent
            cur.copy(
                isEnabled = true,
                activePresetId = if (presets.size == 1) presets.first().id else "mix",
                activePresetIds = presets.map { it.id }.toSet(),
                bassPercent = presets.maxOf { it.bassPercent }.coerceIn(0f, 100f),
                spatialPercent = presets.maxOf { it.spatialPercent }.coerceIn(0f, 100f),
                bandsDb = blendedBands,
                limiterThresholdDb = presets.minOf { it.limiterThresholdDb }
            )
        }
    }

    fun update(context: Context, transform: (AudioUiState) -> AudioUiState) {
        _state.update(transform)
        val cur = _state.value
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", cur.isEnabled)
            .putString("preset_id", cur.activePresetId)
            .putString("preset_ids", cur.activePresetIds.joinToString(","))
            .putFloat("boost", cur.boostPercent)
            .putFloat("bass", cur.bassPercent)
            .putFloat("spatial", cur.spatialPercent)
            .putString("bands_db", cur.bandsDb.joinToString(","))
            .putBoolean("limiter", cur.limiterEnabled)
            .putFloat("limiter_db", cur.limiterThresholdDb)
            .putBoolean("auto_wired", cur.autoWiredProfile)
            .apply()
    }

    fun updateTransient(transform: (AudioUiState) -> AudioUiState) {
        _state.update(transform)
    }
}
