package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import dev.kayquemiguel.autoos.R;

/** Minimal night presentation fed by the shared GPS and media readings. */
public final class BlackoutPanel {
    private static final int SPEED_CURRENT = 0xffd8d8dd;
    private static final int SPEED_UNAVAILABLE = 0xff92929b;
    private static final int STATUS_CURRENT = 0xffa3ad97;
    private static final int STATUS_UNAVAILABLE = 0xffa9a0b5;

    private final View root;
    private final TextView speed, units, gpsStatus;
    private final ImageButton previous, play, next;
    private boolean renderedPlaying;

    public BlackoutPanel(Activity screen, Runnable onExit, MediaPanel media) {
        root = screen.getLayoutInflater().inflate(R.layout.layout_blackout, null);
        speed = root.findViewById(R.id.blackoutSpeed);
        units = root.findViewById(R.id.blackoutUnits);
        gpsStatus = root.findViewById(R.id.blackoutGpsStatus);
        previous = root.findViewById(R.id.blackoutPrevious);
        play = root.findViewById(R.id.blackoutPlay);
        next = root.findViewById(R.id.blackoutNext);
        Typeface font = ResourcesCompat.getFont(screen, R.font.chakra_petch_medium);
        if (font != null) {
            int[] labels = {R.id.blackoutHeading, R.id.blackoutClock, R.id.blackoutExitButton,
                    R.id.blackoutUnits, R.id.blackoutGpsStatus};
            for (int id : labels) ((TextView) root.findViewById(id)).setTypeface(font);
        }
        Typeface digits = ResourcesCompat.getFont(screen, R.font.chakra_petch_semibold);
        if (digits != null) speed.setTypeface(digits);

        root.findViewById(R.id.blackoutExitButton).setOnClickListener(v -> onExit.run());
        previous.setOnClickListener(v -> media.previousTrack());
        play.setOnClickListener(v -> media.togglePlayback());
        next.setOnClickListener(v -> media.nextTrack());

        // Adapt the main number to landscape height without shrinking the 56dp touch targets.
        float scaledDensity = screen.getResources().getDisplayMetrics().scaledDensity;
        root.findViewById(R.id.blackoutBody).addOnLayoutChangeListener(
                (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                    if (r <= l || b <= t) return;
                    float size = Math.min(112f * scaledDensity,
                            Math.min((b - t) * 0.50f, (r - l) * 0.24f));
                    if (Math.abs(speed.getTextSize() - size) > 1f) {
                        speed.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                    }
                });
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int padding = screen.getResources().getDimensionPixelSize(R.dimen.dashboard_padding);
            v.setPadding(bars.left + padding, bars.top + padding,
                    bars.right + padding, bars.bottom + padding);
            return insets;
        });
        screen.addContentView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        renderSpeed(null, "Velocidade indisponível", false);
        renderMedia("Reproduzir", false, false, false, false);
    }

    public void show() {
        root.setVisibility(View.VISIBLE);
        ViewCompat.requestApplyInsets(root);
    }

    public void hide() {
        root.setVisibility(View.GONE);
    }

    public void renderSpeed(Integer kmh, String status, boolean current) {
        boolean valid = BlackoutReading.isCurrent(kmh, current);
        String value = BlackoutReading.speedLabel(kmh, current);
        updateText(speed, value);
        updateText(gpsStatus, BlackoutReading.statusLabel(kmh, status, current));
        setColor(speed, valid ? SPEED_CURRENT : SPEED_UNAVAILABLE);
        setColor(units, valid ? STATUS_CURRENT : SPEED_UNAVAILABLE);
        setColor(gpsStatus, valid ? STATUS_CURRENT : STATUS_UNAVAILABLE);
        String description = valid ? value + " km/h" : "Velocidade indisponível";
        if (!TextUtils.equals(speed.getContentDescription(), description)) {
            speed.setContentDescription(description);
        }
    }

    public void renderMedia(CharSequence description, boolean canPrevious, boolean canPlay,
                            boolean canNext, boolean playing) {
        if (renderedPlaying != playing) {
            renderedPlaying = playing;
            play.setImageResource(playing ? R.drawable.ic_auto_pause : R.drawable.ic_auto_play);
        }
        if (!TextUtils.equals(play.getContentDescription(), description)) {
            play.setContentDescription(description);
        }
        setEnabled(previous, canPrevious);
        setEnabled(play, canPlay);
        setEnabled(next, canNext);
    }

    private static void updateText(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    private static void setColor(TextView view, int color) {
        if (view.getCurrentTextColor() != color) view.setTextColor(color);
    }

    private static void setEnabled(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.35f);
    }
}
