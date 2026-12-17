import AppKit
import SwiftUI

enum OsaiColor {
    static let pitchBlack = Color(red: 0, green: 0, blue: 0)
    static let obsidian = Color(red: 0.055, green: 0.055, blue: 0.063)
    static let obsidianCard = Color(red: 0.086, green: 0.086, blue: 0.098)
    static let warmBone = Color(red: 0.945, green: 0.941, blue: 0.933)
    static let vinylCrimson = Color(red: 0.898, green: 0.145, blue: 0.129)
    static let emberGlow = Color(red: 1.0, green: 0.353, blue: 0.122)
    static let inkLight = Color(red: 0.945, green: 0.941, blue: 0.933)
    static let inkDark = Color.black
    static let mutedGrey = Color(red: 0.690, green: 0.682, blue: 0.675)
    static let darkGrey = Color(red: 0.247, green: 0.239, blue: 0.235)
    static let hairlineDark = Color.white.opacity(0.22)
    static let hairlineLight = Color.black.opacity(0.12)
}

@MainActor
final class OsaiViewModel: ObservableObject {
    @Published var isEnabled: Bool = false
    @Published var activePresetIds: Set<String> = ["cinema_imax"]
    @Published var selectedCategory: PresetCategory = .movies
    @Published var boostPercent: Double = 0
    @Published var bassPercent: Double = 45
    @Published var spatialPercent: Double = 40
    @Published var bandsDb: [Double] = SoundPresets.byId("cinema_imax").bandsDb
    @Published var guardEnabled: Bool = true
    @Published var limiterCeilingDb: Double = -1.5
    @Published var outputDeviceName: String = "MAC AUDIO"
    @Published var statusError: String? = nil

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

    var activeMixLabel: String {
        let names = SoundPresets.all.filter { activePresetIds.contains($0.id) }.map(\.name)
        if names.isEmpty { return "CUSTOM CURVE" }
        return names.joined(separator: " + ")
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
        if !isEnabled && value > 0 {
            setEnabled(true)
        } else {
            syncDSP()
        }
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

        // Smart blend of EQ bands
        bandsDb = (0..<10).map { i in
            let vals = presets.map { $0.bandsDb[i] }
            let avg = vals.reduce(0, +) / Double(vals.count)
            let peak = avg >= 0 ? (vals.max() ?? 0) : (vals.min() ?? 0)
            return max(-12, min(12, avg * 0.55 + peak * 0.45))
        }

        // VOLUME-SAFE: changing or mixing modes NEVER increases boostPercent!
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
            OsaiDesktopStudioView(vm: vm)
                .frame(minWidth: 960, idealWidth: 1120, minHeight: 680, idealHeight: 740)
                .preferredColorScheme(.dark)
                .onReceive(NotificationCenter.default.publisher(for: NSApplication.willTerminateNotification)) { _ in
                    vm.shutdown()
                }
        }
        .windowStyle(.hiddenTitleBar)
        .defaultSize(width: 1120, height: 740)

        MenuBarExtra {
            VStack(alignment: .leading, spacing: 8) {
                Text("OSAI AUDIO")
                    .font(.system(size: 11, weight: .bold, design: .monospaced))
                    .foregroundColor(.secondary)
                Text(vm.activeMixLabel)
                    .font(.system(size: 12, weight: .semibold))
                Divider()
                Button(vm.isEnabled ? "Pause Boost (Active +\(Int(vm.boostPercent))%)" : "Enable Boost") {
                    vm.togglePower()
                }
                Button("Cinema IMAX") { vm.togglePresetInMix("cinema_imax") }
                Button("Dialogue Boost") { vm.togglePresetInMix("dialogue_boost") }
                Button("Late Night Movie") { vm.togglePresetInMix("late_night_movie") }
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

struct OsaiDesktopStudioView: View {
    @ObservedObject var vm: OsaiViewModel

    var body: some View {
        ZStack {
            // Full-bleed Auralis crimson ambient noise + grain background (zero pics!)
            AuralisAmbientMacBackground()
                .ignoresSafeArea()

            HStack(spacing: 16) {
            // =========================================================================
            // LEFT SIDEBAR (360pt): AURALIS TYPOGRAPHIC HERO + MASTER GAIN + SOUND GUARD
            // =========================================================================
            VStack(spacing: 14) {
                // 1. PURE TYPOGRAPHIC HERO CARD (ZERO PICS, GLASS OVER AURALIS SHADER)
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("OSAI")
                                .font(.system(size: 38, weight: .semibold))
                                .tracking(-1.8)
                                .foregroundColor(OsaiColor.inkLight)
                            Text(vm.outputDeviceName)
                                .font(.system(size: 10, weight: .medium, design: .monospaced))
                                .foregroundColor(OsaiColor.mutedGrey)
                                .lineLimit(1)
                        }
                        Spacer()
                        Button(action: { vm.togglePower() }) {
                            HStack(spacing: 6) {
                                Text(vm.isEnabled ? "ACTIVE" : "STANDBY")
                                    .font(.system(size: 11, weight: .semibold, design: .monospaced))
                                Text(vm.isEnabled ? "●" : "○")
                                    .font(.system(size: 11))
                            }
                            .foregroundColor(vm.isEnabled ? .white : OsaiColor.inkLight)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 8)
                            .background(vm.isEnabled ? OsaiColor.vinylCrimson : Color.white.opacity(0.08))
                            .overlay(
                                Capsule().stroke(vm.isEnabled ? OsaiColor.vinylCrimson : OsaiColor.hairlineDark, lineWidth: 1)
                            )
                            .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                    }

                    Spacer()

                    Text(vm.activeMixLabel)
                        .font(.system(size: 11, weight: .semibold, design: .monospaced))
                        .foregroundColor(Color(red: 0.937, green: 0.267, blue: 0.267))
                        .lineLimit(2)

                    Spacer().frame(height: 4)

                    Text("Precision sound. Zero volume jumps.")
                        .font(.system(size: 14, weight: .medium))
                        .foregroundColor(OsaiColor.inkLight.opacity(0.85))
                }
                .padding(20)
                .frame(height: 176)
                .background(Color.black.opacity(0.55))
                .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 26, style: .continuous).stroke(Color.white.opacity(0.14), lineWidth: 1))

                if let err = vm.statusError {
                    HStack(spacing: 8) {
                        Text(err)
                            .font(.system(size: 11))
                            .foregroundColor(.white)
                            .lineLimit(3)
                        Spacer()
                        Button("Privacy ↗") {
                            if let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?Privacy_AudioCapture") {
                                NSWorkspace.shared.open(url)
                            }
                        }
                        .buttonStyle(.plain)
                        .font(.system(size: 11, weight: .semibold))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .background(Color.white)
                        .foregroundColor(.black)
                        .clipShape(Capsule())
                    }
                    .padding(12)
                    .background(OsaiColor.vinylCrimson)
                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                }

                // 2. WARM BONE MASTER GAIN + BASS/3D CARD
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        Text("01  GAIN (BOOST)")
                            .font(.system(size: 11, weight: .semibold, design: .monospaced))
                            .foregroundColor(OsaiColor.darkGrey)
                        Spacer()
                        Text(String(format: "+%.1f dB", vm.gainDb))
                            .font(.system(size: 12, weight: .semibold, design: .monospaced))
                            .foregroundColor(OsaiColor.vinylCrimson)
                    }

                    Text("+\(Int(vm.boostPercent))%")
                        .font(.system(size: 48, weight: .medium))
                        .tracking(-2.0)
                        .foregroundColor(OsaiColor.inkDark)

                    Slider(
                        value: Binding(
                            get: { vm.boostPercent },
                            set: { vm.setBoostManual($0) }
                        ),
                        in: 0...200
                    )
                    .tint(OsaiColor.vinylCrimson)

                    HStack(spacing: 5) {
                        ForEach([0.0, 50.0, 75.0, 100.0, 150.0, 200.0], id: \.self) { step in
                            let selected = abs(vm.boostPercent - step) < 4
                            Button("\(Int(step))%") {
                                vm.setBoostManual(step)
                            }
                            .buttonStyle(.plain)
                            .font(.system(size: 10, weight: .semibold, design: .monospaced))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 7)
                            .background(selected ? OsaiColor.inkDark : Color.clear)
                            .foregroundColor(selected ? OsaiColor.warmBone : OsaiColor.inkDark)
                            .overlay(Capsule().stroke(selected ? OsaiColor.inkDark : OsaiColor.hairlineLight, lineWidth: 1))
                            .clipShape(Capsule())
                        }
                    }

                    Divider().overlay(OsaiColor.hairlineLight)

                    DesktopSliderRow(
                        label: "BASS BOOST",
                        value: Binding(get: { vm.bassPercent }, set: { vm.setBassManual($0) })
                    )

                    DesktopSliderRow(
                        label: "3D THEATER SURROUND",
                        value: Binding(get: { vm.spatialPercent }, set: { vm.setSpatialManual($0) })
                    )
                }
                .padding(20)
                .background(OsaiColor.warmBone)
                .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))

                // 3. CLEAR SOUND GUARD CARD (ALWAYS ACCESSIBLE)
                Button {
                    vm.guardEnabled.toggle()
                    vm.syncDSP()
                } label: {
                    HStack(spacing: 12) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text("CLEAR SOUND GUARD")
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(OsaiColor.inkLight)
                            Text("Stops crackling & distortion at loud volumes.")
                                .font(.system(size: 11))
                                .foregroundColor(OsaiColor.mutedGrey)
                        }
                        Spacer()
                        Text(vm.guardEnabled ? "ON ●" : "OFF ○")
                            .font(.system(size: 11, weight: .semibold, design: .monospaced))
                            .foregroundColor(.white)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 7)
                            .background(vm.guardEnabled ? OsaiColor.vinylCrimson : Color.clear)
                            .overlay(Capsule().stroke(vm.guardEnabled ? OsaiColor.vinylCrimson : OsaiColor.darkGrey, lineWidth: 1))
                            .clipShape(Capsule())
                    }
                    .padding(16)
                    .background(OsaiColor.obsidian)
                    .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(OsaiColor.darkGrey, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                }
                .buttonStyle(.plain)

                Spacer(minLength: 0)
            }
            .frame(width: 360)

            // =========================================================================
            // RIGHT WIDESCREEN WORKSPACE: SOUND MODES GRID (TOP) + 10-BAND EQ (BOTTOM)
            // =========================================================================
            VStack(spacing: 14) {
                // 1. SOUND (MODES) MULTI-MODE MIXER CARD
                VStack(alignment: .leading, spacing: 14) {
                    HStack(alignment: .firstTextBaseline) {
                        Text("Sound (Modes)")
                            .font(.system(size: 28, weight: .medium))
                            .tracking(-1.0)
                            .foregroundColor(OsaiColor.inkLight)
                        Spacer()
                        Text("CLICK MULTIPLE MODES TO MIX")
                            .font(.system(size: 10, weight: .medium, design: .monospaced))
                            .foregroundColor(OsaiColor.vinylCrimson)
                    }

                    // Active Mix Bar
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(SoundPresets.all.filter { vm.activePresetIds.contains($0.id) }) { preset in
                                Button {
                                    vm.togglePresetInMix(preset.id)
                                } label: {
                                    Text(vm.activePresetIds.count > 1 ? "\(preset.name) ×" : "\(preset.name) ●")
                                        .font(.system(size: 11, weight: .semibold, design: .monospaced))
                                        .foregroundColor(.white)
                                        .padding(.horizontal, 13)
                                        .padding(.vertical, 6)
                                        .background(OsaiColor.vinylCrimson)
                                        .clipShape(Capsule())
                                }
                                .buttonStyle(.plain)
                            }
                            if vm.activePresetIds.count > 1 {
                                Button("CLEAR MIX ○") {
                                    vm.togglePresetInMix("flat")
                                }
                                .buttonStyle(.plain)
                                .font(.system(size: 11, design: .monospaced))
                                .foregroundColor(OsaiColor.mutedGrey)
                                .padding(.horizontal, 13)
                                .padding(.vertical, 6)
                                .overlay(Capsule().stroke(OsaiColor.hairlineDark, lineWidth: 1))
                            }
                        }
                    }

                    // 4 Category Pill Tabs
                    HStack(spacing: 8) {
                        ForEach(PresetCategory.allCases) { cat in
                            let selected = vm.selectedCategory == cat
                            let activeCount = SoundPresets.byCategory(cat).filter { vm.activePresetIds.contains($0.id) }.count
                            Button {
                                vm.selectedCategory = cat
                            } label: {
                                HStack(spacing: 6) {
                                    Text(cat.number)
                                        .font(.system(size: 10, design: .monospaced))
                                        .foregroundColor(selected ? OsaiColor.vinylCrimson : OsaiColor.mutedGrey)
                                    Text(cat.rawValue)
                                        .font(.system(size: 11, weight: .semibold))
                                    if activeCount > 0 {
                                        Text("\(activeCount)")
                                            .font(.system(size: 10, weight: .bold, design: .monospaced))
                                            .padding(.horizontal, 6)
                                            .padding(.vertical, 2)
                                            .background(OsaiColor.vinylCrimson)
                                            .foregroundColor(.white)
                                            .clipShape(Capsule())
                                    }
                                }
                                .foregroundColor(selected ? OsaiColor.inkDark : OsaiColor.inkLight)
                                .padding(.horizontal, 14)
                                .padding(.vertical, 9)
                                .background(selected ? OsaiColor.warmBone : OsaiColor.obsidianCard)
                                .clipShape(Capsule())
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    // 2-Column Widescreen Grid of Modes
                    let presets = SoundPresets.byCategory(vm.selectedCategory)
                    let columns = [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)]
                    ScrollView(.vertical, showsIndicators: false) {
                        LazyVGrid(columns: columns, spacing: 10) {
                            ForEach(presets) { preset in
                                let isActive = vm.activePresetIds.contains(preset.id)
                                Button {
                                    vm.togglePresetInMix(preset.id)
                                } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        HStack {
                                            Text(preset.name)
                                                .font(.system(size: 13, weight: .semibold))
                                                .foregroundColor(.white)
                                            Spacer()
                                            Text(isActive ? "IN MIX ●" : "+ ADD ○")
                                                .font(.system(size: 10, weight: .medium, design: .monospaced))
                                                .foregroundColor(isActive ? .white : OsaiColor.mutedGrey)
                                        }
                                        Text(preset.subtitle)
                                            .font(.system(size: 11.5))
                                            .foregroundColor(isActive ? Color.white.opacity(0.9) : OsaiColor.mutedGrey)
                                            .lineLimit(2)
                                            .multilineTextAlignment(.leading)
                                        Spacer(minLength: 0)
                                        HStack(spacing: 8) {
                                            Text("GAIN +\(Int(preset.boostPercent))%")
                                            Text("BASS \(Int(preset.bassPercent))%")
                                            Text("3D \(Int(preset.spatialPercent))%")
                                        }
                                        .font(.system(size: 10, design: .monospaced))
                                        .foregroundColor(isActive ? Color.white.opacity(0.85) : OsaiColor.mutedGrey.opacity(0.8))
                                    }
                                    .padding(16)
                                    .frame(maxWidth: .infinity, minHeight: 106, alignment: .topLeading)
                                    .background(isActive ? OsaiColor.vinylCrimson : OsaiColor.obsidianCard)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 22, style: .continuous)
                                            .stroke(isActive ? OsaiColor.vinylCrimson : OsaiColor.darkGrey, lineWidth: 1)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(20)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(OsaiColor.obsidian)
                .overlay(RoundedRectangle(cornerRadius: 26, style: .continuous).stroke(OsaiColor.darkGrey, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))

                // 2. FULL-WIDTH WARM BONE 10-BAND STUDIO EQ CARD (ALL 10 BANDS IN ONE ROW!)
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        Text("Studio (EQ)")
                            .font(.system(size: 24, weight: .medium))
                            .tracking(-0.8)
                            .foregroundColor(OsaiColor.inkDark)
                        Spacer()
                        Text("31HZ — 16KHZ • ±12 dB")
                            .font(.system(size: 10, design: .monospaced))
                            .foregroundColor(OsaiColor.darkGrey)
                        Button {
                            vm.togglePresetInMix("flat")
                        } label: {
                            Text("RESET FLAT ○")
                                .font(.system(size: 10, weight: .semibold, design: .monospaced))
                                .foregroundColor(OsaiColor.inkDark)
                                .padding(.horizontal, 12)
                                .padding(.vertical, 6)
                                .overlay(Capsule().stroke(OsaiColor.inkDark, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }

                    MacFrequencyCurveView(bandsDb: vm.bandsDb)
                        .frame(height: 82)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(OsaiColor.pitchBlack)
                        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))

                    HStack(spacing: 6) {
                        ForEach(0..<10, id: \.self) { idx in
                            VStack(spacing: 6) {
                                Text(String(format: "%+.0f", vm.bandsDb[idx]))
                                    .font(.system(size: 11, weight: .semibold, design: .monospaced))
                                    .foregroundColor(vm.bandsDb[idx] != 0 ? OsaiColor.vinylCrimson : OsaiColor.inkDark)
                                Button("+") { vm.adjustBand(index: idx, delta: 1) }
                                    .buttonStyle(.plain)
                                    .frame(width: 28, height: 28)
                                    .background(OsaiColor.warmBone)
                                    .foregroundColor(OsaiColor.inkDark)
                                    .clipShape(Circle())
                                Button("−") { vm.adjustBand(index: idx, delta: -1) }
                                    .buttonStyle(.plain)
                                    .frame(width: 28, height: 28)
                                    .background(OsaiColor.warmBone)
                                    .foregroundColor(OsaiColor.inkDark)
                                    .clipShape(Circle())
                                Text(SoundPresets.freqLabels[idx])
                                    .font(.system(size: 10, design: .monospaced))
                                    .foregroundColor(OsaiColor.darkGrey)
                            }
                            .padding(.vertical, 8)
                            .frame(maxWidth: .infinity)
                            .background(Color.white)
                            .overlay(RoundedRectangle(cornerRadius: 20).stroke(OsaiColor.hairlineLight, lineWidth: 1))
                            .clipShape(RoundedRectangle(cornerRadius: 20))
                        }
                    }
                }
                .padding(20)
                .background(OsaiColor.warmBone)
                .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .padding(18)
        }
    }
}

struct AuralisAmbientMacBackground: View {
    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate * 0.3
            Canvas { ctx, size in
                ctx.fill(Path(CGRect(origin: .zero, size: size)), with: .color(Color(red: 0.004, green: 0.004, blue: 0.012)))

                let w = size.width
                let h = size.height

                // Layered flowing crimson light waves matching Auralis (#ef4444, #dc2626, #b91c1c)
                let c1 = CGPoint(x: w * (0.28 + 0.16 * sin(t * 0.7)), y: h * (0.32 + 0.14 * cos(t * 0.5)))
                let g1 = Gradient(colors: [Color(red: 0.937, green: 0.267, blue: 0.267).opacity(0.42), .clear])
                ctx.fill(
                    Path(CGRect(origin: .zero, size: size)),
                    with: .radialGradient(g1, center: c1, startRadius: 10, endRadius: max(w, h) * 0.62)
                )

                let c2 = CGPoint(x: w * (0.72 + 0.14 * cos(t * 0.6)), y: h * (0.64 + 0.16 * sin(t * 0.45)))
                let g2 = Gradient(colors: [Color(red: 0.863, green: 0.149, blue: 0.149).opacity(0.36), .clear])
                ctx.fill(
                    Path(CGRect(origin: .zero, size: size)),
                    with: .radialGradient(g2, center: c2, startRadius: 10, endRadius: max(w, h) * 0.58)
                )

                let c3 = CGPoint(x: w * (0.50 + 0.18 * sin(t * 0.35 + 1.2)), y: h * (0.48 + 0.12 * cos(t * 0.4)))
                let g3 = Gradient(colors: [Color(red: 0.725, green: 0.110, blue: 0.110).opacity(0.28), .clear])
                ctx.fill(
                    Path(CGRect(origin: .zero, size: size)),
                    with: .radialGradient(g3, center: c3, startRadius: 10, endRadius: max(w, h) * 0.5)
                )

                // Soft dark vignette around edges
                let vig = Gradient(colors: [.clear, Color.black.opacity(0.68)])
                ctx.fill(
                    Path(CGRect(origin: .zero, size: size)),
                    with: .radialGradient(vig, center: CGPoint(x: w * 0.5, y: h * 0.5), startRadius: min(w, h) * 0.25, endRadius: max(w, h) * 0.85)
                )
            }
        }
    }
}

struct DesktopSliderRow: View {
    let label: String
    @Binding var value: Double

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(label)
                    .font(.system(size: 10.5, weight: .semibold, design: .monospaced))
                    .foregroundColor(OsaiColor.inkDark)
                Spacer()
                Text("\(Int(value))%")
                    .font(.system(size: 11, weight: .semibold, design: .monospaced))
                    .foregroundColor(OsaiColor.vinylCrimson)
            }
            Slider(value: $value, in: 0...100)
                .tint(OsaiColor.vinylCrimson)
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
            ctx.stroke(zeroLine, with: .color(Color.white.opacity(0.18)), lineWidth: 1)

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
            ctx.stroke(curve, with: .color(OsaiColor.warmBone), style: StrokeStyle(lineWidth: 2.5, lineCap: .round))

            for pt in pts {
                let outer = CGRect(x: pt.x - 4.5, y: pt.y - 4.5, width: 9, height: 9)
                ctx.fill(Path(ellipseIn: outer), with: .color(OsaiColor.vinylCrimson))
                let inner = CGRect(x: pt.x - 2, y: pt.y - 2, width: 4, height: 4)
                ctx.fill(Path(ellipseIn: inner), with: .color(.white))
            }
        }
    }
}
