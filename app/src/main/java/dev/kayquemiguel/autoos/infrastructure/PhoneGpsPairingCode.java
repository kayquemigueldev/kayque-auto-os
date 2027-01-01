package dev.kayquemiguel.autoos.infrastructure;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.EnumMap;
import java.util.Map;

/** Local-only, versioned pairing invitation. Never log or persist this payload. */
public final class PhoneGpsPairingCode {
    private PhoneGpsPairingCode() {}

    public static String payload(InetAddress address, String key) {
        if (!(address instanceof Inet4Address) || address.isLoopbackAddress()
                || (!address.isSiteLocalAddress() && !address.isLinkLocalAddress())
                || key == null || !key.matches("[0-9a-f]{32}")) {
            throw new IllegalArgumentException("Invalid local pairing parameters");
        }
        if (address.isLinkLocalAddress()) {
            int third = address.getAddress()[2] & 0xff;
            if (third == 0 || third == 255) {
                throw new IllegalArgumentException("Invalid link-local address");
            }
        }
        return "KAOSGPS1|" + address.getHostAddress() + ":" + PhoneGpsProtocol.PORT + "|" + key;
    }

    public static BitMatrix matrix(InetAddress address, String key, int size) throws WriterException {
        return matrixFor(payload(address, key), size);
    }

    public static String blePayload(java.util.UUID service, String key) {
        if (service == null || key == null || !key.matches("[0-9a-f]{32}"))
            throw new IllegalArgumentException("Invalid BLE invitation");
        return "KAOSBLE1|" + service.toString() + "|" + key;
    }

    public static BitMatrix bleMatrix(java.util.UUID service, String key, int size) throws WriterException {
        return matrixFor(blePayload(service, key), size);
    }

    private static BitMatrix matrixFor(String value, int size) throws WriterException {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 4);
        return new QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, size, size, hints);
    }
}
