# Integrated live map (RC3 pilot)

Tap Navigation on the dashboard. The map replaces the weather and vehicle
columns, leaving the existing media panel and dock visible. It follows the
selected GPS position north-up with large zoom controls (12--18). Home or Back
returns to the original dashboard. Long-press Navigation to open an optional
external navigator. This is a position viewer, not routing or turn-by-turn
navigation.

- Existing GPS source selection is preserved: native receiver or authenticated
  Companion, never an automatic switch between them.
- A position is independent of whether GPS speed is available, must be less than
  five seconds old, and needs horizontal accuracy within 500 m. The lime marker
  and accuracy circle indicate the location; simulated input is purple and
  labeled "teste". No invented initial coordinates. Expired positions disappear.
- The lightweight Canvas view uses only visible standard OSM raster tiles. The
  provider is https://tile.openstreetmap.org, with identifying User-Agent,
  attribution, HTTPS, HTTP caching and conditional requests via OkHttp. The
  bounded cache is 32 MiB on disk and 24 decoded tiles in RAM. No bulk download,
  prefetch, reverse geocoder, coordinates log or tracking history. Map requests
  reveal the approximate displayed area to the tile provider; only the map tab
  makes tile requests. A lack of internet can leave the map blank or partially
  cached even if local GPS is working. The cache is not an offline map package.
- OSM standard tile service is best-effort and subject to
  https://operations.osmfoundation.org/policies/tiles/. Before broader
  deployment, reassess provider capacity/terms or use self-hosted/licensed tiles.
  Attribution links to https://www.openstreetmap.org/copyright.

## Acceptance

1. Park the vehicle. Open Navigation; verify the map and music controls remain
   in the dashboard. No GPS means no fabricated location.
2. Supply emulator GPS or a real authenticated iPhone fix. Verify the correct
   position, source and accuracy; the simulated label is visible on emulator.
3. Test zoom and return to Home. Disconnect remote GPS: the marker and tiles
   should clear instead of representing a stale vehicle location.
4. Interrupt internet while maintaining local GPS: previously cached tiles may
   still appear; uncached areas show the unavailable state. No fresh position
   is implied by a cached tile.
5. On the actual 8227L, confirm tile loading, responsiveness and legibility.
   Integration tests exercise layout without requiring a real internet tile service.
