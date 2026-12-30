package dev.kayquemiguel.autoos.infrastructure;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** KAOSGPS1: mutual challenge-response, then authenticated encrypted fixes. Pure Java for the PC simulator. */
public final class PhoneGpsProtocol {
    public static final int PORT = 8765, SECRET_BYTES = 16, NONCE_BYTES = 16;
    public static final String VERSION = "KAOSGPS1";
    private static final int FIX_BYTES = 57, MAX_LINE = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PhoneGpsProtocol() {}

    public static byte[] random16() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    public static byte[] proof(byte[] secret, String role, byte[] server, byte[] client)
            throws GeneralSecurityException {
        if (secret.length != SECRET_BYTES || server.length != NONCE_BYTES || client.length != NONCE_BYTES)
            throw new GeneralSecurityException("Invalid secret or challenge");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        mac.update((VERSION + "/" + role).getBytes(StandardCharsets.US_ASCII));
        mac.update(server);
        return mac.doFinal(client);
    }

    public static byte[] sessionKey(byte[] secret, byte[] server, byte[] client)
            throws GeneralSecurityException {
        return Arrays.copyOf(proof(secret, "key", server, client), 16);
    }

    public static boolean verify(byte[] expected, byte[] provided) {
        return MessageDigest.isEqual(expected, provided);
    }

    private static Cipher cipher(int mode, byte[] key, long sequence) throws GeneralSecurityException {
        if (sequence <= 0 || key.length != 16) throw new GeneralSecurityException("Invalid frame");
        byte[] iv = ByteBuffer.allocate(12).putInt(0).putLong(sequence).array();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(VERSION.getBytes(StandardCharsets.US_ASCII));
        return cipher;
    }

    public static String encode(byte[] key, long sequence, PhoneGpsFix fix) throws GeneralSecurityException {
        byte[] plain = ByteBuffer.allocate(FIX_BYTES).put((byte) (fix.simulated ? 1 : 0))
                .putDouble(fix.latitude).putDouble(fix.longitude).putDouble(fix.accuracyMeters)
                .putDouble(fix.speedMps).putDouble(fix.speedAccuracyMps).putDouble(fix.courseDegrees)
                .putLong(fix.ageMillis).array();
        return sequence + ":" + hex(cipher(Cipher.ENCRYPT_MODE, key, sequence).doFinal(plain));
    }

    public static PhoneGpsFix decode(byte[] key, long lastSequence, String line) throws GeneralSecurityException {
        long sequence = sequence(line);
        if (sequence <= lastSequence) throw new GeneralSecurityException("Repeated or out-of-order frame");
        byte[] ciphertext = unhex(line.substring(line.indexOf(':') + 1), FIX_BYTES + 16);
        ByteBuffer buffer = ByteBuffer.wrap(cipher(Cipher.DECRYPT_MODE, key, sequence).doFinal(ciphertext));
        if (buffer.remaining() != FIX_BYTES) throw new GeneralSecurityException("Invalid fix length");
        byte flag = buffer.get();
        if (flag != 0 && flag != 1) throw new GeneralSecurityException("Invalid flag");
        return new PhoneGpsFix(buffer.getDouble(), buffer.getDouble(), buffer.getDouble(),
                buffer.getDouble(), buffer.getDouble(), buffer.getDouble(), buffer.getLong(), flag == 1);
    }

    public static long sequence(String line) throws GeneralSecurityException {
        int separator = line.indexOf(':');
        if (separator < 1 || separator > 19) throw new GeneralSecurityException("Invalid frame sequence");
        String text = line.substring(0, separator);
        if (text.charAt(0) == '0') throw new GeneralSecurityException("Invalid frame sequence");
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) < '0' || text.charAt(i) > '9')
            throw new GeneralSecurityException("Invalid frame sequence");
        try { return Long.parseLong(text); }
        catch (NumberFormatException failure) { throw new GeneralSecurityException("Invalid frame sequence"); }
    }

    public static String hex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] result = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 255;
            result[i * 2] = digits[value >>> 4];
            result[i * 2 + 1] = digits[value & 15];
        }
        return new String(result);
    }

    public static byte[] unhex(String text, int length) throws GeneralSecurityException {
        if (text.length() != length * 2) throw new GeneralSecurityException("Invalid hex length");
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            int high = Character.digit(text.charAt(i * 2), 16), low = Character.digit(text.charAt(i * 2 + 1), 16);
            if (high < 0 || low < 0) throw new GeneralSecurityException("Invalid hex");
            bytes[i] = (byte) ((high << 4) | low);
        }
        return bytes;
    }

    public static String readLine(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        long start = System.nanoTime();
        while (bytes.size() <= MAX_LINE) {
            if (System.nanoTime() - start >= 3_000_000_000L) throw new IOException("Frame timeout");
            int value = input.read();
            if (value == -1) throw new IOException("Connection closed");
            if (value == 10) return new String(bytes.toByteArray(), StandardCharsets.US_ASCII);
            if (value < 32 || value > 126 || bytes.size() == MAX_LINE) throw new IOException("Invalid frame");
            bytes.write(value);
        }
        throw new IOException("Frame too long");
    }

    public static void writeLine(OutputStream output, String line) throws IOException {
        output.write((line + "\n").getBytes(StandardCharsets.US_ASCII));
        output.flush();
    }

    /** Sender authenticates the receiver too, before publishing any sensitive readings. */
    public static byte[] clientHandshake(byte[] secret, InputStream in, OutputStream out)
            throws IOException, GeneralSecurityException {
        String[] hello = readLine(in).split(" ", -1);
        if (hello.length != 2 || !VERSION.equals(hello[0])) throw new GeneralSecurityException("Invalid receiver");
        byte[] server = unhex(hello[1], NONCE_BYTES);
        byte[] client = random16();
        writeLine(out, "AUTH " + hex(client) + " " + hex(proof(secret, "client", server, client)));
        String[] response = readLine(in).split(" ", -1);
        if (response.length != 2 || !"AUTHOK".equals(response[0])
                || !verify(proof(secret, "server", server, client), unhex(response[1], 32)))
            throw new GeneralSecurityException("Receiver authentication failed");
        return sessionKey(secret, server, client);
    }
}
