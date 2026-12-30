package dev.kayquemiguel.autoos.fixture;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.TextView;

/** Test APK only; does not pair or play audio. */
public final class BluetoothFixtureActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(Color.WHITE);
        text.setBackgroundColor(Color.rgb(18, 16, 25));
        text.setText("Bluetooth de teste\nSimulação sem áudio.");
        text.setTextSize(22);
        setContentView(text);
    }
}
