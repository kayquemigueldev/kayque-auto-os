package dev.kayquemiguel.autoos;

import dev.kayquemiguel.autoos.infrastructure.LiveMapPosition;
import dev.kayquemiguel.autoos.infrastructure.MapTileProjection;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LiveMapPositionTest {
    @Test public void phoneAndNativePositionsDoNotNeedUsableSpeed() {
        long now = 10_000_000_000L;
        LiveMapPosition phone = LiveMapPosition.create(-27, -48, 34, now - 1000, now, true, false);
        assertNotNull(phone);
        assertTrue(phone.phone);
        assertFalse(phone.simulated);
        LiveMapPosition central = LiveMapPosition.create(0, 0, 10, now, now, false, true);
        assertNotNull(central);
        assertFalse(central.phone);
        assertTrue(central.simulated);
    }

    @Test public void staleOrInvalidPositionsAreNotDisplayed() {
        long now = 10_000_000_000L;
        assertNull(LiveMapPosition.create(0, 0, 10, now - 5_000_000_000L, now, false, false));
        assertNull(LiveMapPosition.create(0, 0, 10, now + 1, now, false, false));
        assertNull(LiveMapPosition.create(Double.NaN, 0, 10, now, now, false, false));
        assertNull(LiveMapPosition.create(0, 181, 10, now, now, false, false));
        assertNull(LiveMapPosition.create(0, 0, 501, now, now, true, false));
        LiveMapPosition initial = LiveMapPosition.create(0, 0, 10, now, now, false, false);
        assertTrue(initial.isFresh(now + 4_999_999_999L));
        assertFalse(initial.isFresh(now + 5_000_000_000L));
    }

    @Test public void mercatorWrapsLongitudeAndClampsPolarCoordinates() {
        int z = 16, n = 1 << z;
        assertEquals(n/2.0, MapTileProjection.tileX(0, z), 1e-8);
        assertEquals(n/2.0, MapTileProjection.tileY(0, z), 1e-8);
        assertEquals(0, MapTileProjection.tileX(180, z), 1e-8);
        assertEquals(0, MapTileProjection.wrapX(n, z));
        assertEquals(n-1, MapTileProjection.wrapX(-1, z));
        assertTrue(MapTileProjection.tileY(90, z) >= 0);
        assertTrue(MapTileProjection.tileY(-90, z) < n);
        assertFalse(MapTileProjection.validY(-1, z));
        assertFalse(MapTileProjection.validY(n, z));
        assertEquals(MapTileProjection.MAX_ZOOM, MapTileProjection.clampZoom(99));
        assertTrue(MapTileProjection.metersPerPixel(-27, z, 256) > 0);
    }
}
