# Live-Funk (Entwurf, Branch `wip/live-funk`)

Live-Funk heißt: in einer Stau-Gruppe oder einem Funk-Kanal reden wie am Telefon, ohne Knopf halten.

## Aufbau

- **LiveKit** (freie Software, selbst gehostet) verteilt die Stimmen: jedes Handy schickt seine
  Stimme einmal an den LiveKit-Server, der leitet sie an alle anderen im Raum weiter (SFU).
  Das bleibt auch mit vielen Leuten im Mobilfunk stabil, anders als „jeder an jeden“ (Mesh).
- Audio: Opus, Echo-Unterdrückung und Rauschfilter macht WebRTC auf dem Handy.
- **Unser Backend** gibt nur kurzlebige Zutrittskarten aus (`POST /live/token`) und prüft:
  - Stau-Gruppe: nur Mitglieder (`{ "groupId": "…" }` → Raum `jam-<id>`)
  - Funk-Kanal: braucht einen aktuellen Standort; derselbe Kanal an einem anderen Ort ist ein
    anderer Raum (Felder von ca. 55 km), wie bei der Funk-Reichweite.
  - Stummgeschaltete Nutzer (Strike-Stufen) dürfen nur zuhören (`canSpeak: false`).
- **Nichts wird aufgezeichnet.** LiveKit leitet nur weiter.

## Einstellungen (Umgebungsvariablen, nicht einchecken)

| Variable | Bedeutung |
| --- | --- |
| `LIVEKIT_URL` | Adresse für die Handys, z. B. `wss://live.example.at` |
| `LIVEKIT_API_KEY` | Schlüssel-Name aus der LiveKit-Konfiguration |
| `LIVEKIT_API_SECRET` | Geheimnis dazu (nur auf dem Server) |

Fehlt eine davon, antwortet der Server mit `503 live_unavailable` und die App zeigt
„noch nicht verfügbar“.

## STUN/TURN

LiveKit bringt STUN und einen eingebauten TURN-Server mit. Für Handys hinter strengen Netzen
(manche Mobilfunk-Anbieter) später einen eigenen TURN-Server (coturn) auf Hetzner aufsetzen und
in der LiveKit-Konfiguration unter `rtc.turn_servers` eintragen. Zugangsdaten nur auf dem Server.

## App

- „🎙 Live beitreten“ in der Stau-Gruppe und im Funk-Fenster (gewählter Kanal). Danach ist das
  Mikrofon offen wie bei einem Telefonat; großer Knopf zum Stummschalten, „Verlassen“.
- Oben sieht man, wer im Raum ist; wer gerade spricht, hat 🔊. Antippen: „Für mich stumm“,
  Melden, Blockieren.
- Läuft im Hintergrund weiter (Benachrichtigung „Live-Funk aktiv“ mit „Verlassen“).
  Bluetooth/Freisprechen und Echo-Unterdrückung übernimmt LiveKit/WebRTC.
- Die Bibliothek `io.livekit:livekit-android` kommt auf diesem PC über `tools/fetch-maven.cjs`
  in den Ordner `.local-maven/` (nicht in Git), weil Avast die HTTPS-Verbindungen von Gradle prüft.
  Auf anderen Rechnern lädt Gradle sie normal.

## Lokal testen

1. `tools/livekit/bin/` mit dem offiziellen LiveKit-Server und `lk` (GitHub-Releases, Prüfsummen
   geprüft) – nicht in Git. `tools/livekit/start-dev.cmd` startet den Server nur auf 127.0.0.1.
2. In `backend/.env` die Test-Werte aus `tools/livekit/livekit-dev.yaml` eintragen
   (`LIVEKIT_URL=ws://127.0.0.1:7880`, Schlüssel `local-test`). Nur für diesen PC.
3. Handy per USB: `adb reverse tcp:7880 tcp:7880` und `adb reverse tcp:7881 tcp:7881`.
4. `tools/livekit/test-bot.cmd jam-<Gruppen-ID>` schickt Test-Ton in den Raum.

## Offen

- LiveKit-Server auf Hetzner mit eigenem Schlüssel und TLS (wss://), später coturn.
- Release: App Bundle, damit jedes Handy nur seine Prozessor-Variante der Sprach-Bibliothek lädt
  (die Debug-APK enthält alle und ist dadurch ca. 73 MB groß).
