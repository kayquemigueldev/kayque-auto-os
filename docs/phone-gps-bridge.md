# Phone GPS Bridge — receiver and protocol v1

## Scope

The Android dashboard can explicitly select the phone instead of its native GPS.
No Android mock location, root, firmware changes, remote server, or persistent
location history. The iOS companion and third-party navigation integration are
separate work. This is an experimental local protocol, not a certified
speedometer; keep the original vehicle speedometer available.

Settings > GPS pelo celular enables one process-scoped pairing key. The receiver
runs only while MainActivity is resumed. Leaving it closes the sockets and clears
the last fix. Disabling the feature (or Android terminating the app) invalidates
the pairing key. When a phone reading is absent, invalid for speed, disconnected
or stale, the dashboard shows a dash, not native GPS or an invented zero.
Simulated readings are explicitly labeled. The original GPS behavior remains
the default.

## Local network

Use the same Wi-Fi network, a phone hotspot, or the multimedia unit's own
password-protected Wi-Fi hotspot. The receiver binds TCP 8765 to IPv4 loopback
and up to two local IPv4 Wi-Fi/Ethernet/hotspot addresses, never a wildcard or
cellular/VPN address. If Android reports no eligible Wi-Fi/Ethernet address,
RC6 inspects active local Wi-Fi/AP interfaces for assigned private IPv4 addresses.
For the legacy gateway 192.168.43.1 only, known bridge/tether interfaces are
also accepted. The gateway is not hardcoded as a listener address: it must
actually be assigned to an eligible interface. It accepts private/link-local or loopback
peers only. No port forwarding on a router is required. Re-enter the dashboard
after changing network. Android 17+ requires local network permission; if
requested, grant it and reopen the GPS option. Android 8.1 is the pilot target.

The 128-bit random pairing key is shown as text and QR only in the protected setup dialog,
kept in memory, and excluded from reports. Keep it private; disable and
reactivate to rotate it. The proof and encryption below protect against
unauthorized local peers and replay; this does not prevent denial of service,
traffic analysis, compromised paired endpoints or fabricated phone sensor data.
The sender must authenticate the receiver before sending location.

## Wire format (for the future iOS companion)

TCP, US-ASCII, LF-terminated lines, at most 256 ASCII bytes per line. Read timeout
approximately 3 seconds. All hex fields are lowercase when emitted (no prefix).
Use cryptographically secure random nonces, one fresh client nonce per
connection. Never reuse a sequence number with the same session key.

1. Server sends `KAOSGPS1 <serverNonceHex>` (16 random bytes).
2. Client sends `AUTH <clientNonceHex> <clientProofHex>` (16 random bytes and
   32-byte HMAC).
3. Server verifies client proof, grants only one authenticated sender at a time,
   and sends `AUTHOK <serverProofHex>`. Client verifies server proof before sending.
4. Derive the session key, then transmit one fix per second. Server replies
   `OK` after a valid frame. This is transport acknowledgement, not a claim
   that the GPS is usable or correct. Bad authentication, malformed data,
   replay, timeout or disconnect closes the connection. Reconnect with fresh
   nonces. No fixes are persisted.

Let P be the 16-byte key decoded from the 32 hex characters shown on the central.
S and C are the 16-byte server and client nonces. Concatenation is bytewise.

- HMAC-SHA256(P, ASCII("KAOSGPS1/client") || S || C) = client proof
- HMAC-SHA256(P, ASCII("KAOSGPS1/server") || S || C) = server proof
- First 16 bytes of HMAC-SHA256(P, ASCII("KAOSGPS1/key") || S || C) = AES-128 session key

Frame: `<sequence>:<ciphertextAndTagHex>`. Sequence is a positive, strictly
increasing signed 64-bit decimal integer (starting at 1, no leading zero).
AES/GCM/NoPadding uses the 12-byte IV 4 zero bytes + sequence (8 bytes,
big endian). AAD is ASCII KAOSGPS1. Tag is 16 bytes appended to ciphertext.
Plaintext is 57 bytes in network byte order:

| Field | Type | Valid values |
|---|---|---|
| Simulated | uint8 | 0 real, 1 synthetic |
| Latitude | float64 | -90..90 |
| Longitude | float64 | -180..180 |
| Horizontal accuracy (m) | float64 | 0..10000 |
| Speed (m/s) | float64 | -1 unavailable, 0..100 |
| Speed accuracy (m/s) | float64 | -1 unavailable, 0..100 |
| Course (degrees) | float64 | -1 unavailable, 0..<360 |
| Age at transmission (ms) | int64 | 0..4999 |

Float fields use IEEE 754 binary64. All values must be finite. The Android
receiver conservatively adds elapsed time from the beginning of frame
reception using its monotonic clock; it never compares phone and Android wall
clocks. The speed policy accepts horizontal accuracy <=50 m and known speed
accuracy <=3 m/s; unknown speed or poor accuracy renders a dash. Missing
updates expire in under five seconds (socket timeout may clear earlier). Future
iOS code must use the age of CLLocation itself, not the time of retransmission.

## PC simulation

From the repository root on Windows, build/install the debug APK, enable phone
GPS in Settings, copy the key privately, and return to the dashboard. With an
ADB-connected emulator:

```powershell
& $adb -s emulator-5554 forward tcp:8765 tcp:8765
$demoDir = Join-Path $env:TEMP "kayque-phone-gps-demo"
New-Item -ItemType Directory -Force $demoDir | Out-Null
$src = "app/src/main/java/dev/kayquemiguel/autoos/infrastructure"
javac -encoding UTF-8 -d $demoDir "$src/PhoneGpsFix.java" "$src/PhoneGpsProtocol.java" "scripts/PhoneGpsBridgeDemo.java"
if ($LASTEXITCODE -ne 0) { throw "Falha ao compilar simulador." }
java -cp $demoDir PhoneGpsBridgeDemo 127.0.0.1 8765
& $adb -s emulator-5554 forward --remove tcp:8765
```

Paste the key into the program prompt, not a command-line argument. Synthetic
latitude/longitude are 0,0. Expected speeds: 0, 36, 72, 18, 0 km/h, followed by
a dash on disconnect. Turn off phone GPS to return to the central receiver.

## RC6 offline hotspot pilot (Android 8.1)

The pilot iPhone joined the central's Wi-Fi hotspot and received a private
IPv4 address from DHCP with gateway 192.168.43.1 despite having no internet.
RC5 did not expose a pairing QR because it found no upstream network address.
RC6 adds the constrained downstream-interface fallback above. The existing
Wi-Fi pairing format, authentication and iOS Companion remain unchanged.

1. Park the vehicle. Enable the central's password-protected hotspot.
2. Join that Wi-Fi network from iPhone; the no-internet indication is expected.
3. In the central, disable any previous phone GPS session, enable Wi-Fi GPS
   and check for the QR/address matching the hotspot gateway.
4. Scan in Companion, return to the dashboard, then confirm sharing.
5. With cellular data disabled but Wi-Fi still associated, verify confirmed
   readings increase, then lock iPhone and observe continued updates/retry.

Physical acceptance remains pending. DHCP alone does not establish TCP
reachability, iOS local-network permission, or successful GPS authentication.
Map tiles may be unavailable without internet; live GPS transport is separate.
If no QR appears, or no confirmed readings arrive, inspect interface names,
addresses and listener state instead of broadening the listener to all interfaces.
