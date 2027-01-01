package dev.kayquemiguel.autoos.infrastructure;

import java.security.GeneralSecurityException;

/** Same authenticated GPS wire format, independent of the GATT packet boundaries. */
final class BleGpsSession {
    private final byte[] secret, server = PhoneGpsProtocol.random16();
    private final Object connectionId = new Object();
    private final StringBuilder buffer = new StringBuilder();
    private byte[] key;
    private long sequence, startedAt;
    private PhoneGpsReceiver.Received latest;

    BleGpsSession(byte[] secret) { this.secret = secret.clone(); }
    String hello() { return PhoneGpsProtocol.VERSION + " " + PhoneGpsProtocol.hex(server); }
    boolean authenticated() { return key != null; }
    boolean hasPartialLine() { return buffer.length() > 0; }
    PhoneGpsReceiver.Received latest() { return latest; }

    // Exactly one line per logical message; split into bounded ATT writes.
    String accept(byte[] chunk, long now) throws GeneralSecurityException {
        if (chunk == null || chunk.length == 0 || chunk.length > 20)
            throw new GeneralSecurityException("Invalid BLE fragment");
        if (buffer.length() == 0) startedAt = now;
        for (int n = 0; n < chunk.length; n++) {
            int c = chunk[n] & 255;
            if (c == 10) {
                if (n != chunk.length - 1 || buffer.length() == 0)
                    throw new GeneralSecurityException("Invalid BLE line");
                String line = buffer.toString();
                buffer.setLength(0);
                return receive(line, now);
            }
            if (c < 32 || c > 126 || buffer.length() >= 256)
                throw new GeneralSecurityException("Invalid BLE line");
            buffer.append((char)c);
        }
        return null;
    }

    private String receive(String line, long now) throws GeneralSecurityException {
        if (key == null) {
            String[] auth = line.split(" ", -1);
            if (auth.length != 3 || !"AUTH".equals(auth[0]))
                throw new GeneralSecurityException("Invalid authentication");
            byte[] client = PhoneGpsProtocol.unhex(auth[1], 16);
            if (!PhoneGpsProtocol.verify(PhoneGpsProtocol.proof(secret, "client", server, client),
                    PhoneGpsProtocol.unhex(auth[2], 32)))
                throw new GeneralSecurityException("Invalid proof");
            key = PhoneGpsProtocol.sessionKey(secret, server, client);
            return "AUTHOK " + PhoneGpsProtocol.hex(PhoneGpsProtocol.proof(secret, "server", server, client));
        }
        PhoneGpsFix fix = PhoneGpsProtocol.decode(key, sequence, line);
        sequence = PhoneGpsProtocol.sequence(line);
        latest = new PhoneGpsReceiver.Received(fix, startedAt, now, sequence, connectionId);
        return "OK";
    }
}
