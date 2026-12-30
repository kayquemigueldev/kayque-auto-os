import dev.kayquemiguel.autoos.infrastructure.PhoneGpsProtocol;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsReceiver;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/** Local bench receiver using the exact Android protocol, without an Android device. */
public final class PhoneGpsReceiverDemo {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: PhoneGpsReceiverDemo <local IPv4>");
        InetAddress address = parseLocalAddress(args[0]);
        byte[] key = PhoneGpsProtocol.random16();
        try (PhoneGpsReceiver receiver = new PhoneGpsReceiver(Collections.singletonList(address),
                PhoneGpsProtocol.PORT, key, System::nanoTime)) {
            receiver.start();
            long deadline = System.nanoTime() + 5_000_000_000L;
            while (receiver.isStarting() && System.nanoTime() < deadline) Thread.sleep(20);
            if (receiver.boundPort(address) != PhoneGpsProtocol.PORT)
                throw new IllegalStateException("Could not bind local address and port 8765.");
            Runtime.getRuntime().addShutdownHook(new Thread(receiver::close));
            System.out.println("Local receiver: " + address.getHostAddress() + ":" + PhoneGpsProtocol.PORT);
            System.out.println("Private, temporary pairing key: " + PhoneGpsProtocol.hex(key));
            System.out.println("Waiting for Companion. Ctrl+C stops the receiver. No coordinates printed.");
            PhoneGpsReceiver.Received last = null;
            boolean connected = false;
            while (true) {
                boolean authenticated = receiver.isAuthenticated();
                if (authenticated != connected) {
                    System.out.println(authenticated ? "Companion authenticated" : "Companion disconnected");
                    connected = authenticated;
                }
                PhoneGpsReceiver.Received reading = receiver.latest();
                if (reading != null && reading != last) {
                    Integer speed = reading.fix.speedKmh();
                    System.out.println((reading.fix.simulated ? "SIMULATED" : "REAL") + " reading | "
                            + (speed == null ? "speed unavailable" : speed + " km/h"));
                } else if (reading == null && last != null) {
                    System.out.println("No current reading");
                }
                last = reading;
                Thread.sleep(100);
            }
        }
    }

    private static InetAddress parseLocalAddress(String text) throws Exception {
        String[] parts = text.split("\\.", -1);
        if (parts.length != 4) throw new IllegalArgumentException("Numeric IPv4 required.");
        byte[] octets = new byte[4];
        for (int i = 0; i < 4; i++) {
            if (!parts[i].matches("0|[1-9][0-9]{0,2}"))
                throw new IllegalArgumentException("Invalid IPv4.");
            int value = Integer.parseInt(parts[i]);
            if (value > 255) throw new IllegalArgumentException("Invalid IPv4.");
            octets[i] = (byte) value;
        }
        InetAddress address = InetAddress.getByAddress(octets);
        NetworkInterface network = NetworkInterface.getByInetAddress(address);
        if ((!address.isSiteLocalAddress() && !address.isLinkLocalAddress()) ||
                network == null || !network.isUp())
            throw new IllegalArgumentException("Use an active local private IPv4 assigned to this computer.");
        return address;
    }
}
