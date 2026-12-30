package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.BluetoothPlayerCatalog;
import dev.kayquemiguel.autoos.infrastructure.MediaSourcePreferences;

import java.util.ArrayList;
import java.util.List;

/** Opens a launcher activity only after a user tap. No vendor broadcasts or privileged APIs. */
public final class BluetoothPlayerPanel {
    private final Activity screen;
    private final BluetoothPlayerCatalog catalog;
    private final MediaSourcePreferences preferences;

    public BluetoothPlayerPanel(Activity screen) {
        this.screen = screen;
        catalog = new BluetoothPlayerCatalog(screen);
        preferences = new MediaSourcePreferences(screen);
    }

    public void openDefaultOrChoose() {
        List<AppEntry> all = new ArrayList<>(catalog.findInstalled());
        AppEntry preferred = preferences.findPlayer(all);
        if (preferred != null && launch(preferred)) return;
        if (preferred != null) all.remove(preferred);
        if (preferences.getPlayerComponent() != null) preferences.clearPlayer();
        // Known exact component, only if currently launchable and the user requested Bluetooth.
        AppEntry pilot = BluetoothPlayerCatalog.knownPilotPlayer(all);
        if (pilot != null && launch(pilot)) return;
        if (pilot != null) all.remove(pilot);
        choose(all, true, false);
    }

    public void chooseDefault() {
        List<AppEntry> all = catalog.findInstalled();
        boolean manual = preferences.findPlayer(all) != null
                && preferences.findPlayer(BluetoothPlayerCatalog.suggestCandidates(all)) == null;
        choose(all, false, manual);
    }

    private boolean launch(AppEntry entry) {
        try {
            screen.startActivity(catalog.createLaunchIntent(entry));
            return true;
        } catch (ActivityNotFoundException | SecurityException failure) {
            Toast.makeText(screen, "Não foi possível abrir o player.", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void choose(List<AppEntry> all, boolean openNow, boolean showAll) {
        List<AppEntry> candidates = showAll ? all : BluetoothPlayerCatalog.suggestCandidates(all);
        if (candidates.isEmpty() && openNow) {
            AlertDialog.Builder dialog = new AlertDialog.Builder(screen)
                    .setTitle("Escolher player Bluetooth")
                    .setMessage(showAll ? "Nenhum aplicativo disponível."
                            : "Nenhum nome de player Bluetooth reconhecido. Escolha o aplicativo original da central.")
                    .setNegativeButton("Cancelar", null);
            if (!showAll && !all.isEmpty())
                dialog.setPositiveButton("Ver todos", (d, w) -> choose(all, true, true));
            dialog.show();
            return;
        }

        int offset = openNow ? 0 : 1;
        String[] labels = new String[candidates.size() + offset];
        int[] selected = {openNow ? -1 : 0};
        if (!openNow) labels[0] = "Sem player definido";
        String stored = preferences.getPlayerComponent();
        for (int i = 0; i < candidates.size(); i++) {
            AppEntry app = candidates.get(i);
            labels[i + offset] = app.getName() + "\n" + app.getPackageName()
                    + " / " + app.getActivityName().substring(app.getActivityName().lastIndexOf('.') + 1);
            if (MediaSourcePreferences.componentKey(app).equals(stored)) selected[0] = i + offset;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(screen)
                .setTitle("Escolher player Bluetooth")
                .setSingleChoiceItems(labels, selected[0], (dialog, which) -> {
                    selected[0] = which;
                    ((AlertDialog) dialog).getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
                })
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(openNow ? "Abrir" : "Salvar", (dialog, which) -> {
                    if (selected[0] < 0) return;
                    if (!openNow && selected[0] == 0) {
                        preferences.clearPlayer();
                        return;
                    }
                    AppEntry app = candidates.get(selected[0] - offset);
                    if (!openNow || launch(app)) {
                        preferences.savePlayer(app);
                        if (!openNow) Toast.makeText(screen, "Player salvo.", Toast.LENGTH_SHORT).show();
                    }
                });
        if (!showAll && candidates.size() < all.size())
            builder.setNeutralButton("Ver todos", (dialog, which) -> choose(all, openNow, true));
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(selected[0] >= 0);
    }
}
