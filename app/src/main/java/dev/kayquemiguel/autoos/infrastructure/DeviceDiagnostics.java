package dev.kayquemiguel.autoos.infrastructure;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.session.MediaSessionManager;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import java.util.List;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.util.DisplayMetrics;

import androidx.core.app.NotificationManagerCompat;

public final class DeviceDiagnostics {
    private final Context context;
    private final String playerSuggestions;

    public DeviceDiagnostics(Context context) {
        this.context = context;
        playerSuggestions = discoverPlayers(context);
    }

    private static String discoverPlayers(Context context) {
        try {
            List<dev.kayquemiguel.autoos.domain.AppEntry> candidates = BluetoothPlayerCatalog.suggestCandidates(
                    new BluetoothPlayerCatalog(context).findInstalled());
            if (candidates.isEmpty()) return "\nPlayers sugeridos: nenhum";
            StringBuilder report = new StringBuilder("\nPlayers sugeridos por nome: ").append(candidates.size());
            for (int i = 0; i < Math.min(candidates.size(), 6); i++) {
                dev.kayquemiguel.autoos.domain.AppEntry app = candidates.get(i);
                report.append("\n").append(MediaSourcePreferences.componentKey(app));
            }
            if (candidates.size() > 6) report.append("\nOutros candidatos: ").append(candidates.size() - 6);
            return report.toString();
        } catch (RuntimeException failure) {
            return "\nPlayers sugeridos: consulta indisponível";
        }
    }

    private String feature(String feature) {
        return context.getPackageManager().hasSystemFeature(feature) ? "Sim" : "Não";
    }

    public String device() {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        return Build.MANUFACTURER + " " + Build.MODEL + "\nHardware: " + Build.HARDWARE
                + "\nDispositivo: " + Build.DEVICE
                + "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + "\nÁrea disponível: " + metrics.widthPixels + " x " + metrics.heightPixels + " px"
                + "\nDensidade lógica: " + metrics.densityDpi + " dpi"
                + "\nGPS declarado: " + feature(PackageManager.FEATURE_LOCATION_GPS);
    }

    public boolean needsBluetoothPermission() {
        return Build.VERSION.SDK_INT >= 31
                && context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
                && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED;
    }

    public String bluetooth() {
        String info = "Bluetooth clássico declarado: " + feature(PackageManager.FEATURE_BLUETOOTH)
                + "\nBluetooth LE declarado: " + feature(PackageManager.FEATURE_BLUETOOTH_LE) + playerSuggestions;
        if (needsBluetoothPermission()) return info + "\nAdaptador: acesso necessário";
        try {
            BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            return info + "\nAdaptador: " + (adapter == null ? "Indisponível"
                    : adapter.isEnabled() ? "Ativado" : "Desativado");
        } catch (RuntimeException failure) { return info + "\nAdaptador: não foi possível consultar"; }
    }

    public String network() {
        try {
            ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
            Network active = manager == null ? null : manager.getActiveNetwork();
            NetworkCapabilities capabilities = active == null ? null : manager.getNetworkCapabilities(active);
            if (capabilities == null) return "Rede ativa: nenhuma";
            String transport = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
                    : capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Móvel"
                    : capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Ethernet"
                    : capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) ? "Bluetooth"
                    : "Outra";
            return "Rede ativa: " + transport + "\nInternet validada: "
                    + (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? "Sim" : "Não");
        } catch (RuntimeException failure) { return "Rede: não foi possível consultar"; }
    }

    public String media() {
        if (!NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.getPackageName()))
            return "Acesso à mídia: não concedido";
        try {
            MediaSessionManager manager = context.getSystemService(MediaSessionManager.class);
            if (manager == null) return "Serviço de mídia indisponível";
            List<MediaController> sessions = manager.getActiveSessions(new ComponentName(context, MediaAccessService.class));
            StringBuilder report = new StringBuilder("Acesso à mídia: concedido\nSessões disponíveis: ")
                    .append(sessions.size());
            for (int i = 0; i < Math.min(8, sessions.size()); i++) {
                MediaController controller = sessions.get(i);
                PlaybackState state = controller.getPlaybackState();
                report.append("\n").append(controller.getPackageName()).append(": ações ")
                        .append(state == null ? "não informadas" : "0x" + Long.toHexString(state.getActions()));
            }
            if (sessions.size() > 8) report.append("\nOutras sessões: ").append(sessions.size() - 8);
            return report.toString();
        } catch (RuntimeException failure) { return "Sessões de mídia: não foi possível consultar"; }
    }
}
