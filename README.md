# OSAI

**Clean, zero-ad Android audio booster, multi-mode sound mixer, and 10-band studio equalizer.**

Designed with an obsidian vinyl & crimson editorial scroll experience — zero ads, zero trackers, 100% offline.

---

## Download APK

Grab the latest signed Android APK directly from **[GitHub Releases](https://github.com/Speedyzyzz/osai/releases/latest)**:

1. Download **`Osai-v1.0.0.apk`** on your Android phone (Android 9.0 / API 28+).
2. Open the downloaded file and allow *"Install from this source"* if prompted.
3. Open **Osai**, enable **Boost**, and tune your sound across **Phone Speakers, Bluetooth, Car Audio, or Wired USB-C / 3.5mm Earphones**.

---

## Features

* **Clean Volume Boost (`0% – +200%` / `+18.0 dB`)**: Uses Android's native `LoudnessEnhancer` + `DynamicsProcessing` DSP so quiet wired USB-C earphones (including Apple EarPods on Android) and speakers sound loud and full.
* **Clear Sound Guard**: Built-in fast `1 ms` distortion limiter that catches loud spikes before `0 dB` to stop crackling and buzzing at high volume.
* **Multi-Mode Mixing**: Layer **2 or more sound modes together** (e.g., `EARPODS TUNE + DEEP BASS + 3D SPATIAL`) with smooth **80ms cosine gain/EQ ramping** — zero clicks or pops when switching.
* **17 Curated Sound Modes in 4 Categories**:
  * **01 Everyday & Clarity:** *EarPods Tune, Crystal Clear, Treble Boost, Vocal / Podcast, Night Mode*
  * **02 Bass & Immersion:** *Deep Bass, Sub-Bass Max, 3D Spatial, Cinema*
  * **03 Activity & Environment:** *Gym / Workout, Car Audio*
  * **04 Music Genres:** *Hip-Hop, EDM / Club, Rock, Lo-Fi Warm, Acoustic, Flat / Studio*
* **10-Band Studio Equalizer (`31Hz – 16kHz`)**: Live smooth frequency-response curve with `±12 dB` precision controls.
* **Quick Settings Tile & Auto USB-C**: Toggle Osai straight from your notification shade or auto-activate when plugging in wired earphones.
* **100% Private & Offline**: No `INTERNET` permission, no ads, no analytics SDKs.

---

## Build From Source

Requires JDK 17 and Android SDK (API 34):

```bash
./gradlew assembleDebug
```

## License

MIT
