# Kayque Auto OS Companion — iPhone pilot

The iOS app sends transient Core Location samples to the existing Android
dashboard using KAOSGPS1 over local TCP 8765. No Android changes are required.
It is an explicitly started experimental GPS bridge with background location support, not a replacement for the
vehicle speedometer and not a location provider for Waze or Google Maps.

## Build on macOS

The repository contains a native SwiftUI Xcode project (no XcodeGen or third-party
packages). Use Xcode 15 or newer with support for the installed iOS version.
The pilot targets iOS 16 and newer. From the repository root:

```sh
xcodebuild -version
swift test --package-path ios
xcodebuild -project ios/KayqueCompanion.xcodeproj -scheme KayqueCompanion \
  -configuration Debug -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
open ios/KayqueCompanion.xcodeproj
```

The Swift Package tests exercise the same source files compiled into the app.
Fixed HMAC and encrypted-frame vectors were generated using Android's Java
PhoneGpsProtocol implementation. The Xcode app scheme is for building and
running the app; run the protocol tests using the Swift Package command above.

In Xcode, select the KayqueCompanion target, Signing & Capabilities, and your
Apple development team. Connect and select the iPhone as the run destination;
allow Developer Mode when iOS requires it. Run the app. The bundle identifier
may need to be changed if it is unavailable to your team. Do not commit signing
credentials or personal Xcode settings. This is a development installation,
not an App Store release.

## Simulator smoke test

If a physical iPhone is not available, use an iOS simulator in the same Xcode
project. All simulator fixes are explicitly marked synthetic, including when
Core Location omits its source information. In Xcode or simctl, set a test
location only after starting the session and granting location permission.
A static test position might not provide usable speed or speed accuracy. An
acknowledged update confirms transport, but not real GPS measurement.
Stop sharing and confirm the receiver clears the reading. The simulator is not proof of background delivery; use a physical iPhone with the debugger disconnected.

## Parked vehicle acceptance

1. Connect the iPhone and Android central to a shared trusted local network.
   A phone hotspot may also work if the devices can reach one another; test it.
2. In the central, open Settings > GPS pelo celular, enable it, and note the
   displayed local IPv4 and 32-character hexadecimal pairing key privately.
   Return to the dashboard before connecting.
3. In the Companion, enter the IPv4 (the optional :8765 suffix is accepted)
   and pairing key. Tap Conectar e compartilhar. Grant local network access
   and precise location while using the app.
4. Once Core Location returns a recent fix, the Companion authenticates the
   receiver, sends encrypted readings and counts transport acknowledgements.
   A valid speed appears only if the required sensor accuracy is available.
   With poor or absent speed accuracy, expect a dash, not a made-up zero.
5. With a confirmed session, lock the iPhone, open Control Centre, and switch
   apps. Confirm acknowledgements continue without re-entering the key. Interrupt
   Wi-Fi and then restore it on the same network; the receiver must clear the
   old speed during the interruption and the Companion should reconnect with the
   existing in-memory key. Stop sharing explicitly to clear the receiver.
6. Test a wrong key, denied location/local network permission, and an old fix.
   No sensitive samples are transmitted to a server that cannot authenticate.
   A rejection or disconnect must not retain an old speed on the central.
7. To test live velocity, arrange a safe passenger-operated test and compare
   against the original vehicle speedometer. Do not operate the app while driving.

If there are no acknowledgements, check the dashboard is open, both devices
are reachable on the local network, and the key still matches the central
session. Some Wi-Fi routers/hotspots isolate clients. Avoid router port
forwarding or exposing TCP 8765 publicly. On iPhone, verify Kayque Companion
has Local Network and precise Location permission in Settings.

## Bench test without the car

After installing the Companion, use the Windows computer on the same trusted
local network as the iPhone. The demo uses the production Java receiver and
prints no coordinates. The iPhone uses the displayed temporary pairing key.
Replace the IP with the computer's own private IPv4 (from `ipconfig`).

```powershell
$demoDir = Join-Path $env:TEMP "kayque-ios-receiver"
New-Item -ItemType Directory -Force $demoDir | Out-Null
$src = "app/src/main/java/dev/kayquemiguel/autoos/infrastructure"
javac -encoding UTF-8 -d $demoDir "$src/PhoneGpsFix.java" "$src/PhoneGpsProtocol.java" "$src/PhoneGpsReceiver.java" "scripts/PhoneGpsReceiverDemo.java"
if ($LASTEXITCODE -ne 0) { throw "Falha ao compilar receptor." }
java -cp $demoDir PhoneGpsReceiverDemo 192.168.1.10
```

Allow local Java traffic only if a firewall prompt appears on this trusted
private network. Do not disable the firewall or forward ports on the router.
Confirm a connection, readings, and that Stop clears the receiver. Ctrl+C
stops the bench receiver. This test does not substitute for vehicle validation.

## Lifecycle and privacy

- Location is sampled only after an explicit tap to share. The location
  background mode is enabled solely during that session; the system location
  indicator remains visible. No Always permission, server, logging, stored
  history or saved pairing key. Locking the screen is permitted.
- The TCP client accepts only numeric local IPv4 addresses, has bounded
  frames and deadlines, uses a fresh cryptographic nonce per connection,
  checks the server proof before sending, and waits for each acknowledgement.
- The sender computes age from the Core Location timestamp and monotonic
  elapsed time, rejects old/future fixes, and marks software-simulated samples.
- A fresh location callback drives sending in addition to the foreground
  timer. Network failures use increasing retry intervals capped at 30 seconds;
  initial unsuccessful pairing stops after five failures. After at least one
  confirmed frame, retry while the user-started session is active and a fresh
  fix is available. Invalid server proof or malformed protocol stops immediately.
  The receiver's own expiration remains active.
- Backgrounding no longer stops the session. Stop sharing releases the GPS,
  cancels transport and clears the in-memory pairing state. Force quitting,
  system termination, permissions and iOS power/network policies can interrupt
  background delivery; it is not a guaranteed always-on service. No automatic
  sharing on a new launch. Test locked-screen delivery on a real iPhone without
  the Xcode debugger attached; stop sharing when not driving to save battery.

Actual Xcode compilation, Swift tests and interoperability with the physical
iPhone and central must be verified on macOS/device before accepting this pilot.


## QR pairing (RC3)

1. On the central, open Settings > GPS pelo celular and activate the feature.
2. In the Companion, tap Ler QR Code, allow camera access and scan the code.
3. Return the central to its dashboard so the receiver listens. Tap Conectar
   e compartilhar on the phone. No typing, internet server or image upload is
   required. Both devices must still share a reachable local network.
4. Keep the QR private: the code contains the same temporary 128-bit pairing
   secret as manual entry. It is not persisted, is protected from Android
   screenshots, and becomes invalid when pairing is disabled or the central
   app process terminates. Use a new code after such a change.
5. The first usable private Wi-Fi/Ethernet address is encoded. If unreachable
   on a multi-network central or the camera is unavailable, use manual pairing.
   Invalid codes/public addresses/other ports are rejected; scanning never
   opens URLs or starts location without the explicit Connect button.

The Android encoder uses ZXing locally; the iPhone scanner uses VisionKit on
supported devices. Test the actual QR on a physical iPhone; a simulator has
manual entry but cannot validate camera scanning.
