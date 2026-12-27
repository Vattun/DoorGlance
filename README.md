# DoorGlance — Android 1.0.9

**Free. No advertisements, subscriptions or locked features. No root required.**

DoorGlance is an independent Android doorbell client for UniFi Protect. Receive a doorbell call with live video on your phone, including the lock screen where Android allows it, and optionally talk to your visitor. DoorGlance is not affiliated with Ubiquiti.

> **This release supports direct local Wi-Fi access only. External access (mobile data / away from home) will be added in a future release. No additional gateway server is required for local use.

**Optional server:** the standalone [DoorGlance-server](https://github.com/Vattun/DoorGlance-server) repository contains the gateway source, Proxmox LXC installer, Docker distribution and server documentation. The current Android release remains Wi-Fi-only.**

## Requirements

- Android 14 (API 34) or newer. Target SDK: Android 16 (API 36).
- A UniFi OS console with Protect and a compatible adopted doorbell that supports event notifications, RTSPS video and, for two-way audio, the Protect talkback endpoint.
- Your phone connected to a trusted Wi-Fi network that can reach the console and the doorbell talkback endpoint.
- A local Protect integration API key, the verified controller TLS certificate SHA-256 fingerprint and the doorbell's network address (for validating the talkback destination).

The application needs no Internet-facing port forwarding. **Do not expose Protect's API, RTSP(S) or camera audio ports to the Internet.** The app's local connection may work over other trusted routed networks, but remote access is not supported or tested in this release.

## 1. Install the APK

1. Download `DoorGlance-1.0.9.apk` from the trusted release source.
2. Open the APK on your phone using Files or the app that downloaded it.
3. If prompted, enable **Allow from this source** for that app, choose **Install**, then open DoorGlance. You may disable that installation permission afterwards.
4. No rooting or disabling Android security features is needed.

**Upgrading from DoorGlance 1.0.4 through 1.0.8:** install this signed release over your existing version. The Android package and signing key are unchanged; your saved setup and preferences remain available.

**Upgrading from UniDi or DoorGlance 1.0.3 and earlier:** Version 1.0.4 changes the Android package from `se.unidi.app` to `se.vattun.doorglance`. The new APK installs as a separate app, not an in-place update. Your old app's saved credentials, settings and Android permissions do not migrate automatically. Before uninstalling the old app, keep your private setup details and stop its monitoring to avoid duplicate calls. If another configured Android phone is available, use its Add device QR to configure the new app; otherwise enter your local settings manually. Re-enable the desired audio and startup preferences and complete Android permission setup again. Once the new installation works, uninstall the old app if desired. Future versions using the new package and the same release signing key can upgrade it in place.

An earlier gateway-based UniDi installation will not monitor the gateway in this local-only release; its previously saved local fields, if present, can be used to configure a direct connection. Keep a private backup of your previous gateway pairing data before upgrading. No server update is included.

## 2. Recommended first-time setup: Automatic setup

1. Connect the phone to a trusted Wi-Fi network that can reach your Protect console. Open DoorGlance, expand **Wi-Fi setup** and tap **Automatic setup**.
2. Select your console. DoorGlance checks the Wi-Fi default gateway, the previously entered address (if any), and local DNS-SD/mDNS service advertisements. Results are possible HTTPS controllers, not authenticated Protect identities. If the correct one is missing, choose **Search local subnet** (one directly connected private IPv4 /24 at most) or enter the console address manually. VLAN isolation, multicast filtering, custom addresses/ports and unadvertised controllers can prevent discovery. No credentials or HTTP requests are sent during discovery.
3. DoorGlance retrieves the presented TLS certificate. Compare its SHA-256 fingerprint with the real console through an independent trusted administrative channel, then confirm **I independently verified this fingerprint**. Do not approve unknown or unexpectedly changed fingerprints. An unchanged, previously approved certificate for the same origin does not require confirmation again. The initial unauthenticated TLS probe deliberately aborts before sending application data; subsequent API calls use the approved pin.
4. Choose **Open Protect integration settings**, create a dedicated Protect API key with sufficient integration permissions, and copy it privately. Browser UI paths may vary; use a trusted browser connection or the official Protect interface if the shortcut does not work. Return to DoorGlance and tap **Paste API key**, or enter it manually. Android prevents DoorGlance from reusing credentials from another app. A previously saved key is prefilled only for the same verified controller.
5. Tap **Find doorbell**. If exactly one supported doorbell is identified, it is selected automatically and named from Protect; otherwise choose a camera. The wizard retrieves available RTSPS streams, preferring medium, then low, then high. If none are available, explicitly approve enabling a medium stream in Protect, or enter an existing URL. Available qualities can be changed. The video stream URL is visible while reviewing first-time setup; after saving, the manual setup field masks the URL.
6. The wizard tries the camera list and details for an address. If unavailable, tap **Find talkback address** and approve a temporary session lookup through the authenticated Protect API. No phone microphone or audio packets are used by setup; the camera session may be briefly reserved. Confirm the returned destination or type the expected camera/console address.
7. Review and tap **Save setup & start**. Complete the guided Android permissions and confirm the monitoring status is listening. Existing additional doors are retained when using the same verified controller. The app does not save credentials until the final confirmation.

The external gateway origin, app token and gateway certificate fingerprint remain hidden in this local-only release. The **External access** block stays greyed out.

## 3. Manual fallback: Obtain the local Protect settings

### Controller HTTPS origin and API key

Open the UniFi console directly on your local network and sign in as an authorized administrator. In Protect, open **Integrations** (in applicable Protect versions, the path is `/protect/integrations/`), create a dedicated API key named DoorGlance, and copy it privately. UI labels may vary by firmware. Use the local integration key, not your UniFi account password.

Use the console's local HTTPS origin (scheme, address and optional port only, with no trailing API path). For example, `https://protect.example.test` is a placeholder for your own console.

### Controller SHA-256 certificate fingerprint

Open the local console through a trusted connection and inspect its server certificate. Copy the SHA-256 fingerprint (64 hexadecimal digits; colons are accepted). If the certificate is self-signed, independently verify that it is the real controller certificate before trusting it.

If you have OpenSSL installed on a trusted computer, substitute your own local console host for `CONSOLE_HOST`:

```sh
openssl s_client -connect CONSOLE_HOST:443 -servername CONSOLE_HOST </dev/null 2>/dev/null | openssl x509 -noout -fingerprint -sha256
```

This command retrieves a fingerprint, not independent proof of authenticity. Compare it with the console's certificate through a trusted administrative channel. The RTSPS endpoint must present the same pinned certificate for this version to play encrypted video. Never blindly accept an unexpected fingerprint or turn certificate checks off.

### Camera/stream and talkback address

Once the API settings are entered, DoorGlance can discover cameras automatically. If only one supported doorbell is recognized, it selects that camera and its Protect name. Otherwise, select the correct camera. Enable an encrypted stream in Protect's camera settings if needed; the application can then retrieve a compatible stream and remove `?enableSrtp` for its TLS-over-TCP player. The video transport is still encrypted by TLS. Manually entered plain RTSP is intended only for a trusted LAN; prefer RTSPS.

For **camera IP (Find in UniFi app!)**, enter the actual authorized talkback host returned by Protect, normally the doorbell's own LAN IP. You can find it in UniFi Network's client list or the Protect device information. DoorGlance checks that the returned UDP/RTP destination matches this configured host before sending microphone audio.

## 4. Manual Wi-Fi setup

1. On the phone, connect to your trusted home Wi-Fi and open DoorGlance.
2. Expand **Wi-Fi setup → Manual setup**; enter the controller HTTPS origin, Protect API key and verified certificate SHA-256.
3. Tap **Find doorbell**. A single recognized doorbell is selected and named automatically. If several are found, select one.
4. If needed, tap **Find encrypted Protect stream** and choose a quality (medium is a useful starting point). Enter the expected talkback host.
5. Tap **Save Wi-Fi setup & start**. Complete the guided Android permissions:
   - Notifications are required for incoming calls.
   - Microphone is optional; grant only if you want to speak to visitors.
   - Full-screen incoming-call access is needed for immediate video where Android permits it; notification-first mode does not require this.
   - Enable high-importance incoming-call notifications if prompted.
6. Confirm the monitoring status reports that the monitor is listening. In **Settings**, allow suitable background battery use for DoorGlance if necessary for reliable monitoring. This may increase battery consumption.

**External access** is greyed out and displays the coming-later notice. Connection details are not preset and no server setup is included.

## 5. Settings and everyday use

Version 1.0.9 includes an Apache-licensed Media3 1.8.0 RTSP compatibility patch for ordinary RTP Opus audio (RFC 7587). The reader creates decoder initialization data from the SDP format and does not require the Ogg OpusHead/OpusTags preamble. If the incoming audio track has a recognized playback error, DoorGlance attempts to restore video with the speaker unavailable for that call. The microphone uses its own talkback connection and is not disabled by this recovery. The patched local AAR and the replacement source are included in the source archive; see app/libs/README.md.

Since version 1.0.8, DoorGlance recreates the player after video decoding failures, trying synchronous MediaCodec operation and then a different compatible decoder if available. A software decoder may use more CPU/battery or be unavailable. TLS verification, TCP transport and the existing low-latency buffer remain unchanged. Actual HEVC recovery must be verified on the device; if it fails, Standard (H.264) encoding is the recommended compatibility test.

- **Alert behaviour:** independently choose Notification or Live video for **Device locked** (including a sleeping screen) and **Device unlocked**. Existing installations initially inherit the previous alert choice in both fields. Notification opens video after tapping; Live video attempts immediate video. If another app is in use, Android may show a heads-up notification instead. Opening the notification stops the ringtone.
- **Speaker:** On enables incoming audio as soon as the call screen opens; Off starts muted until you tap the audio control.
- **Microphone:** On enables talkback as soon as Android permits on the visible call screen, including the lock screen; Off starts muted until you tap the mic. Automatic microphone requires explicit consent and Android permission, and is never enabled in a simulated test. Both audio controls default to Off. Turning either on automatically uses the normal call-accept behaviour; you can mute either during the call.
- **Start monitoring after phone reboot:** optional; starts after the first unlock with valid settings and permissions. Force-stopping the app may require reopening it to restart the monitor.
- **Test ring in 5 seconds:** prepares a simulated incoming call. Lock the phone or leave it unlocked to test the appropriate alert setting. Use a real doorbell ring to verify microphone talkback.
- **Pinch to zoom and drag to pan:** zoom/pan stays where you leave it; select Fit video to reset it.
- **Answer** accepts the call; **Dismiss / End call** closes it.
- Tap the audio icons at any time during a call to toggle microphone or speaker; the speaker icon changes immediately.
- The version and equal-width Share and Donate buttons appear at the bottom. **Share** opens Android’s share sheet with the [GitHub README](https://github.com/Vattun/DoorGlance/blob/main/README.md). **Donate** opens the [Ko-fi donation page](https://ko-fi.com/V5Q42D4F56).

## 6. Add another device or doorbell

### Transfer your Wi-Fi setup to another Android phone

1. On a configured phone, tap **Add device** (QR icon), enter the receiving phone's name and tap **Save**.
2. On the receiving phone install DoorGlance, connect to the same local network and choose **Wi-Fi setup → Scan setup QR**. Allow camera access if prompted.
3. Scan the displayed QR, confirm the device name and controller, and allow the app to verify the API connection and paired doorbells. It saves the complete local connection setup and guides you through Android permissions.
4. Tap anywhere on the QR to close it on the sending phone.

The **Devices** box lists names for setup QR codes created on this phone from version 1.0.7 onward. It cannot confirm whether the recipient scanned the QR or is connected, and earlier QR exports were not recorded. Reusing the same name updates the existing record. Only names are saved in this history, not QR payloads or credentials.

The QR contains **private setup credentials**, the certificate fingerprint and all paired camera/stream/talkback details. It is generated and decoded locally; it is not uploaded or saved as an image. Show it only to trusted people/devices. The two phones use the same local Protect API key; phone names are local labels, not independently revocable credentials or server registrations. Revoke/rotate the API key if the QR is exposed. Audio preferences and Android permissions remain per phone; the recipient must independently opt in to automatic microphone use.

### Add a doorbell on the same Protect controller

1. Tap **Add doorbell**. DoorGlance lists supported doorbells not already paired.
2. Choose a doorbell. The app uses its Protect name, tries to retrieve the encrypted stream, and pre-fills the talkback address if Protect supplies it. If needed, approve the talkback endpoint lookup (no audio) or creation of a medium RTSPS stream. Confirm the settings or enter missing details, then tap **Add**.
3. Monitoring includes all paired doorbells; a ring opens the correct doorbell's live feed and talkback session. The test-ring button offers a doorbell picker when multiple are paired.
4. Tap **Remove** next to a paired doorbell to stop monitoring it on this phone; at least one must remain.

Up to 16 doorbells can be paired on one controller. A particularly large configuration may exceed a single QR's capacity. Only one call is shown at a time; a new ring during an active call is ignored. Additional doorbells do not automatically sync to another phone previously paired by QR.

## 7. Troubleshooting

| Problem | Check |
| --- | --- |
| No events / connection fails | Make sure your phone reaches the local console's HTTPS port (typically TCP 443), the local API key is correct and Protect is running. |
| Doorbell or stream not found | Verify the adopted device is supported and the stream is enabled in Protect. |
| No video | Check the on-screen error, RTSPS URL, verified TLS fingerprint, local routing and TCP port 7441. |
| Video decoder failure (H.265 or H.264) | DoorGlance retries with synchronous decoding, then an alternative compatible device decoder if present. If both fail, try Standard (H.264) encoding in Protect. This changes camera recording encoding; it is not changed automatically. |
| Speaker unavailable | Video-only recovery was activated due to a recognized incoming audio failure. The speaker is disabled for this call; the microphone can still be used. |
| Visitor cannot hear you | Enable microphone permission and the mic icon during a real call, and check the Android microphone privacy switch. Your firewall must allow the phone's authorized talkback traffic to the actual camera/host UDP port returned by Protect (often 7004). |
| Video does not appear on the lock screen | Check monitoring, notification and full-screen permissions, notification channel importance, Android background battery management and the chosen call behavior. Android may show a heads-up notification when the phone is unlocked. |
| Reboot monitoring fails | Unlock the phone once, check the boot switch, permissions and saved local configuration. |
| Works on Wi-Fi but not mobile data | This is expected. External access will be added later. |

## Privacy and release information

- Version 1.0.9 (version code 15); package `se.vattun.doorglance`; Android 14 and later; target SDK 36.
- Signed release APK, not a debug build. Android backup is disabled. User-entered setup data is stored using Android Keystore-backed encryption.
- No household IP addresses, DNS names, gateway addresses, Protect API keys, tokens, camera IDs, private signing keys, controller/gateway certificates or certificate pins are built in. Android requires the APK's public application-signing certificate.
- DoorGlance uses the microphone only for user-enabled talkback in the foreground call screen; it uses camera access only for QR scanning. It has no ad or paid-feature SDK.
- If you enjoy DoorGlance, you may voluntarily support its development; donations are never required. Optional support is available through [Ko-fi](https://ko-fi.com/V5Q42D4F56).
- Direct APK distribution; no Google Play or GitHub publication has been performed by this build.

**Build verification:** 55 unit tests passed; the release APK is signed and aligned, Android package/version/SDK and private-configuration checks passed.

**Physical verification:** test Wi-Fi discovery and optional subnet search, certificate verification, automatic setup, QR scanning between two phones, multiple doorbells, persistence of the device list, encrypted H.264/H.265 video, RTP Opus audio and video-only recovery, decoder recovery, both locked/unlocked alert choices, zoom, speaker and microphone defaults, and post-reboot monitoring on your real device. Android 14 and 15 compatibility is configured but has not yet been validated on physical hardware.

Further reading: [UniFi Protect integration documentation](https://developer.ui.com/protect/), [Android 14 full-screen intent requirements](https://developer.android.com/about/versions/14/behavior-changes-14#secure-fsi).
