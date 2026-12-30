package dev.kayquemiguel.autoos;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.GridView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.AppFavoritesPreferences;
import dev.kayquemiguel.autoos.infrastructure.AppLibraryPolicy;
import dev.kayquemiguel.autoos.ui.AppsActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;

@RunWith(AndroidJUnit4.class)
public class AppFavoritesInstrumentedTest {
    private Context context() {
        return InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @Test public void compactLayoutKeepsHeaderAndGridUsable() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            android.content.res.Configuration config = new android.content.res.Configuration(
                    context().getResources().getConfiguration());
            config.screenWidthDp = 600;
            config.screenHeightDp = 320;
            config.orientation = android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            config.fontScale = 1f;
            Context themed = new android.view.ContextThemeWrapper(
                    context().createConfigurationContext(config), R.style.Theme_KayqueAutoOS);
            android.view.View root = android.view.LayoutInflater.from(themed)
                    .inflate(R.layout.activity_apps, null);
            float density = themed.getResources().getDisplayMetrics().density;
            int width = Math.round(600 * density), height = Math.round(320 * density);
            root.measure(android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(height, android.view.View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, height);
            int target = Math.round(48 * density);
            for (int id : new int[]{R.id.backButton, R.id.appsAll, R.id.appsFavorites,
                    R.id.appsSearch, R.id.appsClearSearch, R.id.appsOrder}) {
                android.view.View control = root.findViewById(id);
                assertTrue(control.getHeight() >= target);
                assertTrue(control.getWidth() >= target);
            }
            assertTrue(root.findViewById(R.id.appsGrid).getHeight() >= Math.round(120 * density));
            android.view.View card = android.view.LayoutInflater.from(themed)
                    .inflate(R.layout.item_app, null);
            int cardWidth = Math.round(132 * density), cardHeight = Math.round(120 * density);
            card.measure(android.view.View.MeasureSpec.makeMeasureSpec(cardWidth, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(cardHeight, android.view.View.MeasureSpec.EXACTLY));
            card.layout(0, 0, cardWidth, cardHeight);
            assertTrue(card.findViewById(R.id.appFavoriteButton).getWidth() >= target);
            assertTrue(card.findViewById(R.id.appFavoriteButton).getHeight() >= target);
        });
    }

    @Test public void preferencesSurviveNewInstancesAndKeepComponentsDistinct() {
        SharedPreferences storage = context().getSharedPreferences("app_favorites_test",
                Context.MODE_PRIVATE);
        storage.edit().clear().commit();
        try {
            AppEntry one = new AppEntry("Player", "p", "One");
            AppEntry two = new AppEntry("Player", "p", "Two");
            AppFavoritesPreferences prefs = new AppFavoritesPreferences(storage);
            prefs.setFavorite(one, true);
            prefs.setOrder(AppLibraryPolicy.Order.NAME_DESC);
            AppFavoritesPreferences reopened = new AppFavoritesPreferences(storage);
            assertTrue(reopened.isFavorite(one));
            assertFalse(reopened.isFavorite(two));
            assertEquals(AppLibraryPolicy.Order.NAME_DESC, reopened.getOrder());
            Set<String> copy = reopened.getFavorites();
            copy.clear();
            assertTrue(reopened.isFavorite(one));
            reopened.setFavorite(one, false);
            assertFalse(prefs.isFavorite(one));
        } finally {
            storage.edit().clear().commit();
        }
    }

    @Test public void searchPinFilterRecreateAndUnpin() {
        SharedPreferences storage = context().getSharedPreferences(AppFavoritesPreferences.FILE_NAME,
                Context.MODE_PRIVATE);
        Set<String> original = new HashSet<>(storage.getStringSet("favorites", new HashSet<>()));
        String order = storage.getString("order", null);
        boolean hadFavorites = storage.contains("favorites");
        storage.edit().remove("favorites").remove("order").commit();
        try (ActivityScenario<AppsActivity> scenario = ActivityScenario.launch(AppsActivity.class)) {
            onView(withId(R.id.appsSearch)).perform(replaceText("Navegador de teste"), closeSoftKeyboard());
            onView(withId(R.id.appsGrid)).check((view, e) -> {
                if (e != null) throw e;
                assertEquals(1, ((GridView) view).getCount());
            });
            onView(withContentDescription("Adicionar aos favoritos: Navegador de teste")).perform(click());
            onView(withContentDescription("Remover dos favoritos: Navegador de teste"))
                    .check(matches(isDisplayed()));
            onView(withId(R.id.appsFavorites)).perform(click());
            scenario.recreate();
            onView(withId(R.id.appsSearch)).perform(closeSoftKeyboard());
            onView(withContentDescription("Remover dos favoritos: Navegador de teste"))
                    .check(matches(isDisplayed()));
            onView(withContentDescription("Remover dos favoritos: Navegador de teste")).perform(click());
            onView(withId(R.id.appsEmpty)).check(matches(isDisplayed()));
            onView(withId(R.id.appsAll)).perform(click());
            onView(withContentDescription("Adicionar aos favoritos: Navegador de teste"))
                    .check(matches(isDisplayed()));
            onView(withId(R.id.appsOrder)).perform(click());
            onView(withText("Nome: Z–A")).perform(click());
            assertEquals(AppLibraryPolicy.Order.NAME_DESC, new AppFavoritesPreferences(context()).getOrder());
            onView(withId(R.id.appsClearSearch)).perform(click());
            onView(withId(R.id.appsSearch)).check(matches(withText("")));
        } finally {
            SharedPreferences.Editor restore = storage.edit();
            if (hadFavorites) restore.putStringSet("favorites", original);
            else restore.remove("favorites");
            if (order == null) restore.remove("order");
            else restore.putString("order", order);
            restore.commit();
        }
    }
}
