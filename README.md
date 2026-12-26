# DoorGlance
DoorGlance brings your UniFi Protect doorbell video directly to your Android lock screen with live video and two-way audio. Receive a doorbell call with live video on your phone, including the lock screen where Android allows it, and optionally talk to your visitor. DoorGlance is not affiliated with Ubiquiti.

**This release supports direct local Wi-Fi access only. External access (mobile data / away from home) will be added in a future release.**

## Requirements
- Android 14 (API 34) or newer. Target SDK: Android 16 (API 36).
- A UniFi OS console with Protect and a compatible adopted doorbell that supports event notifications, RTSPS video and, for two-way audio, the Protect talkback endpoint.
- Your phone connected to a trusted Wi-Fi network that can reach the console and the doorbell talkback endpoint.
- A local Protect integration API key, the verified controller TLS certificate SHA-256 fingerprint and the doorbell's network address (for validating the talkback destination).

The application needs no Internet-facing port forwarding. **Do not expose Protect's API, RTSP(S) or camera audio ports to the Internet.** The app's local connection may work over other trusted routed networks, but remote access is not supported or tested in this release.

## 1. Install the APK
1. Download latest release [here](https://github.com/Vattun/DoorGlance/releases/).
2. Install it on your Android phone.

No rooting or disabling Android security features is needed.

## 2. Obtain the local Protect settings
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

For **Expected talkback host / camera IP**, enter the actual authorized talkback host returned by Protect, normally the doorbell's own LAN IP. You can find it in UniFi Network's client list or the Protect device information. DoorGlance checks that the returned UDP/RTP destination matches this configured host before sending microphone audio.

## 3. First-time setup
1. On the phone, connect to your trusted home Wi-Fi and open DoorGlance.
2. Expand **Wi-Fi setup**; enter the controller HTTPS origin, Protect API key and verified certificate SHA-256.
3. Tap **Find doorbell**. A single recognized doorbell is selected and named automatically. If several are found, select one.
4. If needed, tap **Find encrypted Protect stream** and choose a quality (medium is a useful starting point). Enter the expected talkback host.
5. Tap **Save Wi-Fi setup & start**. Complete the guided Android permissions:
   - Notifications are required for incoming calls.
   - Microphone is optional; grant only if you want to speak to visitors.
   - Full-screen incoming-call access is needed for immediate video where Android permits it; notification-first mode does not require this.
   - Enable high-importance incoming-call notifications if prompted.
6. Confirm the monitoring status reports that the monitor is listening. In **Settings**, allow suitable background battery use for DoorGlance if necessary for reliable monitoring. This may increase battery consumption.
7. Configuration can easily be copied to other Android devices by the QR code.

**External access** displays the external-access coming-later notice and is unavailable. Connection details are not preset and no server setup is included.

## 4. Settings and everyday use
- **When the doorbell rings:** choose immediate full-screen video (where Android permits it) or open video after tapping the notification.
- **Start monitoring after phone reboot:** App starts automatically after the first unlock with valid settings and permissions. Force-stopping the app may require reopening it to restart the monitor.
- **Pinch to zoom and drag to pan:** zoom/pan stays where you leave it; select Fit video to reset it.
- **Answer** accepts the call; **Dismiss / End call** closes it.
- The microphone and speaker are muted initially. Tap their respective icons to toggle the microphone or speaker.

## 5. Troubleshooting
| Problem | Check |
| --- | --- |
| No events / connection fails | Make sure your phone reaches the local console's HTTPS port (typically TCP 443), the local API key is correct and Protect is running. |
| Doorbell or stream not found | Verify the adopted device is supported and the stream is enabled in Protect. |
| No video | Check the RTSPS URL, verified TLS fingerprint, local routing and TCP port 7441. |
| Visitor cannot hear you | Enable microphone permission and the mic icon during a real call, and check the Android microphone privacy switch. Your firewall must allow the phone's authorized talkback traffic to the actual camera/host UDP port returned by Protect (often port 7004). |
| Video does not appear on the lock screen | Check monitoring, notification and full-screen permissions, notification channel importance, Android background battery management and the chosen call behavior. Android may show a heads-up notification when the phone is unlocked. |
| Reboot monitoring fails | Unlock the phone once, check the boot switch, permissions and saved local configuration. |
| Works on Wi-Fi but not mobile data | This is expected. External access will be added later. |

## 6. Credits
[ChatGPT](https://chatgpt.com/): For all vibe-coding

**Physical verification:** Android 16 test successful on local setup. Android 14 and 15 compatibility is configured but has not yet been validated on physical hardware.

Further reading: [UniFi Protect integration documentation](https://developer.ui.com/protect/), [Android 14 full-screen intent requirements](https://developer.android.com/about/versions/14/behavior-changes-14#secure-fsi).
