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

## Offen

- LiveKit-Server lokal bzw. auf Hetzner aufsetzen (erst nach Zustimmung).
- App: LiveKit-Android-SDK, „Live beitreten“, Stumm, Verlassen, Anzeige wer spricht,
  Foreground-Service „Live-Funk aktiv“, Bluetooth/Freisprechen.
- Hinweis: Gradle kann auf diesem PC keine neuen Bibliotheken laden (Zertifikatsprüfung schlägt
  fehl, Builds laufen deshalb `--offline`). Vor dem App-Teil muss das gelöst werden.
