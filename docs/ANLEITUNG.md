# VPN Warden – Anleitung (Deutsch)

← [Zurück zur Übersicht](../README.de.md)

## Installation
1. Die neueste `VPN-Warden-x.y.z.apk` unter **Releases** auf GitHub herunterladen (direkt am Handy).
2. Antippen → „Aus dieser Quelle installieren erlauben“ → Installieren.
   (Play Protect kann warnen, weil die App nicht aus dem Play Store kommt → „Trotzdem installieren“.)

## Einrichtung (einmalig)
1. App öffnen → **Verbindungen** → *QR-Code scannen*, *.conf-Datei importieren*
   oder *Text einfügen* (dieselben Daten wie für die offizielle WireGuard-App), Namen vergeben.
   Beliebig viele Verbindungen möglich (z. B. „Zuhause“, „Büro“).
   Beim ersten Scannen fragt die App nach der Kamera-Berechtigung (nur dafür wird sie gebraucht).
   Der Scanner ist freie Software (ZXing) und funktioniert auch ohne Google-Dienste.
2. Den großen runden Knopf antippen → VPN-Anfrage von Android bestätigen.
3. Unter **System → Berechtigungen** alles auf ✅ bringen:
   - Benachrichtigungen
   - Standort „Genau“ und danach „Immer zulassen“ (nur so darf Android der App den WLAN-Namen verraten)
   - Standortdienst eingeschaltet
4. Unter **Dauerbetrieb**: „Akku-Optimierung“ antippen → „Zulassen“.
5. Optional, aber empfohlen: **Dauerbetrieb → Durchgehend aktives VPN** → Zahnrad bei „VPN Warden“ →
   **Durchgehend aktives VPN** einschalten.
   „Verbindungen ohne VPN blockieren“ NUR einschalten, wenn du keine Regel „VPN aus“ benutzt –
   sonst hast du z. B. im Heim-WLAN gar kein Internet.

## Menü-Aufbau
- **Startseite:** großer Ein/Aus-Knopf, Auswahl der Verbindung, aktuelles Netz, Status der Automatik
- **Einstellungen:** Verbindungen (Liste → Details je Verbindung) · Automatik (mit Untermenüs für WLAN-Listen) · App-Ausnahmen · Dauerbetrieb
- **System:** Berechtigungen · Protokoll · Updates · Design (wie System / hell / dunkel)

## Regeln (Menü „Automatik“)
- **Vertrauenswürdige WLANs → VPN AUS** (z. B. dein Heim-WLAN). Zählt nur, wenn das WLAN ein Passwort hat –
  ein offenes WLAN gleichen Namens gilt immer als fremd. Hat ein WLAN kein Internet, gilt die Mobilfunk-Regel.
- **Unsichere WLANs → VPN immer EIN** – pro WLAN wählbar, welche Verbindung
- **In fremden WLANs**: Ein (mit Verbindung X) / Aus / Unverändert
- **Im Mobilfunknetz**: Ein (mit Verbindung X) / Aus / Unverändert

Android erlaubt nur ein VPN gleichzeitig. Verlangt eine Regel eine andere Verbindung als die laufende,
wechselt die App automatisch. „Ausgewählte Verbindung“ = die auf der Startseite gewählte.

Ein WLAN kann nur in einer der beiden Listen stehen. Die Regeln greifen bei jedem Netzwechsel. Manuelles Schalten gilt bis zum nächsten Netzwechsel.

## Was „dauerhaft aktiv“ technisch bedeutet
- Vordergrund-Dienst mit dauerhafter Benachrichtigung (wird von Android nicht beendet)
- Start beim Hochfahren und nach App-Updates
- Watchdog (stündlich) startet den Dienst neu, falls er doch beendet wurde
- „VPN immer aktiv halten“: bei Abbruch automatische Neuverbindung (2 s … 5 min Abstand, mit Kill-Switch 1 min, nach einer Stunde 2 min)
- Toter Server: Mit `PersistentKeepalive` in der Konfiguration erkennt die App einen fehlenden Handshake (z. B. neue IP bei DynDNS) und verbindet neu – nur bei eingeschaltetem Bildschirm
- **Sperre bei Ausfall (Kill-Switch)** unter Dauerbetrieb → Schutz: Soll laut Regel oder von Hand ein VPN
  aktiv sein, steht aber nicht (Server-Adresse nicht auflösbar, Abbruch, Wechsel), wird das gesamte
  Internet (IPv4 + IPv6) gesperrt, bis die Verbindung wieder steht. Die Startseite wird dann rot
  („Internet gesperrt“). Trennen von Hand oder eine Regel „VPN aus“ hebt die Sperre sofort auf.
- Android-„Durchgehend aktives VPN“ wird unterstützt
- Kachel für die Schnelleinstellungen (Bearbeiten → „VPN Warden“ hinziehen)

**Nicht möglich:** Eine normale App kann sich nicht gegen Deinstallation oder „Beenden erzwingen“
schützen – das geht nur mit Geräteverwaltung (MDM/Device Owner). Nach „Beenden erzwingen“
startet sie erst wieder, wenn du sie öffnest oder das Handy neu startest.

## App-Ausnahmen (Menü „App-Ausnahmen“)
- Der Verkehr der hier eingetragenen Apps geht **am VPN vorbei** direkt ins Internet – für alle
  Verbindungen und auch während der Sperre bei Ausfall.
- **Android Auto:** Kabelloses Android Auto bricht bei aktivem VPN mit „Kommunikationsfehler 21“ ab.
  Schalter „Android Auto“ einschalten – dann funktioniert es im Auto, und das VPN bleibt für alles andere an.
- **App hinzufügen** öffnet eine durchsuchbare Liste der installierten Apps.
- Änderungen gelten sofort; eine laufende Verbindung wird dafür kurz neu aufgebaut.
- Eine Konfiguration mit „IncludedApplications“ (nur bestimmte Apps durchs VPN) bleibt unverändert –
  beides zusammen erlaubt WireGuard nicht.

## Updates (Menü „System → Updates“)
- **Automatisch nach Updates suchen** (standardmäßig aus): Die App fragt einmal täglich bei GitHub
  nach der neuesten Version. Gibt es eine neuere, erscheint eine Benachrichtigung.
- Antippen der Benachrichtigung öffnet die Update-Seite der App → **Herunterladen und installieren**.
  Die App lädt die neue Version, prüft Prüfsumme und Signatur und übergibt sie an Android.
  Androids Dialog mit „Aktualisieren“ bestätigen – alle Einstellungen bleiben erhalten.
- Beim ersten Mal führt die App zur Einstellung „Unbekannte Apps installieren“ – für VPN Warden
  erlauben, zurück in die App und den Knopf erneut antippen.
- Während des Updates wird die App kurz beendet und das VPN dabei unterbrochen; danach startet
  sie automatisch wieder (bei eingeschaltetem Autostart unter Dauerbetrieb).
- Ohne Tipp auf den Knopf wird nie etwas installiert. **Jetzt prüfen** sucht sofort,
  **Release-Seite** zeigt die Änderungen auf GitHub.
