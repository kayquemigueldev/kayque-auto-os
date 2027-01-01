package dev.kayquemiguel.autoos;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import org.junit.Test;
import java.net.InetAddress;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsPairingCode;

import static org.junit.Assert.*;

public class PhoneGpsPairingCodeTest {
    private static final String KEY = "000102030405060708090a0b0c0d0e0f";

    private InetAddress ip(int a, int b, int c, int d) throws Exception {
        return InetAddress.getByAddress(new byte[]{(byte)a, (byte)b, (byte)c, (byte)d});
    }

    @Test public void localInvitationRoundTripsThroughQrDecoder() throws Exception {
        InetAddress address = ip(192, 168, 2, 2);
        String expected = "KAOSGPS1|192.168.2.2:8765|" + KEY;
        assertEquals(expected, PhoneGpsPairingCode.payload(address, KEY));
        BitMatrix matrix = PhoneGpsPairingCode.matrix(address, KEY, 270);
        int w = matrix.getWidth(), h = matrix.getHeight();
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                pixels[y * w + x] = matrix.get(x, y) ? 0xff000000 : 0xffffffff;
            }
        }
        BinaryBitmap image = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w, h, pixels)));
        assertEquals(expected, new QRCodeReader().decode(image).getText());
    }

    @Test public void rejectsPublicLoopbackAndInvalidKeys() throws Exception {
        for (InetAddress address : new InetAddress[]{ip(8,8,8,8), ip(127,0,0,1), ip(169,254,0,1)}) {
            try { PhoneGpsPairingCode.payload(address, KEY); fail(); }
            catch (IllegalArgumentException expected) {}
        }
        try { PhoneGpsPairingCode.payload(ip(10,0,0,1), "not-a-secret"); fail(); }
        catch (IllegalArgumentException expected) {}
    }
}
