import Foundation

struct PhoneGpsFix {
    let latitude: Double
    let longitude: Double
    let accuracyMeters: Double
    let speedMps: Double
    let speedAccuracyMps: Double
    let courseDegrees: Double
    let ageMillis: Int64
    let simulated: Bool

    var isValid: Bool {
        (-90.0...90.0).contains(latitude) && (-180.0...180.0).contains(longitude)
            && (0.0...10000.0).contains(accuracyMeters)
            && (speedMps == -1 || (0.0...100.0).contains(speedMps))
            && (speedAccuracyMps == -1 || (0.0...100.0).contains(speedAccuracyMps))
            && (courseDegrees == -1 || (0.0..<360.0).contains(courseDegrees))
            && (0..<5000).contains(ageMillis)
    }

    // The Companion additionally requires a known speed accuracy before displaying speed.
    var speedKmh: Int? {
        guard isValid, accuracyMeters <= 50, speedMps >= 0,
              (0.0...3.0).contains(speedAccuracyMps) else { return nil }
        return Int((speedMps * 3.6).rounded())
    }

    func aged(initialUptime: TimeInterval, now: TimeInterval) -> PhoneGpsFix? {
        let elapsed = (now - initialUptime) * 1000
        guard isValid, elapsed.isFinite, elapsed >= 0,
              elapsed < Double(5000 - ageMillis) else { return nil }
        return PhoneGpsFix(latitude: latitude, longitude: longitude,
                           accuracyMeters: accuracyMeters, speedMps: speedMps,
                           speedAccuracyMps: speedAccuracyMps, courseDegrees: courseDegrees,
                           ageMillis: ageMillis + Int64(elapsed), simulated: simulated)
    }
}
