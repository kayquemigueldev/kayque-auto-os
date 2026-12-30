# Kayque Auto OS v2.0.0-rc2

Update to RC1: versionCode 3, same application ID, minimum API and signing key.

## RC1 physical pilot (FF-5000/ac8227l)

- Android reports 10 but exposes API 27; panel is 1024 x 600 at 240 dpi.
- Dashboard, app favorites, visual brightness and physical controls worked.
- Native Bluetooth audio, track/artist metadata and previous/next worked after
  opening the original Bluetooth player. Start from iPhone alone could pause.
- No cover art was exposed as a bitmap in the pilot display.
- No usable native radio; GPS diagnostic and factory GpsTest did not show satellites.
- Real iPhone Companion pairing and actual trip measurements are still pending.

## Changes

- Viagem replaces Rádio in the bottom dock; radio remains optional in Settings.
- With notification access and no usable session, Abrir Bluetooth opens the
  configured player or the exact observed launcher com.ts.MainUI/com.ts.bt.BtConnectActivity
  if discoverable; otherwise the existing chooser. No commands on boot or auto-play,
  no global media keys, no proprietary broadcasts, no changes to factory audio routing.
  This reduces steps; the vendor player may still need a manual play tap.
- Preserve normal session controls. Artwork prefers the supplied bitmap, then
  attempts readable local content URIs in a background task, size-limited and
  discarded when session or track changes. No external artwork search or arbitrary
  file paths. If the device does not expose artwork, the music icon remains.
- Preferences are unchanged (same application ID and storage); no uninstall needed.

## Signed upgrade

Build, run debug instrumentation tests, then use the same signing certificate:

```powershell
$key = Join-Path $env:USERPROFILE ".android\kayque-auto-os-release.p12"
.\scripts\Build-PilotApk.ps1 -Keystore $key -ReleaseVersion "2.0.0-rc2" `
    -PreviousApk ".\dist\releases\v2.0.0-rc1\KayqueAutoOS-v2.0.0-rc1.apk"
```

Verify version on the release-signed emulator with an in-place install, then
upgrade the parked car via trusted local Wi-Fi. Verify retained favorites,
brightness, notification access, Bluetooth shortcut, play/pause/skip and trip dialog.
The real GPS bridge and cover availability cannot be guaranteed until vehicle
and physical iPhone tests are complete. No changes to stock firmware.
