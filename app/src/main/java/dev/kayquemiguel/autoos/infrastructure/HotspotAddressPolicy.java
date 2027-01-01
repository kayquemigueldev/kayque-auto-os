package dev.kayquemiguel.autoos.infrastructure;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Narrow fallback policy for assigned downstream Wi-Fi hotspot addresses. */
final class HotspotAddressPolicy {
    private HotspotAddressPolicy() {}

    static boolean accepts(String name, InetAddress address) {
        if (name == null || !(address instanceof Inet4Address) || !address.isSiteLocalAddress())
            return false;
        if (name.matches("(?i)(wlan|swlan|wifi|softap|ap)[0-9]*(?::[0-9]+)?"))
            return true;
        // Some tethering implementations assign the legacy AP gateway to a bridge.
        // Do not use arbitrary bridge or Ethernet addresses in this fallback.
        return legacyGateway(address)
                && name.matches("(?i)(br|bridge|eth|lan|tether)[0-9]*(?::[0-9]+)?");
    }

    static List<InetAddress> ordered(List<InetAddress> candidates) {
        Set<InetAddress> ordered = new LinkedHashSet<>();
        // Prefer the observed legacy Android AP gateway, but only if discovered
        // on an eligible local interface; never synthesize a listener address.
        for (InetAddress address : candidates) if (legacyGateway(address)) ordered.add(address);
        ordered.addAll(candidates);
        return new ArrayList<>(ordered);
    }

    private static boolean legacyGateway(InetAddress address) {
        return "192.168.43.1".equals(address.getHostAddress());
    }
}
