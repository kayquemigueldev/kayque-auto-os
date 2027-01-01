package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.ListView;
import androidx.core.content.res.ResourcesCompat;
import android.view.ContextThemeWrapper;
import android.view.Window;
import androidx.appcompat.app.AlertDialog;
import android.os.SystemClock;
import android.widget.ImageView;
import android.widget.ImageButton;

import java.util.Locale;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.TripComputer;
import dev.kayquemiguel.autoos.infrastructure.DashboardPreferences;
import dev.kayquemiguel.autoos.infrastructure.BrightnessPolicy;

/** Alternate presentation in the same Activity; no independent GPS or media lifecycle. */
public final class CockpitPanel {
    private final View root;
    private final CockpitGaugeView gauge;
    private final TextView gpsStatus;
    private final Typeface cockpitFont;
    private final TripComputer trip;
    private final View left, right, weatherModule, tripModule, separator;
    private final View golf, mediaModule, mediaIcon;
    private final Activity screen;
    private final DashboardPreferences preferences;
    private AlertDialog configuration;
    private boolean modulesFit;
    private int sideWidth, golfSideWidth;
    private final TextView temperature, weatherDetail, distance, duration, tripStatus;
    private final TextView mediaSource, mediaTitle, mediaArtist;
    private final ImageView weatherIcon;
    private final ImageButton previous, play, next;
    private long lastTripRender;
    private static final Locale PT = Locale.forLanguageTag("pt-BR");

    public CockpitPanel(Activity screen, Runnable onExit, Runnable onBlackout,
                        TripComputer trip, MediaPanel media, DashboardPreferences preferences) {
        this.screen = screen;
        this.preferences = preferences;
        this.trip = trip;
        root = screen.getLayoutInflater().inflate(R.layout.layout_cockpit, null);
        cockpitFont = ResourcesCompat.getFont(screen, R.font.chakra_petch_medium);
        applyTypography(root);
        gauge = root.findViewById(R.id.cockpitGauge);
        gpsStatus = root.findViewById(R.id.cockpitGpsStatus);
        root.findViewById(R.id.cockpitExitButton).setOnClickListener(v -> onExit.run());
        root.findViewById(R.id.cockpitBlackoutButton).setOnClickListener(v -> onBlackout.run());

        left = root.findViewById(R.id.cockpitLeft);
        right = root.findViewById(R.id.cockpitRight);
        weatherModule = root.findViewById(R.id.cockpitWeatherModule);
        tripModule = root.findViewById(R.id.cockpitTripModule);
        separator = root.findViewById(R.id.cockpitModuleSeparator);
        golf = root.findViewById(R.id.cockpitGolf);
        mediaModule = root.findViewById(R.id.cockpitMediaModule);
        mediaIcon = root.findViewById(R.id.cockpitMediaIcon);
        sideWidth = left.getLayoutParams().width;
        golfSideWidth = sideWidth;
        root.findViewById(R.id.cockpitSettingsButton).setOnClickListener(v -> showConfiguration());
        temperature = root.findViewById(R.id.cockpitTemperature);
        weatherDetail = root.findViewById(R.id.cockpitWeatherDetail);
        weatherIcon = root.findViewById(R.id.cockpitWeatherIcon);
        distance = root.findViewById(R.id.cockpitDistance);
        duration = root.findViewById(R.id.cockpitDuration);
        tripStatus = root.findViewById(R.id.cockpitTripStatus);
        mediaSource = root.findViewById(R.id.cockpitMediaSource);
        mediaTitle = root.findViewById(R.id.cockpitMediaTitle);
        mediaArtist = root.findViewById(R.id.cockpitMediaArtist);
        previous = root.findViewById(R.id.cockpitPrevious);
        play = root.findViewById(R.id.cockpitPlay);
        next = root.findViewById(R.id.cockpitNext);
        previous.setOnClickListener(v -> media.previousTrack());
        play.setOnClickListener(v -> media.togglePlayback());
        next.setOnClickListener(v -> media.nextTrack());

        float density = screen.getResources().getDisplayMetrics().density;
        root.findViewById(R.id.cockpitBody).addOnLayoutChangeListener(
                (view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                    modulesFit = r - l >= 550 * density && b - t >= 220 * density;
                    // Expand equally on both sides without reducing the gauge diameter.
                    int gaugeWidth = Math.max(Math.round(246 * density),
                            (int) Math.ceil((b - t) * 0.46f / 0.48f));
                    golfSideWidth = Math.max(sideWidth, Math.min(Math.round(200 * density),
                            (r - l - gaugeWidth) / 2));
                    applyModuleVisibility();
                });

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int padding = screen.getResources().getDimensionPixelSize(R.dimen.dashboard_padding);
            view.setPadding(bars.left + padding, bars.top + padding,
                    bars.right + padding, bars.bottom + padding);
            return insets;
        });
        screen.addContentView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    public void show() {
        root.setVisibility(View.VISIBLE);
        ViewCompat.requestApplyInsets(root);
        applyModuleVisibility();
    }

    public void hide() {
        closeConfiguration();
        root.setVisibility(View.GONE);
    }

    private void applyModuleVisibility() {
        boolean weather = preferences.isCockpitWeatherVisible();
        boolean tripVisible = preferences.isCockpitTripVisible();
        boolean media = preferences.isCockpitMediaVisible();
        boolean golfVisible = preferences.isCockpitGolfVisible();

        weatherModule.setVisibility(weather ? View.VISIBLE : View.GONE);
        tripModule.setVisibility(tripVisible ? View.VISIBLE : View.GONE);
        separator.setVisibility(weather && tripVisible ? View.VISIBLE : View.GONE);
        boolean showGolf = modulesFit && golfVisible;
        golf.setVisibility(showGolf ? View.VISIBLE : View.GONE);
        mediaModule.setVisibility(media ? View.VISIBLE : View.GONE);
        mediaIcon.setVisibility(showGolf ? View.GONE : View.VISIBLE);
        int width = showGolf ? golfSideWidth : sideWidth;
        setColumnWidth(left, width);
        setColumnWidth(right, width);

        // Reserve the opposite column only when a module remains visible.
        // Removing both columns gives the gauge the complete body width.
        boolean showLeft = modulesFit && (weather || tripVisible);
        boolean showRight = modulesFit && (media || golfVisible);
        boolean any = showLeft || showRight;
        left.setVisibility(any ? (showLeft ? View.VISIBLE : View.INVISIBLE) : View.GONE);
        right.setVisibility(any ? (showRight ? View.VISIBLE : View.INVISIBLE) : View.GONE);
        renderTrip(true);
    }

    private static void setColumnWidth(View column, int width) {
        ViewGroup.LayoutParams params = column.getLayoutParams();
        if (params.width == width) return;
        params.width = width;
        column.setLayoutParams(params);
    }

    private void showConfiguration() {
        if (configuration != null && configuration.isShowing()) return;
        boolean[] selected = {preferences.isCockpitWeatherVisible(),
                preferences.isCockpitTripVisible(), preferences.isCockpitMediaVisible(),
                preferences.isCockpitGolfVisible()};
        ContextThemeWrapper theme = new ContextThemeWrapper(screen, R.style.Theme_KayqueAutoOS_Settings);
        configuration = new AlertDialog.Builder(theme)
                .setTitle("Personalizar cockpit")
                .setMultiChoiceItems(new String[]{"Clima", "Viagem", "Música", "Golf Sportline"}, selected,
                        (dialog, which, checked) -> selected[which] = checked)
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Só velocímetro", (dialog, which) -> saveModules(false, false, false, false))
                .setPositiveButton("Salvar", (dialog, which) ->
                        saveModules(selected[0], selected[1], selected[2], selected[3]))
                .create();
        configuration.setOnDismissListener(d -> {
            if (configuration == d) configuration = null;
        });
        configuration.show();
        ListView options = configuration.getListView();
        if (options != null) {
            options.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override public void onChildViewAdded(View parent, View child) {
                    applyTypography(child);
                }

                @Override public void onChildViewRemoved(View parent, View child) {}
            });
        }
        Window window = configuration.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(R.drawable.auto_trip_dialog);
            applyTypography(window.getDecorView());
            android.view.WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.screenBrightness = BrightnessPolicy.windowBrightness(
                    preferences.getBrightness(), preferences.isVisualBrightnessEnabled());
            window.setAttributes(attributes);
            VisualBrightnessLayer.apply(window.findViewById(android.R.id.content),
                    BrightnessPolicy.overlayAlpha(preferences.getBrightness(),
                            preferences.isVisualBrightnessEnabled()));
        }
    }

    private void saveModules(boolean weather, boolean tripVisible, boolean media, boolean golfVisible) {
        preferences.setCockpitModules(weather, tripVisible, media, golfVisible);
        applyModuleVisibility();
    }

    public void closeConfiguration() {
        if (configuration != null) configuration.dismiss();
    }

    public void render(Integer speedKmh, String status, boolean current) {
        gauge.setReading(speedKmh, current);
        String displayStatus = "Toque para autorizar GPS".equals(status)
                ? "Autorize o GPS no dashboard" : status;
        if (!displayStatus.contentEquals(gpsStatus.getText())) gpsStatus.setText(displayStatus);
        int color = speedKmh == null ? 0xffaaa8b5 : current ? 0xffb2fa42 : 0xffae75f0;
        if (gpsStatus.getCurrentTextColor() != color) gpsStatus.setTextColor(color);
        renderTrip(false);
    }

    public void renderWeather(CharSequence value, String detail, int iconResource) {
        updateText(temperature, value);
        updateText(weatherDetail, detail);
        weatherIcon.setImageResource(iconResource);
    }

    public void renderMedia(CharSequence source, CharSequence title, CharSequence artist,
                             CharSequence description, boolean canPrevious, boolean canPlay,
                             boolean canNext, boolean playing) {
        updateText(mediaSource, source);
        updateText(mediaTitle, title);
        updateText(mediaArtist, artist);
        mediaArtist.setVisibility(artist.length() == 0 ? View.GONE : View.VISIBLE);
        play.setImageResource(playing ? R.drawable.ic_auto_pause : R.drawable.ic_auto_play);
        play.setContentDescription(description);
        setEnabled(previous, canPrevious);
        setEnabled(play, canPlay);
        setEnabled(next, canNext);
    }

    private void renderTrip(boolean force) {
        if (root.getVisibility() != View.VISIBLE || left.getVisibility() != View.VISIBLE
                || tripModule.getVisibility() != View.VISIBLE) return;
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastTripRender < 500) return;
        lastTripRender = now;
        TripComputer.Snapshot snapshot = trip.snapshot(SystemClock.elapsedRealtimeNanos());
        updateText(distance, String.format(PT, "%.2f km", snapshot.distanceKm));
        long seconds = snapshot.monitoredNanos / 1_000_000_000L;
        updateText(duration, String.format(PT, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60));
        updateText(tripStatus, (snapshot.simulated ? "Teste · " : "")
                + (snapshot.monitoring ? "Monitorando" : "Contagem pausada"));
        tripStatus.setTextColor(snapshot.simulated ? 0xffae75f0 : 0xffaaa8b5);
    }

    // Scoped to the cockpit and its dialog, including newly attached choice rows.
    private void applyTypography(View view) {
        if (cockpitFont == null) return;
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            Typeface previous = text.getTypeface();
            int style = previous == null ? Typeface.NORMAL : previous.getStyle();
            Typeface desired = style == Typeface.NORMAL ? cockpitFont
                    : Typeface.create(cockpitFont, style);
            if (!desired.equals(previous)) text.setTypeface(desired);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                applyTypography(group.getChildAt(i));
        }
    }

    private static void updateText(TextView target, CharSequence value) {
        if (!android.text.TextUtils.equals(target.getText(), value)) target.setText(value);
    }

    private static void setEnabled(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.35f);
    }
}
