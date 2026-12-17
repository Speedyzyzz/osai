export type PresetCategory = "movies" | "clarity" | "bass" | "genres";

export interface CategoryMeta {
  id: PresetCategory;
  number: string;
  label: string;
}

export const CATEGORIES: CategoryMeta[] = [
  { id: "movies", number: "01", label: "MOVIES & CINEMA" },
  { id: "clarity", number: "02", label: "EVERYDAY & CLARITY" },
  { id: "bass", number: "03", label: "BASS & IMMERSION" },
  { id: "genres", number: "04", label: "MUSIC GENRES" },
];

export const FREQ_HZ = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
export const FREQ_LABELS = ["31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"];

export interface SoundPreset {
  id: string;
  category: PresetCategory;
  name: string;
  subtitle: string;
  bassPercent: number;
  spatialPercent: number;
  bandsDb: number[];
}

export const SOUND_PRESETS: SoundPreset[] = [
  {
    id: "cinema_imax",
    category: "movies",
    name: "CINEMA IMAX",
    subtitle: "Deep theater sub-bass, wide surround stage & crisp movie dialogue",
    bassPercent: 65,
    spatialPercent: 75,
    bandsDb: [5.5, 5.0, 3.0, 0.5, 1.0, 2.5, 4.0, 3.5, 3.0, 2.5],
  },
  {
    id: "dialogue_boost",
    category: "movies",
    name: "DIALOGUE BOOST",
    subtitle: "Lifts quiet voices and whispers while keeping explosions balanced",
    bassPercent: 10,
    spatialPercent: 15,
    bandsDb: [-4.0, -3.0, -1.5, 1.5, 4.5, 6.0, 5.5, 4.0, 1.5, 0.0],
  },
  {
    id: "late_night_movie",
    category: "movies",
    name: "LATE NIGHT MOVIE",
    subtitle: "Smooths sudden loud action peaks for comfortable late-night viewing",
    bassPercent: 15,
    spatialPercent: 25,
    bandsDb: [-4.5, -3.5, -1.0, 1.5, 3.5, 4.5, 4.0, 2.5, 0.5, -1.0],
  },
  {
    id: "theater_3d",
    category: "movies",
    name: "3D THEATER SURROUND",
    subtitle: "Expands stereo movies into a wide, room-filling soundstage",
    bassPercent: 45,
    spatialPercent: 95,
    bandsDb: [3.0, 3.5, 1.5, 0.0, -0.5, 1.0, 3.0, 4.5, 5.0, 4.0],
  },
  {
    id: "earpods",
    category: "clarity",
    name: "EARPODS TUNE",
    subtitle: "Warm punch & crisp vocal presence tailored for wired or wireless earbuds",
    bassPercent: 50,
    spatialPercent: 0,
    bandsDb: [3.5, 4.0, 2.5, 0.5, 0.5, 1.5, 3.0, 4.0, 3.5, 2.5],
  },
  {
    id: "crystal_clear",
    category: "clarity",
    name: "CRYSTAL CLEAR",
    subtitle: "Removes muddiness and sharpens upper mids for effortless detail",
    bassPercent: 15,
    spatialPercent: 25,
    bandsDb: [-1.0, 0.0, 0.5, 1.0, 1.5, 3.0, 5.0, 6.0, 5.5, 4.5],
  },
  {
    id: "treble_boost",
    category: "clarity",
    name: "TREBLE BOOST",
    subtitle: "Airy highs, crisp cymbals and brighter acoustic harmonics",
    bassPercent: 10,
    spatialPercent: 30,
    bandsDb: [-1.5, -1.0, 0.0, 0.0, 0.5, 1.5, 3.5, 5.5, 7.5, 8.0],
  },
  {
    id: "shower",
    category: "clarity",
    name: "SHOWER",
    subtitle: "Cuts bathroom tile boominess & lifts vocals cleanly through running shower water",
    bassPercent: 30,
    spatialPercent: 0,
    bandsDb: [-5.0, 3.5, -3.5, -3.0, 1.5, 4.5, 5.5, 5.0, 2.0, -1.5],
  },
  {
    id: "deep_bass",
    category: "bass",
    name: "DEEP BASS",
    subtitle: "Heavy low-end punch with clean vocals that stay clear",
    bassPercent: 85,
    spatialPercent: 15,
    bandsDb: [8.0, 7.5, 5.5, 2.5, 0.0, -0.5, 0.5, 1.5, 2.0, 1.5],
  },
  {
    id: "sub_bass",
    category: "bass",
    name: "SUB-BASS MAX",
    subtitle: "Maximum sub-100Hz rumble for action scenes and bass-heavy tracks",
    bassPercent: 100,
    spatialPercent: 10,
    bandsDb: [10.0, 8.5, 4.5, 1.0, -1.0, -1.0, 0.0, 1.0, 1.5, 1.0],
  },
  {
    id: "hiphop",
    category: "genres",
    name: "HIP-HOP",
    subtitle: "Deep 808 sub-bass with crisp snare and hi-hat snap",
    bassPercent: 75,
    spatialPercent: 25,
    bandsDb: [6.0, 5.5, 3.5, 1.0, -0.5, 0.5, 2.0, 3.0, 3.5, 2.5],
  },
  {
    id: "edm",
    category: "genres",
    name: "EDM / CLUB",
    subtitle: "Explosive kick drums, shimmering synths and wide stage",
    bassPercent: 80,
    spatialPercent: 50,
    bandsDb: [7.0, 6.0, 3.0, 0.0, -1.5, 0.0, 2.5, 4.5, 6.0, 5.0],
  },
  {
    id: "rock",
    category: "genres",
    name: "ROCK",
    subtitle: "Tighter bass, forward electric guitar grit and drum attack",
    bassPercent: 45,
    spatialPercent: 35,
    bandsDb: [4.0, 3.0, 1.5, 0.0, -1.0, 1.0, 3.5, 4.5, 4.0, 3.0],
  },
  {
    id: "lofi",
    category: "genres",
    name: "LO-FI WARM",
    subtitle: "Softens sharp highs for cozy, warm analog chill listening",
    bassPercent: 40,
    spatialPercent: 30,
    bandsDb: [3.0, 3.5, 2.5, 2.0, 1.5, 0.5, -1.0, -2.5, -4.0, -5.0],
  },
  {
    id: "acoustic",
    category: "genres",
    name: "ACOUSTIC",
    subtitle: "Natural strings, unplugged air and balanced piano warmth",
    bassPercent: 20,
    spatialPercent: 40,
    bandsDb: [1.5, 2.0, 1.5, 0.5, 1.0, 1.5, 2.5, 3.5, 3.5, 2.5],
  },
  {
    id: "flat",
    category: "genres",
    name: "FLAT / STUDIO",
    subtitle: "Zero boost and zero EQ coloration — pure reference audio",
    bassPercent: 0,
    spatialPercent: 0,
    bandsDb: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
  },
];
