package com.speedyzyzz.auralis

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Monumental Editorial Palette (Matches Osai macOS 1:1 — Monument × Auralis Crimson Grain)
 */
object MonumentPalette {
    val PitchBlack = Color(0xFF070707)
    val Vermilion = Color(0xFFE63B24)
    val Cream = Color(0xFFEAE1CE)
    val Muted = Color(0xFF8F877D)
    val ContourLine = Color(0x11FFFFFF)
    val Hairline = Color(0x2EEAE1CE)
    val CardDark = Color(0x78000000)
    val CardActive = Color(0x9E000000)
}

enum class OsaiSection(val label: String) {
    MODES("MODES"),
    GAIN("GAIN"),
    EQ("EQ"),
    GUARD("GUARD"),
    FAQ("FAQ")
}

private data class MobileFaqItem(
    val id: String,
    val tag: String,
    val question: String,
    val answer: String,
    val quickMixLabel: String? = null,
    val quickMixIds: List<String>? = null
)

private val MOBILE_FAQS = listOf(
    MobileFaqItem(
        id = "overhead",
        tag = "01 · OVERHEAD",
        question = "Best setup for Over-Ear / Overhead Headphones?",
        answer = "Over-ear headphones already have large drivers and a wide stage. Mix CRYSTAL CLEAR + 3D SPATIAL for music or CINEMA for movies. Keep Manual Gain gentle (0–40%), Bass 40–65%, and Clear Sound Guard ON.",
        quickMixLabel = "TRY OVERHEAD MIX",
        quickMixIds = listOf("crystal_clear", "spatial_3d")
    ),
    MobileFaqItem(
        id = "wired",
        tag = "02 · WIRED EARPHONES",
        question = "Best setup for Wired Earphones (Apple USB-C EarPods / IEMs)?",
        answer = "Wired USB-C earphones often have quiet DAC output. Use EARPODS TUNE solo for daily listening, EARPODS TUNE + DEEP BASS for commute, or GYM EARPODS MAX in loud gyms. Raise Manual Gain smoothly until full and keep Clear Sound Guard ON.",
        quickMixLabel = "TRY EARPODS + BASS",
        quickMixIds = listOf("earpods", "deep_bass")
    ),
    MobileFaqItem(
        id = "mixes",
        tag = "03 · BEST MIXES",
        question = "Which Mode Mixes sound best (and what to avoid)?",
        answer = "Stick to 2–3 complementary modes:\n• Movies: CINEMA + VOCAL / PODCAST\n• Wired Earbuds / Gym: EARPODS TUNE + DEEP BASS\n• Overhead Headphones: CRYSTAL CLEAR + 3D SPATIAL\n• Bathroom Speaker: SHOWER solo (3D 0%)\nAvoid stacking 5+ opposite modes — opposite EQ curves cancel each other out and flatten the sound.",
        quickMixLabel = "TRY MOVIE MIX",
        quickMixIds = listOf("cinema", "vocal_podcast")
    ),
    MobileFaqItem(
        id = "shower",
        tag = "04 · BATHROOM / SPEAKER",
        question = "Why use SHOWER mode in the bathroom?",
        answer = "Tiled bathrooms amplify muddy 125–250 Hz reflections while running water masks 1K–4K Hz vocals. SHOWER cuts tile boominess, rolls off 31 Hz so your phone speaker doesn't rattle, lifts vocals cleanly through running water, and sets 3D to 0%.",
        quickMixLabel = "TRY SHOWER MODE",
        quickMixIds = listOf("shower")
    ),
    MobileFaqItem(
        id = "guard",
        tag = "05 · SAFETY & VOLUME",
        question = "What is Clear Sound Guard & why doesn't volume jump?",
        answer = "Clear Sound Guard watches every loud peak in real time so your music stays loud, warm, and crisp without crackling. Switching or mixing modes NEVER increases your Manual Gain slider, protecting your ears from sudden loud spikes."
    )
)

class MainActivity : ComponentActivity() {
    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional on Android 13+ */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        AudioStateStore.init(this)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (AudioStateStore.state.value.isEnabled) {
            AudioEngineService.sync(this)
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = MonumentPalette.PitchBlack,
                    surface = MonumentPalette.PitchBlack,
                    primary = MonumentPalette.Vermilion,
                    onBackground = MonumentPalette.Cream,
                    onSurface = MonumentPalette.Cream
                )
            ) {
                MonumentOsaiMobileApp()
            }
        }
    }
}

@Composable
private fun MonumentChevronLines(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cols = 12
        val spacing = size.width / cols
        for (i in -1..(cols + 1)) {
            val baseX = i * spacing
            val path = Path().apply {
                moveTo(baseX - 18f, 0f)
                lineTo(baseX + 20f, size.height * 0.44f)
                lineTo(baseX - 14f, size.height * 0.78f)
                lineTo(baseX + 12f, size.height)
            }
            drawPath(
                path = path,
                color = MonumentPalette.ContourLine,
                style = Stroke(width = 1.4f)
            )
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
fun MonumentOsaiMobileApp() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val state by AudioStateStore.state.collectAsState()

    var activeSection by rememberSaveable { mutableStateOf(OsaiSection.MODES) }
    var selectedCategory by rememberSaveable { mutableStateOf(PresetCategory.CLARITY) }
    var expandedFaqId by rememberSaveable { mutableStateOf<String?>("overhead") }

    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var pocketGuardActive by remember {
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }

    val activePresets = remember(state.activePresetIds) {
        SoundPresets.ALL.filter { state.activePresetIds.contains(it.id) }
    }
    val activeSubtitle = remember(activePresets) {
        when {
            activePresets.isEmpty() -> "Custom 10-band studio frequency curve sculpted to your ears."
            activePresets.size == 1 -> activePresets.first().subtitle
            else -> "Blending ${activePresets.size} sound profiles seamlessly — your volume stays locked."
        }
    }
    val gainDb = (state.boostPercent / 200f) * 36.0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MonumentPalette.PitchBlack)
    ) {
        // 1. Live GPU AGSL Auralis Crimson Atmospheric Grain Shader (Zero Static Photos)
        AuralisShaderBackground(
            modifier = Modifier.fillMaxSize(),
            speed = 0.3f,
            grain = 0.6f
        )

        // 2. Monument Angled Topographic Chevron Contour Lines
        MonumentChevronLines(modifier = Modifier.fillMaxSize())

        // 3. MONUMENTAL EDITORIAL SHELL (HEADER + STAGE + BOTTOM DOCK)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // =================================================================
            // TOP MONUMENTAL HEADER
            // =================================================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "OSAI",
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-3.0).sp,
                    lineHeight = 52.sp,
                    color = MonumentPalette.Cream
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = state.outputDeviceLabel,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                        color = MonumentPalette.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "GAIN +${state.boostPercent.roundToInt()}% (${String.format("+%.1f", gainDb)} dB)",
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MonumentPalette.Vermilion
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Explore Navigation Strip (MODES · GAIN · EQ · GUARD · FAQ)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OsaiSection.entries.forEach { sec ->
                    val selected = activeSection == sec
                    Text(
                        text = sec.label,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp,
                        color = if (selected) MonumentPalette.Cream else MonumentPalette.Muted.copy(alpha = 0.65f),
                        modifier = Modifier
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                activeSection = sec
                            }
                            .padding(vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(
                color = MonumentPalette.Hairline,
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 12.dp)
            )

            // =================================================================
            // DYNAMIC CENTER STAGE
            // =================================================================
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeSection) {
                    OsaiSection.MODES -> MobileModesStage(
                        state = state,
                        selectedCategory = selectedCategory,
                        onSelectCategory = { selectedCategory = it },
                        onTogglePreset = { presetId ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            AudioStateStore.togglePresetInMix(context, presetId)
                            AudioEngineService.sync(context)
                        }
                    )
                    OsaiSection.GAIN -> MobileGainStage(
                        state = state,
                        gainDb = gainDb,
                        onSetBoost = { v ->
                            AudioStateStore.update(context) { it.copy(boostPercent = v, isEnabled = if (v > 0f) true else it.isEnabled) }
                            AudioEngineService.sync(context)
                        },
                        onSetBass = { v ->
                            AudioStateStore.update(context) { it.copy(bassPercent = v, isEnabled = true) }
                            AudioEngineService.sync(context)
                        },
                        onSetSpatial = { v ->
                            AudioStateStore.update(context) { it.copy(spatialPercent = v, isEnabled = true) }
                            AudioEngineService.sync(context)
                        }
                    )
                    OsaiSection.EQ -> MobileEqStage(
                        state = state,
                        onAdjustBand = { idx, delta ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            AudioStateStore.update(context) { cur ->
                                val next = cur.bandsDb.toMutableList()
                                next[idx] = (next[idx] + delta).coerceIn(-12f, 12f)
                                cur.copy(
                                    bandsDb = next,
                                    activePresetIds = emptySet(),
                                    activePresetId = "custom",
                                    isEnabled = true
                                )
                            }
                            AudioEngineService.sync(context)
                        },
                        onResetFlat = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            AudioStateStore.togglePresetInMix(context, "flat")
                            AudioEngineService.sync(context)
                        }
                    )
                    OsaiSection.GUARD -> MobileGuardStage(
                        state = state,
                        pocketGuardActive = pocketGuardActive,
                        onToggleGuard = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            AudioStateStore.update(context) { it.copy(limiterEnabled = !it.limiterEnabled) }
                            AudioEngineService.sync(context)
                        },
                        onRequestPocketGuard = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            pocketGuardActive = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                            if (!pocketGuardActive) {
                                try {
                                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {}
                            }
                        }
                    )
                    OsaiSection.FAQ -> MobileFaqStage(
                        expandedFaqId = expandedFaqId,
                        onToggleFaq = { id ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            expandedFaqId = if (expandedFaqId == id) null else id
                        },
                        onApplyQuickMix = { ids ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            AudioStateStore.applyQuickMix(context, ids)
                            AudioEngineService.sync(context)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // =================================================================
            // BOTTOM ACTIVE & MIX DOCK (MATCHES MACOS DOCK)
            // =================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MonumentPalette.CardDark)
                    .border(1.dp, MonumentPalette.Hairline, RoundedCornerShape(22.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Primary Power Pill: ACTIVE / ENABLE
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (state.isEnabled) MonumentPalette.Vermilion else Color(0x88000000))
                        .border(
                            1.dp,
                            if (state.isEnabled) MonumentPalette.Vermilion else MonumentPalette.Hairline,
                            CircleShape
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            AudioStateStore.update(context) { it.copy(isEnabled = !it.isEnabled) }
                            AudioEngineService.sync(context)
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.isEnabled) MonumentPalette.Cream else MonumentPalette.Vermilion)
                    )
                    Text(
                        text = if (state.isEnabled) "ACTIVE" else "ENABLE",
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp,
                        color = MonumentPalette.Cream
                    )
                }

                // Scrollable Interactive Active Mix Chips
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activePresets.isEmpty()) {
                        Text(
                            text = "CUSTOM CURVE",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MonumentPalette.Cream,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x18FFFFFF))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    } else {
                        activePresets.forEach { preset ->
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x88000000))
                                    .border(1.dp, MonumentPalette.Hairline, CircleShape)
                                    .clickable {
                                        if (state.activePresetIds.size > 1) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            AudioStateStore.togglePresetInMix(context, preset.id)
                                            AudioEngineService.sync(context)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = preset.name,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black,
                                    color = MonumentPalette.Cream
                                )
                                if (state.activePresetIds.size > 1) {
                                    Text(
                                        text = "×",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MonumentPalette.Vermilion
                                    )
                                }
                            }
                        }
                        if (state.activePresetIds.size > 1) {
                            Text(
                                text = "CLEAR",
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MonumentPalette.Muted,
                                modifier = Modifier
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        AudioStateStore.togglePresetInMix(context, "flat")
                                        AudioEngineService.sync(context)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Quick Clear Sound Guard Toggle
                Text(
                    text = if (state.limiterEnabled) "GUARD ●" else "GUARD ○",
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = if (state.limiterEnabled) MonumentPalette.PitchBlack else MonumentPalette.Muted,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (state.limiterEnabled) MonumentPalette.Cream else Color(0x88000000))
                        .border(
                            1.dp,
                            if (state.limiterEnabled) MonumentPalette.Cream else MonumentPalette.Hairline,
                            CircleShape
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            AudioStateStore.update(context) { it.copy(limiterEnabled = !it.limiterEnabled) }
                            AudioEngineService.sync(context)
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Editorial Serif Caption Footer
            Text(
                text = activeSubtitle,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                color = MonumentPalette.Vermilion,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// =============================================================================
// STAGE 1: MONUMENTAL SOUND MODES (MULTI-MODE MIXER — ZERO VOLUME JUMP)
// =============================================================================
@Composable
private fun MobileModesStage(
    state: AudioUiState,
    selectedCategory: PresetCategory,
    onSelectCategory: (PresetCategory) -> Unit,
    onTogglePreset: (String) -> Unit
) {
    val presets = remember(selectedCategory) { SoundPresets.byCategory(selectedCategory) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Category Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PresetCategory.entries.forEach { cat ->
                val selected = cat == selectedCategory
                val activeCount = SoundPresets.byCategory(cat).count { state.activePresetIds.contains(it.id) }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) MonumentPalette.Cream else MonumentPalette.CardDark)
                        .border(
                            1.dp,
                            if (selected) MonumentPalette.Cream else MonumentPalette.Hairline,
                            CircleShape
                        )
                        .clickable { onSelectCategory(cat) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = cat.shortLabel,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        color = if (selected) MonumentPalette.PitchBlack else MonumentPalette.Cream
                    )
                    if (activeCount > 0) {
                        Text(
                            text = "($activeCount)",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MonumentPalette.Vermilion
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedCategory.fullTitle.uppercase(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.8).sp,
                color = MonumentPalette.Vermilion
            )
            Text(
                text = "TAP 2+ TO MIX",
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.0.sp,
                color = MonumentPalette.Muted
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(presets, key = { it.id }) { preset ->
                val isActive = state.activePresetIds.contains(preset.id)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isActive) MonumentPalette.Vermilion else MonumentPalette.CardDark)
                        .border(
                            1.dp,
                            if (isActive) MonumentPalette.Vermilion else MonumentPalette.Hairline,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { onTogglePreset(preset.id) }
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preset.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.4).sp,
                            color = if (isActive) MonumentPalette.PitchBlack else MonumentPalette.Cream
                        )
                        Text(
                            text = if (isActive) "IN MIX ●" else "+ ADD",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) MonumentPalette.PitchBlack else MonumentPalette.Vermilion
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = preset.subtitle,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        lineHeight = 18.sp,
                        color = if (isActive) MonumentPalette.PitchBlack.copy(alpha = 0.85f) else MonumentPalette.Cream.copy(alpha = 0.72f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(
                            text = "BASS ${preset.bassPercent.roundToInt()}%",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) MonumentPalette.PitchBlack.copy(alpha = 0.75f) else MonumentPalette.Muted
                        )
                        Text(
                            text = "3D ${preset.spatialPercent.roundToInt()}%",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (isActive) MonumentPalette.PitchBlack.copy(alpha = 0.75f) else MonumentPalette.Muted
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// STAGE 2: GAIN & DSP (MANUAL HEADPHONE-SAFE GAIN + BASS + 3D)
// =============================================================================
@Composable
private fun MobileGainStage(
    state: AudioUiState,
    gainDb: Float,
    onSetBoost: (Float) -> Unit,
    onSetBass: (Float) -> Unit,
    onSetSpatial: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "+${state.boostPercent.roundToInt()}%",
                fontSize = 68.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-3.0).sp,
                lineHeight = 68.sp,
                color = MonumentPalette.Cream
            )
            Text(
                text = String.format("+%.1f dB MANUAL", gainDb),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MonumentPalette.Vermilion,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        Slider(
            value = state.boostPercent,
            onValueChange = onSetBoost,
            valueRange = 0f..200f,
            colors = SliderDefaults.colors(
                thumbColor = MonumentPalette.Cream,
                activeTrackColor = MonumentPalette.Vermilion,
                inactiveTrackColor = MonumentPalette.Hairline
            )
        )

        // Full Pill Step Buttons (100% full-surface clickable)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0f, 25f, 50f, 75f, 100f, 150f, 200f).forEach { step ->
                val sel = abs(state.boostPercent - step) < 4f
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (sel) MonumentPalette.Cream else MonumentPalette.CardDark)
                        .border(
                            1.dp,
                            if (sel) MonumentPalette.Cream else MonumentPalette.Hairline,
                            CircleShape
                        )
                        .clickable { onSetBoost(step) }
                        .padding(vertical = 10.dp)
                ) {
                    Text(
                        text = "${step.roundToInt()}%",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        color = if (sel) MonumentPalette.PitchBlack else MonumentPalette.Cream
                    )
                }
            }
        }

        HorizontalDivider(color = MonumentPalette.Hairline, thickness = 1.dp)

        // Bass Boost
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "BASS BOOST",
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = MonumentPalette.Cream
                )
                Text(
                    text = "${state.bassPercent.roundToInt()}%",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MonumentPalette.Vermilion
                )
            }
            Slider(
                value = state.bassPercent,
                onValueChange = onSetBass,
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = MonumentPalette.Cream,
                    activeTrackColor = MonumentPalette.Vermilion,
                    inactiveTrackColor = MonumentPalette.Hairline
                )
            )
        }

        // 3D Surround
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "3D THEATER SURROUND",
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = MonumentPalette.Cream
                )
                Text(
                    text = "${state.spatialPercent.roundToInt()}%",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MonumentPalette.Vermilion
                )
            }
            Slider(
                value = state.spatialPercent,
                onValueChange = onSetSpatial,
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = MonumentPalette.Cream,
                    activeTrackColor = MonumentPalette.Vermilion,
                    inactiveTrackColor = MonumentPalette.Hairline
                )
            )
        }
    }
}

// =============================================================================
// STAGE 3: 10-BAND STUDIO EQ
// =============================================================================
@Composable
private fun MobileEqStage(
    state: AudioUiState,
    onAdjustBand: (Int, Float) -> Unit,
    onResetFlat: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "10-BAND STUDIO EQ",
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.8).sp,
                color = MonumentPalette.Vermilion
            )
            Text(
                text = "RESET FLAT ○",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MonumentPalette.Cream,
                modifier = Modifier
                    .clip(CircleShape)
                    .border(1.dp, MonumentPalette.Cream, CircleShape)
                    .clickable { onResetFlat() }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }

        // Live Spline Curve
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MonumentPalette.CardActive)
                .border(1.dp, MonumentPalette.Hairline, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val midY = size.height / 2f
            drawLine(
                color = MonumentPalette.Hairline,
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 2f
            )
            if (state.bandsDb.size >= 2) {
                val stepX = size.width / (state.bandsDb.size - 1)
                val pts = state.bandsDb.mapIndexed { i, db ->
                    val norm = db.coerceIn(-12f, 12f) / 12f
                    Offset(i * stepX, midY - norm * (size.height * 0.42f))
                }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 0 until pts.size - 1) {
                        val cx = (pts[i].x + pts[i + 1].x) / 2f
                        cubicTo(cx, pts[i].y, cx, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y)
                    }
                }
                drawPath(
                    path = path,
                    color = MonumentPalette.Cream,
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
                pts.forEach { pt ->
                    drawCircle(color = MonumentPalette.Vermilion, radius = 9f, center = pt)
                    drawCircle(color = MonumentPalette.Cream, radius = 4f, center = pt)
                }
            }
        }

        // 2 Rows of 5 Bands (large, thumb-friendly + / - circles)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(0..4, 5..9).forEach { range ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    range.forEach { idx ->
                        val db = state.bandsDb.getOrElse(idx) { 0f }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MonumentPalette.CardDark)
                                .border(1.dp, MonumentPalette.Hairline, RoundedCornerShape(18.dp))
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                text = String.format("%+.0f", db),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (db != 0f) MonumentPalette.Vermilion else MonumentPalette.Cream
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x1CFFFFFF))
                                    .clickable { onAdjustBand(idx, 1f) }
                            ) {
                                Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MonumentPalette.Cream)
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x1CFFFFFF))
                                    .clickable { onAdjustBand(idx, -1f) }
                            ) {
                                Text("−", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MonumentPalette.Cream)
                            }
                            Text(
                                text = SoundPresets.FREQ_LABELS[idx],
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MonumentPalette.Muted
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// STAGE 4: CLEAR SOUND GUARD & POCKET GUARD
// =============================================================================
@Composable
private fun MobileGuardStage(
    state: AudioUiState,
    pocketGuardActive: Boolean,
    onToggleGuard: () -> Unit,
    onRequestPocketGuard: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "KEEP THE AUDIO\nCLEAN.",
            fontSize = 40.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1.6).sp,
            lineHeight = 42.sp,
            color = MonumentPalette.Vermilion
        )

        Text(
            text = "Clear Sound Guard watches every peak in real time so your movies and music stay loud, warm, and crisp — never harsh or crackling.",
            fontSize = 16.sp,
            fontFamily = FontFamily.Serif,
            lineHeight = 23.sp,
            color = MonumentPalette.Cream.copy(alpha = 0.85f)
        )

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (state.limiterEnabled) MonumentPalette.Cream else Color.Transparent)
                .border(1.5.dp, MonumentPalette.Cream, CircleShape)
                .clickable { onToggleGuard() }
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (state.limiterEnabled) "CLEAR SOUND GUARD IS ON" else "CLEAR SOUND GUARD IS OFF",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                color = if (state.limiterEnabled) MonumentPalette.PitchBlack else MonumentPalette.Cream
            )
            Text(
                text = if (state.limiterEnabled) "●" else "○",
                fontSize = 13.sp,
                color = if (state.limiterEnabled) MonumentPalette.PitchBlack else MonumentPalette.Cream
            )
        }

        HorizontalDivider(color = MonumentPalette.Hairline, thickness = 1.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MonumentPalette.CardDark)
                .border(1.dp, MonumentPalette.Hairline, RoundedCornerShape(20.dp))
                .clickable { onRequestPocketGuard() }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "POCKET & GYM GUARD",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = MonumentPalette.Cream
                )
                Text(
                    text = if (pocketGuardActive) "ACTIVE ●" else "ENABLE →",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MonumentPalette.Vermilion
                )
            }
            Text(
                text = "Prevents Android from putting Osai to sleep when your phone screen is locked in your pocket.",
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                lineHeight = 18.sp,
                color = MonumentPalette.Cream.copy(alpha = 0.72f)
            )
        }
    }
}

// =============================================================================
// STAGE 5: FAQ & SOUND GUIDE (OVERHEAD · WIRED · MIXES · SHOWER)
// =============================================================================
@Composable
private fun MobileFaqStage(
    expandedFaqId: String?,
    onToggleFaq: (String) -> Unit,
    onApplyQuickMix: (List<String>) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "SOUND GUIDE & FAQ",
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.8).sp,
            color = MonumentPalette.Vermilion
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(MOBILE_FAQS, key = { it.id }) { item ->
                val isOpen = expandedFaqId == item.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isOpen) MonumentPalette.CardActive else MonumentPalette.CardDark)
                        .border(
                            1.dp,
                            if (isOpen) MonumentPalette.Vermilion.copy(alpha = 0.65f) else MonumentPalette.Hairline,
                            RoundedCornerShape(18.dp)
                        )
                        .clickable { onToggleFaq(item.id) }
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.tag,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MonumentPalette.Vermilion
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = item.question,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-0.2).sp,
                                color = MonumentPalette.Cream
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isOpen) "−" else "+",
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (isOpen) MonumentPalette.Vermilion else MonumentPalette.Muted
                        )
                    }

                    if (isOpen) {
                        Text(
                            text = item.answer,
                            fontSize = 13.5.sp,
                            fontFamily = FontFamily.Serif,
                            lineHeight = 20.sp,
                            color = MonumentPalette.Cream.copy(alpha = 0.85f)
                        )
                        if (item.quickMixLabel != null && item.quickMixIds != null) {
                            Text(
                                text = "${item.quickMixLabel} →",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                color = MonumentPalette.PitchBlack,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MonumentPalette.Cream)
                                    .clickable { onApplyQuickMix(item.quickMixIds) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
