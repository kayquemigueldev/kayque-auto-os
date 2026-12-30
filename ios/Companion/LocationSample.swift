import CoreLocation
import Foundation

struct LocationSample {
    let initial: PhoneGpsFix
    let capturedUptime: TimeInterval
    let timestamp: Date

    init?(location: CLLocation, now: Date = Date(),
          uptime: TimeInterval = ProcessInfo.processInfo.systemUptime) {
        let age = now.timeIntervalSince(location.timestamp) * 1000
        guard age.isFinite, (0.0..<5000.0).contains(age),
              CLLocationCoordinate2DIsValid(location.coordinate) else { return nil }
        let speedAccuracy = (0.0...100.0).contains(location.speedAccuracy) ? location.speedAccuracy : -1
        // Unknown speed accuracy cannot turn into an apparent trustworthy speed on Android.
        let speed = (0.0...100.0).contains(location.speed) && speedAccuracy >= 0 ? location.speed : -1
        let course = (0.0..<360.0).contains(location.course) ? location.course : -1
        // Simulator locations are test data even when Core Location omits source information.
        #if targetEnvironment(simulator)
        let simulated = true
        #else
        let simulated = location.sourceInformation?.isSimulatedBySoftware ?? false
        #endif
        let fix = PhoneGpsFix(latitude: location.coordinate.latitude,
                              longitude: location.coordinate.longitude,
                              accuracyMeters: location.horizontalAccuracy,
                              speedMps: speed, speedAccuracyMps: speedAccuracy,
                              courseDegrees: course, ageMillis: Int64(age),
                              simulated: simulated)
        guard fix.isValid else { return nil }
        initial = fix
        capturedUptime = uptime
        timestamp = location.timestamp
    }

    func current(uptime: TimeInterval = ProcessInfo.processInfo.systemUptime) -> PhoneGpsFix? {
        initial.aged(initialUptime: capturedUptime, now: uptime)
    }
}
