<p align="center"><img src="docs/icon.png" alt="VPN Warden – automatic WireGuard VPN app for Android" width="160"></p>

<h1 align="center">VPN Warden – automatic WireGuard VPN for Android</h1>

<p align="center">
  <b>Your own WireGuard® VPN – switched on and off automatically, depending on where you are.</b><br>
  On at the café, off at home, on again on mobile data. And if the VPN drops, the kill switch stops anything from leaking.
</p>

<p align="center">
  <a href="https://github.com/0eiki0/vpn-warden/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/0eiki0/vpn-warden?label=download&style=for-the-badge"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <a href="LICENSE"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/license-Apache%202.0-blue?style=for-the-badge"></a>
</p>

<p align="center">
  <b>English</b> · <a href="README.de.md">Deutsch</a> · <a href="https://0eiki0.github.io/VPN-Warden/">Website</a>
</p>

<p align="center">
  <img src="docs/screenshots/en/home.png" width="280" alt="Home screen: protected">
  &nbsp;
  <img src="docs/screenshots/en/home-dark.png" width="280" alt="Home screen in dark mode">
</p>

---

## Why VPN Warden?

VPN Warden is a free, open-source **WireGuard client for Android** with **automatic rules**: it connects
your VPN on **public or untrusted Wi-Fi**, disconnects it on your **trusted home Wi-Fi**, and protects you
with a **kill switch** when the connection drops. It works with every WireGuard server – e.g.
**wg-easy**, **FRITZ!Box**, **OpenWrt**, **OPNsense / pfSense**, **UniFi**, **PiVPN** on a Raspberry Pi or your own VPS.

The official WireGuard app connects – but it doesn't know *where* you are. VPN Warden does:

- 🏠 **At home** on your own Wi-Fi → VPN **off**, full speed, local devices reachable
- ☕ **On public Wi-Fi** (café, hotel, train, airport) → VPN **on**, automatically
- 📶 **On mobile data** → your choice: on, off or unchanged
- 🚗 **Android Auto, banking apps & co.** → exclude single apps from the VPN, everything else stays protected
- 🛑 **If the VPN drops** → internet is **blocked** until the tunnel is back (kill switch)
- 🔁 **Always running** → survives reboots, app updates and Android's battery saver
- 🔔 **Update notification** (optional) → tells you when a new version is on GitHub

No tracking, no ads, no account, no cloud. Your keys are stored **encrypted** and never leave your phone.

## Download

**➡️ [Download the latest release](https://github.com/0eiki0/vpn-warden/releases/latest)** – open
`VPN-Warden-x.y.z.apk` on your phone and allow installation from this source.

- Android 12 or newer, 64-bit ARM (all current phones, e.g. Google Pixel, Samsung Galaxy)
- **No Google services needed** – also works on GrapheneOS, /e/OS, LineageOS and other phones without Google
- You need your own WireGuard server (e.g. [wg-easy](https://github.com/wg-easy/wg-easy), a FRITZ!Box, a router or a VPS)
- The app speaks **English** and **German** and follows your phone's language. On Android 13+ you can
  also choose the language per app under *Settings → Apps → VPN Warden → Language*.

---

## A tour of the app

### One big button

The home screen shows everything at a glance:

- **Big power button** – tap to connect or disconnect
- **Status** – *Protected*, *Not connected*, *Partially protected* or *Internet blocked*
- **Connection picker** – switch between your servers (e.g. *Home* and *Office*) with one tap
- **Current network** and whether the **automation** is on
- Shortcuts to all settings, permissions and the event log

Also included: a **Quick Settings tile** to toggle the VPN from the notification shade, a
**permanent status notification**, and a **light, dark or system theme** (*System → Theme*).

### Kill switch – nothing slips through

<img src="docs/screenshots/en/kill-switch.png" width="260" align="right" alt="Kill switch active">

If a VPN *should* be on – by rule or because you switched it on – but the connection isn't up
(server unreachable, connection lost, switching between servers), VPN Warden **blocks all internet
traffic (IPv4 + IPv6)** until the tunnel is back.

The home screen turns red: **Internet blocked**. Disconnecting manually or a "VPN off" rule lifts
the block immediately. While blocked, the app tries to reconnect every minute (every 2 minutes after an
hour without success); a network change triggers a new attempt right away.

> 💡 When switching between connections or changing excluded apps, Android rebuilds the VPN and a few
> packets can slip out for a moment. Only Android's *"Block connections without VPN"* (under *Always-on VPN*)
> closes that gap completely – even when the app is stopped.

<br clear="right">

### Multiple connections

<p>
  <img src="docs/screenshots/en/connections.png" width="260" alt="List of connections">
  &nbsp;
  <img src="docs/screenshots/en/connection-details.png" width="260" alt="Connection details">
</p>

- Add as many WireGuard connections as you like
- Import via **QR code** (e.g. from wg-easy or your router), a **`.conf` file**, or by **pasting the text** –
  the same format as the official WireGuard app
- Details for every connection: server, own address, DNS, routed networks
- **Leak warning**: if a configuration doesn't send *all* traffic through the tunnel (e.g. `0.0.0.0/0`
  is missing from *AllowedIPs*), the app tells you exactly what goes around the VPN
- **Fallback connections** (optional): if a connection fails, VPN Warden tries the others in the order of
  your list (move them up and down). Back to the main connection either on the next **network change** or
  **after a set time** (15 min … 2 h) – your choice. The kill switch only blocks once *all* connections failed.

### Automation – the right VPN in the right place

<p>
  <img src="docs/screenshots/en/automation.png" width="260" alt="Automation rules">
  &nbsp;
  <img src="docs/screenshots/en/untrusted-wifi.png" width="260" alt="Untrusted Wi-Fi networks">
</p>

Decide for every kind of network whether the VPN should be **on**, **off** or **left unchanged** –
and *which* connection to use:

| Network | Typical setting |
|---|---|
| **Trusted Wi-Fi** (e.g. your home network) | VPN **off** |
| **Untrusted Wi-Fi** (hotel, café, airport …) | VPN **on** – with a connection chosen *per network* |
| **Any other Wi-Fi** | on / off / unchanged |
| **Mobile data** | on / off / unchanged |

🔒 **Safety first:** only password-protected Wi-Fi networks can be trusted. An *open* Wi-Fi with the
same name as your home network always counts as unknown – nobody can trick the app into turning the VPN
off by imitating your network name.

The rules apply on every network change. If you switch manually, that applies until the next network change.

### Excluded apps – Android Auto & co.

<img src="docs/screenshots/en/excluded-apps.png" width="260" align="right" alt="Excluded apps">

Some apps refuse to work through a VPN. **Wireless Android Auto**, for example, stops with
*"Communication error 21"*. Instead of switching the whole VPN off, you can **exclude single apps**:
their traffic goes directly to the internet, everything else stays protected.

- **Android Auto** has its own switch – one tap and it works in the car while the VPN stays on
- **Add any app** from a searchable list of your installed apps (e.g. a banking app)
- Applies to **all connections** and also while the **kill switch** blocks everything else
- Changes take effect immediately

<br clear="right">

### Always running

<p>
  <img src="docs/screenshots/en/persistence.png" width="260" alt="Persistence settings">
  &nbsp;
  <img src="docs/screenshots/en/permissions.png" width="260" alt="Permissions">
</p>

- **Foreground service** with a permanent notification – Android doesn't kill it
- **Autostart** after rebooting the phone and after app updates
- **Automatic reconnect** if the connection drops (2 s … 5 min back-off, 1 min with the kill switch)
- **Detects a dead server** – WireGuard shows "connected" even when the server no longer answers
  (e.g. a new IP behind DynDNS, server down, port blocked). VPN Warden notices when data goes out but
  nothing comes back, and reconnects – resolving the server name again – or switches to a fallback
  connection. Always without a gap, via the kill-switch block. Checked shortly after connecting, after a
  network change and then every 5 minutes while the screen is on – no extra traffic, no battery in standby.
- **Watchdog** every hour restarts the service if it was stopped anyway
- Support for Android's **Always-on VPN**
- A **permissions page** shows what is still missing and takes you to the right setting with one tap

### Updates – install new versions from within the app

<img src="docs/screenshots/en/updates.png" width="260" align="right" alt="Updates">

Under **System → Updates** you can let the app check GitHub **once a day** for a new release.
It is **off by default** – until you turn it on, the app never contacts GitHub in the background.

- If there is a new version, you get a **notification** – tap it, then **Download and install**
- Before installing, the app checks the **SHA-256 checksum** and that the update is **signed with the
  same key** – Android itself also refuses anything else
- Then simply confirm Android's install dialog – your settings are kept
- The first time, Android asks you to allow *"Install unknown apps"* for VPN Warden
- Nothing is installed without you tapping the button; **Check now** checks immediately

<br clear="right">

### Event log – see what happened and why

<img src="docs/screenshots/en/log.png" width="260" align="right" alt="Event log">

Every switch is logged with time and reason – e.g. *"VPN ON 'Home' – Wi-Fi 'Coffee-Shop' is an
unknown Wi-Fi"* or *"VPN OFF – Wi-Fi 'Home-WiFi' is trusted"*. So you always know why the VPN is on
or off.

The last 100 entries are kept on the phone, so they survive a restart of the app (e.g. to see why the
service was restarted). The log is never included in backups and never leaves the phone.

<br clear="right">

---

### Status for launchers

Other apps can show the VPN status, e.g. [LumiLauncher](https://github.com/0eiki0/LumiLauncher) on the home screen.
There is a read-only interface for that (`content://de.vpnwaechter.status`, method `status`), protected by the
permission **“read VPN Warden status”**. Android asks you before an app gets it. It returns: state, connection name,
current network (including the Wi‑Fi name), whether automation is on, since when the connection is up, bytes received
and sent, and the latest handshake. Keys, configurations and server addresses are **never** shared.

When the status changes, VPN Warden announces it with `ContentResolver.notifyChange` on that address, so other apps
don’t have to keep asking. The announcement itself contains no data.

## Getting started

1. **Install** the APK (see [Download](#download)).
2. **Add a connection:** *Connections* → *Scan QR code*, *Import .conf file* or *Enter text*.
3. **Tap the big button** and confirm Android's VPN request.
4. Open **Permissions** and grant everything (✅): notifications, precise location *"Allow all the time"*,
   location service on, no battery optimization.
5. Open **Automation**, switch on *Automatic rules* and add your home Wi-Fi under *Trusted Wi-Fi networks*.
6. Optional: **Persistence** → turn on the **kill switch** and set up Android's **Always-on VPN**.

> 💡 Only turn on Android's *"Block connections without VPN"* if you don't use any "VPN off" rule –
> otherwise you will have no internet on your home Wi-Fi.

## Privacy & permissions

VPN Warden has **no tracking, no ads, no analytics and no account**. Nothing leaves your phone except
your own VPN traffic – and, only if you turn on the optional update check, one request a day to GitHub.

Your WireGuard keys are protected:

- **Encrypted storage** – saved connections are encrypted (AES-256-GCM) with a key that lives in the
  **Android Keystore**, on most phones inside the secure hardware. The key can't be read out of the
  phone, so a copy of the app's files is useless.
- **No backups** – excluded from cloud backups and device transfers. On a new phone, simply import the
  configuration again (e.g. QR code).
- **No screenshots** – the connection editor, which shows the private key, is hidden from screenshots,
  screen recordings and the recent-apps preview.

| Permission | Why |
|---|---|
| VPN | to create the tunnel |
| Precise location, *Allow all the time* | Android only reveals the Wi-Fi name (SSID) to apps with this permission. Location is never stored or sent. |
| Camera | only for scanning a QR code – asked the first time you scan |
| Notifications | permanent status notification |
| Install unknown apps | only to install updates from within the app – asked the first time you install one |
| Ignore battery optimizations | so Android does not stop the app |

## FAQ

**How do I make WireGuard connect automatically on public Wi-Fi?**
Import your WireGuard configuration, open *Automation*, switch on *Automatic rules* and set
*On unknown Wi-Fi* to **On**. From then on the VPN connects by itself whenever you join a Wi-Fi network
that is not on your trusted list.

**How do I turn the VPN off automatically at home?**
Add your home network under *Automation → Trusted Wi-Fi networks*. Whenever you are connected to it,
VPN Warden switches the VPN off – and on again as soon as you leave.

**Does VPN Warden have a kill switch?**
Yes. Turn on *Persistence → Block when down (kill switch)*: if the VPN should be on but isn't connected,
all internet traffic (IPv4 + IPv6) is blocked until the tunnel is back.

**Can VPN Warden replace the official WireGuard app?**
Yes. It uses the official WireGuard tunnel library and the same configuration format, and adds automatic
rules, a kill switch and app exclusions. Only one VPN app can be active at a time, so use one or the other.

**Is VPN Warden free?**
Yes – free and open source under the Apache 2.0 license, without ads, tracking or in-app purchases.

**How much battery does VPN Warden use?**
The app itself sleeps until Android reports a network change – it does not poll. Most of the battery
goes to the WireGuard tunnel, and the biggest factor there is `PersistentKeepalive` in your
configuration: `PersistentKeepalive = 25` sends a packet every 25 seconds whenever the phone is
awake, keeping the mobile radio in its high-power state for longer. You usually
only need it if your phone must be *reachable* from the server side; for normal browsing remove the
line (or set it to `0`). With an unreachable server, reconnect attempts slow down to one every 5 minutes
(with the kill switch on: every minute, after an hour every 2 minutes).

**My server is behind DynDNS – what happens when its IP changes?**
VPN Warden notices that the server no longer answers as soon as the phone sends data – usually within
a few minutes – and reconnects, looking up the new IP. With a fallback connection set up, it switches to
that one if the main server stays unreachable.

**Do I need a server?**
Yes – VPN Warden is a *client*. It connects to your own WireGuard server (wg-easy, FRITZ!Box, OpenWrt, a VPS …).

**Can I use my existing WireGuard configuration?**
Yes. Same format as the official WireGuard app – scan the QR code or import the `.conf` file.

**Why does the app want my location?**
Since Android 8.1, apps can only read the Wi-Fi name with location permission. VPN Warden only reads the
Wi-Fi name – it never stores or sends your location.

**Android Auto shows "Communication error 21" – what can I do?**
Open *Excluded apps* and turn on **Android Auto**. The VPN stays on for everything else.

**Can I run two VPNs at the same time?**
No, Android only allows one VPN at a time. If a rule needs a different connection than the one
running, VPN Warden switches automatically.

**Is it on Google Play?**
No, VPN Warden is distributed via GitHub Releases. Every release is signed with the same key – see below.
Turn on *System → Updates* and the app tells you when a new version is out – and installs it with one tap.

---

## Verify the download

Every release is signed with the same key. SHA-256 fingerprint of the signing certificate:

```
33:00:6b:62:ed:68:6f:c1:e4:7b:9c:39:5c:eb:08:1e:04:b8:e1:d2:58:db:59:57:30:1b:28:4c:86:d2:8b:a6
```

Check it with `apksigner verify --print-certs VPN-Warden-x.y.z.apk`, or with an app such as
*AppVerifier*. A `.sha256` checksum file is attached to every release as well.

## Building

Requirements: JDK 17+, Android SDK (platform 37.2).

```bash
./gradlew assembleRelease
```

Run the unit tests with `./gradlew testDebugUnitTest` (also run by GitHub Actions on every push).

Without a signing key the result is an **unsigned** APK in `app/build/outputs/apk/release/`.
To sign locally, place `keystore/release.jks` and `keystore/keystore.properties`
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) in the project – the folder is ignored by git.

<details>
<summary><b>Releases (maintainers)</b></summary>

Releases are built and published automatically by GitHub Actions
([`.github/workflows/release.yml`](.github/workflows/release.yml)). Start a release either way:

- **On GitHub:** *Actions → Release → Run workflow*, enter the version (e.g. `1.7.0`).
  The workflow creates the tag `v1.7.0` itself.
- **With git:** `git tag v1.7.0 && git push origin v1.7.0`

The workflow derives the version from the tag (versionCode = major·10000 + minor·100 + patch), signs the APK with the key stored in the
repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`),
checks the certificate fingerprint and attaches the APK to a new release.

</details>

## Third-party software

- [wireguard-android](https://git.zx2c4.com/wireguard-android/) tunnel library – Apache License 2.0
- [wireguard-go](https://git.zx2c4.com/wireguard-go/) (bundled native library) – MIT License
- AndroidX / Jetpack Compose / Kotlin – Apache License 2.0
- [ZXing](https://github.com/zxing/zxing) / [ZXing Android Embedded](https://github.com/journeyapps/zxing-android-embedded) QR scanner – Apache License 2.0

“WireGuard” and the “WireGuard” logo are registered trademarks of Jason A. Donenfeld.
VPN Warden is an independent project and is not affiliated with or endorsed by the WireGuard project.

## License

Copyright 2026 0eiki0

Licensed under the [Apache License, Version 2.0](LICENSE).
