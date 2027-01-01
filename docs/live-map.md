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

## RC4 signed APK regression

RC3 reproduced on Android 8.1/API 27 with the signed APK and a synthetic GPS
fix: the main thread failed inside `okhttp3.internal.Util` during
`MapTileClient` initialization. Logcat reported `NoClassDefFoundError` for a
Kotlin text class, with an underlying `IllegalAccessError` in obfuscated code.
The debug APK and the map without a GPS fix did not exercise this path.

RC4 disables the experimental scoped release optimization. The resulting
APK can be larger; reliability takes priority on the pilot. Do not re-enable
optimization without testing the signed artifact. Tile-client startup failures
also leave the dashboard operational and the map in an unavailable-imagery
state rather than crashing.

Before installing on the Golf:

1. Sign RC4 with the existing release key; compare against signed RC3.
2. Install the **signed** RC4 on the API 27 test emulator (upgrade the signed RC3).
3. Open Navigation without GPS, then provide a synthetic GPS fix using ADB
   emulator geo commands. Confirm a position and tile rendering or a graceful
   no-imagery state. Check logcat for new fatal errors.
4. Repeat with a real authenticated Companion GPS reading and verify media controls.
5. Check physical 8227L separately. The unsupported Android BLE advertising mode
   remains experimental; reversing BLE roles is a separate change.
