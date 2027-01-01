import Foundation
import Combine
@preconcurrency import CoreLocation
import UIKit

// Created and used by SwiftUI on the main actor.
@MainActor
final class CompanionModel: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published private(set) var sharing = false
    @Published private(set) var authenticated = false
    @Published private(set) var status = "Pronto para conectar"
    @Published private(set) var gpsStatus = "GPS ainda não solicitado"
    @Published private(set) var speed: Int?
    @Published private(set) var accuracy: Double?
    @Published private(set) var simulated = false
    @Published private(set) var acknowledged = 0

    private let manager: CLLocationManager
    private var address: String?
    private var secret: Data?
    private var latest: LocationSample?
    private var transport: LocalGpsConnection?
    private var ticker: Timer?
    private var locating = false
    private var nextAttempt: TimeInterval = 0
    private var lastSent: TimeInterval = -.infinity
    private var retry = ConnectionRetryPolicy()
    private var sharingStarted = Date.distantPast

    init(manager: CLLocationManager = CLLocationManager()) {
        self.manager = manager
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        manager.activityType = .automotiveNavigation
        manager.distanceFilter = kCLDistanceFilterNone
        manager.pausesLocationUpdatesAutomatically = false
        manager.allowsBackgroundLocationUpdates = false
        manager.showsBackgroundLocationIndicator = false
    }

    @discardableResult
    func start(address input: String, pairingKey: String) -> Bool {
        guard !sharing else { return false }
        guard let local = LocalEndpoint.transportAddress(input) else {
            status = "Leia o QR Bluetooth ou informe o IPv4 local exibido na central."
            return false
        }
        guard let key = try? WireProtocol.unhex(pairingKey.trimmingCharacters(in: .whitespacesAndNewlines),
                                                 bytes: 16) else {
            status = "A chave deve ter 32 caracteres hexadecimais."
            return false
        }
        address = local
        secret = key
        sharing = true
        authenticated = false
        acknowledged = 0
        retry = ConnectionRetryPolicy()
        nextAttempt = 0
        lastSent = -.infinity
        latest = nil
        sharingStarted = Date()
        status = "Aguardando localização precisa"
        gpsStatus = "Iniciando GPS"
        let timer = Timer(timeInterval: 0.25, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in self?.tick() }
        }
        ticker = timer
        RunLoop.main.add(timer, forMode: .common)
        updateAuthorization()
        return true
    }

    func stop(message: String = "Compartilhamento encerrado") {
        guard sharing else { return }
        sharing = false
        ticker?.invalidate()
        ticker = nil
        manager.stopUpdatingLocation()
        manager.allowsBackgroundLocationUpdates = false
        manager.showsBackgroundLocationIndicator = false
        locating = false
        closeTransport()
        latest = nil
        secret = nil
        address = nil
        speed = nil
        accuracy = nil
        simulated = false
        gpsStatus = "GPS não compartilhado"
        status = message
        retry = ConnectionRetryPolicy()
    }

    // Returning from Control Centre, the lock screen or another app must not create a new
    // sharing session. Check permissions and use only a still-fresh observation.
    func becameActive() {
        guard sharing else { return }
        updateAuthorization()
        tick()
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        Task { @MainActor [weak self] in
            guard let self = self, self.sharing else { return }
            self.updateAuthorization()
        }
    }

    private func updateAuthorization() {
        switch manager.authorizationStatus {
        case .notDetermined:
            status = "Permita a localização durante o uso."
            manager.requestWhenInUseAuthorization()
        case .authorizedWhenInUse, .authorizedAlways:
            guard manager.accuracyAuthorization == .fullAccuracy else {
                stop(message: "Ative Localização Precisa nos Ajustes do iPhone e conecte novamente.")
                return
            }
            if !locating {
                // A new When-In-Use session must be started while the application is visible.
                // If the user left before granting permission, defer until becameActive().
                guard UIApplication.shared.applicationState != .background else { return }
                locating = true
                gpsStatus = "Buscando sinal GPS"
                manager.showsBackgroundLocationIndicator = true
                manager.allowsBackgroundLocationUpdates = true
                manager.startUpdatingLocation()
            }
        case .denied, .restricted:
            stop(message: "Localização não autorizada. Confira os Ajustes do iPhone.")
        @unknown default:
            stop(message: "Localização indisponível.")
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        Task { @MainActor [weak self] in self?.accept(locations) }
    }

    private func accept(_ locations: [CLLocation]) {
        guard sharing, locating else { return }
        guard manager.accuracyAuthorization == .fullAccuracy else {
            stop(message: "Localização precisa desativada.")
            return
        }
        guard let newest = locations.max(by: { $0.timestamp < $1.timestamp }) else { return }
        guard newest.timestamp >= sharingStarted else { return }
        if let latest = latest, newest.timestamp <= latest.timestamp { return }
        latest = LocationSample(location: newest)
        // In the background the OS may suspend regular timers. A Core Location delivery also
        // drives the authenticated send loop, without relying on the screen remaining awake.
        tick()
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        let unknown = (error as? CLError)?.code == .locationUnknown
        Task { @MainActor [weak self] in self?.locationFailed(unknown: unknown) }
    }

    private func locationFailed(unknown: Bool) {
        guard sharing else { return }
        if unknown {
            latest = nil
            tick()
        } else {
            stop(message: "GPS indisponível. Confira as permissões e tente novamente.")
        }
    }

    private func tick() {
        guard sharing, locating else { return }
        guard manager.accuracyAuthorization == .fullAccuracy,
              manager.authorizationStatus == .authorizedWhenInUse
                || manager.authorizationStatus == .authorizedAlways else {
            stop(message: "Permissão de localização alterada.")
            return
        }
        let now = ProcessInfo.processInfo.systemUptime
        let ble = address.flatMap { LocalEndpoint.bleService($0) } != nil
        // iOS hides advertised service UUIDs from Android when the phone is locked.
        // Establish new BLE connections only in the foreground; preserve an existing link.
        if ble, transport == nil, now >= nextAttempt,
           UIApplication.shared.applicationState == .active { connect() }
        guard let fix = latest?.current(uptime: now) else {
            // No fake zero, no keep-alive pretending to be a fresh reading.
            latest = nil
            speed = nil
            accuracy = nil
            simulated = false
            gpsStatus = "Aguardando GPS recente"
            if !ble {
                if transport != nil { closeTransport() }
                status = "Sem leitura GPS recente"
            } else if authenticated { status = "Bluetooth conectado · aguardando GPS recente" }
            return
        }
        speed = fix.speedKmh
        accuracy = fix.accuracyMeters
        simulated = fix.simulated
        gpsStatus = fix.simulated ? "Localização simulada" :
            (fix.speedKmh == nil ? "Posição recebida • velocidade indisponível" : "GPS ativo")
        if transport == nil {
            if !ble, now >= nextAttempt { connect() }
        } else if authenticated, let transport = transport, transport.canSend, now - lastSent >= 0.95 {
            lastSent = now
            transport.send(fix)
        }
    }

    private func connect() {
        guard let address = address, let secret = secret else { return }
        do {
            let socket = try LocalGpsConnection(address: address, secret: secret)
            transport = socket
            status = LocalEndpoint.bleService(address) == nil ? "Conectando à central" : "Aguardando busca Bluetooth da central"
            socket.onEvent = { [weak self, weak socket] event in
                guard let self = self, let socket = socket,
                      self.sharing, self.transport === socket else { return }
                self.handle(event)
            }
            socket.start()
        } catch {
            stop(message: "Não foi possível criar uma sessão segura.")
        }
    }

    private func handle(_ event: LocalGpsConnection.Event) {
        switch event {
        case .waitingForCentral:
            status = "Aguardando central Bluetooth · mantenha o Companion aberto"
        case .authenticating:
            status = "Autenticando a central"
        case .authenticated:
            authenticated = true
            status = "Central autenticada • aguardando confirmação"
            lastSent = -.infinity
            tick()
        case .acknowledged:
            retry.recordAcknowledgement()
            acknowledged += 1
            status = address.flatMap { LocalEndpoint.bleService($0) } == nil ? "Transmitindo para a central" : "Transmitindo por Bluetooth"
        case .disconnected:
            closeTransport()
            let ble = address.flatMap { LocalEndpoint.bleService($0) } != nil
            if ble, UIApplication.shared.applicationState != .active {
                // Do not spend retries when the OS cannot advertise to Android.
                status = "Bluetooth desconectado. Reabra o Companion para reconectar."
                nextAttempt = ProcessInfo.processInfo.systemUptime
                return
            }
            guard let delay = retry.recordDisconnect() else {
                stop(message: ble ? "Central BLE indisponível. Confira o Bluetooth e o dashboard."
                    : "Central indisponível. Confira o IP, a chave, a permissão de rede local e o dashboard.")
                return
            }
            status = ble ? "Bluetooth desconectado. Mantenha o Companion aberto para reconectar."
                : "Central desconectada. Reconectando automaticamente."
            nextAttempt = ProcessInfo.processInfo.systemUptime + delay
        case .invalidReceiver:
            stop(message: "Falha de autenticação ou protocolo. Nenhuma nova leitura será enviada.")
        }
    }

    private func closeTransport() {
        transport?.close()
        transport = nil
        authenticated = false
    }
}
