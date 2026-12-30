package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.os.SystemClock;

/** Process-scoped opt-in; pairing secret is never persisted or included in diagnostics. */
public final class PhoneGpsBridge {
    private static final PhoneGpsBridge INSTANCE = new PhoneGpsBridge();
    public static PhoneGpsBridge get() { return INSTANCE; }
    private byte[] secret;
    private PhoneGpsReceiver receiver;

    private PhoneGpsBridge() {}

    public synchronized boolean isEnabled() { return secret != null; }

    public synchronized void enable() {
        if (secret == null) secret = PhoneGpsProtocol.random16();
    }

    public synchronized void disable() {
        stop();
        secret = null;
    }

    public synchronized String pairingKey() {
        return secret == null ? "" : PhoneGpsProtocol.hex(secret);
    }

    public synchronized void start(Context context) {
        stop();
        if (secret == null || PhoneGpsNetwork.needsPermission(context)) return;
        receiver = new PhoneGpsReceiver(PhoneGpsNetwork.addresses(context), PhoneGpsProtocol.PORT,
                secret, SystemClock::elapsedRealtimeNanos);
        receiver.start();
    }

    public synchronized void stop() {
        if (receiver != null) receiver.close();
        receiver = null;
    }

    public synchronized PhoneGpsReceiver.Received latest() {
        return receiver == null ? null : receiver.latest();
    }

    public synchronized String waitingStatus(Context context) {
        if (PhoneGpsNetwork.needsPermission(context)) return "Autorizar rede local";
        if (receiver == null || receiver.isStarting()) return "Iniciando GPS celular";
        if (!receiver.isListening()) return "Receptor celular indisponível";
        return receiver.isAuthenticated() ? "Aguardando GPS celular" : "Aguardando celular";
    }
}
