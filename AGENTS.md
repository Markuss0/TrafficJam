# Traffic Jam – Hinweise für Coding Agents

Lies vor Änderungen zusätzlich `docs/DEVELOPMENT_SETUP.md` und prüfe `git status` sowie
den aktuellen Code. Vorhandene, nicht zugehörige Änderungen dürfen nicht überschrieben werden.

## Produkt und aktueller Stand

Traffic Jam ist zuerst eine native Android-App mit Kotlin und Jetpack Compose. Fahrer sehen
ungefähre Positionen aktiver Nutzer in ihrem Radius. Backend: Node.js/TypeScript,
PostgreSQL/PostGIS, REST und Socket.IO. Phase 1 bis 4 (Anfragen, private Chats, Push,
Blockieren/Melden) sind umgesetzt.

Aktuell vorhanden: Registrierung/Login, verschlüsselte lokale Sitzung, Profil und Sichtbarkeit,
Profilbild, Nearby-Radius, dynamische Standortübertragung, aktive Nearby-Fahrer,
Richtungsfilter, Fahrmodus/GPS-Test, Nachrichtenanfragen senden/annehmen/ablehnen, persistente
private Chats mit paginierten Nachrichten, Echtzeit per Socket.IO (`message-request:created`,
`message-request:responded`, `message:created`), FCM-Push für Anfragen, Annahmen und Nachrichten,
Blockieren (`user_blocks`) und Melden (`user_reports`). Texteingabe im Chat ist während der Fahrt
gesperrt (`ChatInputPolicy`), außer der Nutzer bestätigt „Ich bin Beifahrer“. Dazu kommen
Entblocken im Profil, Push-Tipp öffnet Chat bzw. Anfragen (`NotificationTarget`) und Mini-Spiele
im Chat (Tic-Tac-Toe, Vier gewinnt; Tabelle `games`, Logik serverseitig in
`backend/src/games/logic.ts`, Echtzeit über `game:updated`, gleiche Fahrsperre wie die Eingabe).

## Arbeitsregeln

- Nur den jeweils verlangten kleinen, testbaren Schritt implementieren.
- Keine Secrets, API-Keys oder Service-Account-Dateien einchecken.
- Standortdaten minimieren; fremde Positionen bleiben ungefähr.
- UI darf Tippen während der Fahrt nicht fördern.
- Android-Standardlösungen und einfache Architektur bevorzugen.
- Vor großen Bibliotheken kurz Zweck und Konsequenzen erklären.
- Nach Änderungen Backend-Tests und Android-Build ausführen, soweit möglich.
- Bestehenden funktionierenden Code nicht unnötig umschreiben.

## Wichtige Prüfkommandos

```powershell
cd backend
npm.cmd test
npm.cmd run migrate:up

cd ..
./gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```
