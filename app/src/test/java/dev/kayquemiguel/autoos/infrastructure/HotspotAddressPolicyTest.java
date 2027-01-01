package dev.kayquemiguel.autoos.infrastructure;

import org.junit.Test;
import java.net.InetAddress;
import java.util.Arrays;
import static org.junit.Assert.*;

public class HotspotAddressPolicyTest {
    private InetAddress ip(String value) throws Exception {
        return InetAddress.getByName(value);
    }

    @Test public void acceptsPrivateWifiAndApAddresses() throws Exception {
        for (String name : Arrays.asList("wlan0", "ap0", "swlan0", "softap0", "wifi0", "wlan0:1"))
            assertTrue(name, HotspotAddressPolicy.accepts(name, ip("192.168.43.1")));
        assertTrue(HotspotAddressPolicy.accepts("ap1", ip("172.22.1.1")));
        assertTrue(HotspotAddressPolicy.accepts("wlan1", ip("10.0.0.1")));
    }

    @Test public void acceptsLegacyGatewayOnKnownBridgeOnly() throws Exception {
        for (String name : Arrays.asList("br0", "bridge0", "eth0", "lan0", "tether0"))
            assertTrue(name, HotspotAddressPolicy.accepts(name, ip("192.168.43.1")));
        assertFalse(HotspotAddressPolicy.accepts("br0", ip("192.168.2.1")));
        assertFalse(HotspotAddressPolicy.accepts("unknown0", ip("192.168.43.1")));
    }

    @Test public void rejectsCellularVpnAndUnrelatedInterfaces() throws Exception {
        for (String name : Arrays.asList("rmnet0", "tun0", "ppp0", "p2p0", "lo", "dummy0", "veth0", "wg0"))
            assertFalse(name, HotspotAddressPolicy.accepts(name, ip("192.168.43.1")));
        assertFalse(HotspotAddressPolicy.accepts(null, ip("192.168.43.1")));
    }

    @Test public void rejectsNonPrivateOrNonIpv4Addresses() throws Exception {
        for (String address : Arrays.asList("0.0.0.0", "127.0.0.1", "8.8.8.8", "169.254.0.1", "224.0.0.1", "::1", "fd00::1"))
            assertFalse(address, HotspotAddressPolicy.accepts("wlan0", ip(address)));
        assertFalse(HotspotAddressPolicy.accepts("wlan0", null));
    }

    @Test public void prefersObservedGatewayAndDeduplicatesWithoutInventingIt() throws Exception {
        InetAddress other = ip("10.0.0.1");
        InetAddress gateway = ip("192.168.43.1");
        assertEquals(Arrays.asList(gateway, other),
                HotspotAddressPolicy.ordered(Arrays.asList(other, gateway, other, gateway)));
        assertEquals(Arrays.asList(other), HotspotAddressPolicy.ordered(Arrays.asList(other)));
        assertTrue(HotspotAddressPolicy.ordered(Arrays.asList()).isEmpty());
    }
}
