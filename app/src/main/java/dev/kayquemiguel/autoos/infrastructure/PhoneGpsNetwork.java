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
import java.net.UnknownHostException;
import java.util.ArrayList;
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

    /** Bind only to IPv4 loopback plus private addresses of Wi-Fi/Ethernet networks. */
    public static List<InetAddress> addresses(Context context) {
        Set<InetAddress> result = new LinkedHashSet<>();
        try { result.add(InetAddress.getByAddress(new byte[]{127, 0, 0, 1})); }
        catch (UnknownHostException impossible) { throw new IllegalStateException(impossible); }
        if (needsPermission(context)) return new ArrayList<>(result);
        try {
            ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
            if (manager == null) return new ArrayList<>(result);
            for (Network network : manager.getAllNetworks()) {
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
        return new ArrayList<>(result);
    }

    public static String endpoints(Context context) {
        StringBuilder lines = new StringBuilder();
        for (InetAddress address : addresses(context)) {
            if (address.isLoopbackAddress()) continue;
            if (lines.length() > 0) lines.append("\n");
            lines.append(address.getHostAddress()).append(':').append(PhoneGpsProtocol.PORT);
        }
        return lines.length() == 0 ? "Sem IPv4 local Wi-Fi/Ethernet" : lines.toString();
    }
}
