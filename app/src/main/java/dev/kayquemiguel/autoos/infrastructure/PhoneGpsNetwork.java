package dev.kayquemiguel.autoos.infrastructure;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class PhoneGpsNetwork {
    public static final String LOCAL_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK";

    private PhoneGpsNetwork() {}

    public static boolean needsPermission(Context context) {
        return Build.VERSION.SDK_INT >= 37 && context.checkSelfPermission(LOCAL_PERMISSION)
                != PackageManager.PERMISSION_GRANTED;
    }

    /** Bind only to IPv4 loopback plus local Wi-Fi/Ethernet/hotspot addresses. */
    public static List<InetAddress> addresses(Context context) {
        Set<InetAddress> result = new LinkedHashSet<>();
        try { result.add(InetAddress.getByAddress(new byte[]{127, 0, 0, 1})); }
        catch (UnknownHostException impossible) { throw new IllegalStateException(impossible); }
        if (needsPermission(context)) return new ArrayList<>(result);
        try {
            ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
            if (manager != null) for (Network network : manager.getAllNetworks()) {
                NetworkCapabilities caps = manager.getNetworkCapabilities(network);
                if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                        || (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) continue;
                LinkProperties links = manager.getLinkProperties(network);
                if (links == null) continue;
                for (LinkAddress link : links.getLinkAddresses()) {
                    InetAddress address = link.getAddress();
                    if (address instanceof Inet4Address && (address.isSiteLocalAddress() || address.isLinkLocalAddress()))
                        result.add(address);
                    if (result.size() >= 3) return new ArrayList<>(result);
                }
            }
        } catch (RuntimeException ignored) {}
        // Legacy Android tethering may not report its downstream AP through
        // ConnectivityManager. Only inspect assigned addresses as a fallback.
        if (result.size() == 1) addHotspotAddresses(result);
        return new ArrayList<>(result);
    }

    private static void addHotspotAddresses(Set<InetAddress> result) {
        List<InetAddress> candidates = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces == null) return;
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                try {
                    if (!iface.isUp() || iface.isLoopback() || iface.isPointToPoint()) continue;
                    Enumeration<InetAddress> addresses = iface.getInetAddresses();
                    while (addresses.hasMoreElements()) {
                        InetAddress address = addresses.nextElement();
                        if (HotspotAddressPolicy.accepts(iface.getName(), address)) candidates.add(address);
                    }
                } catch (SocketException | SecurityException ignored) {
                    // An unavailable interface must not prevent other candidates.
                }
            }
        } catch (SocketException | SecurityException ignored) {}
        for (InetAddress address : HotspotAddressPolicy.ordered(candidates)) {
            result.add(address);
            if (result.size() >= 3) break;
        }
    }

    public static String endpoints(Context context) {
        StringBuilder lines = new StringBuilder();
        for (InetAddress address : addresses(context)) {
            if (address.isLoopbackAddress()) continue;
            if (lines.length() > 0) lines.append("\n");
            lines.append(address.getHostAddress()).append(':').append(PhoneGpsProtocol.PORT);
        }
        return lines.length() == 0 ? "Sem IPv4 local Wi-Fi/Ethernet/hotspot" : lines.toString();
    }
}
