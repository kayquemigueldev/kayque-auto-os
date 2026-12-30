# Kayque Auto OS v2.0.0-rc1

Release candidate for the 8227L Android head unit. The version code is 2;
the application ID and minimum API (23) are unchanged. This is a normal
signed Android app, not replacement firmware.

## Changes since the first pilot

- Responsive dashboard and visual brightness compatibility.
- Hardware diagnostics, GPS monitoring and Bluetooth media controls.
- Authenticated local phone GPS bridge and native iOS Companion.
- GPS-based trip estimates with real/test separation.
- Responsive app grid, search, persistent favorites and sorting.

The phone bridge is Wi-Fi/TCP, not Bluetooth, and supplies only Kayque Auto OS.
It does not repair the central GPS antenna, inject a system location provider,
or provide location to Waze or Google Maps. The Companion must remain open in
the foreground; physical iPhone installation and vehicle interoperability
remain pending. See ios-companion.md and phone-gps-bridge.md.

## Build and verify (Windows)

From the repository root, keep the original signed v1 APK and reuse the same
external signing keystore. The versioned build compares the verified signer
certificate, checks the new version and writes a separate APK and checksum.

```powershell
$key = Join-Path $env:USERPROFILE ".android\kayque-auto-os-release.p12"
.\scripts\Build-PilotApk.ps1 -Keystore $key -ReleaseVersion "2.0.0-rc1" `
    -PreviousApk ".\dist\pilot\KayqueAutoOS-pilot.apk"
```

Enter the password only at the local signing prompt. Do not overwrite the
original APK or distribute the keystore. The APK is stored in
dist/releases/v2.0.0-rc1/KayqueAutoOS-v2.0.0-rc1.apk.

The build runs release compilation and debug unit tests. Run all debug
instrumentation tests separately. Smoke-test the signed APK on a clean or
previously release-signed secondary emulator before installing it in the car.

## Parked vehicle checklist

- [ ] Download the signed APK over a trusted shared local Wi-Fi.
- [ ] Install the APK, confirm dashboard and navigation buttons are visible.
- [ ] Open and return from apps, pin an app, close and reopen the launcher.
- [ ] Test volume, visual brightness and native Bluetooth audio controls.
- [ ] Open device diagnostics and allow satellite acquisition outdoors.
- [ ] Test trip screen and unavailable-speed behavior.
- [ ] Verify return to the factory launcher and normal Android settings.
- [ ] If Companion is installed on the iPhone, test local network pairing,
  precise location, valid readings, and disconnect clearing.
- [ ] Any moving test must be operated by a passenger; retain the vehicle's
  original speedometer.

If the previous app was uninstalled, the new installation starts with
default settings. A clean install does not recover old app preferences.
The archived v1 package is available for a manual rollback, but Android
generally does not allow installing an older version over a newer one.
Do not bypass the downgrade protection; uninstalling a newer app may erase
its data. Keep factory applications and firmware intact.
