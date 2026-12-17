import AppKit
import SwiftUI

/// Monumental Editorial Palette (inspired by monument.tv × Auralis crimson grain)
enum MonumentColor {
    static let pitchBlack = Color(red: 0.027, green: 0.027, blue: 0.027)       // #070707
    static let oxblood = Color(red: 0.322, green: 0.008, blue: 0.008)          // #520202
    static let crimsonRail = Color(red: 0.620, green: 0.043, blue: 0.063)      // #9E0B10
    static let vermilion = Color(red: 0.902, green: 0.231, blue: 0.141)        // #E63B24
    static let cream = Color(red: 0.918, green: 0.882, blue: 0.808)            // #EAE1CE
    static let muted = Color(red: 0.560, green: 0.530, blue: 0.490)            // #8F877D
    static let contourLine = Color.white.opacity(0.065)
    static let hairline = Color(red: 0.918, green: 0.882, blue: 0.808).opacity(0.18)
}

enum MonumentSection: String, CaseIterable, Identifiable {
    case modes = "MODES"
    case gain = "GAIN & DSP"
    case eq = "STUDIO EQ"
    case guardAudio = "SOUND GUARD"
    case faq = "FAQ"

    var id: String { rawValue }
}

struct OsaiFaqItem: Identifiable {
    let id: String
    let tag: String
    let question: String
    let answer: String
    let quickMixLabel: String?
    let quickMixIds: [String]?
}

enum OsaiFaqs {
    static let all: [OsaiFaqItem] = [
        OsaiFaqItem(
            id: "overhead",
            tag: "01 · OVERHEAD",
            question: "How do I sound best with Over-Ear / Overhead Headphones?",
            answer: "Over-ear headphones already have large drivers and a natural soundstage. Start with CRYSTAL CLEAR + 3D THEATER SURROUND for music or CINEMA IMAX for movies. Keep Manual Gain gentle (0–40%) and Bass around 40–65% so the low-end stays tight instead of boomy, and leave Clear Sound Guard ON.",
            quickMixLabel: "TRY OVERHEAD MIX",
            quickMixIds: ["crystal_clear", "theater_3d"]
        ),
        OsaiFaqItem(
            id: "wired",
            tag: "02 · WIRED EARPHONES",
            question: "How do I sound best with Wired Earphones (Apple USB-C EarPods / IEMs)?",
            answer: "Wired earbuds — especially Apple USB-C EarPods — often have quiet DAC output and leak sub-bass. Use EARPODS TUNE solo for everyday listening, or mix EARPODS TUNE + DEEP BASS for gym and commute. Raise Manual Gain smoothly to 50–100% until it feels full, and keep Clear Sound Guard ON so highs never get sharp.",
            quickMixLabel: "TRY EARPODS + BASS",
            quickMixIds: ["earpods", "deep_bass"]
        ),
        OsaiFaqItem(
            id: "mixes",
            tag: "03 · BEST MIXES",
            question: "Which Mode Mixes sound best (and what should I avoid)?",
            answer: "The sweet spot is 2–3 complementary modes:\n• Movies & Series: CINEMA IMAX + DIALOGUE BOOST (deep theater bass + crisp voices)\n• Late Night Viewing: LATE NIGHT MOVIE + DIALOGUE BOOST\n• Wired Earbuds / Gym: EARPODS TUNE + DEEP BASS\n• Overhead Headphones: CRYSTAL CLEAR + 3D THEATER SURROUND\n• Avoid stacking 5+ opposite modes (like SUB-BASS MAX + LO-FI WARM + TREBLE BOOST) — opposite curves average each other out and flatten the sound.",
            quickMixLabel: "TRY MOVIE MIX",
            quickMixIds: ["cinema_imax", "dialogue_boost"]
        ),
        OsaiFaqItem(
            id: "shower",
            tag: "04 · BATHROOM / SPEAKER",
            question: "Best setup for listening on speakers in the Shower / Bathroom?",
            answer: "Tiled bathrooms amplify muddy 125–250 Hz reflections while running water masks 1K–4K Hz vocals. Use SHOWER mode solo: it cuts tile boominess, rolls off 31 Hz so small speakers don't rattle, lifts vocals cleanly through running water, and sets 3D Surround to 0% so the room doesn't sound hollow.",
            quickMixLabel: "TRY SHOWER MODE",
            quickMixIds: ["shower"]
        ),
        OsaiFaqItem(
            id: "guard",
            tag: "05 · SAFETY & VOLUME",
            question: "What is Clear Sound Guard & why doesn't volume jump when I switch modes?",
            answer: "Clear Sound Guard watches every loud peak in real time so your music and movies stay loud, warm, and crisp without crackling or distortion. Switching or mixing modes NEVER touches your Manual Gain slider — so you can explore any mode on headphones without a sudden loud spike or headache.",
            quickMixLabel: nil,
            quickMixIds: nil
        )
    ]
}

@MainActor
final class OsaiViewModel: ObservableObject {
    @Published var isEnabled: Bool = false
    @Published var activeSection: MonumentSection = .modes
    @Published var activePresetIds: Set<String> = ["cinema_imax"]
    @Published var selectedCategory: PresetCategory = .movies
    @Published var boostPercent: Double = 0 // Volume-safe 0% default!
    @Published var bassPercent: Double = 45
    @Published var spatialPercent: Double = 40
    @Published var bandsDb: [Double] = SoundPresets.byId("cinema_imax").bandsDb
    @Published var guardEnabled: Bool = true
    @Published var limiterCeilingDb: Double = -1.5
    @Published var outputDeviceName: String = "MAC AUDIO"
    @Published var statusError: String? = nil
    @Published var expandedFaqId: String? = "overhead"

    private var engine: Any?

    init() {
        if #available(macOS 14.2, *) {
            let tap = CoreAudioTapEngine()
            outputDeviceName = tap.currentOutputDeviceName().uppercased()
            tap.onOutputDeviceChanged = { [weak self] name in
                Task { @MainActor in
                    self?.outputDeviceName = name.uppercased()
                }
            }
            tap.onError = { [weak self] msg in
                Task { @MainActor in
                    self?.statusError = msg
                    self?.isEnabled = false
                }
            }
            engine = tap
            syncDSP()
        } else {
            statusError = "System-wide audio tap requires macOS 14.2 or newer."
        }
    }

    var activePresets: [SoundPreset] {
        SoundPresets.all.filter { activePresetIds.contains($0.id) }
    }

    var activeMixLabel: String {
        let names = activePresets.map(\.name)
        if names.isEmpty { return "CUSTOM CURVE" }
        return names.joined(separator: " + ")
    }

    var activeSubtitle: String {
        let presets = SoundPresets.all.filter { activePresetIds.contains($0.id) }
        if presets.isEmpty {
            return "Custom 10-band studio frequency curve sculpted to your ears."
        }
        if presets.count == 1 {
            return presets[0].subtitle
        }
        return "Blending \(presets.count) sound profiles seamlessly — your headphone volume stays locked."
    }

    var gainDb: Double {
        (boostPercent / 200.0) * 18.0
    }

    func togglePower() {
        setEnabled(!isEnabled)
    }

    func setEnabled(_ enable: Bool) {
        statusError = nil
        guard #available(macOS 14.2, *), let tap = engine as? CoreAudioTapEngine else {
            statusError = "Requires macOS 14.2 or newer."
            return
        }
        if enable {
            isEnabled = true
            syncDSP()
            if !tap.start() {
                isEnabled = false
            }
        } else {
            isEnabled = false
            syncDSP()
            tap.stop()
        }
    }

    func setBoostManual(_ value: Double) {
        boostPercent = value
        if !isEnabled && value > 0 { setEnabled(true) } else { syncDSP() }
    }

    func setBassManual(_ value: Double) {
        bassPercent = value
        if !isEnabled { setEnabled(true) } else { syncDSP() }
    }

    func setSpatialManual(_ value: Double) {
        spatialPercent = value
        if !isEnabled { setEnabled(true) } else { syncDSP() }
    }

    func togglePresetInMix(_ presetId: String) {
        var nextSet = activePresetIds
        if presetId == "flat" {
            nextSet = ["flat"]
        } else {
            nextSet.remove("flat")
            if nextSet.contains(presetId) {
                if nextSet.count > 1 {
                    nextSet.remove(presetId)
                }
            } else {
                nextSet.insert(presetId)
            }
        }

        activePresetIds = nextSet
        let presets = nextSet.map { SoundPresets.byId($0) }
        guard !presets.isEmpty else { return }

        bandsDb = (0..<10).map { i in
            let vals = presets.map { $0.bandsDb[i] }
            let avg = vals.reduce(0, +) / Double(vals.count)
            let peak = avg >= 0 ? (vals.max() ?? 0) : (vals.min() ?? 0)
            return max(-12, min(12, avg * 0.55 + peak * 0.45))
        }

        // VOLUME-SAFE: changing/mixing modes NEVER jumps boostPercent!
        if presetId == "flat" {
            boostPercent = 0
        }
        bassPercent = presets.map(\.bassPercent).max() ?? 0
        spatialPercent = presets.map(\.spatialPercent).max() ?? 0
        limiterCeilingDb = presets.map(\.limiterCeilingDb).min() ?? -1.5

        if !isEnabled && presetId != "flat" {
            setEnabled(true)
        } else {
            syncDSP()
        }
    }

    func applyQuickMix(_ ids: [String]) {
        let nextSet = Set(ids)
        guard !nextSet.isEmpty else { return }
        activePresetIds = nextSet
        let presets = nextSet.map { SoundPresets.byId($0) }

        bandsDb = (0..<10).map { i in
            let vals = presets.map { $0.bandsDb[i] }
            let avg = vals.reduce(0, +) / Double(vals.count)
            let peak = avg >= 0 ? (vals.max() ?? 0) : (vals.min() ?? 0)
            return max(-12, min(12, avg * 0.55 + peak * 0.45))
        }
        // VOLUME-SAFE: never jump boostPercent
        bassPercent = presets.map(\.bassPercent).max() ?? 0
        spatialPercent = presets.map(\.spatialPercent).max() ?? 0
        limiterCeilingDb = presets.map(\.limiterCeilingDb).min() ?? -1.5

        if !isEnabled {
            setEnabled(true)
        } else {
            syncDSP()
        }
    }

    func adjustBand(index: Int, delta: Double) {
        guard index >= 0 && index < 10 else { return }
        bandsDb[index] = max(-12, min(12, bandsDb[index] + delta))
        if !isEnabled { setEnabled(true) } else { syncDSP() }
    }

    func syncDSP() {
        if #available(macOS 14.2, *), let tap = engine as? CoreAudioTapEngine {
            tap.dsp.updateParams(
                enabled: isEnabled,
                boostPercent: boostPercent,
                bassPercent: bassPercent,
                spatialPercent: spatialPercent,
                bandsDb: bandsDb,
                guardEnabled: guardEnabled,
                limiterCeilingDb: limiterCeilingDb
            )
        }
    }

    func shutdown() {
        if #available(macOS 14.2, *), let tap = engine as? CoreAudioTapEngine {
            tap.stop()
        }
    }
}

@main
struct OsaiMacApp: App {
    @StateObject private var vm = OsaiViewModel()

    var body: some Scene {
        WindowGroup("OSAI") {
            MonumentOsaiView(vm: vm)
                .frame(minWidth: 980, idealWidth: 1160, minHeight: 660, idealHeight: 740)
                .preferredColorScheme(.dark)
                .onReceive(NotificationCenter.default.publisher(for: NSApplication.willTerminateNotification)) { _ in
                    vm.shutdown()
                }
        }
        .windowStyle(.hiddenTitleBar)
        .defaultSize(width: 1160, height: 740)

        MenuBarExtra {
            VStack(alignment: .leading, spacing: 8) {
                Text("OSAI AUDIO")
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundColor(.secondary)
                Text(vm.activeMixLabel)
                    .font(.system(size: 12, weight: .semibold))
                Divider()
                Button(vm.isEnabled ? "Pause Osai (Active)" : "Enable Osai") {
                    vm.togglePower()
                }
                Button("Cinema IMAX") { vm.togglePresetInMix("cinema_imax") }
                Button("Dialogue Boost") { vm.togglePresetInMix("dialogue_boost") }
                Button("Late Night Movie") { vm.togglePresetInMix("late_night_movie") }
                Button("Shower") { vm.togglePresetInMix("shower") }
                Divider()
                Button("Open Osai Studio") {
                    NSApp.activate(ignoringOtherApps: true)
                    NSApp.windows.first?.makeKeyAndOrderFront(nil)
                }
                Button("Quit Osai") {
                    vm.shutdown()
                    NSApp.terminate(nil)
                }
            }
            .padding(8)
        } label: {
            HStack(spacing: 4) {
                Image(systemName: vm.isEnabled ? "waveform.circle.fill" : "waveform.circle")
                Text("OSAI")
            }
        }
    }
}

/// Angled topographic chevron contour lines from monument.tv
struct MonumentContourLines: View {
    var body: some View {
        Canvas { ctx, size in
            let cols = 22
            let spacing = size.width / CGFloat(cols)
            for i in -2...(cols + 2) {
                let baseX = CGFloat(i) * spacing
                var path = Path()
                path.move(to: CGPoint(x: baseX - 24, y: 0))
                path.addLine(to: CGPoint(x: baseX + 26, y: size.height * 0.44))
                path.addLine(to: CGPoint(x: baseX - 18, y: size.height * 0.78))
                path.addLine(to: CGPoint(x: baseX + 14, y: size.height))
                ctx.stroke(path, with: .color(MonumentColor.contourLine), lineWidth: 1)
            }
        }
        .allowsHitTesting(false)
    }
}

struct MonumentOsaiView: View {
    @ObservedObject var vm: OsaiViewModel

    var body: some View {
        ZStack {
            // 1. Live Native Metal GPU Auralis Shader (snoise + crimson light + film grain)
            AuralisMetalBackground(speed: 0.3, grain: 0.6)
                .allowsHitTesting(false)
                .ignoresSafeArea()

            // 2. Subtle Monument Angled Contour Lines
            MonumentContourLines()
                .ignoresSafeArea()

            // 3. MONUMENTAL EDITORIAL SHELL: MAIN STAGE + SUBTLE RIGHT VERTICAL META
            HStack(spacing: 0) {
                // =====================================================================
                // MAIN EDITORIAL STAGE (MONUMENTAL TYPOGRAPHY + INTERACTIVE STUDIO)
                // =====================================================================
                VStack(alignment: .leading, spacing: 0) {
                    // TOP EDITORIAL HEADER SPLIT (Monument Frame 1 Composition)
                    HStack(alignment: .top, spacing: 32) {
                        // Left: Giant Stacked Monumental Wordmark + Live Status
                        VStack(alignment: .leading, spacing: 6) {
                            Text("OSAI")
                                .font(.system(size: 92, weight: .black))
                                .tracking(-4.5)
                                .foregroundColor(MonumentColor.cream)
                                .lineLimit(1)
                                .padding(.top, -10)

                            HStack(spacing: 14) {
                                Button(action: { vm.togglePower() }) {
                                    HStack(spacing: 8) {
                                        Circle()
                                            .fill(vm.isEnabled ? MonumentColor.vermilion : MonumentColor.muted)
                                            .frame(width: 8, height: 8)
                                        Text(vm.isEnabled ? "ACTIVE" : "STANDBY — CLICK TO ENABLE")
                                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                                            .tracking(1.0)
                                            .foregroundColor(vm.isEnabled ? MonumentColor.cream : MonumentColor.muted)
                                    }
                                    .padding(.vertical, 4)
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)

                                Text("·")
                                    .foregroundColor(MonumentColor.muted)

                                Text("GAIN +\(Int(vm.boostPercent))% (\(String(format: "+%.1f", vm.gainDb)) dB)")
                                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                                    .foregroundColor(MonumentColor.vermilion)
                            }
                        }

                        Spacer()

                        // Right: Monument Explore Navigation Columns (Exact Frame 1 Layout!)
                        HStack(alignment: .top, spacing: 44) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text("Explore")
                                    .font(.system(size: 11, weight: .regular))
                                    .foregroundColor(MonumentColor.muted)
                                    .padding(.bottom, 4)

                                ForEach(MonumentSection.allCases) { sec in
                                    let isSelected = vm.activeSection == sec
                                    Button {
                                        withAnimation(.easeInOut(duration: 0.18)) {
                                            vm.activeSection = sec
                                        }
                                    } label: {
                                        Text(sec.rawValue)
                                            .font(.system(size: 20, weight: .black))
                                            .tracking(-0.6)
                                            .foregroundColor(isSelected ? MonumentColor.cream : MonumentColor.muted.opacity(0.65))
                                            .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }

                            VStack(alignment: .leading, spacing: 4) {
                                Text("Categories")
                                    .font(.system(size: 11, weight: .regular))
                                    .foregroundColor(MonumentColor.muted)
                                    .padding(.bottom, 4)

                                ForEach(PresetCategory.allCases) { cat in
                                    let isSelected = vm.selectedCategory == cat && vm.activeSection == .modes
                                    let activeCount = SoundPresets.byCategory(cat).filter { vm.activePresetIds.contains($0.id) }.count
                                    Button {
                                        withAnimation(.easeInOut(duration: 0.18)) {
                                            vm.selectedCategory = cat
                                            vm.activeSection = .modes
                                        }
                                    } label: {
                                        HStack(spacing: 6) {
                                            Text(cat.rawValue)
                                                .font(.system(size: 16, weight: .black))
                                                .tracking(-0.4)
                                                .foregroundColor(isSelected ? MonumentColor.vermilion : MonumentColor.cream.opacity(0.75))
                                            if activeCount > 0 {
                                                Text("(\(activeCount))")
                                                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                                                    .foregroundColor(MonumentColor.vermilion)
                                            }
                                        }
                                        .contentShape(Rectangle())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                        .padding(.top, 10)
                    }

                    if let err = vm.statusError {
                        HStack(spacing: 12) {
                            Text(err)
                                .font(.system(size: 12, weight: .medium))
                                .foregroundColor(MonumentColor.cream)
                            Spacer()
                            Button {
                                if let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_AudioCapture") {
                                    NSWorkspace.shared.open(url)
                                }
                            } label: {
                                Text("OPEN PRIVACY SETTINGS →")
                                    .font(.system(size: 11, weight: .black, design: .monospaced))
                                    .foregroundColor(MonumentColor.pitchBlack)
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 7)
                                    .background(MonumentColor.cream)
                                    .clipShape(Capsule())
                                    .contentShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(MonumentColor.vermilion.opacity(0.92))
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .padding(.top, 14)
                    }

                    Rectangle()
                        .fill(MonumentColor.hairline)
                        .frame(height: 1)
                        .padding(.vertical, 22)

                    // =================================================================
                    // DYNAMIC CENTER STAGE (NO BOXY CARDS — PURE EDITORIAL LAYOUT)
                    // =================================================================
                    Group {
                        switch vm.activeSection {
                        case .modes:
                            MonumentModesStage(vm: vm)
                        case .gain:
                            MonumentGainStage(vm: vm)
                        case .eq:
                            MonumentEqStage(vm: vm)
                        case .guardAudio:
                            MonumentGuardStage(vm: vm)
                        case .faq:
                            MonumentFaqStage(vm: vm)
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)

                    // =================================================================
                    // BOTTOM ENGINE & MIX DOCK (UTILIZES LOWER STAGE SPACE CLEANLY)
                    // =================================================================
                    HStack(spacing: 14) {
                        // Primary Engine Power Control (replaces removed left crimson rail)
                        Button(action: { vm.togglePower() }) {
                            HStack(spacing: 10) {
                                Circle()
                                    .fill(vm.isEnabled ? MonumentColor.cream : MonumentColor.vermilion)
                                    .frame(width: 9, height: 9)
                                Text(vm.isEnabled ? "ACTIVE" : "ENABLE")
                                    .font(.system(size: 11, weight: .black, design: .monospaced))
                                    .tracking(1.0)
                            }
                            .foregroundColor(MonumentColor.cream)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 12)
                            .background(vm.isEnabled ? MonumentColor.vermilion : Color.black.opacity(0.55))
                            .overlay(
                                Capsule()
                                    .stroke(vm.isEnabled ? MonumentColor.vermilion : MonumentColor.hairline, lineWidth: 1)
                            )
                            .clipShape(Capsule())
                            .contentShape(Capsule())
                        }
                        .buttonStyle(.plain)

                        // Interactive Active Mix Chips (no truncation, 1-click remove)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                if vm.activePresets.isEmpty {
                                    Text("CUSTOM CURVE")
                                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                                        .foregroundColor(MonumentColor.cream)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .background(Color.white.opacity(0.08))
                                        .clipShape(Capsule())
                                } else {
                                    ForEach(vm.activePresets) { preset in
                                        Button {
                                            if vm.activePresetIds.count > 1 {
                                                vm.togglePresetInMix(preset.id)
                                            }
                                        } label: {
                                            HStack(spacing: 6) {
                                                Text(preset.name)
                                                    .font(.system(size: 11, weight: .black, design: .monospaced))
                                                if vm.activePresetIds.count > 1 {
                                                    Text("×")
                                                        .font(.system(size: 12, weight: .bold))
                                                        .foregroundColor(MonumentColor.vermilion)
                                                }
                                            }
                                            .foregroundColor(MonumentColor.cream)
                                            .padding(.horizontal, 12)
                                            .padding(.vertical, 8)
                                            .background(Color.black.opacity(0.55))
                                            .overlay(Capsule().stroke(MonumentColor.hairline, lineWidth: 1))
                                            .clipShape(Capsule())
                                            .contentShape(Capsule())
                                        }
                                        .buttonStyle(.plain)
                                        .help(vm.activePresetIds.count > 1 ? "Click to remove from mix" : "Active sound mode")
                                    }
                                }

                                if vm.activePresetIds.count > 1 {
                                    Button {
                                        vm.togglePresetInMix("flat")
                                    } label: {
                                        Text("CLEAR")
                                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                                            .foregroundColor(MonumentColor.muted)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 8)
                                            .contentShape(Capsule())
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }

                        // Quick Live Telemetry & One-Tap Controls
                        HStack(spacing: 8) {
                            Button {
                                withAnimation(.easeInOut(duration: 0.18)) { vm.activeSection = .gain }
                            } label: {
                                HStack(spacing: 10) {
                                    Text("GAIN +\(Int(vm.boostPercent))%")
                                        .foregroundColor(MonumentColor.vermilion)
                                    Text("BASS \(Int(vm.bassPercent))%")
                                        .foregroundColor(MonumentColor.cream.opacity(0.85))
                                    Text("3D \(Int(vm.spatialPercent))%")
                                        .foregroundColor(MonumentColor.cream.opacity(0.85))
                                }
                                .font(.system(size: 10.5, weight: .bold, design: .monospaced))
                                .padding(.horizontal, 14)
                                .padding(.vertical, 10)
                                .background(Color.black.opacity(0.5))
                                .overlay(Capsule().stroke(MonumentColor.hairline, lineWidth: 1))
                                .clipShape(Capsule())
                                .contentShape(Capsule())
                            }
                            .buttonStyle(.plain)

                            Button {
                                vm.guardEnabled.toggle()
                                vm.syncDSP()
                            } label: {
                                Text(vm.guardEnabled ? "GUARD ON ●" : "GUARD OFF ○")
                                    .font(.system(size: 10.5, weight: .bold, design: .monospaced))
                                    .foregroundColor(vm.guardEnabled ? MonumentColor.pitchBlack : MonumentColor.muted)
                                    .padding(.horizontal, 14)
                                    .padding(.vertical, 10)
                                    .background(vm.guardEnabled ? MonumentColor.cream : Color.black.opacity(0.5))
                                    .overlay(Capsule().stroke(vm.guardEnabled ? MonumentColor.cream : MonumentColor.hairline, lineWidth: 1))
                                    .clipShape(Capsule())
                                    .contentShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 12)
                    .background(Color.black.opacity(0.45))
                    .overlay(
                        RoundedRectangle(cornerRadius: 22, style: .continuous)
                            .stroke(MonumentColor.hairline, lineWidth: 1)
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                    .padding(.top, 14)

                    // =================================================================
                    // BOTTOM EDITORIAL FOOTER (Monument Serif Caption + Device Tag)
                    // =================================================================
                    Rectangle()
                        .fill(MonumentColor.hairline)
                        .frame(height: 1)
                        .padding(.top, 14)
                        .padding(.bottom, 12)

                    HStack(alignment: .center, spacing: 24) {
                        Text(vm.activeSubtitle)
                            .font(.system(size: 15, weight: .regular, design: .serif))
                            .foregroundColor(MonumentColor.vermilion)
                            .lineLimit(1)

                        Spacer()

                        Text(vm.outputDeviceName)
                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                            .tracking(1.1)
                            .foregroundColor(MonumentColor.muted)
                    }
                }
                .padding(.horizontal, 36)
                .padding(.vertical, 26)
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                // =====================================================================
                // RIGHT VERTICAL METADATA STRIP (Exact Monument Frame 4 & 7 Detail)
                // =====================================================================
                VStack {
                    Text(vm.outputDeviceName)
                        .font(.system(size: 9.5, weight: .medium, design: .monospaced))
                        .foregroundColor(MonumentColor.cream.opacity(0.65))
                        .fixedSize()
                        .rotationEffect(.degrees(-90))
                        .frame(width: 24, height: 150)
                        .padding(.top, 28)

                    Spacer()

                    Text("Zero volume jumps")
                        .font(.system(size: 10, weight: .regular, design: .serif))
                        .foregroundColor(MonumentColor.cream.opacity(0.6))
                        .fixedSize()
                        .rotationEffect(.degrees(-90))
                        .frame(width: 24, height: 130)
                        .padding(.bottom, 22)
                }
                .frame(width: 34)
            }
        }
    }
}

// =============================================================================
// STAGE 1: MONUMENTAL SOUND MODES (MULTI-MODE MIXER — ZERO VOLUME JUMP)
// =============================================================================
struct MonumentModesStage: View {
    @ObservedObject var vm: OsaiViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            HStack(alignment: .firstTextBaseline) {
                Text(vm.selectedCategory.rawValue)
                    .font(.system(size: 38, weight: .black))
                    .tracking(-1.4)
                    .foregroundColor(MonumentColor.vermilion)

                Spacer()

                if vm.activePresetIds.count > 1 {
                    Button {
                        vm.togglePresetInMix("flat")
                    } label: {
                        Text("CLEAR MIX ×")
                            .font(.system(size: 11, weight: .bold, design: .monospaced))
                            .foregroundColor(MonumentColor.cream)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 6)
                            .overlay(Capsule().stroke(MonumentColor.hairline, lineWidth: 1))
                            .contentShape(Capsule())
                    }
                    .buttonStyle(.plain)
                } else {
                    Text("CLICK MULTIPLE TO MIX")
                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                        .tracking(1.2)
                        .foregroundColor(MonumentColor.muted)
                }
            }

            let presets = SoundPresets.byCategory(vm.selectedCategory)
            let cols = [GridItem(.flexible(), spacing: 18), GridItem(.flexible(), spacing: 18)]

            ScrollView(.vertical, showsIndicators: false) {
                LazyVGrid(columns: cols, spacing: 14) {
                    ForEach(presets) { preset in
                        let isActive = vm.activePresetIds.contains(preset.id)
                        Button {
                            vm.togglePresetInMix(preset.id)
                        } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                HStack(alignment: .center) {
                                    Text(preset.name)
                                        .font(.system(size: 20, weight: .black))
                                        .tracking(-0.5)
                                        .foregroundColor(isActive ? MonumentColor.pitchBlack : MonumentColor.cream)
                                    Spacer()
                                    Text(isActive ? "IN MIX ●" : "+ ADD")
                                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                                        .foregroundColor(isActive ? MonumentColor.pitchBlack : MonumentColor.vermilion)
                                }

                                Text(preset.subtitle)
                                    .font(.system(size: 13, weight: .regular, design: .serif))
                                    .foregroundColor(isActive ? MonumentColor.pitchBlack.opacity(0.85) : MonumentColor.cream.opacity(0.68))
                                    .lineLimit(2)
                                    .multilineTextAlignment(.leading)

                                Spacer(minLength: 0)

                                HStack(spacing: 14) {
                                    Text("BASS \(Int(preset.bassPercent))%")
                                    Text("3D \(Int(preset.spatialPercent))%")
                                }
                                .font(.system(size: 10, weight: .bold, design: .monospaced))
                                .foregroundColor(isActive ? MonumentColor.pitchBlack.opacity(0.75) : MonumentColor.muted)
                            }
                            .padding(20)
                            .frame(maxWidth: .infinity, minHeight: 118, alignment: .topLeading)
                            .background(isActive ? MonumentColor.vermilion : Color.black.opacity(0.45))
                            .overlay(
                                RoundedRectangle(cornerRadius: 20, style: .continuous)
                                    .stroke(isActive ? MonumentColor.vermilion : MonumentColor.hairline, lineWidth: 1)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                            .contentShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }
}

// =============================================================================
// STAGE 2: GAIN & DSP (MANUAL HEADPHONE-SAFE GAIN + BASS + 3D)
// =============================================================================
struct MonumentGainStage: View {
    @ObservedObject var vm: OsaiViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 24) {
            HStack(alignment: .lastTextBaseline, spacing: 18) {
                Text("+\(Int(vm.boostPercent))%")
                    .font(.system(size: 86, weight: .black))
                    .tracking(-4.0)
                    .foregroundColor(MonumentColor.cream)
                Text(String(format: "+%.1f dB MANUAL GAIN", vm.gainDb))
                    .font(.system(size: 14, weight: .bold, design: .monospaced))
                    .foregroundColor(MonumentColor.vermilion)
            }

            Slider(
                value: Binding(get: { vm.boostPercent }, set: { vm.setBoostManual($0) }),
                in: 0...200
            )
            .tint(MonumentColor.vermilion)

            HStack(spacing: 10) {
                ForEach([0.0, 25.0, 50.0, 75.0, 100.0, 150.0, 200.0], id: \.self) { step in
                    let sel = abs(vm.boostPercent - step) < 4
                    Button {
                        vm.setBoostManual(step)
                    } label: {
                        Text("\(Int(step))%")
                            .font(.system(size: 12, weight: .black, design: .monospaced))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 11)
                            .background(sel ? MonumentColor.cream : Color.black.opacity(0.4))
                            .foregroundColor(sel ? MonumentColor.pitchBlack : MonumentColor.cream)
                            .overlay(Capsule().stroke(sel ? MonumentColor.cream : MonumentColor.hairline, lineWidth: 1))
                            .clipShape(Capsule())
                            .contentShape(Capsule())
                    }
                    .buttonStyle(.plain)
                }
            }

            HStack(spacing: 32) {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text("BASS BOOST")
                            .font(.system(size: 12, weight: .black, design: .monospaced))
                            .foregroundColor(MonumentColor.cream)
                        Spacer()
                        Text("\(Int(vm.bassPercent))%")
                            .font(.system(size: 13, weight: .bold, design: .monospaced))
                            .foregroundColor(MonumentColor.vermilion)
                    }
                    Slider(value: Binding(get: { vm.bassPercent }, set: { vm.setBassManual($0) }), in: 0...100)
                        .tint(MonumentColor.vermilion)
                }

                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text("3D THEATER SURROUND")
                            .font(.system(size: 12, weight: .black, design: .monospaced))
                            .foregroundColor(MonumentColor.cream)
                        Spacer()
                        Text("\(Int(vm.spatialPercent))%")
                            .font(.system(size: 13, weight: .bold, design: .monospaced))
                            .foregroundColor(MonumentColor.vermilion)
                    }
                    Slider(value: Binding(get: { vm.spatialPercent }, set: { vm.setSpatialManual($0) }), in: 0...100)
                        .tint(MonumentColor.vermilion)
                }
            }
            .padding(.top, 8)
        }
    }
}

// =============================================================================
// STAGE 3: 10-BAND STUDIO EQ
// =============================================================================
struct MonumentEqStage: View {
    @ObservedObject var vm: OsaiViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            HStack {
                Text("10-BAND STUDIO EQ")
                    .font(.system(size: 32, weight: .black))
                    .tracking(-1.0)
                    .foregroundColor(MonumentColor.vermilion)
                Spacer()
                Button {
                    vm.togglePresetInMix("flat")
                } label: {
                    Text("RESET FLAT ○")
                        .font(.system(size: 11, weight: .bold, design: .monospaced))
                        .foregroundColor(MonumentColor.cream)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 8)
                        .overlay(Capsule().stroke(MonumentColor.cream, lineWidth: 1))
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
            }

            MacFrequencyCurveView(bandsDb: vm.bandsDb)
                .frame(height: 110)
                .padding(.horizontal, 18)
                .padding(.vertical, 14)
                .background(Color.black.opacity(0.55))
                .overlay(RoundedRectangle(cornerRadius: 20).stroke(MonumentColor.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 20))

            HStack(spacing: 8) {
                ForEach(0..<10, id: \.self) { idx in
                    VStack(spacing: 8) {
                        Text(String(format: "%+.0f", vm.bandsDb[idx]))
                            .font(.system(size: 12, weight: .bold, design: .monospaced))
                            .foregroundColor(vm.bandsDb[idx] != 0 ? MonumentColor.vermilion : MonumentColor.cream)
                        Button {
                            vm.adjustBand(index: idx, delta: 1)
                        } label: {
                            Text("+")
                                .font(.system(size: 15, weight: .bold, design: .monospaced))
                                .frame(width: 34, height: 34)
                                .background(Color.white.opacity(0.1))
                                .foregroundColor(MonumentColor.cream)
                                .clipShape(Circle())
                                .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        Button {
                            vm.adjustBand(index: idx, delta: -1)
                        } label: {
                            Text("−")
                                .font(.system(size: 15, weight: .bold, design: .monospaced))
                                .frame(width: 34, height: 34)
                                .background(Color.white.opacity(0.1))
                                .foregroundColor(MonumentColor.cream)
                                .clipShape(Circle())
                                .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        Text(SoundPresets.freqLabels[idx])
                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                            .foregroundColor(MonumentColor.muted)
                    }
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity)
                    .background(Color.black.opacity(0.45))
                    .overlay(RoundedRectangle(cornerRadius: 20).stroke(MonumentColor.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 20))
                }
            }
        }
    }
}

// =============================================================================
// STAGE 4: CLEAR SOUND GUARD
// =============================================================================
struct MonumentGuardStage: View {
    @ObservedObject var vm: OsaiViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 22) {
            Text("KEEP THE AUDIO\nCLEAN.")
                .font(.system(size: 52, weight: .black))
                .tracking(-2.0)
                .foregroundColor(MonumentColor.vermilion)

            Text("Clear Sound Guard watches every peak in real time so your movies and music stay loud, warm, and crisp — never harsh or crackling.")
                .font(.system(size: 18, weight: .regular, design: .serif))
                .foregroundColor(MonumentColor.cream.opacity(0.85))
                .frame(maxWidth: 620, alignment: .leading)

            Button {
                vm.guardEnabled.toggle()
                vm.syncDSP()
            } label: {
                HStack(spacing: 14) {
                    Text(vm.guardEnabled ? "CLEAR SOUND GUARD IS ON" : "CLEAR SOUND GUARD IS OFF")
                        .font(.system(size: 13, weight: .black, design: .monospaced))
                    Text(vm.guardEnabled ? "●" : "○")
                }
                .foregroundColor(vm.guardEnabled ? MonumentColor.pitchBlack : MonumentColor.cream)
                .padding(.horizontal, 24)
                .padding(.vertical, 14)
                .background(vm.guardEnabled ? MonumentColor.cream : Color.clear)
                .overlay(Capsule().stroke(MonumentColor.cream, lineWidth: 1.5))
                .clipShape(Capsule())
                .contentShape(Capsule())
            }
            .buttonStyle(.plain)
        }
    }
}

// =============================================================================
// STAGE 5: FAQ & SOUND GUIDE (HEADPHONES, WIRED EARBUDS, BEST MIXES, SHOWER)
// =============================================================================
struct MonumentFaqStage: View {
    @ObservedObject var vm: OsaiViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .firstTextBaseline) {
                Text("SOUND GUIDE & FAQ")
                    .font(.system(size: 36, weight: .black))
                    .tracking(-1.2)
                    .foregroundColor(MonumentColor.vermilion)
                Spacer()
                Text("OVERHEAD · WIRED · MIXES · SHOWER")
                    .font(.system(size: 10, weight: .bold, design: .monospaced))
                    .tracking(1.2)
                    .foregroundColor(MonumentColor.muted)
            }

            ScrollView(.vertical, showsIndicators: false) {
                VStack(spacing: 10) {
                    ForEach(OsaiFaqs.all) { item in
                        let isOpen = vm.expandedFaqId == item.id
                        VStack(alignment: .leading, spacing: 10) {
                            Button {
                                withAnimation(.easeInOut(duration: 0.18)) {
                                    vm.expandedFaqId = isOpen ? nil : item.id
                                }
                            } label: {
                                HStack(alignment: .center, spacing: 12) {
                                    Text(item.tag)
                                        .font(.system(size: 10, weight: .bold, design: .monospaced))
                                        .foregroundColor(MonumentColor.vermilion)
                                        .frame(width: 150, alignment: .leading)
                                    Text(item.question)
                                        .font(.system(size: 16, weight: .black))
                                        .tracking(-0.3)
                                        .foregroundColor(MonumentColor.cream)
                                        .multilineTextAlignment(.leading)
                                    Spacer()
                                    Text(isOpen ? "−" : "+")
                                        .font(.system(size: 18, weight: .bold, design: .monospaced))
                                        .foregroundColor(isOpen ? MonumentColor.vermilion : MonumentColor.muted)
                                }
                                .contentShape(Rectangle())
                            }
                            .buttonStyle(.plain)

                            if isOpen {
                                Text(item.answer)
                                    .font(.system(size: 14, weight: .regular, design: .serif))
                                    .foregroundColor(MonumentColor.cream.opacity(0.84))
                                    .lineSpacing(4)
                                    .padding(.leading, 162)

                                if let label = item.quickMixLabel, let ids = item.quickMixIds {
                                    Button {
                                        vm.applyQuickMix(ids)
                                    } label: {
                                        Text(label + " →")
                                            .font(.system(size: 10.5, weight: .black, design: .monospaced))
                                            .foregroundColor(MonumentColor.pitchBlack)
                                            .padding(.horizontal, 16)
                                            .padding(.vertical, 8)
                                            .background(MonumentColor.cream)
                                            .clipShape(Capsule())
                                            .contentShape(Capsule())
                                    }
                                    .buttonStyle(.plain)
                                    .padding(.leading, 162)
                                    .padding(.top, 2)
                                }
                            }
                        }
                        .padding(.horizontal, 18)
                        .padding(.vertical, 14)
                        .background(isOpen ? Color.black.opacity(0.62) : Color.black.opacity(0.42))
                        .overlay(
                            RoundedRectangle(cornerRadius: 18, style: .continuous)
                                .stroke(isOpen ? MonumentColor.vermilion.opacity(0.65) : MonumentColor.hairline, lineWidth: 1)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                    }
                }
            }
        }
    }
}

struct MacFrequencyCurveView: View {
    let bandsDb: [Double]

    var body: some View {
        Canvas { ctx, size in
            let midY = size.height / 2
            var zeroLine = Path()
            zeroLine.move(to: CGPoint(x: 0, y: midY))
            zeroLine.addLine(to: CGPoint(x: size.width, y: midY))
            ctx.stroke(zeroLine, with: .color(MonumentColor.hairline), lineWidth: 1)

            guard bandsDb.count >= 2 else { return }
            let stepX = size.width / CGFloat(bandsDb.count - 1)
            let pts: [CGPoint] = bandsDb.enumerated().map { i, db in
                let norm = max(-12, min(12, db)) / 12.0
                return CGPoint(x: CGFloat(i) * stepX, y: midY - CGFloat(norm) * (size.height * 0.42))
            }

            var curve = Path()
            curve.move(to: pts[0])
            for i in 0..<(pts.count - 1) {
                let p0 = pts[i]
                let p1 = pts[i + 1]
                let cx = (p0.x + p1.x) / 2
                curve.addCurve(to: p1, control1: CGPoint(x: cx, y: p0.y), control2: CGPoint(x: cx, y: p1.y))
            }
            ctx.stroke(curve, with: .color(MonumentColor.cream), style: StrokeStyle(lineWidth: 2.8, lineCap: .round))

            for pt in pts {
                let outer = CGRect(x: pt.x - 5, y: pt.y - 5, width: 10, height: 10)
                ctx.fill(Path(ellipseIn: outer), with: .color(MonumentColor.vermilion))
                let inner = CGRect(x: pt.x - 2, y: pt.y - 2, width: 4, height: 4)
                ctx.fill(Path(ellipseIn: inner), with: .color(MonumentColor.cream))
            }
        }
    }
}
