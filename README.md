<p align="center"><img src="docs/logo.png" alt="VPN Warden icons" width="640"></p>

# VPN Warden

An Android app that connects to your own **WireGuard®** server and switches the VPN on and off
automatically depending on the network you are in – and keeps it running.

The app is available in **English** and **German** and follows the phone's language. On Android 13+
you can also pick the language per app under *Settings → Apps → VPN Warden → Language*.

> 🇩🇪 Eine ausführliche deutsche Anleitung gibt es unter [docs/ANLEITUNG.md](docs/ANLEITUNG.md).

## Download

**➡️ [Latest release](https://github.com/0eiki0/vpn-warden/releases/latest)** – open the
`VPN-Warden-x.y.z.apk` on your phone and allow installation from this source.

Requires Android 12 or newer, 64-bit ARM (all current phones, e.g. Google Pixel).

## Features

- **Multiple connections** – import via QR code, `.conf` file or text (same format as the official WireGuard app)
- **Automatic rules** – per network decide *on / off / unchanged* and *which* connection:
  - trusted Wi-Fi networks → VPN off (only password-protected networks count)
  - untrusted Wi-Fi networks → VPN on, with a chosen connection per network
  - any other Wi-Fi, mobile data – each configurable
- **Kill switch** – blocks all internet traffic (IPv4 + IPv6) while a VPN should be active but isn't
- **Always running** – foreground service, start on boot, automatic reconnect, watchdog,
  support for Android's *Always-on VPN*
- **Leak warning** – warns if a configuration does not route all traffic through the tunnel
- Quick Settings tile, status notification, event log
- No tracking, no ads, no accounts. Nothing leaves your phone except your VPN traffic.

## Permissions

| Permission | Why |
|---|---|
| VPN | to create the tunnel |
| Precise location, *Allow all the time* | Android only reveals the Wi-Fi name (SSID) to apps with this permission. Location is never stored or sent. |
| Notifications | permanent status notification |
| Ignore battery optimizations | so Android does not stop the app |

## Verify the download

Every release is signed with the same key. SHA-256 fingerprint of the signing certificate:

```
33:00:6b:62:ed:68:6f:c1:e4:7b:9c:39:5c:eb:08:1e:04:b8:e1:d2:58:db:59:57:30:1b:28:4c:86:d2:8b:a6
```

Check it with `apksigner verify --print-certs VPN-Warden-x.y.z.apk`, or with an app such as
*AppVerifier*. A `.sha256` checksum file is attached to every release as well.

## Building

Requirements: JDK 17+, Android SDK (platform 36).

```bash
./gradlew assembleRelease
```

Without a signing key the result is an **unsigned** APK in `app/build/outputs/apk/release/`.
To sign locally, place `keystore/release.jks` and `keystore/keystore.properties`
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) in the project – the folder is ignored by git.

## Releases (maintainers)

Releases are built and published automatically by GitHub Actions
([`.github/workflows/release.yml`](.github/workflows/release.yml)). Start a release either way:

- **On GitHub:** *Actions → Release → Run workflow*, enter the version (e.g. `1.7.0`).
  The workflow creates the tag `v1.7.0` itself.
- **With git:** `git tag v1.7.0 && git push origin v1.7.0`

The workflow derives the version from the tag (versionCode = major·10000 + minor·100 + patch), signs the APK with the key stored in the
repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`),
checks the certificate fingerprint and attaches the APK to a new release.

## Third-party software

- [wireguard-android](https://git.zx2c4.com/wireguard-android/) tunnel library – Apache License 2.0
- [wireguard-go](https://git.zx2c4.com/wireguard-go/) (bundled native library) – MIT License
- AndroidX / Jetpack Compose / Kotlin – Apache License 2.0
- Google code scanner (Play services) – [Google APIs Terms of Service](https://developers.google.com/terms)

“WireGuard” and the “WireGuard” logo are registered trademarks of Jason A. Donenfeld.
VPN Warden is an independent project and is not affiliated with or endorsed by the WireGuard project.

## License

Copyright 2026 0eiki0

Licensed under the [Apache License, Version 2.0](LICENSE).
