package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.RadioCatalog;
import dev.kayquemiguel.autoos.infrastructure.RadioPreferences;

import java.util.ArrayList;
import java.util.List;

public final class RadioPanel {
    private final Activity screen;
    private final RadioCatalog catalog;
    private final RadioPreferences preferences;

    public RadioPanel(Activity screen) {
        this.screen = screen;
        catalog = new RadioCatalog(screen);
        preferences = new RadioPreferences(screen);
    }

    public void openDefaultOrChoose() {
        List<AppEntry> all = new ArrayList<>(catalog.findInstalled());
        AppEntry preferred = preferences.findPreferred(all);
        if (preferred != null) {
            if (launch(preferred)) return;
            all.remove(preferred);
        }
        if (preferences.getPreferredComponent() != null) preferences.clear();
        showChooser(all, true, false);
    }

    public void chooseDefault() {
        List<AppEntry> all = catalog.findInstalled();
        boolean manual = preferences.findPreferred(all) != null
                && preferences.findPreferred(RadioCatalog.suggestCandidates(all)) == null;
        showChooser(all, false, manual);
    }

    private boolean launch(AppEntry entry) {
        try {
            screen.startActivity(catalog.createLaunchIntent(entry));
            return true;
        } catch (ActivityNotFoundException | SecurityException failure) {
            Toast.makeText(screen, "Não foi possível abrir o aplicativo de rádio.",
                    Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void showChooser(List<AppEntry> all, boolean openNow, boolean showAll) {
        List<AppEntry> candidates = showAll ? all : RadioCatalog.suggestCandidates(all);
        if (candidates.isEmpty() && openNow) {
            AlertDialog.Builder empty = new AlertDialog.Builder(screen)
                    .setTitle("Escolher rádio")
                    .setMessage(showAll ? "Nenhum aplicativo disponível."
                            : "Nenhum aplicativo de rádio foi identificado automaticamente. "
                            + "Escolha manualmente o aplicativo original da central.")
                    .setNegativeButton("Cancelar", null);
            if (!showAll && !all.isEmpty()) {
                empty.setPositiveButton("Ver aplicativos",
                        (dialog, which) -> showChooser(all, true, true));
            }
            empty.show();
            return;
        }

        int offset = openNow ? 0 : 1;
        String[] labels = new String[candidates.size() + offset];
        int[] selected = {openNow ? -1 : 0};
        if (!openNow) labels[0] = "Sem rádio padrão";
        String stored = preferences.getPreferredComponent();
        for (int i = 0; i < candidates.size(); i++) {
            AppEntry entry = candidates.get(i);
            labels[i + offset] = entry.getName();
            if (RadioPreferences.componentKey(entry).equals(stored)) {
                selected[0] = i + offset;
            }
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(screen)
                .setTitle("Escolher rádio")
                .setSingleChoiceItems(labels, selected[0], (dialog, which) -> {
                    selected[0] = which;
                    ((AlertDialog) dialog).getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
                })
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(openNow ? "Abrir" : "Salvar", (dialog, which) -> {
                    if (selected[0] < 0) return;
                    if (!openNow && selected[0] == 0) {
                        preferences.clear();
                        Toast.makeText(screen, "Preferência removida.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    AppEntry entry = candidates.get(selected[0] - offset);
                    if (!openNow || launch(entry)) {
                        preferences.save(entry);
                        if (!openNow) {
                            Toast.makeText(screen, "Rádio padrão salvo.", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
        if (!showAll && candidates.size() < all.size()) {
            builder.setNeutralButton("Ver todos",
                    (dialog, which) -> showChooser(all, openNow, true));
        }
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(selected[0] >= 0);
    }
}
