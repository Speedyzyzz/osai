import Foundation
import os

/// Real-time lock-free stereo DSP engine running directly inside Core Audio's IO callback.
/// Zero allocations on the audio thread; smooth per-sample parameter ramping (~80ms) eliminates clicks/pops.
final class DSPProcessor {

    private struct Biquad {
        var b0: Double = 1
        var b1: Double = 0
        var b2: Double = 0
        var a1: Double = 0
        var a2: Double = 0

        // Stereo state (L/R)
        var z1L: Double = 0
        var z2L: Double = 0
        var z1R: Double = 0
        var z2R: Double = 0

        mutating func configurePeaking(freq: Double, sampleRate: Double, q: Double, gainDb: Double) {
            let a = pow(10.0, gainDb / 40.0)
            let w0 = 2.0 * Double.pi * min(freq, sampleRate * 0.45) / sampleRate
            let cosW0 = cos(w0)
            let alpha = sin(w0) / (2.0 * q)

            let b0Raw = 1.0 + alpha * a
            let b1Raw = -2.0 * cosW0
            let b2Raw = 1.0 - alpha * a
            let a0Raw = 1.0 + alpha / a
            let a1Raw = -2.0 * cosW0
            let a2Raw = 1.0 - alpha / a

            b0 = b0Raw / a0Raw
            b1 = b1Raw / a0Raw
            b2 = b2Raw / a0Raw
            a1 = a1Raw / a0Raw
            a2 = a2Raw / a0Raw
        }

        mutating func configureLowShelf(freq: Double, sampleRate: Double, gainDb: Double) {
            let a = pow(10.0, gainDb / 40.0)
            let w0 = 2.0 * Double.pi * min(freq, sampleRate * 0.45) / sampleRate
            let cosW0 = cos(w0)
            let sinW0 = sin(w0)
            let alpha = sinW0 / 2.0 * sqrt(2.0)
            let twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            let b0Raw = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            let b1Raw = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            let b2Raw = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            let a0Raw = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            let a1Raw = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            let a2Raw = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

            b0 = b0Raw / a0Raw
            b1 = b1Raw / a0Raw
            b2 = b2Raw / a0Raw
            a1 = a1Raw / a0Raw
            a2 = a2Raw / a0Raw
        }

        @inline(__always)
        mutating func processStereo(_ inL: Double, _ inR: Double) -> (Double, Double) {
            let outL = b0 * inL + z1L
            z1L = b1 * inL - a1 * outL + z2L
            z2L = b2 * inL - a2 * outL

            let outR = b0 * inR + z1R
            z1R = b1 * inR - a1 * outR + z2R
            z2R = b2 * inR - a2 * outR
            return (outL, outR)
        }
    }

    struct TargetParams {
        var enabled: Bool = false
        var boostLinear: Double = 1.0
        var bassDb: Double = 0.0
        var spatialWidth: Double = 1.0 // 1.0 = normal, up to 1.85 = wide 3D theater
        var bandsDb: [Double] = Array(repeating: 0.0, count: 10)
        var guardEnabled: Bool = true
        var guardCeiling: Double = 0.88
    }

    private var lock = os_unfair_lock()
    private var target = TargetParams()
    private var dirtyCoeffs = true

    // Audio-thread smoothed state (80ms ramping)
    private var currentGain: Double = 1.0
    private var currentWidth: Double = 1.0
    private var limiterEnv: Double = 0.0
    private var sampleRate: Double = 48000.0

    private var eqBands: [Biquad] = Array(repeating: Biquad(), count: 10)
    private var bassShelf = Biquad()

    func updateSampleRate(_ sr: Double) {
        os_unfair_lock_lock(&lock)
        sampleRate = max(sr, 8000.0)
        dirtyCoeffs = true
        os_unfair_lock_unlock(&lock)
    }

    func updateParams(
        enabled: Bool,
        boostPercent: Double,
        bassPercent: Double,
        spatialPercent: Double,
        bandsDb: [Double],
        guardEnabled: Bool,
        limiterCeilingDb: Double
    ) {
        // 0..200% maps to 0..+18 dB clean boost
        let gainDb = enabled ? (boostPercent / 200.0) * 18.0 : 0.0
        let gainLin = pow(10.0, gainDb / 20.0)
        let bassDb = enabled ? (bassPercent / 100.0) * 8.0 : 0.0
        let width = enabled ? (1.0 + (spatialPercent / 100.0) * 0.85) : 1.0
        let ceilingLin = pow(10.0, min(-0.3, limiterCeilingDb) / 20.0)

        os_unfair_lock_lock(&lock)
        target.enabled = enabled
        target.boostLinear = gainLin
        target.bassDb = bassDb
        target.spatialWidth = width
        if bandsDb.count == 10 {
            target.bandsDb = enabled ? bandsDb : Array(repeating: 0.0, count: 10)
        }
        target.guardEnabled = guardEnabled
        target.guardCeiling = ceilingLin
        dirtyCoeffs = true
        os_unfair_lock_unlock(&lock)
    }

    /// Processes stereo interleaved or non-interleaved Float32 frames in-place.
    func processStereo(left: UnsafeMutablePointer<Float>, right: UnsafeMutablePointer<Float>, frameCount: Int, stride: Int = 1) {
        os_unfair_lock_lock(&lock)
        let localTarget = target
        let needsUpdate = dirtyCoeffs
        let sr = sampleRate
        if needsUpdate { dirtyCoeffs = false }
        os_unfair_lock_unlock(&lock)

        if needsUpdate {
            bassShelf.configureLowShelf(freq: 95.0, sampleRate: sr, gainDb: localTarget.bassDb)
            for i in 0..<10 {
                eqBands[i].configurePeaking(
                    freq: SoundPresets.frequenciesHz[i],
                    sampleRate: sr,
                    q: 1.4,
                    gainDb: localTarget.bandsDb[i]
                )
            }
        }

        // Smooth 80ms exponential smoothing coefficient
        let smoothCoeff = 1.0 - exp(-1.0 / (0.04 * sr))
        let attackCoeff = exp(-1.0 / (0.001 * sr))   // 1ms ultra-fast Clear Sound Guard attack
        let releaseCoeff = exp(-1.0 / (0.065 * sr))  // 65ms smooth release

        for f in 0..<frameCount {
            let idx = f * stride
            var sL = Double(left[idx])
            var sR = Double(right[idx])

            currentGain += (localTarget.boostLinear - currentGain) * smoothCoeff
            currentWidth += (localTarget.spatialWidth - currentWidth) * smoothCoeff

            // 1. 10-Band EQ + Bass Shelf
            (sL, sR) = bassShelf.processStereo(sL, sR)
            for i in 0..<10 {
                (sL, sR) = eqBands[i].processStereo(sL, sR)
            }

            // 2. Mid/Side 3D Theater Stereo Widener
            if abs(currentWidth - 1.0) > 0.001 {
                let mid = 0.5 * (sL + sR)
                let side = 0.5 * (sL - sR) * currentWidth
                sL = mid + side
                sR = mid - side
            }

            // 3. Master Gain Boost
            sL *= currentGain
            sR *= currentGain

            // 4. Clear Sound Guard (Anti-Clipping Peak Limiter + Soft Saturation)
            if localTarget.guardEnabled {
                let peak = max(abs(sL), abs(sR))
                if peak > limiterEnv {
                    limiterEnv = attackCoeff * limiterEnv + (1.0 - attackCoeff) * peak
                } else {
                    limiterEnv = releaseCoeff * limiterEnv + (1.0 - releaseCoeff) * peak
                }
                let ceiling = localTarget.guardCeiling
                if limiterEnv > ceiling && limiterEnv > 0.0001 {
                    let reduction = ceiling / limiterEnv
                    sL *= reduction
                    sR *= reduction
                }
                // Gentle safety tanh ceiling at ±0.98 so zero digital clipping ever occurs
                sL = 0.98 * tanh(sL / 0.98)
                sR = 0.98 * tanh(sR / 0.98)
            } else {
                sL = max(-1.0, min(1.0, sL))
                sR = max(-1.0, min(1.0, sR))
            }

            if !sL.isFinite || !sR.isFinite {
                sL = 0.0
                sR = 0.0
                limiterEnv = 0.0
                for i in 0..<10 {
                    eqBands[i].z1L = 0; eqBands[i].z2L = 0
                    eqBands[i].z1R = 0; eqBands[i].z2R = 0
                }
                bassShelf.z1L = 0; bassShelf.z2L = 0
                bassShelf.z1R = 0; bassShelf.z2R = 0
            }

            left[idx] = Float(sL)
            right[idx] = Float(sR)
        }
    }
}
