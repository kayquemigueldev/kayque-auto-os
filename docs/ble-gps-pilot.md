# BLE GPS — experimental RC3

The existing Wi-Fi GPS remains available. The BLE option runs without IP or
internet, using Android as a GATT peripheral and iOS as a service-filtered
central. It does not replace the classic Bluetooth audio/AVRCP connection.

- The central generates a random service UUID and temporary 128-bit pairing
  key. Only the service UUID is advertised. Read the private QR with Companion.
- GATT writes and indications are bounded to 20 bytes, compatible with the
  default ATT MTU. The existing mutual HMAC authentication and AES-GCM GPS
  frames are reused. No location or key is logged or persisted.
- One connection at a time, sequence checks and bounded handshake/data
  deadlines. Lost readings are cleared on disconnect. Map and speed use the
  same age/quality policies as Wi-Fi.
- No Android mock location, system-level GPS injection, or offline map
  downloads. Existing map tiles still need connectivity unless already cached.
- The mode is session-scoped and explicitly selected in GPS pelo celular.
  Disable it and select Wi-Fi to go back. Changing modes generates a new key.

## Hardware acceptance (parked or passenger-operated)

1. Update Companion on the real iPhone and the RC3 APK on the 8227L.
2. On the central, open Ajustes > GPS pelo celular. If previously enabled,
   disable it first. Select Bluetooth LE. If advertising is unavailable, record
   the exact error and continue using Wi-Fi; classic audio alone does not
   prove BLE peripheral support.
3. Scan QR with Companion, return to the dashboard, then Connect. Authorize
   Bluetooth and precise location. Confirm acknowledged readings increment
   and map shows GPS celular.
4. Turn off Wi-Fi and cellular data in Settings while leaving Bluetooth on.
   Confirm new acknowledged readings. Lock the phone, wait, unlock and verify.
   Start music using the native Bluetooth player and check media controls.
5. Test reconnect with the phone briefly out of range, and a valid moving GPS
   reading with a passenger operating the screens. Do not operate while driving.
6. If the device does not provide BLE advertising, evaluate reversing the
   GATT roles; no compatibility claim until real hardware validation.

iOS background operation uses the existing user-started Core Location session
and bluetooth-central mode. Force-quitting the app stops that session.
The emulator is not evidence of the 8227L's physical radio capabilities.
