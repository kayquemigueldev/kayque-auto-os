# Kayque Auto OS — Physical device pilot

The first device pilot is a normal, signed Android application, not replacement firmware.
The actual 8227L Android API level, vendor services, storage, and hardware behavior still
need validation. The APK requires API 23 or higher; the emulator baseline is API 27.

## Build and signing (Windows)

Keep the release signing key outside the repository. Create it **once** and protect the
file and password; updates on older Android devices must reuse the same signing certificate.
Never send the keystore or its password to GitHub, the head unit, or a file-sharing server.

From the repository root:

```powershell
$keyDirectory = Join-Path $env:USERPROFILE ".android"
New-Item -ItemType Directory -Path $keyDirectory -Force | Out-Null
$key = Join-Path $keyDirectory "kayque-auto-os-release.p12"

if (-not (Test-Path -LiteralPath $key)) {
    keytool -genkeypair -storetype PKCS12 -keystore $key -alias kayque-auto-os `
        -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Kayque Auto OS"
    if ($LASTEXITCODE -ne 0) { throw "Key generation failed." }
}
.\scripts\Build-PilotApk.ps1 -Keystore $key
```

Enter passwords only at the interactive prompts. Save a protected backup of the keystore.
The script builds the release variant, checks the application ID and minimum API, rejects
debug/test components from the manifest, aligns and signs the package, validates its
signature, and writes the APK and SHA-256 checksum to `dist/pilot/`.
It will not overwrite a previous pilot artifact.

To verify the artifact again:

```powershell
.\scripts\Build-PilotApk.ps1 -VerifyApk ".\dist\pilot\KayqueAutoOS-pilot.apk"
```

The current debug APK and the pilot have different signatures, but the same application ID.
Do not uninstall the development app or overwrite its data automatically. Use a clean
secondary emulator to smoke-test the signed APK before testing on the head unit.

## Compatibility and installation

- [ ] Park safely; keep the vehicle stationary throughout configuration and testing.
- [ ] Record the original launcher, Android version, model, available storage, and display size.
- [ ] Confirm the device is at least API 23 if its Android settings expose the API level.
- [ ] Make sure the normal Android settings and factory launcher can be accessed.
- [ ] Keep the original firmware and all factory apps installed.
- [ ] Verify the signed release APK and record its SHA-256.
- [ ] Install only the signed APK, not the debug APK or instrumentation APK.

For a head unit without USB, transfer only the APK using a trusted local Wi-Fi network.
From the PC, use a temporary server bound to its private LAN IPv4 address with its document
root set to `dist/pilot/`. No credentials or project files should be in the served directory.
For example (replace the example address with the PC address on the same trusted network):

```powershell
python -m http.server 8765 --bind 192.168.1.10 --directory ".\dist\pilot"
```

Open `http://192.168.1.10:8765/KayqueAutoOS-pilot.apk` in the unit's browser. If Windows
asks for firewall access, allow it only on the intended private network; do not disable
the firewall. Stop the server with Ctrl+C immediately after the download. Do not port-forward
it or use a public Wi-Fi network. If possible, compare the downloaded APK's SHA-256 before
installation; otherwise do not install from an untrusted connection.

Permit installation from the browser or file manager only if Android requests it,
then disable that permission after installation. Launch Kayque Auto OS once from the apps
list **without** making it the default home. Check the UI, system settings, permissions,
and the back path to the factory launcher before choosing a default launcher.

## Device smoke test

- [ ] Home returns to whichever launcher is selected.
- [ ] Original launcher remains selectable.
- [ ] Settings open, back works, and system settings remain accessible.
- [ ] Media controls and volume work on the actual audio route.
- [ ] Native radio launches; the factory tuner still works.
- [ ] GPS fixes and weather work with location permission.
- [ ] Brightness and full-screen mode behave correctly on the real display.
- [ ] Navigation selection and return to home work.
- [ ] No crashes, unacceptable lag, or startup failures.
- [ ] Test ignition/suspend/resume only when safe and parked.

If anything fails, return to Android settings, select the original home app,
and uninstall Kayque Auto OS if necessary. Uninstalling removes its local preferences.
Do not wipe, root, unlock the bootloader, flash firmware, or remove factory packages.
A successful emulator test does not validate the vendor FM tuner, MCU, steering-wheel
controls, Bluetooth receiver, physical display, or ignition behavior.
