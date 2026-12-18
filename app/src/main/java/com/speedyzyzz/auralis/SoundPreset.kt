package com.speedyzyzz.auralis

enum class PresetCategory(val shortLabel: String, val fullTitle: String, val description: String) {
    CLARITY("CLARITY", "Everyday & Clarity", "Clean gain, sharp vocals, treble & late-night comfort"),
    IMMERSION("BASS & 3D", "Bass & Immersion", "Deep low-end punch, sub-bass rumble & wide soundstage"),
    ACTIVITY("ACTIVITY", "Activity & Environment", "Tuned for workouts, gym speakers & road noise in cars"),
    GENRES("GENRES", "Music Genres", "Studio-tuned curves tailored to specific music styles")
}

data class SoundPreset(
    val id: String,
    val category: PresetCategory,
    val name: String,
    val subtitle: String,
    val boostPercent: Float,     // 0f..200f
    val bassPercent: Float,      // 0f..100f
    val spatialPercent: Float,   // 0f..100f
    val bandsDb: List<Float>,    // 10 bands: 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz (-12..+12 dB)
    val limiterThresholdDb: Float = -1.5f
)

object SoundPresets {
    val FREQUENCIES_HZ = floatArrayOf(
        31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )

    val FREQ_LABELS = listOf(
        "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
    )

    val ALL: List<SoundPreset> = listOf(
        // EVERYDAY & CLARITY
        SoundPreset(
            id = "earpods",
            category = PresetCategory.CLARITY,
            name = "EARPODS TUNE",
            subtitle = "High-output USB-C DAC boost, warm punch & crisp vocals with zero volume drop",
            boostPercent = 125f,
            bassPercent = 55f,
            spatialPercent = 0f,
            bandsDb = listOf(3.5f, 4.0f, 2.5f, 0.5f, 0.5f, 1.5f, 3.0f, 4.0f, 3.5f, 2.5f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "crystal_clear",
            category = PresetCategory.CLARITY,
            name = "CRYSTAL CLEAR",
            subtitle = "Pulls back muddiness and lifts upper mids for razor-sharp detail",
            boostPercent = 55f,
            bassPercent = 15f,
            spatialPercent = 25f,
            bandsDb = listOf(-1.0f, 0.0f, 0.5f, 1.0f, 1.5f, 3.0f, 5.0f, 6.0f, 5.5f, 4.5f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "treble_sparkle",
            category = PresetCategory.CLARITY,
            name = "TREBLE BOOST",
            subtitle = "Crisp highs, airy cymbals and brighter acoustic harmonics",
            boostPercent = 50f,
            bassPercent = 10f,
            spatialPercent = 30f,
            bandsDb = listOf(-1.5f, -1.0f, 0.0f, 0.0f, 0.5f, 1.5f, 3.5f, 5.5f, 7.5f, 8.0f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "vocal_podcast",
            category = PresetCategory.CLARITY,
            name = "VOCAL / PODCAST",
            subtitle = "Cuts low rumble and isolates human speech for YouTube & lectures",
            boostPercent = 65f,
            bassPercent = 0f,
            spatialPercent = 0f,
            bandsDb = listOf(-5.0f, -4.0f, -2.0f, 1.5f, 4.0f, 5.5f, 5.0f, 3.5f, 1.0f, -1.0f),
            limiterThresholdDb = -2.0f
        ),
        SoundPreset(
            id = "night_mode",
            category = PresetCategory.CLARITY,
            name = "NIGHT MODE",
            subtitle = "Tames sudden loud blasts while keeping quiet dialogue easy to hear",
            boostPercent = 45f,
            bassPercent = 10f,
            spatialPercent = 10f,
            bandsDb = listOf(-4.0f, -3.0f, -1.0f, 1.5f, 3.5f, 4.0f, 3.5f, 2.0f, 0.0f, -1.5f),
            limiterThresholdDb = -4.0f
        ),

        // BASS & IMMERSION
        SoundPreset(
            id = "deep_bass",
            category = PresetCategory.IMMERSION,
            name = "DEEP BASS",
            subtitle = "Heavy low-end punch with clean vocals that never get drowned out",
            boostPercent = 65f,
            bassPercent = 85f,
            spatialPercent = 15f,
            bandsDb = listOf(8.0f, 7.5f, 5.5f, 2.5f, 0.0f, -0.5f, 0.5f, 1.5f, 2.0f, 1.5f),
            limiterThresholdDb = -2.0f
        ),
        SoundPreset(
            id = "sub_bass",
            category = PresetCategory.IMMERSION,
            name = "SUB-BASS MAX",
            subtitle = "Maximum sub-100Hz rumble and hardware bass weight",
            boostPercent = 70f,
            bassPercent = 100f,
            spatialPercent = 10f,
            bandsDb = listOf(10.0f, 8.5f, 4.5f, 1.0f, -1.0f, -1.0f, 0.0f, 1.0f, 1.5f, 1.0f),
            limiterThresholdDb = -2.5f
        ),
        SoundPreset(
            id = "spatial_3d",
            category = PresetCategory.IMMERSION,
            name = "3D SPATIAL",
            subtitle = "Expansive stereo widener for an open, surround-like soundstage",
            boostPercent = 55f,
            bassPercent = 35f,
            spatialPercent = 90f,
            bandsDb = listOf(2.0f, 2.5f, 1.0f, 0.0f, -1.0f, 0.5f, 2.5f, 4.0f, 4.5f, 3.5f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "cinema",
            category = PresetCategory.IMMERSION,
            name = "CINEMA",
            subtitle = "Theater-style deep lows, wide surround and boosted dialogue",
            boostPercent = 60f,
            bassPercent = 65f,
            spatialPercent = 70f,
            bandsDb = listOf(5.0f, 4.5f, 2.5f, 0.5f, 1.0f, 2.5f, 3.5f, 3.0f, 2.5f, 2.0f),
            limiterThresholdDb = -1.8f
        ),

        // ACTIVITY & ENVIRONMENT
        SoundPreset(
            id = "gym_earpods_max",
            category = PresetCategory.ACTIVITY,
            name = "GYM EARPODS MAX",
            subtitle = "Maximum un-choked loudness & hard bass engineered for wired earphones in loud gyms",
            boostPercent = 170f,
            bassPercent = 85f,
            spatialPercent = 0f,
            bandsDb = listOf(5.0f, 5.5f, 3.5f, 1.0f, 0.5f, 2.0f, 3.5f, 5.0f, 5.5f, 4.5f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "gym",
            category = PresetCategory.ACTIVITY,
            name = "GYM / WORKOUT",
            subtitle = "High-energy V-shape punch with strong bass and bright highs",
            boostPercent = 145f,
            bassPercent = 80f,
            spatialPercent = 0f,
            bandsDb = listOf(4.5f, 4.5f, 3.0f, 1.0f, 0.0f, 1.5f, 3.0f, 4.5f, 5.5f, 4.5f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "car_audio",
            category = PresetCategory.ACTIVITY,
            name = "CAR AUDIO",
            subtitle = "High gain and tight mid-bass engineered to cut through road noise",
            boostPercent = 135f,
            bassPercent = 70f,
            spatialPercent = 25f,
            bandsDb = listOf(5.0f, 5.5f, 3.0f, -0.5f, 1.0f, 2.5f, 3.5f, 4.0f, 4.5f, 3.5f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "shower",
            category = PresetCategory.ACTIVITY,
            name = "SHOWER",
            subtitle = "Cuts bathroom tile boominess & lifts vocals cleanly through running shower water",
            boostPercent = 110f,
            bassPercent = 30f,
            spatialPercent = 0f,
            bandsDb = listOf(-5.0f, 3.5f, -3.5f, -3.0f, 1.5f, 4.5f, 5.5f, 5.0f, 2.0f, -1.5f),
            limiterThresholdDb = -1.5f
        ),

        // MUSIC GENRES
        SoundPreset(
            id = "hiphop",
            category = PresetCategory.GENRES,
            name = "HIP-HOP",
            subtitle = "Deep 808 sub-bass with crisp snare and hi-hat snap",
            boostPercent = 65f,
            bassPercent = 75f,
            spatialPercent = 25f,
            bandsDb = listOf(6.0f, 5.5f, 3.5f, 1.0f, -0.5f, 0.5f, 2.0f, 3.0f, 3.5f, 2.5f),
            limiterThresholdDb = -1.8f
        ),
        SoundPreset(
            id = "edm",
            category = PresetCategory.GENRES,
            name = "EDM / CLUB",
            subtitle = "Explosive kick drums, shimmering synths and wide club stage",
            boostPercent = 70f,
            bassPercent = 80f,
            spatialPercent = 50f,
            bandsDb = listOf(7.0f, 6.0f, 3.0f, 0.0f, -1.5f, 0.0f, 2.5f, 4.5f, 6.0f, 5.0f),
            limiterThresholdDb = -2.0f
        ),
        SoundPreset(
            id = "rock",
            category = PresetCategory.GENRES,
            name = "ROCK",
            subtitle = "Tighter bass, forward electric guitar grit and punchy drums",
            boostPercent = 60f,
            bassPercent = 45f,
            spatialPercent = 35f,
            bandsDb = listOf(4.0f, 3.0f, 1.5f, 0.0f, -1.0f, 1.0f, 3.5f, 4.5f, 4.0f, 3.0f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "lofi",
            category = PresetCategory.GENRES,
            name = "LO-FI WARM",
            subtitle = "Rolls off sharp treble for cozy, warm analog chill listening",
            boostPercent = 45f,
            bassPercent = 40f,
            spatialPercent = 30f,
            bandsDb = listOf(3.0f, 3.5f, 2.5f, 2.0f, 1.5f, 0.5f, -1.0f, -2.5f, -4.0f, -5.0f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "acoustic",
            category = PresetCategory.GENRES,
            name = "ACOUSTIC",
            subtitle = "Natural strings, unplugged air and balanced piano warmth",
            boostPercent = 50f,
            bassPercent = 20f,
            spatialPercent = 40f,
            bandsDb = listOf(1.5f, 2.0f, 1.5f, 0.5f, 1.0f, 1.5f, 2.5f, 3.5f, 3.5f, 2.5f),
            limiterThresholdDb = -1.5f
        ),
        SoundPreset(
            id = "flat",
            category = PresetCategory.GENRES,
            name = "FLAT / STUDIO",
            subtitle = "Zero boost and zero EQ coloration — pure reference audio",
            boostPercent = 0f,
            bassPercent = 0f,
            spatialPercent = 0f,
            bandsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            limiterThresholdDb = -1.0f
        )
    )

    fun byId(id: String): SoundPreset = ALL.find { it.id == id } ?: ALL.first()
    fun byCategory(cat: PresetCategory): List<SoundPreset> = ALL.filter { it.category == cat }
}
