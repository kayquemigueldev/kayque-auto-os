package dev.kayquemiguel.autoos;

import android.content.Context;
import android.content.res.Configuration;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class ResponsiveDashboardInstrumentedTest {
    @Test public void compactPlaybackKeepsAllControlsVisible() {
        checkLayout(600, 320, false);
        checkLayout(640, 360, false);
        checkLayout(800, 400, false);
    }

    @Test public void compactPermissionPromptFits() {
        checkLayout(640, 360, true);
    }

    @Test public void largeDashboardKeepsAllControlsVisible() {
        checkLayout(1024, 600, false);
    }

    @Test public void compactBluetoothShortcutFits() {
        checkLayout(600, 320, true, true);
        checkLayout(640, 360, true, true);
    }

    private void checkLayout(int widthDp, int heightDp, boolean needsAccess) {
        checkLayout(widthDp, heightDp, needsAccess, false);
    }

    private void checkLayout(int widthDp, int heightDp, boolean needsAccess, boolean bluetoothShortcut) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
            Configuration config = new Configuration(target.getResources().getConfiguration());
            config.screenWidthDp = widthDp;
            config.screenHeightDp = heightDp;
            config.orientation = Configuration.ORIENTATION_LANDSCAPE;
            config.fontScale = 1f;
            Context themed = new ContextThemeWrapper(target.createConfigurationContext(config),
                    R.style.Theme_KayqueAutoOS);
            View root = LayoutInflater.from(themed).inflate(R.layout.activity_main, null);
            ((TextView) root.findViewById(R.id.temperatureText)).setText("33°");
            ((TextView) root.findViewById(R.id.weatherStatus)).setText(
                    "Brusque\nParcialmente nublado\nOpen-Meteo | cache 12 min");
            ((TextView) root.findViewById(R.id.dateText)).setText("Qua, 30 dez");
            ((TextView) root.findViewById(R.id.speedText)).setText("97 km/h");
            ((TextView) root.findViewById(R.id.moduleDescription)).setText("Última leitura GPS");
            ((TextView) root.findViewById(R.id.mediaSource)).setText("Bluetooth");
            ((TextView) root.findViewById(R.id.mediaTitle)).setText(needsAccess
                    ? "Acesso necessário" : "Uma faixa com título bastante comprido");
            TextView artist = root.findViewById(R.id.mediaArtist);
            artist.setText("Artista com nome longo");
            artist.setVisibility(needsAccess ? View.GONE : View.VISIBLE);
            root.findViewById(R.id.mediaTransport).setVisibility(needsAccess ? View.GONE : View.VISIBLE);
            root.findViewById(R.id.mediaAccessButton).setVisibility(needsAccess ? View.VISIBLE : View.GONE);

            if (bluetoothShortcut) ((TextView) root.findViewById(R.id.mediaAccessButton)).setText("Abrir Bluetooth");
            float density = themed.getResources().getDisplayMetrics().density;
            int width = Math.round(widthDp * density);
            int height = Math.round(heightDp * density);
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, height);

            int[] common = {R.id.carHero, R.id.speedText, R.id.moduleDescription, R.id.weatherIcon,
                    R.id.temperatureText, R.id.weatherStatus, R.id.dateText, R.id.mediaArtwork,
                    R.id.mediaSource, R.id.mediaTitle, R.id.tripComputerButton, R.id.homeButton, R.id.navigationButton,
                    R.id.mediaButton, R.id.appsButton, R.id.systemButton};
            for (int id : common) assertNotClipped(root.findViewById(id), root);
            TextView trip = root.findViewById(R.id.tripComputerButton);
            assertTrue("Trip in bottom dock", trip.getTop() >= 0
                    && trip.getParent() == root.findViewById(R.id.homeButton).getParent());
            int[] dock = {R.id.homeButton, R.id.navigationButton, R.id.mediaButton,
                    R.id.appsButton, R.id.tripComputerButton, R.id.systemButton};
            for (int id : dock) {
                TextView button = root.findViewById(id);
                String label = button.getText().toString();
                int availableHeight = button.getHeight() - button.getCompoundPaddingTop()
                        - button.getCompoundPaddingBottom();
                assertTrue(label + " label fits vertically; available=" + availableHeight,
                        button.getLayout() != null && button.getLayout().getHeight() <= availableHeight);
                assertTrue(label + " label fits horizontally",
                        button.getLayout().getLineCount() == 1
                                && button.getLayout().getLineWidth(0)
                                <= button.getWidth() - button.getCompoundPaddingLeft()
                                - button.getCompoundPaddingRight());
            }
            if (needsAccess) {
                assertNotClipped(root.findViewById(R.id.mediaAccessButton), root);
            } else {
                assertNotClipped(artist, root);
                assertNotClipped(root.findViewById(R.id.mediaPreviousButton), root);
                assertNotClipped(root.findViewById(R.id.mediaPlayButton), root);
                assertNotClipped(root.findViewById(R.id.mediaNextButton), root);
            }
            assertTrue("Car image needs meaningful space", root.findViewById(R.id.carHero).getHeight()
                    >= Math.round(110 * density));
        });
    }

    private static void assertNotClipped(View view, View root) {
        String name = view.getResources().getResourceEntryName(view.getId());
        assertTrue(name + " visible with nonzero size", view.getVisibility() == View.VISIBLE
                && view.getWidth() > 0 && view.getHeight() > 0);
        View child = view;
        while (child != root) {
            assertTrue(name + " has a parent", child.getParent() instanceof View);
            View parent = (View) child.getParent();
            assertTrue(name + " clipped in " + parent.getClass().getSimpleName(),
                    child.getLeft() >= 0 && child.getTop() >= 0
                            && child.getRight() <= parent.getWidth()
                            && child.getBottom() <= parent.getHeight());
            child = parent;
        }
    }
}
