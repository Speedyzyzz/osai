package com.speedyzyzz.auralis

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Proceed regardless */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AudioStateStore.init(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        AudioEngineService.sync(this)

        setContent {
            AuralisEditorialExperience()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("BatteryLife")
@Composable
fun AuralisEditorialExperience() {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state by AudioStateStore.state.collectAsState()
    val scrollState = rememberScrollState()

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var expandedCategory by rememberSaveable { mutableStateOf<PresetCategory?>(PresetCategory.CLARITY) }

    var gainSheetY by remember { mutableIntStateOf(0) }
    var modesSheetY by remember { mutableIntStateOf(0) }
    var eqSheetY by remember { mutableIntStateOf(0) }
    var cleanSheetY by remember { mutableIntStateOf(0) }
    var faqSheetY by remember { mutableIntStateOf(0) }
    var expandedFaqId by rememberSaveable { mutableStateOf<String?>("overhead") }

    // Scroll-driven soft top corner morphing (36.dp -> 18.dp, never sharp!)
    fun morphRadius(sheetY: Int): Dp {
        if (sheetY <= 0) return 36.dp
        val dist = (sheetY - scrollState.value).coerceIn(0, 600)
        val fraction = dist / 600f
        return (18f + 18f * fraction).dp
    }

    val activeMixNames = state.activePresetIds.mapNotNull { id ->
        SoundPresets.ALL.find { it.id == id }?.name
    }
    val activeMixLabel = when {
        activeMixNames.isEmpty() -> "CUSTOM CURVE"
        activeMixNames.size == 1 -> activeMixNames.first()
        else -> activeMixNames.joinToString(" + ")
    }

    val gainDb = (state.boostPercent / 200f) * 36.0f
    val showStickyBar = scrollState.value > 220
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var pocketGuardActive by remember {
        mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AuralisPalette.PitchBlack)
    ) {
        // =========================================================================
        // CONTINUOUS EDITORIAL SCROLL JOURNEY (PLUSH OVERLAPPING SHEETS)
        // =========================================================================
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
        ) {
            // ---------------------------------------------------------------------
            // HERO SECTION: FULL-BLEED OBSIDIAN VINYL & EMBER NEEDLE BACKDROP
            // ---------------------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(640.dp)
                    .background(AuralisPalette.PitchBlack)
            ) {
                AuralisShaderBackground(
                    modifier = Modifier.fillMaxSize(),
                    speed = 0.3f,
                    grain = 0.6f
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x66000000),
                                    Color(0x1A000000),
                                    Color(0xDD000000)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "OSAI",
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-2.2).sp,
                            color = AuralisPalette.InkLight,
                            lineHeight = 54.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "©2026 • STUDIO AUDIO",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AuralisPalette.MutedGrey
                                )
                                Text(
                                    text = state.outputDeviceLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.6.sp,
                                    color = if (state.isWiredConnected) AuralisPalette.VinylCrimson else AuralisPalette.InkLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SoftPillButton(
                                    label = "MENU",
                                    glyph = "☰",
                                    filled = false,
                                    darkBackground = true
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    menuOpen = true
                                }
                                SoftPillButton(
                                    label = if (state.isEnabled) "ON" else "OFF",
                                    glyph = if (state.isEnabled) "●" else "○",
                                    filled = state.isEnabled,
                                    accentFill = AuralisPalette.VinylCrimson,
                                    darkBackground = true
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    AudioStateStore.update(context) { it.copy(isEnabled = !it.isEnabled) }
                                    AudioEngineService.sync(context)
                                }
                            }
                        }
                    }

                    Column {
                        Text(
                            text = "$activeMixLabel  •  " + String.format("+%.1f dB", gainDb),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.6.sp,
                            color = AuralisPalette.EmberGlow,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Too quiet.\nNot enough sound.",
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-1.4).sp,
                            lineHeight = 42.sp,
                            color = AuralisPalette.InkLight
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SoftPillButton(
                                label = if (state.isEnabled) "BOOST ACTIVE" else "ENABLE BOOST",
                                glyph = if (state.isEnabled) "●" else "○",
                                filled = true,
                                accentFill = if (state.isEnabled) AuralisPalette.VinylCrimson else AuralisPalette.WarmBone,
                                textColorOverride = if (state.isEnabled) Color.White else AuralisPalette.InkDark,
                                darkBackground = true
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                AudioStateStore.update(context) { it.copy(isEnabled = !it.isEnabled) }
                                AudioEngineService.sync(context)
                            }

                            Text(
                                text = "Tune below. ↓",
                                fontSize = 13.sp,
                                color = AuralisPalette.MutedGrey,
                                modifier = Modifier.clickable {
                                    scope.launch { scrollState.animateScrollTo(gainSheetY) }
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(26.dp))
                    }
                }
            }

            // ---------------------------------------------------------------------
            // SHEET 01 (WARM BONE #F1F0EE): GAIN (BOOST) & DSP SCULPTING
            // ---------------------------------------------------------------------
            Surface(
                shape = RoundedCornerShape(
                    topStart = morphRadius(gainSheetY),
                    topEnd = morphRadius(gainSheetY)
                ),
                color = AuralisPalette.WarmBone,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-24).dp)
                    .onGloballyPositioned { gainSheetY = it.positionInParent().y.roundToInt() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 32.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "01",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AuralisPalette.DarkGrey
                        )
                        Text(
                            text = "SPEAKERS • BLUETOOTH • WIRED",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.6.sp,
                            color = AuralisPalette.DarkGrey
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Gain (Boost)",
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.8).sp,
                        lineHeight = 48.sp,
                        color = AuralisPalette.InkDark
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "+${state.boostPercent.roundToInt()}%",
                            fontSize = 62.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-2.2).sp,
                            color = AuralisPalette.InkDark,
                            lineHeight = 62.sp
                        )
                        Text(
                            text = String.format("+%.1f dB", gainDb),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                            color = AuralisPalette.VinylCrimson,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Slider(
                        value = state.boostPercent,
                        onValueChange = { v ->
                            AudioStateStore.update(context) { it.copy(boostPercent = v, isEnabled = true) }
                            AudioEngineService.sync(context)
                        },
                        valueRange = 0f..200f,
                        colors = SliderDefaults.colors(
                            thumbColor = AuralisPalette.VinylCrimson,
                            activeTrackColor = AuralisPalette.InkDark,
                            inactiveTrackColor = AuralisPalette.HairlineLight
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Full Pill Gain Steps (Zero Sharp Edges)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0f, 50f, 75f, 100f, 150f, 200f).forEach { step ->
                            val selected = kotlin.math.abs(state.boostPercent - step) < 4f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) AuralisPalette.InkDark else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (selected) AuralisPalette.InkDark else AuralisPalette.HairlineLight,
                                        CircleShape
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        AudioStateStore.update(context) {
                                            it.copy(boostPercent = step, isEnabled = step > 0f || it.isEnabled)
                                        }
                                        AudioEngineService.sync(context)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${step.toInt()}%",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                    color = if (selected) AuralisPalette.WarmBone else AuralisPalette.InkDark
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))
                    HorizontalDivider(color = AuralisPalette.HairlineLight, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(22.dp))

                    EditorialSliderBlock(
                        label = "BASS BOOST",
                        value = state.bassPercent,
                        darkSurface = false
                    ) { v ->
                        AudioStateStore.update(context) {
                            it.copy(bassPercent = v, activePresetId = "custom", isEnabled = true)
                        }
                        AudioEngineService.sync(context)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    EditorialSliderBlock(
                        label = "3D SPATIAL SURROUND",
                        value = state.spatialPercent,
                        darkSurface = false
                    ) { v ->
                        AudioStateStore.update(context) {
                            it.copy(spatialPercent = v, activePresetId = "custom", isEnabled = true)
                        }
                        AudioEngineService.sync(context)
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // ---------------------------------------------------------------------
            // SHEET 02 (PITCH BLACK #000000): SOUND (MODES) — MULTI-MODE MIXER
            // ---------------------------------------------------------------------
            Surface(
                shape = RoundedCornerShape(
                    topStart = morphRadius(modesSheetY),
                    topEnd = morphRadius(modesSheetY)
                ),
                color = AuralisPalette.PitchBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-44).dp)
                    .onGloballyPositioned { modesSheetY = it.positionInParent().y.roundToInt() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 34.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "02",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AuralisPalette.MutedGrey
                        )
                        Text(
                            text = "MIX 2+ MODES • SMOOTH BLEND",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.6.sp,
                            color = AuralisPalette.VinylCrimson
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Sound (Modes)",
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.8).sp,
                        lineHeight = 48.sp,
                        color = AuralisPalette.InkLight
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Tap any mode to turn it on — tap a second or third mode to mix them together. Volume stays locked to your Gain slider.",
                        fontSize = 14.sp,
                        color = AuralisPalette.MutedGrey,
                        lineHeight = 20.sp
                    )

                    // Live Active Mix Pills (shows all active blended modes!)
                    if (activeMixNames.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            state.activePresetIds.forEach { id ->
                                val name = SoundPresets.ALL.find { it.id == id }?.name ?: return@forEach
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(AuralisPalette.VinylCrimson)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            AudioStateStore.togglePresetInMix(context, id)
                                            AudioEngineService.sync(context)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = if (state.activePresetIds.size > 1) "$name ×" else "$name ●",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }

                            if (state.activePresetIds.size > 1) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .border(1.dp, AuralisPalette.HairlineDark, CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            AudioStateStore.togglePresetInMix(context, "flat")
                                            AudioEngineService.sync(context)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "CLEAR MIX ○",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = AuralisPalette.MutedGrey
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // 01–04 Plush Rounded Expandable Accordion Categories
                    PresetCategory.entries.forEachIndexed { idx, category ->
                        val isExpanded = expandedCategory == category
                        val numLabel = String.format("%02d", idx + 1)
                        val presetsInCategory = SoundPresets.byCategory(category)
                        val activeCountInCat = presetsInCategory.count { state.activePresetIds.contains(it.id) }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .border(
                                    1.dp,
                                    if (isExpanded || activeCountInCat > 0) AuralisPalette.HairlineDark else AuralisPalette.DarkGrey,
                                    RoundedCornerShape(26.dp)
                                )
                                .background(AuralisPalette.ObsidianSurface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        expandedCategory = if (isExpanded) null else category
                                    }
                                    .padding(horizontal = 20.dp, vertical = 18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = numLabel,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (activeCountInCat > 0) AuralisPalette.VinylCrimson else AuralisPalette.MutedGrey
                                    )
                                    Column {
                                        Text(
                                            text = category.fullTitle,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = AuralisPalette.InkLight
                                        )
                                        Text(
                                            text = if (activeCountInCat > 0) {
                                                "${presetsInCategory.size} modes • $activeCountInCat active"
                                            } else {
                                                "${presetsInCategory.size} modes"
                                            },
                                            fontSize = 12.sp,
                                            color = if (activeCountInCat > 0) AuralisPalette.EmberGlow else AuralisPalette.MutedGrey
                                        )
                                    }
                                }

                                Text(
                                    text = if (isExpanded) "View less" else "+",
                                    fontSize = if (isExpanded) 12.sp else 22.sp,
                                    fontFamily = if (isExpanded) FontFamily.Monospace else FontFamily.Default,
                                    color = if (isExpanded) AuralisPalette.MutedGrey else AuralisPalette.InkLight
                                )
                            }

                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    presetsInCategory.forEach { preset ->
                                        val isActive = state.activePresetIds.contains(preset.id)
                                        val bg by animateColorAsState(
                                            targetValue = if (isActive) AuralisPalette.VinylCrimson else Color(0xFF151518),
                                            animationSpec = tween(180),
                                            label = "modeBg"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(bg)
                                                .border(
                                                    1.dp,
                                                    if (isActive) AuralisPalette.VinylCrimson else AuralisPalette.DarkGrey,
                                                    RoundedCornerShape(22.dp)
                                                )
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    AudioStateStore.togglePresetInMix(context, preset.id)
                                                    AudioEngineService.sync(context)
                                                }
                                                .padding(horizontal = 18.dp, vertical = 15.dp)
                                        ) {
                                            Column {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = preset.name,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        letterSpacing = 0.7.sp,
                                                        color = Color.White
                                                    )
                                                    Text(
                                                        text = if (isActive) "IN MIX ●" else "+ ADD ○",
                                                        fontSize = 11.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = if (isActive) Color.White else AuralisPalette.MutedGrey
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = preset.subtitle,
                                                    fontSize = 12.sp,
                                                    lineHeight = 17.sp,
                                                    color = if (isActive) Color.White.copy(alpha = 0.9f) else AuralisPalette.MutedGrey
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            // ---------------------------------------------------------------------
            // SHEET 03 (WARM BONE #F1F0EE): STUDIO (EQ) — 10-BAND GRAPH
            // ---------------------------------------------------------------------
            Surface(
                shape = RoundedCornerShape(
                    topStart = morphRadius(eqSheetY),
                    topEnd = morphRadius(eqSheetY)
                ),
                color = AuralisPalette.WarmBone,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-64).dp)
                    .onGloballyPositioned { eqSheetY = it.positionInParent().y.roundToInt() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 34.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "03",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AuralisPalette.DarkGrey
                        )
                        Text(
                            text = "31HZ — 16KHZ • ±12 dB",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AuralisPalette.DarkGrey
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Studio (EQ)",
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.8).sp,
                        lineHeight = 48.sp,
                        color = AuralisPalette.InkDark
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    FrequencyCurveGraph(
                        bandsDb = state.bandsDb,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(AuralisPalette.PitchBlack)
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("BASS", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = AuralisPalette.DarkGrey)
                        Text("WARMTH", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = AuralisPalette.DarkGrey)
                        Text("CLARITY", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = AuralisPalette.DarkGrey)
                        Text("TREBLE", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = AuralisPalette.DarkGrey)
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Plush Pill-Shaped 10-Band Controls (Zero Sharp Corners)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.bandsDb.forEachIndexed { idx, db ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(60.dp)
                                    .clip(RoundedCornerShape(26.dp))
                                    .border(1.dp, AuralisPalette.HairlineLight, RoundedCornerShape(26.dp))
                                    .background(Color.White)
                                    .padding(vertical = 12.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = String.format("%+.0f", db),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (db != 0f) AuralisPalette.VinylCrimson else AuralisPalette.InkDark
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(AuralisPalette.WarmBone)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val next = (db + 1f).coerceIn(-12f, 12f)
                                            val updated = state.bandsDb.toMutableList().apply { set(idx, next) }
                                            AudioStateStore.update(context) {
                                                it.copy(bandsDb = updated, activePresetId = "custom", isEnabled = true)
                                            }
                                            AudioEngineService.sync(context)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("+", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = AuralisPalette.InkDark)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(AuralisPalette.WarmBone)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val next = (db - 1f).coerceIn(-12f, 12f)
                                            val updated = state.bandsDb.toMutableList().apply { set(idx, next) }
                                            AudioStateStore.update(context) {
                                                it.copy(bandsDb = updated, activePresetId = "custom", isEnabled = true)
                                            }
                                            AudioEngineService.sync(context)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("−", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = AuralisPalette.InkDark)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = SoundPresets.FREQ_LABELS[idx],
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AuralisPalette.DarkGrey
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    SoftPillButton(
                        label = "RESET TO FLAT STUDIO",
                        glyph = "○",
                        filled = false,
                        darkBackground = false,
                        fullWidth = true
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioStateStore.togglePresetInMix(context, "flat")
                        AudioEngineService.sync(context)
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }

            // ---------------------------------------------------------------------
            // SHEET 04 (PITCH BLACK #000000): KEEP THE AUDIO (CLEAN)
            // ---------------------------------------------------------------------
            Surface(
                shape = RoundedCornerShape(
                    topStart = morphRadius(cleanSheetY),
                    topEnd = morphRadius(cleanSheetY)
                ),
                color = AuralisPalette.PitchBlack,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-84).dp)
                    .onGloballyPositioned { cleanSheetY = it.positionInParent().y.roundToInt() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 38.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Zero Crackling", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = AuralisPalette.MutedGrey)
                        Text("All Outputs", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = AuralisPalette.MutedGrey)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Keep the Audio\n(Clean)",
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.6).sp,
                        lineHeight = 46.sp,
                        color = AuralisPalette.VinylCrimson
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Built-in sound protection keeps your music loud, full, and crystal clear — without harsh crackling or speaker strain.",
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = AuralisPalette.MutedGrey
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    DarkEditorialToggle(
                        title = "CLEAR SOUND GUARD",
                        subtitle = "Stops crackling, buzzing, and distortion when volume is turned up loud.",
                        checked = state.limiterEnabled
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioStateStore.update(context) { it.copy(limiterEnabled = !it.limiterEnabled) }
                        AudioEngineService.sync(context)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    DarkEditorialToggle(
                        title = "AUTO-START FOR WIRED EARPHONES",
                        subtitle = "Turns on automatically when you plug in wired earphones. Works on speakers & Bluetooth anytime.",
                        checked = state.autoWiredProfile
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AudioStateStore.update(context) { it.copy(autoWiredProfile = !it.autoWiredProfile) }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    DarkEditorialToggle(
                        title = "POCKET GYM GUARD (NO SLEEP)",
                        subtitle = "Prevents phone battery saver from freezing Osai when your screen turns off in your pocket.",
                        checked = pocketGuardActive
                    ) {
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

                    Spacer(modifier = Modifier.height(28.dp))
                }
            }

            // ---------------------------------------------------------------------
            // SHEET 05 (WARM BONE #F1F0EE): SOUND GUIDE & FAQ
            // ---------------------------------------------------------------------
            Surface(
                shape = RoundedCornerShape(
                    topStart = morphRadius(faqSheetY),
                    topEnd = morphRadius(faqSheetY)
                ),
                color = AuralisPalette.WarmBone,
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-84).dp)
                    .onGloballyPositioned { faqSheetY = it.positionInParent().y.roundToInt() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 32.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "05",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = AuralisPalette.DarkGrey
                        )
                        Text(
                            text = "OVERHEAD • WIRED • MIXES • SHOWER",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.6.sp,
                            color = AuralisPalette.DarkGrey
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Sound Guide\n& FAQ.",
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.6).sp,
                        lineHeight = 44.sp,
                        color = AuralisPalette.InkDark
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    val faqs = listOf(
                        Triple(
                            "overhead",
                            "Best setup for Over-Ear / Overhead Headphones?",
                            "Over-ear headphones already have large drivers. Mix CRYSTAL CLEAR + 3D SPATIAL for music or CINEMA for movies. Keep Manual Gain gentle (0–40%), Bass 40–65%, and leave Clear Sound Guard ON."
                        ),
                        Triple(
                            "wired",
                            "Best setup for Wired Earphones (Apple USB-C EarPods)?",
                            "Use EARPODS TUNE solo for daily listening, or mix EARPODS TUNE + DEEP BASS (or GYM EARPODS MAX in loud gyms). Raise Manual Gain smoothly until full, and keep Clear Sound Guard ON."
                        ),
                        Triple(
                            "mixes",
                            "Which Mode Mixes sound best (and what to avoid)?",
                            "Stick to 2–3 complementary modes:\n• Movies: CINEMA + VOCAL / PODCAST\n• Wired Earbuds / Gym: EARPODS TUNE + DEEP BASS\n• Overhead Headphones: CRYSTAL CLEAR + 3D SPATIAL\n• Bathroom Speaker: SHOWER solo (3D off)\nAvoid stacking 5+ opposite modes — opposite EQ curves cancel each other out."
                        ),
                        Triple(
                            "shower",
                            "Why use SHOWER mode in the bathroom?",
                            "Tiled bathrooms amplify muddy 125–250 Hz reflections while running water drowns out vocals. SHOWER cuts tile boominess, stops tiny speaker rattle at 31 Hz, lifts 1K–4K Hz vocals right through the water, and disables 3D so it never sounds hollow."
                        ),
                        Triple(
                            "guard",
                            "What is Clear Sound Guard & why doesn't volume jump?",
                            "Clear Sound Guard watches every loud peak in real time so audio stays loud and crisp without crackling. Switching or mixing modes never changes your Manual Gain slider, protecting your ears from sudden loud spikes."
                        )
                    )

                    faqs.forEach { (id, question, answer) ->
                        val isOpen = expandedFaqId == id
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isOpen) Color(0xFFE5E2DC) else Color(0xFFEBE8E3),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    expandedFaqId = if (isOpen) null else id
                                }
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = question,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AuralisPalette.InkDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (isOpen) "−" else "+",
                                        fontSize = 18.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = AuralisPalette.VinylCrimson,
                                        modifier = Modifier.padding(start = 10.dp)
                                    )
                                }
                                if (isOpen) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = answer,
                                        fontSize = 13.5.sp,
                                        lineHeight = 20.sp,
                                        color = AuralisPalette.DarkGrey
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            // ---------------------------------------------------------------------
            // FULL-BLEED VINYL CRIMSON FOOTER (CLEAN, UNIVERSAL)
            // ---------------------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-104).dp)
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(AuralisPalette.VinylCrimson)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 28.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("OSAI AUDIO", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color.Black)
                        Text("ZERO ADS • OFFLINE", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color.Black)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "AURALIS",
                        fontSize = 66.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-3.0).sp,
                        color = Color.Black,
                        lineHeight = 66.sp
                    )
                }
            }
        }

        // =========================================================================
        // FLOATING STICKY TOP PILL HEADER (FULL PILL — ZERO SHARP EDGES)
        // =========================================================================
        AnimatedVisibility(
            visible = showStickyBar && !menuOpen,
            enter = slideInVertically(tween(200)) { -it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = AuralisPalette.VinylCrimson,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AURALIS",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        color = Color.Black
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "MENU ☰",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            color = Color.Black,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    menuOpen = true
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (state.isEnabled) Color.Black else Color.Transparent)
                                .border(1.dp, Color.Black, CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    AudioStateStore.update(context) { it.copy(isEnabled = !it.isEnabled) }
                                    AudioEngineService.sync(context)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (state.isEnabled) "ON ●" else "OFF ○",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.isEnabled) AuralisPalette.WarmBone else Color.Black
                            )
                        }
                    }
                }
            }
        }

        // =========================================================================
        // FULL-BLEED PLUSH ROUNDED CRIMSON MODAL MENU DRAWER
        // =========================================================================
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC000000))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { menuOpen = false }
                    )
                    .statusBarsPadding()
                    .padding(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = AuralisPalette.VinylCrimson,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black)
                                    .clickable { menuOpen = false }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "CLOSE ×",
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = AuralisPalette.WarmBone
                                )
                            }
                            Text(
                                text = state.outputDeviceLabel,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(26.dp))

                        val navTargets = listOf(
                            "01  Gain (Boost)" to gainSheetY,
                            "02  Sound (Modes)" to modesSheetY,
                            "03  Studio (EQ)" to eqSheetY,
                            "04  Keep the Audio (Clean)" to cleanSheetY,
                            "05  Sound Guide & FAQ" to faqSheetY
                        )

                        navTargets.forEach { (title, targetY) ->
                            Text(
                                text = title,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = (-0.8).sp,
                                color = Color.Black,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        menuOpen = false
                                        scope.launch { scrollState.animateScrollTo(targetY.coerceAtLeast(0)) }
                                    }
                                    .padding(vertical = 10.dp)
                            )
                            HorizontalDivider(color = Color(0x33000000), thickness = 1.dp)
                        }

                        Spacer(modifier = Modifier.height(28.dp))

                        Text(
                            text = "OSAI",
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-2.4).sp,
                            color = Color.Black
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoftPillButton(
    label: String,
    glyph: String,
    filled: Boolean,
    darkBackground: Boolean,
    accentFill: Color = AuralisPalette.WarmBone,
    textColorOverride: Color? = null,
    fullWidth: Boolean = false,
    onClick: () -> Unit
) {
    val bg = if (filled) accentFill else Color.Transparent
    val border = if (filled) accentFill else if (darkBackground) AuralisPalette.HairlineDark else AuralisPalette.InkDark
    val fg = textColorOverride ?: when {
        filled -> Color.White
        darkBackground -> AuralisPalette.InkLight
        else -> AuralisPalette.InkDark
    }

    Box(
        modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .height(48.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.8.sp,
                color = fg
            )
            Text(
                text = glyph,
                fontSize = 13.sp,
                color = fg
            )
        }
    }
}

@Composable
private fun EditorialSliderBlock(
    label: String,
    value: Float,
    darkSurface: Boolean,
    onValueChange: (Float) -> Unit
) {
    val ink = if (darkSurface) AuralisPalette.InkLight else AuralisPalette.InkDark
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.8.sp,
                color = ink
            )
            Text(
                text = "${value.roundToInt()}%",
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                color = AuralisPalette.VinylCrimson
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = AuralisPalette.VinylCrimson,
                activeTrackColor = ink,
                inactiveTrackColor = if (darkSurface) AuralisPalette.DarkGrey else AuralisPalette.HairlineLight
            )
        )
    }
}

@Composable
private fun DarkEditorialToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, if (checked) AuralisPalette.HairlineDark else AuralisPalette.DarkGrey, RoundedCornerShape(24.dp))
            .background(AuralisPalette.ObsidianSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp,
                color = AuralisPalette.InkLight
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = AuralisPalette.MutedGrey
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (checked) AuralisPalette.VinylCrimson else Color.Transparent)
                .border(
                    1.dp,
                    if (checked) AuralisPalette.VinylCrimson else AuralisPalette.DarkGrey,
                    CircleShape
                )
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = if (checked) "ON ●" else "OFF ○",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = Color.White
            )
        }
    }
}

@Composable
private fun FrequencyCurveGraph(
    bandsDb: List<Float>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        drawLine(
            color = Color(0xFF2B2B2E),
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.5f
        )

        if (bandsDb.size < 2) return@Canvas
        val stepX = w / (bandsDb.size - 1)
        val pts = bandsDb.mapIndexed { i, db ->
            val norm = (db.coerceIn(-12f, 12f) / 12f)
            Offset(i * stepX, midY - norm * (h * 0.42f))
        }

        val path = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.size - 1) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val cx = (p0.x + p1.x) / 2f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }

        drawPath(
            path = path,
            color = AuralisPalette.WarmBone,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )

        pts.forEach { pt ->
            drawCircle(
                color = AuralisPalette.VinylCrimson,
                radius = 5.5f,
                center = pt
            )
            drawCircle(
                color = Color.White,
                radius = 2.2f,
                center = pt
            )
        }
    }
}
