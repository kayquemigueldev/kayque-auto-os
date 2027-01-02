package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.os.SystemClock;
import java.util.UUID;

/** Process-scoped opt-in; pairing secret is never persisted or included in diagnostics. */
public final class PhoneGpsBridge {
    private static final PhoneGpsBridge INSTANCE = new PhoneGpsBridge();
    public static PhoneGpsBridge get() { return INSTANCE; }
    private byte[] secret;
    private PhoneGpsReceiver receiver;
    private BleGpsReceiver ble;
    private UUID bleId;

    public enum ConnectionState { DISABLED, WAITING, CONNECTED }

    private PhoneGpsBridge() {}

    /** Read-only status of the authenticated Companion link, not Bluetooth audio pairing. */
    public synchronized ConnectionState connectionState() {
        if (secret == null) return ConnectionState.DISABLED;
        if (bleId != null) {
            // BLE exposes a received reading rather than the transport's authentication state.
            // Require a fresh authenticated GPS frame to report a verified link.
            PhoneGpsReceiver.Received reading = ble == null ? null : ble.latest();
            return reading != null
                    && reading.ageMillis(SystemClock.elapsedRealtimeNanos()) < PhoneGpsFix.MAX_AGE_MS
                    ? ConnectionState.CONNECTED : ConnectionState.WAITING;
        }
        return receiver != null && receiver.isAuthenticated()
                ? ConnectionState.CONNECTED : ConnectionState.WAITING;
    }

    public synchronized boolean isEnabled() { return secret != null; }

    public synchronized void enable() {
        if (secret == null) secret = PhoneGpsProtocol.random16();
    }

    public synchronized void enableBle() {
        if (secret == null) secret = PhoneGpsProtocol.random16();
        if (bleId == null) bleId = UUID.randomUUID();
    }

    public synchronized UUID bleService() { return bleId; }

    public synchronized void disable() {
        stop();
        secret = null;
        bleId = null;
    }

    public synchronized String pairingKey() {
        return secret == null ? "" : PhoneGpsProtocol.hex(secret);
    }

    public synchronized void start(Context context) {
        stop();
        if (secret == null) return;
        if (bleId != null) {
            ble = new BleGpsReceiver(context, bleId, secret);
            ble.start();
            return;
        }
        if (PhoneGpsNetwork.needsPermission(context)) return;
        receiver = new PhoneGpsReceiver(PhoneGpsNetwork.addresses(context), PhoneGpsProtocol.PORT,
                secret, SystemClock::elapsedRealtimeNanos);
        receiver.start();
    }

    public synchronized void stop() {
        if (receiver != null) receiver.close();
        receiver = null;
        if (ble != null) ble.close();
        ble = null;
    }

    public synchronized PhoneGpsReceiver.Received latest() {
        return bleId != null ? (ble == null ? null : ble.latest()) : (receiver == null ? null : receiver.latest());
    }

    public synchronized String waitingStatus(Context context) {
        if (bleId != null) return ble == null ? "Iniciando BLE" : ble.status();
        if (PhoneGpsNetwork.needsPermission(context)) return "Autorizar rede local";
        if (receiver == null || receiver.isStarting()) return "Iniciando GPS celular";
        if (!receiver.isListening()) return "Receptor celular indisponível";
        return receiver.isAuthenticated() ? "Aguardando GPS celular" : "Aguardando celular";
    }
}
