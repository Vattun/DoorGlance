# DoorGlance Android release 1.0.9

- Application ID: `se.vattun.doorglance`; version code 15; min SDK 34 (Android 14), target and compile SDK 36 (Android 16).
- Same package and signing key as 1.0.4 through 1.0.8, allowing an in-place upgrade. Older legacy `se.unidi.app` versions remain separate installations.
- Introduced in 1.0.6: show the stream URL during unsaved setup and mask it once saved; simplify the camera IP label and remove redundant missing-address guidance; Donate uses the supplied Ko-fi widget account ID and native blue button.
- Added local Automatic setup wizard: Wi-Fi default gateway and DNS-SD discovery, optional bounded private subnet scan, explicit SHA-256 verification before API authentication, Protect settings shortcut and user-initiated key paste, automatic doorbell and RTSPS lookup, authenticated camera-address lookup. Manual fallback collapsed by default; all three remote gateway credential fields remain hidden.
- Initial TLS discovery deliberately aborts after observing the certificate; no API key or application data is sent until the user verifies the pin. Temporary talkback discovery never captures or transmits audio. Creating a missing stream/session requires explicit approval.
- Alert behaviour label, disabled grey External access block, Share (GitHub README via Android share sheet) and Donate (Ko-fi browser link) footer.
- Local Wi-Fi/Protect only. External access is still marked as coming later. No root-assisted setup, gateway software, ads, billing or paywall dependencies.
- Added user-selectable on-call behaviour and independently opted-in automatic speaker and microphone. Both audio controls default to Off. Mic capture starts only with foreground call visibility and permission; test rings cannot transmit. Manual changes persist for the current call.
- Added on-device QR generation and camera scanning (ZXing). A trusted QR transfers the complete local controller and paired doors with the named receiving device. It contains credentials; keep it private. Per-phone Android permissions and audio defaults are not copied.
- Up to 16 doorbells on one controller, with independent stream and talkback addresses. Existing configs migrate to a list. Incoming ring and test events use the selected door's configuration. One call at a time.
- 55 JVM unit tests passed, including setup automation tests.
- Android SDK 36, Build Tools 36.0.0, ECJ and D8 release mode were used to compile, merge resources, dex and align the APK in this environment. A standard Gradle project is provided for normal development; the Gradle release task itself was not run for this build.
- The APK is signed with the same private release key as 1.0.2. The key remains excluded from the delivered APK and source. No preconfigured connection secrets are included.
- Physical phone installation, Wi-Fi/mDNS discovery, optional subnet search, controller/stream/talkback lookup, QR scanning, actual multi-doorbell ringing, live video/talkback and device-list persistence, locked/unlocked alert behavior and Android 14/15 compatibility still require validation on real hardware. The Ko-fi widget script uses the account-ID URL; the live destination could not be verified here (HTTP 403). Confirm Donate on a physical phone. No publication to GitHub or Google Play performed.

## Changes in 1.0.7

- Devices box: persistent local history of names for successfully generated setup QR codes; no scan/online confirmation, no prior QR history, no QR contents stored.
- Split Alert behaviour into independent locked/sleeping and unlocked choices, retaining the existing preference as both defaults. Select the appropriate setting at ring time. Allow automatic video when the app is focused; otherwise use the system full-screen intent when selected. Android may show a heads-up notification instead while another app is in use.
- Update permission checks to use either automatic-video preference.

## Changes in 1.0.8

- Enable Media3 decoder fallback at initialization; on video decoder errors recreate the player, first with synchronous MediaCodec queueing, then with alternatives excluding the last known failed decoder and preferring software if available. Stop after the alternate attempt to avoid looping on the broken codec.
- Display specific sanitized playback error codes and a helpful H.264 compatibility suggestion after decoder failures. Retry other playback errors up to three times before stopping. Keep TLS pinning, transport and buffer settings unchanged.
- This addresses the observed Pixel 8a HEVC decoder runtime failure but physical playback on that device is not yet verified. No software decoder is bundled; alternatives depend on the Android device.

## Changes in 1.0.9

- Replace just the Media3 1.8.0 Opus RTP reader (Apache License 2.0) with an RFC 7587-compatible implementation. Generate the Android decoder header from SDP format, then forward raw RTP audio packets including the first; recognize optional in-band legacy headers without requiring them. Package the stripped upstream AAR plus replacement source for reproducible Gradle and release builds.
- If an incoming audio renderer or recognized audio RTP parser fails, recreate the player once with the audio track deselected, leaving the independent microphone talkback available. Clearly disable the speaker for that call.
- Retain 1.0.8 HEVC decoder recovery. On the Pixel 8a log, the alternate HEVC decoder was selected before the Opus parser failed; actual first-frame rendering and sound still require physical testing. No camera encoding is automatically changed.
