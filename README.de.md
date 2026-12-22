<p align="center"><img src="docs/icon.png" alt="VPN Warden – automatische WireGuard-VPN-App für Android" width="160"></p>

<h1 align="center">VPN Warden – automatisches WireGuard-VPN für Android</h1>

<p align="center">
  <b>Dein eigenes WireGuard®-VPN – automatisch ein- und ausgeschaltet, je nachdem wo du bist.</b><br>
  Im Café an, zuhause aus, im Mobilfunk wieder an. Und fällt das VPN aus, sorgt die Sperre dafür, dass nichts durchrutscht.
</p>

<p align="center">
  <a href="https://github.com/0eiki0/vpn-warden/releases/latest"><img alt="Neueste Version" src="https://img.shields.io/github/v/release/0eiki0/vpn-warden?label=download&style=for-the-badge"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white">
  <a href="LICENSE"><img alt="Lizenz: Apache 2.0" src="https://img.shields.io/badge/Lizenz-Apache%202.0-blue?style=for-the-badge"></a>
</p>

<p align="center">
  <a href="README.md">English</a> · <a href="https://0eiki0.github.io/VPN-Warden/de/">Webseite</a> · <b>Deutsch</b>
</p>

<p align="center">
  <img src="docs/screenshots/de/home.png" width="280" alt="Startseite: geschützt">
  &nbsp;
  <img src="docs/screenshots/de/home-dark.png" width="280" alt="Startseite im dunklen Design">
</p>

---

## Warum VPN Warden?

VPN Warden ist ein kostenloser, quelloffener **WireGuard-Client für Android** mit **automatischen Regeln**:
Er verbindet dein VPN in **öffentlichen oder fremden WLANs**, trennt es im **vertrauenswürdigen Heim-WLAN**
und schützt dich mit einem **Kill-Switch**, wenn die Verbindung abbricht. Die App funktioniert mit jedem
WireGuard-Server – z. B. **wg-easy**, **FRITZ!Box**, **OpenWrt**, **OPNsense / pfSense**, **UniFi**,
**PiVPN** auf dem Raspberry Pi oder deinem eigenen VPS.

Die offizielle WireGuard-App verbindet – aber sie weiß nicht, *wo* du gerade bist. VPN Warden schon:

- 🏠 **Zuhause** im eigenen WLAN → VPN **aus**, volle Geschwindigkeit, Geräte im Heimnetz erreichbar
- ☕ **Im fremden WLAN** (Café, Hotel, Zug, Flughafen) → VPN **an**, ganz automatisch
- 📶 **Im Mobilfunk** → wie du willst: an, aus oder unverändert
- 🚗 **Android Auto, Banking-Apps & Co.** → einzelne Apps vom VPN ausnehmen, alles andere bleibt geschützt
- 🛑 **Fällt das VPN aus** → das Internet wird **gesperrt**, bis der Tunnel wieder steht (Kill-Switch)
- 🔁 **Läuft dauerhaft** → übersteht Neustarts, App-Updates und Androids Akku-Sparmodus
- 🔔 **Update-Hinweis** (optional) → meldet sich, wenn auf GitHub eine neue Version bereitsteht

Kein Tracking, keine Werbung, kein Konto, keine Cloud. Deine Schlüssel werden **verschlüsselt** gespeichert und verlassen nie dein Handy.

## Download

**➡️ [Neueste Version herunterladen](https://github.com/0eiki0/vpn-warden/releases/latest)** –
`VPN-Warden-x.y.z.apk` am Handy öffnen und die Installation aus dieser Quelle erlauben.

- Android 12 oder neuer, 64-Bit-ARM (alle aktuellen Handys, z. B. Google Pixel, Samsung Galaxy)
- **Keine Google-Dienste nötig** – läuft auch mit GrapheneOS, /e/OS, LineageOS und auf anderen Handys ohne Google
- Du brauchst einen eigenen WireGuard-Server (z. B. [wg-easy](https://github.com/wg-easy/wg-easy), eine FRITZ!Box, einen Router oder einen VPS)
- Die App spricht **Deutsch** und **Englisch** und richtet sich nach der Sprache des Handys. Ab Android 13
  lässt sich die Sprache auch pro App wählen: *Einstellungen → Apps → VPN Warden → Sprache*.

> 📖 Eine ausführliche Schritt-für-Schritt-Anleitung gibt es unter [docs/ANLEITUNG.md](docs/ANLEITUNG.md).

---

## Ein Rundgang durch die App

### Ein großer Knopf

Die Startseite zeigt alles auf einen Blick:

- **Großer Ein/Aus-Knopf** – antippen zum Verbinden oder Trennen
- **Status** – *Geschützt*, *Nicht verbunden*, *Teilweise geschützt* oder *Internet gesperrt*
- **Auswahl der Verbindung** – mit einem Tipp zwischen deinen Servern wechseln (z. B. *Zuhause* und *Büro*)
- **Aktuelles Netz** und ob die **Automatik** an ist
- Direkte Wege zu allen Einstellungen, Berechtigungen und zum Protokoll

Außerdem dabei: eine **Kachel für die Schnelleinstellungen**, um das VPN aus der Benachrichtigungsleiste
zu schalten, eine **dauerhafte Status-Benachrichtigung** und ein **helles, dunkles oder System-Design**
(*System → Design*).

### Sperre bei Ausfall – nichts rutscht durch

<img src="docs/screenshots/de/kill-switch.png" width="260" align="right" alt="Sperre aktiv">

Soll ein VPN aktiv sein – per Regel oder weil du es eingeschaltet hast – aber die Verbindung steht
nicht (Server nicht erreichbar, Abbruch, Wechsel zwischen Servern), dann **sperrt VPN Warden den
gesamten Internetverkehr (IPv4 + IPv6)**, bis der Tunnel wieder steht.

Die Startseite wird rot: **Internet gesperrt**. Trennen von Hand oder eine Regel „VPN aus“ hebt die
Sperre sofort auf. Solange gesperrt ist, versucht die App jede Minute neu zu verbinden (nach einer Stunde
ohne Erfolg alle 2 Minuten); ein Netzwechsel löst sofort einen neuen Versuch aus.

> 💡 Beim Wechsel zwischen Verbindungen oder beim Ändern der App-Ausnahmen baut Android das VPN neu auf,
> dabei können kurz einzelne Pakete ungeschützt rausgehen. Ganz lückenlos – auch wenn die App beendet
> wird – schützt nur Androids *„Verbindungen ohne VPN blockieren“* (unter *„Durchgehend aktives VPN“*).

<br clear="right">

### Mehrere Verbindungen

<p>
  <img src="docs/screenshots/de/connections.png" width="260" alt="Liste der Verbindungen">
  &nbsp;
  <img src="docs/screenshots/de/connection-details.png" width="260" alt="Details einer Verbindung">
</p>

- Beliebig viele WireGuard-Verbindungen anlegen
- Einlesen per **QR-Code** (z. B. aus wg-easy oder dem Router), als **`.conf`-Datei** oder durch
  **Einfügen des Textes** – dasselbe Format wie bei der offiziellen WireGuard-App
- Details zu jeder Verbindung: Server, eigene Adresse, DNS, geroutete Netze
- **Leck-Warnung**: Schickt eine Konfiguration nicht den *gesamten* Verkehr durch den Tunnel (z. B. fehlt
  `0.0.0.0/0` bei den *AllowedIPs*), zeigt die App genau an, was am VPN vorbeigeht
- **Ausweichverbindungen** (optional): Fällt eine Verbindung aus, versucht VPN Warden die anderen in der
  Reihenfolge deiner Liste (nach oben/unten verschiebbar). Zurück zur Hauptverbindung geht es wahlweise beim
  nächsten **Netzwechsel** oder **nach einer festen Zeit** (15 Min. … 2 Std.). Die Sperre greift erst, wenn
  *alle* Verbindungen ausgefallen sind.

### Automatik – das richtige VPN am richtigen Ort

<p>
  <img src="docs/screenshots/de/automation.png" width="260" alt="Automatische Regeln">
  &nbsp;
  <img src="docs/screenshots/de/untrusted-wifi.png" width="260" alt="Unsichere WLANs">
</p>

Für jede Art von Netz legst du fest, ob das VPN **ein**, **aus** oder **unverändert** sein soll –
und *welche* Verbindung genutzt wird:

| Netz | Typische Einstellung |
|---|---|
| **Vertrauenswürdige WLANs** (z. B. dein Heim-WLAN) | VPN **aus** |
| **Unsichere WLANs** (Hotel, Café, Flughafen …) | VPN **ein** – Verbindung *pro WLAN* wählbar |
| **Alle anderen WLANs** | ein / aus / unverändert |
| **Mobilfunk** | ein / aus / unverändert |

🔒 **Sicherheit zuerst:** Nur WLANs mit Passwort können vertrauenswürdig sein. Ein *offenes* WLAN mit
dem gleichen Namen wie dein Heim-WLAN gilt immer als fremd – so kann niemand die App austricksen, indem
er deinen WLAN-Namen nachmacht.

Die Regeln greifen bei jedem Netzwechsel. Schaltest du von Hand, gilt das bis zum nächsten Netzwechsel.

### App-Ausnahmen – Android Auto & Co.

<img src="docs/screenshots/de/excluded-apps.png" width="260" align="right" alt="App-Ausnahmen">

Manche Apps verweigern über ein VPN ihren Dienst. **Kabelloses Android Auto** bricht zum Beispiel mit
*„Kommunikationsfehler 21“* ab. Statt das ganze VPN abzuschalten, kannst du **einzelne Apps ausnehmen**:
Ihr Verkehr geht direkt ins Internet, alles andere bleibt geschützt.

- **Android Auto** hat einen eigenen Schalter – einmal antippen, und es läuft im Auto, während das VPN an bleibt
- **Beliebige Apps hinzufügen** aus einer durchsuchbaren Liste deiner installierten Apps (z. B. eine Banking-App)
- Gilt für **alle Verbindungen** und auch, während die **Sperre bei Ausfall** alles andere blockiert
- Änderungen gelten sofort

<br clear="right">

### Dauerhaft aktiv

<p>
  <img src="docs/screenshots/de/persistence.png" width="260" alt="Einstellungen für den Dauerbetrieb">
  &nbsp;
  <img src="docs/screenshots/de/permissions.png" width="260" alt="Berechtigungen">
</p>

- **Vordergrund-Dienst** mit dauerhafter Benachrichtigung – Android beendet ihn nicht
- **Autostart** nach dem Neustart des Handys und nach App-Updates
- **Automatische Neuverbindung** bei Abbruch (2 s … 5 min Abstand, mit Kill-Switch 1 min)
- **Erkennt einen toten Server** – WireGuard zeigt „verbunden“, auch wenn der Server nicht mehr antwortet
  (z. B. neue IP bei DynDNS, Server aus, Port gesperrt). VPN Warden merkt, wenn Daten rausgehen, aber nichts
  zurückkommt, und verbindet neu – mit neu aufgelöstem Server-Namen – oder wechselt zur Ausweichverbindung.
  Immer ohne Lücke, über die Sperre. Geprüft wird kurz nach dem Verbinden, nach einem Netzwechsel und
  danach alle 5 Minuten bei eingeschaltetem Bildschirm – ohne zusätzlichen Verkehr, im Standby ohne Akku.
- **Watchdog** stündlich startet den Dienst neu, falls er doch beendet wurde
- Unterstützung für Androids **„Durchgehend aktives VPN“**
- Die Seite **Berechtigungen** zeigt, was noch fehlt, und führt mit einem Tipp zur richtigen Einstellung

### Updates – neue Versionen direkt in der App installieren

<img src="docs/screenshots/de/updates.png" width="260" align="right" alt="Updates">

Unter **System → Updates** kann die App **einmal täglich** auf GitHub nach einer neuen Version schauen.
Das ist **standardmäßig aus** – solange du es nicht einschaltest, kontaktiert die App GitHub nie im Hintergrund.

- Gibt es eine neue Version, bekommst du eine **Benachrichtigung** – antippen, dann **Herunterladen und installieren**
- Vor der Installation prüft die App die **SHA-256-Prüfsumme** und dass das Update **mit demselben
  Schlüssel signiert** ist – auch Android selbst lehnt alles andere ab
- Dann nur noch Androids Installations-Dialog bestätigen – deine Einstellungen bleiben erhalten
- Beim ersten Mal fragt Android, ob VPN Warden *„Unbekannte Apps installieren“* darf
- Ohne deinen Tipp auf den Knopf wird nichts installiert; **Jetzt prüfen** sucht sofort

<br clear="right">

### Protokoll – sehen, was passiert ist und warum

<img src="docs/screenshots/de/log.png" width="260" align="right" alt="Protokoll">

Jeder Wechsel wird mit Uhrzeit und Grund protokolliert – z. B. *„VPN EIN ‚Zuhause‘ – WLAN ‚Café Central‘
ist ein fremdes WLAN“* oder *„VPN AUS – WLAN ‚FRITZ!Box Zuhause‘ ist vertrauenswürdig“*. So weißt du
immer, warum das VPN an oder aus ist.

Die letzten 100 Einträge werden auf dem Handy gespeichert und überstehen so einen Neustart der App
(z. B. um zu sehen, warum der Dienst neu gestartet wurde). Das Protokoll ist nie in Sicherungen enthalten
und verlässt nie das Handy.

<br clear="right">

---

### Status für den Launcher

Andere Apps können den VPN-Status anzeigen, z. B. [LumiLauncher](https://github.com/0eiki0/LumiLauncher) auf dem
Homescreen. Dafür gibt es eine nur lesende Schnittstelle (`content://de.vpnwaechter.status`, Methode `status`), die
durch die Berechtigung **„VPN-Warden-Status lesen“** geschützt ist. Android fragt dich, bevor eine App sie bekommt.
Herausgegeben werden: Status, Name der Verbindung, aktuelles Netz (auch der WLAN-Name), ob die Automatik an ist,
seit wann die Verbindung steht, empfangene und gesendete Daten und der letzte Handshake. **Nie** herausgegeben werden
Schlüssel, Konfigurationen oder Server-Adressen.

Ändert sich der Status, meldet VPN Warden das über `ContentResolver.notifyChange` an die Adresse. Andere Apps müssen
deshalb nicht ständig nachfragen. Die Meldung selbst enthält keine Daten.

## In 5 Minuten eingerichtet

1. **APK installieren** (siehe [Download](#download)).
2. **Verbindung hinzufügen:** *Verbindungen* → *QR-Code scannen*, *.conf-Datei importieren* oder *Text einfügen*.
3. **Großen Knopf antippen** und die VPN-Anfrage von Android bestätigen.
4. **Berechtigungen** öffnen und alles auf ✅ bringen: Benachrichtigungen, Standort „Genau“ und
   „Immer zulassen“, Standortdienst an, keine Akku-Optimierung.
5. **Automatik** öffnen, *Automatische Regeln* einschalten und dein Heim-WLAN unter
   *Vertrauenswürdige WLANs* eintragen.
6. Optional: **Dauerbetrieb** → **Sperre bei Ausfall** einschalten und Androids
   **„Durchgehend aktives VPN“** einrichten.

> 💡 „Verbindungen ohne VPN blockieren“ in Android NUR einschalten, wenn du keine Regel „VPN aus“
> benutzt – sonst hast du z. B. im Heim-WLAN gar kein Internet.

Alle Details: **[Ausführliche Anleitung](docs/ANLEITUNG.md)**

## Datenschutz & Berechtigungen

VPN Warden hat **kein Tracking, keine Werbung, keine Analyse und kein Konto**. Nichts verlässt dein Handy
außer deinem eigenen VPN-Verkehr – und, nur wenn du die optionale Update-Suche einschaltest, eine Anfrage pro Tag an GitHub.

Deine WireGuard-Schlüssel sind geschützt:

- **Verschlüsselt gespeichert** – die Verbindungen werden mit AES-256-GCM verschlüsselt. Der Schlüssel
  dazu liegt im **Android Keystore**, auf den meisten Handys in der Sicherheits-Hardware, und lässt sich
  nicht aus dem Handy auslesen. Eine Kopie der App-Dateien ist damit wertlos.
- **Keine Sicherungen** – von Cloud-Sicherungen und der Übertragung auf ein neues Handy ausgeschlossen.
  Auf einem neuen Handy die Konfiguration einfach neu importieren (z. B. per QR-Code).
- **Keine Screenshots** – der Editor, der den privaten Schlüssel zeigt, ist vor Screenshots,
  Bildschirmaufnahmen und dem Vorschaubild unter „Zuletzt verwendet“ geschützt.

| Berechtigung | Wofür |
|---|---|
| VPN | um den Tunnel aufzubauen |
| Genauer Standort, *Immer zulassen* | Android verrät den WLAN-Namen (SSID) nur Apps mit dieser Berechtigung. Der Standort wird nie gespeichert oder gesendet. |
| Kamera | nur zum Scannen eines QR-Codes – wird beim ersten Scannen abgefragt |
| Benachrichtigungen | dauerhafte Status-Benachrichtigung |
| Unbekannte Apps installieren | nur um Updates direkt aus der App zu installieren – wird beim ersten Update abgefragt |
| Akku-Optimierung ignorieren | damit Android die App nicht beendet |

## Häufige Fragen

**Wie verbindet sich WireGuard automatisch in öffentlichen WLANs?**
WireGuard-Konfiguration importieren, *Automatik* öffnen, *Automatische Regeln* einschalten und
*In fremden WLANs* auf **Ein** stellen. Ab dann verbindet sich das VPN von selbst, sobald du in ein WLAN
kommst, das nicht in deiner Liste vertrauenswürdiger WLANs steht.

**Wie schaltet sich das VPN zuhause automatisch aus?**
Dein Heim-WLAN unter *Automatik → Vertrauenswürdige WLANs* eintragen. Solange du damit verbunden bist,
schaltet VPN Warden das VPN aus – und wieder ein, sobald du es verlässt.

**Hat VPN Warden einen Kill-Switch?**
Ja. *Dauerbetrieb → Sperre bei Ausfall (Kill-Switch)* einschalten: Soll das VPN an sein, steht aber nicht,
wird der gesamte Internetverkehr (IPv4 + IPv6) gesperrt, bis der Tunnel wieder steht.

**Kann VPN Warden die offizielle WireGuard-App ersetzen?**
Ja. Die App nutzt die offizielle WireGuard-Tunnel-Bibliothek und dasselbe Konfigurationsformat und
ergänzt automatische Regeln, Kill-Switch und App-Ausnahmen. Android erlaubt nur eine aktive VPN-App –
also die eine oder die andere nutzen.

**Ist VPN Warden kostenlos?**
Ja – kostenlos und quelloffen unter der Apache-2.0-Lizenz, ohne Werbung, Tracking oder In-App-Käufe.

**Wie viel Akku verbraucht VPN Warden?**
Die App selbst schläft, bis Android einen Netzwechsel meldet – sie fragt nichts regelmäßig ab. Den
meisten Akku braucht der WireGuard-Tunnel, und dort ist `PersistentKeepalive` in deiner Konfiguration
der größte Faktor: `PersistentKeepalive = 25` sendet alle 25 Sekunden ein Paket, solange das Handy
wach ist, und hält so das Mobilfunkmodul länger im stromhungrigen Zustand.
Das brauchst du meist nur, wenn dein Handy *vom Server aus erreichbar* sein muss – zum normalen
Surfen die Zeile löschen (oder `0` eintragen). Ist der Server nicht erreichbar, versucht die App es nach und
nach nur noch alle 5 Minuten (mit Kill-Switch jede Minute, nach einer Stunde alle 2 Minuten).

**Mein Server hängt an DynDNS – was passiert, wenn sich seine IP ändert?**
VPN Warden merkt, dass der Server nicht mehr antwortet, sobald das Handy Daten sendet – meist innerhalb
weniger Minuten – und verbindet neu, mit der neuen IP. Ist eine Ausweichverbindung eingerichtet, wechselt
die App dorthin, falls der Hauptserver nicht erreichbar bleibt.

**Brauche ich einen eigenen Server?**
Ja – VPN Warden ist ein *Client*. Die App verbindet sich mit deinem eigenen WireGuard-Server (wg-easy, FRITZ!Box, OpenWrt, ein VPS …).

**Kann ich meine bestehende WireGuard-Konfiguration nutzen?**
Ja. Gleiches Format wie die offizielle WireGuard-App – QR-Code scannen oder `.conf`-Datei importieren.

**Warum will die App meinen Standort?**
Seit Android 8.1 können Apps den WLAN-Namen nur mit Standortberechtigung lesen. VPN Warden liest
ausschließlich den WLAN-Namen – der Standort wird nie gespeichert oder gesendet.

**Android Auto meldet „Kommunikationsfehler 21“ – was tun?**
*App-Ausnahmen* öffnen und **Android Auto** einschalten. Für alles andere bleibt das VPN an.

**Kann ich zwei VPNs gleichzeitig nutzen?**
Nein, Android erlaubt nur ein VPN gleichzeitig. Verlangt eine Regel eine andere Verbindung als die
laufende, wechselt VPN Warden automatisch.

**Gibt es die App im Play Store?**
Nein, VPN Warden wird über GitHub Releases verteilt. Jede Version ist mit demselben Schlüssel signiert – siehe unten.
Schalte *System → Updates* ein, dann meldet die App neue Versionen – und installiert sie mit einem Tipp.

---

## Download prüfen

Jede Version ist mit demselben Schlüssel signiert. SHA-256-Fingerabdruck des Signaturzertifikats:

```
33:00:6b:62:ed:68:6f:c1:e4:7b:9c:39:5c:eb:08:1e:04:b8:e1:d2:58:db:59:57:30:1b:28:4c:86:d2:8b:a6
```

Prüfen mit `apksigner verify --print-certs VPN-Warden-x.y.z.apk` oder mit einer App wie
*AppVerifier*. Jeder Version liegt außerdem eine `.sha256`-Prüfsummendatei bei.

## Selbst bauen

Voraussetzungen: JDK 17+, Android SDK (Plattform 37.2).

```bash
./gradlew assembleRelease
```

Unit-Tests laufen mit `./gradlew testDebugUnitTest` (auch automatisch per GitHub Actions bei jedem Push).

Ohne Signaturschlüssel entsteht eine **unsignierte** APK in `app/build/outputs/apk/release/`.
Zum lokalen Signieren `keystore/release.jks` und `keystore/keystore.properties`
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) ins Projekt legen – der Ordner wird von git ignoriert.

<details>
<summary><b>Releases (für Maintainer)</b></summary>

Releases werden automatisch von GitHub Actions gebaut und veröffentlicht
([`.github/workflows/release.yml`](.github/workflows/release.yml)). Ein Release startest du so:

- **Auf GitHub:** *Actions → Release → Run workflow*, Version eingeben (z. B. `1.7.0`).
  Der Workflow legt den Tag `v1.7.0` selbst an.
- **Mit git:** `git tag v1.7.0 && git push origin v1.7.0`

Der Workflow leitet die Version aus dem Tag ab (versionCode = Major·10000 + Minor·100 + Patch), signiert
die APK mit dem Schlüssel aus den Repository-Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`,
`KEY_PASSWORD`), prüft den Zertifikats-Fingerabdruck und hängt die APK an ein neues Release.

</details>

## Software von Dritten

- [wireguard-android](https://git.zx2c4.com/wireguard-android/) Tunnel-Bibliothek – Apache License 2.0
- [wireguard-go](https://git.zx2c4.com/wireguard-go/) (mitgelieferte native Bibliothek) – MIT License
- AndroidX / Jetpack Compose / Kotlin – Apache License 2.0
- [ZXing](https://github.com/zxing/zxing) / [ZXing Android Embedded](https://github.com/journeyapps/zxing-android-embedded) QR-Scanner – Apache License 2.0

„WireGuard“ und das „WireGuard“-Logo sind eingetragene Marken von Jason A. Donenfeld.
VPN Warden ist ein unabhängiges Projekt und steht in keiner Verbindung zum WireGuard-Projekt.

## Lizenz

Copyright 2026 0eiki0

Lizenziert unter der [Apache License, Version 2.0](LICENSE).
