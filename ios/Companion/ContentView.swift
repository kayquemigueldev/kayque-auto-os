import SwiftUI
import Foundation

@MainActor
struct ContentView: View {
    @StateObject private var model = CompanionModel()
    @Environment(\.scenePhase) private var scenePhase
    @State private var address = ""
    @State private var key = ""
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
                    Text("O GPS continua compartilhado durante a sessão, inclusive com a tela bloqueada. Mantenha a central na mesma rede Wi-Fi. Toque em Parar compartilhamento quando terminar.")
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
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                model.becameActive()
            } else if phase == .background {
                // Clear any unsubmitted input; the explicitly started session remains active.
                key = ""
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

    private var connectionCard: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Parear com a central").font(.headline)
            Text("Na central: Ajustes → GPS pelo celular. Ative, copie o IP e a chave, e volte ao dashboard.")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .fixedSize(horizontal: false, vertical: true)
            Text("IP da central").font(.caption).foregroundStyle(.secondary)
            TextField("192.168.x.x", text: $address)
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
                } else if model.start(address: address, pairingKey: key) {
                    key = ""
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
