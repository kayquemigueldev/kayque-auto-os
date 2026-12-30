package dev.kayquemiguel.autoos;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.fixture.BluetoothFixtureActivity;
import dev.kayquemiguel.autoos.infrastructure.BluetoothPlayerCatalog;
import dev.kayquemiguel.autoos.infrastructure.MediaControlPolicy;
import dev.kayquemiguel.autoos.infrastructure.MediaSourcePreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BluetoothIntegrationInstrumentedTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    private PlaybackState state(int status, long actions) {
        return new PlaybackState.Builder().setActions(actions).setState(status, 0L, 1f).build();
    }

    @Test public void discoversBluetoothHintsWithoutMatchingUnrelatedApps() {
        AppEntry label = new AppEntry("Bluetooth", "vendor.center", "vendor.Audio");
        AppEntry component = new AppEntry("Music", "vendor.center", "vendor.BTMusicActivity");
        AppEntry pkg = new AppEntry("Audio", "vendor.btaudio", "vendor.Main");
        AppEntry unrelated = new AppEntry("Format", "vendor.center", "vendor.FormatActivity");
        assertEquals(Arrays.asList(label, component, pkg),
                BluetoothPlayerCatalog.suggestCandidates(Arrays.asList(label, component, pkg, unrelated)));
    }

    @Test public void knownPilotPlayerRequiresExactInstalledComponent() {
        AppEntry known = new AppEntry("Bluetooth", "com.ts.MainUI", "com.ts.bt.BtConnectActivity");
        AppEntry wrongPackage = new AppEntry("Bluetooth", "vendor.other", "com.ts.bt.BtConnectActivity");
        AppEntry wrongActivity = new AppEntry("Bluetooth", "com.ts.MainUI", "com.ts.bt.OtherActivity");
        assertNull(BluetoothPlayerCatalog.knownPilotPlayer(Arrays.asList(wrongPackage, wrongActivity)));
        assertEquals(known, BluetoothPlayerCatalog.knownPilotPlayer(Arrays.asList(wrongPackage, known)));
    }

    @Test public void discoversTestPlayerAndCreatesExactLauncherIntent() {
        BluetoothPlayerCatalog catalog = new BluetoothPlayerCatalog(context());
        List<AppEntry> apps = BluetoothPlayerCatalog.suggestCandidates(catalog.findInstalled());
        AppEntry fixture = null;
        for (AppEntry app : apps) {
            assertNotEquals(context().getPackageName(), app.getPackageName());
            if (BluetoothFixtureActivity.class.getName().equals(app.getActivityName())) fixture = app;
        }
        assertNotNull(fixture);
        Intent intent = catalog.createLaunchIntent(fixture);
        assertEquals(new ComponentName(fixture.getPackageName(), fixture.getActivityName()), intent.getComponent());
        assertEquals(Intent.ACTION_MAIN, intent.getAction());
        assertTrue(intent.hasCategory(Intent.CATEGORY_LAUNCHER));
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);
    }

    @Test public void playerPreferenceIsIndependentOfSourceAndKeyMode() {
        SharedPreferences storage = context().getSharedPreferences("media_source_test", Context.MODE_PRIVATE);
        storage.edit().clear().commit();
        try {
            MediaSourcePreferences prefs = new MediaSourcePreferences(storage);
            AppEntry chosen = new AppEntry("BT", "vendor.center", "vendor.BTActivity");
            AppEntry other = new AppEntry("Audio", "vendor.center", "vendor.OtherActivity");
            assertNull(prefs.getSourcePackage());
            assertFalse(prefs.usesKeys("vendor.center"));
            prefs.savePlayer(chosen);
            prefs.setSourcePackage("vendor.center");
            prefs.setUsesKeys("vendor.center", true);
            MediaSourcePreferences reopened = new MediaSourcePreferences(storage);
            assertEquals(chosen, reopened.findPlayer(Arrays.asList(other, chosen)));
            assertNull(reopened.findPlayer(Collections.singletonList(other)));
            assertEquals("vendor.center", reopened.getSourcePackage());
            assertTrue(reopened.usesKeys("vendor.center"));
            assertFalse(reopened.usesKeys("spotify"));
            reopened.clearPlayer();
            assertNull(reopened.getPlayerComponent());
            assertTrue(reopened.usesKeys("vendor.center"));
            reopened.setSourcePackage(null);
            reopened.setUsesKeys("vendor.center", false);
            assertNull(reopened.getSourcePackage());
            assertFalse(reopened.usesKeys("vendor.center"));
        } finally { storage.edit().clear().commit(); }
    }

    @Test public void automaticSourcePrefersPlayingAndManualNeverRedirects() {
        PlaybackState playing = state(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PAUSE);
        PlaybackState paused = state(PlaybackState.STATE_PAUSED, PlaybackState.ACTION_PLAY);
        assertTrue(MediaControlPolicy.rank(null, "spotify", playing, null)
                > MediaControlPolicy.rank(null, "bt", paused, null));
        assertEquals(-1, MediaControlPolicy.rank("bt", "spotify", playing, null));
        assertEquals(0, MediaControlPolicy.rank("bt", "bt", null, null));
        assertEquals(-1, MediaControlPolicy.rank(null, "bt", null, null));
    }

    @Test public void standardModeUsesAdvertisedActionsAndCombinedKeyOnlyWhenNeeded() {
        PlaybackState paused = state(PlaybackState.STATE_PAUSED, PlaybackState.ACTION_PLAY);
        PlaybackState playing = state(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_PAUSE);
        PlaybackState combined = state(PlaybackState.STATE_PAUSED, PlaybackState.ACTION_PLAY_PAUSE);
        PlaybackState next = state(PlaybackState.STATE_PLAYING, PlaybackState.ACTION_SKIP_TO_NEXT);
        assertEquals(MediaControlPolicy.Command.TRANSPORT,
                MediaControlPolicy.command(paused, PlaybackState.ACTION_PLAY_PAUSE, false));
        assertEquals(MediaControlPolicy.Command.TRANSPORT,
                MediaControlPolicy.command(playing, PlaybackState.ACTION_PLAY_PAUSE, false));
        assertEquals(MediaControlPolicy.Command.KEY,
                MediaControlPolicy.command(combined, PlaybackState.ACTION_PLAY_PAUSE, false));
        assertEquals(MediaControlPolicy.Command.TRANSPORT,
                MediaControlPolicy.command(next, PlaybackState.ACTION_SKIP_TO_NEXT, false));
        assertEquals(MediaControlPolicy.Command.NONE,
                MediaControlPolicy.command(next, PlaybackState.ACTION_SKIP_TO_PREVIOUS, false));
    }

    @Test public void compatibilityModeUsesKeysWithoutAdvertisedActions() {
        assertEquals(MediaControlPolicy.Command.NONE,
                MediaControlPolicy.command(null, PlaybackState.ACTION_PLAY_PAUSE, false));
        assertEquals(MediaControlPolicy.Command.KEY,
                MediaControlPolicy.command(null, PlaybackState.ACTION_PLAY_PAUSE, true));
        assertEquals(MediaControlPolicy.Command.KEY,
                MediaControlPolicy.command(null, PlaybackState.ACTION_SKIP_TO_NEXT, true));
        assertEquals(MediaControlPolicy.Command.KEY,
                MediaControlPolicy.command(null, PlaybackState.ACTION_SKIP_TO_PREVIOUS, true));
        assertEquals(MediaControlPolicy.Command.NONE,
                MediaControlPolicy.command(null, PlaybackState.ACTION_SEEK_TO, true));
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, MediaControlPolicy.keyCode(PlaybackState.ACTION_SKIP_TO_NEXT));
    }

    @Test public void mediaKeyPairIsDeliveredOnlyToExplicitSession() throws Exception {
        MediaSession target = new MediaSession(context(), "target-key-test");
        MediaSession other = new MediaSession(context(), "other-key-test");
        CountDownLatch received = new CountDownLatch(2);
        AtomicInteger actions = new AtomicInteger();
        AtomicInteger unrelated = new AtomicInteger();
        try {
            Handler main = new Handler(Looper.getMainLooper());
            target.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS);
            target.setCallback(new MediaSession.Callback() {
                @Override public boolean onMediaButtonEvent(Intent intent) {
                    KeyEvent event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                    if (event != null && event.getKeyCode() == KeyEvent.KEYCODE_MEDIA_NEXT) {
                        actions.set(actions.get() | (1 << event.getAction()));
                        received.countDown();
                    }
                    return true;
                }
            }, main);
            other.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS);
            other.setCallback(new MediaSession.Callback() {
                @Override public boolean onMediaButtonEvent(Intent intent) {
                    unrelated.incrementAndGet();
                    return true;
                }
            }, main);
            target.setActive(true);
            other.setActive(true);
            assertTrue(MediaControlPolicy.sendKey(target.getController(), PlaybackState.ACTION_SKIP_TO_NEXT));
            assertTrue("Did not receive key down/up", received.await(5, TimeUnit.SECONDS));
            assertEquals(3, actions.get());
            assertEquals(0, unrelated.get());
        } finally {
            target.release();
            other.release();
        }
    }

    @Test public void mediaMenuProvidesNativePlayerAndSourceOptions() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.mediaButton)).perform(click());
            onView(withText("Abrir player Bluetooth")).check(matches(isDisplayed()));
            onView(withText("Escolher player Bluetooth")).check(matches(isDisplayed()));
            androidx.test.espresso.Espresso.onData(startsWith("Fonte: ")).perform(click());
            onView(withText("Fonte de mídia")).check(matches(isDisplayed()));
            onView(withText("Automática")).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.homeButton)).perform(click());
            onView(withId(R.id.moduleTitle)).check(matches(withText("Dashboard")));
        }
    }

    @Test public void settingsCanChooseBluetoothFixtureAndPersistIt() {
        SharedPreferences storage = context().getSharedPreferences("media_source_preferences", Context.MODE_PRIVATE);
        String original = storage.getString("player_component", null);
        storage.edit().remove("player_component").commit();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.systemButton)).perform(click());
            onView(withId(R.id.bluetoothPlayerSettingsButton)).perform(scrollTo(), click());
            onView(withText("Escolher player Bluetooth")).check(matches(isDisplayed()));
            // List rows are scrollable, even on compact displays.
            androidx.test.espresso.Espresso.onData(org.hamcrest.Matchers.startsWith("Bluetooth de teste\n"))
                    .perform(click());
            onView(withText("Salvar")).perform(click());
            String component = new MediaSourcePreferences(context()).getPlayerComponent();
            assertNotNull(component);
            assertTrue(component.endsWith(BluetoothFixtureActivity.class.getName()));
        } finally { storage.edit().putString("player_component", original).commit(); }
    }
}
