import Foundation

enum PresetCategory: String, CaseIterable, Identifiable {
    case movies = "MOVIES & CINEMA"
    case clarity = "EVERYDAY & CLARITY"
    case bass = "BASS & IMMERSION"
    case genres = "MUSIC GENRES"

    var id: String { rawValue }
    var number: String {
        switch self {
        case .movies: return "01"
        case .clarity: return "02"
        case .bass: return "03"
        case .genres: return "04"
        }
    }
}

struct SoundPreset: Identifiable, Hashable {
    let id: String
    let category: PresetCategory
    let name: String
    let subtitle: String
    let boostPercent: Double     // 0..200
    let bassPercent: Double      // 0..100
    let spatialPercent: Double   // 0..100
    let bandsDb: [Double]        // 10 bands: 31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k
    let limiterCeilingDb: Double
}

enum SoundPresets {
    static let frequenciesHz: [Double] = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]
    static let freqLabels: [String] = ["31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"]

    static let all: [SoundPreset] = [
        // 01 MOVIES & CINEMA (First for movie lovers!)
        SoundPreset(
            id: "cinema_imax",
            category: .movies,
            name: "CINEMA IMAX",
            subtitle: "Deep theater sub-bass, wide surround stage & crisp movie dialogue",
            boostPercent: 65,
            bassPercent: 70,
            spatialPercent: 75,
            bandsDb: [5.5, 5.0, 3.0, 0.5, 1.0, 2.5, 4.0, 3.5, 3.0, 2.5],
            limiterCeilingDb: -1.5
        ),
        SoundPreset(
            id: "dialogue_boost",
            category: .movies,
            name: "DIALOGUE BOOST",
            subtitle: "Lifts quiet whispers and voices while taming loud explosions",
            boostPercent: 70,
            bassPercent: 10,
            spatialPercent: 15,
            bandsDb: [-4.0, -3.0, -1.5, 1.5, 4.5, 6.0, 5.5, 4.0, 1.5, 0.0],
            limiterCeilingDb: -3.0
        ),
        SoundPreset(
            id: "late_night_movie",
            category: .movies,
            name: "LATE NIGHT MOVIE",
            subtitle: "Smooths sudden loud action scenes so you can watch comfortably at night",
            boostPercent: 50,
            bassPercent: 15,
            spatialPercent: 25,
            bandsDb: [-4.5, -3.5, -1.0, 1.5, 3.5, 4.5, 4.0, 2.5, 0.5, -1.0],
            limiterCeilingDb: -4.5
        ),
        SoundPreset(
            id: "theater_3d",
            category: .movies,
            name: "3D THEATER SURROUND",
            subtitle: "Expands stereo movies into a wide, room-filling soundstage",
            boostPercent: 60,
            bassPercent: 45,
            spatialPercent: 95,
            bandsDb: [3.0, 3.5, 1.5, 0.0, -0.5, 1.0, 3.0, 4.5, 5.0, 4.0],
            limiterCeilingDb: -1.5
        ),

        // 02 EVERYDAY & CLARITY
        SoundPreset(
            id: "earpods",
            category: .clarity,
            name: "EARPODS TUNE",
            subtitle: "High clean gain, warm lows & crisp vocals for wired or wireless earbuds",
            boostPercent: 75,
            bassPercent: 45,
            spatialPercent: 20,
            bandsDb: [3.5, 4.0, 2.5, 0.5, 0.0, 1.0, 2.5, 3.5, 3.0, 2.0],
            limiterCeilingDb: -1.2
        ),
        SoundPreset(
            id: "crystal_clear",
            category: .clarity,
            name: "CRYSTAL CLEAR",
            subtitle: "Removes muddiness and sharpens upper mids for effortless detail",
            boostPercent: 55,
            bassPercent: 15,
            spatialPercent: 25,
            bandsDb: [-1.0, 0.0, 0.5, 1.0, 1.5, 3.0, 5.0, 6.0, 5.5, 4.5],
            limiterCeilingDb: -1.5
        ),
        SoundPreset(
            id: "treble_boost",
            category: .clarity,
            name: "TREBLE BOOST",
            subtitle: "Airy highs, crisp cymbals and bright acoustic sparkle",
            boostPercent: 50,
            bassPercent: 10,
            spatialPercent: 30,
            bandsDb: [-1.5, -1.0, 0.0, 0.0, 0.5, 1.5, 3.5, 5.5, 7.5, 8.0],
            limiterCeilingDb: -1.5
        ),
        SoundPreset(
            id: "shower",
            category: .clarity,
            name: "SHOWER",
            subtitle: "Cuts bathroom tile boominess & lifts vocals right through running shower water",
            boostPercent: 60,
            bassPercent: 30,
            spatialPercent: 0,
            bandsDb: [-5.0, 3.5, -3.5, -3.0, 1.5, 4.5, 5.5, 5.0, 2.0, -1.5],
            limiterCeilingDb: -0.5
        ),

        // 03 BASS & IMMERSION
        SoundPreset(
            id: "deep_bass",
            category: .bass,
            name: "DEEP BASS",
            subtitle: "Heavy low-end punch with clean vocals that stay clear",
            boostPercent: 65,
            bassPercent: 85,
            spatialPercent: 15,
            bandsDb: [8.0, 7.5, 5.5, 2.5, 0.0, -0.5, 0.5, 1.5, 2.0, 1.5],
            limiterCeilingDb: -2.0
        ),
        SoundPreset(
            id: "sub_bass",
            category: .bass,
            name: "SUB-BASS MAX",
            subtitle: "Maximum sub-100Hz rumble for action movies and bass-heavy tracks",
            boostPercent: 70,
            bassPercent: 100,
            spatialPercent: 10,
            bandsDb: [10.0, 8.5, 4.5, 1.0, -1.0, -1.0, 0.0, 1.0, 1.5, 1.0],
            limiterCeilingDb: -2.5
        ),

        // 04 MUSIC GENRES
        SoundPreset(
            id: "hiphop",
            category: .genres,
            name: "HIP-HOP",
            subtitle: "Deep 808 sub-bass with crisp snare and hi-hat snap",
            boostPercent: 65,
            bassPercent: 75,
            spatialPercent: 25,
            bandsDb: [6.0, 5.5, 3.5, 1.0, -0.5, 0.5, 2.0, 3.0, 3.5, 2.5],
            limiterCeilingDb: -1.8
        ),
        SoundPreset(
            id: "edm",
            category: .genres,
            name: "EDM / CLUB",
            subtitle: "Explosive kick drums, shimmering synths and wide stage",
            boostPercent: 70,
            bassPercent: 80,
            spatialPercent: 50,
            bandsDb: [7.0, 6.0, 3.0, 0.0, -1.5, 0.0, 2.5, 4.5, 6.0, 5.0],
            limiterCeilingDb: -2.0
        ),
        SoundPreset(
            id: "rock",
            category: .genres,
            name: "ROCK",
            subtitle: "Tighter bass, forward electric guitar grit and drum attack",
            boostPercent: 60,
            bassPercent: 45,
            spatialPercent: 35,
            bandsDb: [4.0, 3.0, 1.5, 0.0, -1.0, 1.0, 3.5, 4.5, 4.0, 3.0],
            limiterCeilingDb: -1.5
        ),
        SoundPreset(
            id: "lofi",
            category: .genres,
            name: "LO-FI WARM",
            subtitle: "Softens sharp highs for cozy, warm analog chill listening",
            boostPercent: 45,
            bassPercent: 40,
            spatialPercent: 30,
            bandsDb: [3.0, 3.5, 2.5, 2.0, 1.5, 0.5, -1.0, -2.5, -4.0, -5.0],
            limiterCeilingDb: -1.5
        ),
        SoundPreset(
            id: "acoustic",
            category: .genres,
            name: "ACOUSTIC",
            subtitle: "Natural strings, unplugged air and balanced piano warmth",
            boostPercent: 50,
            bassPercent: 20,
            spatialPercent: 40,
            bandsDb: [1.5, 2.0, 1.5, 0.5, 1.0, 1.5, 2.5, 3.5, 3.5, 2.5],
            limiterCeilingDb: -1.5
        ),
        SoundPreset(
            id: "flat",
            category: .genres,
            name: "FLAT / STUDIO",
            subtitle: "Zero boost and zero EQ coloration — pure reference audio",
            boostPercent: 0,
            bassPercent: 0,
            spatialPercent: 0,
            bandsDb: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
            limiterCeilingDb: -1.0
        )
    ]

    static func byId(_ id: String) -> SoundPreset {
        all.first(where: { $0.id == id }) ?? all[0]
    }

    static func byCategory(_ cat: PresetCategory) -> [SoundPreset] {
        all.filter { $0.category == cat }
    }
}
