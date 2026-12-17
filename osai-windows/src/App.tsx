import { useEffect, useMemo, useState } from "react";
import { ShieldCheck, Sliders, Volume2, Waves, RotateCcw, ExternalLink } from "lucide-react";
import Auralis from "@/components/ui/auralis";
import { ParticleButton } from "@/components/ui/particle-button";
import {
  CATEGORIES,
  FREQ_LABELS,
  PresetCategory,
  SOUND_PRESETS,
} from "@/data/presets";
import { cn } from "@/lib/utils";

interface AudioBackendStatus {
  engine: string;
  apoInstalled: boolean;
  outputDevice: string;
}

async function syncBackend(payload: {
  enabled: boolean;
  boostPercent: number;
  bassPercent: number;
  spatialPercent: number;
  bandsDb: number[];
  guardEnabled: boolean;
}) {
  try {
    const { invoke } = await import("@tauri-apps/api/core");
    await invoke("apply_dsp", { params: payload });
  } catch {
    // Running in browser preview mode
  }
}

export default function App() {
  const [enabled, setEnabled] = useState(false);
  const [activeIds, setActiveIds] = useState<string[]>(["cinema_imax"]);
  const [category, setCategory] = useState<PresetCategory | "faq">("movies");
  const [expandedFaqId, setExpandedFaqId] = useState<string | null>("overhead");
  const [boostPercent, setBoostPercent] = useState(0); // Safe 0% default — never blasts headphones!
  const [bassPercent, setBassPercent] = useState(65);
  const [spatialPercent, setSpatialPercent] = useState(75);
  const [bandsDb, setBandsDb] = useState<number[]>(SOUND_PRESETS[0].bandsDb);
  const [guardEnabled, setGuardEnabled] = useState(true);
  const [status, setStatus] = useState<AudioBackendStatus>({
    engine: "WINDOWS AUDIO ENGINE",
    apoInstalled: false,
    outputDevice: "WINDOWS SYSTEM AUDIO",
  });

  useEffect(() => {
    (async () => {
      try {
        const { invoke } = await import("@tauri-apps/api/core");
        const info = await invoke<AudioBackendStatus>("get_audio_status");
        setStatus(info);
      } catch {
        // Preview fallback
      }
    })();
  }, []);

  useEffect(() => {
    syncBackend({
      enabled,
      boostPercent,
      bassPercent,
      spatialPercent,
      bandsDb,
      guardEnabled,
    });
  }, [enabled, boostPercent, bassPercent, spatialPercent, bandsDb, guardEnabled]);

  const activePresets = useMemo(
    () => SOUND_PRESETS.filter((p) => activeIds.includes(p.id)),
    [activeIds],
  );

  const activeMixLabel = useMemo(() => {
    if (activePresets.length === 0) return "CUSTOM CURVE";
    return activePresets.map((p) => p.name).join(" + ");
  }, [activePresets]);

  const gainDb = ((boostPercent / 200) * 18).toFixed(1);

  const togglePreset = (presetId: string) => {
    let nextIds: string[];
    if (presetId === "flat") {
      nextIds = ["flat"];
    } else {
      const cleaned = activeIds.filter((id) => id !== "flat");
      if (cleaned.includes(presetId)) {
        nextIds = cleaned.length > 1 ? cleaned.filter((id) => id !== presetId) : cleaned;
      } else {
        nextIds = [...cleaned, presetId];
      }
    }

    setActiveIds(nextIds);
    const chosen = SOUND_PRESETS.filter((p) => nextIds.includes(p.id));
    if (chosen.length === 0) return;

    const blendedBands = Array.from({ length: 10 }, (_, idx) => {
      const vals = chosen.map((p) => p.bandsDb[idx]);
      const avg = vals.reduce((a, b) => a + b, 0) / vals.length;
      const peak = avg >= 0 ? Math.max(...vals) : Math.min(...vals);
      return Number(Math.max(-12, Math.min(12, avg * 0.55 + peak * 0.45)).toFixed(1));
    });

    // VOLUME-SAFE: NEVER increase boostPercent when switching or mixing modes!
    if (presetId === "flat") {
      setBoostPercent(0);
    }
    setBandsDb(blendedBands);
    setBassPercent(Math.max(...chosen.map((p) => p.bassPercent)));
    setSpatialPercent(Math.max(...chosen.map((p) => p.spatialPercent)));
    if (presetId !== "flat") setEnabled(true);
  };

  const adjustBand = (idx: number, delta: number) => {
    setActiveIds([]);
    setBandsDb((prev) =>
      prev.map((v, i) => (i === idx ? Math.max(-12, Math.min(12, v + delta)) : v)),
    );
    setEnabled(true);
  };

  const curvePath = useMemo(() => {
    const w = 640;
    const h = 92;
    const mid = h / 2;
    const step = w / (bandsDb.length - 1);
    const pts = bandsDb.map((db, i) => ({
      x: i * step,
      y: mid - (Math.max(-12, Math.min(12, db)) / 12) * (h * 0.42),
    }));
    let d = `M ${pts[0].x} ${pts[0].y}`;
    for (let i = 0; i < pts.length - 1; i++) {
      const cx = (pts[i].x + pts[i + 1].x) / 2;
      d += ` C ${cx} ${pts[i].y}, ${cx} ${pts[i + 1].y}, ${pts[i + 1].x} ${pts[i + 1].y}`;
    }
    return { d, pts, w, h, mid };
  }, [bandsDb]);

  return (
    <div className="relative h-screen w-screen overflow-hidden bg-[#010103] text-[#F1F0EE]">
      {/* Exact WebGL Auralis Ambient Crimson Shader Background — Zero Photos/Pics */}
      <div className="pointer-events-none fixed inset-0 z-0">
        <Auralis height="100vh" speed={0.3} grain={0.6} />
      </div>

      {/* Widescreen Desktop Studio Grid */}
      <div className="relative z-10 grid h-full w-full grid-cols-[360px_1fr] gap-4 p-5">
        {/* LEFT SIDEBAR: PURE TYPOGRAPHIC HERO + GAIN + GUARD */}
        <div className="flex flex-col gap-3.5 overflow-y-auto pr-1">
          {/* Typographic Hero Card */}
          <div className="flex flex-col justify-between rounded-[26px] border border-white/15 bg-black/55 p-5 backdrop-blur-xl">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h1 className="text-4xl font-semibold tracking-[-0.05em] text-[#F1F0EE]">
                  OSAI
                </h1>
                <p className="mt-1 font-mono text-[10px] uppercase tracking-widest text-[#b0aeac]">
                  {status.outputDevice}
                </p>
              </div>
              <ParticleButton
                variant="outline"
                onClick={() => setEnabled((e) => !e)}
                className={cn(
                  "rounded-full border px-4 py-2 font-mono text-[11px] font-semibold tracking-wider",
                  enabled
                    ? "border-[#E63B24] bg-[#E63B24] text-white hover:bg-[#dc2626]"
                    : "border-white/25 bg-white/5 text-[#F1F0EE] hover:bg-white/10",
                )}
              >
                {enabled ? "ACTIVE" : "ENABLE"}
              </ParticleButton>
            </div>

            <div className="mt-6">
              <p className="truncate font-mono text-[11px] font-semibold tracking-wide text-[#ef4444]">
                {activeMixLabel}
              </p>
              <p className="mt-1 text-sm font-medium text-white/80">
                Precision sound. Zero volume jumps.
              </p>
            </div>
          </div>

          {/* Warm Bone Gain & DSP Card */}
          <div className="rounded-[26px] bg-[#F1F0EE] p-5 text-black">
            <div className="flex items-center justify-between font-mono text-[11px] font-semibold tracking-wider text-black/60">
              <span className="flex items-center gap-1.5">
                <Volume2 className="h-3.5 w-3.5" /> 01 GAIN (MANUAL)
              </span>
              <span className="text-[#dc2626]">+{gainDb} dB</span>
            </div>

            <div className="mt-2 flex items-baseline gap-2">
              <span className="text-5xl font-semibold tracking-[-0.04em]">
                +{boostPercent}%
              </span>
            </div>

            <input
              type="range"
              min={0}
              max={200}
              value={boostPercent}
              onChange={(e) => {
                const v = Number(e.target.value);
                setBoostPercent(v);
                if (v > 0) setEnabled(true);
              }}
              className="mt-3 w-full bg-black/15"
            />

            <div className="mt-3 grid grid-cols-6 gap-1.5">
              {[0, 50, 75, 100, 150, 200].map((step) => {
                const sel = Math.abs(boostPercent - step) < 4;
                return (
                  <ParticleButton
                    key={step}
                    variant="ghost"
                    size="sm"
                    onClick={() => {
                      setBoostPercent(step);
                      if (step > 0) setEnabled(true);
                    }}
                    className={cn(
                      "rounded-full border py-1.5 font-mono text-[10px] font-semibold",
                      sel
                        ? "border-black bg-black text-[#F1F0EE] hover:bg-black"
                        : "border-black/15 bg-transparent text-black hover:border-black/40 hover:bg-black/5",
                    )}
                  >
                    {step}%
                  </ParticleButton>
                );
              })}
            </div>

            <div className="my-4 h-px bg-black/10" />

            <div className="space-y-3">
              <div>
                <div className="flex justify-between font-mono text-[10px] font-semibold tracking-wider">
                  <span className="text-black/70">BASS BOOST</span>
                  <span className="text-[#dc2626]">{bassPercent}%</span>
                </div>
                <input
                  type="range"
                  min={0}
                  max={100}
                  value={bassPercent}
                  onChange={(e) => {
                    setBassPercent(Number(e.target.value));
                    setEnabled(true);
                  }}
                  className="mt-1.5 w-full bg-black/15"
                />
              </div>

              <div>
                <div className="flex justify-between font-mono text-[10px] font-semibold tracking-wider">
                  <span className="text-black/70">3D THEATER SURROUND</span>
                  <span className="text-[#dc2626]">{spatialPercent}%</span>
                </div>
                <input
                  type="range"
                  min={0}
                  max={100}
                  value={spatialPercent}
                  onChange={(e) => {
                    setSpatialPercent(Number(e.target.value));
                    setEnabled(true);
                  }}
                  className="mt-1.5 w-full bg-black/15"
                />
              </div>
            </div>
          </div>

          {/* Clear Sound Guard Card */}
          <ParticleButton
            variant="outline"
            onClick={() => setGuardEnabled((g) => !g)}
            className="flex h-auto w-full items-center justify-between gap-3 rounded-[24px] border border-white/15 bg-black/60 p-4 text-left backdrop-blur-xl hover:border-white/30"
          >
            <div>
              <div className="flex items-center gap-1.5 text-xs font-semibold tracking-wide text-[#F1F0EE]">
                <ShieldCheck className="h-4 w-4 text-[#E63B24]" />
                CLEAR SOUND GUARD
              </div>
              <p className="mt-1 whitespace-normal text-[11px] font-normal text-[#b0aeac]">
                Stops crackling & distortion at loud volumes.
              </p>
            </div>
            <span
              className={cn(
                "shrink-0 rounded-full border px-3 py-1 font-mono text-[10px] font-semibold",
                guardEnabled
                  ? "border-[#E63B24] bg-[#E63B24] text-white"
                  : "border-white/20 text-white/60",
              )}
            >
              {guardEnabled ? "ON" : "OFF"}
            </span>
          </ParticleButton>

          {/* Windows Equalizer APO Driver Status */}
          <div className="rounded-[22px] border border-white/10 bg-black/45 px-4 py-3 backdrop-blur-xl">
            <div className="flex items-center justify-between">
              <span className="font-mono text-[10px] tracking-wider text-[#b0aeac]">
                {status.apoInstalled ? "SYSTEM-WIDE APO ACTIVE ●" : "WINDOWS DSP READY"}
              </span>
              {!status.apoInstalled && (
                <a
                  href="https://sourceforge.net/projects/equalizerapo/"
                  target="_blank"
                  rel="noreferrer"
                  className="flex items-center gap-1 font-mono text-[10px] text-[#ef4444] hover:underline"
                >
                  Equalizer APO <ExternalLink className="h-3 w-3" />
                </a>
              )}
            </div>
          </div>
        </div>

        {/* RIGHT WIDESCREEN WORKSPACE: SOUND MODES + 10-BAND STUDIO EQ */}
        <div className="flex flex-col gap-4 overflow-hidden">
          {/* Multi-Mode Mixer Card */}
          <div className="flex min-h-0 flex-1 flex-col rounded-[26px] border border-white/15 bg-black/60 p-5 backdrop-blur-xl">
            <div className="flex items-baseline justify-between">
              <div className="flex items-center gap-2.5">
                <Waves className="h-5 w-5 text-[#ef4444]" />
                <h2 className="text-2xl font-medium tracking-[-0.03em] text-[#F1F0EE]">
                  Sound (Modes)
                </h2>
              </div>
              <span className="font-mono text-[10px] tracking-widest text-[#ef4444]">
                MIX 2+ MODES • VOLUME STAYS SAFE
              </span>
            </div>

            {/* Active Mix Pills */}
            <div className="mt-3 flex flex-wrap items-center gap-2">
              {activePresets.map((p) => (
                <button
                  key={p.id}
                  onClick={() => togglePreset(p.id)}
                  className="rounded-full bg-[#ef4444] px-3.5 py-1 font-mono text-[11px] font-semibold text-white transition hover:bg-[#dc2626]"
                >
                  {activePresets.length > 1 ? `${p.name} ×` : `${p.name} ●`}
                </button>
              ))}
              {activePresets.length > 1 && (
                <button
                  onClick={() => togglePreset("flat")}
                  className="rounded-full border border-white/25 px-3.5 py-1 font-mono text-[11px] text-[#b0aeac] hover:border-white/50 hover:text-white"
                >
                  CLEAR MIX ○
                </button>
              )}
            </div>

            {/* 4 Category Tabs + FAQ Guide Tab */}
            <div className="mt-4 flex flex-wrap gap-2">
              {CATEGORIES.map((cat) => {
                const selected = category === cat.id;
                const activeCount = SOUND_PRESETS.filter(
                  (p) => p.category === cat.id && activeIds.includes(p.id),
                ).length;
                return (
                  <button
                    key={cat.id}
                    onClick={() => setCategory(cat.id)}
                    className={cn(
                      "flex items-center gap-2 rounded-full px-4 py-2 text-[11px] font-semibold tracking-wider transition",
                      selected
                        ? "bg-[#F1F0EE] text-black"
                        : "border border-white/10 bg-white/5 text-[#F1F0EE] hover:bg-white/10",
                    )}
                  >
                    <span className={cn("font-mono text-[10px]", selected ? "text-[#dc2626]" : "text-white/50")}>
                      {cat.number}
                    </span>
                    {cat.label}
                    {activeCount > 0 && (
                      <span className="rounded-full bg-[#ef4444] px-1.5 py-0.5 font-mono text-[9px] text-white">
                        {activeCount}
                      </span>
                    )}
                  </button>
                );
              })}
              <button
                onClick={() => setCategory("faq")}
                className={cn(
                  "flex items-center gap-2 rounded-full px-4 py-2 text-[11px] font-semibold tracking-wider transition",
                  category === "faq"
                    ? "bg-[#ef4444] text-white"
                    : "border border-white/10 bg-white/5 text-[#F1F0EE] hover:bg-white/10",
                )}
              >
                <span className="font-mono text-[10px]">05</span>
                FAQ & GUIDE
              </button>
            </div>

            {category === "faq" ? (
              <div className="mt-4 flex-1 space-y-2.5 overflow-y-auto pr-1">
                {[
                  {
                    id: "overhead",
                    tag: "01 · OVERHEAD",
                    q: "How do I sound best with Over-Ear / Overhead Headphones?",
                    a: "Over-ear headphones already have large drivers. Mix CRYSTAL CLEAR + 3D THEATER SURROUND for music or CINEMA IMAX for movies. Keep Manual Gain gentle (0–40%) and Bass 40–65% so low-end stays tight, with Clear Sound Guard ON.",
                  },
                  {
                    id: "wired",
                    tag: "02 · WIRED EARPHONES",
                    q: "How do I sound best with Wired Earphones (Apple USB-C EarPods / IEMs)?",
                    a: "Use EARPODS TUNE solo for daily listening, or mix EARPODS TUNE + DEEP BASS for gym/commute. Raise Manual Gain smoothly to 50–100% until full, and keep Clear Sound Guard ON so highs never get sharp.",
                  },
                  {
                    id: "mixes",
                    tag: "03 · BEST MIXES",
                    q: "Which Mode Mixes sound best (and what should I avoid)?",
                    a: "Stick to 2–3 complementary modes: Movies = CINEMA IMAX + DIALOGUE BOOST; Wired Earbuds = EARPODS TUNE + DEEP BASS; Overhead = CRYSTAL CLEAR + 3D THEATER SURROUND; Bathroom = SHOWER solo (3D 0%). Avoid stacking 5+ opposite modes — opposite EQ curves average out and flatten the sound.",
                  },
                  {
                    id: "shower",
                    tag: "04 · BATHROOM / SPEAKER",
                    q: "Why use SHOWER mode in the bathroom?",
                    a: "Tiled bathrooms amplify muddy 125–250 Hz reflections while running water masks 1K–4K Hz vocals. SHOWER cuts tile boominess, rolls off 31 Hz so small speakers don't rattle, lifts vocals cleanly through water, and turns 3D off.",
                  },
                  {
                    id: "guard",
                    tag: "05 · SAFETY & VOLUME",
                    q: "What is Clear Sound Guard & why doesn't volume jump?",
                    a: "Clear Sound Guard watches loud peaks in real time so audio never crackles or distorts. Switching or mixing modes never touches your Manual Gain slider so your headphones never get a sudden loud spike.",
                  },
                ].map((item) => {
                  const open = expandedFaqId === item.id;
                  return (
                    <button
                      key={item.id}
                      onClick={() => setExpandedFaqId(open ? null : item.id)}
                      className={cn(
                        "w-full rounded-[18px] border p-4 text-left transition",
                        open
                          ? "border-[#ef4444]/60 bg-white/10"
                          : "border-white/10 bg-white/[0.04] hover:border-white/25",
                      )}
                    >
                      <div className="flex items-center justify-between gap-3">
                        <div>
                          <span className="font-mono text-[10px] font-semibold tracking-wider text-[#ef4444]">
                            {item.tag}
                          </span>
                          <p className="mt-0.5 text-sm font-semibold text-[#F1F0EE]">
                            {item.q}
                          </p>
                        </div>
                        <span className="font-mono text-lg text-[#ef4444]">
                          {open ? "−" : "+"}
                        </span>
                      </div>
                      {open && (
                        <p className="mt-2.5 text-xs leading-relaxed text-[#d4d1cc]">
                          {item.a}
                        </p>
                      )}
                    </button>
                  );
                })}
              </div>
            ) : (
            /* 2-Column Mode Cards Grid */
            <div className="mt-4 grid flex-1 grid-cols-2 gap-2.5 overflow-y-auto pr-1">
              {SOUND_PRESETS.filter((p) => p.category === category).map((preset) => {
                const isActive = activeIds.includes(preset.id);
                return (
                  <button
                    key={preset.id}
                    onClick={() => togglePreset(preset.id)}
                    className={cn(
                      "flex flex-col justify-between rounded-[22px] border p-4 text-left transition",
                      isActive
                        ? "border-[#ef4444] bg-[#dc2626]/90 text-white"
                        : "border-white/10 bg-white/[0.04] text-[#F1F0EE] hover:border-white/25 hover:bg-white/[0.08]",
                    )}
                  >
                    <div>
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-semibold tracking-wide">
                          {preset.name}
                        </span>
                        <span className="font-mono text-[10px] opacity-85">
                          {isActive ? "IN MIX ●" : "+ ADD ○"}
                        </span>
                      </div>
                      <p className={cn("mt-1.5 text-xs leading-relaxed", isActive ? "text-white/90" : "text-[#b0aeac]")}>
                        {preset.subtitle}
                      </p>
                    </div>
                    <div className="mt-3 flex gap-3 font-mono text-[10px] opacity-80">
                      <span>BASS {preset.bassPercent}%</span>
                      <span>3D {preset.spatialPercent}%</span>
                    </div>
                  </button>
                );
              })}
            </div>
            )}
          </div>

          {/* 10-Band Studio EQ Card */}
          <div className="rounded-[26px] bg-[#F1F0EE] p-5 text-black">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Sliders className="h-4 w-4 text-[#dc2626]" />
                <h2 className="text-xl font-medium tracking-[-0.03em]">
                  Studio (EQ)
                </h2>
              </div>
              <div className="flex items-center gap-3">
                <span className="font-mono text-[10px] text-black/60">
                  31HZ — 16KHZ • ±12 dB
                </span>
                <ParticleButton
                  variant="ghost"
                  size="sm"
                  onClick={() => togglePreset("flat")}
                  className="flex items-center gap-1.5 rounded-full border border-black px-3 py-1 font-mono text-[10px] font-semibold text-black hover:bg-black hover:text-[#F1F0EE]"
                >
                  <RotateCcw className="h-3 w-3" /> RESET FLAT
                </ParticleButton>
              </div>
            </div>

            {/* Live Frequency Curve */}
            <div className="mt-3 overflow-hidden rounded-[18px] bg-[#010103] px-4 py-2">
              <svg
                viewBox={`0 0 ${curvePath.w} ${curvePath.h}`}
                className="h-[74px] w-full"
                preserveAspectRatio="none"
              >
                <line
                  x1={0}
                  y1={curvePath.mid}
                  x2={curvePath.w}
                  y2={curvePath.mid}
                  stroke="rgba(255,255,255,0.18)"
                  strokeWidth={1}
                />
                <path
                  d={curvePath.d}
                  fill="none"
                  stroke="#F1F0EE"
                  strokeWidth={2.5}
                  strokeLinecap="round"
                />
                {curvePath.pts.map((pt, i) => (
                  <g key={i}>
                    <circle cx={pt.x} cy={pt.y} r={4.5} fill="#ef4444" />
                    <circle cx={pt.x} cy={pt.y} r={2} fill="#ffffff" />
                  </g>
                ))}
              </svg>
            </div>

            {/* 10 Frequency Bands in 1 Clean Row */}
            <div className="mt-3 grid grid-cols-10 gap-1.5">
              {bandsDb.map((db, idx) => (
                <div
                  key={idx}
                  className="flex flex-col items-center gap-1.5 rounded-[18px] border border-black/10 bg-white py-2"
                >
                  <span
                    className={cn(
                      "font-mono text-[10px] font-semibold",
                      db !== 0 ? "text-[#dc2626]" : "text-black",
                    )}
                  >
                    {db > 0 ? `+${Math.round(db)}` : Math.round(db)}
                  </span>
                  <button
                    onClick={() => adjustBand(idx, 1)}
                    className="flex h-6 w-6 items-center justify-center rounded-full bg-[#F1F0EE] text-xs font-semibold hover:bg-black hover:text-white"
                  >
                    +
                  </button>
                  <button
                    onClick={() => adjustBand(idx, -1)}
                    className="flex h-6 w-6 items-center justify-center rounded-full bg-[#F1F0EE] text-xs font-semibold hover:bg-black hover:text-white"
                  >
                    −
                  </button>
                  <span className="font-mono text-[9px] text-black/60">
                    {FREQ_LABELS[idx]}
                  </span>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
