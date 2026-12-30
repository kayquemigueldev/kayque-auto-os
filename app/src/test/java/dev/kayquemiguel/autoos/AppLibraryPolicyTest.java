package dev.kayquemiguel.autoos;

import dev.kayquemiguel.autoos.domain.AppEntry;
import dev.kayquemiguel.autoos.infrastructure.AppLibraryPolicy;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class AppLibraryPolicyTest {
    private final AppEntry radio = new AppEntry("Rádio", "p.media", "Radio");
    private final AppEntry maps = new AppEntry("Mapas", "p.maps", "Maps");
    private final AppEntry music = new AppEntry("Música", "p.media", "Music");
    private final List<AppEntry> catalog = Arrays.asList(radio, maps, music);

    private Set<String> favorites(AppEntry... apps) {
        Set<String> keys = new HashSet<>();
        for (AppEntry app : apps) keys.add(AppLibraryPolicy.key(app));
        return keys;
    }

    @Test public void searchIgnoresCaseAccentsAndOuterWhitespace() {
        assertEquals(Collections.singletonList(radio), AppLibraryPolicy.select(catalog,
                Collections.emptySet(), "  RADIO ", false, AppLibraryPolicy.Order.NAME_ASC));
        assertTrue(AppLibraryPolicy.select(catalog, Collections.emptySet(), "unknown",
                false, AppLibraryPolicy.Order.NAME_ASC).isEmpty());
    }
    @Test public void favoriteFilterUsesFullComponentNotPackage() {
        assertEquals(Collections.singletonList(music), AppLibraryPolicy.select(catalog,
                favorites(music), "", true, AppLibraryPolicy.Order.FAVORITES_FIRST));
    }
    @Test public void defaultOrderPinsFavoritesThenSortsByName() {
        assertEquals(Arrays.asList(radio, maps, music), AppLibraryPolicy.select(catalog,
                favorites(radio), "", false, AppLibraryPolicy.Order.FAVORITES_FIRST));
    }
    @Test public void explicitAlphabeticalOrdersOverrideFavoritePriority() {
        assertEquals(Arrays.asList(maps, music, radio), AppLibraryPolicy.select(catalog,
                favorites(radio), "", false, AppLibraryPolicy.Order.NAME_ASC));
        assertEquals(Arrays.asList(radio, music, maps), AppLibraryPolicy.select(catalog,
                favorites(maps), "", false, AppLibraryPolicy.Order.NAME_DESC));
    }
    @Test public void filterAndSearchIntersectWithoutGhostEntries() {
        Set<String> pins = favorites(radio, maps);
        pins.add("uninstalled/OldActivity");
        assertEquals(Collections.singletonList(maps), AppLibraryPolicy.select(catalog,
                pins, "ma", true, AppLibraryPolicy.Order.NAME_ASC));
        assertTrue(AppLibraryPolicy.select(catalog, pins, "musica", true,
                AppLibraryPolicy.Order.NAME_ASC).isEmpty());
        assertEquals(2, AppLibraryPolicy.select(catalog, pins, "", true,
                AppLibraryPolicy.Order.NAME_ASC).size());
    }
    @Test public void selectionDoesNotMutateCatalogOrFavorites() {
        Set<String> pins = favorites(radio);
        AppLibraryPolicy.select(catalog, pins, "", false, AppLibraryPolicy.Order.NAME_ASC);
        assertSame(radio, catalog.get(0));
        assertEquals(favorites(radio), pins);
    }
    @Test public void duplicateLabelsHaveStableDistinctComponentOrder() {
        AppEntry one = new AppEntry("Player", "a.player", "Launcher");
        AppEntry two = new AppEntry("Player", "b.player", "Launcher");
        assertEquals(Arrays.asList(one, two), AppLibraryPolicy.select(Arrays.asList(two, one),
                Collections.emptySet(), "", false, AppLibraryPolicy.Order.NAME_ASC));
    }
}
