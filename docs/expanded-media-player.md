# Expanded media player (RC3 development)

Tap the dashboard artwork to open a larger player. The overlay uses the current
MediaPanel session and existing transport policy; it does not create a media
session, acquire audio focus or automatically start Bluetooth playback.

- One small blurred Golf snapshot per opening, compatible with API 23+.
- Source, artwork (when supplied by the player), track and artist update while open.
- Larger explicit previous/play/next controls reflect the same enabled states.
- The overlay covers the entire middle area (weather, car, speed and media); header and dock stay visible. Close, tap outside the small card within the region, Home or Android Back dismiss it.
- Dismiss on dashboard pause or module selection, retaining the existing GPS lifecycle.
- Respect dashboard brightness and full-screen preferences.

The initial Bluetooth source activation behavior is unchanged. Manual testing
on the 8227L is still required. Native speedometer remains authoritative.
