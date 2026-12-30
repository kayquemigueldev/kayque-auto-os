package dev.kayquemiguel.autoos.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import java.util.List;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.MediaAccessService;
import dev.kayquemiguel.autoos.infrastructure.MediaSessionPolicy;

public final class MediaPanel {

    private static final long RESCAN_MS = 3000L;
    private final Activity screen;
    private final MediaSessionManager manager;
    private final ComponentName listener;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ImageView artwork;
    private final TextView source, title, artist;
    private final ImageButton previous, play, next;
    private final View accessButton, transportRow;

    private MediaController selected;
    private boolean active;
    private String selectedLabel;
    private Bitmap shownArtwork;
    private boolean artworkInitialized;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata metadata) {
            renderCurrent();
        }
        @Override public void onPlaybackStateChanged(PlaybackState state) {
            renderCurrent();
        }
        @Override public void onSessionDestroyed() {
            refresh();
        }
    };

    private final Runnable rescan = new Runnable() {
        @Override public void run() {
            if (!active) return;
            refresh();
            handler.postDelayed(this, RESCAN_MS);
        }
    };

    public MediaPanel(Activity screen) {
        this.screen = screen;
        manager = screen.getSystemService(MediaSessionManager.class);
        listener = new ComponentName(screen, MediaAccessService.class);

        artwork = screen.findViewById(R.id.mediaArtwork);
        source = screen.findViewById(R.id.mediaSource);
        title = screen.findViewById(R.id.mediaTitle);
        artist = screen.findViewById(R.id.mediaArtist);
        previous = screen.findViewById(R.id.mediaPreviousButton);
        play = screen.findViewById(R.id.mediaPlayButton);
        next = screen.findViewById(R.id.mediaNextButton);
        accessButton = screen.findViewById(R.id.mediaAccessButton);
        transportRow = screen.findViewById(R.id.mediaTransport);

        accessButton.setOnClickListener(v -> requestAccess());
        previous.setOnClickListener(v -> transport(PlaybackState.ACTION_SKIP_TO_PREVIOUS));
        next.setOnClickListener(v -> transport(PlaybackState.ACTION_SKIP_TO_NEXT));
        play.setOnClickListener(v -> togglePlayback());
        unavailable("Mídia indisponível", false);
    }

    private void requestAccess() {
        new AlertDialog.Builder(screen)
                .setTitle("Acesso à mídia")
                .setMessage("O Android exige acesso às notificações para consultar as sessões de mídia. "
                        + "O Kayque Auto OS não lê nem armazena o conteúdo das notificações.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Abrir ajustes", (dialog, which) -> {
                    try {
                        screen.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    } catch (ActivityNotFoundException failure) {
                        unavailable("Ajuste indisponível", true);
                    }
                })
                .show();
    }

    public void start() {
        stop();
        active = true;
        rescan.run();
    }

    public void stop() {
        active = false;
        handler.removeCallbacks(rescan);
        detach();
        setTransportEnabled(false, false, false);
    }

    private void refresh() {
        if (!active) return;
        if (manager == null) {
            detach();
            unavailable("Mídia indisponível", false);
            return;
        }

        try {
            List<MediaController> sessions = manager.getActiveSessions(listener);
            MediaController best = null;
            int bestRank = -1;
            if (sessions != null) {
                for (MediaController controller : sessions) {
                    int rank = MediaSessionPolicy.rank(
                            controller.getPlaybackState(), controller.getMetadata());
                    if (rank > bestRank) {
                        best = controller;
                        bestRank = rank;
                    }
                }
            }
            if (best == null) {
                detach();
                unavailable("Nenhuma mídia ativa", false);
                return;
            }

            if (selected == null || !selected.getSessionToken().equals(best.getSessionToken())) {
                detach();
                selected = best;
                selectedLabel = appLabel(best.getPackageName());
                selected.registerCallback(callback, handler);
                renderCurrent();
            }
        } catch (SecurityException failure) {
            detach();
            unavailable("Acesso necessário", true);
        } catch (IllegalStateException failure) {
            detach();
            unavailable("Sessão indisponível", false);
        }
    }

    private void detach() {
        if (selected != null) {
            selected.unregisterCallback(callback);
            selected = null;
        }
        selectedLabel = null;
    }

    private String appLabel(String packageName) {
        try {
            PackageManager pm = screen.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException failure) {
            return packageName;
        }
    }

    private void renderCurrent() {
        if (!active || selected == null) return;
        MediaMetadata metadata = selected.getMetadata();
        PlaybackState state = selected.getPlaybackState();
        source.setText(selectedLabel);
        String track = MediaSessionPolicy.title(metadata);
        String performer = MediaSessionPolicy.artist(metadata);
        title.setText(track.isEmpty() ? "Faixa não informada" : track);
        artist.setText(performer);
        artist.setVisibility(performer.isEmpty() ? View.GONE : View.VISIBLE);
        accessButton.setVisibility(View.GONE);
        transportRow.setVisibility(View.VISIBLE);
        showArtwork(MediaSessionPolicy.artwork(metadata));

        boolean playing = MediaSessionPolicy.isPlaying(state);
        play.setImageResource(playing ? R.drawable.ic_auto_pause : R.drawable.ic_auto_play);
        play.setContentDescription(playing ? "Pausar" : "Reproduzir");
        setTransportEnabled(
                MediaSessionPolicy.supports(state, PlaybackState.ACTION_SKIP_TO_PREVIOUS),
                MediaSessionPolicy.canToggle(state),
                MediaSessionPolicy.supports(state, PlaybackState.ACTION_SKIP_TO_NEXT));
    }

    private void unavailable(String message, boolean needsAccess) {
        source.setText("Mídia");
        title.setText(message);
        artist.setText("");
        artist.setVisibility(View.GONE);
        accessButton.setVisibility(needsAccess ? View.VISIBLE : View.GONE);
        transportRow.setVisibility(needsAccess ? View.GONE : View.VISIBLE);
        showArtwork(null);
        play.setImageResource(R.drawable.ic_auto_play);
        play.setContentDescription("Reproduzir");
        setTransportEnabled(false, false, false);
    }

    private void showArtwork(Bitmap bitmap) {
        if (artworkInitialized && shownArtwork == bitmap) return;
        artworkInitialized = true;
        shownArtwork = bitmap;
        if (bitmap != null) {
            artwork.setImageTintList(null);
            artwork.setPadding(0, 0, 0, 0);
            artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
            artwork.setImageBitmap(bitmap);
        } else {
            int padding = screen.getResources().getDimensionPixelSize(R.dimen.dashboard_artwork_padding);
            artwork.setPadding(padding, padding, padding, padding);
            artwork.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            artwork.setImageResource(R.drawable.ic_auto_media);
            artwork.setImageTintList(ColorStateList.valueOf(Color.rgb(174, 117, 240)));
        }
    }

    private void setTransportEnabled(boolean canPrevious, boolean canPlay, boolean canNext) {
        updateButton(previous, canPrevious);
        updateButton(play, canPlay);
        updateButton(next, canNext);
    }

    private void updateButton(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.35f);
    }

    private void transport(long action) {
        if (!active || selected == null) return;
        PlaybackState state = selected.getPlaybackState();
        if (!MediaSessionPolicy.supports(state, action)) return;
        try {
            if (action == PlaybackState.ACTION_SKIP_TO_NEXT) {
                selected.getTransportControls().skipToNext();
            } else if (action == PlaybackState.ACTION_SKIP_TO_PREVIOUS) {
                selected.getTransportControls().skipToPrevious();
            }
        } catch (IllegalStateException | SecurityException failure) {
            refresh();
        }
    }

    private void togglePlayback() {
        if (!active || selected == null) return;
        PlaybackState state = selected.getPlaybackState();
        if (!MediaSessionPolicy.canToggle(state)) return;
        try {
            if (MediaSessionPolicy.isPlaying(state)
                    && MediaSessionPolicy.supports(state, PlaybackState.ACTION_PAUSE)) {
                selected.getTransportControls().pause();
            } else if (!MediaSessionPolicy.isPlaying(state)
                    && MediaSessionPolicy.supports(state, PlaybackState.ACTION_PLAY)) {
                selected.getTransportControls().play();
            } else if (MediaSessionPolicy.supports(state, PlaybackState.ACTION_PLAY_PAUSE)) {
                // Some sessions only advertise a combined media key.
                selected.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
                selected.dispatchMediaButtonEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
            }
        } catch (IllegalStateException | SecurityException failure) {
            refresh();
        }
    }
}
