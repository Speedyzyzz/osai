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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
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
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Simple, Ultra-Clean Monumental Editorial Palette (Matches Osai macOS 1:1)
 */
object MonumentPalette {
    val PitchBlack = Color(0xFF070707)
    val Vermilion = Color(0xFFE63B24)
    val Cream = Color(0xFFEAE1CE)
    val Muted = Color(0xFF8F877D)
    val ContourLine = Color(0x11FFFFFF)
    val Hairline = Color(0x2AEAE1CE)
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
        answer = "Stick to 2–3 complementary modes:\n• Movies: CINEMA + VOCAL / PODCAST\n• Wired Earbuds / Gym: EARPODS TUNE + DEEP BASS\n• Overhead Headphones: CRYSTAL CLEAR + 3D SPATIAL\n• Bathroom Speaker: SHOWER solo (3D 0%)\nAvoid stacking 5+ opposite modes — opposite EQ curves cancel each other out.",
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

/**
 * Native Jetpack Compose ParticleButton (6-particle burst + scale-95 press feedback).
 * Preserves each button's own label and triggers real actions on tap.
 */
@Composable
private fun ParticleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    backgroundColor: Color = MonumentPalette.CardDark,
    borderColor: Color = MonumentPalette.Hairline,
    particleColor: Color = MonumentPalette.Cream,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var burstId by remember { mutableIntStateOf(0) }
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(100),
        label = "btnScale"
    )
    val progress = remember { Animatable(0f) }
    val seeds = remember(burstId) {
        List(6) { i ->
            val dir = if (i % 2 == 0) -1f else 1f
            Offset(
                x = dir * (Random.nextFloat() * 64f + 22f),
                y = -(Random.nextFloat() * 64f + 24f)
            )
        }
    }

    LaunchedEffect(burstId) {
        if (burstId > 0) {
            pressed = true
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
            delay(60)
            pressed = false
        }
    }

    Box(
        modifier = modifier.scale(scale),
        contentAlignment = Alignment.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(shape)
                .background(backgroundColor)
                .border(1.dp, borderColor, shape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    burstId++
                    onClick()
                }
                .padding(contentPadding)
        ) {
            content()
        }

        if (burstId > 0 && progress.value > 0f && progress.value < 1f) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val p = progress.value
                val alpha = (1f - p).coerceIn(0f, 1f)
                val radius = (if (p < 0.35f) (p / 0.35f) else (1f - (p - 0.35f) / 0.65f)).coerceIn(0f, 1f) * 5.5f
                val cx = size.width / 2f
                val cy = size.height / 2f
                seeds.forEach { target ->
                    drawCircle(
                        color = particleColor.copy(alpha = alpha),
                        radius = radius,
                        center = Offset(cx + target.x * p, cy + target.y * p)
                    )
                }
            }
        }
    }
}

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
    val gainDb = (state.boostPercent / 200f) * 36.0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MonumentPalette.PitchBlack)
    ) {
        // 1. Live GPU AGSL Auralis Crimson Grain Shader
        AuralisShaderBackground(
            modifier = Modifier.fillMaxSize(),
            speed = 0.3f,
            grain = 0.6f
        )

        // 2. Monument Angled Topographic Chevron Contour Lines
        MonumentChevronLines(modifier = Modifier.fillMaxSize())

        // 3. ULTRA-SIMPLE MONUMENTAL SHELL (HEADER + STAGE + CLEAN BOTTOM BAR)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // Simple Top Header: OSAI + Output Device
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "OSAI",
                    fontSize = 50.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-2.8).sp,
                    lineHeight = 48.sp,
                    color = MonumentPalette.Cream
                )
                Text(
                    text = state.outputDeviceLabel,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.0.sp,
                    color = MonumentPalette.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Clean Navigation Tabs (MODES · GAIN · EQ · GUARD · FAQ)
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.4).sp,
                        color = if (selected) MonumentPalette.Cream else MonumentPalette.Muted.copy(alpha = 0.65f),
                        modifier = Modifier
                            .clickable { activeSection = sec }
                            .padding(vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(
                color = MonumentPalette.Hairline,
                thickness = 1.dp,
                modifier = Modifier.padding(vertical = 10.dp)
            )

            // Main Stage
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
                            AudioStateStore.togglePresetInMix(context, "flat")
                            AudioEngineService.sync(context)
                        }
                    )
                    OsaiSection.GUARD -> MobileGuardStage(
                        state = state,
                        pocketGuardActive = pocketGuardActive,
                        onToggleGuard = {
                            AudioStateStore.update(context) { it.copy(limiterEnabled = !it.limiterEnabled) }
                            AudioEngineService.sync(context)
                        },
                        onRequestPocketGuard = {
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
                            expandedFaqId = if (expandedFaqId == id) null else id
                        },
                        onApplyQuickMix = { ids ->
                            AudioStateStore.applyQuickMix(context, ids)
                            AudioEngineService.sync(context)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // SIMPLE BOTTOM BAR: RED ACTIVE BUTTON (NO DOT) + MIX CHIPS + GUARD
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
                // Clean Red ACTIVE Button — NO DOT!
                ParticleButton(
                    onClick = {
                        AudioStateStore.update(context) { it.copy(isEnabled = !it.isEnabled) }
                        AudioEngineService.sync(context)
                    },
                    backgroundColor = if (state.isEnabled) MonumentPalette.Vermilion else Color(0x88000000),
                    borderColor = if (state.isEnabled) MonumentPalette.Vermilion else MonumentPalette.Hairline,
                    particleColor = MonumentPalette.Cream,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (state.isEnabled) "ACTIVE" else "ENABLE",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp,
                        color = MonumentPalette.Cream
                    )
                }

                // Active Mix Chips
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activePresets.isEmpty()) {
                        Text(
                            text = "CUSTOM",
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
                            ParticleButton(
                                onClick = {
                                    if (state.activePresetIds.size > 1) {
                                        AudioStateStore.togglePresetInMix(context, preset.id)
                                        AudioEngineService.sync(context)
                                    }
                                },
                                backgroundColor = Color(0x88000000),
                                borderColor = MonumentPalette.Hairline,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                        }
                        if (state.activePresetIds.size > 1) {
                            ParticleButton(
                                onClick = {
                                    AudioStateStore.togglePresetInMix(context, "flat")
                                    AudioEngineService.sync(context)
                                },
                                backgroundColor = Color.Transparent,
                                borderColor = Color.Transparent,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "CLEAR",
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MonumentPalette.Muted
                                )
                            }
                        }
                    }
                }

                // Clean GUARD Button (no dot)
                ParticleButton(
                    onClick = {
                        AudioStateStore.update(context) { it.copy(limiterEnabled = !it.limiterEnabled) }
                        AudioEngineService.sync(context)
                    },
                    backgroundColor = if (state.limiterEnabled) MonumentPalette.Cream else Color(0x88000000),
                    borderColor = if (state.limiterEnabled) MonumentPalette.Cream else MonumentPalette.Hairline,
                    particleColor = MonumentPalette.Vermilion,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = if (state.limiterEnabled) "GUARD" else "GUARD OFF",
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        color = if (state.limiterEnabled) MonumentPalette.PitchBlack else MonumentPalette.Muted
                    )
                }
            }
        }
    }
}

// =============================================================================
// STAGE 1: SIMPLE SOUND MODES (MULTI-MODE MIXER — ZERO VOLUME JUMP)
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
                ParticleButton(
                    onClick = { onSelectCategory(cat) },
                    backgroundColor = if (selected) MonumentPalette.Cream else MonumentPalette.CardDark,
                    borderColor = if (selected) MonumentPalette.Cream else MonumentPalette.Hairline,
                    particleColor = MonumentPalette.Vermilion,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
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
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            items(presets, key = { it.id }) { preset ->
                val isActive = state.activePresetIds.contains(preset.id)
                ParticleButton(
                    onClick = { onTogglePreset(preset.id) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    backgroundColor = if (isActive) MonumentPalette.Vermilion else MonumentPalette.CardDark,
                    borderColor = if (isActive) MonumentPalette.Vermilion else MonumentPalette.Hairline,
                    particleColor = if (isActive) MonumentPalette.Cream else MonumentPalette.Vermilion,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                text = if (isActive) "IN MIX" else "+ ADD",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) MonumentPalette.PitchBlack else MonumentPalette.Vermilion
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.subtitle,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Serif,
                            lineHeight = 18.sp,
                            color = if (isActive) MonumentPalette.PitchBlack.copy(alpha = 0.85f) else MonumentPalette.Cream.copy(alpha = 0.72f)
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
                fontSize = 66.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-3.0).sp,
                lineHeight = 66.sp,
                color = MonumentPalette.Cream
            )
            Text(
                text = String.format("+%.1f dB", gainDb),
                fontSize = 13.sp,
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0f, 25f, 50f, 75f, 100f, 150f, 200f).forEach { step ->
                val sel = abs(state.boostPercent - step) < 4f
                ParticleButton(
                    onClick = { onSetBoost(step) },
                    modifier = Modifier.weight(1f),
                    backgroundColor = if (sel) MonumentPalette.Cream else MonumentPalette.CardDark,
                    borderColor = if (sel) MonumentPalette.Cream else MonumentPalette.Hairline,
                    particleColor = MonumentPalette.Vermilion,
                    contentPadding = PaddingValues(vertical = 10.dp)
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

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("BASS BOOST", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, color = MonumentPalette.Cream)
                Text("${state.bassPercent.roundToInt()}%", fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MonumentPalette.Vermilion)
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

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("3D SURROUND", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, color = MonumentPalette.Cream)
                Text("${state.spatialPercent.roundToInt()}%", fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MonumentPalette.Vermilion)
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "10-BAND EQ",
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.8).sp,
                color = MonumentPalette.Vermilion
            )
            ParticleButton(
                onClick = onResetFlat,
                backgroundColor = Color.Transparent,
                borderColor = MonumentPalette.Cream,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "RESET FLAT",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MonumentPalette.Cream
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MonumentPalette.CardActive)
                .border(1.dp, MonumentPalette.Hairline, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            val midY = size.height / 2f
            drawLine(MonumentPalette.Hairline, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 2f)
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
                drawPath(path, MonumentPalette.Cream, style = Stroke(width = 5f, cap = StrokeCap.Round))
                pts.forEach { pt ->
                    drawCircle(MonumentPalette.Vermilion, radius = 9f, center = pt)
                    drawCircle(MonumentPalette.Cream, radius = 4f, center = pt)
                }
            }
        }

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
                            ParticleButton(
                                onClick = { onAdjustBand(idx, 1f) },
                                modifier = Modifier.size(34.dp),
                                backgroundColor = Color(0x1CFFFFFF),
                                borderColor = Color.Transparent,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MonumentPalette.Cream)
                            }
                            ParticleButton(
                                onClick = { onAdjustBand(idx, -1f) },
                                modifier = Modifier.size(34.dp),
                                backgroundColor = Color(0x1CFFFFFF),
                                borderColor = Color.Transparent,
                                contentPadding = PaddingValues(0.dp)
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
            fontSize = 38.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1.5).sp,
            lineHeight = 40.sp,
            color = MonumentPalette.Vermilion
        )

        Text(
            text = "Clear Sound Guard watches every peak in real time so your movies and music stay loud, warm, and crisp — never harsh or crackling.",
            fontSize = 15.5.sp,
            fontFamily = FontFamily.Serif,
            lineHeight = 22.sp,
            color = MonumentPalette.Cream.copy(alpha = 0.85f)
        )

        ParticleButton(
            onClick = onToggleGuard,
            backgroundColor = if (state.limiterEnabled) MonumentPalette.Cream else Color.Transparent,
            borderColor = MonumentPalette.Cream,
            particleColor = MonumentPalette.Vermilion,
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp)
        ) {
            Text(
                text = if (state.limiterEnabled) "CLEAR SOUND GUARD ON" else "CLEAR SOUND GUARD OFF",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                color = if (state.limiterEnabled) MonumentPalette.PitchBlack else MonumentPalette.Cream
            )
        }

        HorizontalDivider(color = MonumentPalette.Hairline, thickness = 1.dp)

        ParticleButton(
            onClick = onRequestPocketGuard,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            backgroundColor = MonumentPalette.CardDark,
            borderColor = MonumentPalette.Hairline,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("POCKET & GYM GUARD", fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, color = MonumentPalette.Cream)
                    Text(if (pocketGuardActive) "ACTIVE" else "ENABLE →", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MonumentPalette.Vermilion)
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
}

// =============================================================================
// STAGE 5: FAQ & SOUND GUIDE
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
                            Text(item.tag, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = MonumentPalette.Vermilion)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(item.question, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.2).sp, color = MonumentPalette.Cream)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(if (isOpen) "−" else "+", fontSize = 18.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = if (isOpen) MonumentPalette.Vermilion else MonumentPalette.Muted)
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
                            ParticleButton(
                                onClick = { onApplyQuickMix(item.quickMixIds) },
                                backgroundColor = MonumentPalette.Cream,
                                borderColor = MonumentPalette.Cream,
                                particleColor = MonumentPalette.Vermilion,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "${item.quickMixLabel} →",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black,
                                    color = MonumentPalette.PitchBlack
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
