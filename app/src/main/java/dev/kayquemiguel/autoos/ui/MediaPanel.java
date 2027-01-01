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
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.MediaAccessService;
import dev.kayquemiguel.autoos.infrastructure.MediaSessionPolicy;
import dev.kayquemiguel.autoos.infrastructure.MediaControlPolicy;
import dev.kayquemiguel.autoos.infrastructure.MediaSourcePreferences;
import dev.kayquemiguel.autoos.infrastructure.LocalMediaArtwork;

public final class MediaPanel {

    public interface ReadingListener {
        void onReading(CharSequence source, CharSequence title, CharSequence artist,
                       CharSequence playDescription, boolean canPrevious,
                       boolean canPlay, boolean canNext, boolean playing);
    }

    private ReadingListener readingListener;

    public void setReadingListener(ReadingListener listener) {
        readingListener = listener;
        publishReading();
    }

    public void previousTrack() { send(PlaybackState.ACTION_SKIP_TO_PREVIOUS); }
    public void togglePlayback() { send(PlaybackState.ACTION_PLAY_PAUSE); }
    public void nextTrack() { send(PlaybackState.ACTION_SKIP_TO_NEXT); }

    private static final long RESCAN_MS = 3000L;
    private final Activity screen;
    private final MediaSessionManager manager;
    private final ComponentName listener;
    private final MediaSourcePreferences preferences;
    private final BluetoothPlayerPanel bluetoothPlayer;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ImageView artwork;
    private final TextView source, title, artist;
    private final ImageButton previous, play, next;
    private final TextView accessButton;
    private final View transportRow;
    private final ExpandedMediaPanel expanded;
    private boolean renderedPlaying;
    private final ExecutorService artworkWorker = Executors.newSingleThreadExecutor();
    private Future<?> artworkTask;
    private List<?> artworkKey;
    private long artworkGeneration;
    private boolean openBluetooth;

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
        preferences = new MediaSourcePreferences(screen);
        bluetoothPlayer = new BluetoothPlayerPanel(screen);

        artwork = screen.findViewById(R.id.mediaArtwork);
        source = screen.findViewById(R.id.mediaSource);
        title = screen.findViewById(R.id.mediaTitle);
        artist = screen.findViewById(R.id.mediaArtist);
        previous = screen.findViewById(R.id.mediaPreviousButton);
        play = screen.findViewById(R.id.mediaPlayButton);
        next = screen.findViewById(R.id.mediaNextButton);
        accessButton = screen.findViewById(R.id.mediaAccessButton);
        transportRow = screen.findViewById(R.id.mediaTransport);
        expanded = new ExpandedMediaPanel(screen,
                () -> send(PlaybackState.ACTION_SKIP_TO_PREVIOUS),
                () -> send(PlaybackState.ACTION_PLAY_PAUSE),
                () -> send(PlaybackState.ACTION_SKIP_TO_NEXT));
        artwork.setOnClickListener(v -> {
            expanded.show();
            syncExpanded();
        });

        accessButton.setOnClickListener(v -> {
            if (openBluetooth) bluetoothPlayer.openDefaultOrChoose();
            else requestAccess();
        });
        previous.setOnClickListener(v -> send(PlaybackState.ACTION_SKIP_TO_PREVIOUS));
        next.setOnClickListener(v -> send(PlaybackState.ACTION_SKIP_TO_NEXT));
        play.setOnClickListener(v -> send(PlaybackState.ACTION_PLAY_PAUSE));
        unavailable("Mídia indisponível", false);
    }

    public void closeExpanded() {
        expanded.close();
    }

    public void showOptions() {
        String preferred = preferences.getSourcePackage();
        String sourceLabel = preferred == null ? "Automática" : appLabel(preferred);
        String controlLabel = selected == null ? "Sem sessão ativa"
                : preferences.usesKeys(selected.getPackageName()) ? "Teclas de mídia" : "Padrão";
        String[] options = {"Abrir player Bluetooth", "Escolher player Bluetooth",
                "Fonte: " + sourceLabel, "Controle: " + controlLabel, "Acesso à mídia"};
        new AlertDialog.Builder(screen)
                .setTitle("Mídia e Bluetooth")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0: bluetoothPlayer.openDefaultOrChoose(); break;
                        case 1: bluetoothPlayer.chooseDefault(); break;
                        case 2: chooseSource(); break;
                        case 3: chooseControl(); break;
                        case 4: requestAccess(); break;
                        default: break;
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void chooseSource() {
        Set<String> packages = new LinkedHashSet<>();
        String preferred = preferences.getSourcePackage();
        if (preferred != null) packages.add(preferred);
        if (manager != null) {
            try {
                List<MediaController> sessions = manager.getActiveSessions(listener);
                if (sessions != null) for (MediaController controller : sessions)
                    packages.add(controller.getPackageName());
            } catch (SecurityException | IllegalStateException failure) {
                Toast.makeText(screen, "Acesso às sessões indisponível.", Toast.LENGTH_SHORT).show();
            }
        }
        List<String> sources = new ArrayList<>(packages);
        String[] labels = new String[sources.size() + 1];
        labels[0] = "Automática";
        int[] choice = {0};
        for (int i = 0; i < sources.size(); i++) {
            String pkg = sources.get(i);
            labels[i + 1] = appLabel(pkg) + "\n" + pkg;
            if (pkg.equals(preferred)) choice[0] = i + 1;
        }
        new AlertDialog.Builder(screen)
                .setTitle("Fonte de mídia")
                .setSingleChoiceItems(labels, choice[0], (dialog, which) -> choice[0] = which)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", (dialog, which) -> {
                    preferences.setSourcePackage(choice[0] == 0 ? null : sources.get(choice[0] - 1));
                    refresh();
                }).show();
    }

    private void chooseControl() {
        if (selected == null) {
            Toast.makeText(screen, "Abra o player e inicie uma mídia primeiro.", Toast.LENGTH_LONG).show();
            return;
        }
        String pkg = selected.getPackageName();
        new AlertDialog.Builder(screen)
                .setTitle("Controle: " + appLabel(pkg))
                .setMessage("O modo padrão usa os comandos informados pelo player. "
                        + "Teclas de mídia é uma alternativa experimental, enviada somente à sessão deste aplicativo. "
                        + "O player pode ignorar as teclas.")
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Padrão", (dialog, which) -> {
                    preferences.setUsesKeys(pkg, false);
                    renderCurrent();
                })
                .setPositiveButton("Teclas de mídia", (dialog, which) -> {
                    preferences.setUsesKeys(pkg, true);
                    renderCurrent();
                }).show();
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
        expanded.close();
        handler.removeCallbacks(rescan);
        detach();
        setTransportEnabled(false, false, false);
    }

    public void close() {
        stop();
        artworkWorker.shutdownNow();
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
                    int rank = MediaControlPolicy.rank(preferences.getSourcePackage(),
                            controller.getPackageName(), controller.getPlaybackState(), controller.getMetadata());
                    if (rank > bestRank) {
                        best = controller;
                        bestRank = rank;
                    }
                }
            }
            if (best == null) {
                detach();
                unavailable(preferences.getSourcePackage() == null
                        ? "Nenhuma mídia ativa" : "Fonte indisponível", false);
                // An explicit shortcut to initialize the native player; not an automatic play command.
                openBluetooth = true;
                accessButton.setText("Abrir Bluetooth");
                accessButton.setVisibility(View.VISIBLE);
                transportRow.setVisibility(View.GONE);
                return;
            }

            if (selected == null || !selected.getSessionToken().equals(best.getSessionToken())) {
                detach();
                selected = best;
                selectedLabel = appLabel(best.getPackageName());
                selected.registerCallback(callback, handler);
            }
            renderCurrent();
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
        cancelArtwork();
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
        boolean keys = preferences.usesKeys(selected.getPackageName());
        source.setText(selectedLabel + (keys ? " · Teclas" : ""));
        String track = MediaSessionPolicy.title(metadata);
        String performer = MediaSessionPolicy.artist(metadata);
        title.setText(track.isEmpty() ? "Faixa não informada" : track);
        artist.setText(performer);
        artist.setVisibility(performer.isEmpty() ? View.GONE : View.VISIBLE);
        accessButton.setVisibility(View.GONE);
        transportRow.setVisibility(View.VISIBLE);
        openBluetooth = false;
        updateArtwork(metadata);

        boolean playing = MediaSessionPolicy.isPlaying(state);
        renderedPlaying = playing;
        play.setImageResource(playing ? R.drawable.ic_auto_pause : R.drawable.ic_auto_play);
        play.setContentDescription(keys ? "Reproduzir ou pausar (tecla de mídia)"
                : playing ? "Pausar" : "Reproduzir");
        setTransportEnabled(
                MediaControlPolicy.command(state, PlaybackState.ACTION_SKIP_TO_PREVIOUS, keys) != MediaControlPolicy.Command.NONE,
                MediaControlPolicy.command(state, PlaybackState.ACTION_PLAY_PAUSE, keys) != MediaControlPolicy.Command.NONE,
                MediaControlPolicy.command(state, PlaybackState.ACTION_SKIP_TO_NEXT, keys) != MediaControlPolicy.Command.NONE);
    }

    private void unavailable(String message, boolean needsAccess) {
        String preferred = preferences.getSourcePackage();
        source.setText(preferred != null && !needsAccess ? appLabel(preferred) : "Mídia");
        title.setText(message);
        artist.setText("");
        artist.setVisibility(View.GONE);
        openBluetooth = false;
        accessButton.setText("Autorizar mídia");
        accessButton.setVisibility(needsAccess ? View.VISIBLE : View.GONE);
        transportRow.setVisibility(needsAccess ? View.GONE : View.VISIBLE);
        renderedPlaying = false;
        showArtwork(null);
        play.setImageResource(R.drawable.ic_auto_play);
        play.setContentDescription("Reproduzir");
        setTransportEnabled(false, false, false);
    }

    private void cancelArtwork() {
        artworkGeneration++;
        artworkKey = null;
        if (artworkTask != null) artworkTask.cancel(true);
        artworkTask = null;
    }

    private void updateArtwork(MediaMetadata metadata) {
        Bitmap bitmap = MediaSessionPolicy.artwork(metadata);
        if (bitmap != null) {
            if (artworkKey != null) cancelArtwork();
            showArtwork(bitmap);
            return;
        }
        List<Uri> uris = LocalMediaArtwork.uris(metadata);
        if (uris.isEmpty()) {
            if (artworkKey != null) cancelArtwork();
            showArtwork(null);
            return;
        }
        List<?> key = Arrays.asList(selected.getSessionToken(), MediaSessionPolicy.title(metadata),
                MediaSessionPolicy.artist(metadata), metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),
                metadata.getString(MediaMetadata.METADATA_KEY_ALBUM), uris);
        if (key.equals(artworkKey)) return;
        cancelArtwork();
        artworkKey = key;
        showArtwork(null);
        long generation = artworkGeneration;
        artworkTask = artworkWorker.submit(() -> {
            Bitmap cover = LocalMediaArtwork.load(screen.getContentResolver(), uris);
            handler.post(() -> {
                if (active && generation == artworkGeneration && key.equals(artworkKey)) {
                    showArtwork(cover);
                } else if (cover != null && !cover.isRecycled()) {
                    cover.recycle();
                }
            });
        });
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
        syncExpanded();
    }

    private void setTransportEnabled(boolean canPrevious, boolean canPlay, boolean canNext) {
        updateButton(previous, canPrevious);
        updateButton(play, canPlay);
        updateButton(next, canNext);
        syncExpanded();
        publishReading();
    }

    private void publishReading() {
        if (readingListener != null) {
            readingListener.onReading(source.getText(), title.getText(), artist.getText(),
                    play.getContentDescription(), previous.isEnabled(), play.isEnabled(),
                    next.isEnabled(), renderedPlaying);
        }
    }

    private void syncExpanded() {
        expanded.render(source.getText(), title.getText(), artist.getText(),
                shownArtwork, play.getContentDescription(), previous.isEnabled(),
                play.isEnabled(), next.isEnabled(),
                renderedPlaying);
    }

    private void updateButton(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.35f);
    }

    private void send(long action) {
        if (!active || selected == null) return;
        MediaController target = selected;
        String preferred = preferences.getSourcePackage();
        if (preferred != null && !preferred.equals(target.getPackageName())) {
            refresh();
            return;
        }
        try {
            // Confirm this exact token is still active. Never redirect the same tap to a different session.
            List<MediaController> sessions = manager == null ? null : manager.getActiveSessions(listener);
            boolean available = false;
            if (sessions != null) for (MediaController controller : sessions) {
                if (target.getSessionToken().equals(controller.getSessionToken())) {
                    available = true;
                    break;
                }
            }
            if (!available) {
                refresh();
                return;
            }
            PlaybackState state = target.getPlaybackState();
            boolean keys = preferences.usesKeys(target.getPackageName());
            MediaControlPolicy.Command command = MediaControlPolicy.command(state, action, keys);
            if (command == MediaControlPolicy.Command.NONE) return;
            if (command == MediaControlPolicy.Command.KEY) {
                if (!MediaControlPolicy.sendKey(target, action))
                    Toast.makeText(screen, "A sessão não aceitou o envio da tecla.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (action == PlaybackState.ACTION_SKIP_TO_NEXT) {
                target.getTransportControls().skipToNext();
            } else if (action == PlaybackState.ACTION_SKIP_TO_PREVIOUS) {
                target.getTransportControls().skipToPrevious();
            } else if (MediaSessionPolicy.isPlaying(state)) {
                target.getTransportControls().pause();
            } else {
                target.getTransportControls().play();
            }
        } catch (IllegalStateException | SecurityException failure) {
            refresh();
        }
    }
}
