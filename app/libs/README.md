# Media3 RTSP compatibility patch

This AAR is AndroidX Media3 RTSP 1.8.0 (Android Open Source Project, Apache License 2.0), with only the original `RtpOpusReader.class` removed. DoorGlance compiles its replacement reader in the Android app source tree. All other RTSP classes and TLS handling are unchanged. The source replacement accepts RFC 7587 RTP Opus audio without Ogg-specific headers, and recognizes optional legacy in-band OpusHead/OpusTags.

The local AAR prevents duplicate class definitions in Gradle as well as manual builds. It has the same upstream license; see LICENSE-APACHE-2.0.txt and the reader's copyright notice.

To reproduce, obtain the original AAR from Google's Maven repository:
`https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer-rtsp/1.8.0/media3-exoplayer-rtsp-1.8.0.aar`

Run:
```sh
python3 app/libs/prepare-rtsp-aar.py media3-exoplayer-rtsp-1.8.0.aar app/libs/media3-exoplayer-rtsp-1.8.0-doorglance.aar
```

Use the matching version of Media3 across all dependencies. Do not add the upstream RTSP AAR alongside this patched AAR.
