package dev.kayquemiguel.autoos;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsFix;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsProtocol;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsReceiver;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PhoneGpsProtocolInstrumentedTest {
    private static final InetAddress LOOPBACK;
    static {
        try { LOOPBACK = InetAddress.getByAddress(new byte[]{127, 0, 0, 1}); }
        catch (Exception impossible) { throw new AssertionError(impossible); }
    }

    private PhoneGpsFix fix(double speed, boolean demo) {
        return new PhoneGpsFix(0, 0, 5, speed, 0.5, 90, 0, demo);
    }

    @Test public void validatesSpeedAndPreservesZero() {
        assertEquals(Integer.valueOf(0), fix(0, false).speedKmh());
        assertEquals(Integer.valueOf(72), fix(20, false).speedKmh());
        assertNull(fix(-1, false).speedKmh());
        assertNull(new PhoneGpsFix(0, 0, 51, 20, 0.5, -1, 0, false).speedKmh());
        assertNull(new PhoneGpsFix(0, 0, 5, 20, 4, -1, 0, false).speedKmh());
    }

    @Test public void rejectsMalformedOrOldCoordinatesAndSpeed() {
        assertThrows(IllegalArgumentException.class, () -> new PhoneGpsFix(91, 0, 5, 10, 1, 0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new PhoneGpsFix(0, 181, 5, 10, 1, 0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> fix(Double.NaN, false));
        assertThrows(IllegalArgumentException.class, () -> fix(101, false));
        assertThrows(IllegalArgumentException.class, () -> new PhoneGpsFix(0, 0, 5, 10, 1, 0, 5000, false));
    }

    @Test public void roundTripRetainsLocationSpeedAgeAndSimulationFlag() throws Exception {
        byte[] key = PhoneGpsProtocol.random16();
        PhoneGpsFix original = new PhoneGpsFix(12.25, -34.5, 6, 20, 0.4, 180, 300, true);
        String encoded = PhoneGpsProtocol.encode(key, 1, original);
        PhoneGpsFix decoded = PhoneGpsProtocol.decode(key, 0, encoded);
        assertEquals(12.25, decoded.latitude, 0);
        assertEquals(-34.5, decoded.longitude, 0);
        assertEquals(180, decoded.courseDegrees, 0);
        assertEquals(300, decoded.ageMillis);
        assertEquals(Integer.valueOf(72), decoded.speedKmh());
        assertTrue(decoded.simulated);
    }

    @Test public void tamperingWrongKeyAndReplayAreRejected() throws Exception {
        byte[] key = PhoneGpsProtocol.random16();
        String frame = PhoneGpsProtocol.encode(key, 7, fix(20, false));
        char end = frame.charAt(frame.length() - 1);
        String tampered = frame.substring(0, frame.length() - 1) + (end == '0' ? '1' : '0');
        assertThrows(GeneralSecurityException.class, () -> PhoneGpsProtocol.decode(key, 0, tampered));
        assertThrows(GeneralSecurityException.class, () -> PhoneGpsProtocol.decode(PhoneGpsProtocol.random16(), 0, frame));
        assertThrows(GeneralSecurityException.class, () -> PhoneGpsProtocol.decode(key, 7, frame));
    }

    @Test public void handshakeProofSeparatesRolesAndSessionKeys() throws Exception {
        byte[] secret = PhoneGpsProtocol.random16(), server = PhoneGpsProtocol.random16();
        byte[] client = PhoneGpsProtocol.random16();
        assertFalse(PhoneGpsProtocol.verify(PhoneGpsProtocol.proof(secret, "server", server, client),
                PhoneGpsProtocol.proof(secret, "client", server, client)));
        assertFalse(Arrays.equals(PhoneGpsProtocol.sessionKey(secret, server, client),
                PhoneGpsProtocol.sessionKey(secret, server, PhoneGpsProtocol.random16())));
        assertTrue(PhoneGpsProtocol.verify(PhoneGpsProtocol.proof(secret, "client", server, client),
                PhoneGpsProtocol.proof(secret, "client", server, client)));
    }

    @Test public void boundsAsciiFramesAndRejectsWildcardBinding() throws Exception {
        byte[] longLine = new byte[257];
        Arrays.fill(longLine, (byte) 'x');
        assertThrows(IOException.class, () -> PhoneGpsProtocol.readLine(new ByteArrayInputStream(longLine)));
        assertThrows(IllegalArgumentException.class, () -> new PhoneGpsReceiver(
                Collections.singletonList(InetAddress.getByAddress(new byte[4])), 0,
                PhoneGpsProtocol.random16(), System::nanoTime));
    }

    private PhoneGpsReceiver receiver(byte[] secret, PhoneGpsReceiver.Clock clock) throws Exception {
        PhoneGpsReceiver receiver = new PhoneGpsReceiver(Collections.singletonList(LOOPBACK), 0, secret, clock);
        receiver.start();
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (receiver.boundPort(LOOPBACK) < 0 && System.nanoTime() < deadline) Thread.sleep(20);
        if (receiver.boundPort(LOOPBACK) < 0) {
            receiver.close();
            fail("Loopback listener did not bind");
        }
        return receiver;
    }

    private Socket connect(PhoneGpsReceiver receiver) throws IOException {
        Socket socket = new Socket(LOOPBACK, receiver.boundPort(LOOPBACK));
        socket.setSoTimeout(3000);
        return socket;
    }

    private String send(Socket socket, byte[] key, long sequence, PhoneGpsFix fix) throws Exception {
        String frame = PhoneGpsProtocol.encode(key, sequence, fix);
        PhoneGpsProtocol.writeLine(socket.getOutputStream(), frame);
        assertEquals("OK", PhoneGpsProtocol.readLine(socket.getInputStream()));
        return frame;
    }

    private void awaitCleared(PhoneGpsReceiver receiver) throws InterruptedException {
        long deadline = System.nanoTime() + 3_000_000_000L;
        while ((receiver.latest() != null || receiver.isAuthenticated()) && System.nanoTime() < deadline)
            Thread.sleep(20);
        assertFalse(receiver.isAuthenticated());
        assertNull(receiver.latest());
    }

    @Test public void authenticatedSocketPublishesAndDisconnectImmediatelyClears() throws Exception {
        byte[] secret = PhoneGpsProtocol.random16();
        try (PhoneGpsReceiver receiver = receiver(secret, System::nanoTime)) {
            try (Socket socket = connect(receiver)) {
                byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
                send(socket, key, 1, fix(20, true));
                assertEquals(Integer.valueOf(72), receiver.latest().fix.speedKmh());
                assertTrue(receiver.latest().fix.simulated);
            }
            awaitCleared(receiver);
        }
    }

    @Test public void wrongSecretCannotPublishAndLegitimateSenderCanReconnect() throws Exception {
        byte[] secret = PhoneGpsProtocol.random16();
        try (PhoneGpsReceiver receiver = receiver(secret, System::nanoTime)) {
            try (Socket socket = connect(receiver)) {
                boolean rejected = false;
                try {
                    PhoneGpsProtocol.clientHandshake(PhoneGpsProtocol.random16(), socket.getInputStream(), socket.getOutputStream());
                } catch (IOException | GeneralSecurityException expected) { rejected = true; }
                assertTrue(rejected);
                assertNull(receiver.latest());
            }
            try (Socket socket = connect(receiver)) {
                byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
                send(socket, key, 1, fix(10, false));
                assertEquals(Integer.valueOf(36), receiver.latest().fix.speedKmh());
            }
        }
    }

    @Test public void replayDisconnectsAndOldFrameFailsUnderNewHandshake() throws Exception {
        byte[] secret = PhoneGpsProtocol.random16();
        try (PhoneGpsReceiver receiver = receiver(secret, System::nanoTime)) {
            String old;
            try (Socket socket = connect(receiver)) {
                byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
                old = send(socket, key, 1, fix(20, false));
                PhoneGpsProtocol.writeLine(socket.getOutputStream(), old);
                assertThrows(IOException.class, () -> PhoneGpsProtocol.readLine(socket.getInputStream()));
            }
            awaitCleared(receiver);
            try (Socket socket = connect(receiver)) {
                PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
                PhoneGpsProtocol.writeLine(socket.getOutputStream(), old);
                assertThrows(IOException.class, () -> PhoneGpsProtocol.readLine(socket.getInputStream()));
            }
            awaitCleared(receiver);
        }
    }

    @Test public void elapsedTimeExpiresReadingEvenWhenSocketIsStillOpen() throws Exception {
        AtomicLong time = new AtomicLong(10_000_000_000L);
        byte[] secret = PhoneGpsProtocol.random16();
        try (PhoneGpsReceiver receiver = receiver(secret, time::get);
             Socket socket = connect(receiver)) {
            byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
            send(socket, key, 1, new PhoneGpsFix(0, 0, 5, 10, 1, -1, 500, false));
            assertNotNull(receiver.latest());
            time.addAndGet(4_499_000_000L);
            assertNotNull(receiver.latest());
            time.addAndGet(1_000_000L);
            assertNull(receiver.latest());
        }
    }

    @Test public void tripMetadataIdentifiesObservationAndConnection() throws Exception {
        AtomicLong time = new AtomicLong(10_000_000_000L);
        byte[] secret = PhoneGpsProtocol.random16();
        try (PhoneGpsReceiver receiver = receiver(secret, time::get)) {
            Object previousConnection;
            try (Socket socket = connect(receiver)) {
                byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
                send(socket, key, 1, new PhoneGpsFix(0, 0, 5, 10, 1, -1, 500, false));
                PhoneGpsReceiver.Received first = receiver.latest();
                assertEquals(1L, first.sequence);
                assertEquals(9_500_000_000L, first.observationNanos());
                previousConnection = first.connectionId;
                time.addAndGet(1_000_000_000L);
                send(socket, key, 2, fix(10, false));
                assertSame(previousConnection, receiver.latest().connectionId);
                assertEquals(2L, receiver.latest().sequence);
            }
            awaitCleared(receiver);
            try (Socket socket = connect(receiver)) {
                byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
                send(socket, key, 1, fix(10, false));
                assertNotSame(previousConnection, receiver.latest().connectionId);
                assertEquals(1L, receiver.latest().sequence);
            }
        }
    }

    @Test public void closingReceiverClearsReadingAndStopsListening() throws Exception {
        byte[] secret = PhoneGpsProtocol.random16();
        try (PhoneGpsReceiver receiver = receiver(secret, System::nanoTime);
             Socket socket = connect(receiver)) {
            byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
            send(socket, key, 1, fix(20, false));
            receiver.close();
            assertNull(receiver.latest());
            assertFalse(receiver.isListening());
            assertFalse(receiver.isAuthenticated());
        }
    }
}
