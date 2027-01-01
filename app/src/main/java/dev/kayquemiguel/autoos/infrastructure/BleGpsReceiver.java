package dev.kayquemiguel.autoos.infrastructure;

import android.Manifest;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.provider.Settings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

/** Experimental GATT central: the iPhone advertises; Android only scans and connects. */
@SuppressWarnings("MissingPermission")
public final class BleGpsReceiver {
    private static final UUID RX = UUID.fromString("8217a001-539d-4867-ae35-7711ea9b7a01");
    private static final UUID TX = UUID.fromString("8217a002-539d-4867-ae35-7711ea9b7a01");
    private static final UUID CCC = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final Context context;
    private final UUID serviceId;
    private final byte[] secret;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<byte[]> outgoing = new ArrayDeque<>();
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic rx, tx;
    private BleGpsSession session;
    private boolean closed, subscribed, writing;
    private volatile PhoneGpsReceiver.Received latest;
    private volatile String status = "Iniciando Bluetooth";
    private final Runnable retry = this::scan;
    private final Runnable scanTimeout = () -> retry("Abra o Companion para conectar", 5000);
    private final Runnable ioTimeout = () -> retry("BLE sem resposta - abra o Companion", 8000);

    public BleGpsReceiver(Context context, UUID serviceId, byte[] secret) {
        this.context = context.getApplicationContext();
        this.serviceId = serviceId;
        this.secret = secret.clone();
    }
    public static boolean needsPermission(Context c) {
        for (String permission : permissions())
            if (c.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return true;
        return false;
    }
    public static String[] permissions() {
        return Build.VERSION.SDK_INT >= 31
                ? new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN}
                : new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION};
    }
    public static String capability(Context c) {
        if (needsPermission(c)) return "Autorize Bluetooth e localizacao para buscar o iPhone";
        try {
            BluetoothManager manager = c.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) return "Bluetooth desligado ou indisponivel";
            if (!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
                    || adapter.getBluetoothLeScanner() == null)
                return "Central sem scanner Bluetooth LE disponivel";
            if (Build.VERSION.SDK_INT < 31) {
                LocationManager location = c.getSystemService(LocationManager.class);
                if (Build.VERSION.SDK_INT >= 28 ? location == null || !location.isLocationEnabled()
                        : Settings.Secure.getInt(c.getContentResolver(), Settings.Secure.LOCATION_MODE,
                        Settings.Secure.LOCATION_MODE_OFF) == Settings.Secure.LOCATION_MODE_OFF)
                    return "Ative a localizacao da central para buscar Bluetooth LE";
            }
            return null;
        } catch (RuntimeException e) { return "Bluetooth indisponivel"; }
    }
    public PhoneGpsReceiver.Received latest() { return latest; }
    public String status() { return status; }
    public void start() { scan(); }

    private void scan() {
        if (closed || gatt != null || scanCallback != null) return;
        handler.removeCallbacks(retry);
        String problem = capability(context);
        if (problem != null) { status = problem; handler.postDelayed(retry, 12000); return; }
        try {
            scanner = context.getSystemService(BluetoothManager.class).getAdapter().getBluetoothLeScanner();
            ScanCallback attempt = new ScanCallback() {
                @Override public void onScanResult(int type, ScanResult result) {
                    handler.post(() -> {
                        if (closed || scanCallback != this || result == null || result.getScanRecord() == null
                                || result.getScanRecord().getServiceUuids() == null
                                || !result.getScanRecord().getServiceUuids().contains(new ParcelUuid(serviceId))) return;
                        connect(result.getDevice());
                    });
                }
                @Override public void onScanFailed(int code) {
                    handler.post(() -> { if (scanCallback == this) retry("Scanner BLE falhou (" + code + ")", 12000); });
                }
            };
            scanCallback = attempt;
            scanner.startScan(Collections.singletonList(new ScanFilter.Builder()
                            .setServiceUuid(new ParcelUuid(serviceId)).build()),
                    new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), attempt);
            status = "Buscando iPhone - abra o Companion";
            handler.postDelayed(scanTimeout, 20000);
        } catch (RuntimeException e) { retry("Falha ao buscar BLE", 12000); }
    }
    private void stopScan() {
        handler.removeCallbacks(scanTimeout);
        ScanCallback previous = scanCallback;
        scanCallback = null;
        try { if (scanner != null && previous != null) scanner.stopScan(previous); } catch (RuntimeException ignored) {}
        scanner = null;
    }
    private void connect(BluetoothDevice device) {
        stopScan();
        try {
            status = "Conectando ao iPhone";
            gatt = device.connectGatt(context, false, callbacks, BluetoothDevice.TRANSPORT_LE);
            if (gatt == null) retry("Conexao BLE indisponivel", 8000);
            else arm(15000);
        } catch (RuntimeException e) { retry("Conexao BLE falhou", 8000); }
    }
    private boolean current(BluetoothGatt link) { return !closed && gatt == link; }
    private final BluetoothGattCallback callbacks = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt link, int result, int state) {
            handler.post(() -> {
                if (!current(link)) return;
                if (result != BluetoothGatt.GATT_SUCCESS || state == BluetoothProfile.STATE_DISCONNECTED) {
                    retry("BLE desconectado - abra o Companion", 8000); return;
                }
                if (state != BluetoothProfile.STATE_CONNECTED) return;
                try { if (!link.discoverServices()) retry("Servico BLE indisponivel", 8000); else arm(12000); }
                catch (RuntimeException e) { retry("Falha no servico BLE", 8000); }
            });
        }
        @Override public void onServicesDiscovered(BluetoothGatt link, int result) {
            handler.post(() -> {
                if (!current(link)) return;
                try {
                    BluetoothGattService service = link.getService(serviceId);
                    rx = service == null ? null : service.getCharacteristic(RX);
                    tx = service == null ? null : service.getCharacteristic(TX);
                    BluetoothGattDescriptor descriptor = tx == null ? null : tx.getDescriptor(CCC);
                    if (result != BluetoothGatt.GATT_SUCCESS || rx == null || tx == null || descriptor == null
                            || (rx.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) == 0
                            || (tx.getProperties() & BluetoothGattCharacteristic.PROPERTY_INDICATE) == 0
                            || !link.setCharacteristicNotification(tx, true)) {
                        retry("Companion BLE incompativel", 8000); return;
                    }
                    boolean ok;
                    if (Build.VERSION.SDK_INT >= 33)
                        ok = link.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_INDICATION_VALUE) == 0;
                    else {
                        descriptor.setValue(BluetoothGattDescriptor.ENABLE_INDICATION_VALUE);
                        ok = link.writeDescriptor(descriptor);
                    }
                    if (!ok) retry("Falha na assinatura BLE", 8000); else arm(12000);
                } catch (RuntimeException e) { retry("Falha na assinatura BLE", 8000); }
            });
        }
        @Override public void onDescriptorWrite(BluetoothGatt link, BluetoothGattDescriptor d, int result) {
            handler.post(() -> {
                if (!current(link)) return;
                if (result != BluetoothGatt.GATT_SUCCESS || !CCC.equals(d.getUuid()) || d.getCharacteristic() != tx || subscribed) {
                    retry("Assinatura BLE recusada", 8000); return;
                }
                subscribed = true;
                session = new BleGpsSession(secret);
                status = "BLE conectado - autenticando";
                arm(12000);
                send(session.hello());
            });
        }
        @Override public void onCharacteristicChanged(BluetoothGatt link, BluetoothGattCharacteristic c) {
            byte[] value = c.getValue();
            received(link, c, value == null ? null : value.clone());
        }
        @Override public void onCharacteristicChanged(BluetoothGatt link, BluetoothGattCharacteristic c, byte[] value) {
            received(link, c, value == null ? null : value.clone());
        }
        @Override public void onCharacteristicWrite(BluetoothGatt link, BluetoothGattCharacteristic c, int result) {
            handler.post(() -> {
                if (!current(link)) return;
                if (!writing || c != rx || result != BluetoothGatt.GATT_SUCCESS) {
                    retry("Escrita BLE falhou", 8000); return;
                }
                writing = false;
                pump();
                settleDeadline();
            });
        }
    };
    private void received(BluetoothGatt link, BluetoothGattCharacteristic c, byte[] bytes) {
        handler.post(() -> {
            if (!current(link)) return;
            if (!subscribed || c != tx || session == null) { retry("Canal BLE invalido", 8000); return; }
            try {
                String reply = session.accept(bytes, SystemClock.elapsedRealtimeNanos());
                if (reply != null) {
                    latest = session.latest();
                    status = "BLE autenticado - aguardando GPS";
                    send(reply);
                }
                settleDeadline();
            } catch (Exception e) { retry("Autenticacao ou leitura BLE invalida", 8000); }
        });
    }
    private void send(String line) {
        byte[] data = (line + "\n").getBytes(StandardCharsets.US_ASCII);
        if (data.length > 257 || outgoing.size() + (data.length + 19) / 20 > 16) {
            retry("Fila BLE cheia", 8000); return;
        }
        for (int offset = 0; offset < data.length; offset += 20)
            outgoing.add(Arrays.copyOfRange(data, offset, Math.min(offset+20, data.length)));
        pump();
    }
    private void pump() {
        if (closed || gatt == null || writing || outgoing.isEmpty()) return;
        byte[] chunk = outgoing.remove();
        try {
            writing = true;
            boolean ok;
            if (Build.VERSION.SDK_INT >= 33)
                ok = gatt.writeCharacteristic(rx, chunk, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == 0;
            else {
                rx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                rx.setValue(chunk);
                ok = gatt.writeCharacteristic(rx);
            }
            if (!ok) retry("Escrita BLE indisponivel", 8000);
        } catch (RuntimeException e) { retry("Falha ao enviar BLE", 8000); }
    }
    private void arm(long ms) { handler.removeCallbacks(ioTimeout); handler.postDelayed(ioTimeout, ms); }
    private void settleDeadline() {
        if (session == null) return;
        if (!session.authenticated() || session.hasPartialLine() || writing || !outgoing.isEmpty()) arm(12000);
        else handler.removeCallbacks(ioTimeout); // No GPS does not mean the GATT link is broken.
    }
    private void resetLink() {
        handler.removeCallbacks(ioTimeout);
        BluetoothGatt previous = gatt;
        gatt = null; session = null; rx = tx = null; subscribed = writing = false;
        latest = null; outgoing.clear();
        if (previous != null) {
            try { previous.disconnect(); } catch (RuntimeException ignored) {}
            try { previous.close(); } catch (RuntimeException ignored) {}
        }
    }
    private void retry(String message, long delay) {
        stopScan(); resetLink(); handler.removeCallbacks(retry);
        if (!closed) { status = message; handler.postDelayed(retry, delay); }
    }
    public void close() {
        closed = true;
        handler.removeCallbacks(retry);
        stopScan(); resetLink();
    }
}
