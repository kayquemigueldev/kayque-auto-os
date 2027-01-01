package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import dev.kayquemiguel.autoos.R;

/** Inline overlay covering the dashboard middle region, including weather. No new window or audio focus. */
public final class ExpandedMediaPanel {
    private final Activity screen;
    private final Runnable previousAction, playAction, nextAction;
    private View overlay;
    private FrameLayout region;
    private View content;
    private OnBackPressedCallback backCallback;
    private ImageView artwork;
    private TextView source, title, artist;
    private ImageButton previous, play, next;

    public ExpandedMediaPanel(Activity screen, Runnable previousAction, Runnable playAction,
                              Runnable nextAction) {
        this.screen = screen;
        this.previousAction = previousAction;
        this.playAction = playAction;
        this.nextAction = nextAction;
    }

    public void show() {
        if (overlay != null) return;
        region = screen.findViewById(R.id.dashboardMediaRegion);
        content = screen.findViewById(R.id.dashboardMediaContent);
        if (region == null || content == null || region.getWidth() <= 0) return;
        View root = screen.getLayoutInflater().inflate(R.layout.dialog_expanded_media, region, false);

        // Capture only the Golf, not a frozen speed, weather or track title.
        Bitmap backdrop = null;
        try {
            View car = screen.findViewById(R.id.carHero);
            if (car != null && car.isShown()) backdrop = captureBackdrop(region, car);
        } catch (RuntimeException unsupportedSnapshot) {
            // Solid dark background is the safe fallback on older GPU implementations.
        }
        if (backdrop != null) {
            BitmapDrawable background = new BitmapDrawable(screen.getResources(), backdrop);
            background.setFilterBitmap(true);
            background.setGravity(android.view.Gravity.FILL);
            root.setBackground(background);
        }

        ScrollView card = root.findViewById(R.id.expandedMediaCard);
        LinearLayout body = root.findViewById(R.id.expandedMediaBody);
        artwork = root.findViewById(R.id.expandedMediaArtwork);
        source = root.findViewById(R.id.expandedMediaSource);
        title = root.findViewById(R.id.expandedMediaTitle);
        artist = root.findViewById(R.id.expandedMediaArtist);
        previous = root.findViewById(R.id.expandedMediaPrevious);
        play = root.findViewById(R.id.expandedMediaPlay);
        next = root.findViewById(R.id.expandedMediaNext);
        previous.setOnClickListener(v -> previousAction.run());
        play.setOnClickListener(v -> playAction.run());
        next.setOnClickListener(v -> nextAction.run());
        root.setOnClickListener(v -> close());
        card.setOnClickListener(v -> {});
        root.findViewById(R.id.expandedMediaClose).setOnClickListener(v -> close());

        FrameLayout.LayoutParams cardParams = (FrameLayout.LayoutParams) card.getLayoutParams();
        int available = Math.max(dp(1), region.getWidth() - dp(16));
        cardParams.width = Math.min(dp(420), available);
        card.setLayoutParams(cardParams);
        if (available < dp(340)) {
            body.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cover = new LinearLayout.LayoutParams(dp(88), dp(88));
            cover.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            cover.bottomMargin = dp(6);
            artwork.setLayoutParams(cover);
            View details = root.findViewById(R.id.expandedMediaDetails);
            details.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        overlay = root;
        content.setVisibility(View.INVISIBLE);
        region.addView(root);
        if (screen instanceof AppCompatActivity) {
            AppCompatActivity activity = (AppCompatActivity) screen;
            backCallback = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { close(); }
            };
            activity.getOnBackPressedDispatcher().addCallback(activity, backCallback);
        }
    }

    public void render(CharSequence sourceLabel, CharSequence track, CharSequence performer,
                       Bitmap cover, CharSequence playLabel, boolean canPrevious,
                       boolean canPlay, boolean canNext, boolean playing) {
        if (overlay == null) return;
        source.setText(sourceLabel);
        title.setText(track);
        artist.setText(performer);
        artist.setVisibility(performer.length() == 0 ? View.GONE : View.VISIBLE);
        if (cover != null && !cover.isRecycled()) {
            artwork.setImageTintList(null);
            artwork.setPadding(0, 0, 0, 0);
            artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
            artwork.setImageBitmap(cover);
        } else {
            artwork.setImageResource(R.drawable.ic_auto_media);
            artwork.setImageTintList(ColorStateList.valueOf(Color.rgb(174, 117, 240)));
            artwork.setPadding(dp(18), dp(18), dp(18), dp(18));
            artwork.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        }
        play.setImageResource(playing ? R.drawable.ic_auto_pause : R.drawable.ic_auto_play);
        // Existing vector icons are white. Black foreground for the high-contrast lime control.
        play.setImageTintList(ColorStateList.valueOf(Color.rgb(17, 17, 24)));
        play.setContentDescription(playLabel);
        enabled(previous, canPrevious);
        enabled(play, canPlay);
        enabled(next, canNext);
    }

    public void close() {
        if (overlay == null) return;
        if (backCallback != null) backCallback.remove();
        backCallback = null;
        region.removeView(overlay);
        overlay.setBackground(null);
        overlay = null;
        content.setVisibility(View.VISIBLE);
        content = null;
        region = null;
        artwork = null;
        source = title = artist = null;
        previous = play = next = null;
    }

    private static void enabled(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.35f);
    }

    private int dp(int value) {
        return Math.round(value * screen.getResources().getDisplayMetrics().density);
    }

    /** One low-resolution capture per opening; no per-frame blur or GPU-dependent API. */
    private static Bitmap captureBackdrop(View view, View car) {
        if (view == null || view.getWidth() <= 0 || view.getHeight() <= 0
                || car == null || car.getVisibility() != View.VISIBLE
                || car.getWidth() <= 0 || car.getHeight() <= 0) return null;
        float scale = Math.min(1f, 220f / Math.max(view.getWidth(), view.getHeight()));
        int w = Math.max(1, Math.round(view.getWidth() * scale));
        int h = Math.max(1, Math.round(view.getHeight() * scale));
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(23, 19, 31));
        canvas.scale((float) w / view.getWidth(), (float) h / view.getHeight());
        int[] regionPosition = new int[2];
        int[] carPosition = new int[2];
        view.getLocationInWindow(regionPosition);
        car.getLocationInWindow(carPosition);
        canvas.translate(carPosition[0] - regionPosition[0], carPosition[1] - regionPosition[1]);
        car.draw(canvas);
        int[] pixels = new int[w * h];
        int[] blurred = new int[pixels.length];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        boxBlur(pixels, blurred, w, h, true);
        boxBlur(blurred, pixels, w, h, false);
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
        return bitmap;
    }

    private static void boxBlur(int[] input, int[] output, int w, int h, boolean horizontal) {
        final int radius = 3;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int red = 0, green = 0, blue = 0;
                for (int k = -radius; k <= radius; k++) {
                    int xx = horizontal ? Math.max(0, Math.min(w - 1, x + k)) : x;
                    int yy = horizontal ? y : Math.max(0, Math.min(h - 1, y + k));
                    int c = input[yy * w + xx];
                    red += Color.red(c);
                    green += Color.green(c);
                    blue += Color.blue(c);
                }
                output[y * w + x] = Color.rgb(red / 7, green / 7, blue / 7);
            }
        }
    }
}
