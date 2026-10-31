# CB-Funk – Stand 28.10.2026

## Was es kann

- **Kanäle frei wählbar:** Nummer 1–9999 oder eigener Name (2–30 Zeichen, Groß/Klein egal,
  Steuerzeichen entfernt, einfacher Filter gegen grobe Beleidigungen). Schnellwahl 9 (Notfall,
  Hinweis „nicht zum Plaudern“), 19, 1, 40.
- **Frequenz:** Kanäle 1–40 zeigen die echte CB-Frequenz (z. B. „Kanal 19 · 27,185 MHz“, Komma/Punkt
  je nach App-Sprache). Namen und Nummern über 40 zeigen keine Frequenz.
- **Vorschläge für Trucker** im Funk-Fenster: „19 · klassischer Trucker-Kanal“, „9 · Notfall (kein offizieller
  Notruf)“ und ein Namenskanal mit der aktuellen Straße (z. B. „trucker a2“, Straße vom Geocoder des Handys;
  unbekannt = nur „trucker“, Wort in der App-Sprache). Ein Tipp = Kanal betreten.
- **Reichweite pro Nutzer 1–50 km** (Schieberegler, Standard 30 km). Ein Funkspruch kommt nur an,
  wenn die Entfernung innerhalb der Reichweite von Sender **und** Zuhörer liegt. Derselbe Kanal in
  einem anderen Land ist dadurch getrennt.
- **Push-to-talk:** großer Knopf gedrückt halten (max. 20 s), loslassen = senden. Wer auf einem
  Kanal spricht, ist automatisch auf diesem Kanal.
- **Abspielen:** automatisch, einer nach dem anderen (Warteschlange, max. 10), Banner oben
  „📻 Kanal 19 · Lena spricht“. Ein Funkspruch unterbricht eine laufende Chat-Sprachnachricht.
- **Gruppenfunk:** jede Stau-Gruppe hat einen eigenen Kanal (nur Mitglieder, unabhängig von
  Kanal und Reichweite). Knopf „📻“ im Gruppen-Chat über der Eingabe, Schalter „🔊 An / 🔇 Stumm“.
  Der Kanal endet mit der Gruppe (10-Stunden-Regel) bzw. beim Verlassen.
- **Schutz:** Nutzer lokal stumm schalten („Zuletzt gehört“ im Funk-Fenster), Melden über das
  bestehende Meldesystem (meldet und schaltet stumm), Blockierte hört man nicht und erreicht man
  nicht, Rate-Limit 5 Funksprüche/Minute und 30/10 Minuten, 20 Kanalwechsel/10 Minuten.
- **Fahrsperre:** Sprechknopf bleibt während der Fahrt erlaubt (nur ein Knopf), sonst ist keine
  Bedienung nötig.
- **Datensparsam:** Funksprüche werden **nicht gespeichert** – der Server reicht das Audio direkt
  per Socket.IO weiter; die App schreibt es nur zum Abspielen in eine Temp-Datei und löscht sie
  danach. Kanal und Reichweite liegen nur im Arbeitsspeicher des Servers (die App merkt sich
  beides und meldet es nach einem Neustart wieder an).

## Funk-Moderation (30.10.)

- Nach jedem eigenen Funkspruch schreibt das **Handy selbst** den Spruch in Text um (Android-Spracherkennung
  auf dem Gerät, offline, kostenlos, das Audio verlässt dafür nicht das Handy; `service/radio/RadioTranscriber.kt`).
  Der Funkspruch wird dadurch **nicht verzögert** – die Prüfung läuft danach im Hintergrund.
- Nur der Text geht an `POST /radio/transcripts`. Der Server prüft ihn wie Chat-Nachrichten (Wortliste,
  mit `ANTHROPIC_API_KEY` zusätzlich Claude Haiku). Treffer = Strike für den Sprecher (Verwarnung, 1 h,
  24 h, Prüfung) und eine automatische Meldung „Funk-Filter“ mit kurzem Textausschnitt in „Meldungen
  prüfen“. Unauffällige Texte und das Audio werden nicht gespeichert.
- Voraussetzung: Android 13+ mit Spracherkennung auf dem Gerät (bei George: Google „Android System
  Intelligence“). Beim ersten Mal lädt das Handy das Sprachpaket (Deutsch ca. 58 MB von Google). Ohne
  diese Möglichkeit bleibt der Funkspruch ungeprüft (kein Cloud-Dienst).
- Grenze: Die Prüfung läuft in der App des Sprechers; eine manipulierte App könnte sie auslassen.
  Melden durch Zuhörer bleibt deshalb wichtig.
- Test (nur Debug-App): `adb shell am broadcast -a com.example.trafficjam.DEBUG_TRANSCRIBE -p com.example.trafficjam --es file test.wav`
  (`debug/DebugTranscribeReceiver.kt`, Datei vorher nach `/sdcard/Android/data/com.example.trafficjam/files/`).
  Mit einer Windows-Sprachausgabe-Datei erkannt:
  „… hier spricht der Testfahrer auf Kanal 19“.

## Technik

- Server: `backend/src/radio/service.ts` (`RadioService`), Endpunkte `GET/PUT /radio/channel`
  (`{ channel, rangeKm }`, fehlender Kanal = Funk aus), `GET /radio/channels` (aktive Kanäle in
  Reichweite mit Zuhörerzahl), `POST /radio/transmissions?channel=…` bzw. `?groupId=…` (rohe
  AAC/M4A-Bytes wie Sprachnachrichten, Header `x-duration-ms`, max. 20 s). Socket.IO-Event
  `radio:transmission` `{ id, channel, groupId, senderUserId, senderName, durationMs, audio }`
  (Audio Base64).
- App: `service/radio/RadioPlayer.kt` (Warteschlange, Stummschaltungen in SharedPreferences),
  `ui/radio/RadioUi.kt` (Funk-Fenster, Banner, Gruppenfunk-Leiste), Funk-Knopf auf der Karte
  (grün, wenn Funk an).

## Geprüft

- Server-Tests (Reichweite beider Seiten, Kanäle, Gruppe nur für Mitglieder, nichts in der DB,
  Rate-Limit) grün.
- Am Handy: Funk-Fenster, Kanalwahl, Zuhörerzahl. Ein lokaler Testfahrer „Funktest“
  (`radio-test@trafficjam.test`) hat auf Kanal 40 gesendet; am Handy erschien
  „📻 Kanal 40 · Funktest spricht“ und der Spruch wurde abgespielt.

## Offen

- Funk im Hintergrund (App geschlossen) gibt es nicht – passt zu „Nachrichten nur bei offener App“.
- Sprechen per Lenkradtaste/Bluetooth-Knopf wäre ein späterer Schritt.
