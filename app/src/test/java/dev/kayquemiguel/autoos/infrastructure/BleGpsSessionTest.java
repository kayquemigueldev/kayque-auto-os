package dev.kayquemiguel.autoos.infrastructure;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.UUID;
import static org.junit.Assert.*;

public class BleGpsSessionTest {
    private final byte[] secret = PhoneGpsProtocol.random16();
    private final byte[] client = PhoneGpsProtocol.random16();

    private String send(BleGpsSession session, String line) throws Exception {
        byte[] all = (line + "\n").getBytes(StandardCharsets.US_ASCII);
        String result = null;
        for (int i = 0; i < all.length; i += 20) {
            String reply = session.accept(Arrays.copyOfRange(all,i,Math.min(i+20,all.length)),1000000000L+i);
            if (i + 20 < all.length) assertNull(reply);
            else result = reply;
        }
        return result;
    }

    @Test public void encryptedReadingAndReplayRejection() throws Exception {
        BleGpsSession session = new BleGpsSession(secret);
        byte[] server = PhoneGpsProtocol.unhex(session.hello().split(" ")[1],16);
        assertNull(session.latest());
        assertFalse(session.authenticated());
        String reply = send(session,"AUTH " + PhoneGpsProtocol.hex(client) + " " +
            PhoneGpsProtocol.hex(PhoneGpsProtocol.proof(secret,"client",server,client)));
        assertEquals("AUTHOK " + PhoneGpsProtocol.hex(PhoneGpsProtocol.proof(secret,"server",server,client)), reply);
        assertTrue(session.authenticated());
        byte[] key = PhoneGpsProtocol.sessionKey(secret,server,client);
        PhoneGpsFix fix = new PhoneGpsFix(-27.0,-49.0,12,10,1,90,200,false);
        String frame = PhoneGpsProtocol.encode(key,1,fix);
        assertEquals("OK",send(session,frame));
        assertEquals(Integer.valueOf(36),session.latest().fix.speedKmh());
        assertEquals(1,session.latest().sequence);
        try { send(session,frame); fail("Replay accepted"); }
        catch (GeneralSecurityException expected) {}
    }

    @Test public void wrongKeyRejectedBeforeLocation() throws Exception {
        BleGpsSession session = new BleGpsSession(secret);
        byte[] server = PhoneGpsProtocol.unhex(session.hello().split(" ")[1],16);
        String auth = "AUTH " + PhoneGpsProtocol.hex(client) + " " +
            PhoneGpsProtocol.hex(PhoneGpsProtocol.proof(new byte[16],"client",server,client));
        try { send(session,auth); fail("Wrong key accepted"); }
        catch (GeneralSecurityException expected) {}
        assertNull(session.latest());
        assertFalse(session.authenticated());
    }

    @Test public void fragmentLimitAndMalformedLine() throws Exception {
        BleGpsSession session = new BleGpsSession(secret);
        try { session.accept(new byte[21],0); fail("Oversize accepted"); }
        catch (GeneralSecurityException expected) {}
        try { session.accept(new byte[]{'A',10,'B'},0); fail("Coalesced data accepted"); }
        catch (GeneralSecurityException expected) {}
    }

    @Test public void partialFrameIsVisibleToTransportWatchdog() throws Exception {
        BleGpsSession session = new BleGpsSession(secret);
        byte[] server = PhoneGpsProtocol.unhex(session.hello().split(" ")[1],16);
        assertFalse(session.hasPartialLine());
        byte[] auth = ("AUTH " + PhoneGpsProtocol.hex(client) + " " +
                PhoneGpsProtocol.hex(PhoneGpsProtocol.proof(secret,"client",server,client)) + "\n")
                .getBytes(StandardCharsets.US_ASCII);
        assertNull(session.accept(Arrays.copyOfRange(auth,0,20),100));
        assertTrue(session.hasPartialLine());
        String reply = null;
        for (int i=20;i<auth.length;i+=20)
            reply=session.accept(Arrays.copyOfRange(auth,i,Math.min(i+20,auth.length)),100+i);
        assertTrue(reply.startsWith("AUTHOK "));
        assertTrue(session.authenticated());
        assertFalse(session.hasPartialLine());
        assertNull(session.latest());
    }

    @Test public void qrInvitationMatchesSwift() {
        String id = "4f5a9231-4f2e-4e0c-8677-b6690bf9eea1";
        String key = "0123456789abcdef0123456789abcdef";
        assertEquals("KAOSBLE2|" + id + "|" + key, PhoneGpsPairingCode.blePayload(UUID.fromString(id),key));
    }
}
