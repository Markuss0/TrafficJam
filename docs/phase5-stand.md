# Phase 5 – Stau-Gruppen: Stand

Stand: 24.10.2026

## Prüfstatus

- Backend `npm.cmd test`: 83 grün, 2 rot (die bekannten `TEST:`-Lockerungen in `app.ts`).
- Migration 000014 lokal angewendet.
- Android `testDebugUnitTest assembleDebug` grün, App auf dem Galaxy S21+ installiert.
- Auf dem Handy gesehen: rotes Banner „Du stehst im Stau“, rote Blase „Stau · 7“ auf der Karte.
  Die Kamera zentrierte nach einem Neustart nicht; ist behoben, aber noch nicht erneut am Handy geprüft
  (Handy war gesperrt).

## Erledigt

Backend
- `current_driver_locations.slow_since` (seit wann langsamer als 10 km/h).
- Erkennung alle 30 s (`src/jams/detection-job.ts`, Logik `src/jams/cluster.ts`):
  aktive, sichtbare Fahrer, mindestens 3 Minuten langsam, max. 1 km Abstand zueinander
  und zum Mittelpunkt, ähnliche Richtung, ab 3 Fahrern. Gruppen-ID bleibt stabil
  (Zuordnung über gemeinsame Mitglieder, sonst Mittelpunkt < 1,5 km).
- Stau-Ende: Fehlt der Stau in der Erkennung, merkt sich der Server den Zeitpunkt
  (`jam_groups.below_threshold_since`). Nach 3 Minuten gilt der Stau als vorbei: Die Gruppe
  bleibt für Mitglieder lesbar und beschreibbar, die API liefert `closesAt`, die App zeigt
  „Stau vorbei – Gruppe schließt um HH:MM“ (Chat-Liste, Gruppen-Chat); auf der Karte und für
  Nicht-Mitglieder erscheint der Stau nicht mehr. 5 Stunden (bis 1.11.: 10) nach dem Stau-Ende löscht der Server
  die Gruppe samt Mitgliedern, Nachrichten und Sprachdateien (`closeEndedGroups`, läuft mit der
  Erkennung). Entsteht vorher am selben Ort (< 1,5 km) oder mit denselben Fahrern wieder ein Stau,
  wird die bestehende Gruppe weiterverwendet. Dauer per Env `JAM_GROUP_CLOSE_HOURS`
  (Default 10, Kommazahl für Tests möglich, z. B. 0.1).
- Tabellen `jam_groups`, `jam_group_members`, `jam_group_messages`; nach außen nur grobe
  Positionen (ca. 100 m).
- Einladung statt automatischem Beitritt (`jam_group_invites`): Banner und Push „Stau-Gruppe beitreten?“,
  offen solange der Stau läuft und der Fahrer darin erkannt wird. „Nein danke“ und Verlassen laden zu diesem
  Stau nicht erneut ein, manueller Beitritt über die Karte bleibt möglich.
- Eine Stau-Meldung öffnet sofort eine Gruppe (Melder ist Mitglied, höchstens eine neue Gruppe pro Fahrer in
  15 Minuten). Eingeladen werden Fahrer bis 2 km, die in dieselbe Richtung langsam sind oder darauf zufahren.
  Gibt es dort schon eine Gruppe, übernimmt sie die Meldung. Läuft die Meldung ab und erkennt der Server
  keinen Stau, gilt der Stau als vorbei.
- REST `/jam-groups`, `/jam-groups/:id`, `/join`, `/leave`, `/messages`; Socket.IO
  `jam-message:created`, `jam:joined`. Blockierte Nutzer sehen sich gegenseitig nicht.

Android
- Rotes Banner „Du stehst im Stau“ mit Ort, Länge, ⌀ Tempo, „seit X Min.“ und Button „Gruppe“;
  sonst „Freie Fahrt · Nächster Stau: … in X km“.
- Stau als rote, halbtransparente Linie plus rote Blase „Stau · N“; Antippen öffnet Sheet mit
  Kennzahlen, Avataren und „Gruppe beitreten/öffnen“.
- Ortsname über den Geocoder des Handys („Stau auf … bei …“).
- Chats-Tab: Abschnitt „Stau-Gruppen · automatisch“.
- Gruppenchat mit Kopf „Verlassen“, Name + Entfernung des Absenders, Fahrsperre.
- Filter-Chip „Steht im Stau“ zeigt Fahrer im Stillstand oder in einer Stau-Gruppe.

## Testdaten

`cd backend` → `npm.cmd run dev:jam-seed` setzt 5 Test-Fahrer „Test-Stau 1–5“ langsam neben den
zuletzt aktiven Fahrer und hält sie aktiv. Entfernen: `npm.cmd run dev:jam-seed -- --remove`.

## Offen

- Neueste APK (Sprachnachrichten) aufs Handy installieren und Aufnahme/Abspielen prüfen.
- Gruppenchat am Handy einmal durchklicken.
- Erledigt (siehe Nachtrag): Ungelesen-Zähler für Stau-Gruppen, Push öffnet Gruppe, Kamera-Fix,
  Sprachnachrichten.

## Nachtrag 24.10. abends

- Stau-Gruppen: Ungelesen-Zähler (`jam_group_members.last_read_at`, Migration 000015) im Chats-Tab,
  im Tab-Badge und an der roten Stau-Blase („Stau · 7 · 2 neu“). Push „Du stehst im Stau“ öffnet
  direkt den Gruppenchat. Kartenfix (Start auf eigener Position) am Handy bestätigt.
- Sprachnachrichten (Migration 000016) in privaten Chats und Stau-Gruppen:
  - Android: 🎤-Knopf „gedrückt halten, loslassen zum Senden“ (AAC/M4A, mono, 32 kbit/s, max. 60 s,
    Mikrofon-Erlaubnis beim ersten Drücken). Während der Fahrt ersetzt ein großer oranger
    Sprechknopf das Tippen („Du fährst gerade. Tippen ist gesperrt, antworte per Sprache.“).
    Abspielen in der Blase mit Play/Pause und Dauer „0:07“.
  - Backend: `POST /conversations/:id/voice` bzw. `/jam-groups/:id/voice` (rohe Audio-Bytes,
    Header `x-duration-ms`, max. 1 MB / 60 s), `GET /voice/:messageId` nur für Chatpartner bzw.
    Gruppenmitglieder (Blockierungen beachtet). Dateien unter `backend/uploads/voice` (nicht in Git,
    `VOICE_UPLOAD_DIR` überschreibbar). Push zeigt „🎤 Sprachnachricht“.
  - Datenschutz: stündlicher Job löscht Sprachnachrichten nach 30 Tagen und Dateien, deren
    Nachricht nicht mehr existiert (z. B. nach Löschen von Chat oder Konto).
  - Statt Multipart werden die Audio-Bytes direkt gesendet (einfacher, gleiche Wirkung).
- Noch nicht am Handy getestet: Sprachnachrichten (Handy war nicht mehr per USB verbunden).
  Die APK ist gebaut: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
- Testfahrerin „Lena Stau“ antwortet auf Sprachnachrichten mit Text (kein Mikrofon am PC).
