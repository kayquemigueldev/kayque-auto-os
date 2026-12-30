import dev.kayquemiguel.autoos.infrastructure.PhoneGpsFix;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsProtocol;

import java.io.BufferedReader;
import java.io.Console;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;

/** PC test sender: entirely synthetic location and speed; no phone, external server, or extra dependency. */
public final class PhoneGpsBridgeDemo {
    public static void main(String[] args) throws Exception {
        String host = args.length == 0 ? "127.0.0.1" : args[0];
        int port = args.length < 2 ? PhoneGpsProtocol.PORT : Integer.parseInt(args[1]);
        Console console = System.console();
        char[] code;
        if (console != null) {
            code = console.readPassword("Chave de pareamento (32 caracteres hex): ");
            if (code == null) return;
        } else {
            System.out.print("Chave de pareamento (32 caracteres hex): ");
            String line = new BufferedReader(new InputStreamReader(System.in)).readLine();
            if (line == null) return;
            code = line.toCharArray();
        }
        byte[] secret;
        try { secret = PhoneGpsProtocol.unhex(new String(code).trim(), PhoneGpsProtocol.SECRET_BYTES); }
        finally { Arrays.fill(code, '\0'); }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 4000);
            socket.setSoTimeout(3000);
            byte[] key = PhoneGpsProtocol.clientHandshake(secret, socket.getInputStream(), socket.getOutputStream());
            System.out.println("Receiver authenticated. Starting simulated speed readings.");
            long sequence = 0L;
            for (int speed : new int[]{0, 36, 72, 18, 0}) {
                for (int i = 0; i < 5; i++) {
                    PhoneGpsFix fix = new PhoneGpsFix(0, 0, 5, speed / 3.6, 0.5, 90, 0, true);
                    PhoneGpsProtocol.writeLine(socket.getOutputStream(), PhoneGpsProtocol.encode(key, ++sequence, fix));
                    if (!"OK".equals(PhoneGpsProtocol.readLine(socket.getInputStream())))
                        throw new IllegalStateException("Receiver rejected frame");
                    System.out.println("SIMULATED " + speed + " km/h");
                    Thread.sleep(1000);
                }
            }
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
        System.out.println("Sender disconnected. Dashboard should clear the reading.");
    }
}
