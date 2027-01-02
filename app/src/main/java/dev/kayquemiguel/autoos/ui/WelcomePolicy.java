package dev.kayquemiguel.autoos.ui;

import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge.ConnectionState;

/** Presentation only: use the clock and readings already available on the dashboard. */
public final class WelcomePolicy {
    public static final long DURATION_MS = 4500L;

    private WelcomePolicy() {}

    public static String greeting(int hour) {
        if (hour >= 5 && hour < 12) return "Bom dia, Kayque.";
        if (hour >= 12 && hour < 18) return "Boa tarde, Kayque.";
        return "Boa noite, Kayque.";
    }

    public static String weather(CharSequence temperature, String detail) {
        String value = temperature == null ? "" : temperature.toString().trim();
        if (!value.matches("-?\\d+°")) return "Clima sem leitura";
        StringBuilder text = new StringBuilder(value).append("C");
        if (detail != null) {
            String[] lines = detail.split("\\n");
            if (lines.length > 0 && !lines[0].trim().isEmpty()) {
                text.append(" · ").append(lines[0].trim());
            }
            // Retain the actual cache indicator supplied by WeatherPanel, never claim live data.
            for (String line : lines) {
                if (line.startsWith("cache ")) {
                    text.append("\n").append(line);
                    break;
                }
            }
        }
        return text.toString();
    }

    public static String companion(ConnectionState state) {
        switch (state) {
            case CONNECTED: return "iPhone conectado";
            case WAITING: return "Aguardando iPhone";
            default: return "GPS iPhone desativado";
        }
    }
}
