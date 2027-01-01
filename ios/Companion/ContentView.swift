import SwiftUI
import Foundation
import AVFoundation
import VisionKit

@MainActor
struct ContentView: View {
    @StateObject private var model = CompanionModel()
    @Environment(\.scenePhase) private var scenePhase
    @State private var address = ""
    @State private var key = ""
    @State private var showScanner = false
    @State private var cameraRequesting = false
    @State private var pairingMessage = ""
    @State private var scannerMessage = ""
    private enum Field: Hashable { case address, key }
    @FocusState private var focused: Field?

    private let accent = Color(red: 0.70, green: 0.98, blue: 0.26)
    private let purple = Color(red: 0.70, green: 0.48, blue: 0.98)
    private let panel = Color(red: 0.09, green: 0.08, blue: 0.12)
    private let background = Color(red: 0.045, green: 0.04, blue: 0.065)

    var body: some View {
        ZStack {
            background.ignoresSafeArea()
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    header
                    liveCard
                    connectionCard
                    Text("No Wi-Fi, mantenha a central na mesma rede. No Bluetooth LE experimental, conecte com o Companion aberto e aguarde a primeira leitura antes de bloquear. Se perder a conexão BLE, reabra o app. Toque em Parar compartilhamento quando terminar.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(20)
                .frame(maxWidth: 520)
                .frame(maxWidth: .infinity)
            }
            .scrollDismissesKeyboard(.interactively)
            if scenePhase != .active {
                // Cover private pairing input in the app switcher.
                background.ignoresSafeArea()
                    .overlay(Image(systemName: "lock.shield").font(.system(size: 44)).foregroundStyle(accent))
                    .accessibilityHidden(true)
            }
        }
        .sheet(isPresented: $showScanner) {
            VStack(spacing: 12) {
                HStack {
                    Text("Ler QR Code").font(.headline)
                    Spacer()
                    Button("Cancelar") { showScanner = false }
                }
                .padding()
                Text(scannerMessage.isEmpty ? "Aponte a câmera para o QR exibido na central." : scannerMessage)
                    .font(.footnote)
                    .padding(.horizontal)
                PairingScanner(onPayload: { raw in
                    guard let pairing = PairingPayload.parse(raw) else {
                        scannerMessage = "Esse QR não pertence ao Kayque Auto OS."
                        return false
                    }
                    address = pairing.address
                    key = pairing.key
                    pairingMessage = "QR lido! Volte ao dashboard da central e toque em Conectar."
                    showScanner = false
                    return true
                }, onFailure: {
                    scannerMessage = "Não foi possível acessar a câmera. Use o pareamento manual."
                })
                .clipShape(RoundedRectangle(cornerRadius: 16))
                .padding(.horizontal)
                .padding(.bottom)
            }
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                model.becameActive()
            } else if phase == .background {
                // Clear any unsubmitted input; the explicitly started session remains active.
                key = ""
                pairingMessage = ""
            }
        }
    }

    private var header: some View {
        HStack(spacing: 12) {
            Text("K")
                .font(.system(size: 34, weight: .black, design: .rounded))
                .italic()
                .foregroundStyle(accent)
            VStack(alignment: .leading, spacing: 3) {
                Text("Kayque Auto OS").font(.headline)
                Text("Companion").font(.subheadline).foregroundStyle(.secondary)
            }
            Spacer()
            Image(systemName: "location.fill")
                .font(.title3)
                .foregroundStyle(model.sharing ? accent : .secondary)
        }
    }

    private var liveCard: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 8) {
                Circle()
                    .fill(model.authenticated ? accent : purple)
                    .frame(width: 9, height: 9)
                Text(model.status)
                    .font(.subheadline.weight(.semibold))
                    .fixedSize(horizontal: false, vertical: true)
            }
            VStack(alignment: .leading, spacing: 4) {
                Text("Velocidade GPS")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(model.speed.map { String($0) } ?? "—")
                        .font(.system(size: 64, weight: .semibold, design: .rounded))
                        .monospacedDigit()
                        .foregroundStyle(accent)
                    Text("km/h").font(.title3).foregroundStyle(.secondary)
                }
                Text(model.gpsStatus)
                    .font(.footnote)
                    .foregroundStyle(model.simulated ? purple : .secondary)
            }
            Divider()
            HStack {
                VStack(alignment: .leading, spacing: 5) {
                    Text("Precisão").font(.caption).foregroundStyle(.secondary)
                    Text(model.accuracy.map { String(format: "%.0f m", $0) } ?? "—")
                        .font(.headline.monospacedDigit())
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 5) {
                    Text("Leituras confirmadas").font(.caption).foregroundStyle(.secondary)
                    Text(String(model.acknowledged)).font(.headline.monospacedDigit())
                }
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(panel, in: RoundedRectangle(cornerRadius: 20))
        .overlay(RoundedRectangle(cornerRadius: 20).strokeBorder(purple.opacity(0.25)))
    }

    private func openScanner() {
        pairingMessage = ""
        guard DataScannerViewController.isSupported else {
            pairingMessage = "Leitura por câmera indisponível neste aparelho. Use o pareamento manual."
            return
        }
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            presentScannerIfAvailable()
        case .notDetermined:
            cameraRequesting = true
            AVCaptureDevice.requestAccess(for: .video) { granted in
                Task { @MainActor in
                    cameraRequesting = false
                    if granted { presentScannerIfAvailable() }
                    else { pairingMessage = "Autorize a câmera nos Ajustes ou use o pareamento manual." }
                }
            }
        default:
            pairingMessage = "Autorize a câmera nos Ajustes ou use o pareamento manual."
        }
    }

    private func presentScannerIfAvailable() {
        guard !model.sharing else { return }
        guard DataScannerViewController.isAvailable else {
            pairingMessage = "Câmera indisponível. Use o pareamento manual."
            return
        }
        scannerMessage = ""
        showScanner = true
    }

    private var connectionCard: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Parear com a central").font(.headline)
            Text("Na central: Ajustes > GPS pelo celular. Ative e leia o QR Code. Se preferir, preencha manualmente.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .fixedSize(horizontal: false, vertical: true)
            if !model.sharing {
                Button {
                    focused = nil
                    openScanner()
                } label: {
                    Label("Ler QR Code", systemImage: "qrcode.viewfinder")
                        .font(.headline)
                        .frame(maxWidth: .infinity, minHeight: 52)
                        .foregroundStyle(accent)
                        .background(background, in: RoundedRectangle(cornerRadius: 12))
                }
                .buttonStyle(.plain)
                .disabled(cameraRequesting)
                if !pairingMessage.isEmpty {
                    Text(pairingMessage).font(.footnote).foregroundStyle(.secondary)
                }
            }
            Text(LocalEndpoint.bleService(address) == nil ? "IP da central" : "Central Bluetooth").font(.caption).foregroundStyle(.secondary)
            TextField("192.168.x.x ou QR Bluetooth", text: $address)
                .textContentType(.none)
                .keyboardType(.numbersAndPunctuation)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .focused($focused, equals: .address)
                .padding(14)
                .background(background, in: RoundedRectangle(cornerRadius: 10))
                .disabled(model.sharing)
            Text("Chave de pareamento").font(.caption).foregroundStyle(.secondary)
            SecureField("32 caracteres hexadecimais", text: $key)
                .textContentType(.none)
                .keyboardType(.asciiCapable)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .focused($focused, equals: .key)
                .padding(14)
                .background(background, in: RoundedRectangle(cornerRadius: 10))
                .disabled(model.sharing)
            Button {
                focused = nil
                if model.sharing {
                    model.stop()
                    key = ""
                    pairingMessage = ""
                } else if model.start(address: address, pairingKey: key) {
                    key = ""
                    pairingMessage = ""
                }
            } label: {
                Label(model.sharing ? "Parar compartilhamento" : "Conectar e compartilhar",
                      systemImage: model.sharing ? "stop.fill" : "location.fill")
                    .font(.headline)
                    .frame(maxWidth: .infinity, minHeight: 52)
                    .foregroundStyle(model.sharing ? Color.white : Color.black)
                    .background(model.sharing ? purple.opacity(0.55) : accent,
                                in: RoundedRectangle(cornerRadius: 12))
            }
            .buttonStyle(.plain)
        }
        .padding(20)
        .background(panel, in: RoundedRectangle(cornerRadius: 20))
    }
}


@MainActor
private struct PairingScanner: UIViewControllerRepresentable {
    let onPayload: (String) -> Bool
    let onFailure: () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onPayload: onPayload, onFailure: onFailure)
    }

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let scanner = DataScannerViewController(
            recognizedDataTypes: [.barcode(symbologies: [.qr])],
            qualityLevel: .balanced,
            recognizesMultipleItems: false,
            isHighFrameRateTrackingEnabled: false,
            isPinchToZoomEnabled: true,
            isGuidanceEnabled: true,
            isHighlightingEnabled: true)
        scanner.delegate = context.coordinator
        let coordinator = context.coordinator
        DispatchQueue.main.async { [weak scanner, weak coordinator] in
            guard let scanner = scanner, let coordinator = coordinator, !coordinator.closed else { return }
            do { try scanner.startScanning() }
            catch { coordinator.onFailure() }
        }
        return scanner
    }

    func updateUIViewController(_ scanner: DataScannerViewController, context: Context) {}

    static func dismantleUIViewController(_ scanner: DataScannerViewController, coordinator: Coordinator) {
        coordinator.closed = true
        scanner.stopScanning()
        scanner.delegate = nil
    }

    @MainActor
    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        let onPayload: (String) -> Bool
        let onFailure: () -> Void
        var closed = false

        init(onPayload: @escaping (String) -> Bool, onFailure: @escaping () -> Void) {
            self.onPayload = onPayload
            self.onFailure = onFailure
        }

        func dataScanner(_ scanner: DataScannerViewController, didAdd addedItems: [RecognizedItem],
                         allItems: [RecognizedItem]) {
            for item in addedItems { accept(item, scanner: scanner) }
        }

        func dataScanner(_ scanner: DataScannerViewController, didTapOn item: RecognizedItem) {
            accept(item, scanner: scanner)
        }

        private func accept(_ item: RecognizedItem, scanner: DataScannerViewController) {
            guard !closed, case .barcode(let barcode) = item,
                  let raw = barcode.payloadStringValue, onPayload(raw) else { return }
            closed = true
            scanner.stopScanning()
        }

        func dataScanner(_ scanner: DataScannerViewController, becameUnavailableWithError error: DataScannerViewController.ScanningUnavailable) {
            guard !closed else { return }
            closed = true
            onFailure()
        }
    }
}
