package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Build;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.PersistableBundle;
import android.view.WindowManager;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;

import dev.kayquemiguel.autoos.infrastructure.PhoneGpsBridge;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsNetwork;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsPairingCode;
import dev.kayquemiguel.autoos.infrastructure.PhoneGpsProtocol;

import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;

import java.net.InetAddress;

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
                .setView(pairingView(addresses, code))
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

    private ScrollView pairingView(String addresses, String code) {
        ScrollView scroll = new ScrollView(screen);
        LinearLayout row = new LinearLayout(screen);
        boolean wide = screen.getResources().getConfiguration().screenWidthDp >= 600;
        row.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        scroll.addView(row);

        // Prefer the first usable address; all addresses remain visible for manual pairing.
        Bitmap qr = null;
        for (InetAddress address : PhoneGpsNetwork.addresses(screen)) {
            if (address.isLoopbackAddress()) continue;
            try {
                BitMatrix matrix = PhoneGpsPairingCode.matrix(address, code, dp(180));
                int width = matrix.getWidth(), height = matrix.getHeight();
                int[] pixels = new int[width * height];
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        pixels[y * width + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                    }
                }
                qr = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
                break;
            } catch (IllegalArgumentException | WriterException ignored) {
                // No eligible address/QR: the manual workflow remains available.
            }
        }
        if (qr != null) {
            ImageView image = new ImageView(screen);
            image.setImageBitmap(qr);
            image.setScaleType(ImageView.ScaleType.CENTER);
            image.setContentDescription("QR Code de pareamento GPS");
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(180), dp(180));
            if (wide) size.rightMargin = dp(16);
            else {
                size.gravity = Gravity.CENTER_HORIZONTAL;
                size.bottomMargin = dp(8);
            }
            row.addView(image, size);
        }

        TextView instructions = new TextView(screen);
        instructions.setTextSize(14);
        instructions.setText((qr != null
                ? "No Companion, toque em Ler QR Code. Depois volte ao dashboard e confirme a conexão no iPhone.\n\n"
                : "Sem QR disponível. Confira o Wi-Fi ou use o pareamento manual.\n\n")
                + "IP da central:\n" + addresses + "\n\nChave de pareamento:\n" + code
                + "\n\nNão compartilhe a chave ou o QR. Desative e reative para gerar outra chave.");
        LinearLayout.LayoutParams textSize = wide
                ? new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        row.addView(instructions, textSize);
        return scroll;
    }

    private int dp(int value) {
        return Math.round(value * screen.getResources().getDisplayMetrics().density);
    }

}
