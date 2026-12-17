#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use serde::{Deserialize, Serialize};
use std::fs;
use std::path::PathBuf;

const FREQ_HZ: [u32; 10] = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];

#[derive(Debug, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
struct DspParams {
    enabled: bool,
    boost_percent: f64,
    bass_percent: f64,
    spatial_percent: f64,
    bands_db: Vec<f64>,
    guard_enabled: bool,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
struct AudioBackendStatus {
    engine: String,
    apo_installed: bool,
    output_device: String,
}

fn apo_config_dir() -> PathBuf {
    PathBuf::from(r"C:\Program Files\EqualizerAPO\config")
}

fn ensure_apo_include(dir: &PathBuf) {
    let main_cfg = dir.join("config.txt");
    if let Ok(contents) = fs::read_to_string(&main_cfg) {
        if !contents.contains("osai_dsp.txt") {
            let updated = format!("{}\nInclude: osai_dsp.txt\n", contents.trim_end());
            let _ = fs::write(&main_cfg, updated);
        }
    }
}

#[tauri::command]
fn get_audio_status() -> AudioBackendStatus {
    let dir = apo_config_dir();
    let apo_installed = dir.exists();
    if apo_installed {
        ensure_apo_include(&dir);
    }
    AudioBackendStatus {
        engine: if apo_installed {
            "WINDOWS EQUALIZER APO (0MS)".to_string()
        } else {
            "WINDOWS STUDIO AUDIO".to_string()
        },
        apo_installed,
        output_device: "WINDOWS SYSTEM AUDIO".to_string(),
    }
}

#[tauri::command]
fn apply_dsp(params: DspParams) -> Result<(), String> {
    let dir = apo_config_dir();
    if dir.exists() {
        ensure_apo_include(&dir);
        let osai_cfg = dir.join("osai_dsp.txt");
        if !params.enabled {
            let _ = fs::write(&osai_cfg, "# Osai Standby\nPreamp: 0 dB\n");
            return Ok(());
        }

        // Convert 0..200% boost to 0..+18.0 dB clean preamp (with Clear Sound Guard headroom cap)
        let raw_gain_db = (params.boost_percent / 200.0) * 18.0;
        let safe_gain_db = if params.guard_enabled {
            raw_gain_db.min(14.0)
        } else {
            raw_gain_db
        };

        // Synthesize zero-loss Bass Boost into 31/62/125Hz bands
        let bass_factor = (params.bass_percent / 100.0).clamp(0.0, 1.0);
        let mut points = Vec::with_capacity(10);
        for (i, freq) in FREQ_HZ.iter().enumerate() {
            let base = params.bands_db.get(i).copied().unwrap_or(0.0);
            let extra = match i {
                0 => bass_factor * 8.0,
                1 => bass_factor * 6.5,
                2 => bass_factor * 3.5,
                _ => 0.0,
            };
            let total = (base + extra).clamp(-12.0, 15.0);
            points.push(format!("{} {:.1}", freq, total));
        }

        // Stereo widening matrix when 3D Theater Surround is active
        let width_line = if params.spatial_percent > 5.0 {
            let cross = (params.spatial_percent / 100.0) * 0.28;
            format!(
                "Copy: L={:.2}*L+-{:.2}*R R={:.2}*R+-{:.2}*L\n",
                1.0 + cross,
                cross,
                1.0 + cross,
                cross
            )
        } else {
            String::new()
        };

        let content = format!(
            "# Auto-generated live by Osai for Windows\nPreamp: {:.1} dB\nGraphicEQ: {}\n{}",
            safe_gain_db,
            points.join("; "),
            width_line
        );
        let _ = fs::write(&osai_cfg, content);
    }
    Ok(())
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![get_audio_status, apply_dsp])
        .run(tauri::generate_context!())
        .expect("error while running Osai for Windows");
}
