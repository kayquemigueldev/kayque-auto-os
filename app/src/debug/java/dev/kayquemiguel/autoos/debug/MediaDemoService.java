package dev.kayquemiguel.autoos.debug;

import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.IBinder;
import android.view.KeyEvent;

/** Shell-only debug fixture. Publishes synthetic metadata and responds to controls, without audio. */
public final class MediaDemoService extends Service {

    private MediaSession session;
    private int track;
    private boolean playing;
    private boolean keysOnly;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.hasExtra("keysOnly"))
            keysOnly = intent.getBooleanExtra("keysOnly", false);
        if (session == null) {
            session = new MediaSession(this, "KayqueAutoOSDemo");
            session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                    | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
            session.setCallback(new MediaSession.Callback() {
                @Override public boolean onMediaButtonEvent(Intent intent) {
                    if (!keysOnly) return super.onMediaButtonEvent(intent);
                    KeyEvent event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                    if (event == null) return false;
                    int key = event.getKeyCode();
                    if (key != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE && key != KeyEvent.KEYCODE_MEDIA_NEXT
                            && key != KeyEvent.KEYCODE_MEDIA_PREVIOUS) return false;
                    if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                        if (key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                            playing = !playing;
                            publishState();
                        } else if (key == KeyEvent.KEYCODE_MEDIA_NEXT) {
                            track = (track + 1) % 3;
                            publishTrack();
                        } else {
                            track = (track + 2) % 3;
                            publishTrack();
                        }
                    }
                    return true;
                }
                @Override public void onPlay() { if (!keysOnly) { playing = true; publishState(); } }
                @Override public void onPause() { if (!keysOnly) { playing = false; publishState(); } }
                @Override public void onSkipToNext() {
                    if (keysOnly) return;
                    track = (track + 1) % 3;
                    publishTrack();
                }
                @Override public void onSkipToPrevious() {
                    if (keysOnly) return;
                    track = (track + 2) % 3;
                    publishTrack();
                }
            });
            publishTrack();
            publishState();
            session.setActive(true);
        }
        publishState();
        return START_NOT_STICKY;
    }

    private void publishTrack() {
        Bitmap cover = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(cover);
        canvas.drawColor(Color.rgb(28, 20, 38));
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.rgb(174, 117, 240));
        canvas.drawCircle(96f, 96f, 68f, paint);
        paint.setColor(Color.rgb(178, 250, 66));
        canvas.drawCircle(96f + (track - 1) * 24f, 96f, 23f, paint);
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Faixa de teste " + (track + 1))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Simulação sem áudio")
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover)
                .build());
    }

    private void publishState() {
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(keysOnly ? 0L : PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        0L, playing ? 1f : 0f)
                .build());
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        if (session != null) {
            session.setActive(false);
            session.release();
            session = null;
        }
        super.onDestroy();
    }
}
