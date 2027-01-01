package dev.kayquemiguel.autoos.infrastructure;

import android.Manifest;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.UUID;

/** Single authenticated BLE peripheral. Never manipulates classic Bluetooth or system radio state. */
public final class BleGpsReceiver {
    private static final UUID RX = UUID.fromString("8217a001-539d-4867-ae35-7711ea9b7a01");
    private static final UUID TX = UUID.fromString("8217a002-539d-4867-ae35-7711ea9b7a01");
    private static final UUID CCC = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final Context context;
    private final UUID serviceId;
    private final byte[] secret;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<byte[]> outgoing = new ArrayDeque<>();
    private BluetoothGattServer server;
    private BluetoothLeAdvertiser advertiser;
    private BluetoothGattCharacteristic tx;
    private BluetoothDevice peer;
    private BleGpsSession session;
    private boolean closed, subscribed, sending;
    private volatile PhoneGpsReceiver.Received latest;
    private volatile String status = "Iniciando Bluetooth";
    private final Runnable startupTimeout = () -> { if (!closed) error("BLE nao respondeu ao iniciar"); };
    private final Runnable timeout = () -> { if (peer != null) disconnect(); };

    public BleGpsReceiver(Context context, UUID serviceId, byte[] secret) {
        this.context = context.getApplicationContext();
        this.serviceId = serviceId;
        this.secret = secret.clone();
    }
    public static boolean needsPermission(Context c) {
        return Build.VERSION.SDK_INT >= 31 && (c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED || c.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)
                != PackageManager.PERMISSION_GRANTED);
    }
    public static String capability(Context c) {
        if (needsPermission(c)) return "Autorizar Bluetooth";
        try {
            BluetoothManager manager = c.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) return "Bluetooth desligado ou indisponivel";
            if (!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
                    || !adapter.isMultipleAdvertisementSupported() || adapter.getBluetoothLeAdvertiser() == null)
                return "Central sem suporte a transmissao BLE (advertising)";
            return null;
        } catch (RuntimeException e) { return "Bluetooth indisponivel"; }
    }
    public PhoneGpsReceiver.Received latest() { return latest; }
    public String status() { return status; }
    public void start() {
        String problem = capability(context);
        if (problem != null) { status = problem; return; }
        try {
            BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            advertiser = manager.getAdapter().getBluetoothLeAdvertiser();
            server = manager.openGattServer(context, callbacks);
            if (server == null) { error("Servidor BLE indisponivel"); return; }
            BluetoothGattService service = new BluetoothGattService(serviceId, BluetoothGattService.SERVICE_TYPE_PRIMARY);
            BluetoothGattCharacteristic rx = new BluetoothGattCharacteristic(RX,
                    BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE);
            tx = new BluetoothGattCharacteristic(TX, BluetoothGattCharacteristic.PROPERTY_INDICATE,
                    BluetoothGattCharacteristic.PERMISSION_READ);
            tx.addDescriptor(new BluetoothGattDescriptor(CCC,
                    BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE));
            service.addCharacteristic(rx);
            service.addCharacteristic(tx);
            if (!server.addService(service)) error("Servico BLE indisponivel");
            else handler.postDelayed(startupTimeout, 10000);
        } catch (RuntimeException e) { error("Falha ao iniciar BLE"); }
    }
    private final AdvertiseCallback advertising = new AdvertiseCallback() {
        @Override public void onStartSuccess(AdvertiseSettings s) {
            handler.post(() -> {
                handler.removeCallbacks(startupTimeout);
                if (!closed && peer == null) status = "BLE pronto - aguardando iPhone";
            });
        }
        @Override public void onStartFailure(int code) {
            handler.post(() -> { if (!closed) error("BLE advertising falhou (" + code + ")"); });
        }
    };
    private final BluetoothGattServerCallback callbacks = new BluetoothGattServerCallback() {
        @Override public void onServiceAdded(int result, BluetoothGattService service) {
            handler.post(() -> {
                if (closed) return;
                if (result != BluetoothGatt.GATT_SUCCESS || !serviceId.equals(service.getUuid())) {
                    error("Servico BLE indisponivel"); return;
                }
                try {
                    advertiser.startAdvertising(new AdvertiseSettings.Builder()
                            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                            .setConnectable(true).build(),
                            new AdvertiseData.Builder().addServiceUuid(new ParcelUuid(serviceId)).build(), advertising);
                } catch (RuntimeException e) { error("Falha ao anunciar BLE"); }
            });
        }
        @Override public void onConnectionStateChange(BluetoothDevice device, int result, int state) {
            handler.post(() -> {
                if (closed) return;
                if (state == BluetoothProfile.STATE_CONNECTED && result == BluetoothGatt.GATT_SUCCESS) {
                    if (peer != null) { if (!peer.equals(device)) cancel(device); return; }
                    peer = device;
                    session = new BleGpsSession(secret);
                    status = "BLE conectado - autenticando";
                    arm(12000);
                } else if (device.equals(peer)) reset();
            });
        }
        @Override public void onDescriptorReadRequest(BluetoothDevice d, int id, int offset, BluetoothGattDescriptor descriptor) {
            handler.post(() -> respond(d,id, d.equals(peer) && CCC.equals(descriptor.getUuid()) && offset == 0
                    ? BluetoothGatt.GATT_SUCCESS : BluetoothGatt.GATT_FAILURE,
                    subscribed ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE : BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE));
        }
        @Override public void onDescriptorWriteRequest(BluetoothDevice d, int id, BluetoothGattDescriptor descriptor,
                                                       boolean prepared, boolean response, int offset, byte[] value) {
            byte[] copy = value == null ? null : value.clone();
            handler.post(() -> {
                if (closed) return;
                boolean valid = d.equals(peer) && !prepared && offset == 0 && CCC.equals(descriptor.getUuid())
                        && Arrays.equals(copy, BluetoothGattDescriptor.ENABLE_INDICATION_VALUE) && !subscribed;
                if (response) respond(d,id,valid ? BluetoothGatt.GATT_SUCCESS : BluetoothGatt.GATT_FAILURE,null);
                if (valid) { subscribed = true; send(session.hello()); }
                else if (d.equals(peer)) disconnect();
            });
        }
        @Override public void onCharacteristicWriteRequest(BluetoothDevice d, int id, BluetoothGattCharacteristic c,
                                                           boolean prepared, boolean response, int offset, byte[] value) {
            byte[] copy = value == null ? null : value.clone();
            handler.post(() -> {
                if (closed) return;
                if (!d.equals(peer) || !subscribed || prepared || offset != 0 || !RX.equals(c.getUuid())) {
                    if (response) respond(d,id,BluetoothGatt.GATT_FAILURE,null);
                    if (d.equals(peer)) disconnect();
                    return;
                }
                try {
                    String reply = session.accept(copy, SystemClock.elapsedRealtimeNanos());
                    if (response) respond(d,id,BluetoothGatt.GATT_SUCCESS,null);
                    if (reply != null) {
                        latest = session.latest();
                        status = "BLE autenticado - aguardando GPS";
                        arm(6000);
                        send(reply);
                    }
                } catch (Exception e) {
                    if (response) respond(d,id,BluetoothGatt.GATT_FAILURE,null);
                    disconnect();
                }
            });
        }
        @Override public void onNotificationSent(BluetoothDevice d, int result) {
            handler.post(() -> {
                if (closed || !d.equals(peer) || !sending) return;
                sending = false;
                if (result != BluetoothGatt.GATT_SUCCESS) disconnect();
                else pump();
            });
        }
    };
    private void respond(BluetoothDevice device, int id, int result, byte[] value) {
        if (closed || server == null) return;
        try { server.sendResponse(device,id,result,0,value); } catch (RuntimeException ignored) { }
    }
    private void send(String line) {
        if (outgoing.size() > 16) { disconnect(); return; }
        byte[] bytes = (line + "\n").getBytes(StandardCharsets.US_ASCII);
        for (int offset = 0; offset < bytes.length; offset += 20)
            outgoing.add(Arrays.copyOfRange(bytes,offset,Math.min(offset+20,bytes.length)));
        pump();
    }
    private void pump() {
        if (closed || sending || peer == null || outgoing.isEmpty()) return;
        byte[] chunk = outgoing.remove();
        try {
            sending = true;
            boolean ok;
            if (Build.VERSION.SDK_INT >= 33)
                ok = server.notifyCharacteristicChanged(peer,tx,true,chunk) == 0;
            else {
                tx.setValue(chunk);
                ok = server.notifyCharacteristicChanged(peer,tx,true);
            }
            if (!ok) disconnect();
        } catch (RuntimeException e) { disconnect(); }
    }
    private void arm(long ms) { handler.removeCallbacks(timeout); handler.postDelayed(timeout,ms); }
    private void cancel(BluetoothDevice d) {
        try { if (server != null) server.cancelConnection(d); } catch (RuntimeException ignored) {}
    }
    private void disconnect() {
        BluetoothDevice previous = peer;
        reset();
        if (previous != null) cancel(previous);
    }
    private void reset() {
        handler.removeCallbacks(timeout);
        peer = null; session = null; subscribed = sending = false;
        latest = null; outgoing.clear();
        if (!closed) status = "BLE pronto - aguardando iPhone";
    }
    private void error(String message) { close(); status = message; }
    public void close() {
        closed = true; handler.removeCallbacks(startupTimeout); reset();
        try { if (advertiser != null) advertiser.stopAdvertising(advertising); } catch (RuntimeException ignored) {}
        try { if (server != null) server.close(); } catch (RuntimeException ignored) {}
        server = null; advertiser = null;
    }
}
