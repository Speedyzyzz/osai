import CoreAudio
import AudioToolbox
import Foundation

/// Native macOS 14.2+ system-wide audio tap using Apple Core Audio Process Taps.
/// Zero third-party drivers, zero kernel extensions, <10ms latency for movie lip-sync.
@available(macOS 14.2, *)
final class CoreAudioTapEngine {

    let dsp = DSPProcessor()

    private var tapObjectID: AudioObjectID = kAudioObjectUnknown
    private var aggregateDeviceID: AudioObjectID = kAudioObjectUnknown
    private var ioProcID: AudioDeviceIOProcID?
    private var isRunning = false
    private var defaultDeviceListenerBlock: AudioObjectPropertyListenerBlock?

    var onOutputDeviceChanged: ((String) -> Void)?
    var onError: ((String) -> Void)?

    init() {
        installDefaultOutputListener()
    }

    deinit {
        stop()
        removeDefaultOutputListener()
    }

    func currentOutputDeviceName() -> String {
        guard let devID = getDefaultOutputDeviceID() else { return "MAC AUDIO" }
        return getStringProperty(objectID: devID, selector: kAudioObjectPropertyName) ?? "MAC AUDIO"
    }

    func start() -> Bool {
        if isRunning { return true }

        guard let outputID = getDefaultOutputDeviceID(),
              let outputUID = getStringProperty(objectID: outputID, selector: kAudioDevicePropertyDeviceUID) else {
            onError?("No default audio output device found.")
            return false
        }

        let sampleRate = getSampleRate(deviceID: outputID)
        dsp.updateSampleRate(sampleRate)

        // Exclude our own process to prevent feedback
        var excludeList: [AudioObjectID] = []
        if let selfProc = getSelfProcessObjectID() {
            excludeList.append(selfProc)
        }

        let tapDesc = CATapDescription(stereoGlobalTapButExcludeProcesses: excludeList)
        tapDesc.name = "Osai System Audio Tap"
        tapDesc.isPrivate = true
        tapDesc.muteBehavior = .mutedWhenTapped

        var newTapID: AudioObjectID = kAudioObjectUnknown
        let tapStatus = AudioHardwareCreateProcessTap(tapDesc, &newTapID)
        guard tapStatus == noErr, newTapID != kAudioObjectUnknown else {
            onError?("Allow System Audio Recording in Privacy & Security → Screen & System Audio Recording (code \(tapStatus)).")
            return false
        }
        tapObjectID = newTapID

        let tapUUID = tapDesc.uuid.uuidString
        let aggUID = "com.speedyzyzz.osai.aggregate.\(UUID().uuidString)"
        let aggDesc: [String: Any] = [
            kAudioAggregateDeviceNameKey as String: "Osai Audio Engine",
            kAudioAggregateDeviceUIDKey as String: aggUID,
            kAudioAggregateDeviceMainSubDeviceKey as String: outputUID,
            kAudioAggregateDeviceIsPrivateKey as String: true,
            kAudioAggregateDeviceIsStackedKey as String: false,
            kAudioAggregateDeviceTapAutoStartKey as String: true,
            kAudioAggregateDeviceSubDeviceListKey as String: [
                [kAudioSubDeviceUIDKey as String: outputUID]
            ],
            kAudioAggregateDeviceTapListKey as String: [
                [
                    kAudioSubTapUIDKey as String: tapUUID,
                    kAudioSubTapDriftCompensationKey as String: true
                ]
            ]
        ]

        var newAggID: AudioObjectID = kAudioObjectUnknown
        let aggStatus = AudioHardwareCreateAggregateDevice(aggDesc as CFDictionary, &newAggID)
        guard aggStatus == noErr, newAggID != kAudioObjectUnknown else {
            cleanupTap()
            onError?("Could not create Core Audio aggregate device (code \(aggStatus)).")
            return false
        }
        aggregateDeviceID = newAggID

        // Refresh sample rate on aggregate device
        let aggSR = getSampleRate(deviceID: aggregateDeviceID)
        if aggSR > 0 { dsp.updateSampleRate(aggSR) }

        let dspRef = self.dsp
        var procID: AudioDeviceIOProcID?
        let ioStatus = AudioDeviceCreateIOProcIDWithBlock(&procID, aggregateDeviceID, nil) { _, inInputData, _, outOutputData, _ in
            let inList = UnsafeMutableAudioBufferListPointer(UnsafeMutablePointer(mutating: inInputData))
            let outList = UnsafeMutableAudioBufferListPointer(outOutputData)

            guard !inList.isEmpty, !outList.isEmpty else { return }

            // Case 1: Interleaved stereo Float32 (most common on macOS process taps)
            if inList[0].mNumberChannels == 2 && outList[0].mNumberChannels == 2,
               let inPtr = inList[0].mData?.assumingMemoryBound(to: Float.self),
               let outPtr = outList[0].mData?.assumingMemoryBound(to: Float.self) {
                let sampleCount = Int(min(inList[0].mDataByteSize, outList[0].mDataByteSize)) / MemoryLayout<Float>.size
                let frameCount = sampleCount / 2
                if frameCount > 0 {
                    outPtr.update(from: inPtr, count: frameCount * 2)
                    dspRef.processStereo(left: outPtr, right: outPtr.advanced(by: 1), frameCount: frameCount, stride: 2)
                }
                return
            }

            // Case 2: Non-interleaved stereo Float32 (2 separate mono buffers)
            if inList.count >= 2 && outList.count >= 2,
               let inL = inList[0].mData?.assumingMemoryBound(to: Float.self),
               let inR = inList[1].mData?.assumingMemoryBound(to: Float.self),
               let outL = outList[0].mData?.assumingMemoryBound(to: Float.self),
               let outR = outList[1].mData?.assumingMemoryBound(to: Float.self) {
                let frames = Int(min(inList[0].mDataByteSize, outList[0].mDataByteSize)) / MemoryLayout<Float>.size
                if frames > 0 {
                    outL.update(from: inL, count: frames)
                    outR.update(from: inR, count: frames)
                    dspRef.processStereo(left: outL, right: outR, frameCount: frames, stride: 1)
                }
                return
            }

            // Fallback: copy raw bytes cleanly
            let count = min(inList.count, outList.count)
            for i in 0..<count {
                if let src = inList[i].mData, let dst = outList[i].mData {
                    let bytes = Int(min(inList[i].mDataByteSize, outList[i].mDataByteSize))
                    memcpy(dst, src, bytes)
                }
            }
        }

        guard ioStatus == noErr, let validProcID = procID else {
            cleanupAggregateAndTap()
            onError?("Failed to attach audio IO processor (code \(ioStatus)).")
            return false
        }
        ioProcID = validProcID

        let startStatus = AudioDeviceStart(aggregateDeviceID, validProcID)
        guard startStatus == noErr else {
            cleanupAggregateAndTap()
            onError?("Failed to start audio engine (code \(startStatus)).")
            return false
        }

        isRunning = true
        return true
    }

    func stop() {
        if let proc = ioProcID, aggregateDeviceID != kAudioObjectUnknown {
            AudioDeviceStop(aggregateDeviceID, proc)
            AudioDeviceDestroyIOProcID(aggregateDeviceID, proc)
            ioProcID = nil
        }
        cleanupAggregateAndTap()
        isRunning = false
    }

    func restartForNewOutputDevice() {
        guard isRunning else { return }
        stop()
        _ = start()
    }

    private func cleanupAggregateAndTap() {
        if aggregateDeviceID != kAudioObjectUnknown {
            AudioHardwareDestroyAggregateDevice(aggregateDeviceID)
            aggregateDeviceID = kAudioObjectUnknown
        }
        cleanupTap()
    }

    private func cleanupTap() {
        if tapObjectID != kAudioObjectUnknown {
            AudioHardwareDestroyProcessTap(tapObjectID)
            tapObjectID = kAudioObjectUnknown
        }
    }

    private func getDefaultOutputDeviceID() -> AudioObjectID? {
        var devID: AudioObjectID = kAudioObjectUnknown
        var size = UInt32(MemoryLayout<AudioObjectID>.size)
        var addr = AudioObjectPropertyAddress(
            mSelector: kAudioHardwarePropertyDefaultOutputDevice,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        let status = AudioObjectGetPropertyData(AudioObjectID(kAudioObjectSystemObject), &addr, 0, nil, &size, &devID)
        return (status == noErr && devID != kAudioObjectUnknown) ? devID : nil
    }

    private func getSelfProcessObjectID() -> AudioObjectID? {
        var pid = getpid()
        var procID: AudioObjectID = kAudioObjectUnknown
        var size = UInt32(MemoryLayout<AudioObjectID>.size)
        var addr = AudioObjectPropertyAddress(
            mSelector: kAudioHardwarePropertyTranslatePIDToProcessObject,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        let status = AudioObjectGetPropertyData(
            AudioObjectID(kAudioObjectSystemObject),
            &addr,
            UInt32(MemoryLayout<pid_t>.size),
            &pid,
            &size,
            &procID
        )
        return (status == noErr && procID != kAudioObjectUnknown) ? procID : nil
    }

    private func getStringProperty(objectID: AudioObjectID, selector: AudioObjectPropertySelector) -> String? {
        var cfStr: Unmanaged<CFString>?
        var size = UInt32(MemoryLayout<Unmanaged<CFString>?>.size)
        var addr = AudioObjectPropertyAddress(
            mSelector: selector,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        let status = AudioObjectGetPropertyData(objectID, &addr, 0, nil, &size, &cfStr)
        guard status == noErr, let unmanaged = cfStr else { return nil }
        return unmanaged.takeRetainedValue() as String
    }

    private func getSampleRate(deviceID: AudioObjectID) -> Double {
        var sr: Float64 = 48000.0
        var size = UInt32(MemoryLayout<Float64>.size)
        var addr = AudioObjectPropertyAddress(
            mSelector: kAudioDevicePropertyNominalSampleRate,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        _ = AudioObjectGetPropertyData(deviceID, &addr, 0, nil, &size, &sr)
        return sr > 0 ? sr : 48000.0
    }

    private func installDefaultOutputListener() {
        var addr = AudioObjectPropertyAddress(
            mSelector: kAudioHardwarePropertyDefaultOutputDevice,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        let block: AudioObjectPropertyListenerBlock = { [weak self] _, _ in
            guard let self else { return }
            let name = self.currentOutputDeviceName()
            DispatchQueue.main.async {
                self.onOutputDeviceChanged?(name)
                if self.isRunning {
                    self.restartForNewOutputDevice()
                }
            }
        }
        defaultDeviceListenerBlock = block
        AudioObjectAddPropertyListenerBlock(AudioObjectID(kAudioObjectSystemObject), &addr, DispatchQueue.main, block)
    }

    private func removeDefaultOutputListener() {
        guard let block = defaultDeviceListenerBlock else { return }
        var addr = AudioObjectPropertyAddress(
            mSelector: kAudioHardwarePropertyDefaultOutputDevice,
            mScope: kAudioObjectPropertyScopeGlobal,
            mElement: kAudioObjectPropertyElementMain
        )
        AudioObjectRemovePropertyListenerBlock(AudioObjectID(kAudioObjectSystemObject), &addr, DispatchQueue.main, block)
        defaultDeviceListenerBlock = nil
    }
}
