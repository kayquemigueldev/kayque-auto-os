package dev.kayquemiguel.autoos.infrastructure;

/** Web Mercator slippy-map tile coordinates. */
public final class MapTileProjection {
    public static final int MIN_ZOOM = 12, MAX_ZOOM = 18, DEFAULT_ZOOM = 16;
    private static final double MAX_LAT = 85.05112878;
    private static final double EARTH_CIRCUMFERENCE = 40075016.68557849;
    private MapTileProjection() {}

    public static double tileX(double longitude, int zoom) {
        double normalized = ((longitude + 180.0) % 360.0 + 360.0) % 360.0;
        return normalized / 360.0 * (1 << zoom);
    }

    public static double tileY(double latitude, int zoom) {
        double lat = Math.toRadians(Math.max(-MAX_LAT, Math.min(MAX_LAT, latitude)));
        double raw = (1.0 - Math.log(Math.tan(lat) + 1.0 / Math.cos(lat)) / Math.PI) / 2.0 * (1 << zoom);
        return Math.max(0.0, Math.min((1 << zoom) - 1e-9, raw));
    }

    public static int wrapX(int x, int zoom) {
        int n = 1 << zoom;
        return ((x % n) + n) % n;
    }

    public static boolean validY(int y, int zoom) {
        return y >= 0 && y < (1 << zoom);
    }

    public static double metersPerPixel(double latitude, int zoom, double tileSize) {
        double lat = Math.max(-MAX_LAT, Math.min(MAX_LAT, latitude));
        return Math.cos(Math.toRadians(lat)) * EARTH_CIRCUMFERENCE / ((1 << zoom) * tileSize);
    }

    public static int clampZoom(int zoom) {
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));
    }
}
