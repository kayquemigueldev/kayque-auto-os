package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Build;
import android.os.PersistableBundle;
import android.view.WindowManager;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsNetwork;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsProtocol;

public final class PhoneGpsSettingsPanel {
    private final Activity screen;
    private final PhoneGpsBridge bridge = PhoneGpsBridge.get();

    public PhoneGpsSettingsPanel(Activity screen) { this.screen = screen; }

    public void show() {
        if (!bridge.isEnabled()) {
            new AlertDialog.Builder(screen).setTitle("GPS pelo celular")
                    .setMessage("Receba dados do celular pela mesma rede Wi-Fi. "
                            + "O velocímetro usará somente essa fonte enquanto estiver ativada. "
                            + "O receptor funciona apenas com o dashboard aberto, e a chave dura até o app ser encerrado. "
                            + "Ainda não fornece GPS para outros aplicativos.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Ativar", (dialog, which) -> {
                        if (PhoneGpsNetwork.needsPermission(screen)) {
                            screen.requestPermissions(new String[]{PhoneGpsNetwork.LOCAL_PERMISSION}, 353);
                            Toast.makeText(screen, "Permita a rede local e abra esta opção novamente.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        bridge.enable();
                        show();
                    }).show();
            return;
        }
        String code = bridge.pairingKey();
        String addresses = PhoneGpsNetwork.endpoints(screen);
        AlertDialog dialog = new AlertDialog.Builder(screen).setTitle("GPS pelo celular")
                .setMessage("Ativado nesta sessão.\nEndereço da central:\n" + addresses
                        + "\nPorta: " + PhoneGpsProtocol.PORT
                        + "\n\nChave de pareamento:\n" + code
                        + "\n\nNão compartilhe a chave. Volte ao dashboard para iniciar o receptor. "
                        + "Para gerar outra chave, desative e ative novamente.")
                .setNegativeButton("Fechar", null)
                .setNeutralButton("Desativar", (d, w) -> {
                    bridge.disable();
                    Toast.makeText(screen, "GPS da central selecionado.", Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton("Copiar chave", (d, w) -> {
                    ClipboardManager clipboard = screen.getSystemService(ClipboardManager.class);
                    if (clipboard == null) return;
                    ClipData clip = ClipData.newPlainText("GPS pelo celular", code);
                    if (Build.VERSION.SDK_INT >= 33) {
                        PersistableBundle extras = new PersistableBundle();
                        extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                        clip.getDescription().setExtras(extras);
                    }
                    clipboard.setPrimaryClip(clip);
                    Toast.makeText(screen, "Chave copiada. Não compartilhe.", Toast.LENGTH_SHORT).show();
                }).create();
        // Do not accidentally include the pairing key in screenshots of the dashboard.
        if (dialog.getWindow() != null) dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
}
