package dev.kayquemiguel.autoos.fixture;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Test-APK-only radio target. Does not tune or play audio. */
public final class RadioFixtureActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView notice = new TextView(this);
        notice.setText("Rádio de teste\nSimulação: sem sintonizador FM.");
        notice.setTextSize(24f);
        notice.setTextColor(Color.WHITE);
        notice.setGravity(Gravity.CENTER);
        notice.setBackgroundColor(Color.rgb(16, 13, 22));
        setContentView(notice);
    }
}
