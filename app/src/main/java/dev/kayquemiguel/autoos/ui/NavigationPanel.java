package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.NavigationCatalog;
import dev.kayquemiguel.autoos.infrastructure.NavigationPreferences;

import java.util.ArrayList;
import java.util.List;

public final class NavigationPanel {

    private final Activity screen;
    private final NavigationCatalog catalog;
    private final NavigationPreferences preferences;

    public NavigationPanel(Activity screen) {
        this.screen = screen;
        catalog = new NavigationCatalog(screen);
        preferences = new NavigationPreferences(screen);
    }

    public void openDefaultOrChoose() {
        List<AppEntry> candidates = catalog.findInstalled();
        AppEntry preferred = preferences.findPreferred(candidates);
        if (preferred != null) {
            if (launch(preferred)) return;
            // The launcher may have been disabled or removed since discovery.
            preferences.clear();
            List<AppEntry> remaining = new ArrayList<>(candidates);
            remaining.remove(preferred);
            showChooser(remaining, true);
            return;
        }
        if (preferences.getPreferredPackage() != null) preferences.clear();
        showChooser(candidates, true);
    }

    public void chooseDefault() {
        showChooser(catalog.findInstalled(), false);
    }

    private boolean launch(AppEntry entry) {
        try {
            screen.startActivity(catalog.createLaunchIntent(entry));
            return true;
        } catch (ActivityNotFoundException | SecurityException failure) {
            Toast.makeText(screen, "Não foi possível abrir o navegador.", Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private void showChooser(List<AppEntry> candidates, boolean openNow) {
        String stored = preferences.getPreferredPackage();
        if (candidates.isEmpty()) {
            AlertDialog.Builder empty = new AlertDialog.Builder(screen)
                    .setTitle("Escolher navegador")
                    .setMessage("Nenhum aplicativo de mapas compatível está instalado. "
                            + "Instale o navegador de sua preferência para utilizar a navegação.")
                    .setPositiveButton("OK", null);
            if (!openNow && stored != null) {
                empty.setNeutralButton("Limpar padrão", (dialog, which) -> preferences.clear());
            }
            empty.show();
            return;
        }

        String[] labels = new String[candidates.size()];
        int[] selected = {-1};
        for (int i = 0; i < candidates.size(); i++) {
            AppEntry entry = candidates.get(i);
            labels[i] = entry.getName();
            if (entry.getPackageName().equals(stored)) selected[0] = i;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(screen)
                .setTitle("Escolher navegador")
                .setSingleChoiceItems(labels, selected[0], (dialog, which) -> {
                    selected[0] = which;
                    ((AlertDialog) dialog).getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(true);
                })
                .setNegativeButton("Cancelar", null)
                .setPositiveButton(openNow ? "Abrir" : "Salvar", (dialog, which) -> {
                    if (selected[0] < 0) return;
                    AppEntry entry = candidates.get(selected[0]);
                    if (!openNow || launch(entry)) {
                        preferences.save(entry.getPackageName());
                        if (!openNow) {
                            Toast.makeText(screen, "Navegador padrão salvo.", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
        if (!openNow && stored != null) {
            builder.setNeutralButton("Limpar padrão", (dialog, which) -> {
                preferences.clear();
                Toast.makeText(screen, "Preferência removida.", Toast.LENGTH_SHORT).show();
            });
        }
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(selected[0] >= 0);
    }
}
