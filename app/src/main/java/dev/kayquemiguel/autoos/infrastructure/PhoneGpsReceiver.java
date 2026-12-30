package dev.kayquemiguel.autoos.infrastructure;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A single-use, bounded listener instance. All network operations run on worker threads. */
public final class PhoneGpsReceiver implements Closeable {
    public interface Clock { long nowNanos(); }

    public static final class Received {
        public final PhoneGpsFix fix;
        public final long receivedAtNanos;
        public final long completedAtNanos, sequence;
        public final Object connectionId;
        Received(PhoneGpsFix fix, long receivedAtNanos, long completedAtNanos,
                 long sequence, Object connectionId) {
            this.fix = fix;
            this.receivedAtNanos = receivedAtNanos;
            this.completedAtNanos = completedAtNanos;
            this.sequence = sequence;
            this.connectionId = connectionId;
        }

        /** Approximate observation timestamp on the receiver's monotonic clock. */
        public long observationNanos() {
            return completedAtNanos - fix.ageMillis * 1_000_000L;
        }
        public long ageMillis(long nowNanos) {
            long elapsed = nowNanos - receivedAtNanos;
            return elapsed < 0 ? Long.MAX_VALUE : fix.ageMillis + elapsed / 1_000_000L;
        }
    }

    private final List<InetAddress> addresses;
    private final int port;
    private final byte[] secret;
    private final Clock clock;
    private final Set<ServerSocket> servers = new HashSet<>();
    private final Set<Socket> clients = new HashSet<>();
    private final Map<InetAddress, Integer> bound = new HashMap<>();
    private boolean started, active;
    private int pending;
    private Socket owner;
    private Received latest;

    public PhoneGpsReceiver(List<InetAddress> addresses, int port, byte[] secret, Clock clock) {
        if (addresses.isEmpty() || addresses.size() > 3 || port < 0 || port > 65535
                || secret.length != PhoneGpsProtocol.SECRET_BYTES || clock == null)
            throw new IllegalArgumentException("Invalid listener configuration");
        for (InetAddress address : addresses)
            if (address == null || !local(address) || address.isAnyLocalAddress())
                throw new IllegalArgumentException("Only local addresses allowed");
        this.addresses = new ArrayList<>(addresses);
        this.port = port;
        this.secret = secret.clone();
        this.clock = clock;
    }

    public synchronized void start() {
        if (started) return;
        started = true;
        active = true;
        pending = addresses.size();
        for (InetAddress address : addresses) {
            Thread worker = new Thread(() -> listen(address), "phone-gps-receiver");
            worker.setDaemon(true);
            worker.start();
        }
    }

    private void listen(InetAddress address) {
        ServerSocket server = null;
        boolean announced = false;
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            synchronized (this) {
                if (!active) return;
                servers.add(server);
            }
            server.bind(new InetSocketAddress(address, port), 2);
            synchronized (this) {
                if (!active) return;
                bound.put(address, server.getLocalPort());
                pending--;
                announced = true;
            }
            while (isActive()) {
                Socket socket = server.accept();
                synchronized (this) {
                    if (!active || owner != null || !local(socket.getInetAddress())) {
                        closeQuietly(socket);
                        continue;
                    }
                    clients.add(socket);
                }
                serve(socket);
            }
        } catch (IOException | RuntimeException ignored) {
            // Binding and connection failures are surfaced as availability, never log secret/fixes.
        } finally {
            closeQuietly(server);
            synchronized (this) {
                servers.remove(server);
                bound.remove(address);
                if (!announced) pending--;
            }
        }
    }

    private static boolean local(InetAddress address) {
        return address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress();
    }

    private void serve(Socket socket) {
        try {
            socket.setSoTimeout(3000);
            socket.setTcpNoDelay(true);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            byte[] server = PhoneGpsProtocol.random16();
            PhoneGpsProtocol.writeLine(out, PhoneGpsProtocol.VERSION + " " + PhoneGpsProtocol.hex(server));
            String[] auth = PhoneGpsProtocol.readLine(in).split(" ", -1);
            if (auth.length != 3 || !"AUTH".equals(auth[0])) return;
            byte[] client = PhoneGpsProtocol.unhex(auth[1], PhoneGpsProtocol.NONCE_BYTES);
            if (!PhoneGpsProtocol.verify(PhoneGpsProtocol.proof(secret, "client", server, client),
                    PhoneGpsProtocol.unhex(auth[2], 32))) return;
            byte[] key = PhoneGpsProtocol.sessionKey(secret, server, client);
            synchronized (this) {
                if (!active || owner != null) return;
                owner = socket;
                latest = null;
            }
            PhoneGpsProtocol.writeLine(out, "AUTHOK " + PhoneGpsProtocol.hex(
                    PhoneGpsProtocol.proof(secret, "server", server, client)));

            long lastSequence = 0;
            Object connectionId = new Object();
            while (isActive()) {
                long frameStartedAt = clock.nowNanos();
                String line = PhoneGpsProtocol.readLine(in);
                PhoneGpsFix fix = PhoneGpsProtocol.decode(key, lastSequence, line);
                lastSequence = PhoneGpsProtocol.sequence(line);
                synchronized (this) {
                    if (!active || owner != socket) return;
                    latest = new Received(fix, frameStartedAt, clock.nowNanos(),
                            lastSequence, connectionId);
                }
                PhoneGpsProtocol.writeLine(out, "OK");
            }
        } catch (IOException | GeneralSecurityException | RuntimeException ignored) {
            // Malformed, unauthorized, stale or disconnected clients are closed.
        } finally {
            closeQuietly(socket);
            synchronized (this) {
                clients.remove(socket);
                if (owner == socket) {
                    owner = null;
                    latest = null;
                }
            }
        }
    }

    private synchronized boolean isActive() { return active; }

    public synchronized int boundPort(InetAddress address) {
        Integer actual = bound.get(address);
        return actual == null ? -1 : actual;
    }

    public synchronized boolean isListening() { return !bound.isEmpty(); }
    public synchronized boolean isStarting() { return active && pending > 0; }
    public synchronized boolean isAuthenticated() { return owner != null; }

    public synchronized Received latest() {
        if (latest == null || latest.ageMillis(clock.nowNanos()) >= PhoneGpsFix.MAX_AGE_MS) return null;
        return latest;
    }

    @Override public synchronized void close() {
        active = false;
        latest = null;
        owner = null;
        for (Socket socket : clients) closeQuietly(socket);
        for (ServerSocket server : servers) closeQuietly(server);
        clients.clear();
        servers.clear();
        bound.clear();
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable != null) try { closeable.close(); } catch (IOException ignored) {}
    }
}
