package dev.kayquemiguel.autoos.fixture;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Test-APK-only navigation target. Does not calculate or display a route. */
public final class NavigationFixtureActivity extends Activity {

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView notice = new TextView(this);
        notice.setText("Navegador de teste\nSimulação: nenhuma rota calculada.");
        notice.setTextSize(24f);
        notice.setTextColor(Color.WHITE);
        notice.setGravity(Gravity.CENTER);
        notice.setBackgroundColor(Color.rgb(16, 13, 22));
        setContentView(notice);
    }
}
