package dev.kayquemiguel.autoos.ui;

/** Presentation only: a stale GPS fix is never represented as current speed. */
final class BlackoutReading {
    private BlackoutReading() {}

    static boolean isCurrent(Integer speed, boolean current) {
        return current && speed != null && speed >= 0;
    }

    static String speedLabel(Integer speed, boolean current) {
        return isCurrent(speed, current) ? Integer.toString(speed) : "—";
    }

    static String statusLabel(Integer speed, String status, boolean current) {
        if ("Toque para autorizar GPS".equals(status)) return "Autorize o GPS no dashboard";
        if (speed != null && speed >= 0 && !current) return "Última leitura GPS · desatualizada";
        return status == null || status.isEmpty() ? "Velocidade indisponível" : status;
    }
}
