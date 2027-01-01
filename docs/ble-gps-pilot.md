# BLE GPS - experimental RC5 (reversed roles)

RC3's Android-peripheral mode failed on the 8227L because the device reported
no LE advertising support. RC5 reverses only the BLE transport: Android scans
for a private service UUID and connects as GATT central; iPhone Companion
publishes the service as peripheral. Wi-Fi GPS and classic Bluetooth audio
are unchanged. BLE still requires working LE scanning and GATT on the head unit.

- New versioned QR `KAOSBLE2` / `ble2:` distinguishes incompatible RC3 BLE
  roles. Both apps must be updated; the existing Wi-Fi QR is unchanged.
- The pairing secret is temporary, not advertised or persisted. The existing
  mutually authenticated HMAC and AES-GCM GPS protocol is unchanged, including
  one peer, fresh nonces per transport, sequence and freshness checks, 20-byte
  fragments, serialized writes, indications and bounded connection/IO deadlines.
- Android 6–11 needs precise location permission and enabled location for BLE
  scanning; Android 12+ needs nearby-device scan/connect permission. The scan
  does not derive location from nearby devices.
- iOS foreground advertising is needed to establish a new link with Android.
  iOS documents that background service UUIDs move to the Apple-only overflow
  area. With `bluetooth-peripheral` and an active location session, an already
  connected link may continue receiving writes and sending GPS while locked;
  this requires real-device acceptance. After a link loss, open Companion again.
  https://developer.apple.com/library/archive/documentation/NetworkingInternetWeb/Conceptual/CoreBluetooth_concepts/CoreBluetoothBackgroundProcessingForIOSApps/PerformingTasksWhileYourAppIsInTheBackground.html
- An authenticated idle BLE link may stay connected when GPS is temporarily
  unavailable. No invented speed/coordinates are sent. Existing freshness
  policy expires old readings at the receiver. Explicit stop/disconnect clears
  connection state; no location is shared with other Android apps.
- Scan cycles and reconnect attempts are bounded/backed off. Force quitting
  Companion ends sharing. Map imagery still requires internet or cached tiles.

## Physical acceptance (parked or passenger-operated)

1. Update RC5 signed APK and Companion; first verify map with Wi-Fi GPS as on RC4.
2. Disable any active GPS mode, select Bluetooth LE, grant requested permissions.
   If scan capability fails, record the exact message; use Wi-Fi instead.
3. Scan the new QR in Companion, close settings and return to dashboard. Tap
   connect on the unlocked iPhone and leave Companion visible until readings
   are acknowledged. If not discovered after 40 seconds, reopen the app and retry.
4. Disable Wi-Fi and cellular data while leaving Bluetooth on. Check new readings
   and GPS age, then lock the phone. Verify readings continue and classic music
   plays/changes tracks. If connection is lost, unlock and reopen Companion.
5. Confirm stale data is removed on GPS outage and stop sharing. Confirm
   reconnection after returning to range with Companion visible. Test motion only
   when a passenger operates the screens or on a safe stationary test setup.
6. If the 8227L scanner cannot see the service, no BLE support is claimed. Wi-Fi
   sharing remains available. The emulator cannot establish hardware acceptance.
