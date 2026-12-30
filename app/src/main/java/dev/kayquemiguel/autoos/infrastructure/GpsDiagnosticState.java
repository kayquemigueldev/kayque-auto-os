package dev.kayquemiguel.autoos.infrastructure;

import java.util.Locale;

/** Foreground diagnostic observations only. Never retains coordinates. */
public final class GpsDiagnosticState {
    public static final long STALE_MS = 15000;
    private long satellitesAt = -1, fixAt = -1;
    private int satellites, used, ttff = -1;
    private float strongest = Float.NaN, accuracy = Float.NaN;
    private boolean mock;
    private String engine = "Aguardando receptor";

    public void started() { engine = "Receptor iniciado"; }
    public void stopped() { engine = "Receptor parado"; }
    public void firstFix(int ms) { if (ms >= 0) ttff = ms; }

    public void satellites(int count, int usedInFix, float cn0, long now) {
        if (count < 0 || usedInFix < 0 || usedInFix > count || now < satellitesAt) return;
        satellites = count;
        used = usedInFix;
        strongest = cn0;
        satellitesAt = now;
    }

    public void fix(float accuracyMeters, boolean simulated, long now) {
        if (now < fixAt) return;
        fixAt = now;
        accuracy = accuracyMeters;
        mock = simulated;
    }

    public String report(long now) {
        StringBuilder out = new StringBuilder("Receptor: ").append(engine);
        if (satellitesAt < 0) {
            out.append("\nSatélites: aguardando dados");
        } else {
            out.append("\nSatélites: ").append(satellites)
                    .append("\nUsados na posição: ").append(used);
            if (now - satellitesAt >= STALE_MS) out.append(" (dados antigos)");
            if (satellites > 0 && finite(strongest) && strongest >= 0) {
                out.append("\nSinal mais forte: ").append(String.format(new Locale("pt", "BR"),
                        "%.1f dB-Hz", strongest));
            }
        }
        if (fixAt < 0) {
            out.append("\nPosição GPS: aguardando fix");
        } else {
            out.append("\nPosição GPS: ").append(mock ? "simulada" : "recebida");
            if (now - fixAt >= STALE_MS) out.append(" (dados antigos)");
            if (finite(accuracy) && accuracy >= 0) {
                out.append("\nPrecisão estimada: ").append(String.format(new Locale("pt", "BR"),
                        "%.1f m", accuracy));
            }
        }
        if (ttff >= 0) out.append("\nPrimeiro fix: ").append(ttff / 1000.0).append(" s");
        return out.toString();
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
}
